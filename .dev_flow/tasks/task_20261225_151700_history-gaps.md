# Every edit is a history step, an action without a change is none

**Task ID:** task_20261225_151700_history-gaps
**Status:** `done`
**Started:** 2026-12-25 15:17
**Last updated:** 2026-12-25 15:35
**Autonomy:** full — "Продовжуй наступні задачі в автономному режимі, але перед початком кожної стискай контекст"
**Source:** TD_20261224_084500_history-gaps
**Contracts:** [SP_UND_02_07](../../docs/commands-undo.sp.md#SP_UND_02_07)

## Problem

Reproduced on the build before, circuit running (16 of 23 checks of `history_steps` failed):

- A slider, the bar of the time step, Scope Properties and Stack All had no step of their own.
- The dialogs of properties, sliders and Other Options, the wheel values of a resistor and Delete without a target left an empty step.
- Scope Properties did not set the modified mark; neither did a checkbox of the properties dialog when the dialog was then cancelled.

## Decisions

- The circuit is compared right before and after the action (`UndoManager.edit`), so no edit path has to tell whether it changed something, and the running simulation does not count.
- A dialog is one step however often Apply is pressed; a drag of a slider is one step, clicks less than a second apart too.
- A switch stays without a step: it operates the circuit (SP_UND_05_03, decided 2026-12-24).
- Display settings and the speed bars do not set the modified mark, as zoom and pan do not: looking at a circuit must not ask to save it.

- Apply and OK no longer mark the circuit by themselves: only a changed circuit does.
- Closing Scope Properties cancels an agent run, also without a change (stated in SP_AGA_04_02).

## Progress

- [x] Code, specification
- [x] Live scenario `history_steps`, neighbours
- [x] Review by a clean subagent: round 1 FAIL (the pin layout of a subcircuit had lost its step, Enter in Scope Properties made none, OK without a change set the modified mark), round 2 PASS with one optional finding, fixed after it; commit
- Not checked: NW.js, touch input, a very large circuit, unit tests (their code is not touched)

## Found beside it

- TD_20261225_153500_undo-display-settings: an Undo puts back the display items and the speed bars.

## Current Work Item

**Next:** none

## Activity

- 2026-12-25 15:17 `main` — started; the defects reproduced
- 2026-12-25 15:35 `main` — review findings fixed, committed
