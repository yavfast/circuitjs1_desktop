# Task: Dialogs drop what the user typed

> **Task ID:** `task_20261224_153357_edit-dialog-input`
> **Created:** 2026-12-24 15:33
> **Last updated:** 2026-12-24 16:08
> **Status:** `done`
> **Contributors:** `main`
> **Autonomy:** `full — "Продовжуй наступні задачі в автономному режимі, але перед початком кожної стискай контекст"`
> **Decision zone:** `concept` — always the developer's

## Current Work Item

| Field | Value |
|-------|-------|
| **Document** | `code` — [SP_EIC_02_02](../../docs/edit-info-contract.sp.md#SP_EIC_02_02) |
| **Pipeline phase** | `review` |
| **Stage** | `working` |
| **Traceable ID** | `C_EIC` / `SP_EIC` |
| **Ticket** | n/a |

## Intent

- **Goal (why):** what the user types in a dialog takes effect or is explained
- **Target state:** every usual form of a number is read; unreadable and refused values are told and keep the dialog open
- **Expected result:** the cases below hold; dialogs without a problem work as before

## Description

Carries out [TD_20261224_093025_edit-dialog-input](../todos/upstream-fixes.md#td_20261224_093025_edit-dialog-input--dialogs-drop-what-the-user-typed), all five rows, and two defects found on the way (the decimal comma, the untouched list).

## Reproduced on eaad64b in the browser, then fixed

| Case | Before | After |
|---|---|---|
| `4.416e-8` | ignored, the old value stays | read |
| `3,3k`, `0,047` | 33 kΩ, 47: the comma is dropped | 3.3 kΩ, 0.047; `1,000` stays 1000 |
| `abc`, an empty box, `1e999` | ignored, the dialog closes | told, the dialog stays with the text |
| Inductance 0, 3.7 bits | ignored; 3 bits | told, the box shows the value in force |
| `5rms` for a triangle, a square, a pulse | 5·√2 for all, also for D/C and the offset | 5·√3, 5, 5/√duty; refused where it has no meaning |
| MOSFET, "Show Bulk" off | "Digital Symbol" gets the state of the body diode | stays as it was |
| OK for a Zener diode with the model `default` | the model becomes the first one of the list | stays |
| Context menu of an element or a scope at the bottom or right edge | partly outside the window | moved inside |

## Decisions

- `resolved (delegated)` — refused values are found by reading the row again after the edit, not by a rule in each element (upstream added checks to about 30 elements): one place, and it holds for every element.
- `resolved (delegated)` — numbers are read by the existing `UnitValues` of the agent API with the habits of typing added; units are accepted.
- `resolved (delegated)` — an unreadable number holds back all rows (upstream applies the rows above it): Cancel must leave nothing behind, above all in the dialog of a shared model.
- `resolved (delegated)` — a single comma is a decimal one unless it separates a full group of three digits.
- The developer, 2026-12-24: «Округлення номіналів - це нормально. У реальних компонентів це нормально» — rounding is no defect: the check for exact values was removed and a difference within 0.1 % gives no message.
- Left out: the scope properties dialog still ignores what it cannot read (it applies while closing).

## Progress

- [x] Facts and reproduction
- [x] Contract: SP_EIC_02_02–02_04, 02_07; SP_WFM_02_02; SP_MEN_02_04
- [x] Code, unit test, live scenario `dialog_input`
- [x] Neighbouring scenarios
- [x] Review by a clean-context subagent: FAIL (ticking a slider emptied the slider dialog; a Schmitt trigger lost its lower threshold; a refused OK and Cancel left changes in a shared model), then FAIL on two small points (ohms in the resistor, the scope menu 14 px too low at the right edge); all fixed and covered by the scenario, the last two checked by the scenario only
- [x] Commit

**Next:** none

## Checks

- `dialog_input` (new): 48 checks, most of them fail on eaad64b; all pass on the new build. `UnitValuesTest` (new) and the other unit tests pass.
- Number rows of 173 element types: a message only for values the element refused or changed.
- 13 neighbouring scenarios: `sliders`, `source_frequency`, `undo`, `draw_failures`, `mouse_gestures`, `saved_pins`, `model_tiers`, `json_models`, `agent_catalogue`, `agent_edit`, `newton_convergence`, `subcircuit_inner`, `chip_sampling`.
- No solver code changed: the example corpus was not run. Not run in NW.js; `target/site` is not rebuilt.

## Noticed, not changed

- An RMS value typed for a pulse together with a new duty cycle is converted with the old one; the same before.
- A variable rail with limits 0..5 set to 10..20 in one edit ends as 5..20 (its two rows are swapped one by one); now this is told.
- OK in a dialog while another tab is active marks that tab as changed and analyses it, not the document of the dialog (only the agent API can switch tabs then); the same before: TD_20261224_160500_dialog-other-tab.
- `1e9` typed as a number of inputs makes the page hang (the element builds that many pins); the same before.

## Activity

- 15:33 — `main`: started
- 15:49 — `main`: code done, review started
- 16:08 — `main`: review done, committed
