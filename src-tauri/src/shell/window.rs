//! [SP_DSH_02_04] The windows of the program: application windows (`w1`, `w2`, …) for the
//! application's page and help windows (`h1`, …) for the other built-in pages; `app.hello` and
//! the window operations; the close flow; the navigation guard; start arguments reaching a
//! window ([SP_DSH_02_06]).

use std::{
    collections::HashMap,
    path::PathBuf,
    sync::{Arc, Mutex, MutexGuard, OnceLock},
    time::Duration,
};

use serde_json::{json, Value};
use tauri::{
    webview::{NewWindowResponse, PageLoadEvent},
    AppHandle, Emitter, Manager, Url, WebviewUrl, WebviewWindow, WebviewWindowBuilder, WindowEvent,
};

use super::{
    close_flow::{Action, CloseFlow, Reply},
    test_answers::{TestAnswers, CLOSE_QUESTION},
    ShellError,
};
use crate::{
    engine, logs,
    mcp::endpoint::Endpoints,
    native_dialog,
    profile::Move,
    start_args::{self, OpenRequest, Targets},
};

/// The one event name of the core; the payload is `{type, payload}` ([SP_DSH_01_05]).
pub const EVENT: &str = "shell-event";

/// [SP_DSH_01_09] `CLOSE_REPLY_LIMIT`
pub const CLOSE_REPLY_LIMIT: Duration = Duration::from_secs(3);

/// [SP_DSH_03_02] the longest title of a window, in characters
pub const TITLE_MAX: usize = 300;

/// The first application window of a run: the one whose size and place are remembered.
pub const FIRST_WINDOW: &str = "w1";

const APPLICATION_PAGE: &str = "circuitjs.html";
/// the address the page already uses for a new window
const NEW_WINDOW_ADDRESS: &str = "circuitjs.html?newWindow=true";
const DEFAULT_SIZE: (f64, f64) = (1200.0, 800.0);
/// the smallest size of the present application manifest (`war/package.json`)
const SMALLEST_SIZE: (f64, f64) = (640.0, 480.0);
const HELP_SIZE: (f64, f64) = (900.0, 700.0);

#[derive(Clone, Copy, Debug, PartialEq)]
pub enum Kind {
    /// created by the core for the application's own page
    Application,
    /// shows a built-in file other than the application's page; fixed when the window is made
    Help,
}

struct Window {
    kind: Kind,
    /// [SP_DSH_04_02] the page said `app.hello` and has not started loading again
    ready: bool,
    /// OpenRequests kept until the page is ready
    kept: Vec<OpenRequest>,
    close: CloseFlow,
    /// [SP_DSH_01_02] `busy`: the window shows a file dialog
    file_dialog: bool,
    /// [SP_DSH_01_02] `busy`: the window shows the question of the close flow; it may stand
    /// over a file dialog, so the two are told apart
    question: bool,
}

#[derive(Default)]
struct Inner {
    windows: HashMap<String, Window>,
    targets: Targets,
    /// requests of a start that came while no application window existed
    waiting: Vec<OpenRequest>,
    applications_made: u32,
    helps_made: u32,
}

/// What `app.hello` reports and does not change during a run.
pub struct Facts {
    pub name: String,
    pub version: String,
    pub engine_version: String,
    pub log_directory: String,
}

/// The state of the shell, shared by the command, the window events and the start code.
pub struct Shell {
    /// [SP_DSH_02_07] the agent endpoints of the windows; they keep a lock of their own
    pub endpoints: Endpoints,
    /// [SP_DSH_02_08] the move of the old profile; it keeps a lock of its own
    pub profile: Move,
    inner: Mutex<Inner>,
    facts: OnceLock<Facts>,
    /// [SP_DSH_02_09] the software renderer of the system, read at the first window
    software_renderer: OnceLock<Option<String>>,
    answers: Option<TestAnswers>,
}

impl Shell {
    pub fn new(answers: Option<TestAnswers>) -> Shell {
        Shell { endpoints: Endpoints::default(), profile: Move::default(), inner: Mutex::new(Inner::default()), facts: OnceLock::new(), software_renderer: OnceLock::new(), answers }
    }

