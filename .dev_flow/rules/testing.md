# Testing Rules

**Metadata**
- Scope: verification procedures for circuit-simulator changes.
- Config scanned: `pom.xml` has JUnit 5 (`junit-jupiter`, test scope) run by `maven-surefire-plugin` over `src/test/java/`; the GWT plugin runs no tests (no `gwt:test` goal). `package.json` supplies `npm run test:unit` (`mvn -q test`), `npm run check` (which build steps have run) and `npm run devmode` (interactive dev server). The `tests/` directory at the project root is not wired into Maven.
- Evidence source: `.dev_flow/onboard/project_structure.md`, `pom.xml`, `package.json` scripts, `layer3__simulator-core.md`.

**Status:** CircuitJS1 has a small plain-JVM JUnit suite (`npm run test:unit`: the solver kernel, the model catalogue and other code that needs no browser). The rest of the automated verification is browser-driven: `npm run test:live` (headless Chromium over the JS APIs, `tests/live/`), `npm run test:mcp` (end-to-end against the Tauri core for the MCP endpoint and path-based files, `tests/mcp/`), `npm run test:shell` (the core in a window, `tests/shell/`) and `npm run test:core` (the Rust tests of the core); the rest is build checks, manual devmode exercises and round-trip circuits. Rules in this document are therefore mostly `should`, and the file documents the verification procedure as much as prescriptive rules. It is expected to expand as automated tests are introduced.

---

## Rule: BuildCheckBeforeCommit

**Category:** testing
**Severity:** should
**Applies to:** any change that touches Java sources

### Description
Run the GWT compile before committing: `npm run buildgwt` (Maven `gwt:compile` into `target/site/`, an optimized compile). A clean compile is the minimum bar. `mvn -o -q compile` is a faster javac-level pre-check but misses GWT translation errors. Note: `npm run check` does **not** compile — it only reports the timestamps of existing build outputs.

### Examples
```bash
npm run buildgwt   # GWT compile; must end with BUILD SUCCESS
```

### Rationale
GWT's JS-cross-compile produces opaque errors at runtime when emulation breaks — compile errors are cheaper to diagnose than runtime console messages.

---

## Rule: DevmodeVerificationForSimulatorChanges

**Category:** testing
**Severity:** should
**Applies to:** changes to `CircuitSimulator`, `CircuitElm.stamp`/`doStep`/`startIteration`/`stepFinished`, `Diode`, `Inductor`, `CircuitMath`, time-step control

### Description
For any change to simulator core (stamping, Newton loop, time-step, non-convergence recovery) run `npm run devmode` and manually exercise at minimum:
- **A non-linear analog circuit** (e.g. a diode rectifier or op-amp oscillator) — exercises Newton iteration and `Diode.limitStep`.
- **A digital circuit** (a counter, flip-flop chain, or logic-gate demo) — exercises `ChipElm.stamp`/`doStep` and voltage-source handling.
- **A subcircuit / custom composite circuit** — exercises `CompositeElm.loadComposite` and nested child routing (`domain-core__element-base.md:368-403`).

Observe: does the circuit run without `stopMessage`? Does Reset (`BaseCirSim.resetAction`, `layer3__simulator-core.md:74-77`) restore a clean state? Do the scopes show plausible waveforms?

### Rationale
Simulator changes have non-local effects. The non-convergence escalator (commit `fb4ee85`) can mask regressions by silently force-advancing time — visual inspection of a known-good circuit is the cheapest detector.

---

## Rule: LiveHarnessForIoAndEditorChanges

**Category:** testing
**Severity:** should
**Applies to:** changes to `io/**`, `CircuitElmCreator`, `CircuitElementFactory`, element `dump()`/JSON methods, `UndoManager`, `CircuitEditor` copy/paste, `CircuitElm.dumpValue`/number formatting

### Description
After `npm run buildgwt`, run `npm run test:live` (`tests/live/harness.mjs`). It drives the compiled build headlessly: undo/redo, paste/duplicate, text-format fidelity (raw file vs text export, number by number), text↔JSON roundtrip (`CIRCUITS=all` for the whole example corpus, `JSON_STATE=1` to include simulation state) and one element of every JSON type. Compare the result with the previous run; the README lists the accepted residual differences. Four scenarios replace functions of the compiled script or read its fields by name (`solver_defects`, `solver_paths`, `solver_options`, `element_defects`) and run on the draft compile alone: for a change of the solver's failure paths, of the Solver option or of the elements `element_defects` covers, run `npm run buildgwt:draft` and `npm run test:live:draft` as well.

### Rationale
The 2026-09-30 audit found undo loading an empty circuit, paste dropping an element, JSON import resetting parameters/geometry of most element types, and a text writer rounding every value — none visible to a compile or an element-count check, all caught by this harness.

