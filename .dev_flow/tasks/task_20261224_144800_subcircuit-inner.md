# Task: Subcircuits with some elements fail

> **Task ID:** `task_20261224_144800_subcircuit-inner`
> **Created:** 2026-12-24 14:48
> **Last updated:** 2026-12-24 15:12
> **Status:** `done`
> **Contributors:** `main`
> **Autonomy:** `full — "Продовжуй наступні задачі в автономному режимі, але перед початком кожної стискай контекст"`
> **Decision zone:** `concept` — always the developer's

## Current Work Item

| Field | Value |
|-------|-------|
| **Document** | `code` — [SP_ELB_02_06](../../docs/element-base.sp.md#SP_ELB_02_06) |
| **Pipeline phase** | `review` |
| **Stage** | `working` |
| **Traceable ID** | `C_ELB` / `SP_ELB` |
| **Ticket** | n/a |

## Intent

- **Goal (why):** a working circuit must keep working when it is made into a subcircuit
- **Target state:** every element type works inside a subcircuit; pins may share an inner node
- **Expected result:** the cases below hold; circuits without such subcircuits give the same results

## Description

Carries out [TD_20261224_093025_subcircuit-inner](../todos/upstream-fixes.md#td_20261224_093025_subcircuit-inner--subcircuits-with-some-elements-fail), all three rows, and one row of element-defects (`DPDTSwitchElm.getConnection` with more than two poles).

## Reproduced on 6765a6c, then fixed

Every element type was compared alone and inside a subcircuit, with its first flags.

| Case | Before | After |
|---|---|---|
| A DPDT or cross switch, a gate with Schmitt inputs inside a subcircuit | an exception in the first step: the whole circuit stays at 0 V | as outside |
| A closed switch between two nodes of a definition (written by hand or by a program) | does not conduct | conducts |
| Two labels on one node, Create Subcircuit | only the first becomes a pin; the agent is refused; a file with such a definition loses the element | a pin each, with its own current |
| A switch with three or more poles | the poles after the second count as not connected | connected |
| A subcircuit that contains itself | cannot be made any more: since task_20261224_093730 the inner one moves to a free name; a file with one loads without it, at once | the same, covered by the scenario |

## Decisions

- `resolved (delegated)` — shared pins are joined by a voltage source of 0 V inside the composite, not merged by the wire closure as upstream does (`aad03bd1`): one matrix row for each extra pin, exact pin currents without a change of the wire-current calculation.
- `resolved (delegated)` — the agent's build follows the editor: two labels on one node are two pins, no longer an error.
- `resolved (delegated)` — an element lost because its definition names itself is the same case as a missing definition: TD_20261224_101500_missing-subcircuit-model.

## Checks

- `subcircuit_inner` (new): does not get past the first shared pin on 6765a6c, passes on the new build.
- Every element type with its first flags, alone and inside a subcircuit: equal except for the random sources; on 6765a6c the switches and all Schmitt gates differ.
- 327 examples unchanged; `agent_models`, `agent_models_sub`, `json_models`, `model_tiers`, `solver_defects`, `undo`, `geom_posts`, `saved_pins`, `state_after_load`, 56 unit tests, 27 tests of the MCP server pass. After the review fix, on the build with GWT 2.13.1: the same without `agent_models`, `geom_posts` and the unit tests.
- Not run in NW.js; `target/site` is not rebuilt.

## Progress

- [x] Reproduced
- [x] Code, scenario, documents
- [x] Review by a clean-context subagent: FAIL, then PASS. The first round found that a switch inside a subcircuit followed the position in the definition instead of the saved one; fixed and covered by the scenario
- [x] Commit

**Next:** none

## Activity

- 14:57 — `main`: code and documents done
- 15:12 — `main`: review done, committed
