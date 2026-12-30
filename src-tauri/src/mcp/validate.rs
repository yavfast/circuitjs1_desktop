//! [SP_MCP_03_02] Argument validation of a tool call against the tool's input schema — a port of
//! `mcp/server/src/validate.js`, with its texts. The subset of JSON Schema the catalogue uses:
//! `type`, `const`, `enum`, `oneOf` / `anyOf`, `required`, `properties`, `additionalProperties`
//! and `items`. The first violation is reported with the path of the argument.

use serde_json::Value;

/// Longest client-supplied text echoed in a message.
const MAX_ECHO: usize = 60;

/// The first violation: where, and what is wrong there.
#[derive(Debug, PartialEq)]
pub struct Violation {
    pub path: String,
    pub message: String,
}

fn clip(text: &str) -> String {
    super::clip(text, MAX_ECHO)
}

/// A JSON number that a script reads as an integer (`1.0` is one).
fn is_integer(value: &Value) -> bool {
    match value {
        Value::Number(n) => n.is_i64() || n.is_u64() || n.as_f64().is_some_and(|f| f.is_finite() && f.fract() == 0.0),
        _ => false,
    }
}

fn describe(value: &Value) -> &'static str {
    match value {
        Value::Null => "null",
        Value::Array(_) => "array",
        Value::Number(_) if is_integer(value) => "integer",
        Value::Number(_) => "number",
        Value::String(_) => "string",
        Value::Bool(_) => "boolean",
        Value::Object(_) => "object",
    }
}

fn type_matches(kind: &str, value: &Value) -> bool {
    match kind {
        "object" => value.is_object(),
        "array" => value.is_array(),
        "string" => value.is_string(),
        "boolean" => value.is_boolean(),
        "number" => value.is_number(),
        "integer" => is_integer(value),
        "null" => value.is_null(),
        _ => true,
    }
}

fn join_key(path: &str, key: &str) -> String {
    if path.is_empty() {
        clip(key)
    } else {
        format!("{path}.{}", clip(key))
    }
}

fn fail(path: &str, message: String) -> Violation {
    Violation { path: if path.is_empty() { "(arguments)".to_string() } else { path.to_string() }, message }
}

/// The variants of a `oneOf` that all fix `op` by `const`, in their order; none otherwise.
fn discriminated(variants: &[Value]) -> Option<Vec<(&str, &Value)>> {
    variants
        .iter()
        .map(|v| v.pointer("/properties/op/const").and_then(Value::as_str).map(|op| (op, v)))
        .collect()
}

/// Checks `value` against `schema`; `path` names the place of `value` in the arguments.
pub fn validate(schema: &Value, value: &Value, path: &str) -> Option<Violation> {
    let schema = schema.as_object()?;
    if let Some(kind) = schema.get("type") {
        let kinds: Vec<&str> = match kind {
            Value::Array(list) => list.iter().filter_map(Value::as_str).collect(),
            other => other.as_str().into_iter().collect(),
        };
        if !kinds.is_empty() && !kinds.iter().any(|k| type_matches(k, value)) {
            return Some(fail(path, format!("must be {} (received {})", kinds.join(" or "), describe(value))));
        }
    }
    if let Some(fixed) = schema.get("const") {
        if !same(value, fixed) {
            return Some(fail(path, format!("must be {fixed}")));
        }
    }
    if let Some(Value::Array(allowed)) = schema.get("enum") {
        if !allowed.iter().any(|one| same(one, value)) {
            let names: Vec<String> = allowed.iter().map(plain).collect();
            return Some(fail(path, format!("must be one of {} (received {})", names.join(", "), clip(&value.to_string()))));
        }
    }
    if let Some(Value::Array(variants)) = schema.get("oneOf").or_else(|| schema.get("anyOf")) {
        match (discriminated(variants), value.as_object()) {
            (Some(by_op), Some(object)) => {
                let names = || by_op.iter().map(|(op, _)| *op).collect::<Vec<_>>().join(", ");
                let Some(op) = object.get("op") else {
                    return Some(fail(&join_key(path, "op"), format!("is required (one of {})", names())));
                };
                let Some((_, variant)) = by_op.iter().find(|(name, _)| op.as_str() == Some(*name)) else {
                    return Some(fail(
                        &join_key(path, "op"),
                        format!("must be one of {} (received {})", names(), clip(&op.to_string())),
                    ));
                };
                if let Some(violation) = validate(variant, value, path) {
                    return Some(violation);
                }
            }
            _ => {
                let mut first = None;
                let mut matched = false;
                for variant in variants {
                    match validate(variant, value, path) {
                        None => {
                            matched = true;
                            break;
                        }
                        Some(violation) => first = first.or(Some(violation)),
                    }
                }
                if !matched {
                    return Some(first.unwrap_or_else(|| fail(path, "matches none of the allowed forms".to_string())));
                }
            }
        }
    }
    if let Some(object) = value.as_object() {
        let properties = schema.get("properties").and_then(Value::as_object);
        if let Some(Value::Array(required)) = schema.get("required") {
            for key in required.iter().filter_map(Value::as_str) {
                if !object.contains_key(key) {
                    return Some(fail(&join_key(path, key), "is required".to_string()));
                }
            }
        }
        for (key, item) in object {
            if let Some(property) = properties.and_then(|p| p.get(key)) {
                if let Some(violation) = validate(property, item, &join_key(path, key)) {
                    return Some(violation);
                }
                continue;
            }
            match schema.get("additionalProperties") {
                Some(Value::Bool(false)) => {
                    let known: Vec<&str> = properties.map(|p| p.keys().map(String::as_str).collect()).unwrap_or_default();
                    return Some(fail(
                        &join_key(path, key),
                        format!("is not an argument of this tool (known: {})", known.join(", ")),
                    ));
                }
                Some(extra @ Value::Object(_)) => {
                    if let Some(violation) = validate(extra, item, &join_key(path, key)) {
                        return Some(violation);
                    }
                }
                _ => {}
            }
        }
    }
    if let (Some(items), Some(schema_of_items)) = (value.as_array(), schema.get("items")) {
        for (index, item) in items.iter().enumerate() {
            if let Some(violation) = validate(schema_of_items, item, &format!("{path}[{index}]")) {
                return Some(violation);
            }
        }
    }
    None
}

