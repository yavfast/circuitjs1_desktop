# A subcircuit whose inner subcircuit has other pins stops the simulation

**Task ID:** task_20261225_104500_inner-pin-count
**Status:** `done`
**Started:** 2026-12-25 10:45
**Last updated:** 2026-12-25 10:44
**Autonomy:** full — "Продовжуй наступні задачі в автономному режимі, але перед початком кожної стискай контекст"
**Source:** TD_20261225_104000_inner-pin-count
**Contracts:** [SP_ELB_02_06](../../docs/element-base.sp.md#SP_ELB_02_06) "Settings that do not fit", "Pins that do not fit", [SP_NET_02_04](../../docs/netlist-graph.sp.md#SP_NET_02_04), [SP_AGA_03_04](../../docs/agent-api.sp.md#SP_AGA_03_04)

## Goal

Replacing a subcircuit that another one uses never stops the simulation, drops an element or gives a part a value of another one in silence.

## Cause

`CompositeElm.connectParts` matched the node list with the parts without comparing the number of pins:

- fewer pins than listed: `stamp` failed with an exception;
- more pins than listed: the node of the extra pin stayed 0, so the pin was on ground in silence.

Found on the way: the outer definition still holds settings of the old inner parts. Too few of them broke the outer element, which was then lost when the saved file was opened; with too many, the first value went to the wrong part (a resistor of 500 Ohm became 1 Ohm).

## Decisions (resolved, delegated)

- **Pins are matched in order.** The definition of the outer one knows no names of the inner pins.
- **Open pins are tied through 100 MOhm**, as those of an instance without a definition.
- **A warning, not a stop:** the rest of the circuit works.
- **Settings are taken only when their number is that of the parts.** The text names no class of a part, so settings of as many parts of other kinds are not recognized: accepted limit.
- **An agent's import refuses** a line whose settings do not fit (`invalid_value`); a load by the person keeps the element and tells it.

## Progress

- [x] Specification
- [x] Code
- [x] Live: `subcircuit_inner` (misfit*, unfit*), neighbours; 61 circuits with composites, 39 subcircuit instances: no false message
- [x] Review by a clean subagent: round 1 FAIL (1 must-fix, 2 optional), one must-fix and one optional fixed, the misleading extra message of a refused import left; round 2 PASS; commit

## Current Work Item

**Next:** none

## Activity

- 2026-12-25 10:45 `main` — started; the defect reproduced
- 2026-12-25 10:44 `main` — review findings fixed, committed
