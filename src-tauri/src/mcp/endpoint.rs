//! [SP_DSH_02_07] [SP_DSH_04_03] The endpoint of a window: `agent.attach` validates the
//! preferences of the page, walks the port range, opens one listener for the window and writes
//! its instance record; `agent.status` reports it; the endpoint stops when its window closes or
//! its page is unloaded. It stands where `mcp/server/src/index.js` (`start`, `stop`, `status`)
//! stood beside the page.

use std::collections::HashMap;
use std::io;
use std::net::{Ipv4Addr, Ipv6Addr, TcpListener as StdListener};
use std::path::PathBuf;
use std::str::FromStr;
use std::sync::{Arc, Mutex, MutexGuard};
use std::time::Duration;

use serde_json::{json, Value};
use tauri::{AppHandle, Manager};
use tokio::sync::watch;
use tokio::task::JoinHandle;

use super::catalogue::built_in;
use super::http;
use super::protocol::Protocol;
use super::registry::{self, StartTimes};
use super::relay::Relay;
use super::resources::PackageText;
use super::tools::{AgentCall, Tools};
use crate::logs;
use crate::shell::files::system_text;
use crate::shell::window::{self, Shell, TITLE_MAX};
use crate::shell::ShellError;

/// How long a closing window waits for its endpoint to give the pending requests their answers.
const STOP_WAIT: Duration = Duration::from_secs(1);

/// [SP_MCP_01_01] The preferences of the server, as `agent.attach` brings them.
#[derive(Debug, PartialEq)]
pub struct Prefs {
    pub enabled: bool,
    pub host: String,
    pub port: u16,
    pub port_range: u16,
    pub title: String,
}

/// An IPv4 dotted quad as the page's own check reads one: four groups of one to three digits,
/// each at most 255.
fn ipv4_of(text: &str) -> Option<Ipv4Addr> {
    let groups: Vec<&str> = text.split('.').collect();
    if groups.len() != 4 {
        return None;
    }
    let mut bytes = [0u8; 4];
    for (byte, group) in bytes.iter_mut().zip(&groups) {
        if group.is_empty() || group.len() > 3 || !group.bytes().all(|b| b.is_ascii_digit()) {
            return None;
        }
        *byte = u8::try_from(group.parse::<u16>().ok()?).ok()?;
    }
    Some(Ipv4Addr::from(bytes))
}

/// The address to listen on for a host of the preferences: `localhost` is the IPv4 loopback,
/// where the URL of the record points.
fn address_of(host: &str) -> Option<std::net::IpAddr> {
    if host == "localhost" {
        return Some(Ipv4Addr::LOCALHOST.into());
    }
    if let Some(v4) = ipv4_of(host) {
        return Some(v4.into());
    }
    // no brackets and no zone: the parser accepts neither
    Ipv6Addr::from_str(host).ok().map(Into::into)
}

/// [SP_DSH_03_03] The arguments of `agent.attach`; a value outside the constraints is `invalid`.
pub fn prefs_of(args: &Value) -> Result<Prefs, ShellError> {
    let enabled = args.get("enabled").and_then(Value::as_bool).ok_or_else(|| ShellError::invalid("enabled must be a boolean"))?;
    let host = args.get("host").and_then(Value::as_str).ok_or_else(|| ShellError::invalid("host must be a string"))?.trim().to_string();
    if address_of(&host).is_none() {
        return Err(ShellError::invalid("host must be localhost, an IPv4 address or an IPv6 address without brackets or zone"));
    }
    let whole = |name: &str| args.get(name).and_then(Value::as_u64).ok_or_else(|| ShellError::invalid(format!("{name} must be an integer")));
    let port = whole("port")?;
    if !(1024..=65535).contains(&port) {
        return Err(ShellError::invalid("port must be between 1024 and 65535"));
    }
    let port_range = whole("portRange")?;
    if !(1..=100).contains(&port_range) || port + port_range - 1 > 65535 {
        return Err(ShellError::invalid("portRange must be between 1 and 100, and the last port at most 65535"));
    }
    let title = args.get("title").and_then(Value::as_str).ok_or_else(|| ShellError::invalid("title must be a string"))?;
    if title.chars().count() > TITLE_MAX {
        return Err(ShellError::invalid(format!("title must be at most {TITLE_MAX} characters")));
    }
    Ok(Prefs { enabled, host, port: port as u16, port_range: port_range as u16, title: title.to_string() })
}

