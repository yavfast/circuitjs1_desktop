# Task: The live scenarios that fail on the current build — causes, audit, fixes

> **Task ID:** `task_20270101_081500_live-failures`
> **Created:** 2027-01-01 08:08
> **Last updated:** 2027-01-01 09:10
> **Status:** `done`
> **Contributors:** `main`
> **Autonomy:** `checkpoints`
> **Decision zone:** `concept` — always the developer's

## Current Work Item

| Field | Value |
|-------|-------|
| **Document** | `tests` — [tests/live/harness.mjs](../../tests/live/harness.mjs), [tests/live/README.md](../../tests/live/README.md) |
| **Pipeline phase** | `fix` |
| **Role style** | `exploratory` — `fix:analysis` |
| **Stage** | `working` — the application is in use and released (inferred) |
| **Traceable ID** | — (set per cause when a specification is reached) |

## Intent

- **Goal (why):** the developer, 2027-01-01: «Далі визнач причину падінь живих сценаріїв та проведи їх аудит з виправленнями» — after the run-speed task reported that 12 scenarios of the default live list fail with and without its change.
- **Target state:** each of the 12 scenarios has a named cause; a scenario whose expectation is stale is corrected, a defect of the product it shows is fixed or carried to the developer as a fork; the default list of `npm run test:live` passes, or each remaining failure is named with its reason.
- **Expected result:** `npm run test:live` on the optimized page reports no failure that is not explained and accepted.

## Description

Class `standard` (fix route): the 12 scenarios `agent_axis`, `agent_history`, `agent_models_logic`, `user_run`, `json_roundtrip`, `mosfet_dynamics`, `history_marks`, `model_manager`, `model_tiers`, `synthetic_all_types`, `text_fidelity`, `symbol_look` failed on the draft page of the sources before the run-speed change (2026-12-31 17:10) and on the optimized page after it (20:14). — `main`

## Subtasks

### Subtask: fix
> Author: `main` — Created: 2027-01-01 08:08 — Last updated: 2027-01-01 09:10 — Status: `done`

**Goal:** the cause of each failure, then the fixes, verified by the 12 scenarios and one full run of the default list.

**Phase start:** `▶ fix:analysis · chat Ukrainian / docs English · style exploratory · rules testing (RULE_TEST_010) · skills automation/js-api-surface, io/text-format, io/json-format · tools — · stage working`

**Progress:**
- [x] the 12 scenarios run alone on the current optimized page, then the full default list (83 pass, 13 fail: the 12 and `scope_export`)
- [x] cause of each failure: five stale expectations (`agent_axis`, `symbol_look`, `mosfet_dynamics`, `agent_models_logic`, `model_tiers`), three criteria that counted accepted differences (`textfid`, `roundtrip`, `synth`), one product defect (the box grows by a pixel on a JSON load), four left-over states of earlier scenarios (`model_manager`, `history_marks`, `agent_history`, `user_run`); `scope_export` not reproduced — cause unproven
- [x] fixes: `tests/live/harness.mjs` (expectations, accepted rules, class families, state export by default in `roundtrip`, text-leg allowances of `synth`, page reload after `shortcut_keys` and before `model_manager`, extra documents closed before each scenario, a steadier menu click in `scope_export`, `sameKinds` in `history_marks`); `io/json/JsonCircuitImporter` and `CircuitElementFactory` (three sites: right − 1, bottom − 1); page rebuilt
- [x] verify: default list 95 pass / 1 fail (`agent_connect` `logGap`, caused by the page reload this change added; the check now makes its own gap; `shortcut_keys` + `agent_connect` pass); after the review fixes `textfid`, `roundtrip`, `synth` pass; the full list was not rerun after those last edits of the harness
- [x] review: round 1 FAIL (1 `must`, 2 `should`), fixed; confirm in main context
- [x] commit sign-off: the developer's «ок» of 2027-01-01 09:19

**Next:** —

