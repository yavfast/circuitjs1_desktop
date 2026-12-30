//! [SP_DSH_02_08] The one-time move of the old profile: the read at the start of the core,
//! the step handed to the first application window, and its report.

pub mod old_store;
pub mod start_step;
pub mod state;

use std::{
    path::{Path, PathBuf},
    sync::{Mutex, MutexGuard},
    time::{SystemTime, UNIX_EPOCH},
};

use serde_json::{json, Value};

use crate::{logs, shell::ShellError};
use old_store::Outcome;
use state::{MoveState, ProfileMove};

/// failed tries of the read after which the move is abandoned
pub const MOVE_TRIES: u32 = 3;

struct Inner {
    /// the state directory of the core; none before `begin`
    directory: Option<PathBuf>,
    state: ProfileMove,
    old_folder: Option<String>,
    /// the items of this run's read, in the order of the step, until a window takes them
    items: Option<Vec<(String, String)>>,
    /// the keys that did not decode in this run's read, kept until the report
    skipped: Vec<String>,
    /// the window the step was handed to
    handed_to: Option<String>,
    reported: bool,
    announce: Announce,
}

/// Who tells the user that the record changed in this run: one application window.
#[derive(Clone, Debug, PartialEq, Eq)]
enum Announce {
    /// nothing changed, or the window that was told loaded its page again
    Nothing,
    /// the record changed and no window asked yet
    Waiting,
    /// this window was told; it is told the same until its page loads again
    Told(String),
}

/// The move of the old profile in this run of the core.
pub struct Move {
    inner: Mutex<Inner>,
}

impl Default for Move {
    fn default() -> Move {
        // before `begin` there is nothing to move and nothing to tell
        let state = ProfileMove { state: MoveState::NoneFound, ..ProfileMove::default() };
        Move {
            inner: Mutex::new(Inner {
                directory: None,
                state,
                old_folder: None,
                items: None,
                skipped: Vec::new(),
                handed_to: None,
                reported: false,
                announce: Announce::Nothing,
            }),
        }
    }
}

fn now() -> String {
    let since = SystemTime::now().duration_since(UNIX_EPOCH).unwrap_or_default();
    logs::utc_text(since.as_secs(), since.subsec_millis())
}

fn save(directory: Option<&Path>, state: &ProfileMove) {
    let Some(directory) = directory else { return };
    if let Err(e) = state::save(directory, state) {
        logs::warn(&format!("the state file of the core was not written: {e}"));
    }
}

