# Options of logic elements

**Task ID:** task_20261226_001836_logic-options
**Status:** `done`
**Started:** 2026-12-26 00:02
**Last updated:** 2026-12-26 00:28
**Autonomy:** full — "Продовжуй далі в автономному режимі. Роби все, що вважаєш за потрібне у цьому проєкті."
**Source:** TD_20261224_093025_logic-options
**Contracts:** [SP_ELC_02_07](../../docs/elements-logic-combinational.sp.md#SP_ELC_02_07), [SP_ELC_02_08](../../docs/elements-logic-combinational.sp.md#SP_ELC_02_08), [SP_ELS_02_02](../../docs/elements-logic-sequential.sp.md#SP_ELS_02_02), [SP_ECH_01_03](../../docs/elements-chips.sp.md#SP_ECH_01_03)

## Problem

Falstad's program got options of logic elements that this one did not have: an XNOR gate, a delay of gates, De Morgan symbols, set, reset and enable pins of a latch, decoders for 14 and 16 segments, a demultiplexer as a 74139, a monostable started by a falling edge. Such elements of its XML files were left out or lost the option.

## Decisions

- XNOR has the number 439: Falstad's 431 is a controlled source here. His files with XNOR are XML and name it by its tag.
- The delay is worked out between the steps, not inside the iterations as upstream: the output is a known source during a step, so a ring of gates needs no convergence.
- De Morgan and "Invert Inputs" may be used together (upstream: one of them); the IEC text changes with the body.
- An output of a latch that is off has 100 MΩ to ground and nothing to its source, so a pin that nothing drives reads 0.
- The number of segments is in the flags: the outputs at the end of the line leave no place for another token.
- Upstream's buses (demultiplexer, latch) are not part of this task.

## Progress

- [x] Code, texts in Ukrainian and Russian, documents; codes of the OR and NAND gates in the manual were swapped
- [x] Live scenario `logic_options`: 22 checks, 19 of the first 21 fail on the build before; 16 neighbours, the solver corpus and the unit tests pass
- [x] Review by a clean subagent: passed in one round; a shorter delay now counts for a change on its way, two translations and two wordings added; commit
- Not checked: NW.js

## Current Work Item

**Next:** none

## Activity

- 2026-12-26 00:18: written, checked, sent to review
- 2026-12-26 00:28 `main` — review findings fixed, committed
