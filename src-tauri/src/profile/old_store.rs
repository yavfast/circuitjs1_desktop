//! [SP_DSH_02_08] `readOldProfile`: the page store of the NW.js application, read through a
//! copy. The old profile itself is never opened, locked, changed or removed ([SP_DSH_03_05]).

use std::{
    fs, io,
    path::{Path, PathBuf},
};

use rusty_leveldb::{LdbIterator, Options, DB};

/// the folder of the old profile inside the config home
pub const OLD_PROFILE: &str = "CircuitSimulator";
/// `OLD_STORE` inside the old profile
const OLD_STORE: [&str; 3] = ["Default", "Local Storage", "leveldb"];
/// the address the NW.js application loads its page from
pub const OLD_ORIGIN: &str = "chrome-extension://pgijdldanopkibmbacmkoonnhnemghoi";
/// the largest old store that is read: the size of its directory
pub const MOVE_STORE_MAX: u64 = 64 * 1024 * 1024;
/// the scratch directory of the copy, inside the state directory of the core
const SCRATCH: &str = "old-store-copy";

/// What a read gave: the items of the old page, and the keys that did not decode.
#[derive(Debug, Default, PartialEq, Eq)]
pub struct Read {
    pub items: Vec<(String, String)>,
    pub skipped: Vec<String>,
}

#[derive(Debug, PartialEq, Eq)]
pub enum Outcome {
    /// there is no old store
    Absent,
    Read(Read),
    /// the reason of a failed try
    Failed(String),
}

pub fn old_folder(config_home: &Path) -> PathBuf {
    config_home.join(OLD_PROFILE)
}

pub fn store_of(config_home: &Path) -> PathBuf {
    OLD_STORE.iter().fold(old_folder(config_home), |path, part| path.join(part))
}

/// Removes the scratch copy; a run that ended in the middle of a read left one.
pub fn remove_scratch(state_directory: &Path) {
    let scratch = state_directory.join(SCRATCH);
    if let Err(e) = fs::remove_dir_all(&scratch) {
        if e.kind() != io::ErrorKind::NotFound {
            crate::logs::warn(&format!("the scratch copy of the old store was not removed: {e}"));
        }
    }
}

/// A stored string of the old store: a prefix byte tells its form.
fn decode(bytes: &[u8]) -> Option<String> {
    match bytes.split_first() {
        None => Some(String::new()),
        Some((0, rest)) => {
            if rest.len() % 2 != 0 {
                return None;
            }
            let units: Vec<u16> = rest.chunks_exact(2).map(|pair| u16::from_le_bytes([pair[0], pair[1]])).collect();
            String::from_utf16(&units).ok()
        }
        Some((1, rest)) => Some(rest.iter().map(|&byte| char::from(byte)).collect()),
        Some(_) => None,
    }
}

/// The stored key of an entry of the application's page: `_` + origin + NUL + key. Entries
/// of other origins and the store's own bookkeeping give none.
fn page_key(entry_key: &[u8]) -> Option<&[u8]> {
    let rest = entry_key.strip_prefix(b"_")?.strip_prefix(OLD_ORIGIN.as_bytes())?;
    rest.strip_prefix(&[0u8])
}

/// Copies the files of the store into `scratch`, a new directory of the user only.
fn copy(store: &Path, scratch: &Path) -> Result<(), String> {
    let entries = fs::read_dir(store).map_err(|e| format!("the old store could not be listed: {e}"))?;
    let mut files = Vec::new();
    let mut size = 0u64;
    for entry in entries {
        let entry = entry.map_err(|e| format!("the old store could not be listed: {e}"))?;
        // a link is not followed: the store holds plain files only
        let data = fs::symlink_metadata(entry.path()).map_err(|e| format!("a file of the old store could not be examined: {e}"))?;
        if data.is_file() {
            size = size.saturating_add(data.len());
            files.push(entry.path());
        }
    }
    if size > MOVE_STORE_MAX {
        return Err(format!("the old store is too large ({size} bytes; at most {MOVE_STORE_MAX} are read)"));
    }
    let mut builder = fs::DirBuilder::new();
    #[cfg(unix)]
    {
        use std::os::unix::fs::DirBuilderExt;
        builder.mode(0o700);
    }
    builder.create(scratch).map_err(|e| format!("the scratch copy of the old store could not be made: {e}"))?;
    for file in files {
        let Some(name) = file.file_name() else { continue };
        fs::copy(&file, scratch.join(name)).map_err(|e| format!("a file of the old store could not be copied: {e}"))?;
    }
    Ok(())
}

