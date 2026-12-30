//! [SP_DSH_02_07] The agent endpoint of a window: the behaviour of the MCP server
//! ([SP_MCP](../../../docs/mcp-server.sp.md)) served by the core. One listener per application
//! window; a tool reaches the page's Agent API through the relay.
//!
//! The modules: `http` and `protocol` carry a request, `endpoint` holds the listener of a window,
//! `registry` its instance record, `relay` the calls of the page's Agent API, `tools`, `validate`
//! and `shaping` a tool call and its result, `resources` the resources, `catalogue` the
//! descriptors built into the program.

pub mod catalogue;
pub mod endpoint;
pub mod http;
pub mod protocol;
pub mod registry;
pub mod relay;
pub mod resources;
pub mod shaping;
pub mod text;
pub mod tools;
pub mod validate;

/// [SP_MCP_02_01] Served initialize-based revisions, newest first.
pub const PROTOCOL_REVISIONS: [&str; 2] = ["2025-11-25", "2025-06-18"];

/// A request without the `MCP-Protocol-Version` header is treated as this revision.
pub const DEFAULT_HEADER_REVISION: &str = "2025-06-18";

/// A checksum the tests and the script that recorded their expected values both compute: FNV-1a
/// over the UTF-16 units of a text.
#[cfg(test)]
pub(crate) fn sum(text: &str) -> u32 {
    text.encode_utf16().fold(0x811c_9dc5_u32, |hash, unit| (hash ^ u32::from(unit)).wrapping_mul(0x0100_0193))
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
