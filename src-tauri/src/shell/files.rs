//! [SP_DSH_02_02] File operations of the seam: stat, read with a limit, and a write that replaces
//! its target whole or not at all. They carry the behaviour of the provider `nwjs`
//! (`war/js/shell.js`), which carried that of the page's former file adapter.
//!
//! A path arrives from the page as text. The answers give paths as text too: a path that is not
//! Unicode — only reachable through a link, a page cannot name one — is given with replacement
//! characters, and a write that names it as its expected target is refused with `changed`.

use std::{
    fs::{self, File, OpenOptions},
    io::{self, Read, Write},
    path::{Component, Path, PathBuf},
    sync::atomic::{AtomicU64, Ordering},
    time::{SystemTime, UNIX_EPOCH},
};

use serde_json::{json, Value};

use super::ShellError;

/// [SP_DSH_01_09] `FILE_READ_MAX`: the largest `maxBytes` of `files.read`.
pub const FILE_READ_MAX: u64 = 10_485_760;

// ---------------------------------------------------------------------------- error names

/// The name of a system error number, as the message of an `io_error` starts with it
/// ([SP_DSH_01_02]); `E<number>` for a number this table does not hold.
#[cfg(unix)]
fn name_of(number: i32) -> String {
    const NAMES: [(i32, &str); 26] = [
        (libc::EPERM, "EPERM"),
        (libc::ENOENT, "ENOENT"),
        (libc::EINTR, "EINTR"),
        (libc::EIO, "EIO"),
        (libc::EAGAIN, "EAGAIN"),
        (libc::EACCES, "EACCES"),
        (libc::EBUSY, "EBUSY"),
        (libc::EEXIST, "EEXIST"),
        (libc::EXDEV, "EXDEV"),
        (libc::ENODEV, "ENODEV"),
        (libc::ENOTDIR, "ENOTDIR"),
        (libc::EISDIR, "EISDIR"),
        (libc::EINVAL, "EINVAL"),
        (libc::ENFILE, "ENFILE"),
        (libc::EMFILE, "EMFILE"),
        (libc::ETXTBSY, "ETXTBSY"),
        (libc::EFBIG, "EFBIG"),
        (libc::ENOSPC, "ENOSPC"),
        (libc::EROFS, "EROFS"),
        (libc::EMLINK, "EMLINK"),
        (libc::ENAMETOOLONG, "ENAMETOOLONG"),
        (libc::ENOTEMPTY, "ENOTEMPTY"),
        (libc::ELOOP, "ELOOP"),
        (libc::EDQUOT, "EDQUOT"),
        // of a listener ([SP_DSH_02_07]): the address is taken, or is not the machine's
        (libc::EADDRINUSE, "EADDRINUSE"),
        (libc::EADDRNOTAVAIL, "EADDRNOTAVAIL"),
    ];
    NAMES.iter().find(|(n, _)| *n == number).map(|(_, name)| name.to_string()).unwrap_or_else(|| format!("E{number}"))
}

#[cfg(not(unix))]
fn name_of(number: i32) -> String {
    format!("E{number}")
}

/// [SP_DSH_01_02] The message of an `io_error`: the name of the system's error, `: `, the
/// system's own text. An error that carries no number is named `EIO`.
pub fn system_text(error: &io::Error) -> String {
    let name = error.raw_os_error().map(name_of).unwrap_or_else(|| "EIO".to_string());
    format!("{name}: {error}")
}

pub fn io_error(error: &io::Error) -> ShellError {
    ShellError::io_error(system_text(error))
}

// ---------------------------------------------------------------------------- paths

/// [SP_DSH_03_02] "`path` is absolute; otherwise `invalid`". A text with a NUL character names
/// no file of the system.
fn absolute(path: &str) -> Result<PathBuf, ShellError> {
    if path.is_empty() || path.contains('\0') || !Path::new(path).is_absolute() {
        return Err(ShellError::invalid("the path is not absolute"));
    }
    Ok(normalised(Path::new(path)))
}

/// The path without `.`, `..` and repeated separators, links not followed: "the requested
/// path, normalised" of FileInfo ([SP_DSH_01_03]).
fn normalised(path: &Path) -> PathBuf {
    let mut out = PathBuf::new();
    for part in path.components() {
        match part {
            Component::CurDir => {}
            Component::ParentDir => {
                // the parent of the root is the root
                if matches!(out.components().next_back(), Some(Component::Normal(_))) {
                    out.pop();
                }
            }
            other => out.push(other.as_os_str()),
        }
    }
    out
}