impl Move {
    fn lock(&self) -> MutexGuard<'_, Inner> {
        self.inner.lock().unwrap_or_else(|e| e.into_inner())
    }

    /// `readOldProfile`: at the start of the core, before the first window. `config_home` is
    /// where the old profile's folder lies; none when the system names no such place.
    pub fn begin(&self, state_directory: &Path, config_home: Option<&Path>) {
        old_store::remove_scratch(state_directory);
        let mut state = state::load(state_directory);
        let old_folder = config_home.map(|home| old_store::old_folder(home).to_string_lossy().into_owned());
        let mut read = None;
        let mut changed = false;
        if !state.state.is_final() {
            let outcome = match config_home {
                Some(home) => old_store::read(&old_store::store_of(home), state_directory),
                None => Outcome::Absent,
            };
            match outcome {
                Outcome::Absent => {
                    logs::info("no old profile was found: nothing is moved");
                    state = ProfileMove { state: MoveState::NoneFound, at: Some(now()), tries: state.tries, ..ProfileMove::default() };
                    changed = true;
                }
                Outcome::Failed(reason) => {
                    state.tries = state.tries.saturating_add(1);
                    state.state = if state.tries >= MOVE_TRIES { MoveState::Abandoned } else { MoveState::Failed };
                    logs::warn(&format!("the old profile was not read (try {} of {MOVE_TRIES}): {reason}", state.tries));
                    state.reason = Some(reason);
                    state.at = Some(now());
                    changed = true;
                }
                Outcome::Read(found) => {
                    logs::info(&format!(
                        "the old profile was read: {} item(s) to move, {} that did not decode",
                        found.items.len(),
                        found.skipped.len()
                    ));
                    read = Some(found);
                }
            }
        }
        if changed {
            save(Some(state_directory), &state);
        }
        let mut inner = self.lock();
        inner.directory = Some(state_directory.to_path_buf());
        inner.state = state;
        inner.old_folder = old_folder;
        inner.announce = if changed { Announce::Waiting } else { Announce::Nothing };
        if let Some(found) = read {
            inner.items = Some(start_step::ordered(found.items));
            inner.skipped = found.skipped;
        }
    }

    /// The start script of the application window `label`. The first window of a run that
    /// has items gets the step with them; every other one the first line only.
    pub fn start_script(&self, label: &str, is_first_window: bool) -> String {
        let items = {
            let mut inner = self.lock();
            if is_first_window && inner.handed_to.is_none() && inner.items.is_some() {
                inner.handed_to = Some(label.to_string());
                inner.items.take()
            } else {
                None
            }
        };
        match items {
            Some(items) => {
                logs::info(&format!("the window {label} gets the move of the old profile: {} item(s)", items.len()));
                start_step::step(&items)
            }
            None => start_step::line(),
        }
    }

    /// `profile.moveDone`: the report of the window start step, accepted once per run.
    pub fn done(&self, label: &str, args: &Value) -> Result<(), ShellError> {
        let written = args.get("written").and_then(Value::as_u64).ok_or_else(|| ShellError::invalid("written must be a whole number, zero or more"))?;
        let left_out = args
            .get("leftOut")
            .and_then(Value::as_array)
            .and_then(|list| list.iter().map(|v| v.as_str().map(str::to_string)).collect::<Option<Vec<String>>>())
            .ok_or_else(|| ShellError::invalid("leftOut must be a list of strings"))?;
        let (directory, state) = {
            let mut inner = self.lock();
            if inner.handed_to.as_deref() != Some(label) {
                return Err(ShellError::not_allowed("no move of the old profile is handed to this window"));
            }
            if inner.reported {
                return Err(ShellError::not_allowed("the move of the old profile was already reported in this run"));
            }
            inner.reported = true;
            inner.announce = Announce::Waiting;
            let skipped = std::mem::take(&mut inner.skipped);
            inner.state = ProfileMove {
                state: MoveState::Done,
                tries: inner.state.tries,
                at: Some(now()),
                reason: None,
                written,
                left_out: state::bounded(left_out),
                skipped: state::bounded(skipped),
            };
            (inner.directory.clone(), inner.state.clone())
        };
        logs::info(&format!(
            "the old profile is moved: {} item(s) written, {} left out, {} that did not decode",
            state.written,
            state.left_out.len(),
            state.skipped.len()
        ));
        save(directory.as_deref(), &state);
        Ok(())
    }

    /// The page of the window `label` loads anew: what it was told, it has shown.
    pub fn page_loads(&self, label: &str) {
        let mut inner = self.lock();
        if inner.announce == Announce::Told(label.to_string()) {
            inner.announce = Announce::Nothing;
        }
    }

    /// [SP_DSH_01_04] `AppInfo.profileMove`. `window` names the application window that asks;
    /// a help window gives none. The first application window to ask after the record changed
    /// is the one that tells the user: every answer to it carries `announce` until its page
    /// loads again — a page says `app.hello` more than once.
    pub fn info(&self, window: Option<&str>) -> Value {
        let mut inner = self.lock();
        if let (Announce::Waiting, Some(label)) = (&inner.announce, window) {
            inner.announce = Announce::Told(label.to_string());
        }
        let announce = matches!((&inner.announce, window), (Announce::Told(told), Some(label)) if told == label);
        let state = &inner.state;
        json!({
            "state": state.state.text(),
            "written": state.written,
            "leftOut": state.left_out,
            "skipped": state.skipped,
            "reason": state.reason,
            "oldFolder": if state.state == MoveState::NoneFound { None } else { inner.old_folder.clone() },
            "announce": announce
        })
    }
}

#[cfg(test)]
mod tests {
    use super::*;
    use rusty_leveldb::{Options, WriteBatch, DB};
    use state::tests::Scratch;
    use std::fs;

    /// A config home with an old store of two items of the application's page.
    fn old_profile(config_home: &Path) {
        let store = old_store::store_of(config_home);
        fs::create_dir_all(store.parent().unwrap()).unwrap();
        let mut options = Options::default();
        options.create_if_missing = true;
        let mut db = DB::open(&store, options).unwrap();
        let mut batch = WriteBatch::default();
        for (key, value) in [("long", "a longer value"), ("short", "v")] {
            let mut entry = format!("_{}", old_store::OLD_ORIGIN).into_bytes();
            entry.push(0);
            entry.push(1);
            entry.extend_from_slice(key.as_bytes());
            let mut stored = vec![1u8];
            stored.extend_from_slice(value.as_bytes());
            batch.put(&entry, &stored);
        }
        db.write(batch, true).unwrap();
        db.close().unwrap();
    }

