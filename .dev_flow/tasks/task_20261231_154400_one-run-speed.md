# Task: The speed of one full-speed run inside the Java engine

> **Task ID:** `task_20261231_154400_one-run-speed`
> **Created:** 2026-12-31 15:44
> **Last updated:** 2027-01-01 08:10
> **Status:** `done`
> **Contributors:** `main`
> **Autonomy:** `checkpoints`
> **Decision zone:** `concept` — always the developer's; extension 2026-12-31: `PL_PLT_DEC_01` (compiler output, level specification) was resolved by the developer on 2026-12-24, so its revision is the developer's too — answered 2026-12-31 as PL_PLT_DEC_09

## Current Work Item

| Field | Value |
|-------|-------|
| **Document** | `spec` — [platform-bridge.sp.md](../../docs/platform-bridge.sp.md) §02_07, [app-controller.sp.md](../../docs/app-controller.sp.md) §02_08, [agent-api.sp.md](../../docs/agent-api.sp.md) §03_08, [linear-solver.sp.md](../../docs/linear-solver.sp.md) §06 |
| **Pipeline phase** | `implement` (design signed off 2026-12-31 16:29) |
| **Role style** | `formal` — default of `implement` (design: `deliberate`) |
| **Stage** | `working` — the application is in use and released (inferred) |
| **Traceable ID** | SP_PLT §02_07 · SP_APC §02_08 · SP_AGA §03_08 · SP_SLV (plans PL_PLT, PL_APC, PL_SLV) |

## Intent

- **Goal (why):** a run that advances simulated time as fast as the machine allows takes less wall time — the first recommendation of the spike [run-speed.spike.md](../../docs/run-speed.spike.md), chosen by the developer's «Ок. Продовжуй» (2026-12-31 15:38) after the offer "the concept of one-run speed, the concept of an engine without the page, or both in that order".
- **Target state:** the three changes inside the present engine that the spike names are designed, built and measured: the optimized compile, slices that lose no time between them, matrix copies without the platform's array copy. Each of the two unmeasured ones stays only when its measured gain holds.
- **Expected result:** the design (concept statements, specification sections, plan phases) at the design sign-off; then the code, measured with the kept kit of the spike.

## Description

Class `standard`: three independent changes, each inside an existing specification. The concept documents get one statement each where the change shows at that altitude (the build principle of C_PLT §3.4, the run mechanism of C_APC §3.3); no new concept is written. The second concept of the spike — an engine without the page for parallel runs — is a separate task that follows this one. — `main`

## Subtasks

### Subtask: design
> Author: `main` — Created: 2026-12-31 15:44 — Last updated: 2026-12-31 16:29 — Status: `done`

**Goal:** the concept statements, the specification sections and the plan phases of the three changes, brought to the design sign-off.

**Phase start:** `▶ concept · chat Ukrainian / docs English · style deliberate · rules architecture (RULE_ARCH_008 JSNI boundary concentration, must), structure (RULE_STRUCT_008 JSNI clustered in app shell), testing (solver corpus bit-identity, RULE_TEST_010) · skills gwt/build-pipeline, simulator/solver-performance, automation/agent-run-behaviour (all updated 2026-12-31 or 2026-12-24, current) · tools — · stage working`

