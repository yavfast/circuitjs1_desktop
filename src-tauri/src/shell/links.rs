//! [SP_DSH_02_05] Link operations of the seam: an address opened in the user's default program,
//! and the handler of the application's own links ([SP_PLT_02_09]).
//!
//! An address is opened with the system's own tool, started directly: no plugin of the shell is
//! added for it ([PL_DSH_DEC_05]).

use std::{
    fs, io,
    path::{Path, PathBuf},
    process::{Command, Stdio},
    sync::{mpsc, Arc, Mutex},
    time::{Duration, Instant},
};

use serde_json::{json, Value};

use super::{files::io_error, ShellError};

/// [SP_DSH_03_04] the longest address `links.openExternal` takes, in characters as the page
/// counts them (UTF-16 units).
pub const URL_MAX: usize = 2000;

const OPENED_SCHEMES: [&str; 3] = ["http", "https", "mailto"];

/// [SP_PLT_02_09] the handler file and the kind of address it registers for.
pub const HANDLER_ENTRY: &str = "circuitjs1-desktop.desktop";
const HANDLER_KIND: &str = "x-scheme-handler/circuitjs1";

/// how long the registration command may run
const REGISTER_LIMIT: Duration = Duration::from_secs(15);
/// The most bytes of the registration command's error output that go into a refusal.
const SAID_MAX: usize = 2000;

// ---------------------------------------------------------------------------- links.openExternal

/// The scheme of an address: a letter, then letters, digits, `+`, `.`, `-`, up to the colon.
fn scheme_of(url: &str) -> Option<&str> {
    let (scheme, _) = url.split_once(':')?;
    let mut bytes = scheme.bytes();
    let starts = bytes.next().is_some_and(|b| b.is_ascii_alphabetic());
    (starts && bytes.all(|b| b.is_ascii_alphanumeric() || matches!(b, b'+' | b'.' | b'-'))).then_some(scheme)
}

/// [SP_DSH_03_04] What `links.openExternal` takes: an `http`, `https` or `mailto` address of at
/// most `URL_MAX` characters. The refusals and their order are those of the provider `nwjs`.
pub fn check_address(url: &str) -> Result<(), ShellError> {
    let Some(scheme) = scheme_of(url) else {
        return Err(ShellError::invalid("an address with a scheme is needed"));
    };
    if url.encode_utf16().count() > URL_MAX {
        return Err(ShellError::invalid(format!("an address of at most {URL_MAX} characters is needed")));
    }
    if url.chars().any(char::is_control) {
        return Err(ShellError::invalid("an address without control characters is needed"));
    }
    if !OPENED_SCHEMES.contains(&scheme.to_ascii_lowercase().as_str()) {
        return Err(ShellError::not_allowed("only http, https and mailto addresses are opened"));
    }
    Ok(())
}

/// `links.openExternal`: the address goes to the user's default program for it.
pub fn open_external(url: &str) -> Result<Value, ShellError> {
    check_address(url)?;
    open_with_the_system(url).map_err(|e| io_error(&e))?;
    Ok(json!({}))
}

/// Starts the system's opener with the address as its one argument — no shell reads it. The
/// opener is not waited for: on some systems it lives as long as the program it started. A
/// thread takes its end, so no finished process is left behind, and logs a failure.
#[cfg(target_os = "linux")]
fn open_with_the_system(url: &str) -> io::Result<()> {
    let mut opener =
        Command::new("xdg-open").arg(url).stdin(Stdio::null()).stdout(Stdio::null()).stderr(Stdio::null()).spawn()?;
    std::thread::spawn(move || match opener.wait() {
        Ok(status) if !status.success() => crate::logs::warn(&format!("the system's opener ended with {status}")),
        Err(e) => crate::logs::warn(&format!("the system's opener was not waited for: {e}")),
        Ok(_) => {}
    });
    Ok(())
}

