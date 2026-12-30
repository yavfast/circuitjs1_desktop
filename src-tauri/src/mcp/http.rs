//! [SP_MCP_02_01] [SP_MCP_03_01] [PL_DSH_DEC_06] The HTTP side of an endpoint — a port of
//! `mcp/server/src/http.js` over `hyper`: `POST /mcp` carries one JSON-RPC message and gets one
//! `application/json` reply; there is no server-initiated stream (`GET` and `DELETE` answer 405);
//! a notification answers 202 with no body. Before anything else a foreign `Origin` is refused
//! with 403 (the one access rule — C_MCP_DEC_02), then an unserved `MCP-Protocol-Version` with 400.

use std::sync::Arc;
use std::time::Duration;

use http_body_util::{BodyExt, Full};
use hyper::body::{Bytes, Incoming};
use hyper::header::{HeaderMap, HeaderName, HeaderValue};
use hyper::server::conn::http1;
use hyper::service::service_fn;
use hyper::{Method, Request, Response, StatusCode};
use hyper_util::rt::{TokioIo, TokioTimer};
use serde_json::Value;
use tauri::Url;
use tokio::net::TcpListener;
use tokio::sync::watch;
use tokio::task::{JoinHandle, JoinSet};

use super::protocol::{error_response, Protocol, INTERNAL_ERROR, INVALID_REQUEST, PARSE_ERROR, SHUTTING_DOWN};
use super::registry::MCP_PATH;
use super::{clip, DEFAULT_HEADER_REVISION, PROTOCOL_REVISIONS};
use crate::logs;

/// Largest accepted request body (an import of a big circuit stays far below).
pub const MAX_BODY_BYTES: usize = 16 * 1024 * 1024;
/// The headers of a request arrive within this time, or its connection is closed.
const HEADERS_TIMEOUT: Duration = Duration::from_secs(10);
/// The body of a request arrives within this time; a long-running response is not limited.
const REQUEST_TIMEOUT: Duration = Duration::from_secs(60);
/// How long a stopping endpoint waits for its connections to take their last answers.
const CLOSE_WAIT: Duration = Duration::from_secs(2);

const LOCAL_ORIGIN_HOSTS: [&str; 3] = ["localhost", "127.0.0.1", "[::1]"];

/// [SP_MCP_03_01] No `Origin`, or one whose host is `localhost`, `127.0.0.1` or `[::1]` (any
/// port), is accepted; any other value — `null` and one that is no address too — is foreign.
pub fn origin_allowed(origin: Option<&str>) -> bool {
    match origin {
        None => true,
        Some(text) => Url::parse(text).ok().and_then(|url| url.host_str().map(|host| LOCAL_ORIGIN_HOSTS.contains(&host))).unwrap_or(false),
    }
}

/// What a JSON-RPC message is: a request has a method and an id; a notification a method and no
/// id; a response an id and a result or an error, and no method.
#[derive(Debug, PartialEq)]
pub enum Kind {
    Request,
    Notification,
    Response,
    Invalid,
}

pub fn classify(message: &Value) -> Kind {
    let Some(object) = message.as_object() else {
        return Kind::Invalid;
    };
    if object.get("jsonrpc").and_then(Value::as_str) != Some("2.0") {
        return Kind::Invalid;
    }
    let id = object.get("id");
    if id.is_some_and(|id| !id.is_null() && !id.is_string() && !id.is_number()) {
        return Kind::Invalid;
    }
    match object.get("method") {
        Some(Value::String(_)) => {
            // an array passes here, as a script's object does; the protocol layer refuses it
            if object.get("params").is_some_and(|p| !p.is_object() && !p.is_array()) {
                return Kind::Invalid;
            }
            match id {
                None => Kind::Notification,
                Some(Value::Null) => Kind::Invalid,
                Some(_) => Kind::Request,
            }
        }
        None if id.is_some() && (object.contains_key("result") || object.contains_key("error")) => Kind::Response,
        _ => Kind::Invalid,
    }
}

/// One answer of the endpoint, before it becomes a response of the HTTP library.
#[derive(Debug, PartialEq)]
pub struct Reply {
    pub status: u16,
    pub body: Option<Value>,
    pub allow: bool,
    pub close: bool,
}

impl Reply {
    fn empty(status: u16) -> Reply {
        Reply { status, body: None, allow: false, close: false }
    }