**Work list:** `fix` · walked
- `report` — phase checklist `.dev_flow/checklists/fix.md` written (first `fix` start in this project since the checklists exist)
- `report` — no design sign-off is held for the corrections of tests and for the box fix: the request orders the fixes («аудит з виправленнями»); a fork between product behaviours goes to the developer
- `report` — `scope_export` `png` {noFile} was not reproduced and is not order-dependent; the steadier click and the longer wait are a hardening, not a proven fix
- `report` — `roundtrip` now exports JSON with state by default (`JSON_STATE=0` turns it off): a change of what the scenario tests, named to the developer
- `report` — the main loop closes every document but the first before each scenario; unverified that no scenario relied on documents an earlier one left — the full run answers it
- `report` — delegate frictions: two scenarios define the same `I.restore` line; the harness was edited by main while the delegate worked on it; a 13-scenario run went to the background after 180 s
- `report` — todos filed: TD_20270101_085500_transformer-handles (the `open` item of `synth`), TD_20270101_085600_live-session-state-dump (the delegate's alternative)
- `report` — docs sync: `tests/live/README.md`, `docs/io-framework.sp.md` §01_04, `docs/EXPORT_CJS.md` (`bounds` right/bottom)
- `report` — Reviewer's spotted item filed: TD_20270101_093000_single-terminal-end-from-bounds

**Activity:**
- 08:08 — created after the commit of the run-speed task (54da4a7b)
- 08:12 — alone: `agent_history`, `user_run`, `history_marks`, `model_manager` pass; scenario keys of three are `textfid`, `roundtrip`, `synth` (the report names differ from the keys)
- 08:18 — causes: `agent_axis` — the test's list of axis-bound types lacks the 8 types added 2026-12-26 (AnalogMultiplexer, GangedMultiplexer, Gyrator, NortonAmp, PresettableCounter, ROM, UpDownCounter, XNORGate); `symbol_look` — expects `j4` although a JFET keeps its own flags since 83271d17 (2026-12-26, SP_ETR §02_05); `mosfet_dynamics` — the JFET dialog has the gate-leakage row 9 since 938d250e (2026-12-27); `agent_models_logic` — a concise record leaves out `input_count` at the type default 2 (the check read it as present)
- 08:22 — `synth` and `roundtrip` geometry differences are one product defect: the JSON export writes `right`/`bottom` as x + width, the importer passed them to `setBbox` as the last pixel, so a loaded box was one pixel wider and taller until the next layout (62 types in `synth`, 13 circuits in `roundtrip`); `textfid`: its 5 lossy fields are the two differences the README accepts (legacy variable rail written as DC; a capacitor line without the resistance token shifts later fields)
- 08:26 — full list: 83 pass / 13 fail; only in the full list: `model_manager` (models of earlier scenarios in its list), `history_marks` and `agent_history` (drags), `user_run` (2 checks), `scope_export` (`png`: no file) — delegated to a Researcher (one browser at a time)
- 08:54 — `model_tiers`: since de488f63 the box of a created subcircuit is as wide as its pin names need, so the fixture's resistor no longer met pin `out`; the fixture places it from the box width and checks the connection first. Researcher report: session models left by `subcircuit_inner`, `dialog_input`, `transistor_charge` (→ `model_manager`); Space given to "Add Ground" by `shortcut_keys` and kept by the page (→ `history_marks`, `agent_history`); 48 documents left by `agent_inside` (→ `user_run`); its patch applied. `roundtrip`: chips of files without saved state write zeros after a JSON load with state — accepted as no difference

**Review Rounds:**

| Round | Level | By | Verdict | Findings | Fixed |
|-------|-------|----|---------|----------|-------|
| 1 | standard | clean-context Reviewer, tree 7ecd0c1c | FAIL | `must`: `zeroState` of `roundtrip` took any zero characters appended to a line (`10` → `100` passed); `should`: the capacitor allowance of `textfid` accepted every difference from field 9; `should`: README "Known, accepted differences" did not say which still fail and kept a stale `403` bullet; advisory 4–8 | `zeroState` accepts added whole tokens of zeros only; the gained capacitor token is found and taken out, the other fields are compared; README bullets rewritten, `403` bullet dropped; advisory 5 (only an added transformer `_endpoint`) and 6 (names) taken |
| 2 | confirm | main | PASS | — | `textfid` (accepted 9: 5 capacitor tokens at field 9 with value 0, 4 rails), `roundtrip` (lineDiffs 0), `synth` pass |

Not taken: advisory 4 (a class family also forgives a swap inside it — the text and JSON differences still catch it), 7 (a reversed hand-written box collapses to one pixel; the box is recomputed on draw), 8 (the stateless JSON export of the corpus is no longer in the default run — `JSON_STATE=0`), named to the developer.

## Coordination Notes

- upstream look 08:06: 0 incoming · 1 unpushed (the run-speed commit; the push waits for the developer's word)

## Blocking Issues

—

## Relevant Context

| What | Where | Note |
|------|-------|------|

## Shared Activity Log

- 08:08 [main] — created task

---

*This is a shared file. Each contributor owns their own subtask block and their own tagged entries in shared sections (Description paragraphs, Coordination Notes, Blocking Issues, Proportionality records, Relevant Context rows, Activity Log entries). Do not refactor others' content. Coordinate via Coordination Notes.*