fn text_of(path: &Path) -> String {
    path.to_string_lossy().into_owned()
}

/// An existing regular file: the requested path, the path with links resolved, the size.
struct Found {
    path: PathBuf,
    real: PathBuf,
    size: u64,
}

fn missing(error: &io::Error) -> bool {
    #[cfg(unix)]
    if error.raw_os_error() == Some(libc::ENOTDIR) {
        return true;
    }
    error.kind() == io::ErrorKind::NotFound
}

fn find(path: &Path) -> Result<Found, ShellError> {
    let looked = fs::canonicalize(path).and_then(|real| fs::metadata(&real).map(|found| (real, found)));
    let (real, found) = match looked {
        Ok(pair) => pair,
        Err(e) if missing(&e) => return Err(ShellError::not_found(system_text(&e))),
        Err(e) => return Err(io_error(&e)),
    };
    if !found.is_file() {
        return Err(ShellError::not_regular(format!("{} is not a regular file", path.display())));
    }
    Ok(Found { path: path.to_path_buf(), real, size: found.len() })
}

// ---------------------------------------------------------------------------- stat, read

/// `files.stat`: FileInfo of an existing regular file.
pub fn stat(path: &str) -> Result<Value, ShellError> {
    let found = find(&absolute(path)?)?;
    Ok(json!({ "path": text_of(&found.path), "realPath": text_of(&found.real), "size": found.size }))
}

/// The `maxBytes` of `files.read`: a whole number from 1 to `FILE_READ_MAX`.
pub fn max_bytes(value: Option<&Value>) -> Result<u64, ShellError> {
    let whole = value.and_then(|v| v.as_u64().or_else(|| v.as_f64().filter(|f| f.fract() == 0.0 && *f >= 0.0).map(|f| f as u64)));
    match whole {
        Some(n) if (1..=FILE_READ_MAX).contains(&n) => Ok(n),
        _ => Err(ShellError::invalid(format!("maxBytes is not a whole number from 1 to {FILE_READ_MAX}"))),
    }
}

/// `files.read`: FileContent — the text decoded as UTF-8 without a leading byte-order mark, an
/// invalid sequence as U+FFFD.
pub fn read(path: &str, max: u64) -> Result<Value, ShellError> {
    let found = find(&absolute(path)?)?;
    let too_large = || ShellError::too_large(format!("the file is larger than {max} bytes"));
    if found.size > max {
        return Err(too_large());
    }
    // one byte past the limit shows a file that grew since it was looked at
    let mut bytes = Vec::new();
    let file = open_to_read(&found.real).map_err(|e| io_error(&e))?;
    // what was opened is looked at, not the path again: the path may name another thing by now
    let opened = file.metadata().map_err(|e| io_error(&e))?;
    if !opened.is_file() {
        return Err(ShellError::not_regular(format!("{} is not a regular file", found.path.display())));
    }
    file.take(max + 1).read_to_end(&mut bytes).map_err(|e| io_error(&e))?;
    if bytes.len() as u64 > max {
        return Err(too_large());
    }
    let text = String::from_utf8_lossy(&bytes);
    let text = text.strip_prefix('\u{FEFF}').unwrap_or(&text);
    Ok(json!({ "path": text_of(&found.path), "realPath": text_of(&found.real), "size": bytes.len(), "text": text }))
}

/// Opens a file to read without waiting: a path that came to name a pipe since it was looked at
/// must not hold the thread.
#[cfg(unix)]
fn open_to_read(path: &Path) -> io::Result<File> {
    use std::os::unix::fs::OpenOptionsExt;
    OpenOptions::new().read(true).custom_flags(libc::O_NONBLOCK).open(path)
}

#[cfg(not(unix))]
fn open_to_read(path: &Path) -> io::Result<File> {
    File::open(path)
}

// ---------------------------------------------------------------------------- write

static WRITES: AtomicU64 = AtomicU64::new(0);

/// The part of a staging name that differs per call: the time, this process, a count.
fn staging_part() -> String {
    let now = SystemTime::now().duration_since(UNIX_EPOCH).map(|d| d.as_nanos()).unwrap_or(0);
    format!("{now:x}-{:x}-{:x}", std::process::id(), WRITES.fetch_add(1, Ordering::Relaxed))
}