    fn json(status: u16, body: Value) -> Reply {
        Reply { status, body: Some(body), allow: false, close: false }
    }

    fn error(status: u16, id: &Value, code: i64, message: &str) -> Reply {
        Reply::json(status, error_response(id, code, message))
    }

    fn closing(mut self) -> Reply {
        self.close = true;
        self
    }
}

fn header_text<'a>(headers: &'a HeaderMap, name: &str) -> Option<&'a str> {
    // a value that is not text is no value a rule accepts
    headers.get(name).map(|value| value.to_str().unwrap_or("\u{fffd}"))
}

/// What the head of a request decides before its body is read: an answer, or to go on.
pub fn answer_to_head(method: &Method, path: &str, headers: &HeaderMap) -> Option<Reply> {
    if path.split('?').next() != Some(MCP_PATH) {
        return Some(Reply::error(404, &Value::Null, -32000, &format!("Not found: use {MCP_PATH}")));
    }
    if method == Method::OPTIONS {
        return Some(Reply::empty(204));
    }
    if method != Method::POST {
        // no server-initiated stream and no session to delete
        let mut reply = Reply::error(405, &Value::Null, -32000, "Method not allowed: this endpoint answers POST with JSON only");
        reply.allow = true;
        return Some(reply);
    }
    // absent means 2025-06-18; an unserved revision is 400, so a client of two eras falls back
    let revision = header_text(headers, "mcp-protocol-version").map(str::trim).unwrap_or(DEFAULT_HEADER_REVISION);
    if !PROTOCOL_REVISIONS.contains(&revision) {
        let message = format!("Unsupported protocol version: {} (supported: {})", clip(revision, 64), PROTOCOL_REVISIONS.join(", "));
        return Some(Reply::error(400, &Value::Null, INVALID_REQUEST, &message));
    }
    let declared = header_text(headers, "content-length").and_then(|text| text.trim().parse::<u64>().ok());
    if declared.is_some_and(|length| length > MAX_BODY_BYTES as u64) {
        return Some(too_large());
    }
    None
}

/// Over the limit: 413, and the connection is closed instead of reading the rest.
fn too_large() -> Reply {
    Reply::error(413, &Value::Null, INVALID_REQUEST, &format!("Request body over {MAX_BODY_BYTES} bytes")).closing()
}

/// What the body of a `POST` decides before the protocol layer: an answer, or the message to
/// dispatch with its kind.
pub fn answer_to_body(body: &[u8]) -> Result<(Value, Kind), Reply> {
    let Ok(message) = serde_json::from_slice::<Value>(body) else {
        return Err(Reply::error(400, &Value::Null, PARSE_ERROR, "Parse error: the body is not JSON"));
    };
    match classify(&message) {
        Kind::Invalid => {
            // one message per request: a batch is no request object either; the id is null
            // when it cannot be read as a string or a number
            let id = message.get("id").filter(|id| id.is_string() || id.is_number()).cloned().unwrap_or(Value::Null);
            Err(Reply::error(400, &id, INVALID_REQUEST, "Invalid Request: expected one JSON-RPC 2.0 request or notification object"))
        }
        // the server sends no requests, so a response of a client has nothing to answer
        Kind::Response => Err(Reply::empty(202)),
        kind => Ok((message, kind)),
    }
}

fn response_of(reply: Reply, origin: Option<&HeaderValue>) -> Response<Full<Bytes>> {
    let payload = reply.body.map(|body| body.to_string());
    let mut response = Response::new(Full::new(Bytes::from(payload.clone().unwrap_or_default())));
    *response.status_mut() = StatusCode::from_u16(reply.status).unwrap_or(StatusCode::INTERNAL_SERVER_ERROR);
    let headers = response.headers_mut();
    let fixed = |text: &'static str| HeaderValue::from_static(text);
    if payload.is_some() {
        headers.insert("content-type", fixed("application/json"));
    }
    if reply.allow {
        headers.insert("allow", fixed("POST, OPTIONS"));
    }
    if reply.close {
        headers.insert("connection", fixed("close"));
    }
    if let Some(origin) = origin {
        headers.insert("access-control-allow-origin", origin.clone());
        headers.insert("access-control-allow-methods", fixed("POST, GET, DELETE, OPTIONS"));
        headers.insert(
            "access-control-allow-headers",
            fixed("Content-Type, Accept, Authorization, MCP-Protocol-Version, Mcp-Session-Id, Last-Event-ID"),
        );
        headers.insert(HeaderName::from_static("vary"), fixed("Origin"));
    }
    response
}

