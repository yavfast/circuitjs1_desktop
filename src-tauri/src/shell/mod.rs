//! [SP_DSH_02_01] The shell seam on the side of the core: the one command a page may call.
//!
//! `shell(op, args)` takes the name of an operation and one argument object, and answers with a
//! result object or a ShellError. The list of operations is closed; an operation acts for the
//! window that called it ([SP_DSH_03_01]).

pub mod close_flow;
pub mod files;
pub mod links;
pub mod log;
pub mod test_answers;
pub mod window;

use std::sync::Arc;

use serde::Serialize;
use serde_json::{json, Value};
use tauri::{AppHandle, State, WebviewWindow};

use crate::mcp::endpoint;
use crate::native_dialog::{self, FileDialog};
use test_answers::{CHOOSE_OPEN, CHOOSE_SAVE};
use window::{Kind, Shell};

/// [SP_DSH_01_02] The refusal of an operation.
#[derive(Serialize, Debug, Clone, PartialEq)]
pub struct ShellError {
    pub code: &'static str,
    pub message: String,
}

impl ShellError {
    pub fn unavailable(message: impl Into<String>) -> ShellError {
        ShellError { code: "unavailable", message: message.into() }
    }

    pub fn not_allowed(message: impl Into<String>) -> ShellError {
        ShellError { code: "not_allowed", message: message.into() }
    }

    pub fn invalid(message: impl Into<String>) -> ShellError {
        ShellError { code: "invalid", message: message.into() }
    }

    pub fn not_found(message: impl Into<String>) -> ShellError {
        ShellError { code: "not_found", message: message.into() }
    }

    pub fn not_regular(message: impl Into<String>) -> ShellError {
        ShellError { code: "not_regular", message: message.into() }
    }

    pub fn too_large(message: impl Into<String>) -> ShellError {
        ShellError { code: "too_large", message: message.into() }
    }

    pub fn changed(message: impl Into<String>) -> ShellError {
        ShellError { code: "changed", message: message.into() }
    }

    pub fn busy(message: impl Into<String>) -> ShellError {
        ShellError { code: "busy", message: message.into() }
    }

    pub fn io_error(message: impl Into<String>) -> ShellError {
        ShellError { code: "io_error", message: message.into() }
    }
}

/// [SP_DSH_02_01] "Closed list": every operation of SP_DSH_02_02–02_08. A name outside it is
/// `unavailable`; so is one of the list this build of the core does not serve yet.
const OPERATIONS: [&str; 19] = [
    "app.hello",
    "files.stat",
    "files.read",
    "files.write",
    "files.chooseOpen",
    "files.chooseSave",
    "log.append",
    "log.write",
    "window.open",
    "window.setTitle",
    "window.closeReply",
    "window.close",
    "links.openExternal",
    "links.handlerState",
    "links.setHandler",
    "agent.attach",
    "agent.status",
    "agent.answer",
    "profile.moveDone",
];

/// [SP_DSH_03_01] "Help windows": the few operations a help window is served.
const HELP_WINDOW_OPERATIONS: [&str; 4] = ["app.hello", "links.openExternal", "window.setTitle", "window.close"];

/// Whether a window of this kind may ask for the operation; the refusal otherwise.
pub fn admit(kind: Kind, op: &str) -> Result<(), ShellError> {
    if !OPERATIONS.contains(&op) {
        return Err(ShellError::unavailable(format!("the shell has no operation {op}")));
    }
    if kind == Kind::Help && !HELP_WINDOW_OPERATIONS.contains(&op) {
        return Err(ShellError::not_allowed(format!("a help window may not ask for {op}")));
    }
    Ok(())
}

fn text_argument<'a>(args: &'a Value, name: &str) -> Result<&'a str, ShellError> {
    args.get(name).and_then(Value::as_str).ok_or_else(|| ShellError::invalid(format!("{name} must be a string")))
}

/// A text that may be absent or null: `expectedRealPath` of `files.write`.
fn optional_text<'a>(args: &'a Value, name: &str) -> Result<Option<&'a str>, ShellError> {
    match args.get(name) {
        None | Some(Value::Null) => Ok(None),
        Some(Value::String(text)) => Ok(Some(text)),
        Some(_) => Err(ShellError::invalid(format!("{name} must be a string or null"))),
    }
}

/// [SP_DSH_02_02] [SP_DSH_02_03] [SP_DSH_02_05] The operations that work with the file system
/// or start a program. They wait, so the command runs them off the threads that serve pages.
fn system_operation(op: &str, args: &Value, log_directory: &str) -> Result<Value, ShellError> {
    match op {
        "files.stat" => files::stat(text_argument(args, "path")?),
        "files.read" => files::read(text_argument(args, "path")?, files::max_bytes(args.get("maxBytes"))?),
        "files.write" => {
            let (Some(path), Some(text)) = (args.get("path").and_then(Value::as_str), args.get("text").and_then(Value::as_str)) else {
                return Err(ShellError::invalid("a path that is absolute and a text are needed"));
            };
            files::write(path, text, optional_text(args, "expectedRealPath")?)
        }
        "log.append" | "log.write" => {
            let (Some(name), Some(text)) = (args.get("fileName").and_then(Value::as_str), args.get("text").and_then(Value::as_str)) else {
                return Err(ShellError::invalid("a log file name and a text are needed"));
            };
            if op == "log.append" {
                log::append(log_directory, name, text)
            } else {
                log::write(log_directory, name, text)
            }
        }
        "links.openExternal" => links::open_external(text_argument(args, "url")?),
        "links.handlerState" => Ok(links::handler_state(links::this_entry().as_ref())),
        "links.setHandler" => {
            let on = args.get("on").and_then(Value::as_bool).ok_or_else(|| ShellError::invalid("on is true or false"))?;
            links::set_handler(links::this_entry().as_ref(), on, links::register_with_the_system)
        }
        _ => Err(ShellError::unavailable(format!("the shell has no operation {op}"))),
    }
}

