# More keys for shortcuts, keys of switches

**Task ID:** task_20261225_221536_shortcut-keys
**Status:** `done`
**Started:** 2026-12-25 22:15
**Last updated:** 2026-12-25 22:23
**Autonomy:** full — "Продовжуй далі в автономному режимі. Роби все, що вважаєш за потрібне у цьому проєкті."
**Source:** TD_20261224_093025_shortcut-keys
**Contracts:** [SP_MEN_02_02](../../docs/menus-actions.sp.md#SP_MEN_02_02), [SP_ESW_02_04](../../docs/elements-switches.sp.md#SP_ESW_02_04)

## Problem

An element can have only a printable ASCII character as its shortcut, and with a Cyrillic layout none of them works. Switches can be toggled only by the mouse, one at a time.

## Decisions

- Codes of keys without a character are those of Falstad's program; saved shortcuts are read as before.
- Combinations of the program itself are refused in the dialog instead of being overridden.
- A key toggles a switch as a click does: no history step. Of linked switches only the first is toggled.
- The key of a switch comes before the shortcut of an element, zoom and search.
- The key is the last token of the text line, behind flag 16, so older versions read the line.

## Progress

- [x] Code, specification, manual, texts (uk, ru)
- [x] Live scenario `shortcut_keys` (17 checks; 14 of the first 15 fail on the build before); neighbours undo, paste, history_steps, mouse_gestures, dialog_input, xml_import, mirrored_parts, net_highlight; unit tests
- [x] Review by a clean subagent: two rounds by a clean subagent, passed; round 1: a linked push switch stuck, a history step kept a held switch, a label and a group toggled twice, AltGr letters; all fixed; commit
- Not checked: NW.js, a real Cyrillic layout (its key events are simulated), macOS

## Current Work Item

**Next:** none

## Activity

- An F3 that the page does not take opens the find bar of Chromium, which then takes Ctrl+C: the scenario presses End instead.
- 2026-12-25 22:23 `main` — review findings fixed, committed
