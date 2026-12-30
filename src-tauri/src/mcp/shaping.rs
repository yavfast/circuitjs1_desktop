//! [SP_MCP_01_04] [SP_MCP_03_04] The shape of a tool result. The OperationResult of the Agent
//! API becomes
//!   structuredContent  the OperationResult (for a PNG render: `data.content` = "<image>")
//!   content[0]         text: an optional note line, then the OperationResult as compact JSON
//!   content[1]         image/png of a PNG render
//!   isError            exactly when `ok` is not true
//! The text part stays within `TEXT_LIMIT` characters. The reductions of single tools (a
//! read-only tool asked again with smaller arguments) live in `tools`; this module measures,
//! builds the `result_too_large` refusal and, as the last resort for a result that cannot be
//! asked for again, cuts whole array items of the text part only.
//!
//! Lengths are counted as a script of the page counts them (UTF-16 units), so a limit falls at
//! the same place for an agent host written in a script language.

use serde_json::{json, Map, Value};

use super::text::js_text;

/// [SP_MCP_03_04] About 20 000 tokens of numeric JSON, below the 25 000-token cap of a host.
pub const TEXT_LIMIT: usize = 60_000;

const IMAGE_PLACEHOLDER: &str = "<image>";
const MAX_ISSUES: usize = 50;

/// [SP_MCP_01_04] Contracts of the Agent API that hints name → what a client of this server
/// calls. The edit ops (addScope, removeScope, defineModel, markOpen) have the same names here.
const TOOL_OF: [(&str, &str); 20] = [
    ("listTypes", "circuit_types"),
    ("describeType", "circuit_types (type)"),
    ("listModels", "circuit_types (models)"),
    ("listDocuments", "circuit_documents (list)"),
    ("createDocument", "circuit_documents (create)"),
    ("activateDocument", "circuit_documents (activate)"),
    ("closeDocument", "circuit_documents (close)"),
    ("importCircuit", "circuit_import"),
    ("applyEdits", "circuit_edit"),
    ("getCircuit", "circuit_get"),
    ("getConnectivity", "circuit_connectivity"),
    ("getDiagnostics", "circuit_diagnostics"),
    ("checkLayout", "circuit_layout"),
    ("getHistory", "circuit_history"),
    ("restoreCheckpoint", "circuit_history (restore)"),
    ("openFile", "circuit_file (open)"),
    ("openExample", "circuit_file (open)"),
    ("saveFile", "circuit_file (save)"),
    ("exportCircuit", "circuit_file (export)"),
    ("simControl", "circuit_sim"),
];

/// The base64 PNG of a render, for the image part.
#[derive(Debug, PartialEq)]
pub struct Image {
    pub data: String,
}

/// The length of a text as a script counts it.
pub fn units(text: &str) -> usize {
    text.encode_utf16().count()
}

fn is_word(c: char) -> bool {
    c.is_ascii_alphanumeric() || c == '_'
}

/// A hint with every contract name that stands as a whole word replaced by its tool.
fn renamed(hint: &str) -> String {
    let mut out = String::with_capacity(hint.len());
    let mut word = String::new();
    let flush = |word: &mut String, out: &mut String| {
        match TOOL_OF.iter().find(|(contract, _)| contract == word) {
            Some((_, tool)) => out.push_str(tool),
            None => out.push_str(word),
        }
        word.clear();
    };
    for c in hint.chars() {
        if is_word(c) {
            word.push(c);
        } else {
            flush(&mut word, &mut out);
            out.push(c);
        }
    }
    flush(&mut word, &mut out);
    out
}

/// A copy of the result whose issue hints name the tools of this server; the rest is the same.
pub fn tool_names(result: &Value) -> Value {
    match result {
        Value::Array(items) => Value::Array(items.iter().map(tool_names).collect()),
        Value::Object(fields) => {
            let text = |key: &str| fields.get(key).is_some_and(Value::is_string);
            let issue = text("code") && text("severity") && text("hint");
            let mut out = Map::with_capacity(fields.len());
            for (key, value) in fields {
                let value = match value.as_str() {
                    Some(hint) if issue && key == "hint" => Value::String(renamed(hint)),
                    _ => tool_names(value),
                };
                out.insert(key.clone(), value);
            }
            Value::Object(out)
        }
        other => other.clone(),
    }
}

/// An Issue ([SP_AGA_01_07]) raised by the server itself (no elements, posts or place).
fn server_issue(code: &str, message: String, hint: &str) -> Value {
    json!({ "code": code, "severity": "error", "message": message, "hint": hint, "key": format!("{code}|||") })
}

fn is_ok(result: &Value) -> bool {
    result.get("ok") == Some(&Value::Bool(true))
}

