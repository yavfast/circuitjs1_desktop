# A file with a damaged subcircuit definition loses nothing

**Task ID:** task_20261225_143900_broken-definition-in-file
**Status:** `done`
**Started:** 2026-12-25 14:39
**Last updated:** 2026-12-25 14:59
**Autonomy:** full — "Продовжуй наступні задачі в автономному режимі, але перед початком кожної стискай контекст"
**Source:** TD_20261225_143600_broken-definition-in-file
**Contracts:** [SP_ELB_02_06](../../docs/element-base.sp.md#SP_ELB_02_06) "A definition that cannot be built", "In a file"

## Problem

A text file with a subcircuit definition that cannot be built opened without its instances and without the definition, and nothing told the person; a file saved over it lost both. With the definition after the element the box stayed, but the definition was lost and the warning called it missing. Reproduced for a definition that names itself, a pin on a node no part uses, an unknown element class, and fewer settings than parts.

## Decisions

- The element keeps its place as one without a definition does: the same box, no pins, its line written back as read. The definition is written back too, with the models it uses.
- The innermost instance that has the fault stays without parts, so a subcircuit around it goes on working. In a cycle it is the outermost element of the cycle.
- The warning has a text of its own: "is missing" would send the person to look for a definition that the file has.
- A trial build ("Import subcircuits only", an agent's `defineModel`) still fails as a whole.
- An agent cannot choose such a subcircuit in `applyEdits`; `importCircuit` refuses content that has one.
- JSON keeps no settings of such an instance, as for a missing definition; one that works by its own settings comes back from JSON without parts.
- After two definitions changed places in one import, the old one may not build any more: the instance takes the settings of the new definition.

## Progress

- [x] Code, specification
- [x] Live checks: `subcircuit_inner` (15 new, `brokenFile*` and `changedWaits`), 13 neighbours; unit tests
- `agent_defects` fails `flagsStable` after `agent_edit`, `saved_pins` and `paste`, also on a build from before this change; alone it passes (TD_20261225_143500_display-flags-per-tab)
- Not checked: NW.js
- Left out, a record of its own: a healthy instance does not write a model that only its definition names (TD_20261225_150500_definition-only-model)
- [x] Review by a clean subagent: round 1 FAIL (no JSON export of an instance that only its own settings can build; a model named only by those settings was lost), round 2 FAIL (one regression: settings that wait for a fitting definition were overwritten), fixed as proposed and covered by a check; no third round; commit

## Current Work Item

**Next:** none

## Activity

- 2026-12-25 14:39 `main` — started; the defect reproduced
- 2026-12-25 14:59 `main` — review findings fixed, committed
