//! [SP_DSH_01_08] The state file of the core, `shell-state.json`: the only memory the core
//! keeps of the move of the old profile.

use std::{
    fs,
    io::{self, Write},
    path::Path,
};

use serde_json::{json, Value};

use crate::logs;

pub const FILE: &str = "shell-state.json";
/// the name an unparsable state file is kept under
pub const DAMAGED_FILE: &str = "shell-state.json.damaged";
const STAGING_FILE: &str = ".shell-state.json.tmp";
const SCHEMA: u64 = 1;
/// the bound of the lists `leftOut` and `skipped`
pub const LIST_MAX: usize = 100;
pub const ENTRY_MAX: usize = 200;

/// [SP_DSH_04_04]
#[derive(Clone, Copy, Debug, PartialEq, Eq)]
pub enum MoveState {
    Pending,
    Done,
    NoneFound,
    Failed,
    Abandoned,
}

impl MoveState {
    pub fn text(self) -> &'static str {
        match self {
            MoveState::Pending => "pending",
            MoveState::Done => "done",
            MoveState::NoneFound => "none-found",
            MoveState::Failed => "failed",
            MoveState::Abandoned => "abandoned",
        }
    }

    fn of(text: &str) -> Option<MoveState> {
        [MoveState::Pending, MoveState::Done, MoveState::NoneFound, MoveState::Failed, MoveState::Abandoned]
            .into_iter()
            .find(|state| state.text() == text)
    }

    /// The next start does not look at the old profile.
    pub fn is_final(self) -> bool {
        matches!(self, MoveState::Done | MoveState::NoneFound | MoveState::Abandoned)
    }
}

#[derive(Clone, Debug, PartialEq, Eq)]
pub struct ProfileMove {
    pub state: MoveState,
    pub tries: u32,
    pub at: Option<String>,
    pub reason: Option<String>,
    pub written: u64,
    pub left_out: Vec<String>,
    pub skipped: Vec<String>,
}

impl Default for ProfileMove {
    fn default() -> ProfileMove {
        ProfileMove { state: MoveState::Pending, tries: 0, at: None, reason: None, written: 0, left_out: Vec::new(), skipped: Vec::new() }
    }
}

/// A list of keys within its bound: an entry of at most `ENTRY_MAX` characters, at most
/// `LIST_MAX` entries; a longer list is cut, and its last entry tells how many were left out.
pub fn bounded(list: Vec<String>) -> Vec<String> {
    let total = list.len();
    let mut out: Vec<String> = list.into_iter().map(|entry| entry.chars().take(ENTRY_MAX).collect()).collect();
    if total > LIST_MAX {
        out.truncate(LIST_MAX - 1);
        out.push(format!("… and {} more", total - (LIST_MAX - 1)));
    }
    out
}

fn texts(value: Option<&Value>) -> Vec<String> {
    let list = value.and_then(Value::as_array).map(|a| a.iter().filter_map(|v| v.as_str().map(str::to_string)).collect());
    bounded(list.unwrap_or_default())
}

fn parse(text: &str) -> Option<ProfileMove> {
    let value: Value = serde_json::from_str(text).ok()?;
    let record = value.as_object()?.get("profileMove")?.as_object()?;
    let text_of = |name: &str| record.get(name).and_then(Value::as_str).map(str::to_string);
    Some(ProfileMove {
        state: MoveState::of(record.get("state")?.as_str()?)?,
        tries: record.get("tries").and_then(Value::as_u64).map(|n| n.min(u64::from(u32::MAX)) as u32).unwrap_or(0),
        at: text_of("at"),
        reason: text_of("reason"),
        written: record.get("written").and_then(Value::as_u64).unwrap_or(0),
        left_out: texts(record.get("leftOut")),
        skipped: texts(record.get("skipped")),
    })
}

/// The state as the file holds it. An absent file counts as the defaults; an unparsable one
/// is kept beside under another name and counts as the defaults too.
pub fn load(directory: &Path) -> ProfileMove {
    let file = directory.join(FILE);
    let text = match fs::read(&file) {
        Ok(bytes) => String::from_utf8_lossy(&bytes).into_owned(),
        Err(e) if e.kind() == io::ErrorKind::NotFound => return ProfileMove::default(),
        Err(e) => {
            logs::warn(&format!("the state file of the core could not be read ({e}); its defaults apply"));
            return ProfileMove::default();
        }
    };
    match parse(&text) {
        Some(state) => state,
        None => {
            let kept = directory.join(DAMAGED_FILE);
            match fs::rename(&file, &kept) {
                Ok(()) => logs::warn(&format!("the state file of the core held no state; it is kept as {DAMAGED_FILE} and its defaults apply")),
                Err(e) => logs::warn(&format!("the state file of the core held no state and could not be set aside ({e}); its defaults apply")),
            }
            ProfileMove::default()
        }
    }
}