    pub fn set_facts(&self, facts: Facts) {
        let _ = self.facts.set(facts);
    }

    fn facts(&self) -> &Facts {
        self.facts.get().expect("the facts of the program are set before the first window")
    }

    pub fn answers(&self) -> Option<&TestAnswers> {
        self.answers.as_ref()
    }

    fn lock(&self) -> MutexGuard<'_, Inner> {
        // a panic in one handler must not end the shell for the other windows
        self.inner.lock().unwrap_or_else(|e| e.into_inner())
    }

    pub fn kind_of(&self, label: &str) -> Option<Kind> {
        self.lock().windows.get(label).map(|w| w.kind)
    }

    /// [SP_DSH_04_02] Whether the page of the window said `app.hello` and has not started
    /// loading again: only then a core event reaches it.
    pub fn is_page_ready(&self, label: &str) -> bool {
        self.lock().windows.get(label).is_some_and(|w| w.ready)
    }

    /// [SP_DSH_01_04] `AppInfo.version`: the version of the application.
    pub fn version(&self) -> &str {
        &self.facts().version
    }

    /// [SP_DSH_02_03] The log directory as AppInfo reports it; empty when none could be made.
    pub fn log_directory(&self) -> &str {
        &self.facts().log_directory
    }

    /// A file dialog of the window begins: none when the window already shows a native dialog —
    /// a file dialog or the question of the close flow ([SP_DSH_01_02] `busy`) — or is gone.
    /// The state ends when the answer is dropped.
    pub fn file_dialog_begins(&self, label: &str) -> Option<DialogShown<'_>> {
        match self.lock().windows.get_mut(label) {
            Some(window) if !window.file_dialog && !window.question => window.file_dialog = true,
            _ => return None,
        }
        Some(DialogShown { shell: self, label: label.to_string(), question: false })
    }

    /// The question of the close flow is shown, also over a file dialog of the window: a window
    /// that does not answer must stay closable. The state ends when the answer is dropped.
    pub fn question_begins(&self, label: &str) -> DialogShown<'_> {
        if let Some(window) = self.lock().windows.get_mut(label) {
            window.question = true;
        }
        DialogShown { shell: self, label: label.to_string(), question: true }
    }
}

/// A native dialog a window shows. Dropping it ends the window's busy state for that dialog, so
/// a failure between the begin and the end leaves no window busy for ever ([RULE_ARCH_012]).
pub struct DialogShown<'a> {
    shell: &'a Shell,
    label: String,
    question: bool,
}

impl Drop for DialogShown<'_> {
    fn drop(&mut self) {
        if let Some(window) = self.shell.lock().windows.get_mut(&self.label) {
            if self.question {
                window.question = false;
            } else {
                window.file_dialog = false;
            }
        }
    }
}

// ---------------------------------------------------------------------------- addresses

/// An address of the built-in files of the page: the origin the core serves them at.
pub fn is_built_in(url: &Url) -> bool {
    match (url.scheme(), url.host_str()) {
        ("tauri", Some("localhost")) => true,
        // where the engine has no custom scheme the files are served at this host
        ("http" | "https", Some("tauri.localhost")) => cfg!(any(windows, target_os = "android")),
        _ => false,
    }
}

/// An address the engine loads into an empty frame by itself.
fn is_blank(url: &Url) -> bool {
    url.scheme() == "about" && matches!(url.path(), "blank" | "srcdoc")
}

fn is_application_page(url: &Url) -> bool {
    matches!(url.path(), "/" | "/index.html" | "/circuitjs.html")
}

/// Where an address leads, for a log line: never its query, which may hold a whole circuit.
fn place_of(url: &Url) -> String {
    format!("{}://{}{}", url.scheme(), url.host_str().unwrap_or(""), if is_built_in(url) { url.path() } else { "" })
}

/// [SP_DSH_02_04] "A new window asked by a link": the built-in file a help window opens for the
/// address, or nothing when the request is refused.
pub fn help_address(url: &Url) -> Option<String> {
    if !is_built_in(url) || is_application_page(url) {
        return None;
    }
    let mut address = url.path().trim_start_matches('/').to_string();
    if let Some(query) = url.query() {
        address.push('?');
        address.push_str(query);
    }
    if let Some(fragment) = url.fragment() {
        address.push('#');
        address.push_str(fragment);
    }
    Some(address)
}