/// [SP_DSH_01_06] The states of an endpoint, by their wire names.
#[derive(Clone, Copy, Debug, PartialEq)]
pub enum State {
    Disabled,
    Starting,
    Listening,
    Failed,
    Stopped,
}

impl State {
    fn wire(self) -> &'static str {
        match self {
            State::Disabled => "disabled",
            State::Starting => "starting",
            State::Listening => "listening",
            State::Failed => "failed",
            State::Stopped => "stopped",
        }
    }
}

/// [SP_DSH_01_06] EndpointStatus, without the count of tool calls the protocol layer keeps.
#[derive(Clone, Debug, PartialEq)]
struct Status {
    state: State,
    reason: Option<String>,
    instance_id: Option<String>,
    host: String,
    port: Option<u16>,
    urls: Vec<String>,
    removed_records: usize,
    registry_error: Option<String>,
}

impl Status {
    fn of(state: State, host: &str, reason: Option<String>) -> Status {
        Status { state, reason, instance_id: None, host: host.to_string(), port: None, urls: Vec::new(), removed_records: 0, registry_error: None }
    }

    fn json(&self, tool_calls: u64) -> Value {
        json!({
            "state": self.state.wire(),
            "reason": self.reason,
            "instanceId": self.instance_id,
            "host": self.host,
            "port": self.port,
            "urls": self.urls,
            "toolCalls": tool_calls,
            "removedRecords": self.removed_records,
            "registryError": self.registry_error,
        })
    }
}

/// What a listening endpoint holds besides its status.
struct Running {
    protocol: Arc<Protocol>,
    stop: watch::Sender<bool>,
    served: JoinHandle<()>,
    record: Option<Record>,
}

/// The instance record of a listening endpoint: deleted when the endpoint lets go of it, on
/// whatever path that happens (RULE_ARCH_012).
struct Record(PathBuf);

impl Drop for Record {
    fn drop(&mut self) {
        registry::remove_record(&self.0);
    }
}

struct Entry {
    status: Status,
    running: Option<Running>,
    /// the tool calls of the endpoint that stopped last
    tool_calls: u64,
    /// grows with every attach and every stop: an attach that finds another number than its own
    /// was overtaken by a stop, and what it opened is closed again
    turn: u64,
    /// the window of the endpoint closed: no attach begins for it any more. An attach that
    /// passed the check of its window just before the window went would else open a listener
    /// and a record nothing ever stops. Labels are not used again, so the entry stays — one
    /// small entry for each window the program closed.
    gone: bool,
}

impl Default for Entry {
    fn default() -> Entry {
        Entry { status: Status::of(State::Stopped, "", None), running: None, tool_calls: 0, turn: 0, gone: false }
    }
}

impl Entry {
    fn json(&self) -> Value {
        self.status.json(self.running.as_ref().map_or(self.tool_calls, |r| r.protocol.tool_calls()))
    }
}

/// Why no port of the range could be listened on.
struct NoListener {
    error: io::Error,
    busy: bool,
}

/// [SP_DSH_02_07] The port walk: the first port of the range that can be listened on. A port in
/// use, or one the system keeps for itself, gives way to the next; any other error ends the walk.
fn listen(address: std::net::IpAddr, port: u16, port_range: u16) -> Result<(StdListener, u16), NoListener> {
    let mut last = NoListener { error: io::Error::other("the range holds no port"), busy: true };
    for port in port..=port.saturating_add(port_range - 1) {
        match StdListener::bind((address, port)) {
            Ok(listener) => return Ok((listener, port)),
            Err(error) => {
                let busy = matches!(error.kind(), io::ErrorKind::AddrInUse | io::ErrorKind::PermissionDenied);
                last = NoListener { error, busy };
                if !busy {
                    break;
                }
            }
        }
    }
    Err(last)
}