/// An allowed value as the list of a message shows it: a string without its quotes.
fn plain(value: &Value) -> String {
    match value {
        Value::String(text) => text.clone(),
        other => other.to_string(),
    }
}

/// Equal as a script's `===` finds two plain values: numbers by their value (`1` is `1.0`,
/// which the JSON library keeps apart), everything else as it is written.
fn same(a: &Value, b: &Value) -> bool {
    match (a.as_f64(), b.as_f64()) {
        (Some(x), Some(y)) => x == y,
        _ => a == b,
    }
}

#[cfg(test)]
mod tests {
    use super::*;
    use serde_json::json;

    #[test]
    fn numbers_are_equal_by_their_value() {
        assert!(validate(&json!({"const": 1}), &json!(1.0), "").is_none());
        assert!(validate(&json!({"enum": [1, 2]}), &json!(2.0), "").is_none());
        assert!(validate(&json!({"enum": [1, 2]}), &json!(3), "").is_some());
        assert!(validate(&json!({"const": "1"}), &json!(1), "").is_some());
    }

    fn said(schema: Value, value: Value) -> Option<(String, String)> {
        validate(&schema, &value, "").map(|v| (v.path, v.message))
    }

    fn tool() -> Value {
        json!({
            "type": "object",
            "properties": {
                "doc": {"type": "string"},
                "action": {"type": "string", "enum": ["list", "create"]},
                "limit": {"type": "integer"},
                "edits": {"type": "array", "items": {"oneOf": [
                    {"type": "object", "properties": {"op": {"const": "add"}, "id": {"type": "string"}}, "required": ["op", "id"]},
                    {"type": "object", "properties": {"op": {"const": "remove"}}, "required": ["op"]}
                ]}}
            },
            "required": ["action"],
            "additionalProperties": false
        })
    }

    #[test]
    fn arguments_that_fit_the_schema_pass() {
        assert_eq!(said(tool(), json!({"action": "list", "limit": 3.0, "edits": [{"op": "remove"}]})), None);
    }

    #[test]
    fn the_first_violation_names_its_argument() {
        let at = |value| said(tool(), value).expect("a violation");
        assert_eq!(at(json!([])), ("(arguments)".into(), "must be object (received array)".into()));
        assert_eq!(at(json!({})), ("action".into(), "is required".into()));
        assert_eq!(at(json!({"action": "x"})), ("action".into(), "must be one of list, create (received \"x\")".into()));
        assert_eq!(at(json!({"action": "list", "limit": 1.5})), ("limit".into(), "must be integer (received number)".into()));
        assert_eq!(
            at(json!({"action": "list", "more": 1})),
            ("more".into(), "is not an argument of this tool (known: doc, action, limit, edits)".into())
        );
    }

    #[test]
    fn a_variant_is_chosen_by_its_op() {
        let at = |edits| said(tool(), json!({"action": "list", "edits": edits})).expect("a violation");
        assert_eq!(at(json!([{}])), ("edits[0].op".into(), "is required (one of add, remove)".into()));
        assert_eq!(at(json!([{"op": "move"}])), ("edits[0].op".into(), "must be one of add, remove (received \"move\")".into()));
        assert_eq!(at(json!([{"op": "remove"}, {"op": "add"}])), ("edits[1].id".into(), "is required".into()));
    }

    #[test]
    fn an_echoed_key_is_cut() {
        let key = "k".repeat(80);
        let (path, _) = said(tool(), json!({"action": "list", key: 1})).expect("a violation");
        assert_eq!(path.chars().count(), 61);
    }
}
