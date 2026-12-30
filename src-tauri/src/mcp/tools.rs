//! [SP_MCP_02_02] The tools of an endpoint: the 15 `circuit_*` tools over the contracts of the
//! Agent API. A tool validates its arguments ([SP_MCP_03_02]), maps them to one contract with
//! the argument names unchanged, calls it through the relay and shapes the OperationResult
//! ([SP_MCP_01_04], [SP_MCP_03_04]). Tools add no circuit logic: the structured content of a
//! result is the OperationResult of the call that counted, apart from the tool names in the
//! hints, the PNG of a render and the server's own `result_too_large` refusal.
//!
//! A port of `mcp/server/src/tools.js`. The descriptors come from the catalogue files; the
//! mapping below is held against what that server gives for the calls of
//! `catalogue/plan-cases.json` and `catalogue/shape-cases.json`.
//!
//! [SP_DSH_02_07] One thing is the core's own: for the tools that name a file, the path is held
//! against the file rule of agents ([SP_AGA_03_09]) before the page is asked.

use std::future::Future;
use std::pin::Pin;
use std::sync::Arc;

use serde_json::{json, Map, Value};

use super::catalogue::{built_in, BuiltIn};
use super::protocol::{Answer, Catalogue, RpcError};
use super::relay::{operation_result, Failure};
use super::resources::{PackageText, Resources};
use super::shaping::{extract_png, fits, result_too_large, text_length, tool_names, tool_result, units, TEXT_LIMIT};
use super::text::js_text;
use super::validate::validate;
use crate::logs;

/// One call of the Agent API of the endpoint's window: the contract, its arguments.
pub type AgentCall = Arc<dyn Fn(String, Value) -> Pin<Box<dyn Future<Output = Result<Value, Failure>> + Send>> + Send + Sync>;

/// The room kept for the note of a reduction when a result asked for again is measured.
const NOTE_SPACE: usize = 400;

/// Longest path quoted in a message as it is (`EchoText.MAX_PATH` of the page).
const MAX_PATH_ECHO: usize = 256;

type Args = Map<String, Value>;

/// The contract a call maps to, and its arguments.
#[derive(Debug, PartialEq)]
struct Call {
    op: &'static str,
    args: Args,
}

/// One action of a tool that routes by an argument: the contract, the arguments it takes
/// beside `doc`, and those it needs.
struct Route {
    action: &'static str,
    op: &'static str,
    keys: &'static [&'static str],
    required: &'static [&'static str],
}

const fn to(action: &'static str, op: &'static str, keys: &'static [&'static str], required: &'static [&'static str]) -> Route {
    Route { action, op, keys, required }
}

const DOCUMENT_ROUTES: [Route; 4] = [
    to("list", "listDocuments", &[], &[]),
    to("create", "createDocument", &["title", "activate"], &[]),
    to("activate", "activateDocument", &[], &["doc"]),
    to("close", "closeDocument", &["discardChanges"], &["doc"]),
];

const SIM_ROUTES: [Route; 5] = [
    to("run", "simControl", &[], &[]),
    to("stop", "simControl", &[], &[]),
    to("reset", "simControl", &[], &[]),
    to("configure", "simControl", &["settings"], &["settings"]),
    to("solver", "simControl", &["mode"], &["mode"]),
];

const HISTORY_ROUTES: [Route; 4] = [
    to("list", "getHistory", &["limit"], &[]),
    to("undo", "undo", &["steps"], &[]),
    to("redo", "redo", &["steps"], &[]),
    to("restore", "restoreCheckpoint", &["checkpointId"], &["checkpointId"]),
];

const FILE_OPEN_PATH: Route = to("open", "openFile", &["path", "into", "activate"], &["path"]);
const FILE_OPEN_EXAMPLE: Route = to("open", "openExample", &["example", "into", "activate"], &[]);
const FILE_SAVE: Route = to("save", "saveFile", &["path", "format"], &[]);
const FILE_EXPORT: Route = to("export", "exportCircuit", &["format"], &[]);

fn invalid_arguments(tool: &str, field: &str, problem: &str) -> RpcError {
    RpcError::invalid_params(format!("Invalid arguments for tool {tool}: {field} {problem}"))
}

