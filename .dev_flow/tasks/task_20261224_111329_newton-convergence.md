# Task: Wrong convergence of controlled sources, triodes, transistors and op-amps

> **Task ID:** `task_20261224_111329_newton-convergence`
> **Created:** 2026-12-24 11:13
> **Last updated:** 2026-12-24 12:09
> **Status:** `done`
> **Contributors:** `main`
> **Autonomy:** `full — "Продовжуй наступні задачі в автономному режимі, але перед початком кожної стискай контекст"`
> **Decision zone:** `concept` — always the developer's

## Current Work Item

| Field | Value |
|-------|-------|
| **Document** | `code` — [SP_EOA_02](../../docs/elements-opamps-analog.sp.md#SP_EOA_02), [SP_ETR_03](../../docs/elements-transistors.sp.md#SP_ETR_03) |
| **Pipeline phase** | `review` → commit |
| **Stage** | `working` |
| **Traceable ID** | `C_EOA` / `SP_EOA`, `C_ETR` / `SP_ETR` |
| **Ticket** | n/a |

## Intent

- **Goal (why):** a step the simulator accepts is a solved step
- **Target state:** controlled sources follow their function, a triode converges in a few iterations, a slow part adds no current to settled transistors, an op-amp may drive a junction into an ideal source
- **Expected result:** the four circuits below give the right values; other examples do not change

## Description

Carries out [TD_20261224_093025_newton-convergence](../todos/upstream-fixes.md#td_20261224_093025_newton-convergence--wrong-convergence-of-controlled-sources-triodes-and-transistors) (upstream `7482a1e0`, `0bd2dbb2`, `9cef78fe`, `22e4accb`).

## Reproduced on a1989c6, then fixed

| Circuit | Before | After |
|---|---|---|
| CCVS and CCCS, `k·a²` of a 1 µA sine | 31 mV off, wrong sign at small currents | within 0.1 % |
| VCCS of a 1 mV sine (not in the record) | 1 mV off | within 0.1 % |
| CCVS `abs(dadt)` in an LC loop (pfalstad#43) | −5 V | +5 V |
| `triodeamp.txt` | up to 54 iterations a step; plate current 1.2e-5 A off | up to 4; agrees to 1e-8 A |
| Two-PNP current source beside an oscillating stage (pfalstad#77) | spikes of 0.86 A | steady 0.07 A; 2.5 times fewer iterations |
| Saturated op-amp into a diode or a transistor at an ideal source (sharpie7#1014) | no convergence, output 0 V | 1.74 V and 1.49 V, up to 9 iterations |

## Decisions

- `resolved (delegated)` — controlled sources compare the output of the last linearization with the function at the solved inputs. Upstream compares the change between iterations with a limit of 0.1 mA, which lets an error on microamperes pass. One check for VCVS, VCCS, CCVS and CCCS; it replaces the 1 % check of VCVS, which stopped after 100 iterations.
- `resolved (delegated)` — the output check has an exit for functions that jump, found by halving the way between two iterations. Two simpler rules failed in review: without an exit a bang-bang regulator froze the whole circuit; an exit after 10 iterations accepted steep smooth functions up to 10 V off.
- `accepted` — limits of the check: a function with a jump next to a steep smooth part passes up to 12 of 300 steps unsolved (constructed circuits, old build 0); `5*tanh(k*(b-a))` in an RC loop at a fixed step misses 1, 18 and 107 of 300 steps for k = 1000, 5000, 20000 (old 0, 13, 121). With an adaptive step it misses none.
- `resolved (delegated)` — a transistor counts all its unconverged iterations within one attempt at a step. Upstream restarts the count on a converged iteration, so the extra conductance would drop at the moment it helped, and carries it over a halved time step.
- `resolved (delegated)` — `Diode` keeps the shared iteration count: its ramp is ten times slower (6.6e-9 S at 270 iterations), so it has no visible effect outside the recovery mode, which is inexact by design.

## Checks

- `newton_convergence` (new): fails on a1989c6 in seven checks, passes on the new build.
- `solver_corpus`, 327 examples: 325 identical, `grid2.txt` 9e-15 V (allowed), `triodeamp.txt` changed and re-recorded.
- 107 examples with transistors, op-amps, tubes or controlled sources, 800 steps, old against new build: 105 equal; `triodeamp`, `multivib-a` (5 mV on an edge).
- `solver_defects`, `solver_options`, `chip_sampling` pass on the final build; `solver_paths`, `loadstate`, `agent_run` on the first version.
- Not run in NW.js; `target/site` is not rebuilt.

## Progress

- [x] Reproduced
- [x] Code, scenario, fixture, documents
- [x] Review by a clean-context subagent, three rounds: FAIL (op-amp rail check against the overload sag; no exit for jumps), FAIL (exit too early for steep functions), PASS
- [x] Commit

**Next:** none

## Activity

- 11:28 — `main`: code, checks and documents done
- 12:09 — `main`: two rounds of review findings fixed, third review PASS, committed