#[cfg(not(target_os = "linux"))]
fn open_with_the_system(_url: &str) -> io::Result<()> {
    Err(io::Error::new(io::ErrorKind::Unsupported, "this build opens no address on this system yet"))
}

// ---------------------------------------------------------------------------- the handler

/// The desktop entry that makes this copy of the program the handler of the application's
/// links: where it is, and what it holds.
#[derive(Debug, PartialEq)]
pub struct Entry {
    pub folder: PathBuf,
    pub path: PathBuf,
    pub text: String,
}

/// Desktop Entry Specification: an argument in double quotes, then the escapes of a string
/// value; quotes only where they are needed, as the provider `nwjs` writes it.
fn quote(argument: &str) -> String {
    let argument = argument.replace('%', "%%");
    let needs = |c: char| c.is_whitespace() || "\"'\\><~|&;$*?#()`".contains(c);
    if !argument.chars().any(needs) {
        return argument;
    }
    let mut quoted = String::from("\"");
    for c in argument.chars() {
        match c {
            // the argument's escape, then the string value doubles its backslash
            '"' | '`' | '$' => {
                quoted.push_str("\\\\");
                quoted.push(c);
            }
            '\\' => quoted.push_str("\\\\\\\\"),
            c => quoted.push(c),
        }
    }
    quoted.push('"');
    quoted
}

/// [SP_DSH_02_05] The entry of a program at `program`: it starts the program directly with the
/// link as its argument. `data_home` is the user's data directory (`XDG_DATA_HOME`).
pub fn entry_of(program: &str, data_home: &Path) -> Entry {
    let folder = data_home.join("applications");
    let text = [
        "[Desktop Entry]",
        "Type=Application",
        "Version=1.5",
        "Name=CircuitJS1",
        "Comment=Electronic circuit simulator",
        // an icon by its name: the packages install it under the program's name
        "Icon=circuitjs1-desktop",
        &format!("Exec={} %u", quote(program)),
        "Terminal=false",
        "Categories=Education;Electronics;",
        "MimeType=x-scheme-handler/circuitjs1;",
        "",
    ]
    .join("\n");
    Entry { path: folder.join(HANDLER_ENTRY), folder, text }
}

/// The user's data directory: `XDG_DATA_HOME` when it is an absolute path, else
/// `.local/share` of the home directory.
fn data_home(xdg_data_home: Option<std::ffi::OsString>, home: Option<std::ffi::OsString>) -> Option<PathBuf> {
    let absolute = |v: std::ffi::OsString| Some(PathBuf::from(v)).filter(|p| p.is_absolute());
    xdg_data_home.and_then(absolute).or_else(|| home.and_then(absolute).map(|h| h.join(".local").join("share")))
}

/// The entry of this copy of the program; none where the handler is not supported — off Linux,
/// or when the program's own path or the user's data directory is not known.
pub fn this_entry() -> Option<Entry> {
    if !cfg!(target_os = "linux") {
        return None;
    }
    let program = std::env::current_exe().ok()?;
    let data = data_home(std::env::var_os("XDG_DATA_HOME"), std::env::var_os("HOME"))?;
    // a path that is not Unicode cannot be written into the entry
    Some(entry_of(program.to_str()?, &data))
}

/// "`on` when the file exists and names this copy of the program."
fn is_on(entry: &Entry) -> bool {
    fs::read_to_string(&entry.path).is_ok_and(|text| text == entry.text)
}

/// `links.handlerState`.
pub fn handler_state(entry: Option<&Entry>) -> Value {
    json!({ "supported": entry.is_some(), "on": entry.is_some_and(is_on) })
}

fn remove(entry: &Entry) -> io::Result<()> {
    match fs::remove_file(&entry.path) {
        Err(e) if e.kind() != io::ErrorKind::NotFound => Err(e),
        _ => Ok(()),
    }
}