/// [SP_DSH_02_02] `files.chooseOpen`, `files.chooseSave`: the native dialog attached to the
/// calling window, or a scripted answer in a test ([SP_DSH_02_11]). One dialog per window.
fn choose_file(app: &AppHandle, shell: &Shell, window: &WebviewWindow, op: &str, args: &Value) -> Result<Value, ShellError> {
    let (dialog, name) = if op == "files.chooseSave" {
        let suggested_name = files::suggested_name(text_argument(args, "suggestedName")?);
        (FileDialog::Save { suggested_name }, CHOOSE_SAVE)
    } else {
        (FileDialog::Open, CHOOSE_OPEN)
    };
    let label = window.label();
    let Some(_shown) = shell.file_dialog_begins(label) else {
        return Err(ShellError::busy("the window already shows a native dialog"));
    };
    let chosen = match shell.answers() {
        // a scripted path is returned as given, without the replace question
        Some(answers) => Some(answers.take(name, "cancel")).filter(|answer| answer != "cancel"),
        // a path that is not Unicode has no exact text: a lossy one would name another file
        None => match native_dialog::choose_file(app, Some(window.clone()), dialog) {
            Some(path) => Some(path.into_os_string().into_string().map_err(|_| {
                ShellError::io_error("EILSEQ: the chosen path is not Unicode text; the program cannot name this file")
            })?),
            None => None,
        },
    };
    Ok(files::choice(chosen))
}

/// The one command of the page ([SP_DSH_02_01]). It runs off the main thread: an operation may
/// open a window or wait for a dialog.
#[tauri::command]
pub async fn shell(
    app: AppHandle,
    window: WebviewWindow,
    state: State<'_, Arc<Shell>>,
    op: String,
    args: Option<Value>,
) -> Result<Value, ShellError> {
    let shell: &Arc<Shell> = state.inner();
    let label = window.label().to_string();
    // [SP_DSH_03_01] only a page of the core's windows, loaded from the built-in files, is served
    let from_built_in = window.url().map(|url| window::is_built_in(&url)).unwrap_or(false);
    let kind = match shell.kind_of(&label) {
        Some(kind) if from_built_in => kind,
        _ => return Err(ShellError::not_allowed("only a page of the program's own windows may ask the shell")),
    };
    admit(kind, &op)?;
    let args = args.unwrap_or(Value::Null);
    match op.as_str() {
        "app.hello" => Ok(window::hello(&app, shell, &label)),
        "window.open" => window::open_application_window(&app, shell)
            .map(|label| json!({ "windowLabel": label }))
            .map_err(|e| ShellError::io_error(format!("the window was not opened: {e}"))),
        "window.setTitle" => window::set_title(&window, text_argument(&args, "title")?).map(|()| json!({})),
        "window.closeReply" => {
            window::close_reply(&app, shell, &label, text_argument(&args, "decision")?).map(|()| json!({}))
        }
        "window.close" => {
            window::close_now(&app, &label);
            Ok(json!({}))
        }
        "files.chooseOpen" | "files.chooseSave" => {
            let (app, shell) = (app.clone(), shell.clone());
            waited(move || choose_file(&app, &shell, &window, &op, &args)).await
        }
        "files.stat" | "files.read" | "files.write" | "log.append" | "log.write" | "links.openExternal"
        | "links.handlerState" | "links.setHandler" => {
            let shell = shell.clone();
            waited(move || system_operation(&op, &args, shell.log_directory())).await
        }
        "agent.attach" => {
            let prefs = endpoint::prefs_of(&args)?;
            shell.endpoints.attach(&app, shell, &label, prefs).await
        }
        "agent.status" => Ok(shell.endpoints.status(&label)),
        "agent.answer" => shell.endpoints.relay.answer(&label, &args).map(|()| json!({})),
        "profile.moveDone" => shell.profile.done(&label, &args).map(|()| json!({})),
        _ => Err(ShellError::unavailable(format!("this build of the core does not serve {op} yet"))),
    }
}

/// Runs an operation that waits — for the file system, a program or a dialog — on a thread
/// meant for waiting, and gives its answer.
async fn waited(operation: impl FnOnce() -> Result<Value, ShellError> + Send + 'static) -> Result<Value, ShellError> {
    tauri::async_runtime::spawn_blocking(operation)
        .await
        .unwrap_or_else(|e| Err(ShellError::io_error(format!("EIO: the operation did not complete: {e}"))))
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn an_unknown_operation_is_unavailable() {
        assert_eq!(admit(Kind::Application, "files.remove").unwrap_err().code, "unavailable");
        assert_eq!(admit(Kind::Help, "files.remove").unwrap_err().code, "unavailable");
        assert!(admit(Kind::Application, "files.read").is_ok());
    }

    // SP_DSH_05_01 "help window | what it may call"
    #[test]
    fn a_help_window_is_served_four_operations() {
        for op in OPERATIONS {
            let served = matches!(op, "app.hello" | "links.openExternal" | "window.setTitle" | "window.close");
            match admit(Kind::Help, op) {
                Ok(()) => assert!(served, "{op} is not for a help window"),
                Err(e) => {
                    assert!(!served, "{op} is for a help window");
                    assert_eq!(e.code, "not_allowed", "{op}");
                }
            }
        }
    }

    #[test]
    fn a_refusal_serialises_as_the_page_reads_it() {
        let json = serde_json::to_string(&ShellError::invalid("title must be a string")).unwrap();
        assert_eq!(json, r#"{"code":"invalid","message":"title must be a string"}"#);
    }
}
