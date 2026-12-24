# Task: Small defects of single elements

> **Task ID:** `task_20261224_161000_element-defects`
> **Created:** 2026-12-24 16:10
> **Last updated:** 2026-12-24 16:27
> **Status:** `done`
> **Contributors:** `main`
> **Autonomy:** `full — "Продовжуй наступні задачі в автономному режимі, але перед початком кожної стискай контекст"`
> **Decision zone:** `concept` — always the developer's

## Current Work Item

| Field | Value |
|-------|-------|
| **Document** | `code` — [SP_ECH_01_04](../../docs/elements-chips.sp.md#SP_ECH_01_04) |
| **Pipeline phase** | `review` |
| **Stage** | `working` |
| **Traceable ID** | `C_ECH` / `SP_ECH`, `SP_EDS`, `SP_EEM`, `SP_EIO`, `SP_ESW`, `SP_EOA` |
| **Ticket** | n/a |

## Intent

- **Goal (why):** single elements work as they are drawn and keep what the user gave them
- **Target state:** the rows of the record are fixed, with the defects of the same elements found on the way
- **Expected result:** the cases below hold; the examples give the same results as before

## Description

Carries out [TD_20261224_093025_element-defects](../todos/upstream-fixes.md#td_20261224_093025_element-defects--small-defects-of-single-elements), all rows but the DPDT one (done before), and four defects found on the way (the last four rows).

## Reproduced on 9ee8484 in the browser, then fixed

| Case | Before | After |
|---|---|---|
| SRAM with a logic voltage of 3.3 V | outputs 5 V | 3.3 V |
| SRAM contents `4: 7 FF 9`, `4 7`, `2: -5` | the rest of the line is lost, or all; `-5` breaks the file | told, the contents stay |
| A binary file into 12 data bits | a byte per value | two bytes per value, the high one first |
| The matrix is stamped again while a three-phase motor runs | currents 240 A → 0 | stay |
| An optocoupler after a diode with another model | takes that model | `default` |
| LED array | fades by 1 % per frame, also when stopped; Reset leaves it lit | 30 ms of simulated time; Reset clears it |
| Decimal display with 16 bits | 65535 runs over the chip edge and the labels | fits beside the labels |
| Data input with an empty file | exception in the step | told, 0 V |
| Old op-amp line without a gain | gain 0 | 100000 |
| Drag of a tapped transformer of 32 px | jumps to 64 px | keeps its size |
| Analog switch drawn before the first step | the current dots stand still for good | move |
| **Optocoupler** | cannot be placed or loaded at all (our refactoring: `setPosition` lost its `setPoints`) | works, text, JSON and flips |
| **SRAM saved as JSON** | the contents are lost | property `contents` |
| **OK without a change** | clears the state of 14 kinds of chips (counters, flip-flops, displays, ...) | keeps it |
| **OK in the dialog of an SRAM** the circuit writes to meanwhile | the memory goes back to what it was at the opening | keeps what was written |

## Decisions

- `resolved (delegated)` — an unchanged number or checkbox is skipped in `ChipElm.setEditValue`, for all chips at once (upstream did it for the decimal display only).
- `resolved (delegated)` — parts of a built-in subcircuit are constructed with the initial `LastUsedValues`, not only the diode of the optocoupler. The model stays `default`: the better LED model of upstream would change saved circuits and needs a new field.
- `resolved (delegated)` — the decimal display moves and shrinks the number; the chip does not get wider as upstream (no new flag, no change of saved circuits).
- `resolved (delegated)` — the LED array shows the largest current since the last frame, so a scanned array does not flicker; upstream samples one moment.
- `resolved (delegated)` — a lone last byte of a file is kept as a high byte; upstream drops it.

## Progress

- [x] Facts and reproduction
- [x] Contracts: SP_ECH_01_04, 03_01; SP_EDS_02_03, 02_04; SP_EEM_02_03; SP_EIO_03_01, 05_04; SP_ESW_02_03; SP_EIC_01
- [x] Code, live scenario `element_defects`
- [x] Neighbouring scenarios
- [x] Review by a clean-context subagent: PASS with two points to mend: OK in the dialog of an SRAM wrote back the contents of the moment it was opened; two documents still spoke of one byte per value. Both fixed, the first covered by the scenario (no second round)
- [x] Commit

**Next:** none

## Checks

- `element_defects` (new): 17 checks, 15 of them fail on 9ee8484; all pass on the new build.
- 11 neighbouring scenarios: `dialog_input`, `subcircuit_inner`, `saved_pins`, `state_after_load`, `chip_sampling`, `agent_catalogue`, `agent_edit`, `json_models`, `sliders`, `undo`, `draw_failures`. After the review `dialog_input`, `agent_catalogue`, `json_models`, `undo` and `draw_failures` ran again.
- 327 examples: the same results; every element type and example through text and JSON: the same pins as before. `roundtrip` fails with the same numbers as on 9ee8484.
- Not run in NW.js; `target/site` is not rebuilt.

## Noticed, not changed

- Data bits typed but not applied are dropped when a file is loaded into an SRAM, and the file is read with the old number of bits; the same before.
- An address outside the memory is accepted in the contents and dropped; the same before.
- The minimum size of a small tapped transformer follows its present size: within one drag it can only grow.

## Activity

- 16:10 — `main`: started
- 16:21 — `main`: code done, review started
- 16:27 — `main`: review done, committed
