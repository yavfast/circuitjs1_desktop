# Look inside a running subcircuit

**Task ID:** task_20261226_092659_subcircuit-view
**Status:** `done`
**Started:** 2026-12-26 04:10
**Last updated:** 2026-12-26 09:48
**Autonomy:** full — «Продовжуй далі в автономному режимі. Роби все, що вважаєш за потрібне у цьому проєкті.»; the extension of the file format: «Так. Продовжуй»
**Source:** TD_20261224_093025_subcircuit-view; upstream `f53fba87`, `d2f24634`, `ab380214`
**Contracts:** [SP_ELB_02_08](../../docs/element-base.sp.md#SP_ELB_02_08), [SP_EDI_02_14](../../docs/canvas-editor.sp.md#SP_EDI_02_14), [SP_SHM_02_06](../../docs/shared-models.sp.md#SP_SHM_02_06)

## Problem

What goes on inside a subcircuit could not be seen, and a file did not say how its circuit was drawn.

## Decisions

- The view shows the running parts in the same tab, not a copy in a tab of its own.
- The file gets one more last field in the line of a subcircuit, the sheet: places of the parts, and the wires, grounds, labels and drawings between them. Older versions and Falstad's program skip it (checked in the code of all their readers).
- Not the whole source circuit: the settings of the parts are in the line already.
- A definition without a sheet equals the same one with it.
- Left out: scopes on the parts; saving a changed source back into the model; one logic voltage for an instance (upstream `00f32d4d`).

## Progress

- [x] Spec, code, texts in Ukrainian and Russian, manual §29.1, format description
- [x] Falstad's circuits with subcircuits (full rectifier, adder, TD4, Brent-Kung adder, LM324) open and look right
- [x] Live scenario `look_inside`; unit test of the XML import
- [x] Neighbours: subcircuit_inner, json_models, model_tiers, net_highlight, export_bounds, wheel_zoom, undo, xml_import, mouse_gestures, agent_models_sub
- [x] Review by a clean subagent: two rounds; the first found five defects (looking inside rewrote the flags of transistors, an agent's older definition was refused, …), all fixed, the second passed; commit

## Current Work Item

**Next:** none

## Activity

- 2026-12-26 09:30 `main` — code, scenario and documents done
- 2026-12-26 09:48 `main` — review findings fixed, committed
