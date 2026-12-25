# Attempts count once, JSON writes every pin

**Task ID:** task_20261225_135500_attempts-count-once
**Status:** `done`
**Started:** 2026-12-25 13:55
**Last updated:** 2026-12-25 14:15
**Autonomy:** full — "Продовжуй наступні задачі в автономному режимі, але перед початком кожної стискай контекст"
**Source:** TD_20261225_133000_attempts-count-twice, TD_20261225_124000_same-pin-names
**Contracts:** [SP_ELC_02_06](../../docs/elements-logic-combinational.sp.md#SP_ELC_02_06), [SP_IOF_02_03](../../docs/io-framework.sp.md#SP_IOF_02_03)

## Problem

- With the adaptive time step an attempt that did not converge had advanced the heat of a fuse and of a motor protection switch, the temperature of a lamp, the width of a memristor, the frequency and the phase of a sweep; the next attempt did it again. Reproduced: 4 to 5 % too much over 0.5 ms with one such event.
- A 555 timer with reset tied to the trigger lost its start when the first attempt of that step failed. Reproduced.
- A conducting thyristor was turned off by an iteration that was given up. Found in the review, reproduced.
- By reading, the same kind: a Schmitt trigger kept a level, and a delay buffer an end of the delay, of an iteration that was given up.
- The JSON export wrote one of two pins of the same name: D, JK and T flip-flops, latch, monostable, VCO (of the 143 types with their default settings).

## Decisions

- `CircuitElm.stepFailed()` puts back the values of the last finished step, as in task_20261225_122500_reactive-first-step.
- JSON: the keys the state already had (`Q_3`), for `pins` and `connected_to` too. A file written before is read as before.

## Progress

- [x] Code, specification
- [x] Live checks: `state_after_load` (`attempts`, `pinNames`; the 555 one fails with the fix switched off), 11 neighbours; `solver_corpus` strict, 328 examples: only `grid2.txt`, as before
- [x] Review by a clean subagent: PASS, three optional findings (a thyristor turned off by an iteration that was given up, a key that could collide, the register), all taken over; the thyristor is checked live, not reviewed again; commit
- Not checked: NW.js, unit tests (their code is not touched), a Schmitt trigger and a delay buffer in a step that is tried again (by reading)

## Current Work Item

**Next:** none

## Activity

- 2026-12-25 13:55 `main` — started; TD_20261223_153334_save-to-open-file, planned before it, was already done
- 2026-12-25 14:15 `main` — review findings fixed, committed
