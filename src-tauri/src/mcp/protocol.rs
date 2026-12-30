//! [SP_MCP_02_01] [PL_DSH_DEC_01] The protocol layer of an endpoint: one JSON-RPC message in, its
//! single response out, with no protocol session. It answers what `mcp/server/src/protocol.js`
//! answers with the SDK behind it — the checks of a request object, the parameters of the
//! methods served, `initialize` for the two revisions, `ping`, the tool and resource methods —
//! and every request gets exactly one reply: a backstop ends one that got none.

use std::future::Future;
use std::pin::Pin;
use std::sync::atomic::{AtomicBool, AtomicU64, Ordering};
use std::sync::Arc;
use std::time::Duration;

use serde_json::{json, Map, Value};

use super::{clip, PROTOCOL_REVISIONS};

pub const PARSE_ERROR: i64 = -32700;
pub const INVALID_REQUEST: i64 = -32600;
pub const METHOD_NOT_FOUND: i64 = -32601;
pub const INVALID_PARAMS: i64 = -32602;
pub const INTERNAL_ERROR: i64 = -32603;
/// JSON-RPC error code of an unknown resource URI ([SP_MCP_02_03]).
pub const RESOURCE_NOT_FOUND: i64 = -32002;

/// Backstop for a request that is never answered: longer than the longest legitimate call (a
/// run with its 120 s budget, queued behind other slices) and than the limit of the relay.
pub const PENDING_TIMEOUT: Duration = Duration::from_secs(200);

/// The largest integer a script reads exactly; an `id` or a progress token beyond it is not one.
const SAFE_INTEGER: f64 = 9_007_199_254_740_991.0;

pub const SHUTTING_DOWN: &str = "Server is shutting down";

/// A JSON-RPC error a handler ends a request with.
#[derive(Debug, PartialEq)]
pub struct RpcError {
    pub code: i64,
    pub message: String,
}

impl RpcError {
    pub fn invalid_params(message: impl Into<String>) -> RpcError {
        RpcError { code: INVALID_PARAMS, message: message.into() }
    }
}

pub type Answer = Pin<Box<dyn Future<Output = Result<Value, RpcError>> + Send>>;

/// The tools of an endpoint ([SP_MCP_02_02]).
pub trait Catalogue: Send + Sync + 'static {
    /// The descriptors `tools/list` gives.
    fn list(&self) -> Value;
    /// One call: the tool result, or the error of a request that names no tool or bad arguments.
    fn call(&self, name: String, arguments: Value) -> Answer;
    /// The descriptors `resources/list` gives.
    fn resources(&self) -> Value {
        json!([])
    }
    /// The descriptors `resources/templates/list` gives.
    fn templates(&self) -> Value {
        json!([])
    }
    /// One read: the contents of the resource, or the error of a URI that names none.
    fn read(&self, uri: String) -> Answer {
        Box::pin(async move { Err(RpcError { code: RESOURCE_NOT_FOUND, message: format!("Resource not found: {}", clip(&uri, 200)) }) })
    }
}

pub fn error_response(id: &Value, code: i64, message: &str) -> Value {
    json!({ "jsonrpc": "2.0", "id": id, "error": { "code": code, "message": message } })
}

fn is_safe_integer(value: &Value) -> bool {
    value.as_f64().is_some_and(|f| f.fract() == 0.0 && f.abs() <= SAFE_INTEGER)
}

fn is_id(value: &Value) -> bool {
    value.is_string() || is_safe_integer(value)
}

/// Whether the message is a JSON-RPC 2.0 request object as the SDK reads one: `jsonrpc`, `id`
/// (a string or an integer), `method`, an optional object `params` whose `_meta`, when given, is
/// an object; no other key.
pub fn is_request_object(message: &Value) -> bool {
    let Some(object) = message.as_object() else {
        return false;
    };
    if object.keys().any(|k| !matches!(k.as_str(), "jsonrpc" | "id" | "method" | "params")) {
        return false;
    }
    if object.get("jsonrpc").and_then(Value::as_str) != Some("2.0") || !object.get("id").is_some_and(is_id) {
        return false;
    }
    if !object.get("method").is_some_and(Value::is_string) {
        return false;
    }
    match object.get("params") {
        None => true,
        Some(Value::Object(params)) => match params.get("_meta") {
            None => true,
            Some(Value::Object(meta)) => meta.get("progressToken").is_none_or(is_id),
            Some(_) => false,
        },
        Some(_) => false,
    }
}