// ---------------------------------------------------------------------------- making windows

/// [SP_DSH_02_04] `window.open`, and the first window of a run: an application window with a
/// label of its own. The requests of a start that came before any window go to it.
pub fn open_application_window(app: &AppHandle, shell: &Arc<Shell>) -> tauri::Result<String> {
    let (label, first) = {
        let mut inner = shell.lock();
        inner.applications_made += 1;
        let label = format!("w{}", inner.applications_made);
        let kept = if inner.targets.is_empty() { std::mem::take(&mut inner.waiting) } else { Vec::new() };
        inner.windows.insert(label.clone(), Window { kind: Kind::Application, ready: false, kept, close: CloseFlow::default(), file_dialog: false, question: false });
        inner.targets.created(&label);
        (label, inner.applications_made == 1)
    };
    let address = if first { APPLICATION_PAGE } else { NEW_WINDOW_ADDRESS };
    // [SP_DSH_02_08] the start script: the first window of a run moves the old profile
    let start_script = shell.profile.start_script(&label, first);
    match build(app, shell, &label, Kind::Application, address, Some(start_script)) {
        Ok(_) => Ok(label),
        Err(e) => {
            window_gone(app, shell, &label);
            Err(e)
        }
    }
}

fn open_help_window(app: &AppHandle, shell: &Arc<Shell>, address: &str) {
    let label = {
        let mut inner = shell.lock();
        if inner.targets.is_empty() {
            // the last application window closed meanwhile: the program ends, with no help window
            return;
        }
        inner.helps_made += 1;
        let label = format!("h{}", inner.helps_made);
        inner.windows.insert(label.clone(), Window { kind: Kind::Help, ready: false, kept: Vec::new(), close: CloseFlow::default(), file_dialog: false, question: false });
        label
    };
    if let Err(e) = build(app, shell, &label, Kind::Help, address, None) {
        logs::warn(&format!("the help window {label} was not opened: {e}"));
        window_gone(app, shell, &label);
    }
}

fn build(
    app: &AppHandle,
    shell: &Arc<Shell>,
    label: &str,
    kind: Kind,
    address: &str,
    start_script: Option<String>,
) -> tauri::Result<WebviewWindow> {
    let size = if kind == Kind::Application { DEFAULT_SIZE } else { HELP_SIZE };
    let mut builder = WebviewWindowBuilder::new(app, label, WebviewUrl::App(PathBuf::from(address)))
        .title(&shell.facts().name)
        .inner_size(size.0, size.1)
        // [SP_DSH_02_04] "Navigation": a window shows only the built-in files of the page
        .on_navigation(|url| {
            let allowed = is_built_in(url) || is_blank(url);
            if !allowed {
                logs::warn(&format!("a navigation to {} was cancelled", place_of(url)));
            }
            allowed
        })
        .on_new_window({
            let app = app.clone();
            let shell = shell.clone();
            move |url, _features| {
                new_window_asked(&app, &shell, &url);
                // the engine never makes a window of its own: the core opens the help window
                NewWindowResponse::Deny
            }
        });
    if let Some(script) = start_script {
        // the engine runs it in the window's own document, before any script of the page
        builder = builder.initialization_script(script);
    }
    if kind == Kind::Application {
        builder = builder.min_inner_size(SMALLEST_SIZE.0, SMALLEST_SIZE.1).on_page_load({
            let shell = shell.clone();
            move |window, payload| {
                if payload.event() == PageLoadEvent::Started {
                    page_loading(&shell, window.label());
                }
            }
        });
        if label == FIRST_WINDOW {
            // the place when nothing is remembered; a remembered one replaces it
            builder = builder.center();
        }
    } else {
        builder = builder.on_document_title_changed(|window, title| {
            let _ = window.set_title(&title);
        });
    }
    let window = builder.build()?;
    window.on_window_event({
        let app = app.clone();
        let shell = shell.clone();
        let label = label.to_string();
        move |event| window_event(&app, &shell, &label, event)
    });
    // the focus event of a window made while the program runs may come before the handler above
    if kind == Kind::Application && window.is_focused().unwrap_or(false) {
        shell.lock().targets.focus_changed(label, true);
    }
    engine::switch_off_timer_slowing(&window);
    // [SP_DSH_02_09] once per program: the first window gives the drawing context to ask
    shell.software_renderer.get_or_init(|| engine::software_renderer(&window));
    Ok(window)
}