fn text_of(state: &ProfileMove) -> String {
    let value = json!({
        "schema": SCHEMA,
        "profileMove": {
            "state": state.state.text(),
            "tries": state.tries,
            "at": state.at,
            "reason": state.reason,
            "written": state.written,
            "leftOut": state.left_out,
            "skipped": state.skipped,
        }
    });
    let mut text = serde_json::to_string_pretty(&value).unwrap_or_else(|_| String::from("{}"));
    text.push('\n');
    text
}

/// Writes the state whole: a staging file with user-only permissions, then a rename.
pub fn save(directory: &Path, state: &ProfileMove) -> io::Result<()> {
    fs::create_dir_all(directory)?;
    let staging = directory.join(STAGING_FILE);
    let _ = fs::remove_file(&staging);
    let mut options = fs::OpenOptions::new();
    options.write(true).create_new(true);
    #[cfg(unix)]
    {
        use std::os::unix::fs::OpenOptionsExt;
        options.mode(0o600);
    }
    let written = (|| {
        let mut file = options.open(&staging)?;
        file.write_all(text_of(state).as_bytes())?;
        file.sync_all()?;
        fs::rename(&staging, directory.join(FILE))
    })();
    if written.is_err() {
        let _ = fs::remove_file(&staging);
    }
    written
}

#[cfg(test)]
pub(crate) mod tests {
    use super::*;
    use std::path::PathBuf;

    /// A scratch directory of one test, removed when the value is dropped.
    pub(crate) struct Scratch(pub PathBuf);

    impl Scratch {
        pub(crate) fn new(name: &str) -> Scratch {
            let directory = std::env::temp_dir().join(format!("circuitjs-core-test-{}-{name}", std::process::id()));
            let _ = fs::remove_dir_all(&directory);
            fs::create_dir_all(&directory).expect("a scratch directory");
            Scratch(directory)
        }
    }

    impl Drop for Scratch {
        fn drop(&mut self) {
            let _ = fs::remove_dir_all(&self.0);
        }
    }

    #[test]
    fn an_absent_file_counts_as_the_defaults() {
        let scratch = Scratch::new("state-absent");
        assert_eq!(load(&scratch.0), ProfileMove::default());
        assert_eq!(ProfileMove::default().state, MoveState::Pending);
    }

    #[test]
    fn a_saved_state_is_read_back_and_is_the_users_only() {
        let scratch = Scratch::new("state-saved");
        let state = ProfileMove {
            state: MoveState::Done,
            tries: 1,
            at: Some("2026-12-30T10:00:00.000Z".into()),
            reason: None,
            written: 12,
            left_out: vec!["circuitjs_tabs_session".into()],
            skipped: vec!["entry 3".into()],
        };
        save(&scratch.0, &state).unwrap();
        assert_eq!(load(&scratch.0), state);
        assert!(!scratch.0.join(STAGING_FILE).exists());
        #[cfg(unix)]
        {
            use std::os::unix::fs::PermissionsExt;
            assert_eq!(fs::metadata(scratch.0.join(FILE)).unwrap().permissions().mode() & 0o777, 0o600);
        }
        // a second save replaces the file whole
        save(&scratch.0, &ProfileMove::default()).unwrap();
        assert_eq!(load(&scratch.0), ProfileMove::default());
    }

    // SP_DSH_05_04 "The state file is damaged"
    #[test]
    fn a_damaged_file_is_kept_beside_and_the_defaults_apply() {
        for (name, text) in [("no-json", "not json at all"), ("no-record", "[1, 2]"), ("bad-state", r#"{"profileMove": {"state": "finished"}}"#)] {
            let scratch = Scratch::new(&format!("state-damaged-{name}"));
            fs::write(scratch.0.join(FILE), text).unwrap();
            assert_eq!(load(&scratch.0), ProfileMove::default(), "{name}");
            assert!(!scratch.0.join(FILE).exists(), "{name}");
            assert_eq!(fs::read_to_string(scratch.0.join(DAMAGED_FILE)).unwrap(), text, "{name}");
            // the next save writes a state file again
            save(&scratch.0, &ProfileMove::default()).unwrap();
            assert!(scratch.0.join(FILE).exists(), "{name}");
        }
    }

    #[test]
    fn a_long_list_is_cut_and_says_how_many_were_left_out() {
        let list: Vec<String> = (0..250).map(|i| format!("key{i}")).collect();
        let cut = bounded(list);
        assert_eq!(cut.len(), LIST_MAX);
        assert_eq!(cut[98], "key98");
        assert_eq!(cut[99], "… and 151 more");
        let long = bounded(vec!["ж".repeat(500)]);
        assert_eq!(long[0].chars().count(), ENTRY_MAX);
        assert_eq!(bounded(vec!["a".into(); LIST_MAX]).len(), LIST_MAX);
    }
}