/// `files.write` ([SP_DSH_02_02], critical): the target is replaced whole or not at all.
pub fn write(path: &str, text: &str, expected_real_path: Option<&str>) -> Result<Value, ShellError> {
    write_with(path, text, expected_real_path, &staging_part)
}

/// As [`write`], with the source of the staging name's differing part given: a test names a
/// staging file that already exists.
fn write_with(path: &str, text: &str, expected_real_path: Option<&str>, part: &dyn Fn() -> String) -> Result<Value, ShellError> {
    let requested = absolute(path).map_err(|_| ShellError::invalid("a path that is absolute and a text are needed"))?;
    // the target: the path with links resolved when it exists, else the path
    let (target, existing) = match find(&requested) {
        Ok(found) => (found.real, true),
        Err(e) if e.code == "not_found" => {
            // a link whose target is missing is found by a look that does not follow it
            if fs::symlink_metadata(&requested).map(|m| m.file_type().is_symlink()).unwrap_or(false) {
                return Err(ShellError::io_error("ENOENT: the symbolic link points to a missing file"));
            }
            (requested.clone(), false)
        }
        Err(e) => return Err(e),
    };
    // a real path that is not Unicode has no exact text: the lossy text of two such paths may be
    // equal, so no expected text can name the target and the write is refused
    if existing && target.to_str().is_none() {
        return Err(ShellError::changed("the target's real path is not Unicode text, so it cannot be checked"));
    }
    // the target must still be the one the caller checked
    let now_real = existing.then(|| text_of(&target));
    if now_real.as_deref() != expected_real_path {
        return Err(ShellError::changed(format!(
            "the target changed after it was checked ({} -> {})",
            expected_real_path.unwrap_or("no file"),
            now_real.as_deref().unwrap_or("no file")
        )));
    }
    let (Some(directory), Some(name)) = (target.parent(), target.file_name()) else {
        return Err(ShellError::invalid("the path names no file"));
    };
    let mut staging_name = std::ffi::OsString::from(".");
    staging_name.push(name);
    staging_name.push(format!(".{}.tmp", part()));
    let staging = directory.join(staging_name);
    let bits = existing.then(|| permission_bits(&target)).flatten();

    // exclusive: a file of that name which exists is not this call's and is left in place
    let mut file = match create_exclusively(&staging, bits) {
        Ok(file) => file,
        Err(e) if missing(&e) => {
            return Err(ShellError::io_error(format!("ENOENT: the directory {} does not exist", directory.display())));
        }
        Err(e) => return Err(io_error(&e)),
    };
    let written = file.write_all(text.as_bytes()).and_then(|()| file.sync_all());
    drop(file);
    // the staging file this call created is removed on any failure, nothing else
    if let Err(e) = written.and_then(|()| fs::rename(&staging, &target)) {
        let _ = fs::remove_file(&staging);
        return Err(io_error(&e));
    }
    Ok(json!({ "path": text_of(&requested), "realPath": text_of(&target), "size": text.len() }))
}

#[cfg(unix)]
fn permission_bits(target: &Path) -> Option<u32> {
    use std::os::unix::fs::PermissionsExt;
    fs::metadata(target).ok().map(|m| m.permissions().mode() & 0o7777)
}

#[cfg(not(unix))]
fn permission_bits(_target: &Path) -> Option<u32> {
    None
}

/// The staging file: created exclusively, with the permission bits of the existing target, for
/// the user only when there is none.
#[cfg(unix)]
fn create_exclusively(staging: &Path, bits: Option<u32>) -> io::Result<File> {
    use std::os::unix::fs::{OpenOptionsExt, PermissionsExt};
    let file = OpenOptions::new().write(true).create_new(true).mode(bits.unwrap_or(0o600)).open(staging)?;
    if let Some(bits) = bits {
        // the mode of a create passes through the process mask; the target's bits are set exactly
        if let Err(e) = file.set_permissions(fs::Permissions::from_mode(bits)) {
            // A file system that keeps no permission bits (a network or removable place) refuses
            // the set, or has given the file the bits it gives every file: the write goes on.
            // Any other failure refuses it: the replaced file would get bits its target had not.
            let has = file.metadata().map(|m| m.permissions().mode() & 0o7777).ok();
            let no_bits_here = matches!(e.raw_os_error(), Some(libc::ENOTSUP) | Some(libc::ENOSYS) | Some(libc::EPERM));
            if has != Some(bits) && !no_bits_here {
                drop(file);
                let _ = fs::remove_file(staging);
                return Err(e);
            }
        }
    }
    Ok(file)
}