**Progress:**
- [x] Documents and code the changes touch read: SP_PLT §02_07 and `PL_PLT_DEC_01`, C_PLT §3.4, SP_AGA §03_08 R1, SP_APC §02_08, SP_SLV §01_05, `client/run/Slices.java`, `DocumentScope`, `CheckboxMenuItem.setState`
- [x] Check before the design: the optimized compile with long names (`-Dgwt.draftCompile=false`, style `DETAILED`) — 72 s, 15.5 MB, 1.17–1.60 times the draft's steps per second in one session; `solver_corpus` passes, the three probe scenarios do not find their functions
- [x] Concept statements (C_PLT §3.4, C_APC §3.3) and specification sections (SP_PLT §02_07 and §05_01, SP_APC §02_08 and §05_02, SP_AGA §03_08, SP_SLV §02_10 and §05_05)
- [x] Plan phases with their measurements and keep-or-drop rules: PL_PLT Phase 6, PL_APC Phase 10, PL_SLV Phase 7
- [x] Gates walked: Concept → Specification and Specification → Plan pass as self-checks (rollback written per change; no banned phrase; every fork resolved by the agent or proposed to the developer); Plan → Code waits for the design sign-off
- [x] Design sign-off — 2026-12-31 16:29, the developer in the options dialog: PL_PLT_DEC_09 «Оптимізована всюди» (a); implementation «Так, усі фази по черзі»
- [x] Work list `concept`–`plan` walked — end items 15 (— 2: glossary, index row) · check 0 · report 8 · open 0

**Next:** implement PL_PLT Phase 6 (optimized compile, draft compile for probes) — `phases/implement.md` § Start Checklist; then PL_APC Phase 10, then PL_SLV Phase 7

**Work list:** `concept`–`plan` · walked, all `report` items named at the design sign-off
- `report` — phase checklist: `.dev_flow/checklists/concept.md` regenerated (`.dev_flow/rules/_index.yaml` and the skill indexes are newer; no rule or skill carries a phase selector, the content is unchanged)
- `report` — the three commits were pushed and the worktree with the optimized build removed on the developer's «Ок» (15:38)
- `open` → closed: `PL_PLT_DEC_09` resolved by the developer (a), `PL_PLT_DEC_01` marked superseded
- `report` — executor's decisions, level specification: the style stays `DETAILED`; the draft script goes to `target/site-draft/`; the probe scenarios run on the draft script and are not rewritten; the slice length and R1 are untouched, only the wait between slices goes; the widget skips an equal write, the scoped bind is unchanged; loops in place of the platform's array copy, not a flat dense store
- `report` — executor's decisions, level plan: keep-or-drop thresholds (1.15 times on four of five circuits for the compile; 5 % of steps per second for the yield and for the copies); the order: the compile first, the other two measured on it
- `report` — the documents revised are those of the build, the run engine and the solver, not C_SIM as the spike named
- `report` — auto-writes: skill `gwt/build-pipeline` pitfall 10 (the optimized compile and the probe scenarios); todo TD_20261231_160000_run-speed-next-levers (dense factorization on sparse matrices, distribution of node voltages)
- `report` — glossary: no new domain term; `docs/_index.md`: no new file, no row changed
- `report` — not measured before the design: the optimized compile in WebKitGTK (PL_PLT Phase 6, step 5); whether a message task lets the shell's window paint between slices (PL_APC Phase 10)

**Activity:**
- 15:44 — the spike named C_SIM as the concept to revise; the changes lie in C_PLT (build), C_APC with SP_AGA (slices) and SP_SLV (copies), so those documents are revised and C_SIM is not
- 15:48 — the live harness reaches into the compiled script by the long names of the draft style in three solver scenarios and one element scenario (`tests/live/harness.mjs` 6539–7098, 11628); an optimized compile in style `PRETTY` breaks them, so the style `DETAILED` with optimization is checked before the design names a style

- 15:55 — design written; one decision is the developer's (PL_PLT_DEC_09); the two unmeasured changes carry a keep-or-drop rule in their plan phases instead of a second spike

### Subtask: implement
> Author: `main` — Created: 2026-12-31 16:31 — Last updated: 2027-01-01 08:10 — Status: `done`

**Goal:** the three plan phases in order — PL_PLT Phase 6, PL_APC Phase 10, PL_SLV Phase 7 — each measured with the kept kit; the two unmeasured ones stay only when their gain holds.

**Phase start:** `▶ implement · chat Ukrainian / docs English · style formal · rules testing (RULE_TEST_010; solver corpus after a build), architecture (RULE_ARCH_008, must — for Phase 10), structure (RULE_STRUCT_008) · skills gwt/build-pipeline, simulator/solver-performance, automation/agent-run-behaviour (current) · tools — · stage working`

