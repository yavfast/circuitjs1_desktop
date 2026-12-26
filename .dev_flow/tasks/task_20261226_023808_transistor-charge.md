# Transistors that need time to switch

**Task ID:** task_20261226_023808_transistor-charge
**Status:** `done`
**Started:** 2026-12-26 02:26
**Last updated:** 2026-12-26 02:48
**Autonomy:** full — «Продовжуй далі в автономному режимі. Роби все, що вважаєш за потрібне у цьому проєкті.»
**Source:** TD_20261224_093025_device-models, part 1 of 2; upstream `2b6af2fe`, `b3cd8877`, `dcba6cac`
**Contracts:** [SP_ETR_02_06](../../docs/elements-transistors.sp.md#SP_ETR_02_06), [SP_SHM_01_02](../../docs/shared-models.sp.md#SP_SHM_01_02), SP_AGA_02_04, SP_MXC_01_06

## Problem

A bipolar transistor switched at once: no circuit showed its speed, and the capacitances of a model from Falstad's file were ignored with a message.

## Decisions

- The eight values belong to the model, as in Falstad's program and in SPICE; the line of a model gets them only when one differs from its default, so old files are written as before.
- The charge is not saved: the junction voltages, which are, give it.
- The share of the new current in a step is 0.55, not 0.5: a transit time without a capacitance rang without end.
- Found on the way: a transistor with the collector as high as the base took 130 to 270 iterations a step, because a rounding of 1e-12 V is never below 1 % of a voltage near zero. Now a change below 1 nV is settled. Four examples of the solver corpus differ by at most 3e-7 V; their fixture is recorded anew.
- The charge of MOSFETs is part 2, a task of its own.

## Progress

- [x] Spec, code, texts in Ukrainian and Russian
- [x] Unit test `StoredChargeTest`; live scenario `transistor_charge`: 17 checks, 11 fail on the build before
- [x] Neighbours: falstad_curves 51, xml_import, operating_point, reset_repeats, stop_trigger, dialog_input, agent_models, agent_catalogue, agent_edit, json_models, saved_pins, element_defects, pin_names, geom_posts, render_text; solver corpus
- [x] Review by a clean subagent: passed in one round; the manual named a button a default model does not have, MJE and MJC were shown as 330m, a broken end of a model line failed the whole line (all fixed); commit
- Not checked: NW.js

## Current Work Item

**Next:** none

## Activity

- 2026-12-26 02:26 started
- 2026-12-26 02:48 `main` — review findings fixed, committed
