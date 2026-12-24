# Task: One failing element freezes the canvas

> **Task ID:** `task_20261224_141900_render-freeze`
> **Created:** 2026-12-24 14:19
> **Last updated:** 2026-12-24 14:47
> **Status:** `done`
> **Contributors:** `main`
> **Autonomy:** `full — "Продовжуй наступні задачі в автономному режимі, але перед початком кожної стискай контекст"`
> **Decision zone:** `concept` — always the developer's

## Current Work Item

| Field | Value |
|-------|-------|
| **Document** | `code` — [SP_EDI_02_04](../../docs/canvas-editor.sp.md#SP_EDI_02_04) |
| **Pipeline phase** | `review` |
| **Stage** | `working` |
| **Traceable ID** | `C_EDI` / `SP_EDI` |
| **Ticket** | n/a |

## Intent

- **Goal (why):** a defect of one element must not take the whole editor away from the user
- **Target state:** the rest of the circuit is drawn, the user is told once, the next frames come
- **Expected result:** the cases below hold; a circuit without failures looks as before

## Description

Carries out [TD_20261224_093025_render-freeze](../todos/upstream-fixes.md#td_20261224_093025_render-freeze--one-failing-element-freezes-the-canvas), all four rows.

## Reproduced on 3dc055f, then fixed

| Case | Before | After |
|---|---|---|
| An element throws in `draw`, the circuit is stopped | no frame is drawn any more, not even after another circuit is opened; only starting the simulation helps | frames come; a red line stands for the element, the rest is drawn; one dialog, one log entry |
| The same, the circuit runs | the elements after it, the scopes and the info box are missing | they are drawn |
| An element stops the simulation | later elements are drawn over its red picture | drawn last |
| Speed beside the time | computed from the speed bar; shown when stopped too | measured; absent when stopped |
| Info of an NPN transistor, a MOSFET, a JFET | the first line is wider than the info box | type on the first line, model and gain on the second |

## Decisions

- `resolved (delegated)` — the failure goes to the global exception handler (RULE: exceptions surface there) once per element or part of a document, not on every frame as before in a running circuit.
- `resolved (delegated)` — a red line between the ends marks the element that cannot be drawn, so it can be found and deleted. Upstream leaves out every element after the failing one.
- `resolved (delegated)` — the agent's `render` still fails as a whole: an incomplete image must not look like a good one to a program.
- `resolved (delegated)` — the info lines move closer in a low window instead of losing the last one, because the change adds a line.

## Checks

- `draw_failures` (new): fails on 3dc055f in seven checks, passes on the new build.
- All 342 examples, stopped: the same pixels on screen and in the SVG export of the menu on both builds.
- `render_text`, `scope_float`, `window_ui`, `user_run`, `undo`, `sliders`, `agent_run`, `agent_files`, `agent_edit`, `agent_freerun`, `agent_defects`, unit tests (with the new `SpeedMeterTest`) pass.
- After the review fix: `draw_failures`, the picture comparison, `undo`, `user_run`, `scope_float`, `agent_history`, `window_ui`, `agent_edit`, `agent_run`, `agent_docs`, `agent_freerun` and 56 unit tests again.
- Time of a stopped frame with 1000 elements (`frame_cost`, 60 runs): 38 ms on both builds. The default 5 runs show the new build slower (56 to 84 against 38 to 42 ms): only the first frames.
- Not run in NW.js; `target/site` is not rebuilt.

## Progress

- [x] Reproduced
- [x] Code, scenario, documents
- [x] Review by a clean-context subagent: PASS with one finding, fixed: undo and redo make new objects of the same elements, so the dialog came back after each of them; failures are kept by element ID now. Also from the review: the gain of a MOSFET is shown as 20 mA/V²
- [x] Commit

**Next:** none

## Activity

- 14:31 — `main`: code, checks and documents done, review started
- 14:47 — `main`: review done, committed
