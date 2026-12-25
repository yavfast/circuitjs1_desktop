# Motors, latching elements and the 555 timer lose their state after a text load and Undo

**Task ID:** task_20261225_112000_machine-state
**Status:** `done`
**Started:** 2026-12-25 11:20
**Last updated:** 2026-12-25 11:48
**Autonomy:** full — "Продовжуй наступні задачі в автономному режимі, але перед початком кожної стискай контекст"
**Source:** TD_20261225_121500_machine-state
**Contracts:** [SP_ELC_02_06](../../docs/elements-logic-combinational.sp.md#SP_ELC_02_06)

## Goal

After a file is opened, an Undo or a paste, machines and conducting elements go on from the state they had.

## Reproduced on b66af50

| Element | After a load |
|---|---|
| DC motor | stands still, from the text and from JSON (its inductors were not set) |
| Three-phase motor, sweep source, heat of the motor protection switch | text starts anew, JSON goes on |
| Spark gap | off from the text |
| Diac, triac, SCR | off from the text and from JSON: the first step has no currents, so the holding current is "missing" |
| 555 timer with its output high | low, a one-shot pulse is lost: in the first step the reset pin is at 0 V |
| Diac, triac, SCR and Reset | stay on after Reset (stale currents) |

## Decisions (resolved, delegated)

- **State at the end of the text line**, as for logic. A conducting element writes one `1` instead of its current: it keeps its state for the first step and has real currents from the second one on.
- **Wider than the record:** SCR, triac, sweep source, the 555 output; the DC motor and the diac in JSON; Reset of diac, triac and SCR.
- **Waves of a transmission line stay out of the text:** 2000 numbers for a new line, in every file, link and undo step, against a settling time of a few delays.
- **A load drops the solver's voltages** (`resetSolverState`): a first step that is retried took those of the circuit before it. A load or a reset from the `ontimestep` hook therefore ends the step loop.
- **The lamp** no longer cools by one step on every load.
- **Left out, a record of its own:** controlled sources whose expression reads earlier values.

## Progress

- [x] Specification
- [x] Code
- [x] Live: `state_after_load` (new `machinesGoOn`, `latchedReset`), neighbours, `solver_corpus` strict on 34 touched examples
- [x] Review by a clean subagent: round 1 FAIL (a sweep saved on the step where it turns started anew; stale voltages of the previous circuit in a retried first step), round 2 FAIL (a load from the ontimestep hook stopped with an error); all fixed and covered by checks except the retried first step, which the reviewer checked; no third round; commit

## Current Work Item

**Next:** none

## Activity

- 2026-12-25 11:20 `main` — started; the defects reproduced
- 2026-12-25 11:48 `main` — review findings fixed, committed