    fn report(written: u64, left_out: &[&str]) -> Value {
        json!({ "written": written, "leftOut": left_out })
    }

    #[test]
    fn before_the_start_there_is_nothing_to_move() {
        let moved = Move::default();
        let info = moved.info(Some("w1"));
        assert_eq!(info["state"], "none-found");
        assert_eq!(info["announce"], false);
        assert_eq!(info["oldFolder"], Value::Null);
        assert_eq!(moved.start_script("w1", true), start_step::line());
        assert_eq!(moved.done("w1", &report(0, &[])).unwrap_err().code, "not_allowed");
    }

    #[test]
    fn no_old_profile_is_remembered_and_not_looked_for_again() {
        let scratch = Scratch::new("move-none");
        let (state_dir, config) = (scratch.0.join("state"), scratch.0.join("config"));
        let moved = Move::default();
        moved.begin(&state_dir, Some(&config));
        assert_eq!(moved.info(None)["state"], "none-found");
        assert_eq!(state::load(&state_dir).state, MoveState::NoneFound);
        // SP_DSH_04_04: an old profile that appears later is not moved
        old_profile(&config);
        let later = Move::default();
        later.begin(&state_dir, Some(&config));
        assert_eq!(later.info(Some("w1"))["state"], "none-found");
        assert_eq!(later.start_script("w1", true), start_step::line());
    }