---

## Rule: EndToEndForMcpAndFileChanges

**Category:** testing
**Severity:** should
**Applies to:** `src-tauri/src/mcp/**`, `src-tauri/catalogue/**`, `mcp/server/agent-format.md`, the MCP start-up and status path (`AgentJsBridge.startMcpServer`, `McpServerStatus`, `dialog/McpServerDialog`, the Options menu item), the shell seam (`war/js/shell.js`, `ShellBridge`), `agent/FileOps`, `agent/CircuitContentTest`

### Description
After `npm run buildgwt` and `npm run build:core:debug`, run `npm run test:mcp` (`tests/mcp/e2e.mjs`, see `tests/mcp/README.md`). It launches the Tauri core — the debug build, or the program `CORE_BIN` names — on its own Xvfb and session bus with a scratch `HOME` per launch and checks the SP_MCP_05 rows (endpoint, Origin, start-up/shutdown and registry, tools and resources with the "no circuit logic" invariant, sizing, info dialog and settings restarts) and the SP_AGA file rows (real `openFile`/`saveFile`, R1/R2 `openFile` step). Run `npm run test:mcp -- slow` when request or run timeouts change, and `-- clients` (Inspector CLI, Claude Code; auto-SKIP without them) when transport or host-facing behaviour changes. Close running CircuitJS1 instances first: ports 7311..7330 and 7400 must be free. `tests/live` cannot replace it: headless Chromium has no desktop shell, so it has neither the endpoint nor the file system.

### Rationale
The endpoint, the instance registry and the file operations live in the native core, and a tool call crosses the relay into the page; their defects (a dropped request that hangs, a record left after exit, a staging file left behind, a background `openFile` that disturbs the visible tab) are invisible to a GWT compile, the unit tests and the browser harness.

---

## Rule: IoFormatRoundTrip

**Category:** testing
**Severity:** should
**Applies to:** changes to `io/text/*`, `io/json/*`, `CircuitElmCreator`, `CircuitElementFactory`, new `getDumpType`/`getJsonTypeName` implementations, any `dump()`/`applyJsonProperties`/`applyJsonState` change

### Description
For io-framework changes, verify text and JSON round-trips against the built-in circuits in `src/main/java/com/lushprojects/circuitjs1/public/circuits/*`:
1. Open a representative circuit in devmode.
2. Export to text format, close, reopen, confirm identical rendering and simulation behavior.
3. Repeat with JSON export/import.
4. For the subcircuit path, round-trip a circuit containing a `CustomCompositeElm`.

### Rationale
The text/JSON formats are the user's only persistence surface. A broken round-trip silently corrupts saved files and is unrecoverable once distributed.

---

## Rule: ExampleCircuitForNewElement

**Category:** testing
**Severity:** should
**Applies to:** new concrete `*Elm` classes

### Description
When adding a new element type, drop at least one example circuit that exercises it into `src/main/java/com/lushprojects/circuitjs1/public/circuits/` (the directory is GWT-public and bundled into the WAR; example circuits also serve as regression fixtures for the next person touching io-framework).

### Rationale
The example circuit becomes the de-facto acceptance test for the element: later changes that break it will be visible in devmode within seconds.

---

## Rule: UseDevmodeForEditorInteractionChanges

**Category:** testing
**Severity:** should
**Applies to:** changes to `CircuitEditor`, `CircuitRenderer`, `ActionManager`, mouse/keyboard handling, undo/redo

### Description
Interaction code can't be usefully verified by compile alone. Run `npm run devmode` and manually exercise the specific interaction: drag/select/rotate/flip/copy/paste/undo-redo on a sample circuit. Keyboard shortcuts (`getShortcut`) must place the element under the cursor. Undo-redo must round-trip through save/reset (`a488ebb`, `08f2799`).

### Rationale
Recent commits (`08f2799`, `a488ebb`) were editor-regression fixes for exactly these flows; they were not caught by static checks because the bugs were in GWT event routing.

---

## Rule: SolverBitIdentityForEngineChanges

**Category:** testing
**Severity:** should
**Applies to:** changes to `client/solver/**`, `CircuitMath`, the stamping primitives, `stampCircuit`, the Newton loop (`stepLoop`) or the node analysis feeding them in `CircuitSimulator`

### Description
After `npm run buildgwt`, run `node tests/live/harness.mjs solver_corpus` (compare with `tests/live/fixtures/solver_corpus.json`): every example on the dense path (m ≤ 64 in Auto) must stay bit-identical. Run `npm run test:unit` (JUnit of the solver kernel). For a change of the sparse path also run `solver_paths`; for a behaviour-neutral change of the analysis passes run `agent_equiv` before and after (`EQUIV_BEFORE`). A deliberate numerical change re-records the fixture (`SOLVER_CORPUS=record`, three runs merged) in the same commit, with the reason.