/// Reads a body up to the limit and within the time a request has: the bytes, or the answer
/// that ends the request; none when the client broke off.
async fn read_body(body: Incoming) -> Option<Result<Vec<u8>, Reply>> {
    let reading = async {
        let mut body = body;
        let mut bytes = Vec::new();
        while let Some(frame) = body.frame().await {
            let frame = frame.ok()?;
            if let Some(data) = frame.data_ref() {
                if bytes.len() + data.len() > MAX_BODY_BYTES {
                    return Some(Err(too_large()));
                }
                bytes.extend_from_slice(data);
            }
        }
        Some(Ok(bytes))
    };
    match tokio::time::timeout(REQUEST_TIMEOUT, reading).await {
        Ok(read) => read,
        Err(_) => Some(Err(Reply::empty(408).closing())),
    }
}

/// Waits until the endpoint stops. An owner that went away without saying so has stopped it
/// too: a listener nothing can stop any more must not go on serving (RULE_ARCH_012).
async fn stopped(stop: &mut watch::Receiver<bool>) {
    let _ = stop.wait_for(|stopping| *stopping).await;
}

async fn answer(request: Request<Incoming>, protocol: Arc<Protocol>, mut stop: watch::Receiver<bool>) -> Option<(Reply, Option<HeaderValue>)> {
    let (head, body) = request.into_parts();
    let mut origins = head.headers.get_all("origin").iter();
    let origin = origins.next().cloned();
    // several Origin headers name no one origin: foreign, as the page's server found their joined text
    let several = origins.next().is_some();
    // a foreign Origin: 403 with an empty body, before any other check
    if several || !origin_allowed(origin.as_ref().map(|value| value.to_str().unwrap_or("\u{fffd}"))) {
        return Some((Reply::empty(403), None));
    }
    let path = head.uri.path_and_query().map(|p| p.as_str()).unwrap_or("");
    if let Some(reply) = answer_to_head(&head.method, path, &head.headers) {
        return Some((reply, origin));
    }
    let bytes = match read_body(body).await? {
        Ok(bytes) => bytes,
        Err(reply) => return Some((reply, origin)),
    };
    let (message, kind) = match answer_to_body(&bytes) {
        Ok(parsed) => parsed,
        Err(reply) => return Some((reply, origin)),
    };
    let id = message.get("id").cloned().unwrap_or(Value::Null);
    // on a task of its own: a failure of the dispatch ends this request, not the endpoint
    let dispatched = tokio::spawn(async move { protocol.dispatch(message).await });
    if kind == Kind::Notification {
        // answered at once; a failure of its handling is for the log only
        tokio::spawn(async move {
            if let Err(e) = dispatched.await {
                crate::logs::warn(&format!("a notification was not handled: {e}"));
            }
        });
        return Some((Reply::empty(202), origin));
    }
    let reply = tokio::select! {
        // the stop first: a tool call the relay ended in the same step is told that the endpoint
        // stops, not what the relay made of it ([SP_DSH_04_03])
        biased;
        () = stopped(&mut stop) => Reply::error(503, &id, INTERNAL_ERROR, SHUTTING_DOWN),
        joined = dispatched => match joined {
            Ok(Some(response)) => {
                // what the protocol layer found to be no request object is a 400 too
                let invalid = response.pointer("/error/code").and_then(Value::as_i64) == Some(INVALID_REQUEST);
                Reply::json(if invalid { 400 } else { 200 }, response)
            }
            Ok(None) => Reply::error(503, &id, INTERNAL_ERROR, SHUTTING_DOWN),
            Err(failure) => {
                logs::warn(&format!("MCP endpoint: the dispatch of a request failed: {failure}"));
                Reply::error(500, &id, INTERNAL_ERROR, &format!("Internal error: {}", clip(&failure.to_string(), 300)))
            }
        },
    };
    Some((reply, origin))
}

