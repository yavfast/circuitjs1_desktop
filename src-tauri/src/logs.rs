//! The log directory of the program ([SP_DSH_02_03]) and the core's own log.
//!
//! The page's log files go to the directory through the log operations; the core writes its own
//! lines to the error output and to one file of the same directory.

use std::{
    fs::{self, File, OpenOptions},
    io::Write,
    path::{Path, PathBuf},
    sync::Mutex,
    time::{SystemTime, UNIX_EPOCH},
};

pub const CORE_LOG: &str = "shell-core.log";
/// a core log over this size starts anew; the earlier one is kept beside it
const CORE_LOG_MAX: u64 = 1_048_576;

static FILE: Mutex<Option<File>> = Mutex::new(None);

/// [SP_DSH_02_03] The log directory: `<system temporary directory>/circuit/logs/`, else `logs/`
/// in the state directory of the core. It is made for the user only; a `circuit` or `logs` that
/// exists and belongs to another user is not used.
pub fn make_directory(temporary: &Path, state_directory: &Path) -> Option<PathBuf> {
    let circuit = temporary.join("circuit");
    let primary = circuit.join("logs");
    if own_directory(&circuit) && own_directory(&primary) {
        return Some(primary);
    }
    let fallback = state_directory.join("logs");
    if fs::create_dir_all(state_directory).is_ok() && own_directory(&fallback) {
        return Some(fallback);
    }
    None
}

/// Makes the directory when it is absent; true when it is a directory of this user, open to
/// this user only. A link in its place is not followed: another user could have put it there.
#[cfg(unix)]
fn own_directory(directory: &Path) -> bool {
    use std::os::unix::fs::{DirBuilderExt, MetadataExt, PermissionsExt};
    if fs::symlink_metadata(directory).is_err() && fs::DirBuilder::new().mode(0o700).create(directory).is_err() {
        // made by another start meanwhile is fine; anything else shows below
    }
    let Ok(found) = fs::symlink_metadata(directory) else {
        return false;
    };
    // SAFETY: geteuid has no arguments and cannot fail
    let user = unsafe { libc::geteuid() };
    if !found.is_dir() || found.uid() != user {
        return false;
    }
    found.mode() & 0o777 == 0o700 || fs::set_permissions(directory, fs::Permissions::from_mode(0o700)).is_ok()
}

#[cfg(not(unix))]
fn own_directory(directory: &Path) -> bool {
    fs::create_dir_all(directory).is_ok()
}

/// The directory as AppInfo reports it: with a trailing separator.
pub fn directory_text(directory: &Path) -> String {
    let mut text = directory.to_string_lossy().into_owned();
    if !text.ends_with(std::path::MAIN_SEPARATOR) {
        text.push(std::path::MAIN_SEPARATOR);
    }
    text
}

/// Opens the core's own log file in the log directory. Without it the lines still go to the
/// error output.
pub fn open(directory: &Path) {
    let path = directory.join(CORE_LOG);
    if fs::metadata(&path).map(|m| m.len() > CORE_LOG_MAX).unwrap_or(false) {
        let _ = fs::rename(&path, directory.join(format!("{CORE_LOG}.1")));
    }
    let mut options = OpenOptions::new();
    options.create(true).append(true);
    #[cfg(unix)]
    {
        // a link left in the file's place is not followed
        use std::os::unix::fs::OpenOptionsExt;
        options.custom_flags(libc::O_NOFOLLOW);
    }
    match options.open(&path) {
        Ok(file) => *FILE.lock().unwrap_or_else(|e| e.into_inner()) = Some(file),
        Err(e) => warn(&format!("the core's log file {} was not opened: {e}", path.display())),
    }
}

pub fn info(text: &str) {
    line("INFO", text);
}

pub fn warn(text: &str) {
    line("WARN", text);
}

fn line(level: &str, text: &str) {
    let line = format!("{} {level} [{}] {text}\n", utc_now(), std::process::id());
    eprint!("{line}");
    if let Some(file) = FILE.lock().unwrap_or_else(|e| e.into_inner()).as_mut() {
        let _ = file.write_all(line.as_bytes());
    }
}