/// The named arguments, and `doc`, that are present, as the arguments of the contract.
fn pick(op: &'static str, args: &Args, keys: &[&str]) -> Call {
    let mut out = Map::new();
    for key in ["doc"].iter().chain(keys) {
        if let Some(value) = args.get(*key) {
            out.insert((*key).to_string(), value.clone());
        }
    }
    Call { op, args: out }
}

/// Routes a tool by its `action`: refuses an argument the action does not take and a missing
/// one it needs, both naming the field; gives the contract and its arguments.
fn route(tool: &str, args: &Args, routes: &[&Route]) -> Result<Call, RpcError> {
    let action = args.get("action").and_then(Value::as_str).unwrap_or_default();
    let Some(chosen) = routes.iter().find(|r| r.action == action) else {
        // the schema's enum names the actions; an action outside it does not come this far
        return Err(invalid_arguments(tool, "action", "names no action of this tool"));
    };
    for key in args.keys() {
        if key != "doc" && key != "action" && !chosen.keys.contains(&key.as_str()) {
            let takers: Vec<&str> = routes.iter().filter(|r| r.keys.contains(&key.as_str())).map(|r| r.action).collect();
            let used_by = if takers.is_empty() { String::new() } else { format!(" (used by: {})", takers.join(", ")) };
            return Err(invalid_arguments(tool, key, &format!("does not apply to action \"{action}\"{used_by}")));
        }
    }
    for key in chosen.required {
        if !args.contains_key(*key) {
            return Err(invalid_arguments(tool, key, &format!("is required for action \"{action}\"")));
        }
    }
    Ok(pick(chosen.op, args, chosen.keys))
}

fn all(routes: &[Route]) -> Vec<&Route> {
    routes.iter().collect()
}

/// [SP_MCP_02_02] `circuit_types`: `models` and `model` read the session models; the
/// combinations that do not apply are refused.
fn types(tool: &str, args: &Args) -> Result<Call, RpcError> {
    let has = |key: &str| args.contains_key(key);
    if has("model") && !has("models") {
        return Err(invalid_arguments(tool, "model", "requires `models` with one kind"));
    }
    if let Some(models) = args.get("models") {
        if has("type") {
            return Err(invalid_arguments(tool, "type", "does not apply when `models` is given"));
        }
        if has("filter") {
            return Err(invalid_arguments(tool, "filter", "does not apply when `models` is given"));
        }
        let every = models.as_str() == Some("all");
        if every && has("model") {
            return Err(invalid_arguments(tool, "model", "needs `models` of one kind, not \"all\""));
        }
        let mut call = pick("listModels", args, &[]);
        if !every {
            call.args.insert("kind".into(), models.clone());
        }
        if let Some(model) = args.get("model") {
            call.args.insert("name".into(), model.clone());
        }
        return Ok(call);
    }
    if has("type") {
        if has("filter") {
            return Err(invalid_arguments(tool, "filter", "does not apply when `type` is given"));
        }
        return Ok(pick("describeType", args, &["type"]));
    }
    Ok(pick("listTypes", args, &["filter"]))
}

/// The contract call of a tool whose arguments passed its schema.
fn map(tool: &str, args: &Args) -> Result<Call, RpcError> {
    match tool {
        "circuit_types" => types(tool, args),
        "circuit_documents" => route(tool, args, &all(&DOCUMENT_ROUTES)),
        "circuit_import" => Ok(pick("importCircuit", args, &["circuit"])),
        "circuit_edit" => Ok(pick("applyEdits", args, &["edits", "detail"])),
        "circuit_get" => Ok(pick("getCircuit", args, &["detail", "ids", "offset", "limit"])),
        "circuit_connectivity" => Ok(pick("getConnectivity", args, &["includeNets", "netFilter"])),
        "circuit_read" => Ok(pick("read", args, &["targets"])),
        "circuit_render" => Ok(pick("render", args, &["format", "scale", "includeScopes"])),
        "circuit_layout" => Ok(pick("checkLayout", args, &["includeBoxes"])),
        "circuit_sim" => {
            // simControl takes the action itself
            let mut call = route(tool, args, &all(&SIM_ROUTES))?;
            if let Some(action) = args.get("action") {
                call.args.insert("action".into(), action.clone());
            }
            Ok(call)
        }
        // span and settle per mode are checked by the Agent API
        "circuit_run" => Ok(pick(
            "run",
            args,
            &["mode", "span", "settle", "budgetMs", "probes", "recordFrom", "maxPoints", "reset", "sampleAt", "cycles", "sweep"],
        )),
        "circuit_diagnostics" => Ok(pick("getDiagnostics", args, &["log"])),
        "circuit_checkpoint" => Ok(pick("checkpoint", args, &["comment"])),
        "circuit_history" => route(tool, args, &all(&HISTORY_ROUTES)),
        "circuit_file" => {
            let example = args.get("action").and_then(Value::as_str) == Some("open") && args.contains_key("example");
            if example && args.contains_key("path") {
                return Err(invalid_arguments(tool, "path", "does not apply together with example"));
            }
            let open = if example { &FILE_OPEN_EXAMPLE } else { &FILE_OPEN_PATH };
            route(tool, args, &[open, &FILE_SAVE, &FILE_EXPORT])
        }
        // a tool of the catalogue without a mapping: a defect the test of the plan cases finds
        _ => Err(RpcError::invalid_params(format!("Unknown tool: {}", first_units(tool, 64)))),
    }
}

