# Field-effect transistors closer to real ones

**Task ID:** task_20261226_024926_mosfet-dynamics
**Status:** `done`
**Started:** 2026-12-26 02:42
**Last updated:** 2026-12-26 02:59
**Autonomy:** full — «Продовжуй далі в автономному режимі. Роби все, що вважаєш за потрібне у цьому проєкті.»
**Source:** TD_20261224_093025_device-models, part 2 of 2; upstream `d2530c56`, `404154af`, `2ea89312`
**Contracts:** [SP_ETR_02_07](../../docs/elements-transistors.sp.md#SP_ETR_02_07)

## Problem

A MOSFET had no gate capacitance and no channel-length modulation; both were ignored with a message in a file of Falstad's program.

## Decisions

- Values of the element beside its threshold and beta, not a catalogue of MOSFET models: a new kind of model reaches the agent API, the scopes of models and the files. If one comes, the epic of SPICE models brings it.
- Cgs stands at the source of a p-channel device too; Falstad's program puts it at the drain there.
- Backward Euler, as upstream: a gate straight at a source would ring otherwise.

## Progress

- [x] Spec, code, texts in Ukrainian and Russian, unit test `modelsBecomeValues`
- [x] Live scenario `mosfet_dynamics`: 17 checks, 14 fail on the build before
- [x] Neighbours: transistor_charge, dialog_input, agent_edit, agent_catalogue, xml_import, json_models, saved_pins, operating_point, reset_repeats, element_defects, pin_names, mirrored_parts, render_text, rotate_parts, falstad_curves; solver corpus the same; unit tests
- [x] Review by a clean subagent: Two rounds by a clean subagent, passed. Fixed: an edit of the raw flags by the agent dropped the three values from the saved line; sliders of the capacitances start at 0 to 1 nF; commit
- Not checked: NW.js

## Current Work Item

**Next:** none

## Activity

- 2026-12-26 02:42 started
- 2026-12-26 02:59 `main` — review findings fixed, committed
