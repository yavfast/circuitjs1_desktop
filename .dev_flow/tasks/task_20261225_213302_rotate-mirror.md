# Rotate by 90 degrees and mirror

**Task ID:** task_20261225_213302_rotate-mirror
**Status:** `done`
**Started:** 2026-12-25 21:33
**Last updated:** 2026-12-25 21:41
**Autonomy:** full — "Продовжуй далі в автономному режимі. Роби все, що вважаєш за потрібне у цьому проєкті."
**Source:** TD_20261224_093025_rotate-mirror
**Contracts:** [SP_EDI_02_06](../../docs/canvas-editor.sp.md#SP_EDI_02_06)

## Problem

An element or a circuit can be turned only by two flips, one of them the diagonal Flip XY, which few people know.

## Decisions

- Rotate Left and Rotate Right replace Flip XY; Flip X and Flip Y stay under their names, their Ukrainian and Russian texts say "mirror".
- The axis of a turn is taken from the posts and is a fixed point of the grid or of the middle of a cell: a turn back or four turns are exact. The original program and the first draft drift by a cell for odd sizes, for a DPDT switch and for circuits with labels.
- A transmission line can be mirrored to both sides (a negative width); without it a horizontal one could not be turned.
- Found on the way: the middle pin of an analog switch or tri-state buffer of odd length jumped by a cell after a diagonal flip; the Flip items stay enabled after a load of a circuit that refuses, so the action refuses by itself.

## Progress

- [x] Code, specification
- [x] Every type and all example circuits turned four times each way; live scenario `rotate_parts` (14 checks), neighbours
- [x] Review by a clean subagent: Round 1: a circuit with a text drifted at a turn back, a mirrored transmission line was drawn with crossed conductors, a dead Spanish line; fixed. Round 2: PASS; its remark on flips beside a text or a box off the grid is fixed too, 14 of 14 checks (captions covers it); commit
- Not checked: NW.js, unit tests

## Current Work Item

**Next:** none

## Activity

- 2026-12-25 21:33 `main` — started
- 2026-12-25 21:41 `main` — review findings fixed, committed