/// The start of a text, at most `max` UTF-16 units of it.
fn first_units(text: &str, max: usize) -> &str {
    let mut seen = 0;
    for (at, c) in text.char_indices() {
        seen += c.len_utf16();
        if seen > max {
            return &text[..at];
        }
    }
    text
}

/// Validates and maps the arguments of a call; the error of a request that names no tool or
/// bad arguments.
fn plan(catalogue: &BuiltIn, name: &str, arguments: &Value) -> Result<Call, RpcError> {
    let Some(tool) = catalogue.tool(name) else {
        return Err(RpcError::invalid_params(format!("Unknown tool: {}", first_units(name, 64))));
    };
    let empty = Value::Object(Map::new());
    let arguments = if arguments.is_null() { &empty } else { arguments };
    if let Some(violation) = validate(&tool["inputSchema"], arguments, "") {
        return Err(invalid_arguments(name, &violation.path, &violation.message));
    }
    match arguments.as_object() {
        Some(args) => map(name, args),
        None => map(name, &Map::new()),
    }
}

/// A path quoted in a message, bounded as the page bounds it (`EchoText.clip`).
fn echoed(path: &str) -> String {
    let length = units(path);
    if length <= MAX_PATH_ECHO {
        return path.to_string();
    }
    format!("{}… ({length} chars)", first_units(path, MAX_PATH_ECHO))
}

/// [SP_DSH_02_07] The file rule of agents, held by the core before the page is asked: a path a
/// file tool names is absolute and ends in `.txt` or `.json` ([SP_AGA_03_09] "Allowed files").
/// The refusal is the OperationResult the page gives for the same path.
fn file_refusal(call: &Call) -> Option<Value> {
    if !matches!(call.op, "openFile" | "saveFile") {
        return None;
    }
    let path = call.args.get("path")?.as_str()?;
    let (problem, hint) = if !path.starts_with('/') {
        ("is not an absolute path", "Pass an absolute path ending in .txt or .json.")
    } else {
        let lower = path.to_ascii_lowercase();
        if lower.ends_with(".txt") || lower.ends_with(".json") {
            return None;
        }
        ("does not end in .txt or .json", "Only circuit files (.txt, .json) can be opened or saved.")
    };
    Some(json!({
        "ok": false,
        "issues": [{
            "code": "file_not_allowed",
            "severity": "error",
            "message": format!("The path '{}' {problem}.", echoed(path)),
            "hint": hint,
            "key": "file_not_allowed|||"
        }],
        "truncatedIssues": 0
    }))
}

fn is_ok(result: &Value) -> bool {
    result.get("ok") == Some(&Value::Bool(true))
}

/// An argument that is a whole number, as a script tells one.
fn whole(value: Option<&Value>) -> Option<f64> {
    value.and_then(Value::as_f64).filter(|n| n.fract() == 0.0)
}

fn number(value: f64) -> Value {
    if value.abs() < 9.0e15 {
        json!(value as i64)
    } else {
        json!(value)
    }
}

/// Names the changed arguments of a call that was made again, for the note of [SP_MCP_03_04].
fn reduction_note(requested: &Args, effective: &Args, extra: &str) -> String {
    let mut parts = Vec::new();
    for (key, value) in effective {
        let was = requested.get(key);
        if was.map(js_text) != Some(js_text(value)) {
            let shown = was.map_or_else(|| "(default)".to_string(), js_text);
            parts.push(format!("{key}={} instead of {shown}", js_text(value)));
        }
    }
    let extra = if extra.is_empty() { String::new() } else { format!("; {extra}") };
    format!("[result reduced to fit the {TEXT_LIMIT}-character limit: called with {}{extra}]", parts.join(", "))
}

