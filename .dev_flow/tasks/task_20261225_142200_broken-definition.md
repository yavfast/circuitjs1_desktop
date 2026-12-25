# A damaged subcircuit definition leaves the one in use alone

**Task ID:** task_20261225_142200_broken-definition
**Status:** `done`
**Started:** 2026-12-25 14:22
**Last updated:** 2026-12-25 14:36
**Autonomy:** full — "Продовжуй наступні задачі в автономному режимі, але перед початком кожної стискай контекст"
**Source:** TD_20261225_115000_broken-definition, TD_20261224_145600_history-marks-order
**Contracts:** [SP_ELB_02_06](../../docs/element-base.sp.md#SP_ELB_02_06) "A definition that cannot be built"

## Problem

- "Import subcircuits only" took a definition that cannot be built. The instances in use lost their parts without a word, or the run stopped with an exception; saved and opened again, the element was gone. Reproduced for a definition that names itself, a pin on a node no part uses, an unknown element class, fewer settings than parts, and for an instance inside another subcircuit.
- The live scenario `history_marks` undid 20 steps at most before it checks the empty history; in a full run the scenarios before it leave more.

## Decisions

- The check stands in the import, after the last definition, not in each instance: the old definition stays the one of its name, so the file saved later is whole.
- A trial build decides, as for an agent's `defineModel`; a definition that contains itself is found by its names, because saved settings can make such an instance finite.
- What came with a left-out subcircuit from a JSON file (diode, transistor, logic models) goes back too, unless a taken one uses it.
- The trial puts back the values of the circuit's models and the session-wide display flags of transistors; the trial of an agent's `defineModel` and an agent rollback now do so for bipolar transistors too. For background tabs the flags have to be per tab: TD_20261225_143500_display-flags-per-tab.
- "Create Subcircuit" needs no check: it already gives the subcircuit inside another name (`si-two-2`).

## Progress

- [x] Code, specification
- [x] Live checks: `subcircuit_inner` (`broken_*` and others, 13 new), 12 neighbours (6 of them on the final build)
- [x] Review by a clean subagent: round 1 FAIL (the trial switched the circles of transistors off; diode, transistor and logic models that came with a left-out subcircuit stayed), round 2 FAIL (the flags put back in DocumentScope lost a choice of the user: taken back, a record of its own); no third round; commit
- Not checked: NW.js, `history_marks` in a full run, unit tests (their code is not touched)
- Left out, a record of its own: a whole file with such a definition (TD_20261225_143600_broken-definition-in-file)

## Current Work Item

**Next:** none

## Activity

- 2026-12-25 14:22 `main` — started; the defect reproduced
- 2026-12-25 14:36 `main` — review findings fixed, committed
