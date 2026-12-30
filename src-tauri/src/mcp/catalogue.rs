//! [SP_MCP_02_02] [SP_MCP_02_03] What the endpoint serves that is built into the program: the
//! tool descriptors, the instructions for the agent host, the descriptors of the resources and
//! the agent-format text.
//!
//! [PL_DSH] Phase 8: the descriptors are the files of `src-tauri/catalogue/`, written from the
//! catalogue of the page's server by `mcp/server/tools/dump-catalogue.js` (`npm run build:mcp`);
//! a unit test of that server fails when a committed file differs from a fresh dump.

use std::sync::OnceLock;

use serde_json::Value;

const TOOLS: &str = include_str!("../../catalogue/tools.json");
const RESOURCES: &str = include_str!("../../catalogue/resources.json");

/// [SP_MCP_02_03] The text of `circuitjs://docs/agent-format`.
pub const AGENT_FORMAT: &str = include_str!("../../../mcp/server/agent-format.md");

/// The built-in catalogue, read once.
pub struct BuiltIn {
    /// [SP_MCP_06_01] Version of the tool and resource contract.
    pub tools_version: String,
    /// [SP_MCP_02_01] Server instructions: one paragraph for the agent host.
    pub instructions: String,
    /// The `tools/list` descriptors, in the catalogue's order.
    pub tools: Vec<Value>,
    /// The `resources/list` descriptors.
    pub resources: Value,
    /// The `resources/templates/list` descriptors.
    pub templates: Value,
}

impl BuiltIn {
    /// The descriptor of the tool `name`.
    pub fn tool(&self, name: &str) -> Option<&Value> {
        self.tools.iter().find(|tool| tool.get("name").and_then(Value::as_str) == Some(name))
    }
}

fn read() -> BuiltIn {
    // the texts are part of the program: one that does not read is a defect a test finds, and
    // the endpoint then serves an empty catalogue
    let tools: Value = serde_json::from_str(TOOLS).unwrap_or(Value::Null);
    let resources: Value = serde_json::from_str(RESOURCES).unwrap_or(Value::Null);
    let text = |value: &Value, key: &str| value.get(key).and_then(Value::as_str).unwrap_or_default().to_string();
    let list = |value: &Value, key: &str| value.get(key).filter(|v| v.is_array()).cloned().unwrap_or_else(|| Value::Array(Vec::new()));
    BuiltIn {
        tools_version: text(&tools, "toolsVersion"),
        instructions: text(&tools, "instructions"),
        tools: tools.get("tools").and_then(Value::as_array).cloned().unwrap_or_default(),
        resources: list(&resources, "resources"),
        templates: list(&resources, "templates"),
    }
}

pub fn built_in() -> &'static BuiltIn {
    static BUILT_IN: OnceLock<BuiltIn> = OnceLock::new();
    BUILT_IN.get_or_init(read)
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn the_files_of_the_catalogue_read() {
        let c = built_in();
        assert!(!c.tools_version.is_empty());
        assert!(c.instructions.starts_with("CircuitJS1 circuit simulator") && c.instructions.ends_with(&format!("toolsVersion {}.", c.tools_version)));
        let names: Vec<&str> = c.tools.iter().filter_map(|t| t["name"].as_str()).collect();
        assert_eq!(
            names,
            [
                "circuit_types", "circuit_documents", "circuit_import", "circuit_edit", "circuit_get", "circuit_connectivity",
                "circuit_read", "circuit_render", "circuit_layout", "circuit_sim", "circuit_run", "circuit_diagnostics",
                "circuit_checkpoint", "circuit_history", "circuit_file"
            ]
        );
        for tool in &c.tools {
            let keys: Vec<&str> = tool.as_object().unwrap().keys().map(String::as_str).collect();
            assert_eq!(keys, ["name", "title", "description", "inputSchema", "outputSchema", "annotations"]);
        }
        assert_eq!(c.resources.as_array().map(Vec::len), Some(4));
        assert_eq!(c.templates.as_array().map(Vec::len), Some(3));
        assert_eq!(c.templates[1]["uriTemplate"], "circuitjs://documents/{doc}/circuit");
        assert!(AGENT_FORMAT.contains("grid"));
        assert!(c.tool("circuit_get").is_some() && c.tool("circuit_nope").is_none());
    }
}
