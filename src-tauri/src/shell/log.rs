//! [SP_DSH_02_03] Log operations of the seam: the page's log files in the log directory.
//!
//! The directory itself — its place, its fallback, its owner rule — and the core's own log are
//! in `crate::logs`; here are the two operations of the page and the rule for a file name.

use std::{
    fs::{File, OpenOptions},
    io::{self, Write},
    path::{Path, PathBuf},
};

use serde_json::{json, Value};

use super::{files::io_error, ShellError};
use crate::logs::CORE_LOG;

/// [SP_DSH_01_09] `LOG_TEXT_MAX`: the longest text of one log operation, in characters as the
/// page counts them (UTF-16 units).
pub const LOG_TEXT_MAX: usize = 1_048_576;

/// [SP_DSH_03_02] "Log file names": 1 to 120 characters of letters, digits, `.`, `_` and `-`,
/// not starting with `.`; so no path separator and no way out of the log directory.
pub fn is_log_name(name: &str) -> bool {
    (1..=120).contains(&name.len())
        && !name.starts_with('.')
        && name.bytes().all(|b| b.is_ascii_alphanumeric() || matches!(b, b'.' | b'_' | b'-'))
}

/// The file of a log operation, or its refusal. `directory` is empty when none could be made.
fn file_of(directory: &str, file_name: &str, text: &str) -> Result<PathBuf, ShellError> {
    if !is_log_name(file_name) {
        return Err(ShellError::invalid("a log file name and a text are needed"));
    }
    if file_name == CORE_LOG || file_name.strip_prefix(CORE_LOG).is_some_and(|rest| rest.starts_with('.')) {
        return Err(ShellError::invalid(format!("{CORE_LOG} is the core's own log")));
    }
    // a text longer in bytes than in UTF-16 units is counted; a shorter one is within the limit
    if text.len() > LOG_TEXT_MAX && text.encode_utf16().count() > LOG_TEXT_MAX {
        return Err(ShellError::too_large(format!("the text is longer than {LOG_TEXT_MAX} characters")));
    }
    if directory.is_empty() {
        return Err(ShellError::io_error("ENOENT: there is no log directory"));
    }
    Ok(Path::new(directory).join(file_name))
}

/// Opens a log file to write, never through a link at its place: the rule the core's own log
/// keeps in the same directory.
fn open_log(file: &Path, options: &mut OpenOptions) -> io::Result<File> {
    #[cfg(unix)]
    {
        use std::os::unix::fs::OpenOptionsExt;
        options.custom_flags(libc::O_NOFOLLOW);
    }
    options.open(file)
}

/// `log.append`: adds the text to the end of the file, creating it.
pub fn append(directory: &str, file_name: &str, text: &str) -> Result<Value, ShellError> {
    let file = file_of(directory, file_name, text)?;
    open_log(&file, OpenOptions::new().create(true).append(true))
        .and_then(|mut f| f.write_all(text.as_bytes()))
        .map_err(|e| io_error(&e))?;
    Ok(json!({}))
}

/// `log.write`: replaces the file whole; the answer names it.
pub fn write(directory: &str, file_name: &str, text: &str) -> Result<Value, ShellError> {
    let file = file_of(directory, file_name, text)?;
    open_log(&file, OpenOptions::new().create(true).write(true).truncate(true))
        .and_then(|mut f| f.write_all(text.as_bytes()))
        .map_err(|e| io_error(&e))?;
    Ok(json!({ "path": file.to_string_lossy() }))
}

#[cfg(test)]
mod tests {
    use super::*;
    use std::fs;

    #[cfg(unix)]
    #[test]
    fn a_link_at_the_files_place_is_not_written_through() {
        let dir = scratch("link");
        let logs = dir.join("logs").to_string_lossy().into_owned();
        let outside = dir.join("outside.txt");
        fs::write(&outside, "kept").unwrap();
        std::os::unix::fs::symlink(&outside, dir.join("logs").join("page.log")).unwrap();
        assert_eq!(append(&logs, "page.log", "x").unwrap_err().code, "io_error");
        assert_eq!(write(&logs, "page.log", "x").unwrap_err().code, "io_error");
        assert_eq!(fs::read_to_string(&outside).unwrap(), "kept");
        fs::remove_dir_all(&dir).unwrap();
    }

    fn scratch(name: &str) -> PathBuf {
        let dir = std::env::temp_dir().join(format!("circuitjs-core-log-{}-{name}", std::process::id()));
        let _ = fs::remove_dir_all(&dir);
        fs::create_dir_all(dir.join("logs")).unwrap();
        dir
    }

    // SP_DSH_05_01 "log.append — bad name"
    #[test]
    fn a_bad_name_is_refused_and_no_file_is_made_outside_the_directory() {
        let dir = scratch("names");
        let logs = format!("{}/", dir.join("logs").display());
        for bad in ["../x.log", "", ".hidden", "a/b.log", "a\\b.log", "пошук.log", "a b.log", &"n".repeat(121)] {
            assert_eq!(append(&logs, bad, "t").unwrap_err().code, "invalid", "{bad:?}");
            assert_eq!(write(&logs, bad, "t").unwrap_err().code, "invalid", "{bad:?}");
        }
        for own in ["shell-core.log", "shell-core.log.1"] {
            assert_eq!(write(&logs, own, "t").unwrap_err().code, "invalid", "{own}");
        }
        assert!(is_log_name(&"n".repeat(120)));
        assert!(is_log_name("circuitjs1_2026-12-29_16-40-00.log"));
        assert_eq!(fs::read_dir(&dir).unwrap().count(), 1, "only the log directory is there");
        assert_eq!(fs::read_dir(dir.join("logs")).unwrap().count(), 0);
        fs::remove_dir_all(&dir).unwrap();
    }

    #[test]
    fn append_adds_and_write_replaces() {
        let dir = scratch("ops");
        let logs = format!("{}/", dir.join("logs").display());
        assert_eq!(append(&logs, "a.log", "one\n").unwrap(), json!({}));
        append(&logs, "a.log", "два\n").unwrap();
        assert_eq!(fs::read_to_string(dir.join("logs/a.log")).unwrap(), "one\nдва\n");
        let got = write(&logs, "a.log", "whole").unwrap();
        assert_eq!(got["path"], format!("{logs}a.log"));
        assert_eq!(fs::read_to_string(dir.join("logs/a.log")).unwrap(), "whole");
        fs::remove_dir_all(&dir).unwrap();
    }

    #[test]
    fn a_text_over_the_limit_and_a_missing_directory_are_refused() {
        let dir = scratch("limits");
        let logs = format!("{}/", dir.join("logs").display());
        // counted as the page counts: a two-byte letter is one character
        let within = "я".repeat(LOG_TEXT_MAX);
        assert!(append(&logs, "a.log", &within).is_ok());
        assert_eq!(append(&logs, "a.log", &format!("{within}x")).unwrap_err().code, "too_large");
        assert_eq!(write(&logs, "b.log", &"x".repeat(LOG_TEXT_MAX + 1)).unwrap_err().code, "too_large");
        assert!(!dir.join("logs/b.log").exists());
        let e = append("", "a.log", "t").unwrap_err();
        assert_eq!((e.code, e.message.as_str()), ("io_error", "ENOENT: there is no log directory"));
        fs::remove_dir_all(&dir).unwrap();
    }
}
