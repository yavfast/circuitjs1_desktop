//! [SP_DSH_02_06] Start arguments: what a start asks the program to open, and which window gets it.
//!
//! Both parts are plain functions over text and names, so the rules are tested without a window.
//! The forms of a link and of a local web address are those of SP_PLT_02_08; the page's seam
//! reads the same forms for the provider `nwjs` (`war/js/shell.js`), and the two must agree.

use serde::Serialize;

/// [SP_DSH_01_09] The length the senders of links are promised; a longer link never reaches the
/// page as text. Counted as the page counts a string's length (UTF-16 units).
pub const LINK_MAX: usize = 30_000;

const LINK_SCHEME: &str = "circuitjs1:";
const FILE_SCHEME: &str = "file://";
const LOCAL_PAGES: [&str; 6] = [
    "http://localhost",
    "http://127.0.0.1",
    "http://[::1]",
    "https://localhost",
    "https://127.0.0.1",
    "https://[::1]",
];

/// [SP_DSH_01_05] One thing a start asks a window to open.
#[derive(Serialize, Clone, Debug, PartialEq)]
#[serde(tag = "kind")]
pub enum OpenRequest {
    #[serde(rename = "link")]
    Link { value: String },
    #[serde(rename = "file")]
    File { path: String },
    #[serde(rename = "too-long")]
    TooLong,
}

/// The page of the web version on this computer: the host ends where the prefix ends, so
/// "http://localhost.example.com" is another computer.
fn is_local_page(lower: &str) -> bool {
    if lower.starts_with(FILE_SCHEME) {
        return true;
    }
    LOCAL_PAGES.iter().any(|page| {
        lower.starts_with(page) && matches!(lower.as_bytes().get(page.len()), Some(b':' | b'/' | b'?'))
    })
}

/// A link with a circuit: any address of the program's scheme, or the page of the web version on
/// this computer with `ctz` in its query.
fn is_link(argument: &str) -> bool {
    let lower = argument.to_lowercase();
    if lower.starts_with(LINK_SCHEME) {
        return true;
    }
    is_local_page(&lower) && (lower.contains("?ctz=") || lower.contains("&ctz="))
}

/// The path of a `file://` address; an address that is not percent-encoded text is taken as it is.
fn path_of_file_address(address: &str) -> String {
    let mut path = &address[FILE_SCHEME.len()..];
    if path.starts_with("localhost/") {
        path = &path["localhost".len()..];
    }
    percent_decoded(path).unwrap_or_else(|| path.to_string())
}

fn percent_decoded(text: &str) -> Option<String> {
    let bytes = text.as_bytes();
    let mut out = Vec::with_capacity(bytes.len());
    let mut i = 0;
    while i < bytes.len() {
        if bytes[i] == b'%' {
            // two hex digits and nothing else: `from_str_radix` alone would take a sign
            let hex = text.get(i + 1..i + 3).filter(|hex| hex.bytes().all(|b| b.is_ascii_hexdigit()))?;
            out.push(u8::from_str_radix(hex, 16).ok()?);
            i += 3;
        } else {
            out.push(bytes[i]);
            i += 1;
        }
    }
    String::from_utf8(out).ok()
}

/// The arguments of a start as text. A name that is not Unicode keeps its readable part, with
/// the replacement character where a byte was not text: the page then names the file it could
/// not open, where a dropped argument would leave the user with nothing.
pub fn texts_of(arguments: impl Iterator<Item = std::ffi::OsString>) -> Vec<String> {
    arguments.map(|a| a.to_string_lossy().into_owned()).collect()
}

/// [SP_DSH_02_06] `onArguments`, its first half: the OpenRequests of a list of arguments, without
/// the name of the program. A switch, a relative path and anything else is ignored — the folder
/// a second start was made from is not a rule of this program.
pub fn classify<S: AsRef<str>>(arguments: &[S]) -> Vec<OpenRequest> {
    let mut requests = Vec::new();
    for a in arguments {
        let a = a.as_ref();
        if a.starts_with('-') {
            continue;
        }
        if is_link(a) {
            requests.push(if a.encode_utf16().count() > LINK_MAX {
                OpenRequest::TooLong
            } else {
                OpenRequest::Link { value: a.to_string() }
            });
            continue;
        }
        let path = if a.starts_with(FILE_SCHEME) { path_of_file_address(a) } else { a.to_string() };
        if std::path::Path::new(&path).is_absolute() {
            requests.push(OpenRequest::File { path });
        }
    }
    requests
}

/// [SP_DSH_02_06] Which application window a start targets: the focused one, else the one
/// focused last, else the first one. Help windows are never named here.
#[derive(Default, Debug)]
pub struct Targets {
    /// application windows in the order they were created
    created: Vec<String>,
    focused: Option<String>,
    focused_last: Option<String>,
}

impl Targets {
    pub fn created(&mut self, label: &str) {
        self.created.push(label.to_string());
    }

    pub fn removed(&mut self, label: &str) {
        self.created.retain(|l| l != label);
        if self.focused.as_deref() == Some(label) {
            self.focused = None;
        }
        if self.focused_last.as_deref() == Some(label) {
            self.focused_last = None;
        }
    }

    pub fn focus_changed(&mut self, label: &str, focused: bool) {
        if !self.created.iter().any(|l| l == label) {
            return;
        }
        if focused {
            self.focused = Some(label.to_string());
            self.focused_last = Some(label.to_string());
        } else if self.focused.as_deref() == Some(label) {
            self.focused = None;
        }
    }