/// Serves the endpoint on `listener` until `stop` says so: then the listener is closed, every
/// pending request gets its answer and the connections end. The handle completes after that.
pub fn serve(listener: TcpListener, protocol: Arc<Protocol>, stop: watch::Receiver<bool>) -> JoinHandle<()> {
    tokio::spawn(async move {
        let mut connections = JoinSet::new();
        let mut stopping = stop.clone();
        loop {
            let accepted = tokio::select! {
                accepted = listener.accept() => accepted,
                () = stopped(&mut stopping) => break,
            };
            // an error of one accept (a client that went away, too many open files) is not the end
            let Ok((stream, _)) = accepted else {
                tokio::time::sleep(Duration::from_millis(50)).await;
                continue;
            };
            while connections.try_join_next().is_some() {}
            let (protocol, stop) = (protocol.clone(), stop.clone());
            connections.spawn(async move {
                let mut closing = stop.clone();
                let service = service_fn(move |request| {
                    let (protocol, stop) = (protocol.clone(), stop.clone());
                    async move {
                        match answer(request, protocol, stop).await {
                            Some((reply, origin)) => Ok(response_of(reply, origin.as_ref())),
                            // the client broke off: the connection ends without an answer
                            None => Err("the request was not received whole"),
                        }
                    }
                });
                let connection = http1::Builder::new().timer(TokioTimer::new()).header_read_timeout(HEADERS_TIMEOUT).serve_connection(TokioIo::new(stream), service);
                tokio::pin!(connection);
                tokio::select! {
                    _ = connection.as_mut() => {}
                    () = stopped(&mut closing) => {
                        // the request in work gets its answer; an idle connection ends at once
                        connection.as_mut().graceful_shutdown();
                        let _ = connection.await;
                    }
                }
            });
        }
        drop(listener);
        let _ = tokio::time::timeout(CLOSE_WAIT, async { while connections.join_next().await.is_some() {} }).await;
    })
}

#[cfg(test)]
mod tests {
    use super::*;
    use crate::mcp::protocol::{Answer, Catalogue, RpcError};
    use serde_json::json;
    use tokio::io::{AsyncReadExt, AsyncWriteExt};

