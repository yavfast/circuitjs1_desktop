//! [SP_MCP_01_02] [SP_MCP_04_02] The instance registry: one JSON record per listening endpoint in
//! `<user home>/.circuitjs1/instances/<instanceId>.json` (user-only), written atomically (a
//! temporary file, then a rename) and removed by its owner when the endpoint stops. A starting
//! endpoint deletes the records of dead processes. A port of `mcp/server/src/registry.js`; under
//! the core every window's record carries the pid of the core ([SP_DSH_02_07]).

use std::fs;
use std::io::{self, Write};
use std::path::{Path, PathBuf};
use std::sync::Mutex;
use std::time::{SystemTime, UNIX_EPOCH};

use serde_json::{json, Value};

use super::catalogue::built_in;
use super::PROTOCOL_REVISIONS;

const RECORD_SUFFIX: &str = ".json";
const TEMP_SUFFIX: &str = ".json.tmp";

/// The path every endpoint serves.
pub const MCP_PATH: &str = "/mcp";

/// The instance directory of the user whose home this is.
pub fn instance_dir(home: &Path) -> PathBuf {
    home.join(".circuitjs1").join("instances")
}

/// Whether a process with this pid exists (not permitted to signal it: it exists, another
/// user's).
#[cfg(unix)]
pub fn pid_alive(pid: u64) -> bool {
    let Ok(pid) = libc::pid_t::try_from(pid) else {
        return false;
    };
    if pid <= 0 {
        return false;
    }
    // SAFETY: signal 0 sends nothing; the call only reports whether the process can be signalled.
    if unsafe { libc::kill(pid, 0) } == 0 {
        return true;
    }
    io::Error::last_os_error().raw_os_error() == Some(libc::EPERM)
}

/// Other systems: no record is judged dead, so none is deleted.
#[cfg(not(unix))]
pub fn pid_alive(_pid: u64) -> bool {
    true
}

/// A file name of the registry: `<pid>-<startedAtMs>.json`, or its temporary file with `.tmp`.
#[derive(Debug, PartialEq)]
pub struct RecordName {
    pub stem: String,
    /// none when the digits are more than a pid can be
    pub pid: Option<u64>,
    pub temp: bool,
}

/// Reads a file name of the registry; none for any other name — only files named like an
/// instance record are ever read or deleted.
pub fn parse_record_name(name: &str) -> Option<RecordName> {
    let (stem, temp) = match name.strip_suffix(TEMP_SUFFIX) {
        Some(stem) => (stem, true),
        None => (name.strip_suffix(RECORD_SUFFIX)?, false),
    };
    let (pid, started) = stem.split_once('-')?;
    let digits = |text: &str| !text.is_empty() && text.bytes().all(|b| b.is_ascii_digit());
    if !digits(pid) || !digits(started) {
        return None;
    }
    Some(RecordName { stem: stem.to_string(), pid: pid.parse().ok(), temp })
}

/// Deletes the records, and the unfinished record files, of processes that no longer exist.
/// Only regular files (no links) with a registry name are considered. A record is deleted only
/// when its content matches its name — `instanceId` is the name's stem, `pid` the name's pid —
/// and that pid is dead; an unfinished file when the pid of its name is dead. A record that
/// cannot be read, or does not match its name, is left alone: it is not ours to judge.
/// Returns the names removed ([SP_DSH_01_06] `removedRecords` is their count).
pub fn remove_dead_records(dir: &Path) -> Vec<String> {
    let mut removed = Vec::new();
    let Ok(entries) = fs::read_dir(dir) else {
        return removed;
    };
    for entry in entries.flatten() {
        let Some(name) = entry.file_name().to_str().map(str::to_string) else {
            continue;
        };
        let Some(parsed) = parse_record_name(&name) else {
            continue;
        };
        let file = entry.path();
        if !fs::symlink_metadata(&file).map(|m| m.file_type().is_file()).unwrap_or(false) {
            continue;
        }
        if !parsed.temp {
            let Some(record) = fs::read(&file).ok().and_then(|bytes| serde_json::from_slice::<Value>(&bytes).ok()) else {
                continue;
            };
            let same_id = record.get("instanceId").and_then(Value::as_str) == Some(parsed.stem.as_str());
            let same_pid = parsed.pid.is_some() && record.get("pid").and_then(Value::as_u64) == parsed.pid;
            if !same_id || !same_pid {
                continue;
            }
        }
        // digits no pid can have name no living process
        if parsed.pid.is_some_and(pid_alive) {
            continue;
        }
        // an error: another endpoint removed it first
        if fs::remove_file(&file).is_ok() {
            removed.push(name);
        }
    }
    removed
}

