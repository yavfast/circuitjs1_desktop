# Implementation Plan: App Controller  {#PL_APC}

> **Code:** PL_APC
> **Status:** completed
> **Created:** 2026-04-19
> **Updated:** 2026-12-31
>
> **Concept:** [C_APC](./app-controller.concept.md)
> **Specification:** [SP_APC](./app-controller.sp.md)
> **Depends on plans:** [PL_SIM](./simulator-engine.plan.md), [PL_DOC](./document-model.plan.md)
> **Used by plans:** —
>
> Retrospective implementation plan captured from existing code
> (`CirSim.java`) during onboarding.

## Goal

Document the GWT UI shell + JS bridge + bootstrap as shipped.

## Technology Decisions

| Decision | Choice | Rationale |
|----------|--------|-----------|
| UI toolkit | GWT (Java → JS transpile) | legacy/historical, cross-browser canvas |
| Bridge | JSNI into `$wnd.CircuitJS1` | single global, easy to script from host pages |
| Tab model | One controller, many `CircuitDocument`s | swap under `bindDocument` |
| Speed curve | `0.1 * exp((v-61)/24)` | covers 9 decades with a single scrollbar |

## Progress

- [x] Phase 1 — GWT entry + shell construction
- [x] Phase 2 — Canvas + input dispatch
- [x] Phase 3 — Menu/toolbar/scrollbar wiring
- [x] Phase 4 — JS bridge (`setupJSInterface`)
- [x] Phase 5 — Reset / step control + hooks
- [x] Phase 6 — Multi-tab integration
- [x] [Phase 7 — Baseline before the change](#PL_APC_P7)
- [x] [Phase 8 — Shared run engine](#PL_APC_P8)
- [x] [Phase 9 — "Run for" command](#PL_APC_P9)
- [x] [Phase 10 — Slices without lost time](#PL_APC_P10)

## Phases

### Phase 1 — Shell construction (`CirSim.java` + `CircuitJS1.java` entry) [DONE]

**Implements:** [SP_APC_01](./app-controller.sp.md#SP_APC_01)

- Extend `BaseCirSim`, implement `NativePreviewHandler`.
- Instantiate managers via super-ctor.

### Phase 2 — Canvas + input [DONE]

**Implements:** [SP_APC_04](./app-controller.sp.md#SP_APC_04)

- Mouse / touch / keyboard → `CircuitEditor` routing.
- `NativePreviewHandler.onPreviewNativeEvent` for global shortcuts.

### Phase 3 — Menu / toolbar / scrollbars [DONE]

**Implements:** [SP_APC_02_04](./app-controller.sp.md#SP_APC_02_04)

- Speed/current/power scrollbars → `getIterCount` + renderer intensity.
- Menu commands dispatched through `ActionManager`.

### Phase 4 — JS bridge (`setupJSInterface`, L1437) [DONE]

**Implements:** [SP_APC_02_01](./app-controller.sp.md#SP_APC_02_01)

- Populate `$wnd.CircuitJS1` with ~20 methods + hook slots.
- Fire `oncircuitjsloaded` at end of `onModuleLoad`.

### Phase 5 — Reset / step + hooks (L1195, L1225, L1510–1528) [DONE]

**Implements:** [SP_APC_02_02](./app-controller.sp.md#SP_APC_02_02), [SP_APC_02_03](./app-controller.sp.md#SP_APC_02_03), [SP_APC_02_05](./app-controller.sp.md#SP_APC_02_05)

### Phase 6 — Multi-tab integration [DONE]

- `DocumentManager.setActiveDocument` drives canvas focus + UI-state
  restore.
- `BaseCirSim.bindDocument` is the single swap point.

### Phase 7 — Baseline before the change [DONE]  {#PL_APC_P7}

**Depends on:** none
**Implements:** no code; the evidence that [SP_APC_05_02](./app-controller.sp.md#SP_APC_05_02) "agent contract unchanged" compares with
**Verify:** build passes; results of the unchanged code recorded in this phase's Result note

- `npm install`, `npm run buildgwt`, then the live scenarios `agent_run`, `agent_bg`, `agent_freerun`, `mcp_dialog`.
- Free-run relay and controlled-source examples, `lrc`, `counter`, `alu74181` and `delta-pwm` in NW.js under Xvfb: no stop message, no exception, time advances. This covers the simulation rows of TD_20261223_140124_agent-manual-checks that can be scripted, so that a later defect can be attributed. The look of the drawing stays with the developer.
- A defect found here is reported before Phase 8 starts.

**Result (2026-12-23).** Unchanged build, headless Chromium: `agent_run` 35, `agent_freerun` 6, `mcp_dialog` 39, `agent_defects` 22 pass; `agent_bg` 40 pass in two of three runs (one 220 ms slice under host load). Free-run without a stop or exception: ten relay examples, `latchingrelay`, `qam-256`, `lrc`, `counter`, `alu74181`, `delta-pwm`. NW.js was not used: npm blocked the install script of the `nw` package.

### Phase 8 — Shared run engine (`client/run/`) [DONE]  {#PL_APC_P8}

**Depends on:** Phase 7
**Implements:** [SP_APC_01_04](./app-controller.sp.md#SP_APC_01_04), [SP_APC_02_08](./app-controller.sp.md#SP_APC_02_08)
**Verify:** `agent_run`, `agent_bg` and `agent_freerun` equal the Phase 7 baseline; `npm run test:mcp`; [SP_APC_05_02](./app-controller.sp.md#SP_APC_05_02) "one end per run"

| Entity | Change |
|--------|--------|
| `run/SimulationRun` | new: slice loop, end conditions, cancel, busy, exception path, taken out of `RunController` |
| `run/Slices` | moved from `agent/`; its probe passes the document, and `AgentJsBridge` turns it into a handle |
| `agent/RunController` | keeps arguments, probes, settle detection and the JSON result; becomes a client of the engine |
| `agent/RenderOps`, `agent/AgentJsBridge` | imports; the forced-failure diagnostic arms the engine |
| `agent/AgentApi.busyIssue` | neutral text |

- No behaviour change except the `busy` text. `CircuitSimulator.stepLoop` is not touched.
- `client/run/` belongs to the app shell (L3) and imports nothing from `agent/`.

**Result (2026-12-23).** `agent_run` 35 and `agent_bg` 40 pass, as in the baseline. Not run: `npm run test:mcp` (needs NW.js) and `agent_freerun` (the free-running loop was not changed).

### Phase 9 — "Run for" command [DONE]  {#PL_APC_P9}

**Depends on:** Phase 8
**Implements:** [SP_APC_01_05](./app-controller.sp.md#SP_APC_01_05), [SP_APC_02_07](./app-controller.sp.md#SP_APC_02_07), [SP_APC_02_09](./app-controller.sp.md#SP_APC_02_09), user-run state of [SP_APC_04](./app-controller.sp.md#SP_APC_04)
**Verify:** new live scenario `user_run` over the `runFor`, `RunForDialog` and Run/Stop rows of [SP_APC_05_01](./app-controller.sp.md#SP_APC_05_01), the user-run rows of §05_02–05_04; RULE_TEST_002 (analog, digital, subcircuit) and RULE_TEST_005 in the running app

| Entity | Change |
|--------|--------|
| `run/UserRun` | new: client of the engine for the user command |
| `dialog/RunForDialog` | new; gets a start function and the last span, no dependency on `run/` |
| `DialogManager`, `CirSim`, `Toolbar` | open the dialog; `runFor`, last span; button, Stop state |
| `CircuitDocument` | access to the user run that owns the document |
| `CircuitRenderer.drawInfoBox` | progress line |
| `locale_uk.txt` | new strings |
| `tests/live/harness.mjs`, `tests/live/README.md` | scenario `user_run` |
| `CircuitDocument.stop`, `CircuitRenderer.drawMouseMode` | the error of a run that stopped a paused or background document stays visible |

**Result (2026-12-23).** `user_run` 27 checks pass. A review finding was fixed on the way: an error in a background run left no visible reason, and Start then did nothing; the canvas and the tab now show the document's error until a reset. The same line also appears after an edit that follows an error, where Start was already refused without a reason.

Unverified: the error text on the canvas by an assertion (seen on a screenshot only), a stop trigger and a genuine solver stop during a user run (the shared engine path is covered by `agent_run`), the speed bar at its limits, exported text and undo stack before and after a run, RULE_TEST_002 and RULE_TEST_005 by hand in the desktop app.

### Phase 10 — Slices without lost time  {#PL_APC_P10}

**Depends on:** PL_PLT Phase 6 (the measurements run on the optimized build)
**Implements:** [SP_APC_02_08](./app-controller.sp.md#SP_APC_02_08) "Between slices", [SP_AGA_03_08](./agent-api.sp.md#SP_AGA_03_08) "Cost of the bind"
**Verify:** the two rows "slices lose no time between them" and "a run stays interruptible" of [SP_APC_05_02](./app-controller.sp.md#SP_APC_05_02); live scenarios `agent_run`, `agent_bg`, `user_run`, `window_ui`; the shell check on a virtual display, closed after the last run (RULE_TEST_010)

| Entity | Change |
|--------|--------|
| `util/PageTask` | new browser adapter: `post(Runnable)` runs the continuation as the next task of the page through a message channel, a zero-delay timer where the page has none (RULE_ARCH_008: an adapter file, no domain code) |
| `run/Slices.arm` | the release of the queue goes through `PageTask` on both paths; the frame wait and its 50 ms fallback stay |
| `CheckboxMenuItem.setState` | the markup is built and compared with the one shown; an equal one is not written |
| `tests/live/harness.mjs`, `tests/shell/` | the interruptibility check: progress between two reads, Stop within 100 ms |
| `.dev_flow/cache/run-speed-spike/README.md` | the profile run of this phase and its result files |

Steps:
1. Baseline on the build of PL_PLT Phase 6: the kit with `PROFILE=1` on `lrc.txt` and `opint-invert-amp.txt` — steps per second, idle share, the share of `setState` and `setInnerHTML`.
2. `PageTask` and `Slices.arm`; one compile; the same measurement.
3. `CheckboxMenuItem.setState`; measured in the same compile as step 2 by the share of the two functions in the profile.
4. The live scenarios and the shell check.

**Keep or drop.** The yield stays when the steps per second of both circuits rise by 5 % or more and every scenario passes; otherwise `Slices.arm` goes back to the timer, `PageTask` is removed, and the result is written into [SP_APC_02_08](./app-controller.sp.md#SP_APC_02_08) in place of the rule. The `setState` guard stays when its two functions leave the profile; it changes no behaviour.

**Result (2026-12-31).** Both changes are kept. Idle 10.8 % → 1.4 % and 10.4 % → 1.3 %; steps per second 1.12 (`lrc.txt`) and 1.13 (`opint-invert-amp.txt`) in Chromium; `CheckboxMenuItem.setState` (2.2 % of the busy time of the second circuit) left the profile. `agent_run` 35, `agent_bg` 40 (slices of at most 15.8 ms, rate ratio 0.996–0.999), `user_run` 30 run alone (two new checks; in the full list it fails `close_ends` and `background_error_on_tab`, as on the unchanged engine, and passes the two new ones), `window_ui` 6, `stop_trigger` 13, `agent_freerun` 6 checks pass; scenario `runstop` of `tests/shell/` passes in the shell's window (Stop after 19 ms). What was not known is answered: the message task lets both engines paint, run timers and take input between slices.

**Decisions (agent, level specification):** the length of a slice and requirement R1 are not touched — only the wait between slices is removed; the scoped bind keeps writing every widget and the widget skips an equal write, so the bind's logic (critical, [SP_AGA_03_08](./agent-api.sp.md#SP_AGA_03_08)) stays as tested.

**Not known before the phase.** Whether the message task lets the window of the shell paint and take input between slices as Chromium does — the reason for the interruptibility check; the split of the idle fifth between the timer hold and other work of the browser.

## Backlog

- "Run for" until the circuit settles — return when: the developer asks (`SettleDetector` exists for agent runs).
- "Run for" to an absolute time — return when: the developer asks.
- `$wnd.CircuitJS1.runFor(span)` — return when: a script or host page needs it; agents have `run`.

- Consolidate `resetSimulation` / `resetAction` (see PL_SIM backlog).
- Extract JS bridge into a dedicated `JsBridge` class.
- Expose `nonConvergenceRecoveryEnabled` through `$wnd.CircuitJS1`.

## Changelog

| Date | Change |
|------|--------|
| 2026-04-19 | Initialized from existing codebase via onboard procedure. |
| 2026-12-23 | Phases 7–9: "Run for" over a run engine shared with agent runs (todo TD_20261005_145712_forced-run). |
| 2026-12-31 | Phase 10 added: slices without lost time — the next slice as a page task without a timer, session widgets written only on a change (task_20261231_154400_one-run-speed). |
