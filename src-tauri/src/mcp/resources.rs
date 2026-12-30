//! [SP_MCP_02_03] Resources: the element catalogue, the open documents, the circuit of a
//! document, the example circuits of the program and the agent-format text. A resource is given
//! whole, without the size limit of a tool result ([SP_MCP_03_04]). An unknown URI — and an
//! unknown type, document or example path — is JSON-RPC −32002.
//!
//! A port of `mcp/server/src/resources.js`. The page's server read the example files with a
//! request relative to the page; the core reads them where the page's files are built into the
//! program.

use std::sync::{Arc, Mutex};

use serde_json::{json, Map, Value};

use super::catalogue::AGENT_FORMAT;
use super::clip;
use super::protocol::{RpcError, INTERNAL_ERROR, RESOURCE_NOT_FOUND};
use super::relay::operation_result;
use super::text::js_text;
use super::tools::AgentCall;

/// Reads a text file of the program by its path relative to the page; the error says why not.
pub type PackageText = Arc<dyn Fn(&str) -> Result<String, String> + Send + Sync>;

const SCHEME: &str = "circuitjs://";
// Paths of the program's files, relative to the page (the module folder of the page is circuitjs1/)
const SETUP_LIST: &str = "circuitjs1/setuplist.txt";
const CIRCUITS_DIR: &str = "circuitjs1/circuits/";
/// The page size a whole circuit is read with (the largest of getCircuit, [SP_AGA_02_05]).
const PAGE: u64 = 500;
// [SP_MCP_02_01] bounds of text of the client and of the Agent API echoed in an error
const MAX_URI_ECHO: usize = 200;
const MAX_MESSAGE_ECHO: usize = 300;

/// One example circuit of the index.
#[derive(Debug, PartialEq, Clone)]
pub struct Example {
    pub path: String,
    pub title: String,
    pub menu: String,
}

fn not_found(uri: &str) -> RpcError {
    RpcError { code: RESOURCE_NOT_FOUND, message: format!("Resource not found: {}", clip(uri, MAX_URI_ECHO)) }
}

fn failed(message: String) -> RpcError {
    RpcError { code: INTERNAL_ERROR, message }
}

/// A part of a URI with its `%XX` escapes read; None when they do not read as text (as
/// `decodeURIComponent` refuses them).
fn decoded(part: &str) -> Option<String> {
    let bytes = part.as_bytes();
    let mut out = Vec::with_capacity(bytes.len());
    let mut at = 0;
    while at < bytes.len() {
        if bytes[at] == b'%' {
            let hex = part.get(at + 1..at + 3)?;
            if !hex.bytes().all(|b| b.is_ascii_hexdigit()) {
                return None;
            }
            out.push(u8::from_str_radix(hex, 16).ok()?);
            at += 3;
        } else {
            out.push(bytes[at]);
            at += 1;
        }
    }
    String::from_utf8(out).ok()
}

/// [SP_MCP_02_03] The example index of `setuplist.txt` (the format `CircuitLoader` reads): `#`
/// a comment, `+Title` opens a submenu, `-` closes it, `[>]file.txt Title` is an example.
pub fn parse_setup_list(text: &str) -> Vec<Example> {
    let mut out = Vec::new();
    let mut menu: Vec<String> = Vec::new();
    for line in text.split(['\n', '\r']) {
        if let Some(title) = line.strip_prefix('+') {
            menu.push(title.trim().to_string());
        } else if line.starts_with('-') {
            menu.pop();
        } else if !line.is_empty() && !line.starts_with('#') {
            let Some((file, title)) = line.split_once(' ') else { continue };
            let path = file.strip_prefix('>').unwrap_or(file);
            if !file.is_empty() && !path.is_empty() {
                out.push(Example { path: path.to_string(), title: title.trim().to_string(), menu: menu.join(" / ") });
            }
        }
    }
    out
}

fn json_contents(uri: &str, value: &Value) -> Value {
    json!({ "contents": [{ "uri": uri, "mimeType": "application/json", "text": js_text(value) }] })
}

fn text_contents(uri: &str, mime: &str, text: &str) -> Value {
    json!({ "contents": [{ "uri": uri, "mimeType": mime, "text": text }] })
}