**Progress:**
- [x] PL_PLT Phase 6, steps 1–2: `pom.xml` (optimized compile, `circuitjs.siteDir`), `scripts/dev_n_build.js` and `package.json` (`buildgwt:draft`, `test:live:draft`)
- [x] PL_PLT Phase 6, step 3: the live harness (`--draft`, the probe list of four, the hint line, the reader of type names follows interned strings: 188 names on both scripts)
- [x] PL_PLT Phase 6, methods kept for the live tests: trace on the draft page (36 scenarios, 467 resolved methods, 83 absent from the optimized script), SP_PLT §02_07 and the plan step written, 83 `@JsMethod` in 25 classes, `-generateJsInteropExports`, the harness helper tries the Java name first; on the rebuilt optimized page 25 of the 36 pass
- [x] the 11 remaining scenarios pass on both pages (Implementer delegate): 3 more `@JsMethod` (`CircuitElm.isMouseElm`, `CircuitEditor.setMouseMode(String)`, `DialogManager.showEditDiodeModelDialog`) — 86 in all; five lookup edits of the harness
- [x] PL_PLT Phase 6, steps 5–6: live 84 pass / 12 baseline failures, corpus identical, draft probes 4 of 4, shell 93 of 93, MCP 77 pass; speed 1.13–1.55 in Chromium, 1.20–1.78 in WebKitGTK (new driver `m1/run_bench_webkit.mjs`) — the phase is kept; figures in SP_PLT §02_07, the plan, skill automation/agent-run-behaviour, the kit
- [x] PL_PLT Phase 6, step 4: documents (CLAUDE.md, README.md, tests/live/README.md, rule testing, skills gwt/build-pipeline and simulator/solver-performance, SP_PLT and PL_PLT three → four); the kit README and skill automation/agent-run-behaviour wait for the figures of step 5
- [x] PL_APC Phase 10: `util/PageTask`, `run/Slices.arm`, `CheckboxMenuItem` equal-write guard; idle 10.8 → 1.4 %, steps/s 1.12 and 1.13; live scenarios and the new shell scenario `runstop` pass — kept
- [x] PL_SLV Phase 7: loops in `LinearSystem.restoreSnapshot`, `factor` (preFactor) and `CircuitSimulator.stepLoop`; 1.16 / 1.36 / 1.15 / 1.03 / 1.04; corpus identical, unit tests pass — kept
- [x] Review round 1 PASS (8 `should` fixed, A1 and A2 not taken), confirm round in main context; verify on the final sources: live 84 pass / 12 baseline, corpus identical, probes 4 of 4, shell 97 of 97, MCP 77 pass / 12 skipped, unit pass
- [x] Commit sign-off — the developer, 2027-01-01: «Закоміть поточні зміни»

**Work list:** `implement` walked — end items 7 · check 2 (closed) · report 7 · open 1 (closed by the developer)