/// Reads the copy. The library writes into the directory it opens, which is why the old
/// store itself is never given to it.
fn read_copy(scratch: &Path) -> Result<Read, String> {
    let mut options = Options::default();
    options.create_if_missing = false;
    let mut db = DB::open(scratch, options).map_err(|e| format!("the copy of the old store could not be opened: {e}"))?;
    let mut entries = db.new_iter().map_err(|e| format!("the copy of the old store could not be read: {e}"))?;
    let mut read = Read::default();
    let mut position = 0usize;
    while let Some((entry_key, entry_value)) = entries.next() {
        let entry_key: &[u8] = entry_key.as_ref();
        let Some(stored_key) = page_key(entry_key) else { continue };
        position += 1;
        match (decode(stored_key), decode(entry_value.as_ref())) {
            (Some(key), Some(value)) => read.items.push((key, value)),
            (Some(key), None) => read.skipped.push(key),
            (None, _) => read.skipped.push(format!("entry {position}")),
        }
    }
    Ok(read)
}

/// One try of the read: a copy of the store inside the state directory of the core, the read
/// of the copy, and the copy removed whatever the end.
pub fn read(store: &Path, state_directory: &Path) -> Outcome {
    match fs::symlink_metadata(store) {
        Err(e) if e.kind() == io::ErrorKind::NotFound => return Outcome::Absent,
        Err(e) => return Outcome::Failed(format!("the old store could not be examined: {e}")),
        Ok(data) if !data.is_dir() => return Outcome::Failed("the old store is not a directory".to_string()),
        Ok(_) => {}
    }
    if let Err(e) = fs::create_dir_all(state_directory) {
        return Outcome::Failed(format!("the state directory of the core could not be made: {e}"));
    }
    remove_scratch(state_directory);
    let scratch = state_directory.join(SCRATCH);
    let outcome = match copy(store, &scratch) {
        Err(reason) => Outcome::Failed(reason),
        Ok(()) => {
            // [RULE_ERR_007] the store is outside input: a panic of the reader on a damaged
            // file ends this try, not the program
            let directory = scratch.clone();
            match std::thread::spawn(move || read_copy(&directory)).join() {
                Ok(Ok(read)) => Outcome::Read(read),
                Ok(Err(reason)) => Outcome::Failed(reason),
                Err(_) => Outcome::Failed("the copy of the old store could not be read: its reader stopped".to_string()),
            }
        }
    };
    remove_scratch(state_directory);
    outcome
}

#[cfg(test)]
mod tests {
    use super::*;
    use crate::profile::state::tests::Scratch;
    use rusty_leveldb::WriteBatch;
    use std::collections::BTreeMap;

    fn utf16(text: &str) -> Vec<u8> {
        let mut bytes = vec![0u8];
        for unit in text.encode_utf16() {
            bytes.extend_from_slice(&unit.to_le_bytes());
        }
        bytes
    }

    fn latin1(text: &str) -> Vec<u8> {
        let mut bytes = vec![1u8];
        bytes.extend(text.chars().map(|c| c as u8));
        bytes
    }

    fn entry(origin: &str, stored_key: &[u8]) -> Vec<u8> {
        let mut key = format!("_{origin}").into_bytes();
        key.push(0);
        key.extend_from_slice(stored_key);
        key
    }

    /// Writes a store with the library the reader uses.
    fn write_store(directory: &Path, entries: &[(Vec<u8>, Vec<u8>)]) {
        let mut options = Options::default();
        options.create_if_missing = true;
        let mut db = DB::open(directory, options).unwrap();
        let mut batch = WriteBatch::default();
        for (key, value) in entries {
            batch.put(key, value);
        }
        db.write(batch, true).unwrap();
        db.close().unwrap();
    }

    /// The names, sizes and contents of a directory's files.
    fn digest(directory: &Path) -> BTreeMap<String, Vec<u8>> {
        fs::read_dir(directory)
            .unwrap()
            .map(|e| e.unwrap())
            .map(|e| (e.file_name().to_string_lossy().into_owned(), fs::read(e.path()).unwrap()))
            .collect()
    }

    #[test]
    fn a_stored_string_decodes_by_its_prefix_byte() {
        assert_eq!(decode(&[]), Some(String::new()));
        assert_eq!(decode(&latin1("caf\u{e9} \u{b5}F")), Some("caf\u{e9} \u{b5}F".to_string()));
        assert_eq!(decode(&utf16("опір ⚡ 🔌")), Some("опір ⚡ 🔌".to_string()));
        assert_eq!(decode(&[0]), Some(String::new()));
        assert_eq!(decode(&[0, 0x41]), None, "half a unit");
        assert_eq!(decode(&[0, 0x00, 0xd8]), None, "a lone surrogate");
        assert_eq!(decode(&[2, 0x41]), None, "an unknown prefix");
    }