/// [SP_MCP_02_05] The reason of a failed start.
fn failure_reason(prefs: &Prefs, failed: &NoListener) -> String {
    if failed.busy {
        format!("no free port in range {}..{}", prefs.port, u32::from(prefs.port) + u32::from(prefs.port_range) - 1)
    } else {
        format!("listen on {} failed: {}", prefs.host, system_text(&failed.error))
    }
}

/// The endpoints of the windows of the program, and the relay their tools call through.
#[derive(Default)]
pub struct Endpoints {
    entries: Mutex<HashMap<String, Entry>>,
    pub relay: Relay,
    times: StartTimes,
}

impl Endpoints {
    fn lock(&self) -> MutexGuard<'_, HashMap<String, Entry>> {
        // a panic in one handler must not end the endpoints of the other windows
        self.entries.lock().unwrap_or_else(|e| e.into_inner())
    }

    /// [SP_DSH_02_07] `agent.status`: the EndpointStatus of the window; `stopped` before any attach.
    pub fn status(&self, label: &str) -> Value {
        self.lock().get(label).map(Entry::json).unwrap_or_else(|| Entry::default().json())
    }

    /// Ends the turn of an attach with a status that opened nothing, unless a stop overtook it.
    fn settle(&self, label: &str, turn: u64, status: Status) -> Value {
        let mut entries = self.lock();
        match entries.get_mut(label) {
            Some(entry) if entry.turn == turn => {
                entry.status = status;
                entry.json()
            }
            Some(entry) => entry.json(),
            None => Entry::default().json(),
        }
    }

    /// A start begins: the turn it has, and the guard that ends it as `failed` when the start
    /// does not come to one of its ends (RULE_ARCH_012).
    fn begin(&self, label: &str, host: &str) -> Result<Start<'_>, ShellError> {
        let mut entries = self.lock();
        let entry = entries.entry(label.to_string()).or_default();
        if entry.gone {
            return Err(ShellError::not_allowed("the window of this endpoint is closed"));
        }
        if matches!(entry.status.state, State::Starting | State::Listening) {
            return Err(ShellError::not_allowed("the endpoint of this window is starting or listening already"));
        }
        entry.turn += 1;
        entry.tool_calls = 0;
        entry.status = Status::of(State::Starting, host, None);
        Ok(Start { endpoints: self, label: label.to_string(), host: host.to_string(), turn: entry.turn, ended: false })
    }

    /// [SP_DSH_02_07] `agent.attach`: starts the endpoint of the window `label`.
    pub async fn attach(&self, app: &AppHandle, shell: &Arc<Shell>, label: &str, prefs: Prefs) -> Result<Value, ShellError> {
        let mut start = self.begin(label, &prefs.host)?;
        let turn = start.turn;
        if !prefs.enabled {
            return Ok(start.end(State::Disabled, "disabled in preferences".to_string()));
        }
        // the page validated the host; `prefs_of` did again
        let Some(address) = address_of(&prefs.host) else {
            return Ok(start.end(State::Failed, format!("listen on {} failed: no such address", prefs.host)));
        };
        let opened = listen(address, prefs.port, prefs.port_range).and_then(|(listener, port)| {
            let ready = listener.set_nonblocking(true).and_then(|()| tokio::net::TcpListener::from_std(listener));
            ready.map(|listener| (listener, port)).map_err(|error| NoListener { error, busy: false })
        });
        let (listener, port) = match opened {
            Ok(opened) => opened,
            Err(failed) => {
                let reason = failure_reason(&prefs, &failed);
                logs::warn(&format!("the endpoint of the window {label} did not start: {reason}"));
                return Ok(start.end(State::Failed, reason));
            }
        };

        let started_at_ms = self.times.next();
        let pid = std::process::id();
        let instance_id = registry::instance_id(pid, started_at_ms);
        let urls = registry::urls_for(&prefs.host, port, &registry::machine_addresses());
        let version = shell.version().to_string();
        let tools = Tools::new(agent_of(app, shell, label), package_of(app));
        let protocol = Arc::new(Protocol::new(&version, built_in().instructions.clone(), Arc::new(tools)));
        let (stop, stopping) = watch::channel(false);
        let served = http::serve(listener, protocol.clone(), stopping);

        // the files of the registry: a failure leaves the endpoint listening without a record
        let record = registry::record(pid, started_at_ms, &logs::utc_text(started_at_ms / 1000, (started_at_ms % 1000) as u32), port, &prefs.host, &urls, &version, &prefs.title);
        let home = app.path().home_dir().map_err(|e| e.to_string());
        let written = {
            let instance_id = instance_id.clone();
            tauri::async_runtime::spawn_blocking(move || {
                let dir = registry::instance_dir(&home?);
                let removed = registry::remove_dead_records(&dir).len();
                Ok::<_, String>((removed, registry::write_record(&dir, &instance_id, &record).map_err(|e| system_text(&e))))
            })
            .await
            .unwrap_or_else(|e| Err(format!("the registry was not written: {e}")))
        };
        let (removed_records, record, registry_error) = match written {
            Ok((removed, Ok(file))) => (removed, Some(Record(file)), None),
            Ok((removed, Err(error))) => (removed, None, Some(error)),
            Err(error) => (0, None, Some(error)),
        };

        let running = Running { protocol, stop, served, record };
        let overtaken = {
            let mut entries = self.lock();
            match entries.get_mut(label) {
                Some(entry) if entry.turn == turn => {
                    entry.status = Status {
                        state: State::Listening,
                        reason: None,
                        instance_id: Some(instance_id.clone()),
                        host: prefs.host.clone(),
                        port: Some(port),
                        urls: urls.clone(),
                        removed_records,
                        registry_error: registry_error.clone(),
                    };
                    entry.running = Some(running);
                    None
                }
                _ => Some(running),
            }
        };
        start.ended = true;
        if let Some(running) = overtaken {
            // the window closed or its page was unloaded while the endpoint started
            logs::info(&format!("the endpoint of the window {label} was stopped while it started"));
            let _ = end(running).await;
            return Ok(self.status(label));
        }
        logs::info(&format!("the endpoint of the window {label} listens on {} (instance {instance_id})", urls.join(", ")));
        if let Some(error) = &registry_error {
            logs::warn(&format!("the instance record of the window {label} was not written: {error}"));
        }
        Ok(self.status(label))
    }

    /// [SP_DSH_04_03] The endpoint of a window stops — its window closes (`forget`: nothing of it
    /// is kept, and no attach begins for it again) or its page is unloaded (the status is that
    /// of a window no page attached yet, with the count of tool calls kept): the listener
    /// closes, the requests still pending are told so, the record is deleted, the calls that
    /// wait in the relay end. Gives what completes when the pending requests have their answers.
    fn stop(&self, label: &str, forget: bool) -> Option<JoinHandle<()>> {
        let running = {
            let mut entries = self.lock();
            if forget {
                let before = entries.insert(label.to_string(), Entry { gone: true, ..Entry::default() });
                before.and_then(|mut entry| entry.running.take())
            } else {
                let entry = entries.get_mut(label)?;
                entry.turn += 1;
                let running = entry.running.take();
                if let Some(running) = &running {
                    entry.tool_calls = running.protocol.tool_calls();
                }
                entry.status = Status::of(State::Stopped, "", None);
                running
            }
        };
        let served = running.map(|running| {
            logs::info(&format!("the endpoint of the window {label} stops"));
            close(running)
        });
        let ended = self.relay.window_closed(label);
        if ended > 0 {
            logs::info(&format!("{ended} agent call(s) of the window {label} ended: the window was closed or its page unloaded"));
        }
        served
    }

    /// `stop` for a caller outside the asynchronous runtime — a window event: it waits, for a
    /// short time, until the pending requests have their answers, so the last window of the
    /// program does not end before they are written.
    pub fn stop_and_wait(&self, label: &str, forget: bool) {
        if let Some(served) = self.stop(label, forget) {
            let _ = tauri::async_runtime::block_on(async { tokio::time::timeout(STOP_WAIT, served).await });
        }
    }
}