#[cfg(unix)]
fn user_only_directory(dir: &Path) -> io::Result<()> {
    use std::os::unix::fs::{DirBuilderExt, PermissionsExt};
    fs::DirBuilder::new().recursive(true).mode(0o700).create(dir)?;
    // the mode of a new directory is masked, and an older directory may be wider; a file system
    // without permission bits refuses, which changes nothing
    let _ = fs::set_permissions(dir, fs::Permissions::from_mode(0o700));
    Ok(())
}

#[cfg(not(unix))]
fn user_only_directory(dir: &Path) -> io::Result<()> {
    fs::create_dir_all(dir)
}

#[cfg(unix)]
fn user_only_file(file: &Path) -> io::Result<fs::File> {
    use std::os::unix::fs::{OpenOptionsExt, PermissionsExt};
    let opened = fs::OpenOptions::new().write(true).create(true).truncate(true).mode(0o600).open(file)?;
    let _ = opened.set_permissions(fs::Permissions::from_mode(0o600));
    Ok(opened)
}

#[cfg(not(unix))]
fn user_only_file(file: &Path) -> io::Result<fs::File> {
    fs::File::create(file)
}

/// Writes `record` as `<dir>/<instanceId>.json` atomically, for the user only; gives the path.
pub fn write_record(dir: &Path, instance_id: &str, record: &Value) -> io::Result<PathBuf> {
    user_only_directory(dir)?;
    let file = dir.join(format!("{instance_id}{RECORD_SUFFIX}"));
    let temp = dir.join(format!("{instance_id}{TEMP_SUFFIX}"));
    let mut text = serde_json::to_string_pretty(record).map_err(io::Error::other)?;
    text.push('\n');
    let written = user_only_file(&temp).and_then(|mut opened| opened.write_all(text.as_bytes()));
    if let Err(e) = written.and_then(|()| fs::rename(&temp, &file)) {
        let _ = fs::remove_file(&temp);
        return Err(e);
    }
    Ok(file)
}

/// Deletes a record file; a missing file is not an error.
pub fn remove_record(file: &Path) {
    let _ = fs::remove_file(file);
}

/// [SP_DSH_02_07] "Instance record": gives each endpoint of the run a `startedAtMs` larger than
/// any given before, so the records of the windows of one process have different names.
#[derive(Default)]
pub struct StartTimes {
    last: Mutex<u64>,
}

impl StartTimes {
    pub fn next(&self) -> u64 {
        let now = SystemTime::now().duration_since(UNIX_EPOCH).map(|d| d.as_millis() as u64).unwrap_or(0);
        self.next_after(now)
    }

    fn next_after(&self, now: u64) -> u64 {
        let mut last = self.last.lock().unwrap_or_else(|e| e.into_inner());
        *last = now.max(*last + 1);
        *last
    }
}

fn is_loopback(host: &str) -> bool {
    host == "localhost" || host == "::1" || host.starts_with("127.")
}

fn is_wildcard(host: &str) -> bool {
    host == "0.0.0.0" || host == "::"
}

fn url_of(host: &str, port: u16) -> String {
    if host.contains(':') {
        format!("http://[{host}]:{port}{MCP_PATH}")
    } else {
        format!("http://{host}:{port}{MCP_PATH}")
    }
}

/// [SP_MCP_01_02] `urls`: the loopback URL first; then, for an address that means every
/// interface, one URL per IPv4 address of the machine that is not internal (`machine`). An
/// endpoint bound to one specific address is reachable only there, so its own URL stands alone.
pub fn urls_for(host: &str, port: u16, machine: &[String]) -> Vec<String> {
    if is_loopback(host) {
        return vec![url_of(if host == "::1" { "::1" } else { "127.0.0.1" }, port)];
    }
    if !is_wildcard(host) {
        return vec![url_of(host, port)];
    }
    let mut urls = vec![url_of("127.0.0.1", port)];
    for address in machine {
        let url = url_of(address, port);
        if !urls.contains(&url) {
            urls.push(url);
        }
    }
    urls
}

