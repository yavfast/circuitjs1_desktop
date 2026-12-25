# Selection tools

**Task ID:** task_20261226_000019_selection-tools
**Status:** `done`
**Started:** 2026-12-25 23:47
**Last updated:** 2026-12-26 00:11
**Autonomy:** full — "Продовжуй далі в автономному режимі. Роби все, що вважаєш за потрібне у цьому проєкті."
**Source:** TD_20261224_093025_selection-tools
**Contracts:** [SP_EDI_02_05](../../docs/canvas-editor.sp.md#SP_EDI_02_05), [SP_EDI_02_11](../../docs/canvas-editor.sp.md#SP_EDI_02_11), [SP_EDI_02_12](../../docs/canvas-editor.sp.md#SP_EDI_02_12)

## Problem

An area was the only way to select several elements, and one element could not be taken out again. To make room in a circuit, wires had to be drawn anew. A row of equal parts had to be duplicated and placed one by one.

Found on the way: after a pause, a space or another tab the toolbar still took the last icon for the active one, so the next click on it chose the selection and not the element.

## Decisions

- As in the original program: Shift-click, a mode that chooses pins, a dialog for several copies.
- Differences from it: every stretched element is compared with where its pins should be, so an op-amp cannot be folded over its inputs; Shift from an end still drags the whole joint; Shift-click does not toggle a switch; a step of zero is refused; the step down starts with the height of the selection.
- An element that stretches along its axis holds everything on this axis. To move across, all its pins are chosen.
- The toolbar shows the mode after a pause and after a change of the tab; a mode without an icon has no active one.

## Progress

- [x] Code, texts in Ukrainian and Russian, documents
- [x] Live scenario `selection_tools`, 23 checks (15 fail on the build before); `clickAfterPause` in `toolbar_drag`
- [x] Four parts of each of 403 examples moved there and back: 1380 moves, no connection lost, the same file afterwards; refused steps change nothing
- [x] Neighbours: mouse_gestures, paste, shortcut_keys, toolbar_drag, history_steps, undo, net_highlight, grid_pins
- [x] Review by a clean subagent: passed; fixed: after an undo the choice of pins passed to another element at the same place, at most 500 copies at once (each is a load), a click in a scope left alone; commit
- Not checked: NW.js, touch

## Current Work Item

**Next:** none

## Activity

- 2026-12-26 00:02: written, checked, sent to review
- 2026-12-26 00:11 `main` — review findings fixed, committed
