# Task: Fix — printing on current Chromium and panels over the menu

> **Task ID:** `task_20261223_195200_print-and-panels`
> **Created:** 2026-12-23 19:52
> **Last updated:** 2026-12-23 22:52
> **Status:** `done`
> **Contributors:** `main`
> **Autonomy:** `checkpoints`

## Current Work Item

| Field | Value |
|-------|-------|
| **Document** | `code` — [SP_EIC §02_06](../../docs/edit-info-contract.sp.md#SP_EIC_02_06), [SP_MEN §02_01](../../docs/menus-actions.sp.md#SP_MEN_02_01), [SP_DOC §02_04](../../docs/document-model.sp.md#SP_DOC_02_04), [SP_APC §02_09](../../docs/app-controller.sp.md#SP_APC_02_09) |
| **Pipeline phase** | `fix` |
| **Traceable ID** | SP_EIC · SP_MEN · SP_DOC · SP_APC |

## Intent

- **Goal (why):** remove the obstacle to the NW.js update (TD_20261223_153334_nwjs-update) and the panel defects found in the same trial (TD_20261223_193746_panel-positions).
- **Expected result:** the circuit is printed on NW.js 0.64.1 and 0.123.0; no panel or dialog opens over the menu; the title shows the circuit after a restart; the progress line fits.

## Subtasks

### Subtask: fix
> Author: `main` — Created: 19:52 — Last updated: 22:52 — Status: `done`

- [x] Fix approved by the developer after the trial report
- [x] Spec and code
- [x] Checks on 0.64.1 and 0.123.0 under Xvfb: print preview shows the circuit; panel at its default place on a fresh profile and on a profile with a stored `0,0`; dragged panel kept over a tab switch, a resize and a restart; "Run for..." centred; title restored. `user_run` 28/28 (Chromium), `user_save` 6/6 and `dialog` 3/3 (NW.js 0.64.1)
- [x] Review: PASS, 7 advisory. Taken: a click on the caption no longer counts as a drag; stale lines in three documents; new live scenario `window_ui` 6/6. Kept: default places other than `0,0` stored by earlier versions stay until the next drag (SP_EIC §03)
- [x] Commit sign-off (2026-12-23)
- Unverified: a real printer, Windows, macOS

## Decisions

- A dialog position is stored only after a drag. Storing the default place on `hide()` froze it for the next start and caused the `0,0`.
- The progress line drops the elapsed time instead of taking a second line: the info box holds four lines, and `t` stands above.