/// The handle form of a document ([SP_AGA_01_02]): `d` and a number without a leading zero.
fn is_handle(text: &str) -> bool {
    text.strip_prefix('d').is_some_and(|n| !n.is_empty() && !n.starts_with('0') && n.bytes().all(|b| b.is_ascii_digit()))
}

/// The resources of one endpoint, over the Agent API of its window and the files of the program.
pub struct Resources {
    agent: AgentCall,
    package: PackageText,
    /// The index, once read: the program's files do not change while it runs.
    examples: Mutex<Option<Arc<Vec<Example>>>>,
}

impl Resources {
    pub fn new(agent: AgentCall, package: PackageText) -> Resources {
        Resources { agent, package, examples: Mutex::new(None) }
    }

    /// The data of a call of the Agent API that succeeded; a refusal becomes a JSON-RPC error.
    async fn data(&self, uri: &str, op: &str, args: Value) -> Result<Value, RpcError> {
        let result = operation_result(op, (self.agent)(op.to_string(), args).await);
        if result.get("ok") == Some(&Value::Bool(true)) {
            return Ok(result.get("data").filter(|data| !data.is_null()).cloned().unwrap_or_else(|| json!({})));
        }
        let first = result.pointer("/issues/0");
        let text = |key: &str, default: &str| first.and_then(|issue| issue.get(key)).and_then(Value::as_str).unwrap_or(default).to_string();
        let code = text("code", "internal_error");
        // the message of an issue may echo the client's type or handle: both texts are bounded
        let message = clip(&text("message", "The Agent API rejected the call."), MAX_MESSAGE_ECHO);
        let uri = clip(uri, MAX_URI_ECHO);
        if code == "unknown_type" || code == "unknown_document" {
            return Err(RpcError { code: RESOURCE_NOT_FOUND, message: format!("Resource not found: {uri} ({message})") });
        }
        Err(failed(format!("Reading {uri} failed: {}: {message}", clip(&code, 64))))
    }

    fn example_index(&self) -> Result<Arc<Vec<Example>>, RpcError> {
        if let Some(index) = self.examples.lock().ok().and_then(|held| held.clone()) {
            return Ok(index);
        }
        let text = (self.package)(SETUP_LIST)
            .map_err(|why| failed(format!("The example index could not be read: {}", clip(&why, MAX_MESSAGE_ECHO))))?;
        let index = Arc::new(parse_setup_list(&text));
        if let Ok(mut held) = self.examples.lock() {
            *held = Some(index.clone());
        }
        Ok(index)
    }

    /// [SP_MCP_02_03] getCircuit at full detail, all pages, as a circuit that imports unchanged.
    async fn whole_circuit(&self, uri: &str, doc: &str) -> Result<Value, RpcError> {
        let mut elements: Vec<Value> = Vec::new();
        let mut first: Option<Value> = None;
        let mut offset = json!(0);
        for _ in 0..100_000 {
            let page = self.data(uri, "getCircuit", json!({ "doc": doc, "detail": "full", "offset": offset, "limit": PAGE })).await?;
            let items = page.get("elements").and_then(Value::as_array).cloned().unwrap_or_default();
            let next = page.get("nextOffset").filter(|next| !next.is_null()).cloned();
            let empty = items.is_empty();
            elements.extend(items);
            if first.is_none() {
                first = Some(page);
            }
            match next {
                Some(next) if !empty => offset = next,
                _ => break,
            }
        }
        let first = first.unwrap_or(Value::Null);
        let mut circuit = Map::new();
        circuit.insert("elements".into(), Value::Array(elements));
        for key in ["simulation", "scopes"] {
            if let Some(value) = first.get(key) {
                circuit.insert(key.into(), value.clone());
            }
        }
        // [SP_AGA_02_05] the models of the circuit (the page of offset 0), so the form imports unchanged
        if let Some(models) = first.get("models").filter(|models| models.as_array().is_some_and(|list| !list.is_empty())) {
            circuit.insert("models".into(), models.clone());
        }
        if let Some(truncated) = first.get("modelsTruncated").filter(|n| n.as_f64().is_some_and(|n| n > 0.0)) {
            circuit.insert("modelsTruncated".into(), truncated.clone());
        }
        Ok(Value::Object(circuit))
    }