/// [SP_MCP_03_04] The `result_too_large` refusal of a result whose text part would exceed the
/// limit (the SVG text of a render, the content of an export). `data` keeps the small fields
/// given; the issues of the result follow the server's own.
pub fn result_too_large(result: &Value, chars: usize, hint: &str, data: Option<Value>) -> Value {
    let mut issues = vec![server_issue(
        "result_too_large",
        format!("The result has {chars} characters, more than the {TEXT_LIMIT}-character limit of a tool result."),
        hint,
    )];
    if let Some(own) = result.get("issues").and_then(Value::as_array) {
        issues.extend(own.iter().cloned());
    }
    let over = issues.len().saturating_sub(MAX_ISSUES);
    issues.truncate(MAX_ISSUES);
    let truncated = result.get("truncatedIssues").and_then(Value::as_u64).unwrap_or(0) + over as u64;
    let mut out = Map::new();
    out.insert("ok".into(), Value::Bool(false));
    if let Some(data) = data {
        out.insert("data".into(), data);
    }
    out.insert("issues".into(), Value::Array(issues));
    out.insert("truncatedIssues".into(), json!(truncated));
    Value::Object(out)
}

/// The length of the text part for this result and note.
pub fn text_length(result: &Value, note: Option<&str>) -> usize {
    note.map_or(0, |note| units(note) + 1) + units(&js_text(result))
}

pub fn fits(result: &Value, note: Option<&str>) -> bool {
    text_length(result, note) <= TEXT_LIMIT
}

/// One step of the way to a value inside a result.
#[derive(Clone)]
enum Step {
    Key(String),
    Index(usize),
}

struct Largest {
    way: Vec<Step>,
    path: String,
    size: usize,
}

/// The array with the longest JSON text in a value, with the way to it; the first one found
/// among equals.
fn largest_array(value: &Value) -> Option<Largest> {
    fn visit(value: &Value, way: &mut Vec<Step>, path: &str, best: &mut Option<Largest>) {
        match value {
            Value::Array(items) => {
                let size = units(&js_text(value));
                if !items.is_empty() && best.as_ref().is_none_or(|b| size > b.size) {
                    *best = Some(Largest { way: way.clone(), path: path.to_string(), size });
                }
                for (i, item) in items.iter().enumerate() {
                    way.push(Step::Index(i));
                    visit(item, way, &format!("{path}[{i}]"), best);
                    way.pop();
                }
            }
            Value::Object(fields) => {
                for (key, item) in fields {
                    way.push(Step::Key(key.clone()));
                    let below = if path.is_empty() { key.clone() } else { format!("{path}.{key}") };
                    visit(item, way, &below, best);
                    way.pop();
                }
            }
            _ => {}
        }
    }
    let mut best = None;
    visit(value, &mut Vec::new(), "", &mut best);
    best
}

fn array_at<'a>(value: &'a mut Value, way: &[Step]) -> Option<&'a mut Vec<Value>> {
    let mut at = value;
    for step in way {
        at = match step {
            Step::Key(key) => at.get_mut(key.as_str())?,
            Step::Index(i) => at.get_mut(*i)?,
        };
    }
    at.as_array_mut()
}

fn trim_note(note: Option<&str>, cuts: &[(String, usize)]) -> String {
    let list: Vec<String> = cuts.iter().map(|(path, items)| format!("{path} ({items} items)")).collect();
    let list = if list.is_empty() { "none".to_string() } else { list.join(", ") };
    let own = format!(
        "[text part shortened to fit {TEXT_LIMIT} characters; arrays cut to their first items: {list}; structuredContent holds the whole result]"
    );
    match note {
        Some(note) if !note.is_empty() => format!("{note} {own}"),
        _ => own,
    }
}

/// The last resort for a result that cannot be asked for again (tools that change the circuit,
/// runs) or that a reduction did not bring under the limit: halves the largest array of a copy
/// until the JSON fits, and names every cut array in the note. The structured content keeps
/// the whole result.
fn trimmed_text(result: &Value, note: Option<&str>) -> String {
    let mut copy = result.clone();
    // path → the length the array had, in the order of the first cut
    let mut cuts: Vec<(String, usize)> = Vec::new();
    for _ in 0..200 {
        let header = trim_note(note, &cuts);
        let json = js_text(&copy);
        if units(&header) + 1 + units(&json) <= TEXT_LIMIT {
            return format!("{header}\n{json}");
        }
        let Some(largest) = largest_array(&copy) else { break };
        let Some(array) = array_at(&mut copy, &largest.way) else { break };
        if !cuts.iter().any(|(path, _)| *path == largest.path) {
            cuts.push((largest.path, array.len()));
        }
        array.truncate(array.len() / 2);
    }
    // nothing is left to cut: the issue list and the keys alone exceed the limit (the caps of
    // the Agent API do not let that happen); the answer is the bare outcome
    let issues = result.get("issues").and_then(Value::as_array).map_or(0, Vec::len) as u64;
    let truncated = result.get("truncatedIssues").and_then(Value::as_u64).unwrap_or(0);
    let mut bare = Map::new();
    if let Some(ok) = result.get("ok") {
        bare.insert("ok".into(), ok.clone());
    }
    bare.insert("issues".into(), json!([]));
    bare.insert("truncatedIssues".into(), json!(issues + truncated));
    format!("{}\n{}", trim_note(note, &cuts), js_text(&Value::Object(bare)))
}

