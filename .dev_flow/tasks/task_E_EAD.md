# Task: Circuit elements as data

> **Task ID:** `task_E_EAD`
> **Created:** 2026-12-24 09:47
> **Last updated:** 2026-12-24 09:57
> **Status:** `in-progress`
> **Contributors:** `main`
> **Autonomy:** `checkpoints`
> **Decision zone:** `concept` — always the developer's

## Current Work Item

| Field | Value |
|-------|-------|
| **Document** | `concept` — epic [elements-as-data.epic.md](../../docs/elements-as-data.epic.md) with C_EDF, C_EBL, C_DED, C_MXC |
| **Pipeline phase** | `specification` |
| **Role style** | `deliberate` — default |
| **Stage** | `working` — the application is in use and released (inferred) |
| **Traceable ID** | `E_EAD` |

## Intent

- **Goal (why):** separate circuit elements and their logic from the code, in a format that can be imported and exported.
- **Target state:** users add elements without a release; built-in types move out of the code one at a time.
- **Expected result:** the acceptance criteria of the epic (inferred).

## Subtasks

### Subtask: concept
> Author: `main` — Created: 09:47 — Last updated: 09:57 — Status: `in-progress`

**Phase start:** `▶ concept · chat uk / docs en · style deliberate · rules architecture · skills element-definition-format, element-authoring, json-format · tools — · stage working`

**Progress:**
- [x] Epic and four concepts drafted; seven decisions of the developer recorded
- [x] Concepts approved by the developer; C_DED_DEC_01 = tab; C_EBL_DEC_04 = translation into JavaScript in the page
- [ ] **Next:** specification of C_EDF — phases/specification.md
- [ ] A trial of symbols that change with the simulation (epic risk 3), before the symbol is specified

**Work list:** `concept` · open
- [x] `report` — clocked logic uses the same language, no separate kind as the spike proposed — phases/concept.md § Interview Mode → named: phase report
- [x] `open` — how a script runs — phases/concept.md § Interview Mode → answered: translated into JavaScript in the page (the developer)

**Activity:**
- 10:03 — the developer stopped premature stress tests of a ready script engine and set the way scripts run
- 09:55 — the developer chose a visual editor and isolated scripts against the recommendation; C_DED added, C_EBL reworked

## Blocking Issues

- [main] Waits for that task's commit: models that belong to a circuit are specified in SP_SHM_01_05, SP_SHM_02_06 (task_20261224_093730_models-overwritten); definitions build on them.