    fn headers(pairs: &[(&'static str, &str)]) -> HeaderMap {
        let mut map = HeaderMap::new();
        for (name, value) in pairs {
            map.insert(*name, HeaderValue::from_str(value).unwrap());
        }
        map
    }

    #[test]
    fn only_a_local_origin_is_accepted() {
        for local in ["http://localhost:6274", "http://127.0.0.1", "http://[::1]:8080", "https://LOCALHOST"] {
            assert!(origin_allowed(Some(local)), "{local}");
        }
        assert!(origin_allowed(None));
        for foreign in ["http://example.com", "null", "", "http://localhost.example.com", "http://127.0.0.2", "not an address"] {
            assert!(!origin_allowed(Some(foreign)), "{foreign}");
        }
    }

    #[test]
    fn a_message_is_told_by_its_keys() {
        let kind = |text: &str| classify(&serde_json::from_str(text).unwrap());
        assert_eq!(kind(r#"{"jsonrpc":"2.0","id":1,"method":"ping"}"#), Kind::Request);
        assert_eq!(kind(r#"{"jsonrpc":"2.0","id":"a","method":"ping","params":[]}"#), Kind::Request);
        assert_eq!(kind(r#"{"jsonrpc":"2.0","method":"notifications/initialized"}"#), Kind::Notification);
        assert_eq!(kind(r#"{"jsonrpc":"2.0","id":1,"result":{}}"#), Kind::Response);
        assert_eq!(kind(r#"{"jsonrpc":"2.0","id":null,"error":{}}"#), Kind::Response);
        for invalid in [
            r#"{"foo":1}"#,
            r#"[{"jsonrpc":"2.0","id":1,"method":"ping"}]"#,
            r#"{"jsonrpc":"2.0","id":{},"method":"ping"}"#,
            r#"{"jsonrpc":"2.0","id":null,"method":"ping"}"#,
            r#"{"jsonrpc":"2.0","id":1,"method":"ping","params":null}"#,
            r#"{"jsonrpc":"2.0","id":1,"method":"ping","params":5}"#,
            r#"{"jsonrpc":"2.0","id":1}"#,
            r#"{"jsonrpc":"2.0","id":1,"method":5}"#,
            r#""text""#,
        ] {
            assert_eq!(kind(invalid), Kind::Invalid, "{invalid}");
        }
    }

    #[test]
    fn the_head_of_a_request_is_judged_before_its_body() {
        let none = headers(&[]);
        assert_eq!(answer_to_head(&Method::POST, "/mcp", &none), None);
        assert_eq!(answer_to_head(&Method::POST, "/mcp?x=1", &none), None);
        assert_eq!(answer_to_head(&Method::POST, "/other", &none).unwrap().status, 404);
        assert_eq!(answer_to_head(&Method::POST, "/circuitjs.html", &none).unwrap().status, 404);
        assert_eq!(answer_to_head(&Method::OPTIONS, "/mcp", &none), Some(Reply::empty(204)));
        for method in [Method::GET, Method::DELETE, Method::PUT] {
            let reply = answer_to_head(&method, "/mcp", &none).unwrap();
            assert!(reply.status == 405 && reply.allow, "{method}");
        }
        assert_eq!(answer_to_head(&Method::POST, "/mcp", &headers(&[("mcp-protocol-version", " 2025-11-25 ")])), None);
        let old = answer_to_head(&Method::POST, "/mcp", &headers(&[("mcp-protocol-version", "1999-01-01")])).unwrap();
        assert_eq!(old.status, 400);
        assert_eq!(old.body.unwrap()["error"]["message"], "Unsupported protocol version: 1999-01-01 (supported: 2025-11-25, 2025-06-18)");
        let big = answer_to_head(&Method::POST, "/mcp", &headers(&[("content-length", "20000000")])).unwrap();
        assert!(big.status == 413 && big.close);
        assert_eq!(answer_to_head(&Method::POST, "/mcp", &headers(&[("content-length", "16777216")])), None);
    }

    #[test]
    fn a_body_that_is_no_message_is_answered_without_the_protocol_layer() {
        let refused = |body: &str| answer_to_body(body.as_bytes()).expect_err("an answer");
        let parse = refused("not json");
        assert_eq!((parse.status, parse.body.unwrap()["error"]["code"].as_i64()), (400, Some(PARSE_ERROR)));
        let invalid = refused(r#"{"foo":1,"id":7}"#);
        assert_eq!(invalid.status, 400);
        assert_eq!(invalid.body.unwrap(), json!({"jsonrpc": "2.0", "id": 7, "error": {"code": INVALID_REQUEST, "message": "Invalid Request: expected one JSON-RPC 2.0 request or notification object"}}));
        assert_eq!(refused(r#"{"jsonrpc":"2.0","id":{},"method":"ping"}"#).body.unwrap()["id"], Value::Null);
        assert_eq!(refused(r#"{"jsonrpc":"2.0","id":1,"result":{}}"#), Reply::empty(202));
        let (message, kind) = answer_to_body(br#"{"jsonrpc":"2.0","id":1,"method":"ping"}"#).expect("a message");
        assert_eq!((message["method"].as_str(), kind), (Some("ping"), Kind::Request));
    }

    /// A catalogue whose one tool never answers — a request that stays pending — and says when
    /// a call reached it.
    struct Waits(Arc<tokio::sync::Notify>);

    impl Catalogue for Waits {
        fn list(&self) -> Value {
            json!([])
        }

        fn call(&self, _name: String, _arguments: Value) -> Answer {
            let entered = self.0.clone();
            Box::pin(async move {
                entered.notify_one();
                std::future::pending::<()>().await;
                Err(RpcError::invalid_params("never"))
            })
        }
    }

    async fn endpoint() -> (u16, watch::Sender<bool>, JoinHandle<()>, Arc<tokio::sync::Notify>) {
        let listener = TcpListener::bind(("127.0.0.1", 0)).await.unwrap();
        let port = listener.local_addr().unwrap().port();
        let (stop, stopping) = watch::channel(false);
        let entered = Arc::new(tokio::sync::Notify::new());
        let protocol = Arc::new(Protocol::new("9.9", "i".to_string(), Arc::new(Waits(entered.clone()))));
        (port, stop, serve(listener, protocol, stopping), entered)
    }

    /// Sends one request on a connection of its own and reads until the server closes it.
    async fn exchange(port: u16, request: String) -> String {
        let mut stream = tokio::net::TcpStream::connect(("127.0.0.1", port)).await.unwrap();
        stream.write_all(request.as_bytes()).await.unwrap();
        let mut answer = Vec::new();
        let _ = tokio::time::timeout(Duration::from_secs(10), stream.read_to_end(&mut answer)).await;
        String::from_utf8_lossy(&answer).into_owned()
    }

    fn post(body: &str, more: &str) -> String {
        format!("POST /mcp HTTP/1.1\r\nHost: x\r\nConnection: close\r\nContent-Type: application/json\r\n{more}Content-Length: {}\r\n\r\n{body}", body.len())
    }

    #[tokio::test]
    async fn a_listener_answers_and_stops() {
        let (port, stop, served, entered) = endpoint().await;
        let ping = exchange(port, post(r#"{"jsonrpc":"2.0","id":6,"method":"ping"}"#, "")).await;
        assert!(ping.starts_with("HTTP/1.1 200") && ping.ends_with(r#"{"jsonrpc":"2.0","id":6,"result":{}}"#), "{ping}");
        assert!(ping.to_lowercase().contains("content-type: application/json") && !ping.to_lowercase().contains("access-control"), "{ping}");
        let local = exchange(port, post(r#"{"jsonrpc":"2.0","id":6,"method":"ping"}"#, "Origin: http://localhost:6274\r\n")).await;
        assert!(local.starts_with("HTTP/1.1 200") && local.to_lowercase().contains("access-control-allow-origin: http://localhost:6274"), "{local}");
        let foreign = exchange(port, post(r#"{"jsonrpc":"2.0","id":4,"method":"ping"}"#, "Origin: http://example.com\r\n")).await;
        assert!(foreign.starts_with("HTTP/1.1 403") && foreign.ends_with("\r\n\r\n"), "{foreign}");
        let two = exchange(port, post(r#"{"jsonrpc":"2.0","id":4,"method":"ping"}"#, "Origin: http://localhost\r\nOrigin: http://127.0.0.1\r\n")).await;
        assert!(two.starts_with("HTTP/1.1 403"), "{two}");
        let note = exchange(port, post(r#"{"jsonrpc":"2.0","method":"notifications/initialized","extra":1}"#, "")).await;
        assert!(note.starts_with("HTTP/1.1 202") && note.ends_with("\r\n\r\n"), "{note}");
        let extra = exchange(port, post(r#"{"jsonrpc":"2.0","id":11,"method":"ping","extra":1}"#, "")).await;
        assert!(extra.starts_with("HTTP/1.1 400") && extra.contains("-32600"), "{extra}");
        let page = exchange(port, "GET /circuitjs.html HTTP/1.1\r\nHost: x\r\nConnection: close\r\n\r\n".to_string()).await;
        assert!(page.starts_with("HTTP/1.1 404"), "{page}");
        let declared = exchange(port, "POST /mcp HTTP/1.1\r\nHost: x\r\nContent-Type: application/json\r\nContent-Length: 20000000\r\n\r\n".to_string()).await;
        assert!(declared.starts_with("HTTP/1.1 413"), "{declared}");

        // [SP_DSH_04_03] a request pending when the endpoint stops is answered, then the port is free
        let pending = tokio::spawn(exchange(port, post(r#"{"jsonrpc":"2.0","id":9,"method":"tools/call","params":{"name":"waits"}}"#, "")));
        tokio::time::timeout(Duration::from_secs(10), entered.notified()).await.expect("the call reaches the tool");
        stop.send(true).unwrap();
        let told = pending.await.unwrap();
        assert!(told.starts_with("HTTP/1.1 503") && told.ends_with(r#"{"jsonrpc":"2.0","id":9,"error":{"code":-32603,"message":"Server is shutting down"}}"#), "{told}");
        tokio::time::timeout(Duration::from_secs(5), served).await.expect("the endpoint ends").unwrap();
        assert!(tokio::net::TcpStream::connect(("127.0.0.1", port)).await.is_err());
    }

    #[tokio::test]
    async fn an_owner_that_went_away_stops_the_listener() {
        let (port, stop, served, _) = endpoint().await;
        drop(stop);
        tokio::time::timeout(Duration::from_secs(5), served).await.expect("the endpoint ends").unwrap();
        assert!(tokio::net::TcpStream::connect(("127.0.0.1", port)).await.is_err());
    }
}