/// One start of an endpoint, from `starting` to one of its ends.
struct Start<'a> {
    endpoints: &'a Endpoints,
    label: String,
    host: String,
    turn: u64,
    ended: bool,
}

impl Start<'_> {
    /// The start ends without a listener: `disabled` or `failed`, with the reason.
    fn end(&mut self, state: State, reason: String) -> Value {
        self.ended = true;
        self.endpoints.settle(&self.label, self.turn, Status::of(state, &self.host, Some(reason)))
    }
}

impl Drop for Start<'_> {
    fn drop(&mut self) {
        if !self.ended {
            // the start was abandoned on its way: the endpoint must not stay `starting`
            self.endpoints.settle(&self.label, self.turn, Status::of(State::Failed, &self.host, Some("the start of the endpoint was interrupted".to_string())));
        }
    }
}

/// Closes what a listening endpoint holds; gives what completes when its connections ended.
fn close(running: Running) -> JoinHandle<()> {
    let Running { protocol, stop, served, record } = running;
    protocol.close();
    let _ = stop.send(true);
    drop(record);
    served
}

async fn end(running: Running) -> Result<(), tokio::task::JoinError> {
    close(running).await
}

/// The call of the Agent API for the tools of one window's endpoint: through the relay, to the
/// page of that window.
fn agent_of(app: &AppHandle, shell: &Arc<Shell>, label: &str) -> AgentCall {
    let (app, shell, label) = (app.clone(), shell.clone(), label.to_string());
    Arc::new(move |method, args| {
        let (app, shell, label) = (app.clone(), shell.clone(), label.clone());
        Box::pin(async move {
            let ready = shell.is_page_ready(&label);
            shell.endpoints.relay.call(&label, ready, &method, args, |call| window::send_agent_call(&app, &label, call)).await
        })
    })
}

