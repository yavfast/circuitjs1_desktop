# Task: Circuit elements as data

> **Task ID:** `task_E_EAD`
> **Created:** 2026-12-24 09:47
> **Last updated:** 2026-12-24 12:31
> **Status:** `in-progress`
> **Contributors:** `main`
> **Autonomy:** `checkpoints`
> **Decision zone:** `concept` — always the developer's

## Current Work Item

| Field | Value |
|-------|-------|
| **Document** | `specification` — [element-definitions.sp.md](../../docs/element-definitions.sp.md) (SP_EDF), [behaviour-language.sp.md](../../docs/behaviour-language.sp.md) (SP_EBL), [definition-editor.sp.md](../../docs/definition-editor.sp.md) (SP_DED), [model-exchange.sp.md](../../docs/model-exchange.sp.md) (SP_MXC), all `draft`; epic [elements-as-data.epic.md](../../docs/elements-as-data.epic.md) |
| **Pipeline phase** | `specification` |
| **Role style** | `deliberate` — default |
| **Stage** | `working` — the application is in use and released (inferred) |
| **Traceable ID** | `E_EAD` |

## Intent

- **Goal (why):** separate circuit elements and their logic from the code, in a format that can be imported and exported.
- **Target state:** users add elements without a release; built-in types move out of the code one at a time.
- **Expected result:** the acceptance criteria of the epic (inferred).

## Subtasks

### Subtask: concept
> Author: `main` — Created: 09:47 — Last updated: 10:20 — Status: `done`

**Phase start:** `▶ concept · chat uk / docs en · style deliberate · rules architecture · skills element-definition-format, element-authoring, json-format · tools — · stage working`

**Progress:**
- [x] Epic and four concepts drafted; seven decisions of the developer recorded
- [x] Concepts approved by the developer; C_DED_DEC_01 = tab; C_EBL_DEC_04 = translation into JavaScript in the page
- [x] Specification of C_EDF — subtask below
- [x] A trial of symbols that change with the simulation (epic risk 3) — done in the specification subtask

**Work list:** `concept` · closed
- [x] `report` — clocked logic uses the same language, no separate kind as the spike proposed — phases/concept.md § Interview Mode → named: phase report
- [x] `open` — how a script runs — phases/concept.md § Interview Mode → answered: translated into JavaScript in the page (the developer)

**Activity:**
- 10:03 — the developer stopped premature stress tests of a ready script engine and set the way scripts run
- 09:55 — the developer chose a visual editor and isolated scripts against the recommendation; C_DED added, C_EBL reworked

### Subtask: specification of C_EDF
> Author: `main` — Created: 10:30 — Last updated: 10:46 — Status: `review-pending`

**Phase start:** `▶ spec · chat uk / docs en · style deliberate · rules architecture, structure, error-handling · skills element-definition-format, element-authoring, json-format, text-format · tools — · stage working`

**Progress:**
- [x] Facts from the code and the related specifications; symbol trial (gate with 2 to 5 inputs equal to the code by post places; a contact drawn by state)
- [x] [element-definitions.sp.md](../../docs/element-definitions.sp.md) written; nine decisions `resolved (agent)`; reverse references, index row, glossary terms
- [ ] **Next:** the developer reads SP_EDF; then specification of C_EBL — phases/specification.md, or plan of SP_EDF — phases/plan.md

**Work list:** `spec` · end items 7 — `—` 0 · check 0 · report 4 · open 3
- `report` — nine forks decided by the agent (SP_EDF_DEC_01..09) → named: phase report
- `report` — concept C_EDF_03_02 step 4 reworded: a circuit keeps the text of a refused definition to write it back → named: phase report
- `report` — phase checklist file `.dev_flow/checklists/spec.md` not generated; the start and end items were walked from their sources → named: phase report
- `report` — SP_EDF is over `soft_split` by the mechanical count (tables); split planned at its next substantive edit: layout and symbol, built-in types → named: phase report
- `open` — changes to SP_SHM, SP_IOF, SP_AGA, SP_EIC listed in SP_EDF_02_10 → carry: first phase of the plan, before code
- [x] `open` — reference comparison (C_EDF_03_04) → done: SP_EBL_02_12
- [x] `open` — saved form of memory blocks, consent to scripts → done: SP_EBL_01_08, SP_EBL_02_09

**Activity:**
- 10:46 — specification drafted; waits for the developer's reading

### Subtask: specification of C_EBL
> Author: `main` — Created: 11:10 — Last updated: 11:10 — Status: `review-pending`

**Phase start:** `▶ spec · chat uk / docs en · style deliberate · rules architecture, structure, error-handling · skills element-definition-format · tools — · stage working`

