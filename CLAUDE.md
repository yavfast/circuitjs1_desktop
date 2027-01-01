# CLAUDE.md

This file provides guidance to Claude Code (claude.ai/code) when working with code in this repository.

## What this is

CircuitJS1 Desktop Mod — an offline analog/digital circuit simulator. The simulation engine and UI are written in **Java**, cross-compiled to JavaScript by **GWT 2.13**, and packaged as a desktop app by a **Tauri 2** shell (`src-tauri/`, Rust, the system web engine; `docs/desktop-shell.concept.md`, `docs/desktop-shell.sp.md`). It is a fork of Paul Falstad / Iain Sharp's CircuitJS1, refactored from the original monolithic `CirSim` into a layered, multi-document architecture.

Toolchain: JDK 17+, Maven 3.9+, Node.js + npm; for the desktop shell also Rust (cargo) and the system package of WebKitGTK 4.1.

## Build & run commands

All npm scripts delegate to `scripts/dev_n_build.js` (an interactive menu when run bare; flags select an action):

| Command | What it does | Output |
|---|---|---|
| `npm install` | Install Node deps (the Tauri CLI, the MCP SDK of the tests) | `node_modules/` |
| `npm run buildgwt` | Web variant: optimized GWT compile + static files of `war/` (`mvn prepare-package`) | `target/site/` |
| `npm run buildgwt:draft` | The same build as a draft compile, for the live scenarios that replace functions of the compiled script (`npm run test:live:draft`) | `target/site-draft/` |
| `npm start` (also `start:core`) | Debug build of the Tauri shell with the existing `target/site/` inside, then run it (a change of the page needs `npm run buildgwt` first) | `src-tauri/target/debug/` |
| `npm run build:core:debug` | Debug build of the Tauri shell without a start; checks that the program holds the page of `target/site/` (the tests of `tests/shell/` run this build) | `src-tauri/target/debug/` |
| `npm run devmode` | `mvn gwt:devmode`. Long-running. Serves/recompiles from the `war/` dir (separate from `target/site/`) at `http://127.0.0.1:8888/circuitjs.html`, for a browser | `war/` |
| `npm run build` (also `build:core`) | Web variant + packages of the Tauri shell: deb, rpm, plain archive | `out/linux-x64-core/` |
| `npm run package` (also `package:core`) | Package the existing `target/site/` without a GWT compile (release build of `src-tauri/`) | `out/linux-x64-core/` |
| `npm run full` | Delete `target/`, then build + package | `out/linux-x64-core/` |
| `npm run check` | Show which build steps have run, and when | — |
| `npm run dev` | Interactive build/dev/package menu | — |

There are two build variants — web, and Linux x64 packages of the Tauri shell (`docs/desktop-shell.sp.md` §02_10); `pom.xml` names the GWT version and builds no WAR (`docs/platform-bridge.sp.md` §02_07). GWT compiles with optimization in the `DETAILED` style (long readable names) into one script for all browsers; the optimizer inlines and removes functions, so the live scenarios that replace functions of the script (`solver_defects`, `solver_paths`, `solver_options`, `element_defects`) run on a draft compile in `target/site-draft/` (`npm run buildgwt:draft`, `npm run test:live:draft`). The GWT module is `com.lushprojects.circuitjs1.circuitjs1` (entry point `client/circuitjs1.java`, renamed to `circuitjs1`).

The build runs no tests. `npm run test:unit` runs the plain-JVM JUnit tests of the solver kernel and the model catalogue (`src/test/`); `npm run test:shell-unit` runs the node tests of the shell seam's providers (`tests/shell/`); `npm run test:core` runs the Rust tests of the Tauri core (`src-tauri/`); `npm run test:shell` runs the Tauri core in a window on a virtual display (`tests/shell/README.md`); `npm run test:mcp` runs the MCP end-to-end suite against it (`tests/mcp/README.md`); functional testing is done in-browser against the JS API — see "Testing" below.

## Architecture