/// [SP_DSH_02_04] A link of the page asked for a new window.
fn new_window_asked(app: &AppHandle, shell: &Arc<Shell>, url: &Url) {
    match help_address(url) {
        Some(address) => {
            let app = app.clone();
            let shell = shell.clone();
            // not inside the engine's request: a window is made after it returned
            tauri::async_runtime::spawn(async move { open_help_window(&app, &shell, &address) });
        }
        None => logs::warn(&format!("a new window at {} was refused", place_of(url))),
    }
}

// ---------------------------------------------------------------------------- window events

fn window_event(app: &AppHandle, shell: &Arc<Shell>, label: &str, event: &WindowEvent) {
    match event {
        WindowEvent::CloseRequested { api, .. } => {
            let action = {
                let mut inner = shell.lock();
                match inner.windows.get_mut(label) {
                    // a help window closes without a question
                    Some(w) if w.kind == Kind::Application => w.close.system_asks(w.ready),
                    _ => Action::CloseWindow,
                }
            };
            if action != Action::CloseWindow {
                api.prevent_close();
                perform(app, shell, label, action);
            }
        }
        WindowEvent::Focused(focused) => shell.lock().targets.focus_changed(label, *focused),
        WindowEvent::Destroyed => window_gone(app, shell, label),
        _ => {}
    }
}

/// Does what a step of the close flow decided.
fn perform(app: &AppHandle, shell: &Arc<Shell>, label: &str, action: Action) {
    match action {
        Action::Nothing | Action::Refuse => {}
        Action::CloseWindow => close_now(app, label),
        Action::SendRequest { round } => {
            send(app, label, "close-request", Value::Null);
            let (app, shell, label) = (app.clone(), shell.clone(), label.to_string());
            std::thread::spawn(move || {
                std::thread::sleep(CLOSE_REPLY_LIMIT);
                let action = step(&shell, &label, |flow| flow.limit_passed(round));
                perform(&app, &shell, &label, action);
            });
        }
        Action::ShowQuestion => {
            let (app, shell, label) = (app.clone(), shell.clone(), label.to_string());
            // a native dialog is waited for off the main thread
            std::thread::spawn(move || {
                if !shell.lock().windows.contains_key(&label) {
                    // the window closed another way meanwhile: nothing to ask, no scripted answer spent
                    return;
                }
                let close = ask_to_close(&app, &shell, &label);
                let action = step(&shell, &label, |flow| flow.question_answered(close));
                perform(&app, &shell, &label, action);
            });
        }
    }
}

fn step(shell: &Shell, label: &str, f: impl FnOnce(&mut CloseFlow) -> Action) -> Action {
    shell.lock().windows.get_mut(label).map(|w| f(&mut w.close)).unwrap_or(Action::Nothing)
}

/// [SP_DSH_02_04] The native question of the close flow; true for Close. Under scripted answers
/// ([SP_DSH_02_11]) nothing is shown.
fn ask_to_close(app: &AppHandle, shell: &Shell, label: &str) -> bool {
    if let Some(answers) = shell.answers() {
        return answers.take(CLOSE_QUESTION, "wait") == "close";
    }
    let parent = app.get_webview_window(label);
    let title = shell.facts().name.clone();
    let _shown = shell.question_begins(label);
    native_dialog::ask(app, parent, title, "The window does not answer. Close it?".to_string(), "Close", "Wait")
}

/// [SP_DSH_02_04] `window.close`, and every close the flow decides: at once, without asking.
pub fn close_now(app: &AppHandle, label: &str) {
    if let Some(window) = app.get_webview_window(label) {
        if let Err(e) = window.destroy() {
            logs::warn(&format!("the window {label} was not closed: {e}"));
        }
    }
}