**Progress:**
- [x] Facts: the step loop of the simulator (repeat, forced step, restamp), the element contract, the prototype translator and its twelve definitions, what SP_EDF promised the language
- [x] [behaviour-language.sp.md](../../docs/behaviour-language.sp.md) written; seven decisions `resolved (agent)`; SP_EDF edited where the language touches it; reverse references, index row, glossary terms

**Work list:** `spec` · end items 8 — `—` 0 · check 0 · report 6 · open 2
- `report` — seven forks decided by the agent (SP_EBL_DEC_01..07) → named: phase report
- `report` — repetition over repeated pins is new against the concept; C_EBL_01_02 and the memory block row of C_EBL_02_01 reworded to match → named: phase report
- `report` — concept edge case "Operating point at rest" was wrong: the simulator has no such search (its flag of that name only requests an analysis); reworded to "Start from rest" → named: phase report
- `report` — SP_EDF edited: state arrays in the report and draw-time names, shape `grid`, refused value when the behaviour cannot be structured, links → named: phase report
- `report` — SP_EBL is over `soft_split` by the mechanical count; split planned at its next substantive edit: script with consent, reference comparison → named: phase report
- `report` — phase checklist file not generated; items walked from their sources → named: phase report
- `open` — changes to SP_SIM (step request) and SP_AGA (two event codes) listed in SP_EBL_02_13 → carry: first phase of the plan, before code
- [x] `open` — where the user sees and forgets allowed scripts, and saving in the editor as consent → done: SP_DED_02_13, SP_DED_02_10

**Activity:**
- 11:10 — specification drafted; waits for the developer's reading

### Subtask: specification of C_DED
> Author: `main` — Created: 11:18 — Last updated: 11:18 — Status: `review-pending`

**Phase start:** `▶ spec · chat uk / docs en · style deliberate · rules architecture, structure, error-handling · skills element-definition-format · tools — · stage working`

**Progress:**
- [x] Facts: the document model and its session entry, tabs, the canvas editor state, the history stacks, the subcircuit dialog, the library and replace operations of SP_EDF, consent of SP_EBL
- [x] [definition-editor.sp.md](../../docs/definition-editor.sp.md) written; six decisions `resolved (agent)`; SP_EDF and SP_EBL edited where the editor needs them; reverse references, index row, glossary terms

**Work list:** `spec` · end items 7 — `—` 0 · check 0 · report 5 · open 2
- `report` — six forks decided by the agent (SP_DED_DEC_01..06): an editor tab is a circuit document with a draft; the trial runs the last version without errors; two histories chosen by the view; expression coordinates are locked on the drawing; a `circuit` behaviour is a table; a script runs in the trial by an allowance of the tab → named: phase report
- `report` — SP_EDF edited: `replaceDefinition` takes `dryRun` and `history`; SP_EBL edited: `renameInText`, the trial allowance → named: phase report
- `report` — the list of closed tabs must keep the session entry form instead of a bare circuit text (SP_DED_02_14) → named: phase report
- `report` — SP_DED is over `soft_split` by the mechanical count; split planned at its next substantive edit: the Symbol view → named: phase report
- `report` — phase checklist file not generated; items walked from their sources → named: phase report
- `open` — changes to SP_DOC, SP_TAB, SP_UND, SP_EDI, SP_DSP, SP_AGA listed in SP_DED_02_14 → carry: first phase of the plan, before code
- [x] `open` — the `imported` starting point and its notes are the contract for the model import → done: SP_MXC_02_05

**Activity:**
- 11:18 — specification drafted; waits for the developer's reading

### Subtask: specification of C_MXC
> Author: `main` — Created: 11:40 — Last updated: 11:40 — Status: `review-pending`

**Phase start:** `▶ spec · chat uk / docs en · style deliberate · rules architecture, structure, error-handling · skills element-definition-format · tools — · stage working`

**Progress:**
- [x] Facts: the model parameters the built-in diode and transistor models keep (SP_AGA_01_13), type names and keys of the catalogue, the built-in MOSFET current formulas, the expression functions of ngspice and LTspice from their manuals
- [x] [model-exchange.sp.md](../../docs/model-exchange.sp.md) written; six decisions `resolved (agent)`; SP_EDF and SP_DED edited where the exchange needs them; reverse references, index row, glossary terms

