# Task: Changing the frequency of a source makes the waveform jump

> **Task ID:** `task_20261224_132307_source-frequency`
> **Created:** 2026-12-24 13:23
> **Last updated:** 2026-12-24 13:34
> **Status:** `done`
> **Contributors:** `main`
> **Autonomy:** `full — "Продовжуй наступні задачі в автономному режимі, але перед початком кожної стискай контекст"`
> **Decision zone:** `concept` — always the developer's

## Current Work Item

| Field | Value |
|-------|-------|
| **Document** | `code` — [SP_WFM_03_04](../../docs/waveforms.sp.md#SP_WFM_03_04) |
| **Pipeline phase** | `review` |
| **Stage** | `working` |
| **Traceable ID** | `C_WFM` / `SP_WFM`, `SP_ADJ`, `SP_EIC` |
| **Ticket** | n/a |

## Intent

- **Goal (why):** a user tunes a source while the circuit runs and sees the circuit's answer, not a jump of the source
- **Target state:** a frequency change keeps the phase; a frequency too high for the time step is not taken silently
- **Expected result:** the cases below hold; circuits that are not edited run as before

## Description

Carries out [TD_20261224_093025_source-frequency](../todos/upstream-fixes.md#td_20261224_093025_source-frequency--changing-the-frequency-makes-the-waveform-jump): restores the behavior of `VoltageElm.setEditValue` of the original program (943b76fa), lost when the waveforms became classes.

## Reproduced on db16c23, then fixed

| Case (5 V source) | Before | After |
|---|---|---|
| AC, square, triangle, sawtooth, pulse: 130 → 317 Hz in the dialog | off by 5 to 10 V | goes on, error below 1 µV |
| AC through the agent API; both waves of an AM source; the signal of an FM source (not in the record) | the same jump | goes on |
| AC on a slider, a real drag | 6.5 V in a step | 0.016 V |
| 100 kHz at a time step of 5 µs in the dialog | taken silently | asks; No: 25 kHz, Yes: step 312.5 ns |
| The same on a slider | taken silently | stops at 25 kHz |

## Decisions

- `resolved (delegated)` — a slider stops at the limit without a question: a question in the middle of a drag would come back at every move after No, and a silent shorter step would slow the whole circuit. The value beside the slider shows the frequency in force.
- `resolved (delegated)` — the limit applies only when the frequency is changed by the user; a circuit saved above it opens as it is (the original asked again at every Apply). None of the examples is above the limit.
- `resolved (delegated)` — AM and FM sources keep the phase too; the original did not. The limit does not apply to them, as in the original.
- `resolved (delegated)` — a frequency in the dialog is no longer shown as "rms"; the rest of the "rms" defect stays in TD_20261224_093025_edit-dialog-input.

## Checks

- `source_frequency` (new): fails on db16c23 in ten checks, passes on the new build; covers Undo of the frequency with the time step.
- `solver_corpus`, 327 examples: unchanged. `sliders`, `undo`, `agent_edit`, `agent_catalogue`, `agent_history`, `chip_sampling`, unit tests pass. `roundtrip` fails as before the change (TD_20261224_123500_json-small-parts and other known differences).
- Not run in NW.js; `target/site` is not rebuilt.

## Progress

- [x] Reproduced
- [x] Code, scenario, documents
- [x] Review by a clean-context subagent: PASS with one finding, fixed: a circuit saved above the limit asked about a frequency the user did not edit, because 32.3k read back from the dialog is not exactly 32300
- [x] Commit

**Next:** none

## Activity

- 13:30 — `main`: code, checks and documents done, review started
- 13:34 — `main`: review done, committed