#[cfg(not(unix))]
fn create_exclusively(staging: &Path, _bits: Option<u32>) -> io::Result<File> {
    OpenOptions::new().write(true).create_new(true).open(staging)
}

// ---------------------------------------------------------------------------- the two dialogs

/// The file name a save dialog starts with: the last component of what the page suggests.
pub fn suggested_name(suggested: &str) -> String {
    let clean: String = suggested.chars().filter(|c| !c.is_control()).collect();
    clean.rsplit(['/', '\\']).next().unwrap_or("").trim().chars().take(255).collect()
}

/// PathChoice of a dialog's answer ([SP_DSH_01_03]): the path, or null for a cancel.
pub fn choice(path: Option<String>) -> Value {
    json!({ "path": path })
}

#[cfg(all(test, unix))]
mod tests {
    use super::*;
    use std::os::unix::fs::{symlink, PermissionsExt};

    fn scratch(name: &str) -> PathBuf {
        let dir = std::env::temp_dir().join(format!("circuitjs-core-files-{}-{name}", std::process::id()));
        let _ = fs::remove_dir_all(&dir);
        fs::create_dir_all(&dir).unwrap();
        // a link in the temporary directory's own path must not differ from the real paths below
        fs::canonicalize(&dir).unwrap()
    }

    fn s(path: &Path) -> &str {
        path.to_str().unwrap()
    }

    fn names(dir: &Path) -> Vec<String> {
        let mut names: Vec<String> = fs::read_dir(dir).unwrap().map(|e| e.unwrap().file_name().to_string_lossy().into_owned()).collect();
        names.sort();
        names
    }

    fn mode(path: &Path) -> u32 {
        fs::metadata(path).unwrap().permissions().mode() & 0o7777
    }

    #[test]
    fn a_path_is_normalised_and_must_be_absolute() {
        assert_eq!(normalised(Path::new("/a/./b/../c//d/")), PathBuf::from("/a/c/d"));
        assert_eq!(normalised(Path::new("/../a")), PathBuf::from("/a"));
        for bad in ["", "a.txt", "./a.txt", "/a\0b"] {
            assert_eq!(stat(bad).unwrap_err().code, "invalid", "{bad:?}");
            assert_eq!(read(bad, 10).unwrap_err().code, "invalid", "{bad:?}");
            assert_eq!(write(bad, "x", None).unwrap_err().code, "invalid", "{bad:?}");
        }
    }

    // SP_DSH_05_01 "files.read — existing circuit" and "missing, directory, too large"
    #[test]
    fn read_gives_the_text_and_refuses_what_is_no_readable_file() {
        let dir = scratch("read");
        let file = dir.join("c.txt");
        fs::write(&file, "\u{FEFF}$ 1 0.000005\nr 1 2 3 4 0 1000\n").unwrap();
        symlink(&file, dir.join("link.txt")).unwrap();
        let got = read(s(&dir.join("sub/../link.txt")), 2_000_000).unwrap();
        assert_eq!(got["text"], "$ 1 0.000005\nr 1 2 3 4 0 1000\n");
        assert_eq!(got["path"], s(&dir.join("link.txt")));
        assert_eq!(got["realPath"], s(&file));
        assert_eq!(got["size"], 33);
        assert_eq!(stat(s(&file)).unwrap(), json!({ "path": s(&file), "realPath": s(&file), "size": 33 }));

        fs::write(dir.join("bad.txt"), [b'a', 0xFF, b'b']).unwrap();
        assert_eq!(read(s(&dir.join("bad.txt")), 10).unwrap()["text"], "a\u{FFFD}b");

        assert_eq!(read(s(&dir.join("none.txt")), 10).unwrap_err().code, "not_found");
        assert_eq!(read(s(&file.join("under-a-file")), 10).unwrap_err().code, "not_found");
        assert_eq!(read(s(&dir), 10).unwrap_err().code, "not_regular");
        assert_eq!(stat(s(&dir)).unwrap_err().code, "not_regular");
        assert_eq!(read(s(&file), 32).unwrap_err().code, "too_large");
        assert_eq!(read(s(&file), 33).unwrap()["size"], 33);
        symlink(dir.join("gone"), dir.join("dangling")).unwrap();
        assert_eq!(stat(s(&dir.join("dangling"))).unwrap_err().code, "not_found");
        fs::remove_dir_all(&dir).unwrap();
    }

