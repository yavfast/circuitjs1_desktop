# A run right after a load does not stop at a scope

**Task ID:** task_20261225_205000_scope-buffers
**Status:** `done`
**Started:** 2026-12-25 20:50
**Last updated:** 2026-12-25 21:05
**Autonomy:** full — "Продовжуй далі в автономному режимі. Роби все, що вважаєш за потрібне у цьому проєкті."
**Source:** found while the thyristor model was checked; no record
**Contracts:** [SP_SCP_05_03](../../docs/scope-visualization.sp.md#SP_SCP_05_03)

## Problem

A scope read from a text line had no sample buffers until the first frame laid it out. A run started in the same turn as the load (an agent) stopped with an exception.

## Decisions

- Reading a scope ends with a reset of its graph, as creating one does.

## Progress

- [x] Code, specification
- [x] Live check `runRightAfterLoad` in `scope_readings`, fails on the build before; neighbours
- [x] Review by a clean subagent: PASS; commit
- Not checked: NW.js, unit tests

## Current Work Item

**Next:** none

## Activity

- 2026-12-25 20:50 `main` — found, fixed, waits for the review together with the scope export
- 2026-12-25 21:05 `main` — review findings fixed, committed