/// A text as a script puts a value into a sentence.
fn said(value: &Value) -> String {
    match value {
        Value::String(text) => text.clone(),
        other => js_text(other),
    }
}

/// The tools of one endpoint, over the Agent API of its window.
pub struct Tools {
    catalogue: &'static BuiltIn,
    agent: AgentCall,
    resources: Arc<Resources>,
}

/// What the page answered to one contract call, with the tool names in the hints.
async fn ask(agent: &AgentCall, tool: &str, op: &str, args: &Args) -> Value {
    let outcome = agent(op.to_string(), Value::Object(args.clone())).await;
    if outcome == Err(Failure::Closed) {
        // the endpoint has answered the request itself; only the log gets this
        logs::info(&format!("MCP tool {tool}: {}", Failure::Closed.text()));
    }
    tool_names(&operation_result(op, outcome))
}

/// Whether a result asked for again still needs a smaller one.
fn too_long(result: &Value) -> bool {
    is_ok(result) && text_length(result, None) + NOTE_SPACE + 1 > TEXT_LIMIT
}

/// [SP_MCP_03_04] A read-only tool asked again with smaller arguments: the result that counts
/// and the note that names the change. None: the tool has no smaller form of this call.
async fn reduce(agent: &AgentCall, tool: &str, call: &Call, result: &Value) -> Option<(Value, String)> {
    let requested = &call.args;
    match tool {
        // concise, then the limit halved until it fits
        "circuit_get" => {
            let mut effective = requested.clone();
            let mut r = result.clone();
            if effective.get("detail").and_then(Value::as_str).is_some_and(|detail| !detail.is_empty() && detail != "concise") {
                effective.insert("detail".into(), json!("concise"));
                r = ask(agent, tool, call.op, &effective).await;
            }
            let mut limit = whole(effective.get("limit")).unwrap_or(200.0);
            while too_long(&r) && limit > 1.0 {
                limit = (limit / 2.0).floor().max(1.0);
                effective.insert("limit".into(), number(limit));
                r = ask(agent, tool, call.op, &effective).await;
            }
            let more = match r.pointer("/data/nextOffset") {
                Some(offset) if is_ok(&r) => format!("continue at offset {}", said(offset)),
                _ => String::new(),
            };
            Some((r, reduction_note(requested, &effective, &more)))
        }
        // the issues alone
        "circuit_connectivity" => {
            if requested.get("includeNets") == Some(&Value::Bool(false)) {
                return None;
            }
            let mut effective = requested.clone();
            effective.insert("includeNets".into(), Value::Bool(false));
            let r = ask(agent, tool, call.op, &effective).await;
            Some((r, reduction_note(requested, &effective, "read nets with netFilter")))
        }
        // the issues alone
        "circuit_layout" => {
            if requested.get("includeBoxes") != Some(&Value::Bool(true)) {
                return None;
            }
            let mut effective = requested.clone();
            effective.insert("includeBoxes".into(), Value::Bool(false));
            let r = ask(agent, tool, call.op, &effective).await;
            let extra = "the text boxes were left out; issues are complete up to their own cap of 100";
            Some((r, reduction_note(requested, &effective, extra)))
        }
        // the limit of the log halved until it fits
        "circuit_diagnostics" => {
            let log = requested.get("log").and_then(Value::as_object)?;
            let mut limit = whole(log.get("limit")).unwrap_or(50.0);
            let mut effective = requested.clone();
            let mut r = result.clone();
            while too_long(&r) && limit > 1.0 {
                limit = (limit / 2.0).floor().max(1.0);
                let mut smaller = log.clone();
                smaller.insert("limit".into(), number(limit));
                effective.insert("log".into(), Value::Object(smaller));
                r = ask(agent, tool, call.op, &effective).await;
            }
            Some((r, reduction_note(requested, &effective, "continue from data.log.cursor")))
        }
        _ => None,
    }
}

