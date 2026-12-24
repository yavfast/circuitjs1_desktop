# Dev-Flow Active Context

A thin index over the task files in [`tasks/`](tasks/) — active and recently completed tasks only; per-task state lives in those files.

## Active Tasks

| Task | Phase | Started | Contributors | Next |
|------|-------|---------|--------------|------|
| [task_E_EAD](tasks/task_E_EAD.md) — circuit elements as data | specification | 2026-12-24 | main | SP_EDF, SP_EBL, SP_DED and SP_MXC drafted and reviewed; wait for the developer's reading and the answers to five proposed concept decisions |

## Recently Completed

| Task | Phase | Completed | Contributors | Result |
|------|-------|-----------|--------------|--------|
| [task_20261224_190900_old-leftovers](tasks/task_20261224_190900_old-leftovers.md) — old leftovers of the previous build and tooling | review | 2026-12-24 | main | output of the build before GWT 2.13.1 removed from `target/` and `~/.m2` (310 MB), the unused npm package and `.classpath` removed; `.dev_flow/roles/` of the closed epic E_AGT removed; no build run after the removals |
| [task_20261224_192000_export-and-bounds](tasks/task_20261224_192000_export-and-bounds.md) — images and prints cut the circuit | fix → review | 2026-12-24 | main | images, print and centring hold chips and labels; not run in NW.js |
| [task_20261224_185500_wheel-and-zoom](tasks/task_20261224_185500_wheel-and-zoom.md) — the mouse wheel acts on the wrong thing | fix → review | 2026-12-24 | main | wheel, zoom limits, undo keeps the view; not run in NW.js |
| [task_20261224_183200_scope-display](tasks/task_20261224_183200_scope-display.md) — the scope picture is wrong or lost | fix → review | 2026-12-24 | main | X/Y scale and picture, Show Scale, Save as Default; not run in NW.js |
| [task_20261224_175200_flip-geometry](tasks/task_20261224_175200_flip-geometry.md) — mirrored elements lose their connections | fix → review | 2026-12-24 | main | 14 kinds of elements; custom transformers of the original program; not run in NW.js |
| [task_20261224_174300_stop-trigger](tasks/task_20261224_174300_stop-trigger.md) — the stop trigger fires at once | fix → review | 2026-12-24 | main | stops at a crossing, required duration and count; not run in NW.js |
| [task_20261224_165700_scope-measurements](tasks/task_20261224_165700_scope-measurements.md) — scope readings are wrong | fix → review | 2026-12-24 | main | readings of one trace over whole periods, spectrum without false lines, currents of SCRs and relays, AC coupling starts settled; not run in NW.js |
| [task_20261224_163000_meters-time](tasks/task_20261224_163000_meters-time.md) — meters measure by the clock of the computer | fix → review | 2026-12-24 | main | frequency, period, pulse width, RMS and average by simulated time over whole periods, also with ripple; not run in NW.js |
| [task_20261224_161000_element-defects](tasks/task_20261224_161000_element-defects.md) — small defects of single elements | fix → review | 2026-12-24 | main | the optocoupler works again, SRAM contents are in JSON, OK without a change keeps the state of a chip; not run in NW.js |
| [task_20261224_153357_edit-dialog-input](tasks/task_20261224_153357_edit-dialog-input.md) — what a dialog does with the typed text | fix → review | 2026-12-24 | main | numbers are read in every usual form; what cannot be read or is refused is told and keeps the dialog open; not run in NW.js |
| [task_20261224_151300_drag-and-selection](tasks/task_20261224_151300_drag-and-selection.md) — what a mouse gesture takes and when it ends | fix → review | 2026-12-24 | main | a drag ends with its button wherever it is released, takes only what was under the press, and never lays an element exactly on another; not run in NW.js |
| [task_20261224_144800_subcircuit-inner](tasks/task_20261224_144800_subcircuit-inner.md) — elements and pins of subcircuits | fix → review | 2026-12-24 | main | every element type works inside a subcircuit as alone; several pins may share an inner node, each with its own current; not run in NW.js |
| [task_20261224_140547_build-settings](tasks/task_20261224_140547_build-settings.md) — build settings and GWT 2.13.1 | plan → verify | 2026-12-24 | main | GWT 2.13.1; one compiled script of 13.7 MB (was two of 18 MB); no WAR and nothing installed into `~/.m2`; two build variants, web and Linux x64 desktop; `npm run package`; the old AI memory system and unused build files removed |
| [task_20261224_125508_light-shell-research](tasks/task_20261224_125508_light-shell-research.md) — a lighter desktop shell than NW.js | research | 2026-12-24 | main | spike [desktop-shell.spike.md](../docs/desktop-shell.spike.md): no ready-made shell reaches a few MB with a Chromium-grade engine; the package can go 211 → 144 MB by trimming and xz; a helper plus the installed Chromium-family browser is worth a prototype; the choice between options A, B and C waits for the developer |
| [task_20261224_141900_render-freeze](tasks/task_20261224_141900_render-freeze.md) — drawing failures | fix → review | 2026-12-24 | main | an element that throws while drawn no longer freezes the canvas; the stopped element on top, measured speed, info lines; not run in NW.js |
| [task_20261224_133457_json-small-parts](tasks/task_20261224_133457_json-small-parts.md) — pins of a saved circuit | fix → review | 2026-12-24 | main | every pin comes back where it was from text, JSON and Undo: 34 of 335 examples changed before, none now; not run in NW.js |
| [task_20261224_132307_source-frequency](tasks/task_20261224_132307_source-frequency.md) — frequency of a source | fix → review | 2026-12-24 | main | a frequency change keeps the phase; above the limit the dialog asks for a shorter time step and a slider stops; not run in NW.js |
| [task_20261224_121000_state-after-load](tasks/task_20261224_121000_state-after-load.md) — saved state after load and Undo | fix → review | 2026-12-24 | main | chips with state wait until a loaded circuit settles; MOSFETs save their voltages and all transistors start from the saved ones; not run in NW.js |
| [task_20261224_111329_newton-convergence](tasks/task_20261224_111329_newton-convergence.md) — wrong convergence of controlled sources, triodes, transistors and op-amps | fix → review | 2026-12-24 | main | controlled sources follow their function; no false current in settled transistors; an op-amp may drive a junction into an ideal source; steep functions at a fixed step still miss some steps |
| [task_20261224_104626_chip-input-sampling](tasks/task_20261224_104626_chip-input-sampling.md) — chips read inputs on every Newton iteration | fix → review | 2026-12-24 | main | a chip samples its inputs once per finished step; no false edges while a circuit converges; the first Reset after a load equals later ones |
| [task_20261224_093730_models-overwritten](tasks/task_20261224_093730_models-overwritten.md) — models of one name in several circuits | fix → review | 2026-12-24 | main | a loaded model belongs to its circuit; opening, Undo, paste, restart and Create Subcircuit no longer change other tabs or stored subcircuits; not run in NW.js |
| [task_20261224_093521_element-definition-format](tasks/task_20261224_093521_element-definition-format.md) — circuit elements and their logic as importable data | research | 2026-12-24 | main | spike [element-definition-format.spike.md](../docs/element-definition-format.spike.md): feasible in steps; continued as task_E_EAD |
| [task_20261224_090346_upstream-adoption](tasks/task_20261224_090346_upstream-adoption.md) — new functionality of SEVA77 and pfalstad circuitjs1 | adopt | 2026-12-24 | main | port list [pfalstad-circuitjs1.md](../docs/ext_adoption/pfalstad-circuitjs1.md); 51 todo records (18 fixes, 33 functions), nothing reproduced or ported |
| [task_20261224_083700_history-and-modified](tasks/task_20261224_083700_history-and-modified.md) — Undo after a mouse edit, the modified mark, MCP libraries | fix | 2026-12-24 | main | one history step per mouse edit; sliders, flips and scope commands mark the circuit; an unsaved circuit stays modified after a restart; `npm audit` clean; the package in `out/` is not rebuilt |
| [task_20261223_225300_nwjs-update](tasks/task_20261223_225300_nwjs-update.md) — NW.js 0.64.1 → 0.123.0 | verify | 2026-12-23 | main | official build for development, tests and the release; Linux x64 checked in the packaged app; GPU, a real printer, Windows and macOS unverified |
| [task_20261223_195200_print-and-panels](tasks/task_20261223_195200_print-and-panels.md) — printing on current Chromium, panels over the menu | fix | 2026-12-23 | main | the circuit is printed on NW.js 0.64.1 and 0.123.0; panels keep off the menu; a real printer, Windows and macOS unverified |
| [task_20261223_160427_save-to-open-file](tasks/task_20261223_160427_save-to-open-file.md) — Save writes to the opened file | fix | 2026-12-23 | main | Save and Save As write to disk; a changed or partly read file is not overwritten unasked; the native dialog, Windows and macOS unverified |
| [task_20261223_153334_desktop-runtime-research](tasks/task_20261223_153334_desktop-runtime-research.md) — should NW.js be replaced? | research | 2026-12-23 | main | spike [desktop-runtime.spike.md](../docs/desktop-runtime.spike.md): update NW.js, do not replace it |
| [task_20261223_140900_run-for](tasks/task_20261223_140900_run-for.md) — "Run for…": run the simulation for a set time | verify | 2026-12-23 | main | toolbar command over a run engine shared with agent runs; by-hand check in the desktop app owed (TD_20261223_140124_agent-manual-checks) |

