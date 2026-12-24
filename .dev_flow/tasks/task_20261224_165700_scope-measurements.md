# Task: Scope readings are wrong

> **Task ID:** `task_20261224_165700_scope-measurements`
> **Created:** 2026-12-24 16:57
> **Last updated:** 2026-12-24 17:42
> **Status:** `done`
> **Contributors:** `main`
> **Autonomy:** `full — "Продовжуй наступні задачі в автономному режимі, але перед початком кожної стискай контекст"`
> **Decision zone:** `concept` — always the developer's

## Current Work Item

| Field | Value |
|-------|-------|
| **Document** | `code` — [SP_SCP_02_04](../../docs/scope-visualization.sp.md#SP_SCP_02_04) |
| **Pipeline phase** | `review` |
| **Stage** | `working` |
| **Traceable ID** | `C_SCP` / `SP_SCP` |
| **Ticket** | n/a |

## Intent

- **Goal (why):** the numbers on a scope are those of the trace they stand for
- **Target state:** readings of one trace over whole periods, a spectrum without false low frequencies, currents of SCRs and relays, AC coupling that starts settled
- **Expected result:** the cases below hold; the drawing of filled traces and the solver are as before

## Description

Carries out [TD_20261224_093025_scope-measurements-fix](../todos/upstream-fixes.md#td_20261224_093025_scope-measurements-fix--scope-readings-are-wrong) (upstream `b892a654`, `cfe65d50`, `3b43a49e`, `2682c191`, `0bd2dbb2`, `72a705bc`, `a5c29008`, `04e0ed64`).

## Reproduced on adeb0c6 in the browser, then fixed

| Case | Before | After |
|---|---|---|
| 5 V sine and a 1 V sine at 10 V in one scope | Max 11 V, average 0.8 mV, duty 29 % | 5 V, 0, 50 %; the mouse on the other trace gives its readings |
| 5 % pulses | duty 6 %, RMS 1.03 to 1.05 V | 5 %, 1.12 V |
| 160 Hz while the scope fills after a load | Min 0 V, no readings or 160.1 Hz | Min 4 V, 160 Hz |
| A frame held by the trigger | RMS 2.87 V, no frequency: read from the running ring | 3.54 V, 160 Hz |
| 4 kHz with two tones above the range | a false line at 1.5 kHz, 85 % of the real one | below 40 % |
| 5 V with a 1 V sine, AC coupled | starts near 6 V, the level leaves slowly; kept after Reset | centred at once |
| Current of an SCR, a relay, its coil, a contact | 0 | the current |
| A scope on a test point | a second trace for the "current" | the voltage only |
| `CircuitJS1.resetSimulation()` | the scope stands still until the old time is reached | starts anew |

## Decisions

- `resolved (delegated)` — readings follow upstream `b892a654` (one trace, marked by a square), in a class of its own, `ScopeReadings`, with unit tests; the four methods of `CircuitMath` are removed.
- `resolved (delegated)` — beyond upstream: average and square are stored per column, so RMS, average and duty cycle of narrow pulses are right; a signal too fast for the columns has no reading, not a false one.
- `resolved (delegated)` — columns never written are neither read nor drawn: a trace no longer starts with a line at 0.
- `resolved (delegated)` — AC coupling does not take the start of upstream `a5c29008` (the running mean): it bends the first screen of a sine without a DC level (Min -6.24 V of ±5 V, found in review). One level, found anew while the ring fills, is removed from all columns instead.
- `resolved (delegated)` — the frequency comes from the periods close to the median one, and the newer half is read alone after a transient; the plain deviation test of upstream lost modulated signals and starts (found in review).
- `resolved (delegated)` — the reading of a relay is that of its coil, as upstream; its switch currents stay in the info box.

## Progress

- [x] Reproduction, contract, code, scenario `scope_readings`, `ScopeReadingsTest`
- [x] Review by a clean subagent: FAIL (AC coupling bent the first screen), FAIL (pulses of one to two columns), FAIL (bursts), PASS; commit

**Next:** none

## Checks

- `scope_readings` (new): 13 checks, 10 fail on adeb0c6, all pass on the new build. `ScopeReadingsTest`: 12 tests; all 87 unit tests pass.
- `sliders`, `undo`, `agent_catalogue`, `json_models`, `draw_failures`, `meter_readings`, `saved_pins`, `agent_overlap`, `element_defects`, `dialog_input` pass. `agent_edit` passes alone; after `element_defects` in the same run its `catalogueSweep` fails on adeb0c6 too (the MOSFET flags last used stay in the session).
- The example corpus was not run: nothing of the solver or the stamps changed. Not run in NW.js; `target/site` is not rebuilt.

## Known limits, accepted

- Ringing of over about 60 % of the step that lasts several columns can double the frequency; noise with a deviation of 0.3 of the step hides it; with one or two periods shown a start transient can shift it.
- Seen, not changed: history frames captured while an AC coupled scope fills are not shifted with it; the trigger search takes the border of the unfilled part for an edge.

## Activity

- 2026-12-24 16:57 `main` — task taken from the register, wave 2
- 2026-12-24 17:42 `main` — review passed, committed