**Work list:** `spec` · end items 8 — `—` 0 · check 0 · report 7 · open 1
- `report` — six forks decided by the agent (SP_MXC_DEC_01..06): device templates; one source part per subcircuit; a dialect choice instead of a guess; the transistor gain; ngspice as the written dialect; neutral values and acceptance of simplified models → named: phase report
- `report` — three stages instead of the concept's two steps: SPICE both ways, Verilog-A export, Verilog-A import → named: phase report
- `report` — MOS level 1 and junction FET are in the core; switches, coupled inductors, waveform sources, tables and `.func` are outside it and refuse the item → named: phase report
- `report` — an `accepted` section also stops a Verilog-A export (the concept names the start-of-step section and scripts) → named: phase report
- `report` — SP_EDF edited: field `internal`, `format` of `exportDefinition`; SP_DED edited: library dialog → named: phase report
- `report` — SP_MXC is over `soft_split` by the mechanical count; split planned at its next substantive edit: Verilog-A → named: phase report
- `report` — phase checklist file not generated; items walked from their sources → named: phase report
- `open` — changes to SP_AGA and SP_DSP listed in SP_MXC_02_10 → carry: first phase of the plan, before code

**Activity:**
- 11:40 — specification drafted; waits for the developer's reading

### Subtask: pre-commit review of the four specifications
> Author: `main` — Created: 12:31 — Last updated: 12:31 — Closed: 12:40 — Status: `done`

**Review Rounds:**
| Round | Level | Scope | Mode | Baseline | Result | Carry-over |
|-------|-------|-------|------|----------|--------|------------|
| 1 | standard — documents only, four new specifications of a core concept | full | full | 6da278e5db57a638c03210680c66159e71c9c504 | FAIL: 2 `must`, 13 `should`, 15 `prefer` | none: every finding fixed before round 2, list below |
| 2 | standard | delta | full | 04b4219aa261defbe81cb501ca12e9ccf1e8685f | FAIL: no `must`; 6 `should` (B1–B6), 6 `prefer`; both `must` of round 1 confirmed fixed | none: each fixed as prescribed |
| 3 | — | the fixes of round 2 | confirm, in the main context: each finding had one prescribed fix and none is `must` or a real-risk security finding | — | confirmed: B1 consent written after the store; B2 `name_taken` step and inner references in `replaceDefinition`; B3 pin `count` in `prepare`; B4 `hasScript` row and the save's own-script test; B5 no trial sync for a read-only draft; B6 template defaults. B3 and B5 were residuals of round 1 (recurrence 2), closed by the prescribed text | none |

**Findings of round 1 and their fixes:**
- `must` — a definition an agent defines or imports reached the persistent library through the mode `SESSION` → SP_EDF_02_02, 02_10, 03_03: it is its document's own
- `must` — a cancelled save into a circuit had already renamed the definition → SP_DED_02_10: every question before the first write; `replaceDefinition` renames in the same step (SP_EDF_02_06)
- `should` — a file loaded into an editor could run its script in the trial unasked; the trial allowance had no value after a restore; a save gave consent for a foreign script → SP_DED_02_02, 02_09, 02_10, 02_11, SP_EBL_02_09
- `should` — concept text changed by the agent, and exemptions of the developer's consent rule, recorded at specification level → records `proposed` for the developer: C_EBL_DEC_05, 06, 07, C_EDF_DEC_05, 06
- `should` — keywords of the language not reserved; `prepare` and `structure` without the pin data; the status of a definition with an unusable inner definition; slider rows that shift with `when`; a built-in draft that failed its own check; a save to the library without its dependencies; a template copy that could not go back to SPICE; the pin proposal for d, g, s; rows missing in SP_EDF_02_10 → fixed in SP_EDF, SP_EBL, SP_DED, SP_MXC (their changelog rows "Pre-commit review")
- `prefer` — fourteen applied; one kept as a question for the developer (C_EDF_DEC_06)

**Open for the developer:** five records `proposed` at concept level — C_EBL_DEC_05, C_EBL_DEC_06, C_EBL_DEC_07, C_EDF_DEC_05, C_EDF_DEC_06.
**Open:** SP_EDF stands at the hard size limit (12 000 words); it is split before its next substantive edit — the symbol and layout part (§01_06, §01_07) into a specification of its own.
**Next:** the commit the developer asked for; then the developer's reading and answers; then the plan of SP_EDF.

## Shared Activity Log
- 12:40 [main] — pre-commit review round 2 (delta): FAIL without `must`, six `should` fixed as prescribed; round 3 confirm: passed
- 12:31 [main] — pre-commit review round 1: FAIL, fixed; five records `proposed` for the developer

- 11:40 [main] — subtask "specification of C_MXC" → review-pending
- 11:18 [main] — subtask "specification of C_DED" → review-pending
- 11:10 [main] — subtask "specification of C_EBL" → review-pending
- 10:46 [main] — subtask "specification of C_EDF" → review-pending

## Blocking Issues

- none. The models task is committed (8f609d9), so the links to SP_SHM_01_05 and SP_SHM_02_06 resolve.
