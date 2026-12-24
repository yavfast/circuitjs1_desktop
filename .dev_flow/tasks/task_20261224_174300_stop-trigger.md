# Task: the stop trigger fires at once

**ID:** task_20261224_174300_stop-trigger
**Status:** `done`
**Autonomy:** `full — "Продовжуй наступні задачі в автономному режимі, але перед початком кожної стискай контекст"`
**Source:** [TD_20261224_093025_stop-trigger](../todos/upstream-fixes.md)
**Specs:** [SP_EIO_02_04](../../docs/elements-io-probes-meters.sp.md#SP_EIO_02_04)
**Last updated:** 2026-12-24 17:51

## Goal

The stop trigger stops the simulation when its signal crosses the level, not because the level holds already; Run goes on after a stop.

## Decisions (resolved, delegated)

- Edge, not level, as upstream `29cb42cc`; one state (`armed`) covers the load, Reset and the restart after a stop (`d79243dc`).
- Required duration (`dbe055e3`) and required count (`d79243dc`) are taken with it; the text line grows only when they are used.
- A changed condition starts a new watch: moving the level across a steady voltage is no crossing (ours).
- No waiting time at the start for gates that get their level a step late (after a JSON import): it would hide real early crossings. Known limit in the contract.

## Progress

- [x] Reproduced: stops at the first step after a load, Reset, a reload and each Run
- [x] Contract, code, translations (uk, ru), scenario `stop_trigger`
- [x] Review by a clean subagent: PASS; its remarks (the wrong case named in the known limit, the info box after Reset, a fractional count in a text line) are fixed, checked by the scenario; commit

**Next:** none

## Activity

- 2026-12-24 17:43 `main` — started
- 2026-12-24 17:51 `main` — review passed, committed
