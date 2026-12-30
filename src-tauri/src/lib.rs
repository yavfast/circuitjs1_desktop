//! The native core of the desktop shell (C_DSH, SP_DSH): the program that opens the page of the
//! simulator in its windows and does for it what a page cannot do itself.
//!
//! The page asks through one command, `shell` ([SP_DSH_02_01]); the core tells a page through
//! core events ([SP_DSH_01_05]). The page stays a complete web application: nothing here is
//! needed to build or to run the web variant.

pub mod engine;
pub mod logs;
pub mod mcp;
pub mod native_dialog;
pub mod profile;
pub mod shell;
pub mod start_args;

use std::sync::Arc;

use tauri::Manager;
use tauri_plugin_window_state::StateFlags;

use shell::{
    test_answers::TestAnswers,
    window::{self, Facts, Shell, FIRST_WINDOW},
};

/// The exit code of a start refused for its engine ([SP_DSH_02_09]).
const EXIT_ENGINE_REFUSED: i32 = 2;

/// [SP_DSH_04_01] The start of the program: engine check → single program → log directory →
/// first window → start arguments.
pub fn run() {
    let engine_version = engine::found();
    if let Err(message) = engine::check(&engine_version) {
        refuse_the_start(message);
        return;
    }
    let state = Arc::new(Shell::new(TestAnswers::from_environment()));
    // not `std::env::args`: it panics on an argument that is not Unicode
    let arguments = start_args::texts_of(std::env::args_os().skip(1));
    tauri::Builder::default()
        // [SP_DSH_02_06] registered first: a second start hands its arguments over and ends
        .plugin(tauri_plugin_single_instance::init(|app, argv, _folder| {
            let state = app.state::<Arc<Shell>>();
            // the first item names the program
            window::on_arguments(app, state.inner(), argv.get(1..).unwrap_or(&[]), true);
        }))
        // [SP_DSH_02_04] "Size and place": remembered for the first application window only
        .plugin(
            tauri_plugin_window_state::Builder::default()
                .with_state_flags(StateFlags::SIZE | StateFlags::POSITION | StateFlags::MAXIMIZED)
                .with_filter(|label| label == FIRST_WINDOW)
                .build(),
        )
        .manage(state.clone())
        .invoke_handler(tauri::generate_handler![shell::shell])
        .setup(move |app| {
            let handle = app.handle().clone();
            let state_directory = app.path().app_data_dir()?;
            let log_directory = logs::make_directory(&std::env::temp_dir(), &state_directory);
            if let Some(directory) = &log_directory {
                logs::open(directory);
            }
            let package = app.package_info();
            logs::info(&format!("{} {} starts; engine {} {engine_version}", package.name, package.version, engine::ENGINE_NAME));
            if log_directory.is_none() {
                logs::warn("no log directory could be made: the page's log files are not written");
            }
            if let Some(answers) = state.answers() {
                logs::info(&format!("native dialogs take scripted answers from {}", answers.file().display()));
            }
            state.set_facts(Facts {
                // the name shown in titles carries the version, as the title of the application always did
                name: format!("{} {}", app.config().product_name.clone().unwrap_or_else(|| package.name.clone()), package.version),
                version: package.version.to_string(),
                engine_version: engine_version.clone(),
                log_directory: log_directory.as_deref().map(logs::directory_text).unwrap_or_default(),
            });
            // [SP_DSH_02_08] the old profile is read before the first window, which moves it
            state.profile.begin(&state_directory, app.path().config_dir().ok().as_deref());
            window::open_application_window(&handle, &state)?;
            window::on_arguments(&handle, &state, &arguments, false);
            Ok(())
        })
        .run(tauri::generate_context!())
        .expect("the desktop shell could not start");
}

/// [SP_DSH_02_09] "Older engine": the message, no window, a non-zero exit code. Nothing else of
/// the program is set up — no single-program name is taken, no directory is made.
fn refuse_the_start(message: String) {
    eprintln!("{message}");
    let shown = message.clone();
    let result = tauri::Builder::default()
        .setup(move |app| {
            let handle = app.handle().clone();
            let title = app.config().product_name.clone().unwrap_or_default();
            native_dialog::error(app.handle(), title, shown, move || handle.exit(EXIT_ENGINE_REFUSED));
            Ok(())
        })
        .run(tauri::generate_context!());
    if result.is_err() {
        // the message is on the error output; the exit code still tells the refusal
        std::process::exit(EXIT_ENGINE_REFUSED);
    }
}
