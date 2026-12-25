# Small Grid does not move the pins of placed elements

**Task ID:** task_20261225_161000_small-grid-pins
**Status:** `done`
**Started:** 2026-12-25 16:10
**Last updated:** 2026-12-25 16:35
**Autonomy:** full — "Продовжуй наступні задачі в автономному режимі, але перед початком кожної стискай контекст"
**Source:** TD_20261225_155000_small-grid-pins
**Contracts:** [SP_EDI_02_08](../../docs/canvas-editor.sp.md#SP_EDI_02_08)

## Problem

Ticking Small Grid left the elements as drawn, but the next layout (an undo, a save and reopen, a move) placed their pins by the new grid, off their wires. A sweep over all JSON types found eight such elements, not the three of the record: potentiometer, SCR, triac, real op-amp, tapped transformer, both analog switches, tri-state buffer. A paste between circuits of different grids did the same.

## Decisions

- The pins stay where the element was placed; a rebuild at the click would take them off the wires at once.
- The grid is written into the flags of an element only when the grid of the circuit is changed: other files stay as they were.
- A paste of content with the small grid sets the grid at once (before, the menu item only).

- An SCR or a triac that keeps the large grid and is then made too short for it takes the small one, instead of collapsing to a point.

## Progress

- [x] Code, specification
- [x] Live scenario `grid_pins` (23 checks; 15 of the first 22 fail on the build before), neighbours
- [x] Review by a clean subagent: round 1 FAIL (an SCR or a triac made one small cell shorter after the tick collapsed to a point), fixed and covered by a check, round 2 PASS with a wording taken over; commit
- Not checked: NW.js, unit tests (their code is not touched)

## Current Work Item

**Next:** none

## Activity

- 2026-12-25 16:10 `main` — started; the defect reproduced for eight types
- 2026-12-25 16:35 `main` — review findings fixed, committed
