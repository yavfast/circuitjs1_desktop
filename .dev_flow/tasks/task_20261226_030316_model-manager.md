# A manager for all models

**Task ID:** task_20261226_030316_model-manager
**Status:** `done`
**Started:** 2026-12-26 02:56
**Last updated:** 2026-12-26 03:22
**Autonomy:** full — «Продовжуй далі в автономному режимі. Роби все, що вважаєш за потрібне у цьому проєкті.»
**Source:** TD_20261224_093025_model-scopes; upstream `ab380214`, `51a90c15`
**Contracts:** [SP_SHM_02_09](../../docs/shared-models.sp.md#SP_SHM_02_09), [SP_SHM_04_02](../../docs/shared-models.sp.md#SP_SHM_04_02)

## Problem

A model that came with a file could not be used in another tab, only subcircuits could be kept after closing the program, and the only list of models was one of subcircuits with a button Delete.

## Decisions

- One table with a list of three places in each row, in place of the window of the subcircuits; no filter by kind.
- A model leaves the session only when no subcircuit of the session needs it; other open circuits get copies, so nothing they compute changes.
- An edit follows into the storage, also into stored subcircuits that use the model inside.
- Left out: pin layouts of subcircuits (upstream `cc4d735f`), files with a library of models.

## Progress

- [x] Spec, code, texts in Ukrainian and Russian, manual §29
- [x] Live scenario `model_manager`: 25 checks; 15 of the first 17 fail on the build before the task, the last 8 on the ones before the review fixes
- [x] Neighbours: model_tiers, agent_models, agent_models_logic, agent_models_sub, json_models, subcircuit_inner, dialog_input, command_search (its check of the option names lets the sign Ω of an earlier task pass), history_steps, undo, xml_import; unit tests; a picture looked at
- [x] Review by a clean subagent: two rounds by a clean subagent; nine findings fixed (stored models replaced or detached without a question, a model of a hidden subcircuit deleted, speed with many models); the last two fixes, as the review proposed, checked by the scenario; commit
- Not checked: NW.js

## Current Work Item

**Next:** none
- 2026-12-26 03:22 `main` — review findings fixed, committed
