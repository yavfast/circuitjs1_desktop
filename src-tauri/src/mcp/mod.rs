//! [SP_DSH_02_07] The agent endpoint of a window: the behaviour of the MCP server
//! ([SP_MCP](../../../docs/mcp-server.sp.md)) served by the core. One listener per application
//! window; a tool reaches the page's Agent API through the relay.
//!
//! The modules port `mcp/server/src/` (the in-page server of the NW.js shell): `http` ← http.js,
//! `protocol` ← protocol.js with the SDK's dispatch, `registry` ← registry.js, `validate` ←
//! validate.js, `relay` ← agent.js, `endpoint` ← index.js.

pub mod endpoint;
pub mod http;
pub mod protocol;
pub mod registry;
pub mod relay;
pub mod text;
pub mod tools;
pub mod validate;

/// [SP_MCP_06_01] Version of the tool and resource contract (`TOOLS_VERSION` of index.js).
pub const TOOLS_VERSION: &str = "1.7";

/// [SP_MCP_02_01] Served initialize-based revisions, newest first.
pub const PROTOCOL_REVISIONS: [&str; 2] = ["2025-11-25", "2025-06-18"];

/// A request without the `MCP-Protocol-Version` header is treated as this revision.
pub const DEFAULT_HEADER_REVISION: &str = "2025-06-18";

/// [SP_MCP_02_01] Server instructions: one paragraph for the agent host (`INSTRUCTIONS` of index.js).
pub fn instructions() -> String {
    format!(
        "CircuitJS1 circuit simulator (one running app window). Coordinates are grid cells \
         (1 cell = 16 px, on a half-cell lattice); build a circuit with circuit_import or circuit_edit, \
         then verify it in this loop: read the connectivity report, run the simulation (circuit_run), \
         measure (circuit_read or the run probes) and fix what the issues name; before reporting a \
         drawing, call circuit_layout (texts crossed or overlapping) and look at the render. Tools act on the \
         active document unless `doc` names another. The agent skill for this server is \
         circuitjs-circuits; toolsVersion {TOOLS_VERSION}."
    )
}

/// Cuts client-supplied text echoed in a message (object keys, tool names, URIs) to `max`
/// characters, with a mark that it was cut.
pub fn clip(text: &str, max: usize) -> String {
    if text.chars().count() > max {
        let mut cut: String = text.chars().take(max).collect();
        cut.push('…');
        cut
    } else {
        text.to_string()
    }
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn an_echoed_text_is_cut_with_a_mark() {
        assert_eq!(clip("abc", 3), "abc");
        assert_eq!(clip("abcd", 3), "abc…");
        assert_eq!(clip("жжжж", 2), "жж…");
    }
}
