# Logic elements lose their state after a text load and Undo

**Task ID:** task_20261225_120500_unsaved-state
**Status:** `done`
**Started:** 2026-12-25 12:05
**Last updated:** 2026-12-25 11:21
**Autonomy:** full — "Продовжуй наступні задачі в автономному режимі, але перед початком кожної стискай контекст"
**Source:** TD_20261224_123500_unsaved-state
**Contracts:** [SP_ELC_02_06](../../docs/elements-logic-combinational.sp.md#SP_ELC_02_06), [SP_ELS_02_05](../../docs/elements-logic-sequential.sp.md#SP_ELS_02_05), [SP_ECH_02_03](../../docs/elements-chips.sp.md#SP_ECH_02_03)

## Goal

After a file is opened, an Undo or a paste, logic goes on from the levels it had.

## Reproduced on 1ea4d58

| Element | After a load of the text |
|---|---|
| Schmitt trigger, input between the thresholds | the opposite level, for good; JSON has it wrong for two of four cases |
| Delay buffer | low for the whole delay; JSON switches at once instead of waiting for the rest |
| Sequence generator | text starts from the first bit, JSON counts a false clock edge |
| Monostable, time delay relay | the pulse is lost, the relay is off; JSON makes the pulse too long |
| Inverter, chips without state, tri-state buffer, analog switch, phase comparator | a false level for one step |

## Decisions (resolved, delegated)

- **The state stands at the end of the element's line**, as for MOSFETs: files and Undo have it at once, older versions ignore it. Rejected: a snapshot of the JSON state in every undo step (up to 150 steps of a thousand elements, and files would still lose the state).
- **Nothing is written before the first step**, so that opening and saving a file does not change it.
- **Chips without state leave out one run** instead of saving their inputs too.
- **Switches save nothing**: the solver finds their state in the same step with a few more iterations.
- **Wider than the record:** Schmitt triggers, the delay buffer, the monostable and the time delay relay had a lasting error, not one of a step.
- **Left out, a record of its own:** motors, spark gaps, diacs, transmission lines.

## Progress

- [x] Specification
- [x] Code
- [x] Live: `state_after_load`, neighbours, `solver_corpus` strict on 36 touched examples
- [x] Review by a clean subagent: round 1 FAIL (a Schmitt trigger lost its saved state on open and save), 4 findings fixed; round 2 PASS; commit

## Current Work Item

**Next:** none

## Activity

- 2026-12-25 12:05 `main` — started; the defects reproduced
- 2026-12-25 11:21 `main` — review findings fixed, committed