    #[test]
    fn the_first_window_gets_the_step_and_reports_once() {
        let scratch = Scratch::new("move-done");
        let (state_dir, config) = (scratch.0.join("state"), scratch.0.join("config"));
        old_profile(&config);
        let moved = Move::default();
        moved.begin(&state_dir, Some(&config));
        // read, not yet reported: the state stays, and nothing is announced
        let info = moved.info(Some("w1"));
        assert_eq!((info["state"].as_str(), info["announce"].as_bool()), (Some("pending"), Some(false)));
        assert_eq!(info["oldFolder"], config.join("CircuitSimulator").to_string_lossy().as_ref());
        assert!(!state_dir.join(state::FILE).exists());

        // a window that is not the first one gets the line only, and may not report
        assert_eq!(moved.start_script("w2", false), start_step::line());
        let script = moved.start_script("w1", true);
        let short = script.find(r#"["short","v"]"#).expect("the short item");
        assert!(short < script.find(r#"["long","a longer value"]"#).expect("the long item"), "the shortest value first");
        assert_eq!(moved.start_script("w1", true), start_step::line(), "the items are handed once");
        assert_eq!(moved.done("w2", &report(2, &[])).unwrap_err().code, "not_allowed");

        assert_eq!(moved.done("w1", &json!({ "written": -1, "leftOut": [] })).unwrap_err().code, "invalid");
        assert_eq!(moved.done("w1", &json!({ "written": 1.5, "leftOut": [] })).unwrap_err().code, "invalid");
        assert_eq!(moved.done("w1", &json!({ "written": 1, "leftOut": "long" })).unwrap_err().code, "invalid");
        assert_eq!(moved.done("w1", &json!({ "written": 1, "leftOut": [1] })).unwrap_err().code, "invalid");
        assert_eq!(moved.done("w1", &json!({ "written": 1 })).unwrap_err().code, "invalid");

        // a list over the bound is cut, not refused
        let many: Vec<String> = (0..150).map(|i| format!("k{i}")).collect();
        moved.done("w1", &json!({ "written": 1, "leftOut": many })).unwrap();
        // SP_DSH_05_01: the second report of a run is refused
        assert_eq!(moved.done("w1", &report(1, &[])).unwrap_err().code, "not_allowed");

        let info = moved.info(Some("w1"));
        assert_eq!((info["state"].as_str(), info["written"].as_u64(), info["announce"].as_bool()), (Some("done"), Some(1), Some(true)));
        assert_eq!(info["leftOut"].as_array().unwrap().len(), state::LIST_MAX);
        // one window is told, in each of its answers, until its page loads again
        assert_eq!(moved.info(Some("w1"))["announce"], true);
        assert_eq!(moved.info(Some("w2"))["announce"], false);
        assert_eq!(moved.info(None)["announce"], false);
        moved.page_loads("w2");
        assert_eq!(moved.info(Some("w1"))["announce"], true);
        moved.page_loads("w1");
        assert_eq!(moved.info(Some("w1"))["announce"], false);
        let saved = state::load(&state_dir);
        assert_eq!((saved.state, saved.written, saved.left_out.len()), (MoveState::Done, 1, state::LIST_MAX));

        // SP_DSH_05_02 "The move runs once": the next start does not open the old store,
        // which may be gone by then
        fs::remove_dir_all(&config).unwrap();
        let next = Move::default();
        next.begin(&state_dir, Some(&config));
        let info = next.info(Some("w1"));
        assert_eq!((info["state"].as_str(), info["announce"].as_bool()), (Some("done"), Some(false)));
        assert_eq!(next.start_script("w1", true), start_step::line());
    }

    #[test]
    fn a_read_that_fails_is_tried_three_times() {
        let scratch = Scratch::new("move-failed");
        let (state_dir, config) = (scratch.0.join("state"), scratch.0.join("config"));
        // a store that is a file fails every try
        let store = old_store::store_of(&config);
        fs::create_dir_all(store.parent().unwrap()).unwrap();
        fs::write(&store, "not a store").unwrap();
        for (tries, expected) in [(1, "failed"), (2, "failed"), (3, "abandoned")] {
            let moved = Move::default();
            moved.begin(&state_dir, Some(&config));
            let info = moved.info(Some("w1"));
            assert_eq!(info["state"], expected, "try {tries}");
            assert_eq!(info["announce"], true, "try {tries}");
            assert!(info["reason"].as_str().unwrap().contains("not a directory"), "try {tries}");
            assert_eq!(state::load(&state_dir).tries, tries);
            assert_eq!(moved.start_script("w1", true), start_step::line());
        }
        // abandoned: the old profile is not looked at again, and nothing is announced
        fs::remove_file(&store).unwrap();
        old_profile(&config);
        let moved = Move::default();
        moved.begin(&state_dir, Some(&config));
        let info = moved.info(Some("w1"));
        assert_eq!((info["state"].as_str(), info["announce"].as_bool()), (Some("abandoned"), Some(false)));
    }

    // SP_DSH_05_04 "The state file is damaged": the defaults apply, so the old store is read
    // again; the mark of the page's storage keeps a move that was done from being repeated
    #[test]
    fn a_damaged_state_file_makes_the_next_start_read_again() {
        let scratch = Scratch::new("move-damaged");
        let (state_dir, config) = (scratch.0.join("state"), scratch.0.join("config"));
        old_profile(&config);
        fs::create_dir_all(&state_dir).unwrap();
        fs::write(state_dir.join(state::FILE), "{ damaged").unwrap();
        let moved = Move::default();
        moved.begin(&state_dir, Some(&config));
        assert_eq!(moved.info(Some("w1"))["state"], "pending");
        assert!(state_dir.join(state::DAMAGED_FILE).exists());
        assert_ne!(moved.start_script("w1", true), start_step::line());
        moved.done("w1", &report(2, &[])).unwrap();
        assert_eq!(state::load(&state_dir).state, MoveState::Done);
    }

    // a failed try followed by a read that works: [failed] --read ok, reported--> [done]
    #[test]
    fn a_move_after_a_failed_try_is_done() {
        let scratch = Scratch::new("move-after-failure");
        let (state_dir, config) = (scratch.0.join("state"), scratch.0.join("config"));
        let store = old_store::store_of(&config);
        fs::create_dir_all(store.parent().unwrap()).unwrap();
        fs::write(&store, "not a store").unwrap();
        Move::default().begin(&state_dir, Some(&config));
        fs::remove_file(&store).unwrap();
        old_profile(&config);
        let moved = Move::default();
        moved.begin(&state_dir, Some(&config));
        let info = moved.info(Some("w1"));
        assert_eq!((info["state"].as_str(), info["announce"].as_bool()), (Some("failed"), Some(false)));
        assert_ne!(moved.start_script("w1", true), start_step::line());
        moved.done("w1", &report(2, &[])).unwrap();
        let saved = state::load(&state_dir);
        assert_eq!((saved.state, saved.tries, saved.reason), (MoveState::Done, 1, None));
    }
}