/// [SP_MCP_01_04] The tool result of an OperationResult — the result of the call of the Agent
/// API that counted — with an optional note line and the image of a PNG render.
pub fn tool_result(result: Value, note: Option<&str>, image: Option<Image>) -> Value {
    let note = note.filter(|note| !note.is_empty());
    let text = if fits(&result, note) {
        match note {
            Some(note) => format!("{note}\n{}", js_text(&result)),
            None => js_text(&result),
        }
    } else {
        trimmed_text(&result, note)
    };
    let mut content = vec![json!({ "type": "text", "text": text })];
    if let Some(image) = image {
        content.push(json!({ "type": "image", "data": image.data, "mimeType": "image/png" }));
    }
    let is_error = !is_ok(&result);
    json!({ "content": content, "structuredContent": result, "isError": is_error })
}

/// [SP_MCP_01_04] A PNG render: the base64 PNG moves to the image part and `data.content`
/// becomes "<image>". Other formats and refused renders stay as they are.
pub fn extract_png(mut result: Value) -> (Value, Option<Image>) {
    let png = is_ok(&result)
        && result.pointer("/data/format").and_then(Value::as_str) == Some("png")
        && result.pointer("/data/content").is_some_and(Value::is_string);
    if !png {
        return (result, None);
    }
    let content = result.pointer_mut("/data/content").map(|content| std::mem::replace(content, Value::String(IMAGE_PLACEHOLDER.into())));
    match content {
        Some(Value::String(data)) => (result, Some(Image { data })),
        _ => (result, None),
    }
}

#[cfg(test)]
mod tests {
    use super::super::sum;
    use super::*;

    fn items(n: usize) -> Value {
        Value::Array((0..n).map(|i| json!({ "id": format!("R{i}"), "v": i as f64 * 0.5, "note": "ом" })).collect())
    }

    #[test]
    fn hints_name_the_tools_of_this_server() {
        let result = json!({
            "ok": false,
            "data": { "hint": "getCircuit stays here: no issue" },
            "issues": [
                { "code": "c", "severity": "error", "message": "use getCircuit", "hint": "Call getCircuit, then applyEdits; openFile or openExample. getCircuits and _saveFile stay; simControl." },
                { "code": "c", "severity": 1, "hint": "listTypes" },
                { "code": "c", "severity": "info", "hint": "describeType(listModels)", "nested": [{ "code": "d", "severity": "s", "hint": "restoreCheckpoint" }] }
            ]
        });
        let named = tool_names(&result);
        assert_eq!(named["data"]["hint"], "getCircuit stays here: no issue");
        assert_eq!(named["issues"][0]["message"], "use getCircuit");
        assert_eq!(
            named["issues"][0]["hint"],
            "Call circuit_get, then circuit_edit; circuit_file (open) or circuit_file (open). getCircuits and _saveFile stay; circuit_sim."
        );
        assert_eq!(named["issues"][1]["hint"], "listTypes");
        assert_eq!(named["issues"][2]["hint"], "circuit_types (type)(circuit_types (models))");
        assert_eq!(named["issues"][2]["nested"][0]["hint"], "circuit_history (restore)");
        let keys: Vec<&str> = named["issues"][0].as_object().unwrap().keys().map(String::as_str).collect();
        assert_eq!(keys, ["code", "severity", "message", "hint"]);
    }

    #[test]
    fn a_result_that_fits_is_its_json_with_the_note_before_it() {
        let result = json!({ "ok": true, "data": { "t": 0.000001 }, "issues": [], "truncatedIssues": 0 });
        let shaped = tool_result(result.clone(), Some("[note]"), None);
        assert_eq!(shaped["content"], json!([{ "type": "text", "text": "[note]\n{\"ok\":true,\"data\":{\"t\":0.000001},\"issues\":[],\"truncatedIssues\":0}" }]));
        assert_eq!(shaped["structuredContent"], result);
        assert_eq!(shaped["isError"], false);
        assert_eq!(tool_result(json!({ "ok": false, "issues": [] }), None, None)["isError"], true);
    }

    // The expected values of the two tests below were recorded from a script implementation of
    // the same rules with the same inputs ([PL_DSH] Phase 8).

