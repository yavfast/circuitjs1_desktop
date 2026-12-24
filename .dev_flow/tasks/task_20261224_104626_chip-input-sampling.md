# Task: Chips read their inputs on every Newton iteration

> **Task ID:** `task_20261224_104626_chip-input-sampling`
> **Created:** 2026-12-24 10:46
> **Last updated:** 2026-12-24 11:12
> **Status:** `done`
> **Contributors:** `main`
> **Autonomy:** `full — "Продовжуй наступні задачі в автономному режимі, але перед початком кожної стискай контекст"`
> **Decision zone:** `concept` — always the developer's

## Current Work Item

| Field | Value |
|-------|-------|
| **Document** | `code` — [SP_ECH_02_03](../../docs/elements-chips.sp.md#SP_ECH_02_03) |
| **Pipeline phase** | `review` → commit |
| **Stage** | `working` |
| **Traceable ID** | `C_ECH` / `SP_ECH`, `C_ELS` / `SP_ELS` |
| **Ticket** | n/a |

## Intent

- **Goal (why):** a counter or flip-flop changes only on a real edge
- **Target state:** a value that exists only while a step converges never changes a chip's state
- **Expected result:** in the circuit of sharpie7#864 the four chips on the clock keep their state when the switch opens

## Description

Carries out [TD_20261224_093025_chip-input-sampling](../todos/upstream-fixes.md#td_20261224_093025_chip-input-sampling--chips-read-their-inputs-on-every-newton-iteration) (upstream `a8bfdc6a`, `08541e45`).

## Root cause

`ChipElm.doStep` read the inputs and ran `execute()`, and `doStep` runs on every Newton iteration. While a diode converges its node passes the threshold and back; the chip took this for an edge.

## Reproduced (build of 09:00, before the change)

Clk goes 5 V → 4.6 V at 2 ms and never falls below the threshold, yet:

| Chip on that clock | Before 2 ms | After, old | After, fixed |
|---|---|---|---|
| D flip-flop (D high) | 0 | 1 | 0 |
| Counter | 1 | 2 | 1 |
| Custom logic, rule on a rising edge | 0 | 1 | 0 |
| Phase comparator | 0 V | 5 V | 0 V |

Without the diode the flip-flop was right. Plain op-amp and transistor stages did not show the defect.

## Decisions

- `resolved (delegated)` — sampling and `execute()` move to `startIteration()`, as upstream. In a linear circuit this is what already happened (one iteration per step), so a chip now has the same one-step delay everywhere.
- `resolved (delegated)` — the load guard of clocked chips lasts until the first step is *finished* (`stepFinished`), beyond upstream: a retry of the first step with a smaller time step would otherwise run `execute()` on all-zero voltages and clear a restored counter.
- `resolved (delegated)` — `execute()` runs on the first attempt of a step only, until a step finishes (`CircuitSimulator.finishedSteps`). Found in review: a retried or forced step ran it again, found no edge and erased a one-step pulse. A comparison by simulated time was tried first and failed: a forced step advances the time without a solution.
- `resolved (delegated)` — Reset ends the load guard, as upstream. The other way (guard after every Reset) was rejected: chips without the guard (shift registers, sequence generator, monostable, custom logic) would then count a clock high at t = 0 while the guarded ones would not.

## Checks

- `chip_sampling` (new): fails on the old build in `noFalseEdge`, `realEdgeCounted`, `resetAfterLoad`; passes on the new one. `loadstate` passes.
- `solver_corpus` over the 46 chip examples: 38 identical. The other 8 differ only because the fixture runs a Reset right after a load: the old build's *second* Reset run equals the new build's first within 2e-9 V. Re-recorded in the fixture.
- `chip_sampling` also holds the reviewer's retry circuit: pulses at 0.01, 1.01 and 2.01 ms.
- Ten examples that mix chips with nonlinear parts, 600–1500 steps more: largest difference 8.4e-10 V.

## Progress

- [x] Reproduced
- [x] Code, scenario, fixture, documents
- [x] Review by a clean-context subagent: PASS; finding 1 (lost pulse) fixed, finding 4 (late clock after a text load, old) moved to TD_20261224_093025_state-after-load
- [x] Commit

**Next:** none

## Activity

- 10:59 — `main`: code, checks and documents done
- 11:11 — `main`: review finding 1 fixed, rebuilt, checks repeated
- 11:12 — `main`: second review PASS, committed
