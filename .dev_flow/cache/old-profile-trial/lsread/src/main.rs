// DEC_08 trial: read a COPY of a Chromium Local Storage LevelDB with a LevelDB library.
// Usage: lsread <leveldb dir (a copy; the library writes to the directory it opens)>
use rusty_leveldb::{LdbIterator, Options, DB};
use serde_json::{Map, Value};

fn text(b: &[u8]) -> Option<String> {
    match b.first() {
        None => Some(String::new()),
        Some(0) => {
            let u: Vec<u16> = b[1..].chunks_exact(2).map(|c| u16::from_le_bytes([c[0], c[1]])).collect();
            String::from_utf16(&u).ok()
        }
        Some(1) => Some(b[1..].iter().map(|&c| c as char).collect()),
        Some(_) => None,
    }
}

fn main() {
    let dir = std::env::args().nth(1).expect("leveldb dir");
    let mut opt = Options::default();
    opt.create_if_missing = false;
    let mut db = DB::open(&dir, opt).expect("open");
    let mut it = db.new_iter().expect("iter");
    let mut out: Map<String, Value> = Map::new();
    let mut other = 0usize;
    let mut bad = 0usize;
    while let Some((k, v)) = it.next() {
        let k: &[u8] = k.as_ref();
        let v: &[u8] = v.as_ref();
        if k.first() == Some(&b'_') {
            if let Some(z) = k.iter().position(|&c| c == 0) {
                let origin: String = k[1..z].iter().map(|&c| c as char).collect();
                match (text(&k[z + 1..]), text(v)) {
                    (Some(key), Some(val)) => {
                        out.entry(origin).or_insert_with(|| Value::Object(Map::new())).as_object_mut().unwrap().insert(key, Value::String(val));
                    }
                    _ => bad += 1,
                }
                continue;
            }
        }
        other += 1;
    }
    eprintln!("other keys: {other}; undecodable: {bad}");
    println!("{}", Value::Object(out));
}
