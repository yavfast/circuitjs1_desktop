# Task: Pins of a saved circuit move off their wires

> **Task ID:** `task_20261224_133457_json-small-parts`
> **Created:** 2026-12-24 13:34
> **Last updated:** 2026-12-24 14:18
> **Status:** `done`
> **Contributors:** `main`
> **Autonomy:** `full — "Продовжуй наступні задачі в автономному режимі, але перед початком кожної стискай контекст"`
> **Decision zone:** `concept` — always the developer's

## Current Work Item

| Field | Value |
|-------|-------|
| **Document** | `code` — [SP_ELB_01_05](../../docs/element-base.sp.md#SP_ELB_01_05), [SP_ELB_02_05](../../docs/element-base.sp.md#SP_ELB_02_05) |
| **Pipeline phase** | `review` |
| **Stage** | `working` |
| **Traceable ID** | `C_ELB` / `SP_ELB`, `SP_IOF`, `SP_AGA` |
| **Ticket** | n/a |

**Next:** none

## Intent

- **Goal (why):** a circuit that is saved and opened again works as before
- **Target state:** every pin comes back where it was, from text, JSON and Undo
- **Expected result:** the cases below hold over all examples

## Description

Carries out TD_20261224_123500_json-small-parts. The record named small gates and op-amps in JSON; a probe over 335 examples and every element type with every flag found more of the same defect, partly in the **text** format.

## Reproduced on f07bb19, then fixed

| What moved | Where | Cause |
|---|---|---|
| Wiper of a potentiometer (13 in the examples), gate of an SCR and a triac | text, JSON, Undo, a move | `setPoints()` replaced the stored end by the drawn one (refactoring `dde7f33`); the original kept it |
| Inputs of small gates and op-amps (116 in the examples) | JSON | the size was not restored from `FLAG_SMALL` |
| Second winding of a transformer (`tesla.txt`) | JSON | the distance was always 32 px |
| Custom logic chip (`ledarray.txt`) | JSON | the start was looked up under the pin names of the default model |
| Windings of a custom transformer whose height was changed | JSON | the height was always the default one |
| Subcircuits and transformers in JSON with the pins in another order | JSON | the same lookup, or none |
| Poles of a relay above four | JSON | cut to four; the dialog and text allow more |

34 of 335 examples changed on f07bb19, none now.

## Decisions

- `resolved (delegated)` — all of them in one task: the user sees one defect, and the first one loses data in the default format.
- `resolved (delegated)` — JSON written before this fix has no `_endpoint` but has the drawn third pin: the end is derived from it. A text file saved by the versions with the defect has lost the place of the wiper; nothing in the file tells it.
- `resolved (delegated)` — the agent's `end` beside the axis of a potentiometer, SCR or triac is kept and places the third pin; before, it was replaced with `value_adjusted`.

- `resolved (delegated)` — a drag of a whole joint (Ctrl, then Shift) finds the joint by the drawn ends, once in a gesture: with the stored end kept, the old search lost potentiometers and SCRs.

## Checks

- `saved_pins` (new): fails on f07bb19 in seven checks, passes now. The probe over 335 examples and every element type with every flag: no pin moves; what is left are parameters the dialogs refuse (a counter of 1 bit, a multiplexer of 7 select bits).
- `solver_corpus`, 327 examples: unchanged. `undo`, `paste`, `sliders`, `agent_edit`, `agent_axis`, `agent_overlap`, `agent_catalogue`, `agent_connect`, `agent_history`, `verify_defects`, `agent_defects`, `json_models`, `pin_names`, `geom_posts`, `xfmr_draw`, `loadstate`, `state_after_load` and 51 unit tests pass. `verify_defects` now expects the end of a potentiometer beside its axis to be kept.
- `roundtrip` and `textfid` still fail for other known reasons (bounds before the first drawing, order of lines, rounded values).
- Not run in NW.js; `target/site` is not rebuilt.

## Progress

- [x] Reproduced
- [x] Code, scenario, documents
- [x] Review by a clean-context subagent: round 1 FAIL (old JSON could move the second pin; a joint drag left the potentiometer behind), round 2 FAIL (the same drag over more than two cells), round 3 PASS
- [x] Commit
- 14:18 — `main`: review done, committed
