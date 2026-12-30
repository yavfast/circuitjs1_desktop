//! [SP_MCP_02_02] The tools of an endpoint. A tool validates its arguments ([SP_MCP_03_02]),
//! maps them to one contract of the Agent API with the argument names unchanged, calls it
//! through the relay and gives the OperationResult as the tool result ([SP_MCP_01_04]). Tools add
//! no circuit logic.
//!
//! [PL_DSH] Phase 7 ends with the catalogue of one tool, `circuit_documents` — enough to prove
//! the path from a client to the page and back; the other tools, the tool names in hints, the
//! size limit of a result and the resources come with Phase 8.

use std::future::Future;
use std::pin::Pin;
use std::sync::Arc;

use serde_json::{json, Map, Value};

use super::clip;
use super::protocol::{Answer, Catalogue, RpcError};
use super::relay::{operation_result, Failure};
use super::text::js_text;
use super::validate::validate;
use crate::logs;

/// The descriptor of `circuit_documents`, written from the catalogue of the page's server
/// (`descriptors()` of `mcp/server/src/tools.js`).
const CIRCUIT_DOCUMENTS: &str = include_str!("../../catalogue/circuit_documents.json");

/// One call of the Agent API of the endpoint's window: the contract, its arguments.
pub type AgentCall = Arc<dyn Fn(String, Value) -> Pin<Box<dyn Future<Output = Result<Value, Failure>> + Send>> + Send + Sync>;

/// One action of a tool that routes by `action`: the contract, the arguments it takes beside
/// `doc`, and those it needs.
struct Route {
    action: &'static str,
    op: &'static str,
    keys: &'static [&'static str],
    required: &'static [&'static str],
}

const DOCUMENT_ROUTES: [Route; 4] = [
    Route { action: "list", op: "listDocuments", keys: &[], required: &[] },
    Route { action: "create", op: "createDocument", keys: &["title", "activate"], required: &[] },
    Route { action: "activate", op: "activateDocument", keys: &[], required: &["doc"] },
    Route { action: "close", op: "closeDocument", keys: &["discardChanges"], required: &["doc"] },
];

fn invalid_arguments(tool: &str, field: &str, problem: &str) -> RpcError {
    RpcError::invalid_params(format!("Invalid arguments for tool {tool}: {field} {problem}"))
}

/// Routes a tool by its `action`: refuses an argument the action does not take and a missing
/// one it needs, both naming the field; gives the contract and its arguments.
fn route(tool: &str, args: &Map<String, Value>, routes: &[Route]) -> Result<(&'static str, Value), RpcError> {
    let action = args.get("action").and_then(Value::as_str).unwrap_or_default();
    let Some(chosen) = routes.iter().find(|r| r.action == action) else {
        // the schema's enum names the actions; an action outside it does not come this far
        return Err(invalid_arguments(tool, "action", "names no action of this tool"));
    };
    for key in args.keys() {
        if key != "doc" && key != "action" && !chosen.keys.contains(&key.as_str()) {
            let takers: Vec<&str> = routes.iter().filter(|r| r.keys.contains(&key.as_str())).map(|r| r.action).collect();
            let used_by = if takers.is_empty() { String::new() } else { format!(" (used by: {})", takers.join(", ")) };
            return Err(invalid_arguments(tool, &clip(key, 60), &format!("does not apply to action \"{action}\"{used_by}")));
        }
    }
    for key in chosen.required {
        if !args.contains_key(*key) {
            return Err(invalid_arguments(tool, key, &format!("is required for action \"{action}\"")));
        }
    }
    let mut out = Map::new();
    for key in ["doc"].iter().chain(chosen.keys) {
        if let Some(value) = args.get(*key) {
            out.insert((*key).to_string(), value.clone());
        }
    }
    Ok((chosen.op, Value::Object(out)))
}

/// [SP_MCP_01_04] The tool result of an OperationResult: the result as structured content and
/// as compact JSON text; an error exactly when `ok` is not true.
pub fn tool_result(result: Value) -> Value {
    let is_error = result.get("ok") != Some(&Value::Bool(true));
    json!({
        "content": [{ "type": "text", "text": js_text(&result) }],
        "structuredContent": result,
        "isError": is_error
    })
}

/// The tools of one endpoint, over the Agent API of its window.
pub struct Tools {
    descriptors: Vec<Value>,
    agent: AgentCall,
}

impl Tools {
    pub fn new(agent: AgentCall) -> Tools {
        // the text is part of the program: a failure to read it is a defect a test finds
        let documents = serde_json::from_str(CIRCUIT_DOCUMENTS).unwrap_or(Value::Null);
        Tools { descriptors: vec![documents], agent }
    }

    /// Validates and maps the arguments of a call: the contract and its arguments.
    fn plan(&self, name: &str, arguments: &Value) -> Result<(&'static str, Value), RpcError> {
        let Some(tool) = self.descriptors.iter().find(|d| d.get("name").and_then(Value::as_str) == Some(name)) else {
            return Err(RpcError::invalid_params(format!("Unknown tool: {}", clip(name, 64))));
        };
        if let Some(violation) = validate(&tool["inputSchema"], arguments, "") {
            return Err(invalid_arguments(name, &violation.path, &violation.message));
        }
        let empty = Map::new();
        route(name, arguments.as_object().unwrap_or(&empty), &DOCUMENT_ROUTES)
    }
}