/// `links.setHandler`. `register` makes the system take the written entry as the handler; when
/// it fails the entry this call wrote is removed again and its reason is the refusal.
pub fn set_handler(entry: Option<&Entry>, on: bool, register: impl FnOnce() -> Result<(), String>) -> Result<Value, ShellError> {
    let Some(entry) = entry else {
        return Err(ShellError::unavailable("this copy of the program cannot take over the links"));
    };
    if !on {
        remove(entry).map_err(|e| io_error(&e))?;
        return Ok(json!({ "on": false }));
    }
    fs::create_dir_all(&entry.folder).and_then(|()| fs::write(&entry.path, &entry.text)).map_err(|e| io_error(&e))?;
    if let Err(reason) = register() {
        let _ = remove(entry);
        return Err(ShellError::io_error(reason));
    }
    Ok(json!({ "on": true }))
}

/// The registration of [SP_PLT_02_09]: `xdg-mime default <entry> x-scheme-handler/circuitjs1`,
/// ended when it runs longer than its limit. The reason of a failure starts with an error name,
/// as every `io_error` message does.
pub fn register_with_the_system() -> Result<(), String> {
    let mut command = Command::new("xdg-mime")
        .args(["default", HANDLER_ENTRY, HANDLER_KIND])
        .stdin(Stdio::null())
        .stdout(Stdio::null())
        .stderr(Stdio::piped())
        .spawn()
        .map_err(|e| super::files::system_text(&e))?;
    // The command's error output is read while it runs: a full pipe would hold the command. Its
    // end is not waited for without a limit: a descendant that outlives the command may keep
    // the pipe open.
    let said = Arc::new(Mutex::new(Vec::new()));
    let (ended, end) = mpsc::channel();
    if let Some(mut err) = command.stderr.take() {
        let said = said.clone();
        std::thread::spawn(move || {
            use io::Read;
            let mut part = [0u8; 512];
            while let Ok(n) = err.read(&mut part) {
                if n == 0 {
                    break;
                }
                let mut kept = said.lock().unwrap_or_else(|e| e.into_inner());
                let room = SAID_MAX.saturating_sub(kept.len());
                kept.extend_from_slice(&part[..n.min(room)]);
            }
            let _ = ended.send(());
        });
    }
    let started = Instant::now();
    let status = loop {
        match command.try_wait() {
            Ok(Some(status)) => break status,
            Ok(None) if started.elapsed() < REGISTER_LIMIT => std::thread::sleep(Duration::from_millis(50)),
            Ok(None) => {
                let _ = command.kill();
                let _ = command.wait();
                return Err(format!("ETIMEDOUT: xdg-mime did not end within {} s", REGISTER_LIMIT.as_secs()));
            }
            Err(e) => {
                let _ = command.kill();
                return Err(super::files::system_text(&e));
            }
        }
    };
    if status.success() {
        return Ok(());
    }
    // the command's own words, cut: they go into a message to the user
    let _ = end.recv_timeout(Duration::from_millis(300));
    let said = String::from_utf8_lossy(&said.lock().unwrap_or_else(|e| e.into_inner())).trim().to_string();
    Err(format!("EIO: xdg-mime ended with {status}{}{said}", if said.is_empty() { "" } else { ": " }))
}

#[cfg(test)]
mod tests {
    use super::*;

    // SP_DSH_05_01 "links.openExternal — allowed and refused" (the refusals; the browser opens in the shell layer)
    #[test]
    fn only_web_and_mail_addresses_of_a_bounded_length_pass() {
        for ok in ["https://example.com/a?b=c#d", "HTTP://example.com", "mailto:someone@example.com"] {
            assert!(check_address(ok).is_ok(), "{ok}");
        }
        for (bad, code) in [
            ("file:///etc/passwd", "not_allowed"),
            ("javascript:alert(1)", "not_allowed"),
            ("circuitjs1://open?ctz=x", "not_allowed"),
            ("example.com", "invalid"),
            ("//example.com", "invalid"),
            (":x", "invalid"),
            ("1http://x", "invalid"),
            ("", "invalid"),
            ("https://example.com/\nx", "invalid"),
        ] {
            assert_eq!(check_address(bad).unwrap_err().code, code, "{bad:?}");
            assert_eq!(open_external(bad).unwrap_err().code, code, "{bad:?}");
        }
        let longest = format!("https://example.com/{}", "a".repeat(URL_MAX - 20));
        assert!(check_address(&longest).is_ok());
        assert_eq!(check_address(&format!("{longest}a")).unwrap_err().code, "invalid");
        // the length is checked before the scheme, as under nwjs
        assert_eq!(check_address(&format!("file:///{}", "a".repeat(URL_MAX))).unwrap_err().code, "invalid");
    }

