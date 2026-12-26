# Search over elements, commands and examples

**Task ID:** task_20261226_015816_command-palette
**Status:** `done`
**Started:** 2026-12-26 01:58
**Last updated:** 2026-12-26 02:15
**Autonomy:** full — «Продовжуй далі в автономному режимі. Роби все, що вважаєш за потрібне у цьому проєкті.»
**Source:** TD_20261224_093025_command-palette; upstream `51b2157a` (command palette), `421bf16e` (matching without scattered letters)
**Contracts:** [SP_MEN_02_06](../../docs/menus-actions.sp.md#SP_MEN_02_06), [SP_DSP_01](../../docs/dialog-specialized.sp.md#SP_DSP_01)

## Problem

"Find Component" searched the names of elements only, in the language of the program, at most 15 letters. Commands, options and the 400 examples could be found only by walking the menus.

## Decisions

- The dialog lists the main menu as it stands instead of a second list of commands, as Falstad's program has: nothing has to be kept in step.
- No match of scattered letters: Falstad's later version dropped it for elements, because short queries found half the menu.
- The key `/` and the item of the menu Edit open it. Shift twice is not taken over: Shift shows the net under the mouse here.
- Commands of an element under the mouse are left out; the menu Edit works on the selection.

## Progress

- [x] Spec, code, texts in the six languages that had the old ones
- [x] Unit test `SearchRankTest`; live scenario `command_search`: 22 checks, 18 of the first 20 fail on the build before
- [x] Neighbours: shortcut_keys, selection_tools, toolbar_drag, dialog_input, undo
- [x] Review by a clean subagent: two rounds: lost translation of the toolbar button, ids of examples with a translated title, elements after examples in many languages, a letter that becomes two, a list behind the text; all fixed, passed. Left: Enter held down on a command that opens a dialog also confirms it; commit

## Current Work Item

**Next:** none

## Activity

- 2026-12-26 01:58 started
- 2026-12-26 02:15 `main` — review findings fixed, committed
