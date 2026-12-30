//! [SP_DSH_02_11] Scripted answers of native dialogs, for the tests of the shell layer.
//!
//! When the program is started with `CIRCUITJS_SHELL_TEST_ANSWERS` naming a file, a native dialog
//! shows nothing and takes the first line of that file not taken yet as its answer. The variable
//! is read once, at the start; the file is read at each dialog, so a test adds lines while the
//! program runs. Each dialog answered this way adds one line — the dialog and the answer it got —
//! to the record `<answers file>.asked`.

use std::{
    fs::{self, OpenOptions},
    io::Write,
    path::PathBuf,
    sync::Mutex,
};

pub const VARIABLE: &str = "CIRCUITJS_SHELL_TEST_ANSWERS";

/// The native question of the close flow, as the record names it.
pub const CLOSE_QUESTION: &str = "closeQuestion";
/// The two file dialogs, as the record names them.
pub const CHOOSE_OPEN: &str = "chooseOpen";
pub const CHOOSE_SAVE: &str = "chooseSave";

pub struct TestAnswers {
    file: PathBuf,
    /// the lines taken so far
    taken: Mutex<usize>,
}

impl TestAnswers {
    pub fn from_environment() -> Option<TestAnswers> {
        std::env::var_os(VARIABLE).filter(|v| !v.is_empty()).map(|v| TestAnswers::of(PathBuf::from(v)))
    }

    pub fn of(file: PathBuf) -> TestAnswers {
        TestAnswers { file, taken: Mutex::new(0) }
    }

    pub fn file(&self) -> &PathBuf {
        &self.file
    }

    fn record(&self) -> PathBuf {
        let mut name = self.file.clone().into_os_string();
        name.push(".asked");
        PathBuf::from(name)
    }

    /// The answer of one dialog: the first line not taken yet, else `when_exhausted`. Empty
    /// lines are not answers.
    pub fn take(&self, dialog: &str, when_exhausted: &str) -> String {
        let mut taken = self.taken.lock().unwrap_or_else(|e| e.into_inner());
        let text = fs::read_to_string(&self.file).unwrap_or_default();
        let answer = match text.lines().map(str::trim_end).filter(|l| !l.is_empty()).nth(*taken) {
            Some(line) => {
                *taken += 1;
                line.to_string()
            }
            None => when_exhausted.to_string(),
        };
        // written under the lock: the record keeps the order the dialogs were answered in
        if let Ok(mut record) = OpenOptions::new().create(true).append(true).open(self.record()) {
            let _ = writeln!(record, "{dialog} {answer}");
        }
        answer
    }
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn each_dialog_takes_the_first_line_not_taken_yet() {
        let dir = std::env::temp_dir().join(format!("circuitjs1-core-test-{}-answers", std::process::id()));
        let _ = fs::remove_dir_all(&dir);
        fs::create_dir_all(&dir).unwrap();
        let file = dir.join("answers.txt");
        let answers = TestAnswers::of(file.clone());

        // no file yet: the answer of an exhausted list
        assert_eq!(answers.take(CLOSE_QUESTION, "wait"), "wait");
        fs::write(&file, "close\n\n/tmp/my circuit.txt\r\n").unwrap();
        assert_eq!(answers.take(CLOSE_QUESTION, "wait"), "close");
        assert_eq!(answers.take("chooseSave", "cancel"), "/tmp/my circuit.txt");
        assert_eq!(answers.take("chooseOpen", "cancel"), "cancel");
        // a test adds a line while the program runs
        fs::write(&file, "close\n\n/tmp/my circuit.txt\r\nwait\n").unwrap();
        assert_eq!(answers.take(CLOSE_QUESTION, "wait"), "wait");

        let record = fs::read_to_string(dir.join("answers.txt.asked")).unwrap();
        assert_eq!(
            record,
            "closeQuestion wait\ncloseQuestion close\nchooseSave /tmp/my circuit.txt\nchooseOpen cancel\ncloseQuestion wait\n"
        );
        let _ = fs::remove_dir_all(&dir);
    }
}