Older completed tasks: [tasks/_index.md](tasks/_index.md); retired task files and the onboard-era dashboard: [session_history/](session_history/).

## Deferred (todos)

Register [todos/_index.md](todos/_index.md): 43 candidates · 1 promoted · 0 queued · 0 contested. **51 came from the upstream comparison of 2026-12-24:** 18 fix records in three waves ([upstream-fixes.md](todos/upstream-fixes.md); wave 1: models overwritten (done), chip inputs (done), convergence (done), state after load (done), source frequency (done), frozen canvas (done)) and 33 functions ([upstream-features.md](todos/upstream-features.md)). New: TD_20261224_123500_json-small-parts (small gates and op-amps lose their wires in JSON; next), TD_20261224_123500_unsaved-state. Promoted: TD_20261224_130735_gwt-update → task_20261224_140547_build-settings. The other 6: TD_20261224_145600_history-marks-order (a live scenario fails only in the full run), TD_20261223_160427_agent-json-old-led (agent import rejects its own JSON of old LEDs), TD_20261224_084500_history-gaps (sliders and switches without a history step), TD_20261223_140124_agent-manual-checks (owed manual checks; before a packaged release or a stepping-code change), TD_20261005_155200_cappar-retry-limit (verify first), TD_20261005_220500_run-rng-determinism (latches random from reset).

Other open work lives in the backlog of [audit/whole_20260930_173830.plan.md](audit/whole_20260930_173830.plan.md): ITEM-15 (CSP, active) · BL-A01…A16 · BL-B01…B06 · BL-C01…C11 · BL-D01…D03 (2026-10-02, circuit-language spike) · June BL-RD/BL-AR/BL-01…04 · proposed decisions PL_AUDIT_20260930_173830_DEC_01 (release build profile) and DEC_03 (element↔dialog cycle); PL_AGA backlog: Phase 16b (layout check for the remaining classes).

## Notes

- Verification tools: `npm run buildgwt && npm run test:live` ([tests/live/README.md](../tests/live/README.md), RULE_TEST_006); `npm run test:mcp` / `test:mcp-unit` (MCP); `npm run test:unit` (JUnit, solver).
- Tree at 2026-10-06: branch `master` = `origin/master`, the only local branch (merged `design/agent-mcp` and `feat/sparse-solver` deleted).

---

*Dashboard maintained by dev-flow commands. Each contributor updates only their own row context (e.g., adds itself to Contributors when joining a task). Hygiene: keep under ~80 lines; any contributor may rebuild it from `tasks/*.md` when in doubt. See `phases/status.md` (dev-flow skill).*
