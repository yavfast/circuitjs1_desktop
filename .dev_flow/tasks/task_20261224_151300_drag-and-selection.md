# Task: Dragging and selecting picks the wrong elements

> **Task ID:** `task_20261224_151300_drag-and-selection`
> **Created:** 2026-12-24 15:13
> **Last updated:** 2026-12-24 15:33
> **Status:** `done`
> **Contributors:** `main`
> **Autonomy:** `full — "Продовжуй наступні задачі в автономному режимі, але перед початком кожної стискай контекст"`
> **Decision zone:** `concept` — always the developer's

## Current Work Item

| Field | Value |
|-------|-------|
| **Document** | `code` — [SP_EDI_02_05](../../docs/canvas-editor.sp.md#SP_EDI_02_05) |
| **Pipeline phase** | `review` |
| **Stage** | `working` |
| **Traceable ID** | `C_EDI` / `SP_EDI` |
| **Ticket** | n/a |

## Intent

- **Goal (why):** the mouse must change only what the user points at
- **Target state:** a gesture takes the elements under the press and ends with its button
- **Expected result:** the cases below hold; every other gesture works as before

## Description

Carries out [TD_20261224_093025_drag-and-selection](../todos/upstream-fixes.md#td_20261224_093025_drag-and-selection--dragging-and-selecting-picks-the-wrong-elements), all seven rows, and a regression of this fork found on the way: a row or column drag did not analyse the circuit again.

## Reproduced on 718b964 in the browser, then fixed

| Case | Before | After |
|---|---|---|
| Right click with the event order of Windows (release, then the menu) | the selection is gone | kept |
| The button released outside the canvas | the drag goes on without a button; a push button stays pressed; a new element is not placed | the gesture is over, as one history step |
| The mouse leaves the canvas and comes back with the button down | the drag is dead or turns into a rubber band | goes on |
| Drag Row, Drag Column | every element passed on the way joins the row; currents stay as before the drag | only the ends in the line of the press; analysed again |
| A vertical or diagonal element dropped on an equal one | lies exactly on it | refused |
| A selection moved by one step onto places of its own elements | refused | moves |
| A drag from a docked scope into the circuit | moves the plotted element | nothing moves |
| A new element drawn from a point on another one | the other one stays highlighted | not highlighted |

## Decisions

- `resolved (delegated)` — leaving the canvas does not end a gesture, as upstream does (`f29b0340`): the page hears of a release anywhere, so the drag can go on when the mouse comes back. A release that never came is found at the first move with no button down.
- `resolved (delegated)` — a release outside is no click: no selection is cleared, no wire is split.
- `resolved (delegated)` — a row takes handles, not only the two stored ends: a transformer has four corners, and its second end is not its second handle.

## Checks

- `mouse_gestures` (new), real mouse and touch input: fails on 718b964 in 18 of its 22 checks, passes on the new build.
- 17 neighbouring scenarios on the final code: `undo`, `paste`, `sliders`, `history_marks`, `saved_pins`, `agent_history`, `agent_edit`, `agent_overlap`, `agent_connect`, `geom_posts`, `user_run`, `xfmr_draw`, `window_ui`, `scope_float`, `draw_failures`, `subcircuit_inner`, and `agent_axis` on the build before the last fix. `agent_connect` passes alone; after another scenario its check `logGap` fails, on 718b964 too.
- No solver code changed: the example corpus and the unit tests were not run.
- Not run in NW.js nor on Windows (the order of its events was imitated); `target/site` is not rebuilt.

## Progress

- [x] Reproduced
- [x] Code, scenario, documents
- [x] Review by a clean-context subagent: FAIL, then PASS. The first round found that a release which never reached the page did not end the gesture: GWT tells the left button for a move without one; fixed and covered by the scenario
- [x] Commit

**Next:** none

## Activity

- 15:23 — `main`: code and documents done, review started
- 15:33 — `main`: review done, committed
