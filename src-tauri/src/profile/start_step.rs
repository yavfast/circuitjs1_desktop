//! [SP_DSH_02_08] The start script of an application window: the line every application
//! window runs first, and the step that writes the items of the old profile into the page's
//! storage before any script of the page. The script itself is `js/start-step.js`.

use serde_json::{json, Value};

use super::state::{ENTRY_MAX, LIST_MAX};

/// the key of the page's storage that says the move was made, and holds its outcome
pub const MOVE_MARK: &str = "shell.profileMoved";
/// the key that holds the probe of `MOVE_ROOM` while the step checks the room
pub const MOVE_PROBE: &str = "shell.profileMoveProbe";
/// the room the step leaves free in the new store, in ASCII characters
pub const MOVE_ROOM: usize = 262_144;

const SOURCE: &str = include_str!("../../js/start-step.js");
/// where the script takes its data; `tests/shell/start-step.test.mjs` fills the same slot
const SLOT: &str = "/*STEP*/null";

fn units(text: &str) -> usize {
    text.encode_utf16().count()
}

/// The items in the order the step writes them: the shortest value first, so that what does
/// not fit is the largest ([C_DSH_DEC_10]). The two keys of the step itself are no items.
pub fn ordered(mut items: Vec<(String, String)>) -> Vec<(String, String)> {
    items.retain(|(key, _)| key != MOVE_MARK && key != MOVE_PROBE);
    items.sort_by(|a, b| units(&a.1).cmp(&units(&b.1)).then_with(|| a.0.cmp(&b.0)));
    items
}

fn with(data: Value) -> String {
    SOURCE.replacen(SLOT, &data.to_string(), 1)
}

/// The script of an application window that moves nothing: the first line only.
pub fn line() -> String {
    with(json!({ "mark": MOVE_MARK, "probe": MOVE_PROBE }))
}

/// The script of the window that moves the old profile.
pub fn step(items: &[(String, String)]) -> String {
    let items: Vec<Value> = items.iter().map(|(key, value)| json!([key, value])).collect();
    with(json!({
        "mark": MOVE_MARK, "probe": MOVE_PROBE, "room": MOVE_ROOM,
        "listMax": LIST_MAX, "entryMax": ENTRY_MAX, "items": items
    }))
}

#[cfg(test)]
mod tests {
    use super::*;

    fn item(key: &str, value: &str) -> (String, String) {
        (key.to_string(), value.to_string())
    }

    #[test]
    fn the_shortest_value_goes_first() {
        let items = ordered(vec![
            item("c", "three"),
            item("b", "to"),
            item(MOVE_MARK, "{}"),
            item("a", "to"),
            // two characters outside the first plane count as four units: longer than "tre"
            item("d", "🔌🔌"),
            item("e", "tre"),
            item(MOVE_PROBE, "x"),
        ]);
        let keys: Vec<&str> = items.iter().map(|(key, _)| key.as_str()).collect();
        assert_eq!(keys, ["a", "b", "e", "d", "c"]);
    }

    #[test]
    fn the_script_carries_its_data_in_the_slot() {
        assert_eq!(SOURCE.matches(SLOT).count(), 1, "the script has one slot");
        let line = line();
        assert!(!line.contains(SLOT));
        assert!(line.ends_with(&format!("}})({});\n", json!({ "mark": MOVE_MARK, "probe": MOVE_PROBE }))), "{}", &line[line.len() - 120..]);
        // a value with quotes, a line end and the two separators a script once could not hold
        let step = step(&[item("k\"1", "line\none \u{2028}\u{2029} </script>")]);
        let data = &step[step.rfind("})(").unwrap() + 3..step.len() - 3];
        let parsed: Value = serde_json::from_str(data).unwrap();
        assert_eq!(parsed["items"][0][1], "line\none \u{2028}\u{2029} </script>");
        assert_eq!(parsed["room"], MOVE_ROOM);
        assert_eq!(parsed["listMax"], LIST_MAX);
    }
}