    #[test]
    fn max_bytes_is_a_whole_number_within_the_limit() {
        assert_eq!(max_bytes(Some(&json!(2_000_000))).unwrap(), 2_000_000);
        assert_eq!(max_bytes(Some(&json!(2_000_000.0))).unwrap(), 2_000_000);
        assert_eq!(max_bytes(Some(&json!(FILE_READ_MAX))).unwrap(), FILE_READ_MAX);
        for bad in [json!(0), json!(-1), json!(1.5), json!(FILE_READ_MAX + 1), json!("10"), Value::Null] {
            assert_eq!(max_bytes(Some(&bad)).unwrap_err().code, "invalid", "{bad}");
        }
        assert_eq!(max_bytes(None).unwrap_err().code, "invalid");
    }

    // SP_DSH_05_01 "files.write — new file, existing file"
    #[test]
    fn write_makes_a_new_file_and_replaces_an_existing_one_with_its_bits() {
        let dir = scratch("write");
        let new = dir.join("new.txt");
        let got = write(s(&new), "перший", None).unwrap();
        assert_eq!(got, json!({ "path": s(&new), "realPath": s(&new), "size": 12 }));
        assert_eq!(fs::read_to_string(&new).unwrap(), "перший");
        assert_eq!(mode(&new), 0o600, "a new file is for the user only");

        fs::set_permissions(&new, fs::Permissions::from_mode(0o644)).unwrap();
        write(s(&new), "second", Some(s(&new))).unwrap();
        assert_eq!(fs::read_to_string(&new).unwrap(), "second");
        assert_eq!(mode(&new), 0o644, "an existing file keeps its permission bits");

        // a link keeps pointing at the replaced file
        let link = dir.join("link.txt");
        symlink(&new, &link).unwrap();
        let got = write(s(&link), "third", Some(s(&new))).unwrap();
        assert_eq!(got["realPath"], s(&new));
        assert!(fs::symlink_metadata(&link).unwrap().file_type().is_symlink());
        assert_eq!(fs::read_to_string(&new).unwrap(), "third");
        assert_eq!(names(&dir), ["link.txt", "new.txt"], "no staging file stays");

        // a write never creates a parent directory
        let e = write(s(&dir.join("no-dir/x.txt")), "x", None).unwrap_err();
        assert_eq!(e.code, "io_error");
        assert!(e.message.starts_with("ENOENT"), "{}", e.message);
        fs::remove_dir_all(&dir).unwrap();
    }

    // SP_DSH_05_01 "files.write — changed target"; SP_DSH_05_02 "a refused operation changes nothing"
    #[test]
    fn a_target_that_resolves_differently_is_refused_and_nothing_changes() {
        let dir = scratch("changed");
        let (target, other) = (dir.join("a.txt"), dir.join("b.txt"));
        fs::write(&target, "A").unwrap();
        fs::write(&other, "B").unwrap();
        let checked = stat(s(&target)).unwrap()["realPath"].as_str().unwrap().to_string();
        // the target is replaced by a link after the check
        fs::remove_file(&target).unwrap();
        symlink(&other, &target).unwrap();
        assert_eq!(write(s(&target), "new", Some(&checked)).unwrap_err().code, "changed");
        assert_eq!(fs::read_to_string(&other).unwrap(), "B");
        assert_eq!(names(&dir), ["a.txt", "b.txt"]);

        // a file appeared where none was checked, and one checked is gone
        assert_eq!(write(s(&other), "new", None).unwrap_err().code, "changed");
        assert_eq!(write(s(&dir.join("gone.txt")), "new", Some(s(&dir.join("gone.txt")))).unwrap_err().code, "changed");
        // not a regular file
        fs::create_dir(dir.join("d")).unwrap();
        assert_eq!(write(s(&dir.join("d")), "new", None).unwrap_err().code, "not_regular");
        // a link to a missing file is not written through
        symlink(dir.join("missing"), dir.join("dangling")).unwrap();
        let e = write(s(&dir.join("dangling")), "new", None).unwrap_err();
        assert_eq!((e.code, e.message.starts_with("ENOENT")), ("io_error", true));
        assert_eq!(fs::read_to_string(&other).unwrap(), "B");
        assert_eq!(names(&dir), ["a.txt", "b.txt", "d", "dangling"]);
        fs::remove_dir_all(&dir).unwrap();
    }