    pub async fn read(&self, uri: &str) -> Result<Value, RpcError> {
        let Some(rest) = uri.strip_prefix(SCHEME) else { return Err(not_found(uri)) };
        match rest {
            "catalogue" => return Ok(json_contents(uri, &self.data(uri, "listTypes", json!({})).await?)),
            "documents" => return Ok(json_contents(uri, &self.data(uri, "listDocuments", json!({})).await?)),
            "examples" => {
                let list: Vec<Value> =
                    self.example_index()?.iter().map(|e| json!({ "path": e.path, "title": e.title, "menu": e.menu })).collect();
                return Ok(json_contents(uri, &Value::Array(list)));
            }
            "docs/agent-format" => return Ok(text_contents(uri, "text/markdown", AGENT_FORMAT)),
            _ => {}
        }
        if let Some(part) = rest.strip_prefix("catalogue/").filter(|part| !part.is_empty() && !part.contains('/')) {
            let Some(kind) = decoded(part).filter(|kind| !kind.is_empty()) else { return Err(not_found(uri)) };
            return Ok(json_contents(uri, &self.data(uri, "describeType", json!({ "type": kind })).await?));
        }
        if let Some(part) = rest.strip_prefix("documents/").and_then(|rest| rest.strip_suffix("/circuit")).filter(|part| !part.is_empty() && !part.contains('/'))
        {
            // the handle form; anything else names no document
            let Some(doc) = decoded(part).filter(|doc| is_handle(doc)) else { return Err(not_found(uri)) };
            return Ok(json_contents(uri, &self.whole_circuit(uri, &doc).await?));
        }
        if let Some(part) = rest.strip_prefix("examples/").filter(|part| !part.is_empty() && !part.contains(['\n', '\r', '\u{2028}', '\u{2029}'])) {
            // only the files the index lists: no other file of the program is readable
            let index = self.example_index()?;
            let Some(entry) = decoded(part).and_then(|path| index.iter().find(|e| e.path == path)) else { return Err(not_found(uri)) };
            let text = (self.package)(&format!("{CIRCUITS_DIR}{}", entry.path)).map_err(|why| {
                failed(format!("Example {} could not be read: {}", clip(&entry.path, MAX_URI_ECHO), clip(&why, MAX_MESSAGE_ECHO)))
            })?;
            return Ok(text_contents(uri, "text/plain", &text));
        }
        Err(not_found(uri))
    }
}

#[cfg(test)]
mod tests {
    use super::*;
    use crate::mcp::relay::Failure;

    const LIST: &str = "# comment\n+Basics\nlrc.txt LRC Circuit\n>ohms.txt Ohm's Law\n+Filters\nfilt-lopass.txt  Low-pass \n-\n-\nnotitle\n\n-\nzz/deep.txt Deep One\r\n";

    type Calls = Arc<Mutex<Vec<(String, Value)>>>;

    fn resources(answer: impl Fn(&str, &Value) -> Result<Value, Failure> + Send + Sync + 'static) -> (Resources, Calls) {
        let calls: Calls = Arc::new(Mutex::new(Vec::new()));
        let seen = calls.clone();
        let agent: AgentCall = Arc::new(move |op, args| {
            let answer = answer(&op, &args);
            seen.lock().unwrap().push((op, args));
            Box::pin(async move { answer })
        });
        let package: PackageText = Arc::new(|path| match path {
            "circuitjs1/setuplist.txt" => Ok(LIST.to_string()),
            "circuitjs1/circuits/lrc.txt" => Ok("$ 1 0.000005\nr 0 0 1 1 0 10\n".to_string()),
            other => Err(format!("the program has no file {other}")),
        });
        (Resources::new(agent, package), calls)
    }

    fn ok(data: Value) -> Result<Value, Failure> {
        Ok(json!({ "ok": true, "data": data, "issues": [], "truncatedIssues": 0 }))
    }

    fn refused(code: &str, message: &str) -> Result<Value, Failure> {
        Ok(json!({ "ok": false, "issues": [{ "code": code, "severity": "error", "message": message, "hint": "h", "key": "k" }], "truncatedIssues": 0 }))
    }