/// A window is gone: what was kept for it goes to the next target; with the last application
/// window the help windows close, and the program ends with its last window.
fn window_gone(app: &AppHandle, shell: &Arc<Shell>, label: &str) {
    // [SP_DSH_04_03] before anything else of the window goes: its endpoint stops and the
    // requests still pending get their answers
    shell.endpoints.stop_and_wait(label, true);
    let (kept, helps_left) = {
        let mut inner = shell.lock();
        let Some(window) = inner.windows.remove(label) else {
            return;
        };
        inner.targets.removed(label);
        let helps_left: Vec<String> = if inner.targets.is_empty() { inner.windows.keys().cloned().collect() } else { Vec::new() };
        (window.kept, helps_left)
    };
    if !kept.is_empty() {
        route(app, shell, kept, false);
    }
    for help in helps_left {
        close_now(app, &help);
    }
}

/// [SP_DSH_04_02] The page of a window starts loading — the first time or again: it is not
/// ready, and a pending close request ends.
fn page_loading(shell: &Shell, label: &str) {
    if let Some(window) = shell.lock().windows.get_mut(label) {
        window.ready = false;
        window.close.page_loading();
    }
    shell.profile.page_loads(label);
    // [SP_DSH_04_03] the page that attached the endpoint is unloaded: the endpoint stops, and the
    // page that loads attaches again
    shell.endpoints.stop_and_wait(label, false);
}

// ---------------------------------------------------------------------------- operations

/// [SP_DSH_01_04] `app.hello`: AppInfo. For the page of an application window it also marks the
/// page ready and sends what was kept for it as one `open` event; a help window gets AppInfo
/// and nothing more ([SP_DSH_03_01]).
pub fn hello(app: &AppHandle, shell: &Shell, label: &str) -> Value {
    let (kept, is_application) = {
        let mut inner = shell.lock();
        match inner.windows.get_mut(label) {
            Some(w) if w.kind == Kind::Application && !w.ready => {
                w.ready = true;
                (std::mem::take(&mut w.kept), true)
            }
            Some(w) => (Vec::new(), w.kind == Kind::Application),
            None => (Vec::new(), false),
        }
    };
    // [SP_DSH_02_08] one application window of a run is told that the move changed its state
    let profile_move = shell.profile.info(is_application.then_some(label));
    if !kept.is_empty() {
        send_open(app, label, &kept);
    }
    let facts = shell.facts();
    json!({
        "provider": "core",
        "name": facts.name,
        "version": facts.version,
        "windowLabel": label,
        "engine": {
            "name": engine::ENGINE_NAME,
            "version": facts.engine_version,
            "softwareRenderer": shell.software_renderer.get().cloned().flatten()
        },
        "logDirectory": facts.log_directory,
        "profileMove": profile_move
    })
}

/// [SP_DSH_02_04] `window.setTitle`: the text of the window's frame.
pub fn set_title(window: &WebviewWindow, title: &str) -> Result<(), ShellError> {
    if title.chars().count() > TITLE_MAX {
        return Err(ShellError::invalid(format!("a title is at most {TITLE_MAX} characters")));
    }
    window.set_title(title).map_err(|e| ShellError::io_error(format!("the title was not set: {e}")))
}

/// [SP_DSH_02_04] `window.closeReply`: the page's answer to a close request.
pub fn close_reply(app: &AppHandle, shell: &Arc<Shell>, label: &str, decision: &str) -> Result<(), ShellError> {
    let reply = Reply::of(decision).ok_or_else(|| ShellError::invalid("decision is one of asking, keep, close"))?;
    match step(shell, label, |flow| flow.reply(reply)) {
        Action::Refuse => Err(ShellError::not_allowed("no close request is pending")),
        action => {
            perform(app, shell, label, action);
            Ok(())
        }
    }
}

// ---------------------------------------------------------------------------- start arguments

/// [SP_DSH_02_06] `onArguments`: the arguments of a start, without the name of the program.
pub fn on_arguments<S: AsRef<str>>(app: &AppHandle, shell: &Arc<Shell>, arguments: &[S], is_second_start: bool) {
    let requests = start_args::classify(arguments);
    if is_second_start || !arguments.is_empty() {
        // lengths only: an argument may hold a whole circuit
        let lengths: Vec<usize> = arguments.iter().map(|a| a.as_ref().encode_utf16().count()).collect();
        logs::info(&format!(
            "a {} start gave arguments of lengths {lengths:?}: {} to open",
            if is_second_start { "second" } else { "first" },
            requests.len()
        ));
    }
    route(app, shell, requests, is_second_start);
}