    #[test]
    fn only_entries_of_the_applications_page_are_read() {
        let scratch = Scratch::new("old-store-origins");
        let store = scratch.0.join("leveldb");
        write_store(
            &store,
            &[
                (b"VERSION".to_vec(), b"1".to_vec()),
                (format!("META:{OLD_ORIGIN}").into_bytes(), vec![8, 1]),
                (entry(OLD_ORIGIN, &latin1("plain")), latin1("value")),
                (entry(OLD_ORIGIN, &utf16("ключ")), utf16("значення")),
                (entry(OLD_ORIGIN, &latin1("empty")), Vec::new()),
                (entry(OLD_ORIGIN, &latin1("bad value")), vec![7, 7]),
                (entry(OLD_ORIGIN, &[9, 9]), latin1("a key that does not decode")),
                (entry("chrome-extension://another", &latin1("plain")), latin1("of another origin")),
                (entry(&format!("{OLD_ORIGIN}x"), &latin1("plain")), latin1("of a longer origin")),
            ],
        );
        let before = digest(&store);
        let state = scratch.0.join("state");
        let Outcome::Read(mut read) = read(&store, &state) else { panic!("the store is read") };
        read.items.sort();
        assert_eq!(
            read.items,
            vec![
                ("empty".to_string(), String::new()),
                ("plain".to_string(), "value".to_string()),
                ("ключ".to_string(), "значення".to_string()),
            ]
        );
        read.skipped.sort();
        assert_eq!(read.skipped.len(), 2);
        assert_eq!(read.skipped[0], "bad value");
        assert!(read.skipped[1].starts_with("entry "), "{:?}", read.skipped);
        // SP_DSH_05_02: the old profile is unchanged, and no copy is left
        assert_eq!(digest(&store), before);
        assert!(!state.join(SCRATCH).exists());
    }

    #[test]
    fn no_store_is_absent_and_a_broken_one_fails_the_try() {
        let scratch = Scratch::new("old-store-broken");
        let state = scratch.0.join("state");
        assert_eq!(read(&scratch.0.join("nothing"), &state), Outcome::Absent);
        assert_eq!(store_of(Path::new("/c")), Path::new("/c/CircuitSimulator/Default/Local Storage/leveldb"));

        let file = scratch.0.join("a-file");
        fs::write(&file, "x").unwrap();
        assert!(matches!(read(&file, &state), Outcome::Failed(_)));

        // a directory that holds no store, and one whose files are not a store's
        let empty = scratch.0.join("empty");
        fs::create_dir(&empty).unwrap();
        assert!(matches!(read(&empty, &state), Outcome::Failed(_)));
        let garbage = scratch.0.join("garbage");
        fs::create_dir(&garbage).unwrap();
        fs::write(garbage.join("CURRENT"), "MANIFEST-000001\n").unwrap();
        fs::write(garbage.join("MANIFEST-000001"), vec![0xffu8; 300]).unwrap();
        fs::write(garbage.join("000003.log"), vec![0x5au8; 5000]).unwrap();
        let before = digest(&garbage);
        assert!(matches!(read(&garbage, &state), Outcome::Failed(_)));
        assert_eq!(digest(&garbage), before);
        assert!(!state.join(SCRATCH).exists());

        // a scratch copy left by a run that ended inside a read is removed
        fs::create_dir_all(state.join(SCRATCH)).unwrap();
        fs::write(state.join(SCRATCH).join("left"), "x").unwrap();
        remove_scratch(&state);
        assert!(!state.join(SCRATCH).exists());
    }

    /// SP_DSH_05_01 `readOldProfile`: the three stores the NW.js application wrote
    /// (tests/fixtures/README.md), each equal to what its page saw.
    #[test]
    fn the_stores_the_old_application_wrote_read_as_its_page_saw_them() {
        let fixtures = Path::new(env!("CARGO_MANIFEST_DIR")).join("tests").join("fixtures");
        for name in ["old-store-log", "old-store-rewritten", "old-store-table"] {
            let store = fixtures.join(name);
            let page: serde_json::Value = serde_json::from_str(&fs::read_to_string(fixtures.join(format!("{name}.json"))).unwrap()).unwrap();
            assert_eq!(page["origin"], OLD_ORIGIN, "{name}");
            let expected: BTreeMap<String, String> =
                page["items"].as_object().unwrap().iter().map(|(k, v)| (k.clone(), v.as_str().unwrap().to_string())).collect();
            let before = digest(&store);
            let scratch = Scratch::new(&format!("old-store-fixture-{name}"));
            let Outcome::Read(read) = read(&store, &scratch.0) else { panic!("{name} is read") };
            assert!(read.skipped.is_empty(), "{name}: {:?}", read.skipped);
            let items: BTreeMap<String, String> = read.items.into_iter().collect();
            assert_eq!(items.keys().collect::<Vec<_>>(), expected.keys().collect::<Vec<_>>(), "{name}");
            for (key, value) in &expected {
                assert!(items[key] == *value, "{name}: the value of {key} differs");
            }
            assert_eq!(digest(&store), before, "{name}: the store is unchanged");
        }
        let table = fixtures.join("old-store-table");
        assert!(fs::read_dir(&table).unwrap().any(|e| e.unwrap().path().extension().is_some_and(|x| x == "ldb")), "the third store has a table file");
    }
}
