# A dialog edits the wrong tab; the agent import refuses the program's own JSON

**Task ID:** task_20261225_100000_dialog-tab-and-old-led
**Status:** `done`
**Started:** 2026-12-25 10:00
**Last updated:** 2026-12-25 10:09
**Autonomy:** full — "Продовжуй наступні задачі в автономному режимі, але перед початком кожної стискай контекст"
**Source:** TD_20261224_160500_dialog-other-tab, TD_20261223_160427_agent-json-old-led
**Contracts:** [SP_EIC_02_08](../../docs/edit-info-contract.sp.md#SP_EIC_02_08), [SP_AGA_01_13](../../docs/agent-api.sp.md#SP_AGA_01_13), [SP_AGA_03_03](../../docs/agent-api.sp.md#SP_AGA_03_03)

## Goal

OK in a dialog changes, marks and analyses the tab the dialog was opened in. A circuit the program exported can be imported by an agent.

## Cause

- `EditDialog.applyRows` and `SliderDialog.apply` told the active document of the change, and `EditOptions` writes to the active document; only the model names were those of the dialog's document.
- `ImportOps` and `AgentCircuitConverter` accept listed model names only, and `old-default-led` is internal.

## Decisions (resolved, delegated)

- **The whole edit runs in a `DocumentScope`** of the dialog's document, instead of three calls with a document argument: `EditOptions`, buttons that open another dialog and sliders are right too. The slider and subcircuit dialogs had the same defect and use the same method; so do the import from text and Re-Import, which replaced the visible tab's circuit (found in review).
- **A closed document:** nothing to edit, the dialog closes.
- **Internal names are accepted in the content of `importCircuit` only**, JSON and AgentCircuit alike (`getCircuit` writes the name too). `add`, `set` and `from` still refuse them: an agent should not choose a hidden model.

## Progress

- [x] Specification
- [x] Code
- [x] Live: `dialog_input` (otherTab, otherTabSliders, otherTabImport), `agent_models` (internal_ownExport, internal_add), neighbours: sliders, undo, json_models, xml_import on the final build; source_frequency, agent_edit before the import dialogs were added
- [x] Review by a clean subagent: PASS, 3 optional findings, all taken over: the import dialogs had the same defect (fixed after the review, checked live), two texts; commit

## Current Work Item

**Next:** none

## Activity

- 2026-12-25 10:00 `main` — started; both causes confirmed in the code
- 2026-12-25 10:09 `main` — review passed, committed