    pub fn target(&self) -> Option<&str> {
        self.focused.as_deref().or(self.focused_last.as_deref()).or(self.created.first().map(String::as_str))
    }

    pub fn is_empty(&self) -> bool {
        self.created.is_empty()
    }
}

#[cfg(test)]
mod tests {
    use super::*;

    fn link(value: &str) -> OpenRequest {
        OpenRequest::Link { value: value.to_string() }
    }

    fn file(path: &str) -> OpenRequest {
        OpenRequest::File { path: path.to_string() }
    }

    // SP_DSH_05_01 "onArguments | classification": a link, a too-long link, an absolute path,
    // a relative path, a switch.
    #[test]
    fn classifies_the_arguments_of_a_start() {
        let long = format!("circuitjs1:open?ctz={}", "A".repeat(LINK_MAX));
        let arguments = vec![
            "circuitjs1:open?ctz=abc".to_string(),
            long,
            "/home/user/circuits/lamp.txt".to_string(),
            "circuits/lamp.txt".to_string(),
            "--remote-debugging-port=9222".to_string(),
        ];
        assert_eq!(
            classify(&arguments),
            vec![link("circuitjs1:open?ctz=abc"), OpenRequest::TooLong, file("/home/user/circuits/lamp.txt")]
        );
    }

    #[test]
    fn a_link_of_exactly_the_limit_arrives() {
        let head = "circuitjs1:open?ctz=";
        let at_limit = format!("{head}{}", "A".repeat(LINK_MAX - head.len()));
        assert_eq!(classify(&[at_limit.clone()]), vec![link(&at_limit)]);
        assert_eq!(classify(&[format!("{at_limit}A")]), vec![OpenRequest::TooLong]);
    }

    #[test]
    fn a_local_web_address_is_a_link_only_with_a_circuit() {
        assert_eq!(
            classify(&["http://localhost:8000/circuitjs.html?ctz=abc"]),
            vec![link("http://localhost:8000/circuitjs.html?ctz=abc")]
        );
        assert_eq!(
            classify(&["HTTPS://127.0.0.1/circuitjs.html?x=1&ctz=abc"]),
            vec![link("HTTPS://127.0.0.1/circuitjs.html?x=1&ctz=abc")]
        );
        // another computer, and the local page without a circuit, are nothing this program opens
        assert_eq!(classify(&["http://localhost.example.com/?ctz=abc", "http://localhost/circuitjs.html"]), vec![]);
        // the scheme of the program is a link whatever follows it
        assert_eq!(classify(&["CircuitJS1:anything"]), vec![link("CircuitJS1:anything")]);
    }

    #[test]
    fn a_file_address_becomes_a_path() {
        assert_eq!(
            classify(&["file:///home/user/my%20circuits/%D0%BB.txt", "file://localhost/tmp/a.txt", "file:///tmp/100%.txt"]),
            vec![file("/home/user/my circuits/л.txt"), file("/tmp/a.txt"), file("/tmp/100%.txt")]
        );
        // a file address with a circuit in its query is a link of the local page
        assert_eq!(
            classify(&["file:///opt/site/circuitjs.html?ctz=abc"]),
            vec![link("file:///opt/site/circuitjs.html?ctz=abc")]
        );
        assert_eq!(classify(&["file://relative.txt"]), vec![]);
        // as the page's decoder: a percent sign without two hex digits leaves the address as it is
        assert_eq!(classify(&["file:///tmp/a%+1b", "file:///tmp/a%-1b"]), vec![file("/tmp/a%+1b"), file("/tmp/a%-1b")]);
    }

    #[cfg(unix)]
    #[test]
    fn an_argument_that_is_not_unicode_is_read_without_a_panic() {
        use std::os::unix::ffi::OsStringExt;
        let arguments = vec![std::ffi::OsString::from_vec(b"/tmp/\xff.txt".to_vec()), std::ffi::OsString::from("/tmp/a.txt")];
        let texts = texts_of(arguments.into_iter());
        assert_eq!(texts, vec!["/tmp/\u{FFFD}.txt".to_string(), "/tmp/a.txt".to_string()]);
        assert_eq!(classify(&texts), vec![file("/tmp/\u{FFFD}.txt"), file("/tmp/a.txt")]);
    }

    #[test]
    fn requests_serialise_as_the_page_reads_them() {
        let json = serde_json::to_string(&vec![link("circuitjs1:x"), file("/a.txt"), OpenRequest::TooLong]).unwrap();
        assert_eq!(
            json,
            r#"[{"kind":"link","value":"circuitjs1:x"},{"kind":"file","path":"/a.txt"},{"kind":"too-long"}]"#
        );
    }

    #[test]
    fn the_target_is_the_focused_window_then_the_last_focused_then_the_first() {
        let mut t = Targets::default();
        assert_eq!(t.target(), None);
        t.created("w1");
        t.created("w2");
        assert_eq!(t.target(), Some("w1"));
        t.focus_changed("w2", true);
        assert_eq!(t.target(), Some("w2"));
        t.focus_changed("w2", false);
        assert_eq!(t.target(), Some("w2"), "the one focused last");
        t.focus_changed("h1", true);
        assert_eq!(t.target(), Some("w2"), "a help window is never a target");
        t.removed("w2");
        assert_eq!(t.target(), Some("w1"));
        t.removed("w1");
        assert!(t.is_empty());
        assert_eq!(t.target(), None);
    }
}