### Compilation & layering
Java in `src/main/java/com/lushprojects/circuitjs1/client/` → GWT → JS. Static web assets (HTML, CSS, help, fonts, example circuits) live under `src/main/java/com/lushprojects/circuitjs1/public/` and `war/`. The Java/JS boundary is crossed only through clustered `native` JSNI methods (entry point, `CirSim` `$wnd.CircuitJS1.*` bridge, `ClipboardManager`, `LoadFile`, `LogManager`, `ShellBridge` — the seam to the desktop shell, `war/js/shell.js` — `util/PageTask` — the next task of the page — audio elements) — **do not sprinkle JSNI into element/domain classes.**

Package layering (enforced by convention, not tooling — see `.dev_flow/rules/architecture.md`):
- **L0** — `client/util/` + root primitives (`Point`, `Rectangle`, `Polygon`, `Graphics`, `Color`, `StringTokenizer`). Stateless.
- **L1** — root UI widgets, menu items, `ui/tabs/`.
- **L2** — domain core: `client/element/` (155 element classes), `client/dialog/`, shared `*Model` classes, `client/io/` (+ `io/text/`, `io/json/`).
- **L3** — app shell: `CirSim`, `BaseCirSim`, `CircuitDocument`, the `*Manager` classes, entry point.

New code must not import downstream layers. `element/` reaches managers **only** through `CircuitDocument`, never by importing L3 managers directly. Three known layer inversions are documented and frozen — don't add a fourth.

### Document / session scopes
The key structural idea after refactoring:

- **`BaseCirSim` / `CirSim`** — one per app session (GWT module). Owns session-scoped managers: `logManager`, `dialogManager`, `menuManager`, `documentManager`, `clipboardManager`, `actionManager`, `displaySettings`, the renderer, and the session's models (`DiodeModel.modelMap`, etc.). `CirSim` is the UI shell (`extends BaseCirSim`); `BaseCirSim.bindDocument()` swaps the active document.
- **`CircuitDocument`** — one per open tab/circuit. Owns document-scoped state: the element list, `simulator` (`CircuitSimulator`), `circuitEditor` (`CircuitEditor`), `scopeManager`, `undoManager`, adjustables, log buffer, and the models its circuit holds as its own (`CircuitModels`, looked up before the session's).
- **`BaseCirSimDelegate`** — base class for the managers/sub-systems. Provides delegated accessors (`simulator()`, `renderer()`, `circuitEditor()`, `undoManager()`, etc.) that resolve through the active `CircuitDocument`. Most subsystems extend this.

Putting state in the wrong scope is a real bug: catalog-style state on a document leaks-or-dies across tab switches; per-circuit state on the session leaks across documents.

### Simulation engine
`CircuitSimulator` builds and solves the circuit. The math is modified nodal analysis: a matrix `A x = B` per node, with extra rows for voltage sources, current-source models for capacitors/inductors (numerical integration — backward Euler or trapezoidal), and Newton iteration with voltage-step limiting for nonlinear devices (diodes, transistors). LU factorization is reused across timesteps when the circuit is fully linear. Each element implements `stamp()` (build matrix, called at analysis time) and `doStep()` (per-timestep update + convergence check). **Read `INTERNALS.md` before touching solver code.**

### Elements & factories
Every component subclasses `element/CircuitElm` (abstract, `extends BaseCircuitElm implements Editable`). Geometry goes through `ElmGeometry` via `geom()` ("HARD MODE": endpoints are mutated only through `geom()`, never direct field writes).

Element instances are constructed **only** through factories so save/load/undo/composite-rebuild all work:
- **`CircuitElmCreator`** — legacy text format, dispatches on `getDumpType()` (a `char`).
- **`CircuitElementFactory`** — JSON format, dispatches on `getJsonTypeName()`.

Don't `new SomeElm(...)` outside these factories, test fixtures, or editor placement code.

Element parameter UI is exposed via the `Editable` contract — `getEditInfo(n)` / `setEditValue(n, ei)` returning `EditInfo`. Elements open dialogs through `circuitDocument.getDialogManager().showEditElementDialog(this)`; they must **not** `new` a concrete `*Dialog`. `DialogManager` is a single-slot router for the currently-open dialog (bypassing it breaks key-handling/`dialogIsShowing()`).

Reusable, named, serializable parameter sets (diode physics, transistor Gummel-Poon coefficients, custom logic truth tables, composite subcircuits) become a `*Model` class with a global registry; one-off instance values stay as element fields.

### File formats
`io/CircuitFormatRegistry` is the single dispatch point. Concrete formats (`io/text/TextCircuitFormat`, `io/json/JsonCircuitFormat`) are **registered centrally in the registry's own static block**, in detection order — a static initializer inside a format class would never run under GWT (RULE_ARCH_004). The text format is the legacy `.txt` "dump" encoding (default, `DEFAULT_FORMAT_ID = "text"`); JSON is the modern self-describing schema. `io/xml/XmlCircuitFormat` reads (never writes) the XML of Falstad 4.0+ by translating it into text lines. See `docs/EXPORT_OLD.md` and `docs/EXPORT_CJS.md`.

## Testing

Built-in example circuits live in `src/main/java/com/lushprojects/circuitjs1/public/circuits` (served at `circuitjs1/circuits/...`, i.e. `GWT.getModuleBaseURL() + "circuits/"`). They are the baseline corpus for manual checks and import/export roundtrip tests.

`tests/live/harness.mjs` (`npm run test:live`, after `npm run buildgwt`) drives the compiled build in headless Chromium: undo/redo, paste/duplicate, element sliders / control rows, text-format fidelity, text↔JSON roundtrip over the example corpus, and one element of every JSON type. See `tests/live/README.md`.

`tests/json_roundtrip_test.js` loads each example as text → export JSON → clear → import JSON → export text → diff. It runs in the browser DevTools console (`await runJsonRoundtripTests()`) or via remote-debug automation, driving the app through its JS API. The JS automation API (import/export, simulation control, scopes, logs) is documented in `docs/JS_API.md`. The remote-debug harness of a browser page is in `server/` (`remote-debug-server.js`, `scripts/open_web_dbg.sh`).

## Conventions

- **All code comments in English.** Match the existing file's style, naming, and comment density.
- `AI_TODO:` / `AI_THINK:` markers in code are in-progress notes from prior AI sessions — treat `AI_*` comments as high-priority context and remove them once the work they describe is done.
- Don't change or delete code unrelated to the current task; verify new code doesn't break existing behavior.
- **Close what a check started.** A virtual display (Xvfb), an application instance, a driver, a server or a session bus started for a check is ended by its own process id as soon as the last run that needs it finishes, and its absence is confirmed before the report — `.dev_flow/rules/testing.md`, rule `ReleaseCheckResources` (RULE_TEST_010).

## Further reading (existing project docs)

This repo already carries extensive structured documentation — consult it before reverse-engineering:
- `docs/project.md`, `docs/elements.md`, `docs/JS_API.md`, `docs/EXPORT_CJS.md`, `docs/EXPORT_OLD.md`, `docs/circuit_manual_uk.md`.
- `docs/*.concept.md` / `*.sp.md` / `*.plan.md` — per-feature concept→spec→plan pipeline (the `dev-flow` workflow).
- `.dev_flow/rules/` — codified rules for architecture, structure, naming, style, error-handling, testing (with severities and rationale). `.dev_flow/onboard/` holds the dependency graph, layer analysis, and known issues.
- `INTERNALS.md` — simulation theory.

## dev-flow

This project is run through the dev-flow skill: concept-driven development — a change starts from its concept and specification in `docs/`, then a plan, code, tests, a review and a commit the developer approves; the context of each task lives in `.dev_flow/`. Before work on code or documents, load the skill and read `.dev_flow/active_context.md`. After a context compaction, load the skill again if its text is absent, and read the `Next` item of the task file.

When the skill is not installed, read these first:

- `docs/_dev_flow.md` — the development process and the rules of `docs/`
- `.dev_flow/README.md` — the structure of `.dev_flow/` and what each part is for
