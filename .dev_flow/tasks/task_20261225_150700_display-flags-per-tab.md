# Each tab has its own look of transistors, a definition keeps its models

**Task ID:** task_20261225_150700_display-flags-per-tab
**Status:** `done`
**Started:** 2026-12-25 15:07
**Last updated:** 2026-12-25 15:17
**Autonomy:** full — "Продовжуй наступні задачі в автономному режимі, але перед початком кожної стискай контекст"
**Source:** TD_20261225_143500_display-flags-per-tab, TD_20261225_150500_definition-only-model
**Contracts:** [SP_ETR_02_05](../../docs/elements-transistors.sp.md#SP_ETR_02_05), [SP_ELB_02_06](../../docs/element-base.sp.md#SP_ELB_02_06) "The models a definition names"

## Problem

- The circle of transistors and the symbol of MOSFETs were static fields. An agent's load into a background tab changed the circles of the visible one, a new tab those of the old one; a MOSFET choice in a dialog was lost while another tab was shown.
- Found with it: a transistor inside a subcircuit took the circles off the whole circuit, a JFET of a hand-written line the digital symbol off the MOSFETs, and a circuit opened from JSON lost its look.
- A text file lost a model that only the definition of a subcircuit names while its instances have another one.

## Decisions

- The flags stand in the document (`CircuitDocument.symbolFlags`), so nothing is swapped when tabs change.
- A new tab starts with the default look; before, it took the one used last in any tab.
- A paste keeps the look of a circuit that has such elements: now that tabs differ, a pasted transistor would restyle the target.
- New content starts with the default look, not with that of the circuit before it in the tab.
- A choice in a dialog goes to all elements of the circuit at once: a hidden tab is not drawn, and a save writes the flags of each element.
- Content that an agent imports without flags has the default look, as each of its elements has.

## Progress

- [x] Code, specification
- [x] Live checks: `symbol_look` (new, 11 checks), `subcircuit_inner` (`brokenFileModel` with sound definitions)
- `agent_models` failed `list_order` after `subcircuit_inner`: the check did not know that a document's own models follow those of the session; corrected
- Not checked: NW.js, unit tests (their code is not touched)
- [x] Review by a clean subagent: round 1 FAIL (a choice for a hidden tab reached only the edited element; optional: new content kept the look of the circuit before it, two comments), all fixed; round 2 PASS; commit

## Current Work Item

**Next:** none

## Activity

- 2026-12-25 15:07 `main` — started; both defects reproduced
- 2026-12-25 15:17 `main` — review findings fixed, committed
