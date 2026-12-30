//! Writes a page store in the form of the NW.js application's (SP_DSH_02_08), with the library
//! the core reads it with. The shell layer (tests/shell/harness.mjs) makes with it the old
//! profile that does not fit the new store; the small stores of tests/fixtures/ are written
//! by the NW.js application itself.
//!
//!   write_old_store <items.json: [[key, value], ...]> <directory of the store to make>

use rusty_leveldb::{Options, WriteBatch, DB};

const OLD_ORIGIN: &str = "chrome-extension://pgijdldanopkibmbacmkoonnhnemghoi";

/// A stored string: Latin-1 behind the byte 1 when every character fits, else UTF-16LE behind 0.
fn stored(text: &str) -> Vec<u8> {
    if text.chars().all(|c| (c as u32) < 256) {
        let mut bytes = vec![1u8];
        bytes.extend(text.chars().map(|c| c as u8));
        bytes
    } else {
        let mut bytes = vec![0u8];
        for unit in text.encode_utf16() {
            bytes.extend_from_slice(&unit.to_le_bytes());
        }
        bytes
    }
}

fn main() -> Result<(), Box<dyn std::error::Error>> {
    let mut arguments = std::env::args().skip(1);
    let (Some(items), Some(directory)) = (arguments.next(), arguments.next()) else {
        return Err("usage: write_old_store <items.json> <directory>".into());
    };
    let items: Vec<(String, String)> = serde_json::from_str(&std::fs::read_to_string(items)?)?;
    let mut options = Options::default();
    options.create_if_missing = true;
    let mut db = DB::open(&directory, options)?;
    for (key, value) in &items {
        let mut entry = format!("_{OLD_ORIGIN}").into_bytes();
        entry.push(0);
        entry.extend(stored(key));
        let mut batch = WriteBatch::default();
        batch.put(&entry, &stored(value));
        db.write(batch, false)?;
    }
    db.flush()?;
    db.close()?;
    println!("{} item(s) written to {directory}", items.len());
    Ok(())
}
