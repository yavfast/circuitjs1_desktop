# What still slowed an agent down

**Task ID:** task_20261226_190000_agent-friction-rest
**Status:** `done`
**Started:** 2026-12-26 12:10
**Last updated:** 2026-12-26 13:16
**Autonomy:** full — «Продовжуй далі в автономному режимі. Роби все, що вважаєш за потрібне у цьому проєкті.»; this task: «Ок. ПРодовжуй» (to «Починати з решти покращень для ШІ-агентів?»)
**Source:** TD_20261226_170000_agent-friction-rest
**Contracts:** [SP_AGA](../../docs/agent-api.sp.md) §01_06, §01_09, §02_04, §02_05, §02_10, §02_14, §03_02, §03_05, [SP_ELB_02_06](../../docs/element-base.sp.md#SP_ELB_02_06), [SP_MCP](../../docs/mcp-server.sp.md)

## Problem

A stage without a bias raised no issue, a subcircuit was a black box with pins `pin1`…, its box cut the names, answers repeated what the agent knew, and an example went through the agent twice.

## Decisions

- The pins of a subcircuit get the names of its labels in every answer; `pin<k>` is accepted for the k-th post, so what was written for an older version goes on working. Files keep `pin1`….
- A part inside is named as a saved scope names it (`part`: numbers inward); `parts` appear only for elements asked by `ids` at full detail, so a whole circuit does not grow.
- `no_dc_path` asks an element which of its posts set no level themselves (`CircuitElm.needsBias`) and joins the rest by direct current: `passesDirectCurrent` and `leadsDirectCurrentToGround`, apart from `getConnection` and `hasGroundConnection`, which the solver goes by. Switches count as closed, a capacitor inside a subcircuit as open. None of the 406 examples raises it.
- Short answers are the default of an edit (`detail: "concise"`); the series of a run stay unless `maxPoints: 0`.
- `openExample` belongs to the Agent API, not to the MCP server alone: it loads as `openFile` does, with no undo entry and no modified flag for a new document.
- The width of a box is estimated, not measured: the same definition everywhere (create-only names compare whole model lines).
- Samples one step late: the label is right, a source takes its value at the start of a step. Described, not changed: scopes show the same.

## Progress

- [x] Spec, code, MCP schemas and texts, skill (toolsVersion 1.6)
- [x] Live scenario `agent_inside` (26 checks, also in NW.js), neighbours, unit tests
- [x] Review by a clean subagent: three rounds, findings fixed; commit

## Current Work Item

**Next:** none

## Activity

- 2026-12-26 13:40 `main` — review in three rounds, all findings fixed: false `no_dc_path` behind CC2, TimeDelayRelay, VCO and the discharge pin of a 555; frequencies of Antenna, ExternalVoltage, AudioInput, DataInput; a fractional pin number; the title of a one-row subcircuit; ways of a direct current kept after a change of the definition. The last one was checked by the script of the reviewer and the check `swapped`, without a fourth round
- 2026-12-26 13:00 `main` — code, scenario and documents done