fn received(value: Option<&Value>) -> &'static str {
    match value {
        None => "undefined",
        Some(Value::Null) => "null",
        Some(Value::Array(_)) => "array",
        Some(Value::Object(_)) => "object",
        Some(Value::Number(_)) => "number",
        Some(Value::String(_)) => "string",
        Some(Value::Bool(_)) => "boolean",
    }
}

/// The checks of one method's parameters: each issue is the place and what was expected there.
struct Issues(Vec<String>);

impl Issues {
    fn expect(&mut self, at: &str, kind: &str, value: Option<&Value>, fits: bool) {
        if !fits {
            self.0.push(format!("{at} (expected {kind}, received {})", received(value)));
        }
    }

    fn text(&mut self, holder: &Map<String, Value>, at: &str, key: &str, required: bool) {
        let value = holder.get(key);
        self.expect(&format!("{at}.{key}"), "string", value, value.map_or(!required, Value::is_string));
    }
}

/// [SP_MCP_03_03] The parameters of the methods served, checked before a handler sees them; the
/// answer of a failed check, none when they fit or the method is not one of them.
fn check_params(id: &Value, method: &str, params: Option<&Value>) -> Option<Value> {
    let object = params.and_then(Value::as_object);
    let mut issues = Issues(Vec::new());
    let needs_params = matches!(method, "initialize" | "tools/call" | "resources/read");
    if needs_params && object.is_none() {
        issues.expect("params", "object", params, false);
    }
    if let Some(p) = object {
        match method {
            "initialize" => {
                issues.text(p, "params", "protocolVersion", true);
                issues.expect("params.capabilities", "object", p.get("capabilities"), p.get("capabilities").is_some_and(Value::is_object));
                match p.get("clientInfo") {
                    Some(Value::Object(info)) => {
                        issues.text(info, "params.clientInfo", "name", true);
                        issues.text(info, "params.clientInfo", "version", true);
                    }
                    other => issues.expect("params.clientInfo", "object", other, false),
                }
            }
            "tools/call" => {
                issues.text(p, "params", "name", true);
                let arguments = p.get("arguments");
                issues.expect("params.arguments", "record", arguments, arguments.is_none_or(Value::is_object));
            }
            "resources/read" => issues.text(p, "params", "uri", true),
            "tools/list" | "resources/list" | "resources/templates/list" => issues.text(p, "params", "cursor", false),
            _ => {}
        }
    }
    if issues.0.is_empty() {
        return None;
    }
    let shown: Vec<String> = issues.0.into_iter().take(3).collect();
    let message = format!("Invalid params for {method}: {}", clip(&shown.join("; "), 300));
    Some(error_response(id, INVALID_PARAMS, &message))
}

/// The protocol layer of one endpoint.
pub struct Protocol {
    app_version: String,
    instructions: String,
    catalogue: Arc<dyn Catalogue>,
    tool_calls: AtomicU64,
    closed: AtomicBool,
}

impl Protocol {
    pub fn new(app_version: &str, instructions: String, catalogue: Arc<dyn Catalogue>) -> Protocol {
        Protocol {
            app_version: app_version.to_string(),
            instructions,
            catalogue,
            tool_calls: AtomicU64::new(0),
            closed: AtomicBool::new(false),
        }
    }

    /// [SP_DSH_01_06] `toolCalls`: the `tools/call` requests handled since the endpoint started.
    pub fn tool_calls(&self) -> u64 {
        self.tool_calls.load(Ordering::SeqCst)
    }

    /// The endpoint stops: a request that still arrives is told so.
    pub fn close(&self) {
        self.closed.store(true, Ordering::SeqCst);
    }

