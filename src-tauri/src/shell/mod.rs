//! [SP_DSH_02_01] The shell seam on the side of the core: the one command a page may call.
//!
//! `shell(op, args)` takes the name of an operation and one argument object, and answers with a
//! result object or a ShellError. The list of operations is closed; an operation acts for the
//! window that called it ([SP_DSH_03_01]).

pub mod close_flow;
pub mod test_answers;
pub mod window;

use std::sync::Arc;

use serde::Serialize;
use serde_json::{json, Value};
use tauri::{AppHandle, State, WebviewWindow};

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
        _ => Err(ShellError::unavailable(format!("this build of the core does not serve {op} yet"))),
    }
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