    fn text_of(contents: &Value) -> &str {
        contents["contents"][0]["text"].as_str().unwrap()
    }

    #[test]
    fn the_example_index_reads_menus_the_default_mark_and_comments() {
        let example = |path: &str, title: &str, menu: &str| Example { path: path.into(), title: title.into(), menu: menu.into() };
        assert_eq!(
            parse_setup_list(LIST),
            [
                example("lrc.txt", "LRC Circuit", "Basics"),
                example("ohms.txt", "Ohm's Law", "Basics"),
                example("filt-lopass.txt", "Low-pass", "Basics / Filters"),
                example("zz/deep.txt", "Deep One", ""),
            ]
        );
        assert_eq!(parse_setup_list("> title\n x y\n"), []);
    }

    #[test]
    fn escapes_of_a_uri_part_read_or_are_refused() {
        assert_eq!(decoded("a%20b%D0%B6"), Some("a bж".to_string()));
        assert_eq!(decoded("plain"), Some("plain".to_string()));
        for bad in ["%", "%2", "%zz", "%+1", "%FF", "a%E0%A4"] {
            assert_eq!(decoded(bad), None, "{bad}");
        }
    }

    #[tokio::test]
    async fn fixed_resources_and_one_type_are_read_through_the_agent_api() {
        let (r, calls) = resources(|op, args| match op {
            "listTypes" => ok(json!({ "types": [{ "type": "Resistor" }] })),
            "listDocuments" => ok(json!({ "documents": [] })),
            "describeType" if args["type"] == "Res istor" => ok(json!({ "type": "Resistor", "defaultSize": 0.5 })),
            _ => refused("unknown_type", "No element type 'x'."),
        });
        let read = r.read("circuitjs://catalogue").await.unwrap();
        assert_eq!(read, json!({ "contents": [{ "uri": "circuitjs://catalogue", "mimeType": "application/json", "text": r#"{"types":[{"type":"Resistor"}]}"# }] }));
        assert_eq!(text_of(&r.read("circuitjs://documents").await.unwrap()), r#"{"documents":[]}"#);
        assert_eq!(text_of(&r.read("circuitjs://catalogue/Res%20istor").await.unwrap()), r#"{"type":"Resistor","defaultSize":0.5}"#);
        let unknown = r.read("circuitjs://catalogue/x").await.unwrap_err();
        assert_eq!((unknown.code, unknown.message.as_str()), (RESOURCE_NOT_FOUND, "Resource not found: circuitjs://catalogue/x (No element type 'x'.)"));
        let ops: Vec<(String, Value)> = calls.lock().unwrap().clone();
        assert_eq!(ops[2], ("describeType".to_string(), json!({ "type": "Res istor" })));
        assert_eq!(ops.len(), 4);
    }

    #[tokio::test]
    async fn what_names_no_resource_is_not_found_and_asks_nothing() {
        let (r, calls) = resources(|_, _| ok(json!({})));
        let long = format!("circuitjs://nope/{}", "u".repeat(400));
        for uri in [
            "http://catalogue",
            "circuitjs://",
            "circuitjs://catalogue/",
            "circuitjs://catalogue/a/b",
            "circuitjs://catalogue/%zz",
            "circuitjs://documents/d1",
            "circuitjs://documents/x1/circuit",
            "circuitjs://documents/d01/circuit",
            "circuitjs://documents/d/circuit",
            "circuitjs://documents/d1/circuit/more",
            "circuitjs://examples/",
            "circuitjs://examples/nope.txt",
            "circuitjs://examples/../setuplist.txt",
            "circuitjs://examples/lrc.txt%0A",
            "circuitjs://docs/agent-format/x",
            long.as_str(),
        ] {
            let refusal = r.read(uri).await.expect_err(uri);
            assert_eq!(refusal.code, RESOURCE_NOT_FOUND, "{uri}");
            assert_eq!(refusal.message, format!("Resource not found: {}", clip(uri, 200)), "{uri}");
        }
        assert!(calls.lock().unwrap().is_empty());
    }

    #[tokio::test]
    async fn examples_and_the_agent_format_come_from_the_program() {
        let (r, _) = resources(|_, _| ok(json!({})));
        assert_eq!(
            text_of(&r.read("circuitjs://examples").await.unwrap()),
            r#"[{"path":"lrc.txt","title":"LRC Circuit","menu":"Basics"},{"path":"ohms.txt","title":"Ohm's Law","menu":"Basics"},{"path":"filt-lopass.txt","title":"Low-pass","menu":"Basics / Filters"},{"path":"zz/deep.txt","title":"Deep One","menu":""}]"#
        );
        let example = r.read("circuitjs://examples/lrc.txt").await.unwrap();
        assert_eq!(example["contents"][0], json!({ "uri": "circuitjs://examples/lrc.txt", "mimeType": "text/plain", "text": "$ 1 0.000005\nr 0 0 1 1 0 10\n" }));
        // listed, but the program does not hold the file
        let missing = r.read("circuitjs://examples/zz%2Fdeep.txt").await.unwrap_err();
        assert_eq!(
            (missing.code, missing.message.as_str()),
            (INTERNAL_ERROR, "Example zz/deep.txt could not be read: the program has no file circuitjs1/circuits/zz/deep.txt")
        );
        let format = r.read("circuitjs://docs/agent-format").await.unwrap();
        assert_eq!(format["contents"][0]["mimeType"], "text/markdown");
        assert_eq!(text_of(&format), AGENT_FORMAT);
    }

    #[tokio::test]
    async fn the_circuit_of_a_document_is_read_page_by_page() {
        let (r, calls) = resources(|_, args| {
            let offset = args["offset"].as_u64().unwrap();
            let mut data = json!({ "elements": [{ "id": format!("R{offset}") }], "total": 3, "simulation": { "timeStep": 0.000005 }, "scopes": [] });
            if offset == 0 {
                data["models"] = json!([{ "kind": "diode", "name": "D" }]);
                data["modelsTruncated"] = json!(2);
            }
            if offset < 1000 {
                data["nextOffset"] = json!(offset + 500);
            }
            ok(data)
        });
        let circuit = r.read("circuitjs://documents/d12/circuit").await.unwrap();
        assert_eq!(
            text_of(&circuit),
            r#"{"elements":[{"id":"R0"},{"id":"R500"},{"id":"R1000"}],"simulation":{"timeStep":0.000005},"scopes":[],"models":[{"kind":"diode","name":"D"}],"modelsTruncated":2}"#
        );
        let made = calls.lock().unwrap().clone();
        assert_eq!(made.len(), 3);
        assert_eq!(made[1], ("getCircuit".to_string(), json!({ "doc": "d12", "detail": "full", "offset": 500, "limit": 500 })));
    }

    #[tokio::test]
    async fn a_refusal_of_the_agent_api_is_an_error_of_the_request() {
        let (r, _) = resources(|_, _| refused("unknown_document", "No document 'd9'."));
        let unknown = r.read("circuitjs://documents/d9/circuit").await.unwrap_err();
        assert_eq!((unknown.code, unknown.message.as_str()), (RESOURCE_NOT_FOUND, "Resource not found: circuitjs://documents/d9/circuit (No document 'd9'.)"));

        let (r, _) = resources(|_, _| refused("document_busy", &"m".repeat(400)));
        let busy = r.read("circuitjs://documents").await.unwrap_err();
        assert_eq!(busy.code, INTERNAL_ERROR);
        assert_eq!(busy.message, format!("Reading circuitjs://documents failed: document_busy: {}…", "m".repeat(300)));

        let (r, _) = resources(|_, _| Err(Failure::Loading));
        let loading = r.read("circuitjs://catalogue").await.unwrap_err();
        assert_eq!((loading.code, loading.message.as_str()), (INTERNAL_ERROR, "Reading circuitjs://catalogue failed: internal_error: the window is loading"));

        let (r, _) = resources(|_, _| Ok(json!({ "ok": false, "issues": [] })));
        let bare = r.read("circuitjs://catalogue").await.unwrap_err();
        assert_eq!(bare.message, "Reading circuitjs://catalogue failed: internal_error: The Agent API rejected the call.");
    }
}
