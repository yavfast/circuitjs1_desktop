# Export of scope data and picture

**Task ID:** task_20261225_205853_scope-export
**Status:** `done`
**Started:** 2026-12-25 20:50
**Last updated:** 2026-12-25 21:20
**Autonomy:** full — "Продовжуй далі в автономному режимі. Роби все, що вважаєш за потрібне у цьому проєкті."
**Source:** TD_20261224_093025_scope-export
**Contracts:** [SP_SCP_02_10](../../docs/scope-visualization.sp.md#SP_SCP_02_10)

## Problem

What a scope shows can only be read off the screen.

## Decisions

- Three items in the menu of a scope, as in Falstad's program; a file is offered at once, without a dialog.
- CSV: one row per column shown, the average first, then min and max (Falstad has the extremes only). The time is that of the column, also for a frame held by the trigger, where Falstad writes the ring.
- The picture is drawn through the offscreen draw of the agent's images, so nothing of the scope changes; colours of the screen, because the figure of an X/Y scope is stored in them.
- Columns of a scope have running numbers, and a ring holds one time step only: without that the times were wrong for an old trigger event, an X/Y scope that had a trigger, and after a change of the time step.

## Progress

- [x] Code, specification
- [x] Live scenario `scope_export` (24 checks), neighbours
- [x] Review by a clean subagent: FAIL, then PASS; wrong times in three cases, trace names, the held frame after Remove Plot and the value at the cursor fixed; commit
- Not checked: NW.js, unit tests

## Current Work Item

**Next:** none

## Activity

- 2026-12-25 20:50 `main` — started
- 2026-12-25 21:20 `main` — review findings fixed, committed