    #[test]
    fn the_limit_falls_where_a_script_counts_it() {
        let wrap = |n: usize| json!({ "ok": true, "data": { "elements": items(n) }, "issues": [], "truncatedIssues": 0 });
        assert_eq!(text_length(&wrap(1500), None), 52_735);
        assert_eq!(text_length(&wrap(1500), Some("нота")), 52_740);
        assert_eq!((text_length(&wrap(1701), None), fits(&wrap(1701), None)), (59_970, true));
        assert_eq!((text_length(&wrap(1702), None), fits(&wrap(1702), None)), (60_007, false));
    }

    #[test]
    fn a_result_over_the_limit_loses_array_items_of_its_text_only() {
        let result = json!({
            "ok": true,
            "data": { "a": { "t": items(900), "v": items(1200) }, "runs": items(40), "nested": [items(700), items(3)] },
            "issues": [],
            "truncatedIssues": 0
        });
        let shaped = tool_result(result.clone(), Some("[a note]"), None);
        assert_eq!(shaped["structuredContent"], result);
        let text = shaped["content"][0]["text"].as_str().unwrap();
        let (note, json) = text.split_once('\n').unwrap();
        let own = "[text part shortened to fit 60000 characters; arrays cut to their first items: data.a.v (1200 items), data.a.t (900 items), data.nested (2 items); structuredContent holds the whole result]";
        assert_eq!(note, format!("[a note] {own}"));
        assert_eq!((units(text), sum(text)), (37_669, 3_519_203_332));
        let cut: Value = serde_json::from_str(json).unwrap();
        let length = |pointer: &str| cut.pointer(pointer).and_then(Value::as_array).map(Vec::len);
        assert_eq!((length("/data/a/t"), length("/data/a/v"), length("/data/runs"), length("/data/nested")), (Some(450), Some(600), Some(40), Some(0)));
        let alone = tool_result(result, None, None);
        assert_eq!(alone["content"][0]["text"].as_str().unwrap().split_once('\n').unwrap().0, own);
    }

    #[test]
    fn a_result_too_large_keeps_the_small_fields_and_the_issues() {
        let own: Vec<Value> = (0..52).map(|i| json!({ "code": "w", "severity": "warning", "message": format!("m{i}"), "hint": "h", "key": "w|||" })).collect();
        let result = json!({ "ok": true, "data": { "format": "svg", "content": "x" }, "issues": own, "truncatedIssues": 3 });
        let refused = result_too_large(&result, 70_000, "Use format png or a lower scale.", Some(json!({ "format": "svg", "width": 10 })));
        assert_eq!(refused["ok"], false);
        assert_eq!(refused["data"], json!({ "format": "svg", "width": 10 }));
        assert_eq!(refused["issues"].as_array().map(Vec::len), Some(50));
        assert_eq!(
            refused["issues"][0],
            json!({
                "code": "result_too_large",
                "severity": "error",
                "message": "The result has 70000 characters, more than the 60000-character limit of a tool result.",
                "hint": "Use format png or a lower scale.",
                "key": "result_too_large|||"
            })
        );
        assert_eq!(refused["issues"][49]["message"], "m48");
        assert_eq!(refused["truncatedIssues"], 6);
        let keys: Vec<&str> = refused.as_object().unwrap().keys().map(String::as_str).collect();
        assert_eq!(keys, ["ok", "data", "issues", "truncatedIssues"]);
        let bare = result_too_large(&json!({ "ok": true }), 1, "h", None);
        assert_eq!(js_text(&bare), r#"{"ok":false,"issues":[{"code":"result_too_large","severity":"error","message":"The result has 1 characters, more than the 60000-character limit of a tool result.","hint":"h","key":"result_too_large|||"}],"truncatedIssues":0}"#);
    }

    #[test]
    fn a_png_moves_to_the_image_part() {
        let render = json!({ "ok": true, "data": { "format": "png", "width": 4, "content": "QUJD" }, "issues": [] });
        let (result, image) = extract_png(render);
        assert_eq!(result["data"], json!({ "format": "png", "width": 4, "content": "<image>" }));
        assert_eq!(image, Some(Image { data: "QUJD".into() }));
        let shaped = tool_result(result, None, image);
        assert_eq!(shaped["content"][1], json!({ "type": "image", "data": "QUJD", "mimeType": "image/png" }));
        for other in [
            json!({ "ok": true, "data": { "format": "svg", "content": "<svg/>" } }),
            json!({ "ok": false, "data": { "format": "png", "content": "QUJD" } }),
            json!({ "ok": true, "data": { "format": "png", "content": 5 } }),
            json!({ "ok": true }),
        ] {
            let (result, image) = extract_png(other.clone());
            assert_eq!((result, image), (other, None));
        }
    }
}