    /// One message of a client. A request — it has an `id` — gets its response; a notification
    /// gets none: `notifications/cancelled` is dropped with the rest, a call cannot be
    /// cancelled ([SP_MCP_DEC_02]).
    pub async fn dispatch(&self, message: Value) -> Option<Value> {
        let id = message.get("id")?.clone();
        let well_formed = is_request_object(&message);
        let method = message.get("method").and_then(Value::as_str).unwrap_or_default();
        let params = message.get("params");
        if well_formed {
            if let Some(invalid) = check_params(&id, method, params) {
                return Some(invalid);
            }
        }
        if self.closed.load(Ordering::SeqCst) {
            return Some(error_response(&id, INTERNAL_ERROR, SHUTTING_DOWN));
        }
        if !well_formed {
            return Some(error_response(
                &id,
                INVALID_REQUEST,
                "Invalid Request: not a JSON-RPC 2.0 request object (jsonrpc, id, method, optional object params; no other keys)",
            ));
        }
        let handled = tokio::time::timeout(PENDING_TIMEOUT, self.handle(method, params)).await;
        Some(match handled {
            Ok(Ok(result)) => json!({ "jsonrpc": "2.0", "id": id, "result": result }),
            Ok(Err(error)) => error_response(&id, error.code, &error.message),
            Err(_) => error_response(
                &id,
                INTERNAL_ERROR,
                &format!("Internal error: no response within {} s", PENDING_TIMEOUT.as_secs()),
            ),
        })
    }

    async fn handle(&self, method: &str, params: Option<&Value>) -> Result<Value, RpcError> {
        let param = |key: &str| params.and_then(|p| p.get(key));
        match method {
            "initialize" => {
                // the requested revision when it is served, else the latest
                let requested = param("protocolVersion").and_then(Value::as_str).unwrap_or_default();
                let revision = if PROTOCOL_REVISIONS.contains(&requested) { requested } else { PROTOCOL_REVISIONS[0] };
                Ok(json!({
                    "protocolVersion": revision,
                    "capabilities": {
                        "tools": { "listChanged": false },
                        "resources": { "listChanged": false, "subscribe": false }
                    },
                    "serverInfo": { "name": "circuitjs1", "version": self.app_version },
                    "instructions": self.instructions,
                }))
            }
            "ping" => Ok(json!({})),
            "tools/list" => Ok(json!({ "tools": self.catalogue.list() })),
            "tools/call" => {
                if param("task").is_some() {
                    return Err(RpcError {
                        code: INTERNAL_ERROR,
                        message: "Server does not support task creation (required for tools/call)".to_string(),
                    });
                }
                let name = param("name").and_then(Value::as_str).unwrap_or_default().to_string();
                let arguments = param("arguments").cloned().unwrap_or_else(|| json!({}));
                let answer = self.catalogue.call(name, arguments).await;
                self.tool_calls.fetch_add(1, Ordering::SeqCst);
                answer
            }
            "resources/list" => Ok(json!({ "resources": self.catalogue.resources() })),
            "resources/templates/list" => Ok(json!({ "resourceTemplates": self.catalogue.templates() })),
            "resources/read" => {
                let uri = param("uri").and_then(Value::as_str).unwrap_or_default().to_string();
                self.catalogue.read(uri).await
            }
            _ => Err(RpcError { code: METHOD_NOT_FOUND, message: "Method not found".to_string() }),
        }
    }
}

#[cfg(test)]
mod tests {
    use super::*;

    struct NoTools;

    impl Catalogue for NoTools {
        fn list(&self) -> Value {
            json!([])
        }

        fn call(&self, name: String, _arguments: Value) -> Answer {
            Box::pin(async move { Err(RpcError::invalid_params(format!("Unknown tool: {}", clip(&name, 64)))) })
        }
    }

    fn protocol() -> Protocol {
        Protocol::new("9.9", "the instructions".to_string(), Arc::new(NoTools))
    }

    async fn said(protocol: &Protocol, message: Value) -> Value {
        protocol.dispatch(message).await.expect("a request is answered")
    }

    fn request(method: &str, params: Value) -> Value {
        json!({ "jsonrpc": "2.0", "id": 1, "method": method, "params": params })
    }

    fn error_of(response: &Value) -> (i64, &str) {
        (response["error"]["code"].as_i64().expect("an error code"), response["error"]["message"].as_str().expect("a message"))
    }

    // The cases and the expected answers were recorded from mcp/server/src/protocol.js with the
    // SDK behind it (2026-12-30).

