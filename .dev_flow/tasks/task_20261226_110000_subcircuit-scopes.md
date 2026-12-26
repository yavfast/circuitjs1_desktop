# Scopes and one logic voltage inside a subcircuit

**Task ID:** task_20261226_110000_subcircuit-scopes
**Status:** `done`
**Started:** 2026-12-26 11:00
**Last updated:** 2026-12-26 10:39
**Autonomy:** full — «Продовжуй далі в автономному режимі. Роби все, що вважаєш за потрібне у цьому проєкті.»; this task: «Продовжуй 1 та 2»
**Source:** TD_20261226_095000_subcircuit-scopes; upstream `00f32d4d`
**Contracts:** [SP_SCP_02_12](../../docs/scope-visualization.sp.md#SP_SCP_02_12), [SP_ELB_02_09](../../docs/element-base.sp.md#SP_ELB_02_09), [SP_EDI_02_14](../../docs/canvas-editor.sp.md#SP_EDI_02_14)

## Problem

What goes on inside a subcircuit could be looked at, but not recorded by a scope. The same definition could not work with another logic voltage unless every part was changed.

## Decisions

- A plot knows the place of its part: the element of the circuit and the numbers inward. No identifiers for parts, no change in the lines of subcircuits.
- In a text file such a scope starts with `o -1 p`: older versions leave it out instead of plotting another element (checked with the previous build).
- A wire of the sheet is no element of the solver: its plot is the voltage of a pin on its net, value 100 + n.
- The logic voltage is a setting of the parts, no field of the instance; Schmitt triggers, delay buffers and logic inputs follow it too, which upstream leaves out.

## Progress

- [x] Spec, code, texts in Ukrainian and Russian, manual §29.1, format descriptions
- [x] Live scenario `scope_inside`, also in NW.js
- [x] Neighbours: look_inside, scope_display, scope_readings, scope_export, scope_float, scope_measure, mouse_gestures, selection_tools, undo, loadstate, agent_edit, agent_docs, agent_history, agent_models_sub, json_models, dialog_input, subcircuit_inner, model_manager; unit tests
- [x] Fixes of the review: the logic voltage row after another definition is chosen; a pin that is not there; floating scopes that stand in a file before what they plot
- [x] Review by a clean subagent: PASS in round 3 (rounds 1 and 2 FAIL, one must-fix each); commit

## Current Work Item

**Next:** none

## Activity

- 2026-12-26 13:00 `main` — code, scenario and documents done. Found on the way: scopes added right after a load, before a frame, had no room below the circuit (fixed)
- 2026-12-26 10:39 `main` — review findings fixed, committed