/// Gives requests to the target window: now when its page is ready, else kept for its
/// `app.hello`; with no application window yet they wait for the first one.
fn route(app: &AppHandle, shell: &Arc<Shell>, requests: Vec<OpenRequest>, bring_forward: bool) {
    let (target, ready) = {
        let mut inner = shell.lock();
        let Some(target) = inner.targets.target().map(str::to_string) else {
            if inner.applications_made == 0 {
                // the program is still starting: the first window takes them
                inner.waiting.extend(requests);
            }
            else {
                // the last application window closed and the program ends
                logs::warn(&format!("{} open request(s) were dropped: no application window is left", requests.len()));
            }
            return;
        };
        let ready = match inner.windows.get_mut(&target) {
            Some(window) => {
                if !window.ready {
                    window.kept.extend(requests.iter().cloned());
                }
                window.ready
            }
            None => return,
        };
        (target, ready)
    };
    if bring_forward {
        if let Some(window) = app.get_webview_window(&target) {
            let _ = window.unminimize();
            let _ = window.show();
            let _ = window.set_focus();
        }
    }
    if ready && !requests.is_empty() {
        send_open(app, &target, &requests);
    }
}

fn send_open(app: &AppHandle, label: &str, requests: &[OpenRequest]) {
    logs::info(&format!("the window {label} gets {} open request(s)", requests.len()));
    send(app, label, "open", json!({ "requests": requests }));
}

/// [SP_DSH_01_07] The core event `agent-call`: one AgentCall for the page of a window.
pub fn send_agent_call(app: &AppHandle, label: &str, call: Value) {
    send(app, label, "agent-call", call);
}

/// [SP_DSH_01_05] A core event to the page of one window.
fn send(app: &AppHandle, label: &str, kind: &str, payload: Value) {
    if let Err(e) = app.emit_to(label, EVENT, json!({ "type": kind, "payload": payload })) {
        logs::warn(&format!("the event {kind} did not reach the window {label}: {e}"));
    }
}

#[cfg(test)]
mod tests {
    use super::*;

    fn url(text: &str) -> Url {
        Url::parse(text).unwrap()
    }

    // SP_DSH_05_01 "new window by a link | built-in and foreign"
    #[test]
    fn a_new_window_opens_for_a_built_in_help_file_only() {
        assert_eq!(help_address(&url("tauri://localhost/opampreal.html")), Some("opampreal.html".to_string()));
        assert_eq!(
            help_address(&url("tauri://localhost/help/EN.html?x=1#models")),
            Some("help/EN.html?x=1#models".to_string())
        );
        // an external address, and the application's own page, are refused
        assert_eq!(help_address(&url("https://example.com/opampreal.html")), None);
        assert_eq!(help_address(&url("tauri://localhost/circuitjs.html?ctz=abc")), None);
        assert_eq!(help_address(&url("tauri://localhost/")), None);
        assert_eq!(help_address(&url("tauri://elsewhere/opampreal.html")), None);
    }

    #[test]
    fn a_window_shows_only_the_built_in_files() {
        assert!(is_built_in(&url("tauri://localhost/circuitjs.html?newWindow=true")));
        assert!(!is_built_in(&url("https://tauri.localhost.example.com/")));
        assert!(!is_built_in(&url("http://localhost:8000/circuitjs.html")));
        assert!(!is_built_in(&url("file:///etc/passwd")));
        assert!(is_blank(&url("about:blank")));
        assert!(!is_blank(&url("about:config")));
    }

    #[test]
    fn a_log_line_never_holds_the_query_of_an_address() {
        assert_eq!(place_of(&url("https://example.com/a/b?ctz=SECRET#x")), "https://example.com");
        assert_eq!(place_of(&url("tauri://localhost/circuitjs.html?ctz=SECRET")), "tauri://localhost/circuitjs.html");
    }
}