/// The IPv4 addresses of the machine's interfaces that are not loopback ones.
#[cfg(unix)]
pub fn machine_addresses() -> Vec<String> {
    let mut found = Vec::new();
    let mut list: *mut libc::ifaddrs = std::ptr::null_mut();
    // SAFETY: getifaddrs fills `list` with a chain it allocates; it is read only while the call
    // succeeded and freed once below.
    if unsafe { libc::getifaddrs(&mut list) } != 0 {
        return found;
    }
    let mut at = list;
    while !at.is_null() {
        // SAFETY: `at` is a node of the chain getifaddrs gave, not freed yet.
        let entry = unsafe { &*at };
        at = entry.ifa_next;
        if entry.ifa_addr.is_null() || entry.ifa_flags & libc::IFF_LOOPBACK as libc::c_uint != 0 {
            continue;
        }
        // SAFETY: a non-null ifa_addr points to a sockaddr; its family says which form it has.
        if i32::from(unsafe { (*entry.ifa_addr).sa_family }) != libc::AF_INET {
            continue;
        }
        // SAFETY: the family is AF_INET, so the address is a sockaddr_in.
        let v4 = unsafe { &*(entry.ifa_addr as *const libc::sockaddr_in) };
        let address = std::net::Ipv4Addr::from(u32::from_be(v4.sin_addr.s_addr));
        if !address.is_loopback() {
            found.push(address.to_string());
        }
    }
    // SAFETY: `list` came from the successful getifaddrs above and is not used after this.
    unsafe { libc::freeifaddrs(list) };
    found
}

#[cfg(not(unix))]
pub fn machine_addresses() -> Vec<String> {
    Vec::new()
}

/// [SP_MCP_01_02] The instance record of one endpoint; `time` is `started_at_ms` as an ISO text.
pub fn record(pid: u32, started_at_ms: u64, time: &str, port: u16, host: &str, urls: &[String], app_version: &str, title: &str) -> Value {
    json!({
        "instanceId": instance_id(pid, started_at_ms),
        "pid": pid,
        "port": port,
        "host": host,
        "urls": urls,
        "appVersion": app_version,
        "startedAt": time,
        "title": title,
        "protocolRevisions": PROTOCOL_REVISIONS,
        "toolsVersion": built_in().tools_version,
    })
}

pub fn instance_id(pid: u32, started_at_ms: u64) -> String {
    format!("{pid}-{started_at_ms}")
}

#[cfg(test)]
mod tests {
    use super::*;

    fn scratch(name: &str) -> PathBuf {
        let dir = std::env::temp_dir().join(format!("circuitjs-registry-test-{}-{name}", std::process::id()));
        let _ = fs::remove_dir_all(&dir);
        fs::create_dir_all(&dir).expect("a scratch directory");
        dir
    }

    /// A pid no process has: a child that has ended and was waited for.
    fn dead_pid() -> u64 {
        let mut child = std::process::Command::new("true").spawn().expect("a child process");
        let pid = u64::from(child.id());
        child.wait().expect("the child ends");
        pid
    }

    #[test]
    fn only_registry_names_are_read() {
        assert_eq!(parse_record_name("12-34.json"), Some(RecordName { stem: "12-34".into(), pid: Some(12), temp: false }));
        assert_eq!(parse_record_name("12-34.json.tmp"), Some(RecordName { stem: "12-34".into(), pid: Some(12), temp: true }));
        let long = parse_record_name("99999999999999999999999-1.json").expect("a registry name");
        assert_eq!(long.pid, None);
        for other in ["garbage.json", "12-.json", "-34.json", "12-34.txt", "12-34.json.bak", "a12-34.json", "12-3x4.json", "12-34-5.json"] {
            assert_eq!(parse_record_name(other), None, "{other}");
        }
    }

