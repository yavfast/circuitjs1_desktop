//! [SP_DSH_02_02] [SP_DSH_02_04] [SP_DSH_02_09] The core's own dialogs: messages, questions and
//! the two file dialogs.
//!
//! They are made with the dialog library itself, not with Tauri's dialog plugin: the plugin's
//! start script replaces `alert` and `confirm` of every page with calls that answer later. The
//! page reads the answer of `confirm` at once, so it would take every question for a yes, and
//! an `alert` would show nothing.

use std::{
    path::PathBuf,
    sync::{mpsc, Arc, Mutex},
};

use rfd::{AsyncFileDialog, AsyncMessageDialog, MessageButtons, MessageDialogResult, MessageLevel};
use tauri::{AppHandle, WebviewWindow};

/// Shows an error message with one button and calls `done` when it is closed — also when the
/// message could not be shown, so a caller that ends the program with it always ends.
pub fn error(app: &AppHandle, title: String, text: String, done: impl FnOnce() + Send + 'static) {
    show(app, None, MessageLevel::Error, title, text, MessageButtons::Ok, move |_| done());
}

/// Asks a question with two buttons and waits for the answer; true for the first button. A
/// dialog that could not be shown answers false. Not for the main thread: the dialog lives there.
pub fn ask(app: &AppHandle, parent: Option<WebviewWindow>, title: String, text: String, first: &str, second: &str) -> bool {
    let (answer, answered) = mpsc::channel();
    let buttons = MessageButtons::OkCancelCustom(first.to_string(), second.to_string());
    show(app, parent, MessageLevel::Warning, title, text, buttons, move |result| {
        let _ = answer.send(result);
    });
    // the library names the first custom button `Ok` on Linux and gives its text elsewhere
    match answered.recv() {
        Ok(MessageDialogResult::Ok) => true,
        Ok(MessageDialogResult::Custom(text)) => text == first,
        _ => false,
    }
}

/// Which file dialog: one that picks an existing file, or one that names a file to save —
/// starting with a name, and asking itself before an existing file is replaced.
pub enum FileDialog {
    Open,
    Save { suggested_name: String },
}

/// Shows a file dialog attached to `parent` and waits for the answer: the chosen path, or none
/// when the dialog was cancelled or could not be shown. Not for the main thread.
pub fn choose_file(app: &AppHandle, parent: Option<WebviewWindow>, dialog: FileDialog) -> Option<PathBuf> {
    let (answer, answered) = mpsc::channel();
    let cancelled = answer.clone();
    let shown = app.run_on_main_thread(move || {
        let mut chooser = AsyncFileDialog::new();
        if let Some(parent) = &parent {
            chooser = chooser.set_parent(parent);
        }
        // the dialog is made on the main thread; its answer is waited for off it
        match dialog {
            FileDialog::Open => {
                let chosen = chooser.pick_file();
                std::thread::spawn(move || {
                    let _ = answer.send(tauri::async_runtime::block_on(chosen).map(|file| file.path().to_path_buf()));
                });
            }
            FileDialog::Save { suggested_name } => {
                if !suggested_name.is_empty() {
                    chooser = chooser.set_file_name(suggested_name);
                }
                let chosen = chooser.save_file();
                std::thread::spawn(move || {
                    let _ = answer.send(tauri::async_runtime::block_on(chosen).map(|file| file.path().to_path_buf()));
                });
            }
        }
    });
    if let Err(e) = shown {
        crate::logs::warn(&format!("a file dialog was not shown: {e}"));
        let _ = cancelled.send(None);
    }
    // only the dialog's own thread holds a sender now: if it ends without an answer, so does this
    drop(cancelled);
    answered.recv().ok().flatten()
}

fn show(
    app: &AppHandle,
    parent: Option<WebviewWindow>,
    level: MessageLevel,
    title: String,
    text: String,
    buttons: MessageButtons,
    done: impl FnOnce(MessageDialogResult) + Send + 'static,
) {
    // held so that the path that shows nothing can still answer
    let done = Arc::new(Mutex::new(Some(done)));
    let answer = done.clone();
    let shown = app.run_on_main_thread(move || {
        let mut dialog = AsyncMessageDialog::new()
            .set_title(title)
            .set_description(text)
            .set_level(level)
            .set_buttons(buttons);
        if let Some(parent) = &parent {
            dialog = dialog.set_parent(parent);
        }
        let closed = dialog.show();
        // the answer is waited for off the main thread, which runs the dialog
        std::thread::spawn(move || {
            let result = tauri::async_runtime::block_on(closed);
            if let Some(done) = answer.lock().unwrap_or_else(|e| e.into_inner()).take() {
                done(result);
            }
        });
    });
    if let Err(e) = shown {
        crate::logs::warn(&format!("a native dialog was not shown: {e}"));
        if let Some(done) = done.lock().unwrap_or_else(|e| e.into_inner()).take() {
            done(MessageDialogResult::Cancel);
        }
    }
}
