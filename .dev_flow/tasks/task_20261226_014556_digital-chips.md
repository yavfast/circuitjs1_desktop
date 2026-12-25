# More digital chips

**Task ID:** task_20261226_014556_digital-chips
**Status:** `done`
**Started:** 2026-12-26 01:45
**Last updated:** 2026-12-26 01:58
**Autonomy:** full — «Продовжуй далі в автономному режимі. Роби все, що вважаєш за потрібне у цьому проєкті.»
**Source:** TD_20261224_093025_digital-chips; upstream `81428bd2` (ROM), `752723b6` (74177, 74192/74193, 74157)
**Contracts:** SP_ECH_01_03, SP_ECH_01_04, SP_ECH_01_07, SP_ECH_02_03, SP_ELS_02_08

## Problem

Files of Falstad's program with a ROM, a 74177, a 74192/74193 or a 74157 lost these chips, and the menu had none of them.

## Decisions

- The pins have the order of Falstad's program, so that subcircuits of its files fit.
- The first level of a clock of the 74193 after a load or a reset is no edge: its clocks rest high, and Falstad's program begins every run with a false count.
- A disabled output of a memory is pulled down to ground, as upstream does since `81428bd2`; before, a free pin showed the data through 1e8 ohm.
- Buses, the instruction display and the examples with a processor that need them are left out (record `buses`).
- An example of our own: a sine wave out of a ROM.

## Progress

- [x] Elements, formats, XML, menu, texts, documents, example
- [x] Live scenario `digital_chips`: 20 checks; three recorded runs of Falstad's program in `falstad_curves`
- [x] Neighbours: xml_import, falstad_curves 51, element_defects, reset_repeats, state_after_load, chip_sampling, agent_docs, agent_edit, agent_catalogue, geom_posts, pin_names, rotate_parts, mirrored_parts, history_steps, json_models, solver corpus (335 examples, same results), unit tests
- [x] Review by a clean subagent: passed in one round; fixed: a memory cell could be lost when its drivers let go shortly before the end of a write; notes of the documents; commit

## Current Work Item

**Next:** none

## Activity

- 2026-12-26 01:45 — implemented and checked; not run in NW.js
- 2026-12-26 01:58 `main` — review findings fixed, committed