    #[cfg(unix)]
    #[test]
    fn the_files_of_dead_processes_are_removed_and_nothing_else() {
        let dir = scratch("dead");
        let dead = dead_pid();
        let me = u64::from(std::process::id());
        let rec = |pid: u64| json!({"instanceId": format!("{pid}-1700000000000"), "pid": pid}).to_string();
        fs::write(dir.join(format!("{dead}-1700000000000.json")), rec(dead)).unwrap();
        fs::write(dir.join(format!("{dead}-1700000000001.json.tmp")), "{").unwrap();
        fs::write(dir.join(format!("{dead}-1700000000002.json")), rec(me)).unwrap(); // content does not match its name
        fs::write(dir.join(format!("{dead}-1700000000003.json")), "not json").unwrap();
        fs::write(dir.join(format!("{me}-1700000000000.json")), rec(me)).unwrap(); // a living process
        fs::write(dir.join("garbage.json"), "not json").unwrap();
        fs::write(dir.join("README.txt"), "x").unwrap();
        std::os::unix::fs::symlink(dir.join("README.txt"), dir.join(format!("{dead}-1700000000004.json.tmp"))).unwrap();

        let mut removed = remove_dead_records(&dir);
        removed.sort();
        assert_eq!(removed, vec![format!("{dead}-1700000000000.json"), format!("{dead}-1700000000001.json.tmp")]);
        let mut left: Vec<String> = fs::read_dir(&dir).unwrap().map(|e| e.unwrap().file_name().into_string().unwrap()).collect();
        left.sort();
        assert_eq!(left.len(), 6, "{left:?}");
        assert_eq!(remove_dead_records(&dir.join("absent")), Vec::<String>::new());
        let _ = fs::remove_dir_all(&dir);
    }

    #[cfg(unix)]
    #[test]
    fn a_record_is_written_whole_and_for_the_user_only() {
        use std::os::unix::fs::PermissionsExt;
        let dir = scratch("write").join(".circuitjs1").join("instances");
        let urls = urls_for("127.0.0.1", 7311, &[]);
        let record = record(42, 1_700_000_000_000, "2023-11-14T22:13:20.000Z", 7311, "127.0.0.1", &urls, "1.3.2", "a title");
        let file = write_record(&dir, "42-1700000000000", &record).expect("the record is written");
        assert_eq!(file.file_name().unwrap(), "42-1700000000000.json");
        assert_eq!(fs::metadata(&dir).unwrap().permissions().mode() & 0o777, 0o700);
        assert_eq!(fs::metadata(&file).unwrap().permissions().mode() & 0o777, 0o600);
        let text = fs::read_to_string(&file).unwrap();
        assert!(text.starts_with("{\n  \"instanceId\": \"42-1700000000000\",\n  \"pid\": 42,\n  \"port\": 7311,") && text.ends_with("}\n"), "{text}");
        let read: Value = serde_json::from_str(&text).unwrap();
        assert_eq!(read["protocolRevisions"], json!(["2025-11-25", "2025-06-18"]));
        assert_eq!(read["toolsVersion"], "1.7");
        assert!(!dir.join("42-1700000000000.json.tmp").exists());
        remove_record(&file);
        remove_record(&file); // a missing file is not an error
        assert!(!file.exists());
        let _ = fs::remove_dir_all(dir.parent().unwrap().parent().unwrap());
    }

    #[test]
    fn start_times_grow_strictly() {
        let times = StartTimes::default();
        assert_eq!(times.next_after(100), 100);
        assert_eq!(times.next_after(100), 101);
        assert_eq!(times.next_after(90), 102);
        assert_eq!(times.next_after(500), 500);
    }

    #[test]
    fn the_urls_follow_the_listening_address() {
        let machine = vec!["192.168.1.5".to_string(), "10.0.0.2".to_string()];
        assert_eq!(urls_for("127.0.0.1", 7311, &machine), ["http://127.0.0.1:7311/mcp"]);
        assert_eq!(urls_for("localhost", 7311, &machine), ["http://127.0.0.1:7311/mcp"]);
        assert_eq!(urls_for("::1", 7311, &machine), ["http://[::1]:7311/mcp"]);
        assert_eq!(urls_for("192.168.1.5", 7400, &machine), ["http://192.168.1.5:7400/mcp"]);
        assert_eq!(urls_for("fe80::1", 7400, &machine), ["http://[fe80::1]:7400/mcp"]);
        assert_eq!(
            urls_for("0.0.0.0", 7311, &machine),
            ["http://127.0.0.1:7311/mcp", "http://192.168.1.5:7311/mcp", "http://10.0.0.2:7311/mcp"]
        );
        assert_eq!(urls_for("::", 7311, &[]), ["http://127.0.0.1:7311/mcp"]);
    }

    #[cfg(unix)]
    #[test]
    fn a_process_is_told_from_no_process() {
        assert!(pid_alive(u64::from(std::process::id())));
        assert!(!pid_alive(dead_pid()));
        assert!(!pid_alive(0));
        assert!(!pid_alive(u64::MAX));
    }
}