### Rationale
PL_SLV (2026-10-05) replaced the engine's matrix storage behind the stamping primitives; bit identity over the 327-example corpus was the gate that proved the dense path unchanged. A different summation order or pivot sequence changes round-off, and chaotic or latching circuits show it — an element-count or a tolerance comparison does not.

---

## Rule: CoreTestsForCoreChanges

**Category:** testing
**Severity:** should
**Applies to:** changes to `src-tauri/**`, the provider `core` of `war/js/shell.js`, `tests/shell/**`

### Description
Run `npm run test:core` (the Rust tests) for every change of `src-tauri/`. For a change that a window can show — an operation, a window or start behaviour, the provider `core` — rebuild the debug program (`npx tauri build --debug --no-bundle --ci`; after `npm run buildgwt` when the page changed) and run the touched scenarios of `node tests/shell/harness.mjs <names>` on its virtual display; all scenarios once after the last fix of a phase. A number written into a document is one run's own number.

### Rationale
The core is outside the reach of the page's suites: `npm run test:live` drives headless Chromium, which has no shell, and `npm run test:mcp` reaches the core through its endpoint only. Three defects of Phase 4 (the dialog plugin replacing `alert`, the masked renderer name, a stale embedded page) were found only in a window.

---

## Rule: ReleaseCheckResources

**Category:** testing
**Severity:** should
**Applies to:** every run an agent — the main one or a subagent — starts for a check or a measurement and that leaves a process or another resource alive: a virtual display (`Xvfb`, `xvfb-run`), an instance of the application, `WebKitWebDriver`, a headless browser, `dbus-run-session` and the services of its bus, the devmode or remote-debug server, a listening port, a scratch home or profile directory

### Description
End everything a check started as soon as the last run that needs it has finished, and confirm it is gone before the report of the turn.

1. **Start in a form that ends by itself.** `xvfb-run -a <command>` ends its display with the command; the harnesses of `tests/shell/` and `tests/mcp/` end their own display, session bus and program (`tests/shell/launch.mjs`); `timeout <seconds>` bounds a run that may hang. A bare `Xvfb :N &` is for several runs on one display only, and its process id is written down at the start — in the task file or the session's working memory.
2. **End by your own process id, never by name.** `kill -TERM <pid>` (Xvfb removes its socket and lock file on SIGTERM). `pkill Xvfb` and `killall` reach the displays of other sessions that run beside yours.
3. **Confirm.** `pgrep -a Xvfb` and `ls /tmp/.X11-unix /tmp/.X*-lock` show none of yours, and the process ids you wrote down are gone. The report says so in one line, or names what stays and why.
4. **A resource kept on purpose** — a display the runs of one phase share, a devmode server the developer watches — is named in the task file with its process id and ended when the phase ends.
5. **Subagents.** A subagent ends its own before its report; the brief of a subagent that starts programs says so, and the main agent checks after the report.
6. **A leftover of an earlier session.** Check that nothing uses it (`ss -xa | grep 'X11-unix/X<N>'` shows `LISTEN` rows only; no process has `DISPLAY=:<N>`), name it to the developer and end it on the developer's word. The displays of the desktop session (here `:0`–`:2`, `kwin_wayland` and Xwayland) are never touched.

### Rationale
On 2026-12-31 twelve Xvfb displays (`:99`–`:110`), started bare by agent sessions on 2026-12-27, were found idle after four days, with no client on any of them; the check scripts of PL_DSH Phase 4 had left 46 services of private session buses the same way. On the 4-core development machine every leftover holds memory, a display number and a lock file, and a later run can attach to a stale display or bus and report a result of the wrong program.

---

## Future: AutomatedTests

A JUnit 5 harness exists since PL_SLV (`npm run test:unit` = `mvn -q test`; `src/test/java`, plain JVM, GWT-free code only; the solver kernel in `client/solver/` is covered). Further candidates already friendly to unit testing (the rest of BL-A11):
- `util/Locale`, `util/StorageHelper` — pure functions.
- `CircuitMath.lu_factor` / `lu_solve` — matrix math, no GWT dependencies (used as the oracle of the solver tests).
- `Diode.limitStep`, `Diode.calculateCurrent` — pure numerical helpers.
- `CustomLogicModel.parseRules` — parser with observable output (`rulesLeft`/`rulesRight`).
- `io/text/` and `io/json/` round-trip harnesses driven from Java `String` fixtures.

`BaseCirSim.getIterCount()` stub-in-superclass (`layer3__simulator-core.md:81`, `564`) means test harnesses for the engine can subclass `BaseCirSim` and inject a fake iter count, sidestepping the GWT UI dependencies.