/// The tool result of what the page answered to `call`.
async fn shape(agent: &AgentCall, tool: &str, call: &Call, result: Value) -> Value {
    // a render: the PNG goes to the image part; an SVG over the limit is refused
    if tool == "circuit_render" {
        let (r, image) = extract_png(result);
        if image.is_none() && is_ok(&r) && !fits(&r, None) {
            let mut small = Map::new();
            for key in ["format", "width", "height"] {
                if let Some(value) = r.pointer(&format!("/data/{key}")) {
                    small.insert(key.to_string(), value.clone());
                }
            }
            let refused = result_too_large(&r, text_length(&r, None), "Use format png or a lower scale.", Some(Value::Object(small)));
            return tool_result(refused, None, None);
        }
        return tool_result(r, None, image);
    }
    if fits(&result, None) {
        return tool_result(result, None, None);
    }
    // an export: content over the limit is refused
    if call.op == "exportCircuit" && is_ok(&result) {
        let refused = result_too_large(&result, text_length(&result, None), "Use action save, or circuit_get pages.", None);
        return tool_result(refused, None, None);
    }
    if let Some((reduced, note)) = reduce(agent, tool, call, &result).await {
        return tool_result(reduced, Some(&note), None);
    }
    // a run and a tool that changes the circuit are never made again: the text part alone is
    // shortened
    tool_result(result, None, None)
}

impl Tools {
    /// The tools and resources of one window: `agent` calls its Agent API, `package` reads a
    /// text file of the program.
    pub fn new(agent: AgentCall, package: PackageText) -> Tools {
        let resources = Arc::new(Resources::new(agent.clone(), package));
        Tools { catalogue: built_in(), agent, resources }
    }
}

impl Catalogue for Tools {
    fn list(&self) -> Value {
        Value::Array(self.catalogue.tools.clone())
    }

    fn call(&self, name: String, arguments: Value) -> Answer {
        let planned = plan(self.catalogue, &name, &arguments);
        let agent = self.agent.clone();
        Box::pin(async move {
            let call = planned?;
            if let Some(refused) = file_refusal(&call) {
                return Ok(tool_result(refused, None, None));
            }
            let result = ask(&agent, &name, call.op, &call.args).await;
            Ok(shape(&agent, &name, &call, result).await)
        })
    }

    fn resources(&self) -> Value {
        self.catalogue.resources.clone()
    }

    fn templates(&self) -> Value {
        self.catalogue.templates.clone()
    }

    fn read(&self, uri: String) -> Answer {
        let resources = self.resources.clone();
        Box::pin(async move { resources.read(&uri).await })
    }
}

#[cfg(test)]
mod tests {
    use super::super::sum;
    use super::*;
    use std::sync::Mutex;

    const PLAN_CASES: &str = include_str!("../../catalogue/plan-cases.json");
    const SHAPE_CASES: &str = include_str!("../../catalogue/shape-cases.json");

    type Calls = Arc<Mutex<Vec<(String, Value)>>>;

    fn tools_over(answer: impl Fn(&str, &Value) -> Result<Value, Failure> + Send + Sync + 'static) -> (Tools, Calls) {
        let calls: Calls = Arc::new(Mutex::new(Vec::new()));
        let seen = calls.clone();
        let agent: AgentCall = Arc::new(move |op, args| {
            let answer = answer(&op, &args);
            seen.lock().unwrap().push((op, args));
            Box::pin(async move { answer })
        });
        (Tools::new(agent, Arc::new(|path| Err(format!("no file {path}")))), calls)
    }

    #[test]
    fn the_mapping_is_the_one_of_the_page_s_server() {
        let cases: Vec<Value> = serde_json::from_str(PLAN_CASES).unwrap();
        assert!(cases.len() > 80);
        for case in &cases {
            let tool = case["tool"].as_str().unwrap();
            let arguments = case.get("arguments").cloned().unwrap_or(Value::Null);
            let label = format!("{tool} {arguments}");
            match plan(built_in(), tool, &arguments) {
                Ok(call) => {
                    assert_eq!(Some(call.op), case["op"].as_str(), "{label}");
                    // the order of the arguments counts as well
                    assert_eq!(js_text(&Value::Object(call.args)), js_text(&case["args"]), "{label}");
                }
                Err(refusal) => assert_eq!(Some(refusal.message.as_str()), case["error"].as_str(), "{label}"),
            }
        }
        // every tool of the catalogue has a case that maps
        for tool in &built_in().tools {
            assert!(cases.iter().any(|case| case["tool"] == tool["name"] && case.get("op").is_some()), "{}", tool["name"]);
        }
    }

