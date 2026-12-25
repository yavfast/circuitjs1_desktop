# An undo leaves the display settings alone

**Task ID:** task_20261225_153700_undo-display-settings
**Status:** `done`
**Started:** 2026-12-25 15:37
**Last updated:** 2026-12-25 15:47
**Autonomy:** full — "Продовжуй наступні задачі в автономному режимі, але перед початком кожної стискай контекст"
**Source:** TD_20261225_153500_undo-display-settings
**Contracts:** [SP_UND_02_08](../../docs/commands-undo.sp.md#SP_UND_02_08)

## Problem

Reproduced: dots switched off and the speed bars moved after an edit; Undo and Redo put back the values of their entries, because the options line of the text has them.

## Decisions

- An undo or redo within one circuit keeps the present display items and bars. The undo of a load brings those of the other circuit; a rollback puts back everything.
- The voltage range and the time step are changed as steps, so an undo takes them back.
- Entries that differ in the display settings only are equal: no step that changes nothing.
- Small Grid goes back with the entry: the pins of a potentiometer, an SCR and a triac depend on it (found by the review).

## Progress

- [x] Code, specification
- [x] Live checks in `history_steps` (7 new), neighbours
- [x] `wheel_zoom`: its check `panBeforeADialog` still expected the empty step of a cancelled dialog, which 9417af0 removed
- [x] Review by a clean subagent: round 1 FAIL (the undo lost the grid of pins that depend on it; the bar of the power brightness kept the wrong state), both fixed, round 2 PASS; commit
- Not checked: NW.js, unit tests (their code is not touched)

## Current Work Item

**Next:** none

## Activity

- 2026-12-25 15:37 `main` — started; the defect reproduced
- 2026-12-25 15:47 `main` — review findings fixed, committed