    #[test]
    fn a_request_object_is_told_as_the_sdk_tells_it() {
        let fits = |text: &str| is_request_object(&serde_json::from_str(text).unwrap());
        assert!(fits(r#"{"jsonrpc":"2.0","id":1,"method":"ping"}"#));
        assert!(fits(r#"{"jsonrpc":"2.0","id":"a","method":"ping","params":{}}"#));
        assert!(fits(r#"{"jsonrpc":"2.0","id":1,"method":"ping","params":{"_meta":{"a":1},"x":2}}"#));
        assert!(fits(r#"{"jsonrpc":"2.0","id":1,"method":""}"#));
        assert!(fits(r#"{"jsonrpc":"2.0","id":-3,"method":"x"}"#));
        for other in [
            r#"{"jsonrpc":"2.0","id":1.5,"method":"ping"}"#,
            r#"{"jsonrpc":"2.0","id":1,"method":"ping","params":[]}"#,
            r#"{"jsonrpc":"2.0","id":1,"method":"ping","params":{"_meta":"x"}}"#,
            r#"{"jsonrpc":"2.0","id":1,"method":"ping","params":{"_meta":{"progressToken":{}}}}"#,
            r#"{"jsonrpc":"2.0","id":1,"method":"ping","params":{"_meta":{"progressToken":1.5}}}"#,
            r#"{"jsonrpc":"2.0","id":1,"method":"ping","extra":1}"#,
            r#"{"jsonrpc":"2.0","id":100000000000000000000,"method":"x"}"#,
            r#"{"jsonrpc":"2.0","id":1,"method":"ping","params":{"_meta":null}}"#,
            r#"{"jsonrpc":"2.0","id":1,"method":"ping","params":null}"#,
            r#"{"jsonrpc":"1.0","id":1,"method":"ping"}"#,
            r#"{"jsonrpc":"2.0","id":1}"#,
            r#"[]"#,
        ] {
            assert!(!fits(other), "{other}");
        }
    }

    #[tokio::test]
    async fn initialize_answers_with_a_served_revision() {
        let p = protocol();
        let init = |version: Value| request("initialize", json!({"protocolVersion": version, "capabilities": {}, "clientInfo": {"name": "a", "version": "1"}}));
        let answer = said(&p, init(json!("2025-06-18"))).await;
        assert_eq!(
            answer.to_string(),
            r#"{"jsonrpc":"2.0","id":1,"result":{"protocolVersion":"2025-06-18","capabilities":{"tools":{"listChanged":false},"resources":{"listChanged":false,"subscribe":false}},"serverInfo":{"name":"circuitjs1","version":"9.9"},"instructions":"the instructions"}}"#
        );
        assert_eq!(said(&p, init(json!("2025-11-25"))).await["result"]["protocolVersion"], "2025-11-25");
        assert_eq!(said(&p, init(json!("2024-11-05"))).await["result"]["protocolVersion"], "2025-11-25");
    }

    #[tokio::test]
    async fn bad_parameters_are_named() {
        let p = protocol();
        let info = json!({"name": "a", "version": "1"});
        for (message, expected) in [
            (json!({"jsonrpc": "2.0", "id": 1, "method": "initialize"}), "Invalid params for initialize: params (expected object, received undefined)"),
            (
                request("initialize", json!({})),
                "Invalid params for initialize: params.protocolVersion (expected string, received undefined); params.capabilities (expected object, received undefined); params.clientInfo (expected object, received undefined)",
            ),
            (
                request("initialize", json!({"protocolVersion": 123, "capabilities": {}, "clientInfo": info})),
                "Invalid params for initialize: params.protocolVersion (expected string, received number)",
            ),
            (
                request("initialize", json!({"protocolVersion": "x", "capabilities": 1, "clientInfo": info})),
                "Invalid params for initialize: params.capabilities (expected object, received number)",
            ),
            (
                request("initialize", json!({"protocolVersion": "x", "capabilities": {}, "clientInfo": {"name": "a"}})),
                "Invalid params for initialize: params.clientInfo.version (expected string, received undefined)",
            ),
            (
                request("initialize", json!({"protocolVersion": "x", "capabilities": {}, "clientInfo": {"name": 1, "version": 2}})),
                "Invalid params for initialize: params.clientInfo.name (expected string, received number); params.clientInfo.version (expected string, received number)",
            ),
            (request("resources/read", json!({})), "Invalid params for resources/read: params.uri (expected string, received undefined)"),
            (request("resources/read", json!({"uri": 5})), "Invalid params for resources/read: params.uri (expected string, received number)"),
            (json!({"jsonrpc": "2.0", "id": 1, "method": "resources/read"}), "Invalid params for resources/read: params (expected object, received undefined)"),
            (request("tools/call", json!({"arguments": {}})), "Invalid params for tools/call: params.name (expected string, received undefined)"),
            (request("tools/call", json!({"name": "x", "arguments": []})), "Invalid params for tools/call: params.arguments (expected record, received array)"),
            (request("tools/call", json!({"name": "x", "arguments": 5})), "Invalid params for tools/call: params.arguments (expected record, received number)"),
            (request("tools/list", json!({"cursor": 5})), "Invalid params for tools/list: params.cursor (expected string, received number)"),
        ] {
            let answer = said(&p, message).await;
            assert_eq!(error_of(&answer), (INVALID_PARAMS, expected));
            assert_eq!(answer["id"], 1);
        }
        assert_eq!(p.tool_calls(), 0);
    }

    #[tokio::test]
    async fn the_methods_served_answer_and_the_others_are_not_found() {
        let p = protocol();
        assert_eq!(said(&p, request("ping", json!({"x": 1}))).await["result"], json!({}));
        assert_eq!(said(&p, request("tools/list", json!({"cursor": "x"}))).await["result"], json!({"tools": []}));
        assert_eq!(said(&p, json!({"jsonrpc": "2.0", "id": "a", "method": "resources/list"})).await, json!({"jsonrpc": "2.0", "id": "a", "result": {"resources": []}}));
        assert_eq!(said(&p, request("resources/templates/list", json!({}))).await["result"], json!({"resourceTemplates": []}));
        assert_eq!(error_of(&said(&p, request("resources/read", json!({"uri": "circuitjs://nope"}))).await), (RESOURCE_NOT_FOUND, "Resource not found: circuitjs://nope"));
        for method in ["nope/nope", "prompts/list", "logging/setLevel", "completion/complete", "resources/subscribe"] {
            assert_eq!(error_of(&said(&p, request(method, json!({}))).await), (METHOD_NOT_FOUND, "Method not found"), "{method}");
        }
    }

    #[tokio::test]
    async fn a_tool_call_is_counted_whatever_its_end() {
        let p = protocol();
        assert_eq!(error_of(&said(&p, request("tools/call", json!({"name": "circuit_nope"}))).await), (INVALID_PARAMS, "Unknown tool: circuit_nope"));
        assert_eq!(p.tool_calls(), 1);
        let task = said(&p, request("tools/call", json!({"name": "x", "arguments": {}, "task": {}}))).await;
        assert_eq!(error_of(&task), (INTERNAL_ERROR, "Server does not support task creation (required for tools/call)"));
    }

    #[tokio::test]
    async fn what_is_no_request_object_is_refused_and_a_notification_gets_nothing() {
        let p = protocol();
        let extra = said(&p, json!({"jsonrpc": "2.0", "id": 11, "method": "ping", "extra": 1})).await;
        assert_eq!(extra["error"]["code"], INVALID_REQUEST);
        assert_eq!(extra["id"], 11);
        assert_eq!(p.dispatch(json!({"jsonrpc": "2.0", "method": "notifications/initialized"})).await, None);
        assert_eq!(p.dispatch(json!({"jsonrpc": "2.0", "method": "notifications/cancelled", "params": {"requestId": 1}})).await, None);
    }

    #[tokio::test]
    async fn a_closed_layer_says_so() {
        let p = protocol();
        p.close();
        assert_eq!(error_of(&said(&p, json!({"jsonrpc": "2.0", "id": 1, "method": "ping"})).await), (INTERNAL_ERROR, SHUTTING_DOWN));
        assert_eq!(p.dispatch(json!({"jsonrpc": "2.0", "method": "notifications/initialized"})).await, None);
    }
}