    /// The stand-in for the Agent API of `mcp/server/tools/dump-catalogue.js` (`standIn`).
    fn stand_in(op: &str, args: &Value) -> Value {
        let pad = |n: usize| "x".repeat(n);
        let list = |n: usize, item: &dyn Fn(usize) -> Value| Value::Array((0..n).map(item).collect());
        let limit = |value: Option<&Value>, default: usize| whole(value).map_or(default, |n| n as usize);
        let mut data = Map::new();
        match op {
            "getCircuit" => {
                let n = limit(args.get("limit"), 200);
                let width = if args["detail"] == "full" { 400 } else { 150 };
                data.insert("elements".into(), list(n, &|i| json!({ "id": format!("R{i}"), "pad": pad(width) })));
                data.insert("total".into(), json!(5000));
                if args.get("ids").is_none() {
                    data.insert("nextOffset".into(), json!(args["offset"].as_u64().unwrap_or(0) as usize + n));
                }
            }
            "getConnectivity" => {
                if args["includeNets"] != false {
                    data.insert("nets".into(), list(2000, &|i| json!({ "name": format!("n{i}"), "pad": pad(40) })));
                }
                data.insert("issues".into(), json!([]));
            }
            "checkLayout" => {
                data.insert("issues".into(), json!([]));
                data.insert("texts".into(), json!(7));
                if args["includeBoxes"] == true {
                    data.insert("boxes".into(), list(2000, &|i| json!({ "element": format!("R{i}"), "pad": pad(40) })));
                }
            }
            "getDiagnostics" => {
                data.insert("stopped".into(), json!(false));
                if let Some(log) = args.get("log") {
                    let entries = list(limit(log.get("limit"), 50), &|i| json!({ "seq": i, "pad": pad(300) }));
                    data.insert("log".into(), json!({ "entries": entries, "cursor": 9 }));
                }
            }
            "run" => {
                let t = list(6000, &|i| json!(i as f64 * 0.001));
                let v = list(6000, &|i| json!(i as f64 * 0.25));
                data.insert("reason".into(), json!("span_reached"));
                data.insert("probes".into(), json!([{ "name": "out", "series": { "t": t, "v": v } }]));
            }
            "exportCircuit" => {
                data.insert("content".into(), json!(pad(70_000)));
            }
            "render" => {
                let svg = args["format"] == "svg";
                data.insert("format".into(), json!(if svg { "svg" } else { "png" }));
                data.insert("width".into(), json!(10));
                data.insert("height".into(), json!(20));
                data.insert("content".into(), json!(if svg { pad(70_000) } else { "QUJD".to_string() }));
            }
            _ => {}
        }
        json!({
            "ok": true,
            "data": data,
            "issues": [{ "code": "w", "severity": "warning", "message": "m", "hint": "use getCircuit or saveFile", "key": "w|||" }],
            "truncatedIssues": 0
        })
    }

    #[tokio::test]
    async fn whole_calls_give_what_the_page_s_server_gives() {
        let cases: Vec<Value> = serde_json::from_str(SHAPE_CASES).unwrap();
        assert!(cases.len() >= 15);
        for case in &cases {
            let tool = case["tool"].as_str().unwrap();
            let label = format!("{tool} {}", case["arguments"]);
            let (tools, calls) = tools_over(|op, args| Ok(stand_in(op, args)));
            let result = tools.call(tool.to_string(), case["arguments"].clone()).await.expect("a tool result");
            let made: Vec<Value> = calls.lock().unwrap().iter().map(|(op, args)| json!({ "op": op, "args": args })).collect();
            assert_eq!(js_text(&Value::Array(made)), js_text(&case["calls"]), "{label}: calls");
            let text = result["content"][0]["text"].as_str().unwrap();
            assert_eq!(result["isError"], case["isError"], "{label}");
            let note = text.starts_with('[').then(|| text.split_once('\n').map_or(text, |(note, _)| note));
            assert_eq!(note, case["note"].as_str(), "{label}: note");
            assert_eq!((units(text) as u64, u64::from(sum(text))), (case["units"].as_u64().unwrap(), case["sum"].as_u64().unwrap()), "{label}: text");
            match case.get("structured") {
                Some(structured) => assert_eq!(js_text(&result["structuredContent"]), js_text(structured), "{label}"),
                None => assert_eq!(Some(units(&js_text(&result["structuredContent"])) as u64), case["structuredUnits"].as_u64(), "{label}"),
            }
            assert_eq!(result["content"].get(1), case.get("image"), "{label}: image");
        }
    }