impl Catalogue for Tools {
    fn list(&self) -> Value {
        Value::Array(self.descriptors.clone())
    }

    fn call(&self, name: String, arguments: Value) -> Answer {
        let planned = self.plan(&name, &arguments);
        let agent = self.agent.clone();
        Box::pin(async move {
            let (op, args) = planned?;
            let outcome = agent(op.to_string(), args).await;
            if outcome == Err(Failure::Closed) {
                // the endpoint has answered the request itself; only the log gets this
                logs::info(&format!("MCP tool {name}: {}", Failure::Closed.text()));
            }
            Ok(tool_result(operation_result(op, outcome)))
        })
    }
}

#[cfg(test)]
mod tests {
    use super::*;
    use std::sync::Mutex;

    fn tools(answer: Result<Value, Failure>) -> (Tools, Arc<Mutex<Vec<(String, Value)>>>) {
        let calls = Arc::new(Mutex::new(Vec::new()));
        let seen = calls.clone();
        let agent: AgentCall = Arc::new(move |op, args| {
            seen.lock().unwrap().push((op, args));
            let answer = match &answer {
                Ok(value) => Ok(value.clone()),
                Err(_) => Err(Failure::Loading),
            };
            Box::pin(async move { answer })
        });
        (Tools::new(agent), calls)
    }

    #[test]
    fn the_descriptor_is_the_one_of_the_page_s_server() {
        let (tools, _) = tools(Ok(json!({})));
        let list = tools.list();
        assert_eq!(list.as_array().map(Vec::len), Some(1));
        let tool = &list[0];
        assert_eq!(tool["name"], "circuit_documents");
        assert_eq!(tool["inputSchema"]["required"], json!(["action"]));
        assert_eq!(tool["inputSchema"]["additionalProperties"], false);
        assert_eq!(tool["annotations"]["destructiveHint"], true);
        let keys: Vec<&str> = tool.as_object().unwrap().keys().map(String::as_str).collect();
        assert_eq!(keys, ["name", "title", "description", "inputSchema", "outputSchema", "annotations"]);
    }

    #[tokio::test]
    async fn a_call_reaches_one_contract_with_its_arguments() {
        let (tools, calls) = tools(Ok(json!({"ok": true, "data": {"documents": []}, "issues": []})));
        let answer = tools.call("circuit_documents".into(), json!({"action": "create", "title": "t", "doc": "d2"})).await.unwrap();
        assert_eq!(calls.lock().unwrap().as_slice(), [("createDocument".to_string(), json!({"doc": "d2", "title": "t"}))]);
        assert_eq!(answer["isError"], false);
        assert_eq!(answer["structuredContent"], json!({"ok": true, "data": {"documents": []}, "issues": []}));
        assert_eq!(answer["content"], json!([{"type": "text", "text": r#"{"ok":true,"data":{"documents":[]},"issues":[]}"#}]));
    }

    #[tokio::test]
    async fn bad_arguments_never_reach_the_page() {
        let (tools, calls) = tools(Ok(json!({"ok": true})));
        let refused = |name: &str, args: Value| {
            let call = tools.call(name.to_string(), args);
            async move { call.await.expect_err("a refusal").message }
        };
        assert_eq!(refused("circuit_nope", json!({})).await, "Unknown tool: circuit_nope");
        assert_eq!(refused("circuit_documents", json!({})).await, "Invalid arguments for tool circuit_documents: action is required");
        assert_eq!(
            refused("circuit_documents", json!({"action": "open"})).await,
            "Invalid arguments for tool circuit_documents: action must be one of list, create, activate, close (received \"open\")"
        );
        assert_eq!(
            refused("circuit_documents", json!({"action": "list", "title": "t"})).await,
            "Invalid arguments for tool circuit_documents: title does not apply to action \"list\" (used by: create)"
        );
        assert_eq!(
            refused("circuit_documents", json!({"action": "close"})).await,
            "Invalid arguments for tool circuit_documents: doc is required for action \"close\""
        );
        assert_eq!(
            refused("circuit_documents", json!({"action": "list", "more": 1})).await,
            "Invalid arguments for tool circuit_documents: more is not an argument of this tool (known: doc, action, title, activate, discardChanges)"
        );
        assert!(calls.lock().unwrap().is_empty());
    }

    #[tokio::test]
    async fn a_failure_of_the_relay_is_an_error_result() {
        let (tools, _) = tools(Err(Failure::Loading));
        let answer = tools.call("circuit_documents".into(), json!({"action": "list"})).await.unwrap();
        assert_eq!(answer["isError"], true);
        assert_eq!(answer["structuredContent"]["issues"][0]["code"], "internal_error");
        assert_eq!(answer["structuredContent"]["issues"][0]["message"], "the window is loading");
    }
}
