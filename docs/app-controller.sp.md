# App Controller — Specification  {#SP_APC}

> **Code:** SP_APC
> **Status:** active
> **Created:** 2026-04-19
> **Updated:** 2026-12-31
>
> **Concept:** [C_APC](./app-controller.concept.md)
> **Depends on specs:** [SP_SIM](./simulator-engine.sp.md), [SP_DOC](./document-model.sp.md), [SP_TAB](./ui-tabs.sp.md), [SP_LUW](./legacy-ui-wrappers.sp.md), [SP_USR](./user-preferences.sp.md), [SP_EDI](./canvas-editor.sp.md), [SP_MEN](./menus-actions.sp.md)
> **Used by specs:** —
> **Plan:** [app-controller.plan.md](./app-controller.plan.md)
>
> Backing analysis: `.dev_flow/onboard/analysis/layer3__simulator-core.md` §2.4, §11.
> Defines the `CirSim` controller surface, the `$wnd.CircuitJS1` JS bridge contract, where the `$wnd.CircuitJS1Agent` export ([SP_AGA](./agent-api.sp.md)) and the in-app MCP server ([SP_MCP](./mcp-server.sp.md)) hook in, and the bootstrap/shutdown sequence.

## 01. Data Structures  {#SP_APC_01}

> Implements: [C_APC_02](./app-controller.concept.md#C_APC_02)

### 01_01. CirSim owned widgets  {#SP_APC_01_01}

| Field | Type | Purpose |
|-------|------|---------|
| canvas | Canvas | GWT drawing surface |
| speedBar | Scrollbar | simulation speed (0..100) |
| currentBar | Scrollbar | display current intensity |
| powerBar | Scrollbar | display power intensity |
| timeStepBar | Scrollbar | maximum time step; set from code by `ControlsDialog.syncTimeStepBar()` without firing its command |
| mcpServerStatus | McpServerStatus | session state of the in-app MCP server (state, reason, instance ID, address/URLs, tool-call count) and its preferences; updated through `AgentJsBridge`, read by the Options menu item and `McpServerDialog` |
| mainMenuBar | MenuBar | top-level menu |
| buttonBar | HorizontalPanel | toolbar buttons |
| tabBarPanel | TabBarPanel | multi-tab header |

### 01_02. JS-bridge object  {#SP_APC_01_02}

`$wnd.CircuitJS1` (a fresh object assigned by `setupJSInterface`):

| Member | Kind | Arity | Description |
|--------|------|-------|-------------|
| setSimRunning(b) | method | 1 | start/stop (`scriptSetSimRunning`: ends an agent run of the active document first) |
| isRunning() | method | 0 | → bool |
| getTime() | method | 0 | → seconds |
| getTimeStep() / setTimeStep(v) | method | 0/1 | dt |
| getMaxTimeStep()/setMaxTimeStep(v) | method | 0/1 | maxDt |
| resetSimulation() | method | 0 | full reset |
| stepSimulation() | method | 0 | single step |
| getSimInfo() | method | 0 | → JSON info |
| getNodeVoltage(name) | method | 1 | probe by label, from the active document's own labelled nodes |
| setExtVoltage(name, v) | method | 2 | external source drive |
| onupdate / onanalyze / ontimestep / onsvgrendered | callback slot | — | user-assigned hooks |
| element / scope / log / circuit IO | methods | — | see source |

`$wnd.oncircuitjsloaded` is a window-level slot, called once with `$wnd.CircuitJS1` by `callLoadedHook()`.

### 01_03. Agent API export  {#SP_APC_01_03}

`$wnd.CircuitJS1Agent` (installed by `AgentJsBridge.install(this)` at the end of `setupJSInterface`; contracts in [SP_AGA_02](./agent-api.sp.md#SP_AGA_02)):

| Member | Kind | Arity | Description |
|--------|------|-------|-------------|
| call(op, argsJson) | method | 2 | synchronous contract → result JSON |
| callAsync(op, argsJson, callback) | method | 3 | sliced asynchronous contract (`run`, `render`) |
| reportError(message) | method | 1 | pass a JS caller's unexpected exception to the global handler |
| debug* | methods | — | live-harness diagnostics, not contracts |

### 01_04. SimulationRun  {#SP_APC_01_04}

The run engine shared by user runs and agent runs. One instance is one run of one document; it lives from its start to its end and is not persisted.

| Field | Type | Constraints | Description |
|-------|------|-------------|-------------|
| doc | CircuitDocument | not null | The document the run steps |
| span | double | > 0 (s) | Simulated time to cover |
| budgetMs | int? | > 0; absent for user runs | Wall-clock limit |
| repaintIntervalMs | int | ≥ 0 | Shortest wall time between two repaints of the visible document; 0 = after every slice |
| tStart, tEnd | double | tEnd = tStart + span | Set in the first slice, after the analysis |
| reason | enum? | absent while running | `SPAN_REACHED`, `SOLVER_STOP`, `STOP_TRIGGER`, `BUDGET_EXHAUSTED`, `CANCELLED`, or `CLIENT` (the client's own end condition, e.g. settled) |

Invariants:
- At most one run owns a document; the owner is the document's `BusyOwner` ([SP_AGA_04_02](./agent-api.sp.md#SP_AGA_04_02)).
- The end is reported to the client exactly once, whatever ended the run.
- The engine knows neither JSON nor the Agent API nor any widget.

### 01_05. Last span  {#SP_APC_01_05}

The text last accepted by the "Run for" dialog. Session-scoped (`CirSim`), initial value `100 ms`, not saved between sessions.

## 02. Contracts  {#SP_APC_02}

### 02_01. setupJSInterface  {#SP_APC_02_01}

Purpose: install `$wnd.CircuitJS1` methods via JSNI.

Processing:
    FUNCTION setupJSInterface():
        // JSNI block:
        var that = this
        $wnd.CircuitJS1 = {
            setSimRunning: $entry(function(run) { that.@CirSim::scriptSetSimRunning(Z)(run) }),
            // ... one $entry-wrapped member per method listed in SP_APC_01_02
        }
        // hook slots are absent until the user assigns them
        @AgentJsBridge::install(CirSim)(that)       // $wnd.CircuitJS1Agent (SP_APC_01_03)

### 02_02. resetSimulation  {#SP_APC_02_02}

Purpose: JS-exposed full reset.

Processing:
    doc.cancelAgentRun()              // SP_AGA_04_02: a scripted reset ends an agent run first
    stop running; lastIterTime = 0
    resetAction()                     // SP_SIM_02_05: the reset of the button

### 02_03. stepSimulation  {#SP_APC_02_03}

Purpose: JS-exposed single-step, overriding pacing.

Processing:
    doc.cancelAgentRun()              // SP_AGA_04_02
    if doc.isRunning(): setSimRunning(false)
    if analyzeFlag: simulator.analyzeCircuit()
    if simulator.needsStamp: simulator.preStampAndStampCircuit()
    lastIterTime = now - 1000     // bypass stepRate gate
    simulator.runCircuit(true)

### 02_04. getIterCount  {#SP_APC_02_04}

Purpose: map speed scrollbar to iteration rate.

Input: `speedBar.getValue()` in `[0..100]`.
Output: `double iterCount = 0.1 * exp((v - 61) / 24)`.

### 02_05. JS hooks  {#SP_APC_02_05}

- `callAnalyzeHook()` — fired at end of `analyzeCircuit`.
- `callTimeStepHook()` — fired after each committed timestep.
- `callUpdateHook()` — fired after frame render.
- `callSVGRenderedHook(svgXml)` — fired after SVG export.
- `callLoadedHook()` — calls `$wnd.oncircuitjsloaded($wnd.CircuitJS1)` once, at the end of `init()` after `markStartupCompleted()`.

Each guards against missing slot (`if (fn) fn()`). `callAnalyzeHook` and `callTimeStepHook` first return without calling while `visibleWhileBound != null && getActiveDocument() != visibleWhileBound` — a `DocumentScope` has a background document bound ([SP_AGA_06_01](./agent-api.sp.md#SP_AGA_06_01) item 17).

### 02_06. clearCircuit  {#SP_APC_02_06}

Purpose: JS-exposed content replacement of the active document.

Processing:
    doc.undoManager.sealTransaction()   // SP_AGA_04_01
    delete every element; clear elmList, node lists, label/ground registries
    scope count 0; adjustables reset; zero t, timeStepAccum, lastIterTime
    doc.resetElementIds()               // SP_AGA_03_02
    needAnalyze(); repaint()

### 02_07. runFor  {#SP_APC_02_07}

> **Criticality:** high

Purpose: start a user run of the active document ([C_APC_03_03](./app-controller.concept.md#C_APC_03_03)).

Input: `span` — double, simulated seconds, > 0.

Output: `null` when the run started, else the refusal:
| Refusal | Condition | Message shown by the dialog |
|---------|-----------|------------------------------|
| EMPTY | the document has no elements | "The circuit is empty." |
| STOPPED | the document is in a stop state (solver stop or error) | "The simulation has stopped with an error. Reset it first." |

Processing:

    doc ← active document
    doc.cancelAgentRun()                 // any run that owns it, as Run/Stop does
    IF doc has no elements: RETURN EMPTY
    IF doc in stop state: RETURN STOPPED
    setSimRunning(false)                 // the run ends paused
    start SimulationRun(doc, span, no budget, repaintIntervalMs = 100)
    refresh the Run/Stop button
    RETURN null

    ON END (any reason):
        refresh the Run/Stop button; repaint when doc is the visible tab

Rules:
- The run ends after the first timestep that reaches `tEnd`, so it covers at least `span` and overshoots by less than one timestep. A span shorter than a timestep takes one timestep.
- There is no wall-clock limit; the user ends a long run with Stop.
- The document's running flag is false during and after the run.
- A solver stop shows the usual message and the tab's error state, also when the run ended in a background tab: the canvas shows the document's error until a reset, even after a later analysis cleared the simulator's own message. A stop trigger ends the run after its timestep.
- An exception in a slice stops the document and reaches the global handler, as for an agent run.
- The run changes no circuit data: no undo entry, no modified flag.

### 02_08. SimulationRun engine  {#SP_APC_02_08}

> **Criticality:** critical

Purpose: step one document in slices until an end condition holds. Consumers: `runFor` ([§02_07](#SP_APC_02_07)) and the agent `run` ([SP_AGA_02_10](./agent-api.sp.md#SP_AGA_02_10)).

| Operation | Behaviour |
|-----------|-----------|
| `start()` | Marks the document busy and queues the first slice |
| `cancel()` | Between slices: the run ends now with `CANCELLED`. Inside a slice: at that slice's boundary |
| `getElapsed()`, `getSpan()` | Simulated seconds; `getElapsed()` is 0 before the first slice and never exceeds the span |

Client callbacks:
| Callback | When | Agent run | User run |
|----------|------|-----------|----------|
| `onFirstSlice()` | first slice, document bound, before the analysis | reset when asked | none |
| `onStarted(tStart)` | after the analysis, before the first step | first sample, settle detector | none |
| `onStep(t, forced)` → boolean | after every timestep, forced ones included | probes, settle; true ends the run with `CLIENT` (ignored for a forced step) | returns false |
| `onSliceEnd()` | after every slice, document unbound | collects solver events | none |
| `onEnd(reason, failure)` | once, busy already cleared | builds the result | §02_07 "ON END" |

End conditions are checked after every step in this order: cancel, solver stop, stop trigger, `tEnd` reached, client condition, budget. This is the order of [SP_AGA_02_10](./agent-api.sp.md#SP_AGA_02_10); the agent contract does not change.

Slices, their queue, the 20 ms bound and the visible-tab guarantee are those of [SP_AGA_03_08](./agent-api.sp.md#SP_AGA_03_08) R1, for both kinds of run. At the end the free-run pacing restarts (`lastIterTime = 0`).

**Between slices.** A slice ends at its work deadline and queues the next one. The release of the queue is a task of its own in both cases below, so the browser takes input and paints between any two slices:
- **A frame is owed** (R1: the active document free-runs and is not the document of a run). The queue waits for that frame, at most 50 ms, as before.
- **No frame is owed** (the active document is stopped, or it is the document of a run). The next slice starts as the next task of the page, with no timer in between. A zero-delay timer is not such a task: once timers nest, the browser holds each back by 4 ms, which was the idle fifth of the wall time of every run in the spike ([run-speed.spike.md](./run-speed.spike.md), M1).

The task without a timer is one operation of a browser adapter in `client/util/` (RULE_ARCH_008): it posts a message to a channel of the page and runs the continuation when the message arrives; a page without such a channel gets the zero-delay timer. The adapter knows nothing of slices or documents.

Unchanged by this: the length of a slice, the order of the queue, the frame between slices where one is owed, the repaint of a visible run by `repaintIntervalMs`, a cancel at the next slice boundary.

Measured on 2026-12-31 on the optimized script, a background document, medians of five runs: the idle share of the wall time fell from 10.8 % to 1.4 % (`lrc.txt`) and from 10.4 % to 1.3 % (`opint-invert-amp.txt`); steps per second in headless Chromium 130 100 → 145 500 (1.12) and 3 280 → 3 700 (1.13), in WebKitGTK 187 400 and 5 570 after the change (no session of this phase measured the script before it there; the sessions of PL_PLT Phase 6 gave 172 000 and about 4 900 on the optimized script, and a WebKitGTK figure depends on the session). During a user run a 10 ms timer of the page fired 7 times in 200 ms in Chromium and 12 times in the shell's window, frames went on (11 and 12 in 200 ms), and a pointer press on Stop ended the run after 18 ms and 19 ms.

**Rollback.** The release of the queue goes back to the zero-delay timer in one place (`Slices.arm`); the adapter has no other caller.

### 02_09. "Run for" user interface  {#SP_APC_02_09}

**Toolbar.**
- A button titled "Run for..." stands right after Run/Stop and opens the dialog.
- While a user run owns the active document, Run/Stop shows the Stop icon and title, and a click only cancels the run. It does not start free-running.
- The button follows the active tab: switching tabs shows the state of the tab switched to.
- During an agent run the Run/Stop button behaves as before.

**Dialog** `RunForDialog`, opened through `DialogManager`:
- One text field, "Simulated time (e.g. 100 ms):", filled with the last span and selected; buttons "Run" and "Cancel".
- Accepts `<number>[ ][SI prefix][s]` (`UnitValues.parse(text, "s")`) greater than 0. A number without a prefix is in seconds.
- Run or Enter with a valid span: starts the run; the dialog closes when it started, otherwise it stays open with the refusal message.
- An invalid text: the dialog stays open with "Enter a time greater than 0, e.g. 100 ms."
- Cancel or Esc closes it without a run.

**Progress.** While a user run owns the visible document, the info box has the line "Run for: `<percent>`% of `<span>`", short enough for the 160 px beside the scopes. The elapsed time is left out: with no element under the mouse the first line shows the time `t`. The speed factor "(Nx)" is left out, because the speed bar does not pace the run. With the info box hidden, the Stop state of the button is the only sign.

All texts go through `Locale.LS`; Ukrainian strings are added.

## 03. Validation Rules  {#SP_APC_03}

- `setSimRunning(true)` is a no-op when `activeDocument.errorMessage != null`.
- `getNodeVoltage(name)` returns 0 for unknown labels and for a label on ground (does not throw).
- JS-bridge methods must be callable from any frame; never block.

## 04. State Transitions  {#SP_APC_04}

Bootstrap:

    [pre-boot] --onModuleLoad--> [managers-built]
    [managers-built] --buildUI--> [ui-ready]
    [ui-ready] --restoreSession, then the circuit of the page's address (SP_DOC_02_09)--> [tabs-loaded]
    [tabs-loaded] --setupJSInterface (+ CircuitJS1Agent)--> [js-ready]
    [js-ready] --AgentJsBridge.startMcpServer--> [mcp-started]
    [mcp-started] --resetAction + setSimRunning(circuitInfo.running)--> [reset]
    [reset] --markStartupCompleted--> [ready]      // agent contracts stop answering not_ready
    [ready] --callLoadedHook (oncircuitjsloaded), DesktopOpen.start (SP_PLT_02_08)--> [live]

Shutdown: File → Exit → `stopMcpServer()` → close the window (the server also stops on window unload).

Frame cycle (live):

    [idle] --Timer tick--> [busy? skip] | [analyzing?] --> [stamping?] --> [running] --> [rendering] --> [idle]

User run of a document:

    [idle] --runFor accepted--> [user run]
    [user run] --span reached | solver stop | stop trigger | cancel--> [idle, paused]

Cancel sources are those of [SP_AGA_04_02](./agent-api.sp.md#SP_AGA_04_02). Tab activation is not one. An agent mutation or `run` on the document meanwhile is rejected with `busy`.

## 05. Verification Criteria  {#SP_APC_05}

### 05_01. Functional Expectations  {#SP_APC_05_01}

| Contract | Scenario | Expected |
|----------|----------|----------|
| setupJSInterface | page load | $wnd.CircuitJS1.setSimRunning and $wnd.CircuitJS1Agent.call are functions |
| oncircuitjsloaded | page load | fires once, after start-up completed; CircuitJS1Agent.call does not answer not_ready from it |
| resetSimulation | from JS | time==0, no stop msg, canvas repaints |
| stepSimulation | after stop | one timestep advances |
| getIterCount | speed=61 | returns 0.1 |
| hooks | user sets onupdate | invoked after each frame |
| runFor | RC circuit, stopped, 100 ms | time grows by at least 100 ms and less than 100 ms + one step; paused |
| runFor | the same from free-running | same span; paused afterwards |
| runFor | speed bar at 1 and at maximum | same simulated span; the speed bar is unchanged |
| runFor | span below one timestep | exactly one timestep |
| runFor | empty circuit; document in a stop state | EMPTY; STOPPED; no step, dialog stays open |
| RunForDialog | `100 ms`, `0.1`, `100m`, `2us` | accepted as 0.1, 0.1, 0.1, 2e-6 s |
| RunForDialog | empty, `abc`, `0`, `-5 ms`, `5 V` | refused with the message; no run |
| Run/Stop | click during a user run | run ends; paused, not free-running |

### 05_02. Invariant Checks  {#SP_APC_05_02}

| Invariant | Verification |
|-----------|-------------|
| single CirSim | GWT entry point instantiates once |
| JS bridge reinstall | re-calling setupJSInterface assigns fresh `CircuitJS1` and `CircuitJS1Agent` objects (hook slots set on the old `CircuitJS1` object are dropped) |
| active doc only free-runs | inactive docs' SimulationLoop is stopped; agent runs step background documents in slices through `DocumentScope` |
| one end per run | the client's `onEnd` fires once for every end reason, a cancel inside a slice included |
| agent contract unchanged | live scenarios `agent_run` and `agent_bg` pass with their check counts unchanged |
| run leaves the circuit alone | exported text and the undo stack are the same before and after a user run |
| hooks follow the visible tab | no `onanalyze`/`ontimestep` call while a background document is bound |
| slices lose no time between them | the kit of `.dev_flow/cache/run-speed-spike/` with a CPU profile on `lrc.txt` and `opint-invert-amp.txt`, a background document, the active one stopped: the idle share of the wall time falls from about 10 % to under 3 %, and the steps per second rise by 5 % or more; R1 holds as before (`agent_run`, `agent_bg` with their check counts unchanged; `user_run` with the two checks of the next row added) |
| a run stays interruptible | in the window of the shell and in Chromium: during a user run on the active document the simulated time advances between two reads 200 ms apart while frames and a 10 ms timer of the page are served (at least 3 frames and 4 timer calls), and a pointer press on Stop ends the run within 100 ms — live scenario `user_run` (`progress_frames_timers`, `pointer_stop_within_100ms`) and scenario `runstop` of `tests/shell/` |

### 05_03. Integration Scenarios  {#SP_APC_05_03}

| Scenario | Steps | Expected |
|----------|-------|----------|
| Host page drives sim | onload → setSimRunning(true) → read getTime | monotonic |
| SVG export | menu Export SVG | onsvgrendered fires with svg string |
| Tab switch | user clicks tab | canvas redraws with new doc's transform |
| Tab switch during a user run | runFor on A → activate B → wait → activate A | B's state is undisturbed; A covered the full span and is paused; the button shows Start on B and Stop on A while A runs |
| Edit during a user run | runFor → drag a part | the run ends first, then the edit applies; paused |
| Close during a user run | runFor → close the tab | no further step, no exception |
| User run over an agent run | agent `run` → runFor | the agent gets `cancelled`; the user run starts |
| Agent call during a user run | runFor → agent `applyEdits`, `run` | `busy`; the user run goes on |

### 05_04. Edge Cases  {#SP_APC_05_04}

| Case | Expected |
|------|----------|
| setTimeStep(0) | ignored / clamped to minTimeStep |
| setExtVoltage(unknown) | no-op, no throw |
| stepSimulation while stopped with error | error shown; no step |
| solver stops during a user run, in the visible or a background tab | run ended; message on the canvas and error state on the tab until a reset; button shows Start |
| stop trigger fires during a user run | run ends after that step; paused |

## 06. Rollback  {#SP_APC_06}

Runs keep no saved data. Reverting the "Run for" commit removes the button, dialog and progress line; the shared engine can stay, because the agent contract does not depend on the user command.

## 07. Design Decisions  {#SP_APC_DEC}

### DEC_01 — How does the user command behave?  {#SP_APC_DEC_01}

> **Status:** resolved
> **Date:** 2026-12-23
> **Decision owner:** developer
> **Level:** concept

**Question:** Where the command lives, what it asks for and what follows the run.
**Decision:** a toolbar button with a dialog; a span, not an absolute time; pause at the end; progress and Stop during the run; a user edit cancels it; no "until settled" and no scripting call in the first version.
**Rationale:** the smallest command that serves the use case (skip about 100 ms of transients and study the result); each part left out has its own record in the plan backlog.
**Rejected because:** resuming free-running moves the state the user wants to study; "until settled" never ends for oscillators and AC circuits.

### DEC_02 — How does the user command reach the stepping?  {#SP_APC_DEC_02}

> **Status:** resolved
> **Date:** 2026-12-23
> **Decision owner:** developer
> **Level:** specification

**Question:** Call the agent `run` from the UI, or share an engine below both?

| Option | Consequence |
|--------|-------------|
| A — shared engine `SimulationRun` | `RunController` is refactored; one stepping path for both |
| B — the UI calls the agent `run` contract | No refactoring; UI depends on JSON results and the 120 s budget cap; progress and the end state need side channels |

**Decision:** A.
**Rationale:** the user run needs no budget and no JSON, and the UI should not depend on the agent layer.
**Rejected because:** B would end long runs at 120 s.

### DEC_03 — What happens to the run on a tab switch?  {#SP_APC_DEC_03}

> **Status:** resolved
> **Date:** 2026-12-23
> **Decision owner:** developer
> **Level:** concept

**Question:** Does a user run go on when the user switches to another tab?

| Option | Consequence |
|--------|-------------|
| A — it goes on in the background | The user can work elsewhere meanwhile; differs from free-running, which pauses in a hidden tab |
| B — it is cancelled | Same as free-running; a look at another tab loses the rest of the run |

**Decision:** A.
**Rationale:** the run has a defined end, and background slices already exist and are tested for agent runs.

## Changelog

| Date | Change |
|------|--------|
| 2026-04-19 | Initialized from existing codebase via onboard procedure. |
| 2026-10-02 | PL_AGA Phase 10 propagate: §01_01 `timeStepBar`, `mcpServerStatus`; §01_02 fresh object, `scriptSetSimRunning`, per-document `getNodeVoltage`, window-level `oncircuitjsloaded`; new §01_03 `CircuitJS1Agent`; §02_01 pseudo-code ends with `AgentJsBridge.install`; §02_02/§02_03 `cancelAgentRun` first; §02_05 `callLoadedHook` and background-bind hook skip; new §02_06 `clearCircuit`; §03 unknown label reads 0; §04 bootstrap with MCP start and readiness, shutdown; §05 checks. |
| 2026-12-23 | "Run for" (C_APC §3.3): §01_04–01_05, §02_07–02_09, user-run state, §05 rows, §06 Rollback, §07 decisions. |
| 2026-12-23 | §02_09: the progress line without the elapsed time (it ran past the window edge). |
| 2026-12-28 | Links that open a circuit: §04 bootstrap: the circuit of the address beside the restored tabs, `DesktopOpen.start`. |
| 2026-12-31 | §02_08 "Between slices": where no frame is owed, the next slice starts as the next task of the page, without a timer (task_20261231_154400_one-run-speed). |
