# Task: Saved state is lost or misread after load and undo

> **Task ID:** `task_20261224_121000_state-after-load`
> **Created:** 2026-12-24 12:10
> **Last updated:** 2026-12-24 13:20
> **Status:** `done`
> **Contributors:** `main`
> **Autonomy:** `full — "Продовжуй наступні задачі в автономному режимі, але перед початком кожної стискай контекст"`
> **Decision zone:** `concept` — always the developer's

## Current Work Item

| Field | Value |
|-------|-------|
| **Document** | `code` — [SP_ECH_02_03](../../docs/elements-chips.sp.md#SP_ECH_02_03), [SP_ETR_02_04](../../docs/elements-transistors.sp.md#SP_ETR_02_04) |
| **Pipeline phase** | `review` |
| **Stage** | `working` |
| **Traceable ID** | `C_ECH` / `SP_ECH`, `C_ELS` / `SP_ELS`, `C_ETR` / `SP_ETR` |
| **Ticket** | n/a |

## Intent

- **Goal (why):** opening a file, Undo and paste do not change what the circuit remembers
- **Target state:** chips with state and transistors go on from the saved state, from text and from JSON
- **Expected result:** the circuits below keep their state; a run after Reset does not change

## Description

Carries out [TD_20261224_093025_state-after-load](../todos/upstream-fixes.md#td_20261224_093025_state-after-load--saved-state-is-lost-or-misread-after-load-and-undo) (upstream `b725b567`, `d46fad03`, `dd31de58`).

## Reproduced on 1da6388, then fixed

| Circuit | Before | After |
|---|---|---|
| Latch, SIPO, PISO with a high clock and other data at the inputs | take the new data; a PISO register is lost through JSON | keep the register |
| Monostable, custom logic with an edge rule, input high (not in the record) | false pulse, false edge | none |
| Counter whose high clock comes through chips, inverters, a gate or an analog switch | counts 1 or 2 more | keeps its count |
| Counter whose inactive reset comes through two chips (not in the record) | cleared | keeps its count |
| Two cross-coupled MOSFETs, JFETs, NPN or PNP transistors, reloaded from text or by Undo | both sides half on, the state is gone; PMOS from JSON too | the same side conducts |
| `joule-thief.txt` reloaded in the middle of a transient | jumps by 2.4 V | goes on, 1 mV |
| Gate and transistor saved before the first step | saved as 0 | saved as loaded |

## Decisions

- `resolved (delegated)` — a chip with state waits until no node moves by a tenth of the high level within a step (2 to 20 steps). Upstream waits one iteration; a saved clock level would not help, because a late clock or reset is low before it is high. Price: a real edge within the wait is not counted.
- `resolved (delegated)` — `ChipElm` arms the guard for every chip, so a new clocked chip only has to ask for it.
- `resolved (delegated)` — combinational chips, and custom logic without edges, outputs in rules or with tri-state outputs, do not wait: what they drive could not settle.
- `resolved (delegated)` — MOSFET voltages are three more tokens at the end of the text line, only when not zero: older versions ignore them.
- `resolved (delegated)` — BJTs start from the saved Vbc and Vbe again, as the original program did; a refactoring of 2026-01 had dropped it.
- `resolved (delegated)` — the first step after a load takes at least 7 iterations when a transistor has a saved state: otherwise inverters put a false pulse on the select lines of `dram.txt`.
- `resolved (delegated)` — a MOSFET gives its saved voltages up when the first solution is more than 20 V away, or after four attempts at the step. Two simpler rules failed in review: walking from voltages of another circuit by 0.5 V an iteration drove an adaptive step to its minimum; taking the first solution without the limit threw an unconnected JFET to 1e11 V.
- `accepted` — with an adaptive step, a switch saved off at 60 V or more whose gate is on at the load starts with 1/16 of the step; its voltages are right.
- `accepted` — a memory cell of discrete transistors whose select line comes from a chip or through a switch may still be overwritten after a text load; from JSON it is kept.

## Checks

- `state_after_load` (new): fails on 1da6388 in eleven checks, passes on the new build.
- `solver_corpus`, 327 examples: 326 identical, `grid2.txt` 9e-15 V (allowed).
- 124 examples with transistors or chips saved at 300 steps and reloaded: no failed step, the text does not change on reload.
- `textfid`: lossy fields 67 → 6, the rest belong to other elements.
- `chip_sampling` now presses Reset after each load: an edge at t = 0 of a loaded circuit falls into the guard.
- On the final build: `loadstate`, `newton_convergence`, `undo`, `solver_defects`, `solver_options`, `agent_run`, `agent_history`, `model_tiers`, `json_models`, `agent_models_sub`, `agent_models_logic`, `agent_echo`, unit tests pass; `solver_paths`, `history_marks`, `agent_files`, `user_run` on the first version.
- Not run in NW.js; `target/site` is not rebuilt.

## Found on the way

- TD_20261224_123500_json-small-parts — small gates and op-amps lose their connections in JSON.
- TD_20261224_123500_unsaved-state — elements whose state no format keeps.

## Progress

- [x] Reproduced
- [x] Code, scenario, documents
- [x] Review by a clean-context subagent, four rounds: FAIL (stale MOSFET voltages against the adaptive step; the last bit of a PISO register of the old behavior), FAIL (the first solution taken without a limit), FAIL (a dropped start accepted the step unsolved), PASS
- [x] Commit

**Next:** none

## Activity

- 12:35 — `main`: code, checks and documents done
- 13:20 — `main`: review findings of three rounds fixed, fourth review PASS, committed
