# Task: Fix — Undo after a mouse edit, the modified mark, MCP libraries

> **Task ID:** `task_20261224_083700_history-and-modified`
> **Created:** 2026-12-24 08:37
> **Last updated:** 2026-12-24 08:57
> **Status:** `done`
> **Contributors:** `main`
> **Autonomy:** `checkpoints`

## Current Work Item

| Field | Value |
|-------|-------|
| **Document** | `code` — [SP_UND_02_01](../../docs/commands-undo.sp.md#SP_UND_02_01), [SP_EDI_04_01](../../docs/canvas-editor.sp.md#SP_EDI_04_01), [SP_DOC_02_04](../../docs/document-model.sp.md#SP_DOC_02_04) |
| **Pipeline phase** | `fix` — closed |
| **Traceable ID** | SP_UND · SP_EDI · SP_ADJ · SP_DOC · SP_FBR · PL_MCP |

## Intent

- **Goal (why):** the defects found in the check of 2026-12-23 (TD_20261223_231700, TD_20261223_225629); the user asked to fix all of them.
- **Expected result:** one Undo reverts one drawing; a slider change and an unsaved circuit are never lost without a question; `npm audit` is clean.

## Decisions

- The text of a running circuit changes without an edit, so an "equal to the newest entry" test cannot find empty steps. The editor reports the change (`noteGestureChange`); a press that changed nothing leaves no entry. This also removes the empty step a click left and keeps Redo after a click.
- A pan stays a history step, except while an agent transaction is open (as before).
- Slider and switch changes get no history step of their own (TD_20261224_084500).
- Same cause elsewhere, fixed too: flips, wire split and scope commands did not set the modified mark; Flip, Split and the scope commands of the element menu pushed no history step.

## Subtasks

### Subtask: fix
> Author: `main` — Created: 08:37 — Last updated: 08:57 — Status: `done`

- [x] Code, live scenario `history_marks` (20 checks), two rows of `agent_history` adapted to one entry per drawing
- [x] Libraries: SDK 1.32.3, zod 4.6.7; `npm audit` 0
- [x] Docs
- [x] Review round 1 FAIL: a drag that starts on a switch, and Undo or Delete with the button held, lost the history step → fixed, 4 checks added; minor: Delete of a docked scope, empty steps of row/column drags and of a full scope list, spec text on cancelling presses → fixed
- [x] Checks: live `history_marks`, `undo`, `paste`, `sliders`, `agent_history`, `agent_run`, `user_run`, `scope_float`, `window_ui` pass; `agent_docs` before the review fixes; `test:mcp` 65 pass, 0 fail, 24 skipped; `test:mcp-unit` 27/27; bridge 88/88
- [x] Review round 2 (the fixes only) FAIL: Undo while an element is being moved, then more movement, cleared Redo → fixed as proposed, 1 check added; no third round
- [x] Commit sign-off