/// The text files of the program, read where the page's files are built in. The shell answers
/// a path it does not hold with the application's page: a text that comes as a page is no file.
fn package_of(app: &AppHandle) -> PackageText {
    let app = app.clone();
    Arc::new(move |path| match app.asset_resolver().get(path.to_string()) {
        Some(asset) if !asset.mime_type.starts_with("text/html") => {
            let text = String::from_utf8_lossy(&asset.bytes);
            Ok(text.strip_prefix('\u{feff}').unwrap_or(&text).to_string())
        }
        _ => Err(format!("the program has no file {path}")),
    })
}

#[cfg(test)]
mod tests {
    use super::*;

    fn args(host: &str, port: i64, range: i64) -> Value {
        json!({"enabled": true, "host": host, "port": port, "portRange": range, "title": "t"})
    }

    #[test]
    fn the_preferences_are_checked_again() {
        assert_eq!(
            prefs_of(&args(" 127.0.0.1 ", 7311, 20)),
            Ok(Prefs { enabled: true, host: "127.0.0.1".into(), port: 7311, port_range: 20, title: "t".into() })
        );
        for host in ["localhost", "0.0.0.0", "010.0.0.1", "::1", "::", "fe80::1", "::ffff:10.0.0.1"] {
            assert!(prefs_of(&args(host, 7311, 20)).is_ok(), "{host}");
        }
        for host in ["example.com", "", "1.2.3", "1.2.3.256", "1.2.3.4.5", "[::1]", "fe80::1%eth0", "LOCALHOST", "1.2.3.x"] {
            assert_eq!(prefs_of(&args(host, 7311, 20)).expect_err("a refusal").code, "invalid", "{host}");
        }
        for (port, range) in [(1023, 1), (65536, 1), (7311, 0), (7311, 101), (65535, 2), (-1, 1)] {
            assert_eq!(prefs_of(&args("127.0.0.1", port, range)).expect_err("a refusal").code, "invalid", "{port} {range}");
        }
        assert!(prefs_of(&args("127.0.0.1", 65535, 1)).is_ok());
        assert!(prefs_of(&args("127.0.0.1", 65436, 100)).is_ok());
        for bad in [
            json!({"host": "127.0.0.1", "port": 7311, "portRange": 20, "title": "t"}),
            json!({"enabled": "true", "host": "127.0.0.1", "port": 7311, "portRange": 20, "title": "t"}),
            json!({"enabled": true, "host": "127.0.0.1", "port": "7311", "portRange": 20, "title": "t"}),
            json!({"enabled": true, "host": "127.0.0.1", "port": 7311.5, "portRange": 20, "title": "t"}),
            json!({"enabled": true, "host": "127.0.0.1", "port": 7311, "portRange": 20}),
            json!({"enabled": true, "host": "127.0.0.1", "port": 7311, "portRange": 20, "title": "x".repeat(301)}),
        ] {
            assert_eq!(prefs_of(&bad).expect_err("a refusal").code, "invalid", "{bad}");
        }
    }