    #[test]
    fn the_entry_starts_the_program_directly_with_the_link() {
        let entry = entry_of("/opt/circuitjs1/circuitjs1-desktop", Path::new("/home/u/.local/share"));
        assert_eq!(entry.path, Path::new("/home/u/.local/share/applications/circuitjs1-desktop.desktop"));
        assert!(entry.text.contains("\nExec=/opt/circuitjs1/circuitjs1-desktop %u\n"), "{}", entry.text);
        assert!(entry.text.contains("\nMimeType=x-scheme-handler/circuitjs1;\n"));
        assert!(entry.text.ends_with('\n'));
        // a path with a space, a percent sign, a dollar and a backslash
        assert_eq!(quote("/a b/c"), "\"/a b/c\"");
        assert_eq!(quote("/a%b"), "/a%%b");
        assert_eq!(quote("/a$b c"), "\"/a\\\\$b c\"");
        assert_eq!(quote("/a\\b"), "\"/a\\\\\\\\b\"");
    }

    #[test]
    fn the_data_directory_is_the_users() {
        let os = |s: &str| Some(std::ffi::OsString::from(s));
        assert_eq!(data_home(os("/data"), os("/home/u")), Some(PathBuf::from("/data")));
        assert_eq!(data_home(os("relative"), os("/home/u")), Some(PathBuf::from("/home/u/.local/share")));
        assert_eq!(data_home(None, os("/home/u")), Some(PathBuf::from("/home/u/.local/share")));
        assert_eq!(data_home(None, None), None);
    }

    // SP_DSH_05_01 "links.setHandler — on, off, failure"
    #[test]
    fn the_handler_goes_on_and_off_and_a_failed_registration_removes_its_file() {
        let dir = std::env::temp_dir().join(format!("circuitjs-core-links-{}", std::process::id()));
        let _ = fs::remove_dir_all(&dir);
        let entry = entry_of("/opt/x/circuitjs1-desktop", &dir);
        assert_eq!(handler_state(Some(&entry)), json!({ "supported": true, "on": false }));
        assert_eq!(handler_state(None), json!({ "supported": false, "on": false }));

        assert_eq!(set_handler(Some(&entry), true, || Ok(())).unwrap(), json!({ "on": true }));
        assert_eq!(fs::read_to_string(&entry.path).unwrap(), entry.text);
        assert_eq!(handler_state(Some(&entry))["on"], true);
        // the file of another copy of the program is not this one's
        let other = entry_of("/elsewhere/circuitjs1-desktop", &dir);
        assert_eq!(handler_state(Some(&other))["on"], false);

        assert_eq!(set_handler(Some(&entry), false, || unreachable!()).unwrap(), json!({ "on": false }));
        assert!(!entry.path.exists());
        assert_eq!(set_handler(Some(&entry), false, || unreachable!()).unwrap(), json!({ "on": false }), "off twice");

        let e = set_handler(Some(&entry), true, || Err("EIO: xdg-mime ended with exit status: 1".to_string())).unwrap_err();
        assert_eq!((e.code, e.message.as_str()), ("io_error", "EIO: xdg-mime ended with exit status: 1"));
        assert!(!entry.path.exists(), "the file this call wrote is removed again");

        assert_eq!(set_handler(None, true, || unreachable!()).unwrap_err().code, "unavailable");
        fs::remove_dir_all(&dir).unwrap();
    }
}