    #[test]
    fn a_target_whose_real_path_is_not_unicode_is_refused() {
        use std::{ffi::OsStr, os::unix::ffi::OsStrExt};
        let dir = scratch("notunicode");
        let real = dir.join(OsStr::from_bytes(b"\xff.txt"));
        if fs::write(&real, "old").is_err() {
            // a file system that takes Unicode names only: the case cannot be made
            return;
        }
        let link = dir.join("link.txt");
        symlink(&real, &link).unwrap();
        // the page can only give back the lossy text the stat answered
        let told = stat(s(&link)).unwrap();
        let refused = write(s(&link), "new", told["realPath"].as_str()).unwrap_err();
        assert_eq!(refused.code, "changed");
        assert_eq!(fs::read(&real).unwrap(), b"old");
        assert_eq!(fs::read_dir(&dir).unwrap().count(), 2);
    }

    // SP_DSH_05_01 "files.write — the staging name exists"
    #[test]
    fn a_staging_name_that_exists_is_not_this_calls() {
        let dir = scratch("staging");
        let target = dir.join("e.txt");
        fs::write(&target, "kept").unwrap();
        let staging = dir.join(".e.txt.rs0.tmp");
        fs::write(&staging, "another call's").unwrap();
        let e = write_with(s(&target), "new", Some(s(&target)), &|| "rs0".to_string()).unwrap_err();
        assert_eq!(e.code, "io_error");
        assert!(e.message.starts_with("EEXIST: "), "{}", e.message);
        assert_eq!(fs::read_to_string(&staging).unwrap(), "another call's");
        assert_eq!(fs::read_to_string(&target).unwrap(), "kept");
        assert_ne!(staging_part(), staging_part());
        fs::remove_dir_all(&dir).unwrap();
    }

    // SP_DSH_05_01 "files.write — a directory that refuses"
    #[test]
    fn a_directory_that_refuses_gives_eacces_and_no_staging_file() {
        // the user root is refused nothing: the case cannot be made
        // SAFETY: geteuid has no arguments and cannot fail
        if unsafe { libc::geteuid() } == 0 {
            return;
        }
        let dir = scratch("refuses");
        let target = dir.join("f.txt");
        fs::write(&target, "kept").unwrap();
        fs::set_permissions(&dir, fs::Permissions::from_mode(0o500)).unwrap();
        let e = write(s(&target), "new", Some(s(&target))).unwrap_err();
        let e2 = write(s(&dir.join("g.txt")), "new", None).unwrap_err();
        fs::set_permissions(&dir, fs::Permissions::from_mode(0o700)).unwrap();
        assert_eq!(e.code, "io_error");
        assert!(e.message.starts_with("EACCES: "), "{}", e.message);
        assert!(e2.message.starts_with("EACCES: "), "{}", e2.message);
        assert_eq!(fs::read_to_string(&target).unwrap(), "kept");
        assert_eq!(names(&dir), ["f.txt"]);
        fs::remove_dir_all(&dir).unwrap();
    }

    #[test]
    fn an_error_is_named_by_the_system() {
        assert_eq!(name_of(libc::EROFS), "EROFS");
        assert_eq!(name_of(9999), "E9999");
        assert_eq!(system_text(&io::Error::other("odd")), "EIO: odd");
        assert!(system_text(&io::Error::from_raw_os_error(libc::ENOSPC)).starts_with("ENOSPC: "));
    }

    #[test]
    fn a_suggested_name_is_one_file_name() {
        assert_eq!(suggested_name("circuit.txt"), "circuit.txt");
        assert_eq!(suggested_name("/home/u/схема.json"), "схема.json");
        assert_eq!(suggested_name("a\\b\\c.txt\n"), "c.txt");
        assert_eq!(suggested_name(""), "");
        assert_eq!(choice(None), json!({ "path": null }));
    }
}
