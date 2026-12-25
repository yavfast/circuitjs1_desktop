# Controlled sources that read earlier values start anew after a load and Undo

**Task ID:** task_20261225_120000_expression-state
**Status:** `done`
**Started:** 2026-12-25 11:50
**Last updated:** 2026-12-25 12:11
**Autonomy:** full — "Продовжуй наступні задачі в автономному режимі, але перед початком кожної стискай контекст"
**Source:** TD_20261225_113500_expression-state
**Contracts:** [SP_EXP_02_09](../../docs/expression-engine.sp.md#SP_EXP_02_09)

## Goal

After a file is opened, an Undo or a paste, a source with `lastoutput`, `lasta` or a rate in its expression goes on from its last step.

## Reproduced on 560375a

All six kinds of sources, text and JSON alike: a rate gives one false step (4.1 V became 1812 V, 41 V became -81873 V), `lastoutput` counts from 0.

## Decisions (resolved, delegated)

- **Only what is read:** the last output, inputs and named quantities, and only for an expression that reads an earlier step. Other sources and files stay as they were.
- **`?` in the text, `null` in JSON** for a name without a last value yet, so that an edit of a standing circuit gives no false rate after a load either.
- **Left out, a record of its own:** a trapezoidal capacitor or inductor takes half of its change in the first step after a load, because the text and JSON have only one of its two values. A rate of its voltage is half as large in that step.

## Progress

- [x] Specification
- [x] Code
- [x] Live: `state_after_load` (new `sourcesGoOn`), nine neighbours, unit tests
- [x] Review by a clean subagent: round 1 FAIL (a current source without a current path lost its loaded state), round 2: the code is right, one new live check proved nothing (a missing backslash); fixed, and the check now asks for an output, which found one more empty case; no third round; commit

## Current Work Item

**Next:** none

## Activity

- 2026-12-25 11:50 `main` — started; the defect reproduced
- 2026-12-25 12:11 `main` — review findings fixed, committed
