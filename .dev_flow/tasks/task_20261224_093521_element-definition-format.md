# Task: Research — circuit elements and their logic in a code-independent format

> **Task ID:** `task_20261224_093521_element-definition-format`
> **Created:** 2026-12-24 09:35
> **Last updated:** 2026-12-24 09:47
> **Status:** `done`
> **Contributors:** `main`
> **Autonomy:** `checkpoints`
> **Decision zone:** `concept` — always the developer's

## Current Work Item

| Field | Value |
|-------|-------|
| **Document** | `spike` — [element-definition-format.spike.md](../../docs/element-definition-format.spike.md) |
| **Pipeline phase** | `research` |
| **Role style** | `exploratory` — default |
| **Stage** | `working` — the application is in use and released (inferred) |
| **Traceable ID** | n/a (spike; target concept to be created) |

## Intent

- **Goal (why):** describe circuit elements and their logic in an independent format, to separate them from the code.
- **Expected result:** element definitions that can be imported and exported; now a verdict on whether and how (inferred).

## Subtasks

### Subtask: spike
> Author: `main` — Created: 09:35 — Last updated: 09:47 — Status: `done`

**Phase start:** `▶ research · chat uk / docs en · style exploratory · rules architecture, structure · skills element-authoring, json-format · tools — · stage working`

**Progress:**
- [x] Spike concluded: feasible in steps; interface first, then equations with derived matrix entries
- [x] Kept: skill `elements/element-definition-format`, cache `element-def-spike`
- [x] Not done: the phase checklist file and the project primer were not generated
- [x] The developer accepted the three recommendations by starting the concept: task_E_EAD

**Activity:**
- 09:41 — the triode comparison exposed swapped derivatives in `TriodeElm`; already filed as TD_20261224_093025_newton-convergence

## Coordination Notes

- 09:47 [main] — definitions depend on model scoping: see task_20261224_093730_models-overwritten
