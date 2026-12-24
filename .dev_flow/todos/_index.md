<!-- Instantiated from the dev-flow todo_index template; relative links below resolve from this directory. -->

# Todos Register

This directory holds **deferred work captured by `/dev-flow todo`**: ideas the project might do later, each filed with the documentation it touches, a feasibility verdict, and a return trigger. A todo lives here only when **no owning plan exists** for the area. When a plan exists, the item goes in that plan's `## Backlog` section instead.

A todo is *deferred*, not committed work. Execution happens later via `/dev-flow do <description>`, which **re-runs a full analysis** (the entry below is a head-start, not a trusted final verdict, because context drifts) and marks the entry `promoted`. The `audit` phase grooms this register.

## Conventions

- **ID:** `TD_<YYYYMMDD_HHMMSS>_<slug>`. Immutable once assigned.
- **Status:** `candidate` → `promoted` / `dropped`; `queued` / `contested` → `promoted` / `dropped` only explicitly, with a reason.
- **Return trigger:** every entry names a date, event, task completion, file-change, or revisit cadence. No triggerless "later".
- **Heavy notes** go to a sibling `<ID>.md`; keep the index entry compact.

## Register

| ID | Description | Scope | Phase | Trigger | Status |
|----|-------------|-------|-------|---------|--------|
| [TD_20261005_145712_forced-run](#td_20261005_145712_forced-run--run-for-a-set-time) | User command: run the simulation as fast as possible for a set span (e.g. 100 ms) to skip start-up transients | Standard | concept addendum → spec → implement | `task_E_AGT` closed 2026-12-23 — due; or on developer request | promoted — task_20261223_140900_run-for (was candidate) |
| [TD_20261005_155200_cappar-retry-limit](#td_20261005_155200_cappar-retry-limit--cappartxt-warns-at-analysis) | **Verify first:** example `cappar.txt` warns "Failed to analyze circuit (retry limit)" and needs > 1.5 s wall clock for 1 ms | Trivial–Standard | fix | next validation / FindPathInfo change, or the next example-corpus sweep | candidate |
| [TD_20261005_220500_run-rng-determinism](#td_20261005_220500_run-rng-determinism--latches-settle-at-random-in-reset-runs) | Reset runs of latch examples (edgedff, jkff, cc2imp, delta-pwm, …) differ between runs: oscillating gates/op-amps draw from the unseeded `RandomUtils`; SP_AGA states runs deterministic "noise sources excepted" | Standard | spec decision → fix | the next change to `RandomUtils`/`GateElm`/`OpAmpElm`, or a sweep/Monte Carlo concept | candidate |
| [TD_20261223_140124_agent-manual-checks](#td_20261223_140124_agent-manual-checks--owed-manual-checks-of-the-agent-api-and-mcp-work) | Run the manual checks of the agent API / MCP work that nobody has observed (devmode UI, relays and controlled sources, packaged app, LAN agent, Claude Desktop), then fix what they find | Standard | verify → fix | before the next packaged release or before the stepping code changes ("Run for…"), or on developer request | candidate |
| [TD_20261223_153334_nwjs-update](#td_20261223_153334_nwjs-update--update-nwjs) | Update NW.js from 0.64.1-mod1 (Chromium 101, 2022) to the current official build | Standard | spec → implement | the developer's decision on the spike, or before the next packaged release | promoted — task_20261223_225300_nwjs-update (was candidate) |
| [TD_20261223_153334_save-to-open-file](#td_20261223_153334_save-to-open-file--save-writes-to-the-open-file) | **Data loss:** Save of an opened file does not write to it: it starts a download and marks the document saved at once | Standard | fix | next; independent of the runtime update | promoted — task_20261223_160427_save-to-open-file (was candidate) |
| [TD_20261223_160427_agent-json-old-led](#td_20261223_160427_agent-json-old-led--agent-import-rejects-exported-old-leds) | The agent's `importCircuit` rejects the app's own JSON export of circuits with the model `old-default-led` | Trivial–Standard | fix | the next change to agent import or model names | candidate |
| [TD_20261224_084500_history-gaps](#td_20261224_084500_history-gaps--edits-without-a-history-step) | A slider, a switch and scope properties change the circuit without a history step; a cancelled dialog leaves an empty one; scope properties do not set the modified mark | Trivial–Standard | improve | a user report, or the next change to the editor history | candidate |
| [TD_20261223_225629_mcp-sdk-advisories](#td_20261223_225629_mcp-sdk-advisories--update-the-mcp-sdk) | `npm audit` reports advisories for `@modelcontextprotocol/sdk` 1.31.0 and `zod` 4.6.5, both bundled into the in-app MCP server | Trivial–Standard | fix | the next change to `mcp/`, or before the next packaged release | promoted — task_20261224_083700_history-and-modified (was candidate) |
| [TD_20261223_231700_edit-history-and-modified](#td_20261223_231700_edit-history-and-modified--undo-and-the-modified-mark) | After drawing an element the first Undo changes nothing; a value changed by a slider does not mark the circuit as modified; an unsaved circuit without a file is restored as unmodified | Trivial–Standard | fix | next; before the next packaged release | promoted — task_20261224_083700_history-and-modified (was candidate) |
| [TD_20261223_193746_panel-positions](#td_20261223_193746_panel-positions--panels-open-over-the-menu) | After a restart the "Adjustable Sliders" panel covers the menu, the toolbar and the tabs; "Run for..." opens there too; the window title loses the circuit name; the progress line can be cut off | Trivial–Standard | fix | next; before the next packaged release | promoted — task_20261223_195200_print-and-panels (was candidate) |

Related, filed elsewhere: **TD_20261005_145712_sparse-solver** (sparse LU for large circuits) sits in the [PL_SIM backlog](../../docs/simulator-engine.plan.md#backlog), because the simulator plan owns the solver.

## Entries

### TD_20261005_145712_forced-run — Run for a set time

> **Status:** promoted — [task_20261223_140900_run-for](../tasks/task_20261223_140900_run-for.md) (was candidate) — **Created:** 2026-10-05

- **Idea:** A user-facing "Run for…" command. The user enters a span (e.g. `100 ms`), and the simulator advances that much simulated time as fast as it can, without wall-clock frame pacing or a repaint every frame. Then it stops or goes back to normal free-running, so the user can study the circuit in its settled state instead of watching start-up transients.
- **Relevant docs:** [C_AGA §3.4 Run](../../docs/agent-api.concept.md) (bounded run, run-until-settled), [SP_AGA_02_10 `run`](../../docs/agent-api.sp.md) and [JS_API `run`](../../docs/JS_API.md), [C_APC App Controller](../../docs/app-controller.concept.md) (menus, Run/Stop), [C_SIM](../../docs/simulator-engine.concept.md), [time-step-control skill](../skills/simulator/time-step-control.md).
- **Feasibility (at capture):** feasible. The engine work already exists: `agent/RunController` runs a bounded span in 20 ms slices that yield to the UI, can be cancelled, and has a budget and a settle mode. It uses the timestep loop that free-running frames also use (`CircuitSimulator.java` ~2006). Free-running is paced by wall-clock time (`runCircuit` / `FramePacing`, speed bar `160 × iterCount`). Today the user can only reach a bounded run through the agent API (`CircuitJS1Agent.callAsync("run", …)`). No menu, toolbar or `$wnd.CircuitJS1` command does it. The work is mostly a UI front-end over `RunController`'s span mode, plus deciding how it interacts with the document busy state.
- **Scope / suggested phase:** Standard. It is a new user-visible command that reuses existing contracts. Route: a short concept addendum (C_APC, citing C_AGA §3.4) → spec → implement → RULE_TEST_002 devmode check (analog, digital, subcircuit example) + a `tests/live` check.
- **Forks for pickup:** (1) where it lives: Simulate menu item + dialog, a Controls-dialog field, a hotkey, and/or a `$wnd.CircuitJS1.runFor(span)` script command; (2) "advance by Δt" vs "run to t = T"; also offer "run until settled" (it exists in the agent API); (3) what happens at the end: pause, or resume free-running at the speed-bar rate; (4) what is drawn during the run: a progress readout (t / target, Stop to cancel) and a repaint per slice or only at the end; scopes record every step anyway, so they show the last window when the run ends; (5) whether user edits during the run cancel it, as they do for agent runs (`BusyOwner`).
- **Context snapshot:** the developer's use case is skipping roughly 100 ms of start-up transients to study steady-state behaviour. Key files: `client/agent/RunController.java`, `client/CircuitSimulator.java` (`runCircuit`, `FramePacing`, shared step loop), `client/CirSim.java` (`stepSimulation`, JS bridge), the menu wiring in `MenuManager`.
- **Return trigger:** passed: `task_E_AGT` closed 2026-12-23. Its manual free-run checks were not run and are now TD_20261223_140124_agent-manual-checks: run its simulation rows before changing the stepping code, or a defect found later cannot be attributed.

### TD_20261005_155200_cappar-retry-limit — cappar.txt warns at analysis

> **Status:** candidate — **Created:** 2026-10-05 — found by the corpus sweep of task_20261005_153627_spike-solver-defects (agent-initiated)

- **Observation:** a `reset: true` run of the bundled example `cappar.txt` reports `Solver warning: Failed to analyze circuit (retry limit)` (`CircuitSimulator.preStampCircuit`, the validation retry loop, `i == 10` → `singularStabilizersActive` under recovery) and spends its 1.5 s budget before 1 ms of simulated time. Not caused by the fix (the warning comes from validation, which the fix does not touch); not compared against an older build.
- **Relevant docs:** [C_SIM](../../docs/simulator-engine.concept.md), [SP_SIM_02](../../docs/simulator-engine.sp.md) Errors (WIRE_LOOP / validation).
- **Feasibility (at capture):** unknown — first decide whether a parallel-capacitor example should hit the retry limit (likely a capacitor/voltage-source loop judged by FindPathInfo) or whether validation is too strict.
- **Scope / suggested phase:** Trivial–Standard — `fix` (verify first: open `cappar.txt` in devmode, read the log).
- **Context snapshot:** sweep script `/tmp` only (not kept); reproduce with `CircuitJS1Agent.callAsync('run', '{"span":"1 ms","reset":true,"budgetMs":1500}', console.log)` after loading the example.
- **Return trigger:** the next change to validation / FindPathInfo, or the next example-corpus sweep.

### TD_20261005_220500_run-rng-determinism — Latches settle at random in reset runs

> **Status:** candidate — **Created:** 2026-10-05 — found by the `solver_corpus` baseline of task_C_SLV (agent-initiated)

- **Observation:** on one build, two `run {reset: true, span: 200 × maxTimeStep}` of the same import gave different net voltages for `cc2imp.txt`, `cc2impn.txt`, `delta-pwm.txt`, `edgedff.txt` (a latch output 0 V vs 5 V), `jkff.txt`, `peak-detect.txt`, `ujtosc.txt` — not every time. `GateElm.doStep` (~L271) keeps or flips an oscillating output by `RandomUtils.getRand(10)`, and `OpAmpElm` draws from the same unseeded static `java.util.Random`. The skill `automation/agent-run-behaviour.md` says "no effect on results was observed", and SP_AGA §02_10 / C_AGA_03_04 promise determinism "from reset; noise sources excepted".
- **Relevant docs:** [SP_AGA §02_10](../../docs/agent-api.sp.md), [C_AGA](../../docs/agent-api.concept.md), skill `automation/agent-run-behaviour.md`.
- **Feasibility (at capture):** feasible — e.g. a per-document seeded generator reset by `resetAction`, or document the exception in SP_AGA and the skill. Needs a decision (which elements, seed scope).
- **Scope / suggested phase:** Standard — a spec decision, then `fix`; `solver_corpus` (PL_SLV) then needs no re-runs for latches.
- **Context snapshot:** the `solver_corpus` fixture excludes these examples as `nondeterministic`; compare mode re-runs a differing example up to twice.
- **Return trigger:** the next change to `RandomUtils`, `GateElm` or `OpAmpElm`, or a concept that needs repeatable sweeps/Monte Carlo over logic circuits.

### TD_20261223_140124_agent-manual-checks — Owed manual checks of the agent API and MCP work

> **Status:** candidate — **Created:** 2026-12-23 14:01 — moved from [task_E_AGT](../tasks/task_E_AGT.md), closed by the developer with these checks `unobserved`

- **Idea:** run the checks below, record the results, fix the defects they show.
- **In devmode, simulation:** relays and controlled sources free-running; `lrc`, `counter`, `alu74181`, `delta-pwm` (labels), the `onanalyze` hook; an analog, a digital and a subcircuit example after the run-stepping changes (RULE_TEST_002).
- **In devmode, UI:** tab close and hint flow (RULE_TEST_005); editor undo and element IDs; undo menu labels; catalogue under Small Grid; MCP info dialog in EN and UK; the active tab during background operations; transformer drawing (Custom/flip), TappedTransformer handle resize (secondary ≥ 128 px), `ringmod.txt`, `converter.txt`.
- **"Run for..." (PL_APC Phase 9):** the button, dialog, progress and Stop on an analog, a digital and a subcircuit example; a genuine solver stop and a stop trigger during a run; the speed bar at its limits; exported text and undo unchanged by a run. Observed 2026-12-23 on two analog examples (NW.js 0.123.0, Xvfb): button, dialog, wrong text, progress, Stop, a run started from free running, an edit during a run; digital and subcircuit examples remain. (`test:mcp` after the run-engine extraction passed on NW.js 0.123.0 on 2026-12-23, not on 0.64.1.)
- **Save (SP_FBR_02_05):** Save on Windows and macOS. (The native KDE dialog with cancel and replace was observed on 0.123.0 on 2026-12-23.)
- **Packaged build:** the instance record is removed on window-manager close. (On File → Exit: observed on 0.123.0, 2026-12-23.)
- **MCP rows:** SP_MCP_05_01 hidden window and SP_MCP_05_03 private-network agent ([tests/mcp/README.md](../../tests/mcp/README.md#manual-rows)); SP_MCB_05_01 Claude Desktop over the bridge ([mcp/bridge/README.md](../../mcp/bridge/README.md#manual-rows)), which also keeps [PL_AGS Phase 4](../../docs/agent-skill.plan.md#PL_AGS_P4) and an acceptance criterion of the [epic](../../docs/agent-automation.epic.md) open.
- **Relevant docs:** steps in the Result blocks of [agent-api.plan.md](../../docs/agent-api.plan.md) and [mcp-server.plan.md](../../docs/mcp-server.plan.md).
- **Partly covered:** on 2026-12-23 relay, controlled-source, `counter`, `alu74181` and `delta-pwm` examples free-ran headless with no stop and no exception (PL_APC Phase 7). On 2026-10-06 a scripted run in the real NW.js app free-ran `lrc`, `counter` and `alu74181` with no exceptions ([nw_check.mjs](../cache/sparse-spike/nw_check.mjs)); nobody looked at the drawing. Its `ROOT` path is hard-coded and must be set to the checkout.
- **Feasibility (at capture):** feasible; many devmode rows can be scripted in NW.js under Xvfb first, which leaves the drawing, the window manager, the LAN and Claude Desktop to a person. Needs Maven, `npm install` and `npm run buildgwt`.
- **Return trigger:** before the next packaged release, before a change to the stepping code (TD_20261005_145712_forced-run), or on developer request.

### TD_20261223_153334_nwjs-update — Update NW.js

> **Status:** promoted — [task_20261223_225300_nwjs-update](../tasks/task_20261223_225300_nwjs-update.md) (was candidate) — **Created:** 2026-12-23 15:33 — follow-up of [desktop-runtime.spike.md](../../docs/desktop-runtime.spike.md)

- **Trial done 2026-12-23** on 0.123.0: MCP end-to-end 59 rows pass, the 0.64.1 profile is kept, simulation and "Run for" work ([Entry 3](../../docs/desktop-runtime.spike.md)).
- **Idea:** change the version, download source and `nw-builder` in `scripts/dev_n_build.js` and `package.json`.
- **Checked 2026-12-23** by mouse and keyboard under Xvfb with the KDE file dialogs: native Save As (cancel, new file, replace declined and accepted), Ctrl+S, Open, "Run for...", drawing, zoom, undo, picture export and clipboard, the unsaved-changes prompt on exit work. Audio plays to its end without an error and the recorded tone is right (159 Hz); nobody listened to it.
- **Printing** gave an empty page on 0.123.0 (0.64.1 printed the circuit); fixed the same day, checked on both versions ([task](../tasks/task_20261223_195200_print-and-panels.md)). No known obstacle is left.
- **To check:** packaging with `nw-builder`; whether a profile used by the new version still opens in the old one; a real display with a GPU; Windows and macOS; the archive grows from 68 MB to about 197 MB.
- **Relevant docs:** [C_PLT](../../docs/platform-bridge.concept.md), [mcp-server.sp.md](../../docs/mcp-server.sp.md), skill `gwt/build-pipeline.md`.
- **Return trigger:** the developer's decision on the spike, or before the next packaged release.

### TD_20261223_153334_save-to-open-file — Save writes to the open file

> **Status:** promoted — [task_20261223_160427_save-to-open-file](../tasks/task_20261223_160427_save-to-open-file.md) (was candidate) — **Created:** 2026-12-23 15:33 — agent-initiated; confirmed the same day on NW.js 0.123.0

- **Observation:** `CirSim.nodeSave` ignores the directory of `filePath` and starts a download with the file's base name; `ActionManager` then clears the modified flag without knowing whether the download was completed. `PathFileAdapter.write` can already write to a path.
- **Confirmed:** a file opened by path, changed, then Save: the file was unchanged two seconds later, a temporary download file appeared, and the document was already marked as saved. Closing the save dialog without a choice would therefore lose the change unnoticed. Files opened through the file picker were not tried.
- **Return trigger:** next; it does not depend on the runtime update.

### TD_20261223_160427_agent-json-old-led — Agent import rejects exported old LEDs

> **Status:** candidate — **Created:** 2026-12-23 16:04 — agent-initiated, observed

- **Observation:** `exportCircuit` (JSON) and then `importCircuit` of the bundled examples `ledflasher`, `relayctr`, `joule-thief` and `traffic` fails with `invalid_value`: "names no diode model of the session: 'old-default-led'". The export writes an internal model name that `ImportOps` (model name check) does not accept. The other 331 examples pass. A user's open of such a file finds the model.
- **Relevant docs:** [SP_AGA](../../docs/agent-api.sp.md) §01_13 "Internal", §03_03 "Model names".
- **Return trigger:** the next change to agent import or model names.

### TD_20261223_193746_panel-positions — Panels open over the menu

> **Status:** promoted — [task_20261223_195200_print-and-panels](../tasks/task_20261223_195200_print-and-panels.md) (was candidate) — **Created:** 2026-12-23 19:37 — agent-initiated, observed on NW.js 0.64.1 and 0.123.0

- **Sliders panel:** start with a circuit that has sliders (the default `lrc`), quit, start again: the panel opens at the top left corner, over the menu, the buttons and the tabs, until it is dragged away. `SlidersDialog.pos` is stored as `0,0` at start-up: `Dialog.hide()` stores the position of a dialog that was never placed, and the next start restores it.
- **"Run for..." dialog:** opens at the same corner the first time and every time after: `PopupPanel.show()` calls the overridden `setPopupPosition`, which sets `positionExplicitlySet`, so `ensureInitialPosition` never centred. The same holds for `McpServerDialog` and `ShowLogDialog`; the other dialogs call `center()`.
- **Window title:** after a session restore it is "CircuitJS1 Desktop Mod 1.3.2" without the circuit name until the title next changes.
- **Progress line:** "Run for: 13%, 262.305 ms of 2 s" runs past the right edge of the window when the info box is narrow (circuit with three scopes, 1300 px).
- **Fix must also** ignore a stored `0,0`, because existing profiles already hold it.
- **Relevant docs:** [SP_APC §02_09](../../docs/app-controller.sp.md).
- **Return trigger:** next; before the next packaged release.

### TD_20261224_084500_history-gaps — Edits without a history step

> **Status:** candidate — **Created:** 2026-12-24 08:45 — agent-initiated, from the code while fixing [task_20261224_083700_history-and-modified](../tasks/task_20261224_083700_history-and-modified.md); not tried in the app

- **No step of its own:** a slider change and a switch toggle. The next Undo takes them back together with the edit before them; Redo brings both back.
- **An empty step:** the properties, sliders and "Other Options" dialogs push the state when they open, so after Cancel one Undo changes nothing visible.
- **Modified mark:** changes made in the scope properties dialog and view settings stored in the file (current dots, speed bars) do not set it.
- **Relevant docs:** [SP_UND §02_01](../../docs/commands-undo.sp.md#SP_UND_02_01), [SP_EDI §02_02](../../docs/canvas-editor.sp.md#SP_EDI_02_02).
- **Return trigger:** a user report, or the next change to the editor history.

### TD_20261223_225629_mcp-sdk-advisories — Update the MCP SDK

> **Status:** promoted — [task_20261224_083700_history-and-modified](../tasks/task_20261224_083700_history-and-modified.md) (was candidate) — **Created:** 2026-12-23 22:56 — agent-initiated, from `npm audit`

- **Observation:** advisories against `@modelcontextprotocol/sdk` ≤ 1.31.0 (memory exhaustion by one request, task sessions, bearer tokens, client redirects) and `zod` < 4.6.6 (memory exhaustion). Fixed versions: 1.32.3 and 4.6.7. Which of them reach this server was not checked; it uses the core `Server` with its own HTTP transport and has no OAuth.
- **Scope:** raise both versions, rebuild the bundle, `npm run test:mcp-unit` and `npm run test:mcp`. The bridge in `mcp/bridge` has its own dependency list.
- **Return trigger:** the next change to `mcp/`, or before the next packaged release.

### TD_20261223_231700_edit-history-and-modified — Undo and the modified mark

> **Status:** promoted — [task_20261224_083700_history-and-modified](../tasks/task_20261224_083700_history-and-modified.md) (was candidate) — **Created:** 2026-12-23 23:17 — agent-initiated, observed on NW.js 0.123.0; the causes are in the application code

- **Undo needs two presses after drawing.** `CircuitEditor.onMouseUp` calls `pushUndo()` after the element is added, so the newest entry equals the present state and the first Undo restores the same circuit. The state before the gesture was already pushed at the mouse press. A fix must keep the agent transaction rules (SP_AGA §04_01) and the held switch.
- **Slider.** Moving an "Adjustable Sliders" slider changes the value but not the modified mark, so nothing warns before the change is lost.
- **Restored session.** `DocumentManager.saveSession` stores `modified` only for a document with a file path. A changed circuit that was never saved comes back unmodified, and closing its tab would then not ask (not tried).
- **Relevant docs:** [SP_DOC §02_04](../../docs/document-model.sp.md#SP_DOC_02_04), [SP_FBR](../../docs/browser-file-bridge.sp.md).
- **Return trigger:** next; before the next packaged release.

---

*Created and groomed by `/dev-flow todo` and `/dev-flow audit`.*