fn utc_now() -> String {
    let now = SystemTime::now().duration_since(UNIX_EPOCH).unwrap_or_default();
    utc_text(now.as_secs(), now.subsec_millis())
}

/// ISO-8601 UTC time of seconds since 1970 (the civil-from-days rule of the Gregorian calendar).
pub fn utc_text(seconds: u64, millis: u32) -> String {
    let days = (seconds / 86_400) as i64;
    let of_day = seconds % 86_400;
    let z = days + 719_468;
    let era = z.div_euclid(146_097);
    let day_of_era = z.rem_euclid(146_097);
    let year_of_era = (day_of_era - day_of_era / 1_460 + day_of_era / 36_524 - day_of_era / 146_096) / 365;
    let day_of_year = day_of_era - (365 * year_of_era + year_of_era / 4 - year_of_era / 100);
    let month_index = (5 * day_of_year + 2) / 153;
    let day = day_of_year - (153 * month_index + 2) / 5 + 1;
    let month = if month_index < 10 { month_index + 3 } else { month_index - 9 };
    let year = year_of_era + era * 400 + if month <= 2 { 1 } else { 0 };
    format!(
        "{year:04}-{month:02}-{day:02}T{:02}:{:02}:{:02}.{millis:03}Z",
        of_day / 3_600,
        of_day % 3_600 / 60,
        of_day % 60
    )
}

#[cfg(test)]
mod tests {
    use super::*;

    fn scratch(name: &str) -> PathBuf {
        let dir = std::env::temp_dir().join(format!("circuitjs1-core-test-{}-{name}", std::process::id()));
        let _ = fs::remove_dir_all(&dir);
        fs::create_dir_all(&dir).unwrap();
        dir
    }

    #[test]
    fn the_time_of_a_log_line_is_utc() {
        assert_eq!(utc_text(0, 0), "1970-01-01T00:00:00.000Z");
        assert_eq!(utc_text(951_782_400, 7), "2000-02-29T00:00:00.007Z");
        assert_eq!(utc_text(1_798_548_245, 120), "2026-12-29T12:44:05.120Z");
    }

    #[cfg(unix)]
    #[test]
    fn the_log_directory_is_made_for_the_user_only() {
        use std::os::unix::fs::PermissionsExt;
        let base = scratch("made");
        let dir = make_directory(&base.join("tmp"), &base.join("state"));
        // the temporary directory itself does not exist: the fallback serves
        assert_eq!(dir, Some(base.join("state").join("logs")));
        fs::create_dir_all(base.join("tmp")).unwrap();
        let dir = make_directory(&base.join("tmp"), &base.join("state")).unwrap();
        assert_eq!(dir, base.join("tmp").join("circuit").join("logs"));
        for made in [base.join("tmp").join("circuit"), dir.clone()] {
            assert_eq!(fs::metadata(&made).unwrap().permissions().mode() & 0o777, 0o700, "{}", made.display());
        }
        assert!(directory_text(&dir).ends_with("/circuit/logs/"));
        let _ = fs::remove_dir_all(&base);
    }

    #[cfg(unix)]
    #[test]
    fn a_place_that_is_not_a_directory_of_the_user_is_not_used() {
        let base = scratch("refused");
        let tmp = base.join("tmp");
        fs::create_dir_all(&tmp).unwrap();
        // a file where `circuit` should be
        fs::write(tmp.join("circuit"), b"").unwrap();
        assert_eq!(make_directory(&tmp, &base.join("state")), Some(base.join("state").join("logs")));
        // a link where `logs` should be, to a directory that is the user's own
        fs::remove_file(tmp.join("circuit")).unwrap();
        fs::create_dir_all(tmp.join("circuit")).unwrap();
        fs::create_dir_all(base.join("elsewhere")).unwrap();
        std::os::unix::fs::symlink(base.join("elsewhere"), tmp.join("circuit").join("logs")).unwrap();
        assert_eq!(make_directory(&tmp, &base.join("state")), Some(base.join("state").join("logs")));
        let _ = fs::remove_dir_all(&base);
    }
}