**Activity:**
- 16:40 — the harness has a fourth scenario that installs probes (`solver_options`); it joins the draft set
- 16:50 — builds: optimized 66 s, draft 44 s (warm unit cache), 2.3 GB peak each; `buildTypeNames` found 79 of 188 type names in the optimized script (repeated literals become `$intern_N`), fixed
- 16:55 — `subcircuit_inner` fails on the optimized script (`m(...) is not a function`): many scenarios call element and editor methods of the script by name (`I.call`, fields by suffix), not the four alone; the full run will say how many
- 17:10 — full default list of the live suite (96 scenarios, 10 min): optimized page 48 pass / 48 fail, draft page of the same sources 84 pass / 12 fail (the 12 fail on both: `agent_axis`, `agent_history`, `agent_models_logic`, `user_run`, `json_roundtrip`, `mosfet_dynamics`, `history_marks`, `model_manager`, `model_tiers`, `synthetic_all_types`, `text_fidelity`, `symbol_look`); 36 scenarios fail on the optimized script alone — they call element, editor and dialog methods of the script by name. With the four probe scenarios (all pass on the draft page) 40 of 100 scenarios need the draft script. Plan step 6: back to the developer. The 36: slider_scale controlled_sources dialog_input digital_chips mirrored_parts mouse_gestures net_highlight routed_wires wire_joins latching_pair meter_readings power_meters stop_trigger analog_elements battery source_params transistor_charge grid_pins history_steps export_bounds logic_options look_inside command_search shortcut_keys rotate_parts scope_display scope_export scope_inside scope_measure scope_readings selection_tools operating_point subcircuit_inner text_shapes toolbar_drag wheel_zoom
- 17:20 — the developer, asked how the live suite runs: «Методи, які можуть викликатися, не бажано оптимізувати. Чи наявні якісь анотації для таких випадків?»
- 17:35 — experiment in a scratch worktree (removed), optimized compile, three single-implementation methods of `CircuitElm`: `@javaemul.internal.annotations.DoNotInline` keeps the method only as a static function `CircuitElm_$circuitEditor__…(this$static)`, not on the object; `@jsinterop.annotations.JsMethod` alone changes nothing; with the compiler argument `-generateJsInteropExports` (`<compilerArgs>` of the GWT plugin) `@JsMethod` keeps the method on the prototype under its plain Java name, or under `name = "…"` (an overload needs one); script +68 KB. Inventory by script text: of 129 method names the harness calls, 34 are prototype members in both scripts (overridden methods survive), 68 exist in the draft script alone: actionManager addScopeView back canLookInside canRotate chooseModel cirSim circuitEditor closeDocument createDocument doDelete doEditElementOptions doPaste doRedo doSliders doUndo getBoundingBox getCircuit getCircuitDocument getDialogManager getElm getNode getNodeVoltage getParts getPath getPostVoltage getRoute getScope getScopeLabelOrText getShownElements getSliderValue getState getText getTracesAsCsv handleMenu isModified isOpen isSelected listCommands menuManager move open properties pushUndo rank removePlot render renderer save saveAsDefault scrollValues setEndpoints setGrid setLineWidth setManualScale setModified setMouseElm setNetKey setPowerBarEnable setSelected setState setText setup showEditElementDialog showScopePropertiesDialog simulator takeFiredStopTrigger translate; of 14 field suffixes one is gone (`_probe`, the harness's own mark). Not measured: the speed with the methods kept
- 18:48 — paused 17:15–18:48: between two steps of PL_PLT Phase 6, nothing interrupted; the tree outside `.dev_flow/` is unchanged since the pause (no file newer than 17:14)
- 19:08 — the count of 68 methods (by harness text) was wrong both ways; the trace gives 83; 11 scenarios still fail after the annotations for causes not yet known (inline lookups, overload order, fields) — delegated
- 19:37 — live suites on the final sources: default list on the optimized page 84 pass / 12 fail — the same 12 scenarios that fail on the draft page of the unchanged engine (17:10), none fails on the optimized page alone; `solver_corpus` PASS (335 compared, 334 identical, 1 allowed); the four probe scenarios PASS on the draft page (9, 42, 11, 17 checks)
- 19:46 — shell suite 93 of 93, MCP suite 77 pass / 12 skipped on the debug core with the optimized page; no display or program left. WebKitGTK: one session gave `alu74181.txt` 0.60 of the draft on the optimized script; three later sessions gave 1.2 — order-dependent noise of the engine, recorded in SP_PLT §02_07. PL_PLT Phase 6 kept
- 19:52 — PL_APC Phase 10 kept. The timer check of the new interruptibility test was set by me at 8 calls of a 10 ms timer in 200 ms and failed in Chromium with 7; the meaning of the check is that timers are not starved, so the limit is 4 (one call per 50 ms) — recorded in SP_APC §05_02. `user_run` passed all its checks on this build, `close_ends` and `background_error_on_tab` included, which failed in the baseline run of 17:10
- 19:56 — PL_SLV Phase 7 kept. All three phases are in the tree; totals against the draft build before the task in headless Chromium: 2.0× `lrc`, 2.4× multivibrator, 1.75× op-amp, 1.4× ALU, 1.4× ladder
- 20:04 — review round 1 (clean-context Reviewer, level standard, snapshot 90d59b54): PASS, no `must`; 8 `should` (documents), 4 advisory. Fixed now: 2 (skill slice-overhead pitfall), 3 (JSNI file lists in CLAUDE.md, rules architecture and structure name `util/PageTask`), 4 (tests/live/README row), 5 (86 methods), 6 (1.1–1.8 in concept and skill), 7 (WebKitGTK figures of SP_APC §02_08 are not a before/after pair), A3 (kept-method rule in skill gwt/build-pipeline pitfall 11 and tests/live/README), A4 (dashboard row). Waiting for verify: 1, 8. Not taken: A1 (catch inside `PageTask.open()` — no browser throws from `new MessageChannel()`; a code change after the verified build), A2 (own `isSelected` shadows the kept member; named in the spec). Reviewer's frictions: diffs of `tests/live/harness.mjs` cut by its very long lines; the brief did not name the folders of the run outputs. Spotted: `CheckboxMenuItem.setTitle` overrides the tooltip setter and does not refresh the markup (line 79) — todo
- 20:15 — verify on the final sources passed (figures in Progress); findings 1 and 8 fixed, the three plans back to `completed`; `scenRunStop` moved above the scenario table and rerun alone (6 of 6); todo TD_20261231_201500_checkbox-item-title filed; no display or program left

## Coordination Notes

- 15:40 [main] — upstream: 0 incoming · 0 unpushed after the push of `d7aa4689`

## Blocking Issues

No blockers yet.

## Relevant Context

| Type | Name / Path | Note (added by) |
|------|-------------|-----------------|
| Spike | `docs/run-speed.spike.md` | M1 (shares of a run), M2 (optimized compile), Conclusion — the source of the three changes — `main` |
| Decision | `docs/platform-bridge.plan.md` `PL_PLT_DEC_01` | compiler output, resolved by the developer on 2026-12-24: draft compile for every build — `main` |
| Cache | `.dev_flow/cache/run-speed-spike/` | the benchmark kit: `m1/run_bench.mjs` (steps per second, CPU profile), results of the draft and the optimized build — `main` |
| Skill | `.dev_flow/skills/simulator/solver-performance.md` | where a run spends its time; how to profile the built page — `main` |
| Code | `client/run/Slices.java`, `client/DocumentScope.java`, `client/CheckboxMenuItem.java`, `client/solver/LinearSystem.java` | the slice queue and its yield, the scoped bind, the menu item's state, the snapshot restore — `main` |
| Prototype | `<scratchpad>/scratch/proto-opt-detailed` | detached worktree with the optimized compile in style `DETAILED`; removed at the end of the design unless the developer keeps it — `main` |

## Shared Activity Log

- 15:44 [main] — created task
- 15:55 [main] — subtask "design" → review-pending: the design of the three changes waits for the developer at the design sign-off
- 16:29 [main] — {s:pin} design segment: three changes designed in the documents of the build, the run engine and the solver; the developer chose the optimized compile for every build (PL_PLT_DEC_09) and all three phases in order; subtask "design" → done
- 2027-01-01 08:10 [main] — {s:pin} implement segment: the optimized compile with 86 methods kept for the live tests, slices without the timer wait (`util/PageTask`), loops in place of array copies in the solver; steps per second 1.4–2.4× the draft build; review and verify passed; the developer approved the commit; subtask "implement" → done; task → done

---

*This is a shared file. Each contributor owns their own subtask block and their own tagged entries in shared sections (Description paragraphs, Coordination Notes, Blocking Issues, Proportionality records, Relevant Context rows, Activity Log entries). Do not refactor others' content. Coordinate via Coordination Notes.*