    #[tokio::test]
    async fn bad_arguments_never_reach_the_page() {
        let (tools, calls) = tools_over(|_, _| Ok(json!({"ok": true})));
        let refused = |name: &str, args: Value| {
            let call = tools.call(name.to_string(), args);
            async move { call.await.expect_err("a refusal").message }
        };
        assert_eq!(refused("circuit_nope", json!({})).await, "Unknown tool: circuit_nope");
        assert_eq!(refused(&"ж".repeat(70), json!({})).await, format!("Unknown tool: {}", "ж".repeat(64)));
        assert_eq!(refused("circuit_documents", json!({})).await, "Invalid arguments for tool circuit_documents: action is required");
        assert_eq!(
            refused("circuit_documents", json!({"action": "list", "more": 1})).await,
            "Invalid arguments for tool circuit_documents: more is not an argument of this tool (known: doc, action, title, activate, discardChanges)"
        );
        assert!(calls.lock().unwrap().is_empty());
    }

    #[tokio::test]
    async fn a_failure_of_the_relay_is_an_error_result() {
        let (tools, _) = tools_over(|_, _| Err(Failure::Loading));
        let answer = tools.call("circuit_documents".into(), json!({"action": "list"})).await.unwrap();
        assert_eq!(answer["isError"], true);
        assert_eq!(answer["structuredContent"]["issues"][0]["code"], "internal_error");
        assert_eq!(answer["structuredContent"]["issues"][0]["message"], "the window is loading");
    }

    #[tokio::test]
    async fn a_path_outside_the_file_rule_never_reaches_the_page() {
        let (tools, calls) = tools_over(|_, _| Ok(json!({"ok": true, "data": {}, "issues": [], "truncatedIssues": 0})));
        let issue = |args: Value| {
            let call = tools.call("circuit_file".to_string(), args);
            async move {
                let result = call.await.expect("a tool result");
                assert_eq!(result["isError"], true);
                assert_eq!(result["structuredContent"]["truncatedIssues"], 0);
                result["structuredContent"]["issues"][0].clone()
            }
        };
        assert_eq!(
            issue(json!({"action": "save", "path": "/etc/x.conf"})).await,
            json!({
                "code": "file_not_allowed",
                "severity": "error",
                "message": "The path '/etc/x.conf' does not end in .txt or .json.",
                "hint": "Only circuit files (.txt, .json) can be opened or saved.",
                "key": "file_not_allowed|||"
            })
        );
        assert_eq!(issue(json!({"action": "open", "path": "rel.txt"})).await["message"], "The path 'rel.txt' is not an absolute path.");
        assert_eq!(issue(json!({"action": "open", "path": ""})).await["hint"], "Pass an absolute path ending in .txt or .json.");
        assert_eq!(issue(json!({"action": "open", "path": "/a/.txt/b"})).await["code"], "file_not_allowed");
        let long = format!("/{}", "ж".repeat(300));
        assert_eq!(
            issue(json!({"action": "save", "path": long})).await["message"],
            format!("The path '/{}… (301 chars)' does not end in .txt or .json.", "ж".repeat(255))
        );
        assert!(calls.lock().unwrap().is_empty());

        // what the rule lets through goes to the page, which checks the rest
        for args in [
            json!({"action": "open", "path": "/home/me/rc.TXT"}),
            json!({"action": "save", "path": "/home/me/rc.Json"}),
            json!({"action": "save"}),
            json!({"action": "open", "example": "lrc.txt"}),
            json!({"action": "export"}),
        ] {
            assert_eq!(tools.call("circuit_file".to_string(), args).await.expect("a tool result")["isError"], false);
        }
        let ops: Vec<String> = calls.lock().unwrap().iter().map(|(op, _)| op.clone()).collect();
        assert_eq!(ops, ["openFile", "saveFile", "saveFile", "openExample", "exportCircuit"]);
    }

    #[test]
    fn the_tools_that_are_asked_again_only_read() {
        for tool in ["circuit_get", "circuit_connectivity", "circuit_layout", "circuit_diagnostics"] {
            assert_eq!(built_in().tool(tool).unwrap()["annotations"]["readOnlyHint"], true, "{tool}");
        }
    }
}