    #[test]
    fn a_taken_port_gives_way_to_the_next_and_a_full_range_fails() {
        let local: std::net::IpAddr = Ipv4Addr::LOCALHOST.into();
        // two neighbouring ports the system gave and this test holds
        let (first, base) = (0..50)
            .find_map(|_| {
                let held = StdListener::bind((local, 0)).ok()?;
                let port = held.local_addr().ok()?.port();
                (port < 65000).then_some((held, port))
            })
            .expect("a free port");
        let walked = listen(local, base, 5);
        let (second, port) = match walked {
            Ok(opened) => opened,
            Err(failed) => panic!("no port of the range: {}", failed.error),
        };
        assert!(port > base && port < base + 5, "{base} {port}");
        let prefs = Prefs { enabled: true, host: "127.0.0.1".into(), port: base, port_range: 1, title: String::new() };
        let failed = listen(local, base, 1).err().expect("the one port is taken");
        assert!(failed.busy);
        assert_eq!(failure_reason(&prefs, &failed), format!("no free port in range {base}..{base}"));
        drop((first, second));
        // an address no interface of the machine has: the walk ends at once, and says why
        let absent: std::net::IpAddr = Ipv4Addr::new(203, 0, 113, 77).into();
        let failed = listen(absent, base, 20).err().expect("the address is not the machine's");
        assert!(!failed.busy);
        let prefs = Prefs { host: "203.0.113.77".into(), ..prefs };
        assert!(failure_reason(&prefs, &failed).starts_with("listen on 203.0.113.77 failed: EADDRNOTAVAIL"), "{}", failure_reason(&prefs, &failed));
    }

    #[test]
    fn a_reload_leaves_the_status_stopped_and_a_closed_window_takes_no_endpoint() {
        let endpoints = Endpoints::default();
        // a start that failed, then the page is loaded again
        let mut start = endpoints.begin("w1", "127.0.0.1").unwrap_or_else(|e| panic!("{e:?}"));
        start.end(State::Failed, "no free port in range 7311..7330".to_string());
        drop(start);
        assert_eq!(endpoints.status("w1")["state"], "failed");
        assert!(endpoints.stop("w1", false).is_none());
        let status = endpoints.status("w1");
        assert_eq!((&status["state"], &status["reason"], &status["host"], &status["port"]), (&json!("stopped"), &Value::Null, &json!(""), &Value::Null));
        // an abandoned start ends `failed`
        drop(endpoints.begin("w1", "127.0.0.1").unwrap_or_else(|e| panic!("{e:?}")));
        assert_eq!(endpoints.status("w1")["reason"], "the start of the endpoint was interrupted");
        // the window closes: no later attach begins for it, whether it had an entry or not
        assert!(endpoints.stop("w1", true).is_none());
        assert!(endpoints.stop("w2", true).is_none());
        for label in ["w1", "w2"] {
            assert_eq!(endpoints.begin(label, "127.0.0.1").err().map(|e| e.code), Some("not_allowed"), "{label}");
            assert_eq!(endpoints.status(label)["state"], "stopped");
        }
    }

    #[test]
    fn the_status_reads_as_the_page_expects_it() {
        let entries = Endpoints::default();
        assert_eq!(
            entries.status("w1").to_string(),
            r#"{"state":"stopped","reason":null,"instanceId":null,"host":"","port":null,"urls":[],"toolCalls":0,"removedRecords":0,"registryError":null}"#
        );
        let disabled = Status::of(State::Disabled, "127.0.0.1", Some("disabled in preferences".into())).json(0);
        assert_eq!((disabled["state"].as_str(), disabled["reason"].as_str()), (Some("disabled"), Some("disabled in preferences")));
        // nothing runs for a window that was never attached
        assert!(entries.stop("w1", true).is_none());
    }
}
