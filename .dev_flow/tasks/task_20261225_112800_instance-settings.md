# A change of any model returns subcircuits to the settings of their definitions

**Task ID:** task_20261225_112800_instance-settings
**Status:** `done`
**Started:** 2026-12-25 11:28
**Last updated:** 2026-12-25 11:05
**Autonomy:** full — "Продовжуй наступні задачі в автономному режимі, але перед початком кожної стискай контекст"
**Source:** TD_20261225_110500_instance-settings-reset
**Contracts:** [SP_ELB_02_06](../../docs/element-base.sp.md#SP_ELB_02_06) "A changed definition"

## Goal

A change of a model never changes the settings of the parts of a subcircuit instance in silence.

## Cause

`CircuitSimulator.updateModels()` asks every element to look its model up again; `CustomCompositeElm` answered by building its parts from the definition. The settings and the state of the instance were lost, whatever model had changed.

## Decisions (resolved, delegated)

- **Definition unchanged: the parts stay**, with settings and state, and look their own models up again. The nodes are connected anew, because a diode with a series resistance has one more.
- **Definition with the same parts and other values:** what the instance has of its own stays, the rest follows the new definition. Rejected: keep every value (an import of a corrected subcircuit would change nothing), take every value (the defect).
- **The difference is found as for JSON** (`getJsonParts`), so there is one notion of an own setting. Charges start anew then.
- **A part keeps its settings when the outer definition has settings for its parts**, as in a fresh instance of the outer one; otherwise it follows its own definition. Decided from the outer definition, not from how the part was built: a saved line always holds every setting (found by the review).
- **Custom logic keeps its outputs and last inputs** while its model has the same pins; a latch was cleared by a change of another model.
- **A definition after its line in the text:** the element is built again from the line.

## Progress

- [x] Specification
- [x] Code
- [x] Live: `subcircuit_inner` (changed*), neighbours
- [x] Review by a clean subagent: round 1 FAIL (1 must-fix, 2 optional), round 2 FAIL (1 must-fix, 2 optional), all fixed but the older one filed as TD_20261225_115000_broken-definition; round 3 PASS; commit

## Current Work Item

**Next:** none

## Activity

- 2026-12-25 11:28 `main` — started; the defect reproduced
- 2026-12-25 11:05 `main` — review findings fixed, committed
