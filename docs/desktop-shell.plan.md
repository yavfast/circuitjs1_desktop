# Implementation Plan: Desktop Shell  {#PL_DSH}

> **Code:** PL_DSH
> **Status:** completed
> **Created:** 2026-12-29
> **Updated:** 2026-12-30
>
> **Concept:** [C_DSH](./desktop-shell.concept.md)
> **Specification:** [SP_DSH](./desktop-shell.sp.md)
> **Depends on:** [PL_MCP](./mcp-server.plan.md) (the server that is carried over), [PL_APE](./app-entrypoint.plan.md) (links and files from outside)
> **Used by:** —
>
> The steps that move the desktop application from NW.js to Tauri 2: the shell seam in the page, the native core with its operations, the MCP server in the core, the move of user data, packaging, two new test layers, the acceptance and the removal of NW.js.

## Goal

The desktop application runs on Tauri 2 with the system's engine and a native core written in Rust, and NW.js is removed after the acceptance on Linux x64 ([C_DSH_03_08](./desktop-shell.concept.md#C_DSH_03_08)). The four goals of the task are held by the phases: a small package (Phase 10 records the sizes; the prototype's system package is 4.7 MB), independence from NW.js (Phase 12), a way to Windows and macOS (nothing in the core or the seam is bound to Linux except the items the specification marks so), and a core that can take over functions of the page (the seam of Phases 2–4 is where such a function enters).

Until the acceptance every phase leaves the NW.js variant building and passing its tests: the rollback of [SP_DSH_06](./desktop-shell.sp.md#SP_DSH_06) is to delete what this plan added.

## Technology Decisions

| Decision | Choice | Rationale |
|----------|--------|-----------|
| Shell framework | Tauri 2 — crate `tauri` 2.13.x, command line `@tauri-apps/cli` 2.13.x as an npm development dependency | [C_DSH_DEC_01](./desktop-shell.concept.md#C_DSH_DEC_01); the versions the prototype was built and measured with. The command line comes prebuilt, so `npm install` needs no Rust |
| Language of the core | Rust, edition 2021; the toolchain of the machine (1.100) is above the 1.94 the plugins need | Given by the framework; «Серверна частина повинна бути частиною застосунку на rust» |
| Place of the core | `src-tauri/` at the repository root; build output in `src-tauri/target/` (git-ignored) | The layout the command line expects. Not under `target/`: `npm run full` deletes that folder, and a first release build of the core takes 8 minutes |
| Page files of a window | `build.frontendDist: ../target/site`; windows are created in the core's setup, not in the configuration; labels `w1`, `w2`, … | [SP_DSH_02_10](./desktop-shell.sp.md#SP_DSH_02_10): the page travels inside the program and is not compiled again; a window made in code can take a start script ([SP_DSH_02_08](./desktop-shell.sp.md#SP_DSH_02_08)) |
| Seam in the page | One script `war/js/shell.js` with the three providers, and one Java adapter `client/ShellBridge.java` over it | RULE_ARCH_008, RULE_STRUCT_008: one place for the code that reaches a runtime. A plain script, because the help pages use the seam without the GWT module |
| Page → core | One command `shell(op, args)` that dispatches over the closed list; the build manifest exposes this command only; one capability for the windows `w*` and `h*` (a help window calls its four operations), none for remote origins | [SP_DSH_02_01](./desktop-shell.sp.md#SP_DSH_02_01) (closed list, one error form), [SP_DSH_03_01](./desktop-shell.sp.md#SP_DSH_03_01). `app.withGlobalTauri` gives the page the call without a bundler |
| Core → page | Events sent to one window by its label | The prototype's relay worked this way: 33 ms end to end |
| HTTP listener | `hyper` 1 with `tokio`, on the runtime the shell already runs; one listener per window | Both are in the dependency lock through the shell itself; the header time limit of [SP_MCP_02_01](./mcp-server.sp.md#SP_MCP_02_01) is a setting of it ([DEC_06](#PL_DSH_DEC_06)) |
| MCP protocol layer | Own JSON-RPC dispatch over `serde_json` | [DEC_01](#PL_DSH_DEC_01) |
| Tool catalogue | Descriptors and schemas as a JSON file generated from the present catalogue and built into the core; tool logic written in Rust | [DEC_02](#PL_DSH_DEC_02) |
| Reader of the old store | `rusty-leveldb` 4.x | The library of the trial of [SP_DSH_DEC_01](./desktop-shell.sp.md#SP_DSH_DEC_01): pure Rust, every key equal, 0.03 s |
| One program | `tauri-plugin-single-instance` | The documented way to receive a second start's arguments in the running program. On Linux it finds the running program by a name on the session bus made from the identifier; with no session bus it starts normally — checked in Phase 4 with version 2.5.5: two starts are two programs |
| Native dialogs | The dialog library `rfd` — the one the shell's dialog plugin is built on — called from Rust | [DEC_03](#PL_DSH_DEC_03): the plugin's start script replaces the page's `alert` and `confirm` |
| Opening an address | The system's own tool (`xdg-open`), started by the core with the address as its one argument | [DEC_05](#PL_DSH_DEC_05): no plugin of the shell, so no start script of a plugin in the pages |
| Window size | `tauri-plugin-window-state`, for the first application window | [SP_DSH_02_04](./desktop-shell.sp.md#SP_DSH_02_04): the behaviour of the present application, kept |
| Link handler | The handler file written by the core; registration by `xdg-mime` | The contract of [SP_PLT_02_09](./platform-bridge.sp.md#SP_PLT_02_09) unchanged |
| Pace of a hidden window | The engine feature `HiddenPageDOMTimerThrottling` switched off on the settings of each window, through the feature list of the engine's library (its C functions; the Rust binding of the shell's version leaves them out) | [SP_DSH_DEC_06](./desktop-shell.sp.md#SP_DSH_DEC_06), measured in [Phase 1](#PL_DSH_P1). Linux only; the engines of Windows and macOS are measured with those builds |
| Engine version | The version the shell reports for the system engine | [SP_DSH_02_09](./desktop-shell.sp.md#SP_DSH_02_09); no direct binding to the engine's library |
| Software drawing | The renderer's name asked of the system through a drawing context of the window's toolkit (GDK, `libepoxy` found at run time) | [SP_DSH_DEC_09](./desktop-shell.sp.md#SP_DSH_DEC_09): the engine hides the name from a page |
| Packages | `tauri build` for deb and rpm; the plain archive (program, start script, menu entry, icon) made by `scripts/dev_n_build.js` | The bundler has no plain archive; the script already writes the menu entry of the NW.js variant |
| Application version | `version` of `tauri.conf.json` points at `war/package.json` | [SP_DSH_02_10](./desktop-shell.sp.md#SP_DSH_02_10): one source, not repeated by hand |
| Tests of the core | `cargo test` for the rows the specification marks `keep` that need no window | They are pure functions or file work in a scratch directory |
| Shell and engine test layers | `WebKitWebDriver`, the engine's own WebDriver server, driven directly on `Xvfb` by a W3C client of about a hundred lines in `tests/shell/webdriver.mjs`; Node's test style of `tests/mcp/e2e.mjs` | The engine's standard automation; `tauri-driver` only passes requests on to this server on Linux ([DEC_04](#PL_DSH_DEC_04)); no test framework is added for a dozen calls |
| Build economy | Development runs use the debug build; a release build is made in Phase 10 and for the acceptance | A 4-core machine: one release build, only the scenarios a phase touched |

No file of the prototype is promoted: it served the page from the core's server, which [SP_DSH_02_07](./desktop-shell.sp.md#SP_DSH_02_07) forbids. Its sources in `.dev_flow/cache/tauri-proto/` stay as a reference for the window setup and the relay.

## Required Knowledge

| Kind | Ref | Applies to | Note |
|------|-----|-----------|------|
| rule | RULE_ARCH_008, RULE_STRUCT_008 | Phases 2, 3, 7, 9 | JSNI only in `ShellBridge.java`; no runtime call elsewhere in Java |
| rule | RULE_ARCH_001 | Phases 2, 3, 4, 9 | `ShellBridge` is an adapter of L1: it returns data and calls back, and imports no manager. Managers of L3 call it, show messages and read preferences; elements never reach it |
| rule | RULE_ERR_004, RULE_ERR_005, RULE_STYLE_008 | Phases 2, 3, 7 | a defect of the seam goes to the uncaught-exception handler, which logs it; the adapter reaches the handler through a callback the entry point sets |
| rule | RULE_STYLE_003 | Phases 3, 4, 9 | every new text for the user through `Locale.LS` |
| rule | RULE_STRUCT_007 | Phase 2 | pure helpers (absolute path, base name) in `client/util/` |
| rule | RULE_TEST_001 | every phase that edits the page | `npm run buildgwt` before a commit |
| rule | RULE_TEST_006 | Phases 2, 3 | `npm run test:live` after a change of page code |
| rule | RULE_TEST_007 | Phases 2, 3, 7, 8 | `npm run test:mcp` after a change of MCP or file code; rewritten in Phase 12 |
| skill (apply) | gwt/desktop-shell | all | current — pitfalls 15–22 (no CDP in WebKitGTK, old store layout, `npm start` shares the real profile) outrank the prior |
| skill (apply) | gwt/jsni-patterns, gwt/build-pipeline | Phases 2, 3, 10 | current |
| skill (apply) | automation/agent-mcp-surface | Phases 7, 8 | current |
| skill (update) | gwt/desktop-shell | Phases 1, 4, 5, 9 | each measured fact and each trap of the new shell |
| skill (create) | — | Phase 4 | the conventions of the core's code (layout, dispatch, error form, tests) when they pass the non-triviality filter |
| rule (create) | — | Phase 4 | rules for Rust code of the core, proposed to the developer once the skeleton shows them |

## Progress

- [x] [Phase 1 — Measurements on the prototype](#PL_DSH_P1)
- [x] [Phase 2 — The shell seam: files and log](#PL_DSH_P2)
- [x] [Phase 3 — The shell seam: windows, starts, links](#PL_DSH_P3)
- [x] [Phase 4 — The core: window, start, arguments](#PL_DSH_P4)
- [x] [Phase 5 — The shell and engine test layers](#PL_DSH_P5)
- [x] [Phase 6 — The core: file, log and link operations](#PL_DSH_P6)
- [x] [Phase 7 — The MCP endpoint, the registry and the relay](#PL_DSH_P7)
- [x] [Phase 8 — The tool catalogue and the resources](#PL_DSH_P8)
- [x] [Phase 9 — The move of the old profile](#PL_DSH_P9)
- [x] [Phase 10 — Build variants and packages](#PL_DSH_P10)
- [x] [Phase 11 — The acceptance](#PL_DSH_P11)
- [x] [Phase 12 — The removal of NW.js](#PL_DSH_P12)
- [backlog] Windows and macOS builds
- [backlog] Functions of the page moved into the core

## Phases

### Phase 1 — Measurements on the prototype [DONE]  {#PL_DSH_P1}

**Depends on:** none
**Implements:** the resolution trigger of [SP_DSH_DEC_06](./desktop-shell.sp.md#SP_DSH_DEC_06); the means of [SP_DSH_DEC_05](./desktop-shell.sp.md#SP_DSH_DEC_05)
**Verify:** phase-local — the three results below are recorded in this plan and SP_DSH DEC_06 is closed as A or B, or returned to the developer as C

No project code is edited: the prototype is rebuilt from `.dev_flow/cache/tauri-proto/` in a scratch directory.

| Measurement | How | Decides |
|-------------|-----|---------|
| Pace of a hidden window | an agent run of a fixed simulated time through the prototype's relay with the window visible, minimised, covered and on another workspace, on the real display | DEC_06, closed as A by the results below; the rule was: A when every ratio is at most 1.5; else the settings of the engine and of the shell are tried, then a wake-up by the core while a call is pending (B) |
| Start script and the page's storage | a start script writes items into the storage before the page's first script and calls the core | whether the window start step reports by itself or through `shell.js` |
| Limit of the new store | items written up to 10 million characters | what "the new store refuses an item" means in numbers; the message of [SP_DSH_02_08](./desktop-shell.sp.md#SP_DSH_02_08) names it |

Results (2026-12-29, Tauri 2.13.1, WebKitGTK 2.54.5; scripts and result files in `.dev_flow/cache/tauri-proto/phase1/`):

| Measurement | Result | Consequence |
|-------------|--------|-------------|
| Pace of a hidden window, the developer's desktop (KDE Plasma 6.8 on Wayland; window states set through the compositor and read back from it) | an agent run of 773 ms of simulated time: visible 2.70–2.89 s, minimised 2.63–2.90 s, covered 2.53–2.68 s, on another virtual desktop 3.00–3.70 s, visible again 2.45–2.99 s — the largest ratio to the visible median is 1.35. The free-running simulation advanced at the same rate in every state. The page stayed "visible" for the engine in every state, and the compositor delivered no frame callbacks in any of them, the visible ones included — the screen was probably not shown at that time | on this desktop the engine does not learn that a window is hidden, and nothing slows the page |
| Pace of a hidden window, an X display where the engine does learn it (virtual display, the window unmapped) | timer calls of a 16 ms interval in 3 s: 148 visible, 9 hidden; a run that took 0.38–1.05 s visible took 10.9 s hidden, about 11 s and about 55 s after the window was hidden | the hidden run takes about 21 times the visible one, against the bound of 1.5, wherever the engine learns of the hiding |
| The same with the engine feature `HiddenPageDOMTimerThrottling` off | 151 timer calls in 3 s hidden; the hidden runs took 0.26–0.49 s against 0.42–0.93 s visible | DEC_06 is closed as A: the core switches the feature off for every window (Phase 4) |
| Start script and the page's storage | the script ran with the document still loading and no script element present; it wrote the storage, the page read the value, and the value was there after a reload and after a restart of the program; a call to the core made from the script was answered in 8–14 ms, before the document had loaded | the window start step writes the items and reports by itself; `shell.js` has no part in it (Phase 9) |
| Limit of the new store | one item of 5 234 375 characters of Latin text was stored and one of 6 000 000 refused; many items together: 5 240 000 characters; Cyrillic text: 2 617 187 characters (each to 50 000 characters). The refusal is the error `QuotaExceededError`. The store counts bytes — one per character of ASCII text, two per Cyrillic character; nothing between them was measured — and holds about 5 MiB | `NEW_STORE_SIZE` of SP_DSH §01_09; the start step writes the shortest values first and keeps `MOVE_ROOM` free (Phase 9). The profile of the trial held 4.45 million characters: it fits only while its text is Latin |

### Phase 2 — The shell seam: files and log [DONE]  {#PL_DSH_P2}

**Depends on:** none
**Implements:** [SP_DSH_01_01](./desktop-shell.sp.md#SP_DSH_01_01), [SP_DSH_01_02](./desktop-shell.sp.md#SP_DSH_01_02), [SP_DSH_01_03](./desktop-shell.sp.md#SP_DSH_01_03), [SP_DSH_02_01](./desktop-shell.sp.md#SP_DSH_02_01), [SP_DSH_02_02](./desktop-shell.sp.md#SP_DSH_02_02) and [SP_DSH_02_03](./desktop-shell.sp.md#SP_DSH_02_03) for the providers `nwjs` and `none`
**Verify:** [SP_DSH_05_01](./desktop-shell.sp.md#SP_DSH_05_01) rows seam, `files.read`, `files.write`, `files.chooseSave`, `log.append` under `nwjs` — by `npm run test:mcp` (file and Save scenarios) with unchanged expected results, and `npm run test:live` for the provider `none`; plus: no `nw.require('fs')` is left in the file and log code outside `shell.js` (`LinkHandler` keeps its own until Phase 3)

| Entity | Module | Purpose |
|--------|--------|---------|
| Seam script | `war/js/shell.js` (new) | `CircuitShell.call(op, args)` → a promise of a result or a ShellError; `CircuitShell.on(type, handler)`; providers `nwjs` (the present adapter code, moved) and `none` |
| Adapter | `client/ShellBridge.java` (new) | typed calls with callbacks; `provider()` and `isAvailable()` answer at once; the only JSNI of the shell |
| Path helpers | `client/util/PathNames.java` (new) | `isAbsolute`, `baseName` — pure functions, moved out of the file adapter |
| File adapter | `client/PathFileAdapter.java` | removed; its callers move to `ShellBridge` |
| Callers | `ActionManager`, `DesktopOpen`, `CircuitInfo`, `LoadFile`, `CirSim`, `agent/FileOps` | every read, stat and write continues in a callback; a Save that waits blocks a second Save of its document, and the answer for a closed document is dropped ([SP_DSH_02_02](./desktop-shell.sp.md#SP_DSH_02_02)) |
| Log | `client/LogManager.java` | four file sites become `log.append` / `log.write`; lines written before `app.hello` answers are queued |
| Agent API | `agent/FileOps.java`, `mcp/server/src/agent.js` | `openFile` and `saveFile` are registered as asynchronous contracts and join `ASYNC_OPS` |

Notes:
- The save path is critical ([SP_FBR_02_05](./browser-file-bridge.sp.md#SP_FBR_02_05)): the order stat → check → write and the `expectedRealPath` argument are kept as they are; only the form of the calls changes.
- Reach check before the first edit: every caller of `CircuitJS1Agent.call` with `openFile` or `saveFile` in `tests/`, `mcp/` and `docs/JS_API.md`.
- The adapter's fallback to a Node `require` outside NW.js (`PathFileAdapter.node()`) is not carried over: none of the three providers has that case.
- Docs sync of the phase: the "Timing" rule of [SP_AGA_02](./agent-api.sp.md#SP_AGA_02) and `docs/JS_API.md` name the file contracts as asynchronous; the adapter named in [SP_FBR_02_05](./browser-file-bridge.sp.md#SP_FBR_02_05), in [SP_AGA_03_09](./agent-api.sp.md#SP_AGA_03_09) and in RULE_TEST_007 becomes the seam; SP_FBR_02_05 takes the two rules of a Save that waits.
- Done with the phase beyond its table: `app.hello` is served under `nwjs` already, because the log needs the directory it returns; `CircuitInfo` counts the document's changes, so a change made while a Save waits keeps the document modified; `DocumentManager` asks at a session restore whether a linked file changed outside; both test suites call the file contracts through `callAsync`, and `tests/live/harness.mjs` fakes the seam (`window.CircuitShell`) where it faked `window.nw`.

### Phase 3 — The shell seam: windows, starts, links [DONE]  {#PL_DSH_P3}

**Depends on:** Phase 2
**Implements:** [SP_DSH_01_04](./desktop-shell.sp.md#SP_DSH_01_04), the event `open` of [SP_DSH_01_05](./desktop-shell.sp.md#SP_DSH_01_05), [SP_DSH_02_04](./desktop-shell.sp.md#SP_DSH_02_04) and [SP_DSH_02_05](./desktop-shell.sp.md#SP_DSH_02_05) for the provider `nwjs`; the page side of [SP_DSH_02_06](./desktop-shell.sp.md#SP_DSH_02_06)
**Verify:** [SP_DSH_05_01](./desktop-shell.sp.md#SP_DSH_05_01) rows `window.open`, `links.setHandler`, `window.setTitle` under `nwjs` — by the existing scenarios of `npm run test:mcp`, by `NW=1 node tests/live/harness.mjs start_link` (second starts with links and files, the handler item, a new window and its closing through the seam, an external link and the version of the About page) and by `npm run test:shell-unit` (the reading of arguments, the refusals); plus: no `nw.` is left in Java outside `ShellBridge.java`, and none anywhere under `war/` outside `shell.js` and the generated server bundle

| Entity | Module | Purpose |
|--------|--------|---------|
| Provider `nwjs` | `war/js/shell.js` | `app.hello`, `window.open`, `window.setTitle`, `window.close`, `links.*`; the event `open` (start arguments and the `open` event of the runtime). No `close-request`: closing keeps its present behaviour under this provider |
| Callers | `ActionManager` (new window, external link), `MenuManager` (exit, external links), `CirSim` (window title), `DesktopOpen` (arguments), `LinkHandler` (handler state and registration; the class is removed, `MenuManager` asks the seam) | their runtime calls become shell operations and core events |
| Static pages | `war/circuitjs.html`, `war/js/sys.js`, `war/about.html`, `war/opampreal.html`, `war/help/EN.html`, `war/help/RU.html`, `war/font/webfontlicense.html` | title and external links through the seam; `war/about.html` takes the version from `AppInfo` and shows `AppInfo.engine` in the line that names the NW.js version today |

Notes:
- Under `nwjs` the agreement among windows of [SP_PLT_02_08](./platform-bridge.sp.md#SP_PLT_02_08) stays inside the provider; `DesktopOpen` above the seam handles OpenRequests only.
- The smallest window size stays in the NW.js manifest for this provider; the provider gives it to a new window, which the manifest does not reach.
- Done beyond the table: `LinkHandler.java` is removed — its code is the provider's `links.handlerState` and `links.setHandler`, and `MenuManager` asks the seam (the menu item appears when the answer comes); the splitting of a command line and the reading of an argument moved from `util/OpenArguments` (now only the scheme and the query of a link) into the provider, with their unit tests moved from JUnit to `tests/shell/shell-nwjs.test.mjs` (`npm run test:shell-unit`); the static pages share `war/js/shell-page.js`; an external link opens in a new tab when the page has no shell (it failed there before).
- Not run by a test: the menu items File → New Window and File → Exit themselves, and Help → About Circuits (each is one call of the operation the scenarios drive).

### Phase 4 — The core: window, start, arguments [DONE]  {#PL_DSH_P4}

**Depends on:** Phase 3
**Implements:** [SP_DSH_01_01](./desktop-shell.sp.md#SP_DSH_01_01) (provider `core`), [SP_DSH_01_02](./desktop-shell.sp.md#SP_DSH_01_02), [SP_DSH_01_04](./desktop-shell.sp.md#SP_DSH_01_04), [SP_DSH_01_05](./desktop-shell.sp.md#SP_DSH_01_05), [SP_DSH_01_09](./desktop-shell.sp.md#SP_DSH_01_09), [SP_DSH_02_04](./desktop-shell.sp.md#SP_DSH_02_04), [SP_DSH_02_06](./desktop-shell.sp.md#SP_DSH_02_06), [SP_DSH_02_07](./desktop-shell.sp.md#SP_DSH_02_07) (the hidden-window switch), [SP_DSH_02_09](./desktop-shell.sp.md#SP_DSH_02_09), [SP_DSH_03_01](./desktop-shell.sp.md#SP_DSH_03_01), [SP_DSH_03_04](./desktop-shell.sp.md#SP_DSH_03_04), [SP_DSH_04_01](./desktop-shell.sp.md#SP_DSH_04_01), [SP_DSH_04_02](./desktop-shell.sp.md#SP_DSH_04_02)
**Verify:** [SP_DSH_05_01](./desktop-shell.sp.md#SP_DSH_05_01) rows seam, `window.open`, new window by a link, help window, close request (all three), `window.setTitle`, `onArguments` (`cargo test`), engine check (`cargo test`), a hidden window — the engine does not offer the switch (`cargo test`); [SP_DSH_05_02](./desktop-shell.sp.md#SP_DSH_05_02) "only pages of the core's windows get operations"; [SP_DSH_05_04](./desktop-shell.sp.md#SP_DSH_05_04) two starts at once, the link limit of the new shell — the three `cargo test` rows by test, the others by hand in this phase and as scenarios of the shell layer from Phase 5 — plus: the page of the debug build loads with no script error and a circuit simulates

Carried from the review of Phase 3: the seam's `emit` keeps an event of a type with no handler for the first handler of that type ([SP_DSH_01_05](./desktop-shell.sp.md#SP_DSH_01_05)); no path of the provider `nwjs` reaches that store, so this phase gives it its test (the `core` provider sends through `emit`) and decides, when the core starts to send, whether the store needs a bound or is for application pages only.

| Entity | Module | Purpose |
|--------|--------|---------|
| Crate | `src-tauri/Cargo.toml`, `build.rs`, `tauri.conf.json`, `capabilities/windows.json` | the shell, its one command, the capability of the windows |
| Start | `src-tauri/src/main.rs`, `lib.rs` | engine check → single program → log directory → first window → start arguments |
| Dispatch | `src-tauri/src/shell/mod.rs` | `shell(op, args)`: the closed list, ShellError, the calling window |
| Windows | `src-tauri/src/shell/window.rs` | labels, application and help windows, ready state, `app.hello`, `window.*`, the close flow with its limit and native question, the navigation guard, new-window requests of the page, the smallest size, the remembered size, the engine's timer slowing of a hidden page switched off, with one log line when the engine does not offer the switch ([SP_DSH_02_07](./desktop-shell.sp.md#SP_DSH_02_07)) |
| Arguments | `src-tauri/src/start_args.rs` | `onArguments`: classification (a pure function), target window, kept requests |
| Engine | `src-tauri/src/engine.rs` | version compare against `ENGINE_FLOOR`, the refusal, the switch of the timer slowing, the name of a software renderer |
| Close flow | `src-tauri/src/shell/close_flow.rs` | the close flow as a state machine that holds no window, so that each edge of [SP_DSH_04_02](./desktop-shell.sp.md#SP_DSH_04_02) has a test |
| Native dialogs | `src-tauri/src/native_dialog.rs` | the engine message and the close question, shown with `rfd` |
| Core log | `src-tauri/src/logs.rs` | the log directory and the core's own log file |
| Scripted answers | `src-tauri/src/shell/test_answers.rs` | the answers file of [SP_DSH_02_11](./desktop-shell.sp.md#SP_DSH_02_11): the variable, the line at the start, the record of answered dialogs, the close question; the two file dialogs join it in Phase 6 |
| Provider `core` | `war/js/shell.js`, `ShellBridge.java` | calls and events of the core; the name of a software renderer comes in AppInfo |
| Close prompt and notice | `DialogManager`, a dialog of `client/dialog/`, `CirSim`, the locale files | the page's answer to `close-request` (Cancel, Discard); the software-drawing notice with its preference. The browser's leave-page message of `CirSim` stays for the provider `none` |
| Run command | `package.json`, `scripts/dev_n_build.js` | `npm run start:core`: the debug build against `target/site/` |

Pseudocode sketch:

    ON program start:
        IF engine version < ENGINE_FLOOR: native message; EXIT non-zero
        register single program (second start → onArguments(args, true))
        make the log directory; items ← readOldProfile()        # Phase 9; empty until then
        open window w1 (start script when items exist); onArguments(own args, false)

Notes:
- `.gitignore` gains `src-tauri/target/` and the generated schema folder of the shell.
- How the shell reports a new-window request of the page is checked first; when it gives no hook, the help links of `dialog/EditInfo.makeLink` ask for the help window through the seam.
- `docs/_framework.md` gains the core as a module with its seam, and SP_USR the preference `shellSoftwareDrawNoticeShown` (docs sync of the phase).
- Done beyond the table: the capability covers the help windows (`h*`); `npm run test:core` runs the tests of the core; a refused start shows its message from a minimal application without the single-program name and ends with exit code 2; `build.rs` names `target/site/` as an input, so a build after a change of the page alone embeds the new page; the seam keeps at most 100 events of a type and has its test (`tests/shell/shell-core.test.mjs`); the texts of the close prompt and the notice are in the Ukrainian and Russian locale files only.
- Three defects the window checks found, fixed in this phase: the dialog plugin replaced the page's `alert` and `confirm` ([DEC_03](#PL_DSH_DEC_03)); a page cannot see software drawing ([SP_DSH_DEC_09](./desktop-shell.sp.md#SP_DSH_DEC_09)); a build after a change of the page alone kept the old page.
- A file given to a start reaches the page as an open request, and the page's read is refused `unavailable` until Phase 6.

Results of the window checks (debug build, WebKitGTK 2.54.5, a virtual display without a window manager; scripts and result files: `.dev_flow/cache/shell-window-checks/`):

| Check | Result |
|-------|--------|
| The page | provider `core`; `app.hello` gives the AppInfo; the default circuit simulates; no script error |
| Refusals | an unknown operation and one not served yet → `unavailable`; a title of 301 characters → `invalid`; `window.closeReply` with no request → `not_allowed`; another command of the shell → refused by the capability; a navigation to another origin → cancelled, one log line |
| A hidden window | 16 ms timer ticks in 2 s: 100 visible, 101 unmapped (the prototype without the switch: 148 → 9) |
| Windows | `window.open` gives `w2`; a link with a new-window target to a built-in help file opens a help window; links to another origin and to the application's page open nothing |
| The close flow | a help window and an unmodified window close at once; a modified one shows the page's prompt — Cancel keeps, Discard closes, and the program ends with its help windows; a page that does not answer within the limit gets the native question, answered from the answers file (`wait`, then `close`) and recorded |
| Size | the first window, resized and closed, opens with that size at the next start |
| Starts | a second start with a link exits with code 0 and the circuit opens in the running window; two starts at once are one program; with no session bus two starts are two programs |
| The link limit | links of 30 001, 60 000 and 120 000 characters arrive whole in the core, which gives the page a `too-long` request in their place, and the page shows its message; 30 000 opens |
| An older engine | one message window, the same text on the error output, exit code 2, no state directory |

Not reached by these checks: the page of a second window and of a help window (the automation interface drives the first page only; the admission of a help window's operations has its `cargo test`), the choice of the target window by focus (no window manager), a real desktop session.

### Phase 5 — The shell and engine test layers [DONE]  {#PL_DSH_P5}

**Depends on:** Phase 4
**Implements:** [SP_DSH_02_11](./desktop-shell.sp.md#SP_DSH_02_11)
**Verify:** phase-local — `npm run test:mcp` passes against NW.js with unchanged expected results after its scenarios moved to the handle; `npm run test:shell` starts the core variant on a virtual display with a scratch home, passes the engine layer (the page loads with no script error, a circuit is drawn, a simulation advances) and the window and start scenarios of Phase 4 and the row "a hidden window — the engine knows the window is hidden" of [SP_DSH_05_01](./desktop-shell.sp.md#SP_DSH_05_01); the user's own profile, registry and handler file have the same digest before and after

| Entity | Module | Purpose |
|--------|--------|---------|
| Client | `tests/shell/webdriver.mjs` (new) | session, script execution, key actions over the W3C protocol |
| Handle | `tests/shell/handle.mjs` (new) | what a scenario may ask of a running application, whatever the shell. Data: `shell`, `name`, `dir`, `home`, `pid`, `runtime`; what only one launcher gives stands apart under `own`. Calls: `ev`, `A` (a call of the Agent API), `status`, `pressKey` (with modifiers), `click`, `openWindow`, `pages`, `closeWindow(force)`, `chooseFile(kind, path, ask)` (gives a path to a file dialog: under NW.js it sets the path on the page's file input; under the core it adds a scripted answer and runs `ask`, the page's action that asks for the dialog), `watchFileDialog(kind)` and `fileDialogAsked(kind)` (whether a dialog of the kind was asked since the watch began: the page's file input under NW.js, a new line of the record of scripted answers under the core), `answerDialogs` (the core only: lines for the native close question, used by the shell layer), `clipboardText` (NW.js only), `quit`, `kill`, `waitExit`. A launch may name a prepared home, an earlier handle to start again on its profile, and that it does not wait for the endpoint |
| Launcher, core | `tests/shell/launch.mjs` (new) | own `Xvfb`, a session bus per start (`dbus-run-session`: on the desktop's bus the single-program check would end a test start in the developer's running copy; a second start beside a living handle, for the scenarios of [SP_DSH_02_06](./desktop-shell.sp.md#SP_DSH_02_06), is given that handle's bus and home — the child that `dbus-run-session` starts writes the address of its bus into the run directory first, since only that child is told it), scratch home and data directories, the engine's WebDriver server (`WebKitWebDriver`), the program; gives the handle over WebDriver, shell operations and the scripted answers of [SP_DSH_02_11](./desktop-shell.sp.md#SP_DSH_02_11). A plain start without the driver serves the second starts and the starts whose page nothing drives. Its run as the application wrapper of the bridge scenarios is built in Phase 7 |
| Launcher, NW.js | `tests/mcp/e2e.mjs` | its present launcher gives the same handle over the debugging protocol and the runtime calls. The scenarios stop calling `nw.cdp.send` (pointer, keys, file chooser), `nw.targets()`, `nw.Window.open` and `close`, `nw.App.quit`, `nw.Clipboard`, `process.pid` and `process.versions` directly, and stop reading the page's file inputs (`#LoadFileElement`, `#SaveFileElement`): they ask the handle (`chooseFile`, `watchFileDialog`, `fileDialogAsked`) |
| Bridge scenarios | `tests/mcp/e2e.mjs` (`appWrapper`, `scenBridge`) | the wrapper comes from the launcher of the shell; "a second live instance" and "end one instance" become two calls with the forms of [SP_DSH_02_11](./desktop-shell.sp.md#SP_DSH_02_11): the present `startWrapper` and `stopInstance` under NW.js, `openWindow` and `closeWindow` of the handle under the core |
| Scenarios | `tests/shell/harness.mjs` (new), `tests/shell/README.md` | engine layer; shell scenarios `window`, `hidden`, `close`, `question`, `starts`, `program`, extended by Phases 6, 7 and 9; a digest of the user's own profile, registry and handler file before and after a run |
| Command | `package.json` | `test:shell`; `test:shell-unit` names its files (`tests/shell/*.test.mjs`) |
| Frame close | `tests/shell/wmdel.py` (new) | sends a frame the close request of a window manager's button: the virtual display has no window manager |

Notes:
- `tauri-driver` is not used ([DEC_04](#PL_DSH_DEC_04)); `tests/shell/README.md` names the programs of the machine the layer needs.
- The scenarios run against the debug build until Phase 10 and against the packaged program in Phase 11.
- Moved to Phase 7, where a window has an endpoint and the suite can run against the core: the launcher run as the application wrapper of the bridge scenarios (whether a second client may use the driver's session by its id is checked there first; when it may not, the launcher run as a program serves the calls of the handle itself, over a socket in the run directory), and the suite's parameter that chooses the shell.
- The scenarios of the NW.js suite are moved to the handle before any of them runs against the core, so a difference found then is a difference of the shells, not of the drivers.
- The shell layer holds the hidden-window row of [SP_DSH_05_01](./desktop-shell.sp.md#SP_DSH_05_01): it unmaps the window on the virtual display with `xdotool`, the way Phase 1 measured it, and compares the medians of three agent runs before and after, with one run before them that is not counted: the first run of a page is the slow one.
- From Phase 4: the engine gives its automation session the page of the first window only ([SP_DSH_02_11](./desktop-shell.sp.md#SP_DSH_02_11)), so `openWindow`, `pages` and `closeWindow` of the handle cannot read a second page through it — they go through the window's endpoint once Phase 7 gives one, and through the frames of the display before that. The check client of Phase 4 (`.dev_flow/cache/shell-window-checks/`: a W3C client over `WebKitWebDriver`, the launcher under a session bus and a virtual display of its own, a sender of the frame's close request) is the seed of `tests/shell/`; whether `tauri-driver` adds anything over `WebKitWebDriver` driven directly is decided first.
- A fresh profile on a virtual display shows the software-drawing notice — a dialog of the page that holds no script; a scenario closes it or starts with the preference set.
- The launcher's output is never piped into another command: the daemons of the private session bus keep the pipe open.
- Done in this phase. `tests/shell/handle.mjs` states the handle and builds it for both launchers (`makeHandle` refuses a member outside the contract; a call of one shell alone throws under the other). The NW.js launcher of `tests/mcp/e2e.mjs` gives the handle; its scenarios no longer reach the debugging protocol, the runtime's calls or the page's file inputs, and the bridge scenarios name their three shell-bound steps in one place (`BRIDGE_SHELL`). The launcher of the core closes the software-drawing notice of a fresh profile unless a scenario asks to keep it.
- Before the windows have endpoints, `pages()` of the core's handle gives the frames of the display, and `closeWindow` of another window without its prompt, or by an instance record, is refused with a message that names Phase 7.

**Result (2026-12-29, debug build, WebKitGTK 2.54.5, virtual display):** `npm run test:shell` — one run of the seven scenarios, after the fixes of the review: 50 checks pass, none fails, in 92 s (engine 10, window 10, hidden 3, close 8, question 6, starts 8, program 4, and the user's own files untouched); the hidden-window row: medians 458 ms shown and 267 ms hidden for a run of 100 ms of simulated time. `npm run test:mcp` against NW.js after the move to the handle — the default group, 89 rows: 77 pass, 0 fail, 12 skipped (8 of the groups not selected, 3 manual rows, 1 covered by the live suite). The bridge scenario ran here for the first time in this task: its rows had been skipped in the runs of Phases 2 and 3, because the bridge's own dependencies (`npm install` in `mcp/bridge/`) were not installed; with them the scenario passes (12 rows), start with a file and two windows included.

### Phase 6 — The core: file, log and link operations [DONE]  {#PL_DSH_P6}

**Depends on:** Phase 4; Phase 5 for the checks
**Implements:** [SP_DSH_01_03](./desktop-shell.sp.md#SP_DSH_01_03), [SP_DSH_02_02](./desktop-shell.sp.md#SP_DSH_02_02), [SP_DSH_02_03](./desktop-shell.sp.md#SP_DSH_02_03), [SP_DSH_02_05](./desktop-shell.sp.md#SP_DSH_02_05), [SP_DSH_03_02](./desktop-shell.sp.md#SP_DSH_03_02), [SP_DSH_03_04](./desktop-shell.sp.md#SP_DSH_03_04); the error codes of [SP_DSH_01_02](./desktop-shell.sp.md#SP_DSH_01_02) these operations give; the scripted answers of the file dialogs of [SP_DSH_02_11](./desktop-shell.sp.md#SP_DSH_02_11)
**Verify:** [SP_DSH_05_01](./desktop-shell.sp.md#SP_DSH_05_01) rows `files.read` (both), `files.write` (all four), `files.chooseSave`, `log.append`, `links.openExternal`, `links.setHandler`; [SP_DSH_05_02](./desktop-shell.sp.md#SP_DSH_05_02) "a refused operation changes nothing"; [SP_DSH_05_04](./desktop-shell.sp.md#SP_DSH_05_04) "the log directory cannot be made" — the `keep` rows as `cargo test` in a scratch directory, the others once through the shell layer

| Entity | Module | Purpose |
|--------|--------|---------|
| Files | `src-tauri/src/shell/files.rs` | stat, read with the limit, write through a staging file and a rename, the two dialogs with the `busy` state of a window |
| Log | `src-tauri/src/shell/log.rs` | the name rule, append and write of a page's log files, never through a link; the log directory with its fallback and the core's own log lines stay in `src-tauri/src/logs.rs` (Phase 4) |
| Scripted answers | `src-tauri/src/shell/test_answers.rs` | the two file dialogs take their answers from the file of Phase 4 and add their lines to its record |
| Error names | `src-tauri/src/shell/files.rs` | the name of a system error number in the message of `io_error` ([SP_DSH_01_02](./desktop-shell.sp.md#SP_DSH_01_02)); the provider `nwjs` already gives it |
| Links | `src-tauri/src/shell/links.rs` | the scheme check and the opener — the system's tool, started directly ([DEC_05](#PL_DSH_DEC_05)); the handler file, its registration and its removal on failure |
| File dialogs | `src-tauri/src/native_dialog.rs`, `src-tauri/src/shell/window.rs` | the two file dialogs with `rfd`, made on the main thread and waited for off it; the `busy` state of a window, which the close question shares |
| Dispatch | `src-tauri/src/shell/mod.rs` | the operations that wait — for the file system, a program, a dialog — run on a thread meant for waiting |
| Open File of the page | `client/LoadFile.java`, `client/ShellBridge.java`, `client/DesktopOpen.java`, `client/ActionManager.java` | Open File asks `files.chooseOpen` and reads the file through the shell; the file input serves a browser and the provider `nwjs`; a file given to a start is opened by the same code |
| Scenarios | `tests/shell/harness.mjs` | `files`, `links`; `starts` expects a file given to a start to open |

Notes:
- The staging file is created with the standard library (exclusive create, permission bits, flush to disk, rename); no crate is added for it.
- The two file dialogs are shown with `rfd`, as the close question is ([DEC_03](#PL_DSH_DEC_03)). Before `tauri-plugin-opener` is added its start script is read: it is used only when it leaves the page's links alone, or with that part switched off; else the core opens an address with the system's tool itself.
- `files.write` is critical: the `changed` case is tested by replacing the target with a link between the check and the write, and the staging-name case by giving the function the name source.
- Found while reading the code, and added to the phase: the page's Open File took the path from its file input, which only the engine of NW.js fills. Under the core a document would have opened unlinked, and every Save would have asked for a name. Open File now asks `files.chooseOpen`; a provider without it (`nwjs`) answers `unavailable` and the file input serves.
- `tauri-plugin-opener` was not added ([DEC_05](#PL_DSH_DEC_05)).
- The handler entry names its icon (`circuitjs1-desktop`) and the program by the path of the running copy; Phase 10 installs the icon under that name. A copy that runs from an AppImage would write a path that does not last — the backlog item of AppImage carries it.
- Before the phase: six rules for the Rust core were written from the candidates of the reviews of Phases 4 and 5 (RULE_ERR_007, RULE_ARCH_011, RULE_ARCH_012, RULE_STYLE_011, RULE_STYLE_012, RULE_TEST_009).
- In a test the system's tools are stood in for by two scripts put first on the search path: no browser starts and no handler is registered on the machine.

**Result (2026-12-29, after the fixes of the two review rounds).** `npm run test:core`: 52 tests pass. `npm run test:shell`, all nine scenarios in one run on the virtual display — 68 checks pass, 0 fail (`files` 13, `links` 5, `starts` 8). Under NW.js: `node tests/mcp/e2e.mjs user_save bridge files` — 29 pass, 0 fail before the review (Open File falls back to the file input there), `user_save` again after its fixes — 6 pass; `node tests/live/harness.mjs start_link agent_files` pass. Not reached by a test: a real browser opened by `links.openExternal`, a real registration with `xdg-mime`, the link-handler item of the menu and an external link of the About page under the core (the page of a frame is the first window's, but no scenario opens About), the replace question of the native save dialog — they stand in the acceptance list ([SP_DSH_05_03](./desktop-shell.sp.md#SP_DSH_05_03) A2, A5). Also not reached by a test, each a path the review's fixes added: a registration command that fills its error output or leaves a descendant holding it, a file system that refuses to set permission bits (a network place mounted by the file manager), a path that is not Unicode chosen in a native dialog, a failure between the begin and the end of a dialog, a window destroyed while its file dialog is open.

### Phase 7 — The MCP endpoint, the registry and the relay [DONE]  {#PL_DSH_P7}

**Depends on:** Phases 4, 5
**Implements:** the event `agent-call` of [SP_DSH_01_05](./desktop-shell.sp.md#SP_DSH_01_05), [SP_DSH_01_06](./desktop-shell.sp.md#SP_DSH_01_06), [SP_DSH_01_07](./desktop-shell.sp.md#SP_DSH_01_07), [SP_DSH_02_07](./desktop-shell.sp.md#SP_DSH_02_07) (operations, endpoint start, instance record, relay, hidden window), [SP_DSH_03_03](./desktop-shell.sp.md#SP_DSH_03_03), [SP_DSH_04_03](./desktop-shell.sp.md#SP_DSH_04_03)
**Verify:** [SP_DSH_05_01](./desktop-shell.sp.md#SP_DSH_05_01) rows `agent.attach` (default; disabled and bad host as `cargo test`), `agent.status`, relay (a foreign answer as `cargo test`; the page throws); [SP_DSH_05_02](./desktop-shell.sp.md#SP_DSH_05_02) one endpoint per window, MCP only (404 for a page file), a window works when its endpoint failed; [SP_DSH_05_04](./desktop-shell.sp.md#SP_DSH_05_04) the base port is taken, a reload — plus: the endpoint, hostile-request, port and instance scenarios of `tests/mcp/e2e.mjs` pass against the core

| Entity | Module | Purpose |
|--------|--------|---------|
| Endpoint | `src-tauri/src/mcp/endpoint.rs` | `agent.attach`: validation, the port walk, one listener per window, status, stop on close and reload |
| HTTP | `src-tauri/src/mcp/http.rs` | the path, methods, sizes, statuses, the Origin rule and the timeouts of [SP_MCP_02_01](./mcp-server.sp.md#SP_MCP_02_01) |
| Protocol | `src-tauri/src/mcp/protocol.rs` | JSON-RPC classification and dispatch, the two revisions, `initialize`, `ping`, the 200 s backstop |
| Registry | `src-tauri/src/mcp/registry.rs` | the instance record, strictly increasing `startedAtMs`, removal of the records and the unfinished record files (`.json.tmp`) of dead processes by the rule of `removeDeadRecords` in `mcp/server/src/registry.js` — the count is `removedRecords` |
| Relay | `src-tauri/src/mcp/relay.rs` | `callAgent`, pending calls by `callId`, the limit, failures on close and reload |
| Page | `war/js/shell.js`, `ShellBridge.java`, `agent/AgentJsBridge.java`, `McpServerStatus.java`, `dialog/McpServerDialog.java` | `agent.attach` after the Agent API is exported; its answer goes to the status handler of today (`AgentJsBridge.onMcpStatus`), which writes the endpoint's log lines from the status, with `removedRecords` read as a count; the `agent-call` handler over `callAsync`; the dialog reads `agent.status`. Under `nwjs` the provider maps both operations to the in-page server |
| Suite | `tests/mcp/e2e.mjs` | a parameter of the run chooses the shell and its launcher; everything that differs by shell stands in one table of the suite, as [SP_DSH_02_11](./desktop-shell.sp.md#SP_DSH_02_11) lists it: the driving forms — among them giving a path to a file dialog, seeing that one was asked and a Save dialog left unanswered, which replace the scenarios' own use of `#LoadFileElement` and `#SaveFileElement` — the `pid` rule of the two-window scenarios (two values under NW.js, one under the core), and the three expectations of one shell only; the request pending at a close is outside the table (a known defect of the NW.js server, no check) — the clipboard after Copy, the staging name, the bound of the hidden-window row |

Notes:
- The hidden-window means decided in Phase 1 is A and is built in Phase 4; nothing of it is built here.
- The phase ends with the catalogue of one tool (`circuit_documents`), enough to prove the path end to end.
- From Phase 5: the launcher of the core, run as a program, becomes the application wrapper of the bridge scenarios, and a parameter of the run chooses the shell; `openWindow`, `pages` and `closeWindow` of the core's handle go through the windows' endpoints from here on; the scenario's page action that asks for the Open dialog (the toolbar's Open) is first exercised under the core here.
- From the review of Phase 5: `ev` of the core's handle evaluates a script the way the debugging protocol does (the value of its last expression statement) and a call may name the time its script takes, so the suite's scenarios need no second form. Still different between the launchers, to be made one before the suite runs against the core: the NW.js launcher builds an Agent call with `call` for most operations, the core's with `callAsync` for all (`agentExpr` of `tests/shell/handle.mjs`); and the NW.js launcher leaves a test start on the developer's session bus and runtime directory, which the core's launcher replaces.
- From Phase 6: `chooseFile('open', …)` of the core's handle has its page action now — Open File asks `files.chooseOpen` — and is used by the scenario `files` of the shell layer; the user-save scenario of the suite needs no other form under the core.
- Done in this phase beyond the table: `src-tauri/src/mcp/validate.rs` (the Validation entity of Phase 8 — the one tool needs it), `mcp/text.rs` (the text part of a tool result is written the way a script writes a number, `0.000001` and not `1e-6`, and keeps the order of the keys, so it equals the text the in-page server gives), `mcp/tools.rs` with the one tool and its descriptor `src-tauri/catalogue/circuit_documents.json` (written once from the catalogue of `mcp/server/src/tools.js`; the dump of Phase 8 replaces it), and the version of the tool set with the instructions text, copied into `mcp/mod.rs` until that dump carries them.
- The page: the dialog asks `agent.status` when it opens and once a second while it shows — nothing tells the page of a tool call under the core; the status the app keeps (`CircuitJS1Agent.debugMcpStatus()`) is the last one it took, and `status()` of both handles asks the seam. A browser build asks for no endpoint and starts no server: the live scenario `mcp_browser` expects the bundle as loaded and a start by hand answered `disabled`.
- The suite: the variable `MCP_SHELL=core` chooses the core and its launcher (`tests/shell/launch.mjs`); the table `SHELL_FACTS` of `tests/mcp/e2e.mjs` holds what a scenario expects differently — so far the pid rule; both launchers build an Agent call the same way (`agentExpr`), and the NW.js launcher starts the application with a runtime directory of its own and no session bus. Under the core the handle finds the window of an instance record while it has one opened window: a record names no window, and the automation reaches the first page only.
- Moved to Phase 8, with the tools they need: the launcher of the core run as the application wrapper of the bridge scenarios, the three one-shell expectations of the table, closing another window than the first without its prompt (the form "ending one instance" of [SP_DSH_02_11](./desktop-shell.sp.md#SP_DSH_02_11) needs a means of the core), and the row "arbitrary Mcp-Session-Id" of the endpoint scenario, which counts 15 tools.

**Result (2026-12-30, after the fixes of the review):** `npm run test:core` — 92 tests pass; `npm run test:shell-unit` — 19 (one new: the status of the in-page server has the shape of the contract). Against the core (`MCP_SHELL=core node tests/mcp/e2e.mjs endpoint hostile portbusy allbusy instances stale`): 20 rows pass and one fails as named above — the row that counts 15 tools; among the passing: the instance record with mode 0600 in a directory 0700, both revisions, the Origin rule, the 16 MB limit, the next port when the base port is taken, the failed state with its log line and dialog row when the range is taken, two windows with two records and one pid, a stale record removed, File → Exit removes the record and frees the port. Under NW.js after the page change: the default group of `node tests/mcp/e2e.mjs` — 77 rows pass, none fails, 12 are skipped (8 not selected, 3 manual, 1 covered by the live suite). The slow scenario against the core (`hostile_slow`): incomplete headers closed after 10 s, an incomplete body after 60 s. The live scenarios `mcp_browser` and `mcp_dialog` pass in the browser build. Not run in this phase: an address other than loopback under the core, and a page that throws inside a relayed call in a real window (the relay's failure path is a `cargo test`).

### Phase 8 — The tool catalogue and the resources [DONE]  {#PL_DSH_P8}

**Depends on:** Phase 7
**Implements:** "What stays" of [SP_DSH_02_07](./desktop-shell.sp.md#SP_DSH_02_07) — [SP_MCP_02_02](./mcp-server.sp.md#SP_MCP_02_02), [SP_MCP_02_03](./mcp-server.sp.md#SP_MCP_02_03), [SP_MCP_03](./mcp-server.sp.md#SP_MCP_03), tool descriptors and results; the file rule of agents enforced by the core
**Verify:** [SP_DSH_05_01](./desktop-shell.sp.md#SP_DSH_05_01) row relay (a tool call equals the NW.js server's result); A3 of [SP_DSH_05_03](./desktop-shell.sp.md#SP_DSH_05_03) — `npm run test:mcp` against the core, the bridge scenarios included, with the expected results of [SP_DSH_02_11](./desktop-shell.sp.md#SP_DSH_02_11) — plus: `tools/list`, `resources/list` and `resources/templates/list` of both servers are equal as JSON

| Entity | Module | Purpose |
|--------|--------|---------|
| Dump | `mcp/server/tools/dump-catalogue.js` (new), `npm run build:mcp` | writes `src-tauri/catalogue/tools.json` (with the tools version and the instructions text) and `resources.json` from the present catalogue, and two files of recorded cases the core's tests are held against: `plan-cases.json` (92 tool calls with the Agent API call each becomes, or its refusal) and `shape-cases.json` (15 whole calls against a stand-in for the Agent API, with the size and a digest of each result); a unit test of `mcp/server/test/` fails when the committed files differ from a fresh dump. Every build of the page (`scripts/dev_n_build.js`: `buildgwt`, `devmode`, `build`) runs the dump with the bundle, and a file whose text would not change is left untouched, so cargo does not build the core again for it |
| Catalogue | `src-tauri/src/mcp/catalogue.rs` | the built-in descriptors, the instructions text, the agent-format document |
| Validation | `src-tauri/src/mcp/validate.rs` | the schema subset the server enforces: types, required fields, enumerations, unknown arguments ([SP_MCP_03_02](./mcp-server.sp.md#SP_MCP_03_02)) |
| Tools | `src-tauri/src/mcp/tools.rs` | the 15 tools: action routing, argument mapping, the relay call |
| Shaping | `src-tauri/src/mcp/shaping.rs` | text sizing, hint rewriting, the reduction notes, the image content of a render |
| Resources | `src-tauri/src/mcp/resources.rs` | fixed resources and templates |
| File rule | `src-tauri/src/mcp/tools.rs` | [SP_AGA_03_09](./agent-api.sp.md#SP_AGA_03_09) checked before the relay for the tools that name a file; a path outside it is answered with the page's own result text |
| Launcher as a program | `tests/shell/launch.mjs`, `tests/shell/webdriver.mjs` | `coreWrapper` writes the script a bridge scenario gives as the application; run as a program the launcher starts the core, writes the address and the id of its WebDriver session and lives as long as the program; `attachCore` gives the handle of that program over the session (`attachSession`) |
| Suite | `tests/mcp/e2e.mjs` | every scenario runs against either shell: the one-shell expectations and the second differing one stand in `SHELL_FACTS`, the forms of the bridge scenarios in `BRIDGE_SHELL`; the recorder of Agent API calls is two calls of the handle; the three lists are compared with the catalogue files |

Notes:
- The tools are carried over one group at a time, each closed by its scenarios of the suite; the suite is the measure of equality, texts included.
- Unit tests of the JavaScript server are not ported one for one: the `keep` rows of the specification and the suite cover the behaviour.
- Done as planned, with one change of method: the argument mapping and the shaping were ported whole and held against cases recorded from the JavaScript server (the two extra files of the dump), not one group at a time; the first build passed all of them, and the suite then confirmed it.
- The handle of the core gives the value of a script once the file operations the page began have ended: file work of the page is asynchronous under the core, and seven rows of the user-save scenario read the page before it was done. Only `files.*` is counted, and the wait is part of the script's own request — a second request per script made the busy-policy row miss the 1.5 s of its run, and a count of every shell operation held a script until the run's log lines were answered.
- The bridge rows passed in the first run of this phase without proving anything: their wrapper still started NW.js. The wrapper is chosen by shell now, and the log line of a run names the program.
- Found by the two-window rows: a second window opens with the documents its profile last stored, so the rows tell the instances apart by a document made after both run (SP_DSH_02_11); what a new window should open with is a question of the application, filed as a todo.
- For Phase 12: the catalogue files and `mcp/server/agent-format.md` (included by `catalogue.rs` from its present place) become the sources; `plan-cases.json` and `shape-cases.json` stay as fixtures of the core's tests once the dump that wrote them is gone; `SHELL_FACTS` and `BRIDGE_SHELL` lose their `nwjs` side.

**Result (2026-12-30):** `npm run test:core` 108 pass with no compiler warning — the 92 plan cases and the 15 shape cases equal the JavaScript server's; `npm run test:mcp-unit` 30 pass, `npm run test:shell-unit` 19 pass. The MCP suite, default group, one run each after the last change: under NW.js 77 rows pass, 0 fail; against the core (`MCP_SHELL=core`) 77 rows pass, 0 fail — the bridge scenarios started the core; under each shell 12 rows are skipped (8 not selected, 3 manual, 1 covered by the live suite). `npm run test:shell`: 68 checks pass. After the last build of the page and of the debug program: `endpoint` under NW.js 12 rows, `endpoint tools` against the core 30 rows. After the fixes of the review (the titles of two rows said by shell, the dump in every build of the page, a file operation that never ends fails a run, the wrapper known by its command line): the suite against the core once more — 77 rows pass, 0 fail, no file operation left pending; under NW.js `dialog files` — 14 rows; the shell layer in one run — its 68 checks pass, and the new check `layer.fileOperationsEnded` passes in a rerun of `files` once the scenario that leaves a native dialog open on purpose is excepted. Not run against the core: the groups `slow` and `clients`; the three manual rows; a path chosen in a native file dialog.

### Phase 9 — The move of the old profile [DONE]  {#PL_DSH_P9}

**Depends on:** Phases 4, 5; Phase 1 for the start-script result
**Implements:** [SP_DSH_01_08](./desktop-shell.sp.md#SP_DSH_01_08), [SP_DSH_02_08](./desktop-shell.sp.md#SP_DSH_02_08), [SP_DSH_03_05](./desktop-shell.sp.md#SP_DSH_03_05), [SP_DSH_04_04](./desktop-shell.sp.md#SP_DSH_04_04)
**Verify:** [SP_DSH_05_01](./desktop-shell.sp.md#SP_DSH_05_01) rows `readOldProfile` (three stores, `cargo test`) and start step (a scenario of the shell layer on a prepared scratch home: the old values replace, the second report is refused; an old profile that does not fit leaves `MOVE_ROOM` free, sets `MOVE_MARK` and names the keys left out, and a store that already holds the mark is reported from it); [SP_DSH_05_02](./desktop-shell.sp.md#SP_DSH_05_02) the old profile is unchanged (`cargo test`), the move runs once; [SP_DSH_05_04](./desktop-shell.sp.md#SP_DSH_05_04) the new store refuses an item, the state file is damaged (`cargo test`); the row "the old store is in use" is not run in this phase (Result)

| Entity | Module | Purpose |
|--------|--------|---------|
| State | `src-tauri/src/profile/state.rs` | `shell-state.json`: defaults, atomic write, the damaged-file rule |
| Reader | `src-tauri/src/profile/old_store.rs` | copy, read, key filter by `OLD_ORIGIN`, decoding, skipped keys, the tries, the folder of the old profile for `AppInfo.profileMove.oldFolder` |
| Start step | `src-tauri/src/profile/start_step.rs`, `src-tauri/js/start-step.js` | the line of every application window that removes `MOVE_PROBE`; the script of the first window with the items — the order, the room check, the mark with its lists, the report from a mark that exists; `profile.moveDone` |
| Message | `CirSim` at its start, the locale files | reads `AppInfo.profileMove` from the adapter and shows the text of the outcome when `announce` is true |
| Fixtures | `src-tauri/tests/fixtures/old-store-*/` | three small stores written by the NW.js application on a scratch profile with the script of the trial (`.dev_flow/cache/old-profile-trial/`): a log only, a log with removed and rewritten keys, a store with a table file; at most 500 KB together. The store of the scenario "the old profile does not fit" is no fixture: the test writes it at its start with the library the reader uses |
| Move | `src-tauri/src/profile/mod.rs` | the move of one run: the read at the start, the step handed to the first application window, the report accepted once, `AppInfo.profileMove` and which window tells the user |
| Fixture maker | `src-tauri/tests/fixtures/make-old-stores.mjs`, `README.md` | starts the NW.js application three times on a new scratch profile and keeps each store with what its page saw; 490 458 bytes together |
| Store writer | `src-tauri/examples/write_old_store.rs` | writes a store of given items with the reader's library — the old profile that does not fit |
| Test of the step | `tests/shell/start-step.test.mjs` | the start script against a stand-in of the page's storage with a bound in bytes: the order, the replacing, the room, the mark, the report from a mark, no report without a mark, the bound of the list (`npm run test:shell-unit`) |
| Scenario | `tests/shell/harness.mjs` (`profile`) | six starts of the core on prepared scratch homes: a move, a start after the state file was lost, a start after `done`, a failed try with its message, the retry that replaces, an old profile that does not fit |

Notes:
- The fixtures hold synthetic keys only; no file of a real profile enters the repository.
- The start step reports by itself: Phase 1 showed the call to the core answered from a start script before the document had loaded. It writes the shortest values first, puts a key the storage refuses (`QuotaExceededError`) into `leftOut`, then frees `MOVE_ROOM` by taking back the items written last, and only then sets `MOVE_MARK`, which holds the outcome (C_DSH DEC_10).
- Docs sync of the phase: SP_USR names the key `shell.profileMoved`.
- When a table file cannot be made under the size budget, the third store is written by the reader's own library and the trial script stays the check against a real one.
- Done as planned, with the table file made by the NW.js application: text that packs well, more of it than the store's write buffer of 4 MB, goes into a table of about 200 KB once the next write comes.
- Found by the scenario: the page says `app.hello` more than once in a load (the script of the title, then the Java adapter, which keeps its answer for the log and the start notices), and the first answer alone carried `announce` — the message was never shown. The core now gives `announce` to one application window in each of its answers until its page loads again ([SP_DSH_01_04](./desktop-shell.sp.md#SP_DSH_01_04)).
- The page shows the message before the notice of drawing without a GPU, one after the other (`DialogManager.showNotice` with what follows); new texts are in the Ukrainian and Russian locale files only, as those of Phase 4.
- The todo `page-storage-quota` (what the page does when its storage refuses a write) stays a candidate: the step leaves `MOVE_ROOM` free, so the move does not bring the page to that refusal.

**Result (2026-12-30):** `npm run test:core` 124 pass with no compiler warning (16 new tests of `profile/`, the three stores of the NW.js application among them); `npm run test:shell-unit` 32 pass (13 of the start step); `npm run test:shell` in one run, after the last fix of the review, 93 checks pass — 26 of them the scenario `profile`; `MCP_SHELL=core node tests/mcp/e2e.mjs` 77 rows pass before the review fixes and `endpoint dialog` 15 rows after them; under NW.js `endpoint settings dialog` 18 rows; live `start_link`, `agent_echo` pass. Not reached by any check: a real profile of a user; an old store in use by a running NW.js application (the row of SP_DSH_05_04 — a copy torn by a write may read as an older store, and the move is then done without the newest items); a store over 64 MiB; a system without a config home; the `abandoned` message in a window; a reload of the first window between the items and the report; a storage that refuses the mark in a real engine. Seen once while checking: after `npm run buildgwt` and `npm run test:core` the debug build of the core kept the page of the build before (the page did not start; a build after `touch src-tauri/build.rs` held the new one) — the cause is not found, Phase 10 checks the page inside a package.

### Phase 10 — Build variants and packages [DONE]  {#PL_DSH_P10}

**Depends on:** Phases 6, 8, 9
**Implements:** [SP_DSH_02_10](./desktop-shell.sp.md#SP_DSH_02_10); the missing-engine start script of [SP_DSH_02_09](./desktop-shell.sp.md#SP_DSH_02_09)
**Verify:** [SP_DSH_05_02](./desktop-shell.sp.md#SP_DSH_05_02) "the web variant needs no core" (the page tests pass with `cargo` off the path) — plus: `npm run package:core` makes deb, rpm and the archive from the existing `target/site/` without a GWT compile; a failed step ends the command non-zero; the archive starts from another folder; the three sizes are recorded here

| Entity | Module | Purpose |
|--------|--------|---------|
| Build steps | `scripts/dev_n_build.js`, `package.json` | `build:core` (page, then packages), `package:core` (packages only; builds the page when `target/site/` is absent), `build:core:debug` (the debug program the test layers run, with the check of the page), the entries 9–11 of the menu and two lines of `npm run check`; the check that the built program holds the page of `target/site/` |
| Bundle | `src-tauri/tauri.conf.json`, `src-tauri/icons/` | the targets deb and rpm, the description, the licence of the repository, the engine dependency with its floor for the deb, square icons of 32, 64, 128 and 256 made from `war/icon.png` (the first is the window's icon; `icon.png` of 210×211 is removed: the packages file an icon by its size) |
| Archive | `scripts/core/start.sh` (new), `scripts/dev_n_build.js` | the engine check before the program starts, with the message of [SP_DSH_02_09](./desktop-shell.sp.md#SP_DSH_02_09); the folder of the archive with the program in `bin/`, the menu entry and the icon |
| Tests | `tests/shell/start-script.test.mjs` (new), `src-tauri/src/engine.rs` | the start script in a folder laid out as the archive, with stand-ins for the program, the loader's tool and the message tool (`npm run test:shell-unit`); one test of the core holds the floor and the package names of the three places together |
| Documents | `CLAUDE.md`, `README.md`, [SP_PLT_02_07](./platform-bridge.sp.md#SP_PLT_02_07) | the third variant in the build tables (docs sync) |

Notes:
- The packaging tool writes an rpm dependency by name only (`Dependency::any` of its rpm writer): a text with a version would be the name of a capability no system provides. The rpm therefore carries the requirement the tool finds by itself — the engine's library — and the floor is held by the core's check at the start.
- Names the packaging tool chooses and no setting changes: the package name `circuit-js1-desktop-mod` (from the product name), the maintainer `circuitjs1` (from the identifier, with no author named in the manifests), the menu entry `CircuitJS1 Desktop Mod.desktop`. The files in `out/linux-x64-core/` are copied under the program's name. With the identifier and the name of the program these are the developer's to settle before a release.
- Both system packages hold `usr/lib/CircuitJS1 Desktop Mod/gstreamer-1.0/libgsttauriasset.so`, which the packaging tool adds for media files of the page; the archive does not carry it. Whether a sound of the page needs it is seen in the acceptance (A5).
- The todo `stale-embedded-page`: not reproduced. Tried with the debug build: a new page, an added, a removed and a changed file, each with `npm run test:core` between the page build and `tauri build` — the program held the page every time. `cargo test` by itself leaves the program without the new page until the next build, which then only links. The compiled script keeps its name when the sources are unchanged, so the name tells builds of the Java code apart, not a change of a static file. The build command now checks the name and builds once more on a miss, which is what the one observed case needed.
- The first release build took 8 min 12 s (the dependencies), a later one 1 min 02 s; the packages and the archive come in 66 s after a change of the core's own code.

**Result (2026-12-30):** `npm run package:core` made the three files from the existing `target/site/` with no GWT compile: the deb 6.07 MiB, the rpm 6.07 MiB, the archive 5.84 MiB (the NW.js package: 211 MB as an archive). The deb declares `libwebkit2gtk-4.1-0 (>= 2.54)`; the rpm requires `libwebkit2gtk-4.1.so.0()(64bit)`. The archive unpacked into another folder, with a space in its path: the release program passed the scenarios `engine`, `window`, `files` and `starts` of the shell layer, 43 checks, and its start script, run from the folder `/` on a virtual display, started the program. The web variant with stand-ins of `cargo` and `rustc` first on the path that fail and record a call: `npm run buildgwt` succeeded, the live scenarios `start_link` and `agent_echo` passed, no stand-in was called. A stand-in of the build tool that fails: the command ended with code 1, no later step ran, the files of the run before stayed. `npm run test:core` 125 pass; `npm run test:shell-unit` 40 pass (8 of the start script); the whole shell layer on the debug build, one run after the docs sync: 93 checks pass. Not reached: an installation of the deb or the rpm on a system of its kind (this machine has neither package tool); a system without the engine; the message in a real message tool; the menu entry of the archive pressed in a desktop; the second build of the page check (no build missed the page); a system without `ldd`.

For the acceptance, from the review: the menu entries of the packages and of the archive carry no link type and take no argument, and the handler of the links is written by the program when the user switches it on ([SP_DSH_02_05](./desktop-shell.sp.md#SP_DSH_02_05)) — a link pressed before that finds no program (A4). A user of the archive sees the entries without the icon until the icon is installed (todo `archive-icon`).

### Phase 11 — The acceptance [DONE]  {#PL_DSH_P11}

**Depends on:** Phase 10
**Implements:** [C_DSH_03_08](./desktop-shell.concept.md#C_DSH_03_08)
**Verify:** [SP_DSH_05_03](./desktop-shell.sp.md#SP_DSH_05_03) A1–A8 on the packaged core variant; [SP_DSH_05_04](./desktop-shell.sp.md#SP_DSH_05_04) a fractional display scale

| # | Result | Date |
|---|--------|------|
| A1 Speed | open — the developer's desktop: the probe needs the real display with its GPU | — |
| A2 Files | the shell-layer part passes on the packaged program: Open, Save and Save As with scripted answers, a cancelled Save, a missing file, a log file in the log directory (scenario `files`, 13 checks); the question before a file changed outside is overwritten is a row of the A3 suite (Save by an agent, [SP_FBR_05_01](./browser-file-bridge.sp.md#SP_FBR_05_01)) and passes there. Open — by hand: once through the native dialogs | 2026-12-30 |
| A3 MCP | **pass** — against the packaged program 77 rows pass, 0 fail, 12 skipped (8 not selected — 3 of them bridge rows: the slow CLI row and two of Claude Code over stdio; 3 manual; 1 covered by the live suite), the other bridge rows included; against NW.js (the SDK flavour, which the suite needs) the same day the same 77, 0, 12. The rows of the two runs differ in what [SP_DSH_02_11](./desktop-shell.sp.md#SP_DSH_02_11) lists — the titles of the staging-name, Copy and hidden-window rows with their check counts, and the runtime note — and in measured notes: timings, and the size of one `circuit_get` text (59362 against 59341 characters: the `end` point of 35 `Text` elements, a text's width as each engine measures it — a difference [SP_DSH_02_11](./desktop-shell.sp.md#SP_DSH_02_11) does not list: the developer accepts it with the list or it goes into that section) | 2026-12-30 |
| A4 Windows and starts | the shell-layer part passes on the packaged program: a second window, a second start with a link, with a file and with a too-long link (one message), the prompt at a close with unsaved changes, the native question, a help window by a link (scenarios `window`, `starts`, `close`, `question`). Open — by hand on the developer's desktop: the size that comes back after the program ends and starts; a link pressed in the desktop while the handler is switched on | 2026-12-30 |
| A5 By hand | open — the developer: an external link, printing, copy and paste between two windows, Copy in the MCP info dialog, sound | — |
| A6 Old profile | **pass with a limit** — for a profile the packaged NW.js application of `out/linux-x64/` wrote by itself (four open circuits, two keys, a log-only store): the first start of the packaged program moved both keys, each equal to what an independent reader found in the old store (`differs` empty in the result); the four circuits are open with the same titles and text; the 215 files of the old profile have the same digests after two starts of the new program; the NW.js application then opened its four circuits again (11 checks). Not in that profile: a setting changed by hand and a stored model — the NW.js package has no debugging port, and its MCP tools change neither | 2026-12-30 |
| A7 Offline and size | **pass** — in a namespace with loopback only and no route the packaged program loads its page, simulates, opens windows, files and start arguments (43 checks of the shell layer). Sizes: deb 6.07 MiB, rpm 6.07 MiB, plain archive 5.84 MiB (the NW.js package: 211 MB as an archive) | 2026-12-30 |
| A8 Hidden window | the shell-layer part passes on the packaged program: with the window unmapped, so that the engine knows it is hidden, three agent runs took 125, 125 and 123 ms against 220, 200 and 164 ms shown — the ratio of the medians is 0.63, the bound 1.5; timer ticks 101 and 101. Open — by hand on the developer's desktop: minimised, covered, another workspace | 2026-12-30 |

Notes:
- A1, A5 and the native dialogs of A2 need the real display and the developer's eyes and ears; the others run through the shell layer, except two steps done by hand on the developer's desktop: the size that comes back (A4) and the other workspace (A8) — a virtual display has no window manager that keeps either.
- A circuit of A1 below the bound is written into the table with its measurements; the developer decides on it with the list.
- A6 uses a scratch copy of a profile written by the packaged NW.js application, never the developer's own.
- The phase ends with the developer's decision on the list; Phase 12 does not start without it ([C_DSH_DEC_02](./desktop-shell.concept.md#C_DSH_DEC_02)).
- 2026-12-30, the part run without the developer: every run used the program unpacked from the archive of `out/linux-x64-core/` — the same bytes as the release build — on a virtual display; the commands, the script of A6 and the rows of each run are kept in `.dev_flow/cache/shell-acceptance/`. The scenario `program` of the shell layer is not part of it: a release program does not read the engine-version variable that scenario needs.
- 2026-12-30, the developer's decision: the list is accepted as it stands, and Phase 12 starts ([C_DSH_DEC_02](./desktop-shell.concept.md#C_DSH_DEC_02)). The rows and steps marked open — A1, A5, the steps by hand of A2, A4 and A8, the fractional display scale, A6 with a user's own profile — were not run before the decision and stay the developer's to run on the desktop; the difference in a text's width of A3 is accepted with the list and is written into [SP_DSH_02_11](./desktop-shell.sp.md#SP_DSH_02_11).
- Still open besides the rows marked so: the fractional display scale of [SP_DSH_05_04](./desktop-shell.sp.md#SP_DSH_05_04) (a real display), and A6 with a profile that holds settings and models of a user — a scratch copy of a real profile on the developer's word.

### Phase 12 — The removal of NW.js [DONE]  {#PL_DSH_P12}

**Depends on:** Phase 11 and the developer's go
**Implements:** [C_DSH_03_08](./desktop-shell.concept.md#C_DSH_03_08) (removed in one step), [SP_DSH_06_01](./desktop-shell.sp.md#SP_DSH_06_01)
**Verify:** phase-local — no `nw` in `package.json`, in `war/` and in the Java sources; `npm run build:core`, `npm run test:live`, `npm run test:shell` and `npm run test:mcp` pass; the documents below name one desktop runtime

| From | To |
|------|----|
| provider `nwjs` in `war/js/shell.js` | removed |
| `mcp/server/src/`, `mcp/server/build.js`, `war/scripts/mcp-server.js`, its `<script>` in `war/circuitjs.html` | removed, with `mcp/server/tools/dump-catalogue.js`; `src-tauri/catalogue/*.json` and `mcp/server/agent-format.md` become the sources; `mcp/skill/tools/check-consistency.mjs` needed no change (it reads a running instance and the documents, never the server's sources) |
| `nw`, `nw-builder`, `esbuild`, `zod` in `package.json`; the NW.js steps of `scripts/dev_n_build.js`; `war/scripts/open-link.sh`; the NW.js launcher of `tests/mcp/e2e.mjs` | removed, each after a search shows no other user; `zod` stays, the search found one: `tests/mcp/e2e.mjs` checks the tool schemas with it |
| the runtime sections of SP_MCP, SP_PLT, SP_FBR, SP_LOG; C_PLT §3.3–3.5; C_MCP §3.1–3.3 with its DEC_03; the application example of SP_MCB; `docs/JS_API.md` | rewritten to refer to SP_DSH |
| `war/package.json` | kept as the manifest of the web variant with the name and the version; its NW.js fields removed |
| `mcp/server/test/`, the scripts `build:mcp` and `test:mcp-unit` | removed with the server they test |
| `CLAUDE.md`, `README.md`, RULE_TEST_007, the skills `gwt/desktop-shell` and `automation/agent-mcp-surface` | name Tauri as the desktop runtime |

- Removed beyond the table, each found by the search for users of NW.js: `scripts/devmode/`, `scripts/run_dev_app.sh`, `scripts/run_release_debug.sh`; the mode `NW=1` of `tests/live/harness.mjs` with the checks only it ran (the handler entry and a first start with a link are the scenarios `links` and `starts` of the shell layer; the check of the About page in its frame — the version and the engine from AppInfo, an external link through the shell — went with the mode and is seen by hand, acceptance A5); `tests/shell/shell-nwjs.test.mjs`; `stopMcpServer` of `AgentJsBridge`, `CirSim` and File → Exit (the core ends the endpoint, [SP_DSH_04_03](./desktop-shell.sp.md#SP_DSH_04_03)); the `File.path` reading of `LoadFile`; two checks of the end-to-end suite that only NW.js could answer (the clipboard's text after Copy — acceptance A5 — and a refused rename left in place).
- The npm scripts: `start`, `build` and `package` are the shell's (`start:core`, `build:core`, `package:core` stay as second names); `full` deletes `target/` and builds the shell's packages; `devmode` runs `mvn gwt:devmode` for a browser.
- The specification names two providers in every section, not only in the three this phase's table reaches ([SP_DSH_01_01](./desktop-shell.sp.md#SP_DSH_01_01)); the difference in a text's width accepted with the list is in [SP_DSH_02_11](./desktop-shell.sp.md#SP_DSH_02_11).
- Left as they are: the fixtures of the old profile's store and the script that makes them (it takes the NW.js program from outside the repository, `NW_BIN` and `NW_SITE`); the build outputs `out/linux-x64/` and `out/nwjs_cache/` on the developer's disk, which the build no longer writes; the records of done phases, spikes and tasks.
- Found by the phase and filed: hooks of runtimes before NW.js still in the page — todo `TD_20261230_150100_dead-runtime-hooks`. Not settled by this phase: whether the remote-debug harness works in a window of the shell (`docs/remote_dbg.md` says it has not been run there); whether the settings of the MCP dialog reach a window opened after Save without a restart of the program ([SP_MCP_01_01](./mcp-server.sp.md#SP_MCP_01_01) says the next start).

**Result (2026-12-30):** no `nw` in `package.json`, in `war/` and in the Java sources. One build of the page and one debug build of the shell; `npm run test:core` 125 pass; `npm run test:shell-unit` 29 pass; `npm run test:shell` 93 pass, 0 fail; `npm run test:mcp` 77 pass, 0 fail, 12 skipped (8 not selected, 3 by hand, 1 covered by the live suite); `npm run package` (with the `npm run buildgwt` before it, the two steps of `npm run build:core`) made the three files: deb 5.82 MiB, rpm 5.83 MiB, archive 5.60 MiB. `npm run test:live`: 98 results, 90 pass; the 8 that fail — `symbol_look`, `mosfet_dynamics`, `agent_axis`, `agent_models_logic`, `model_tiers`, and the corpus comparisons `json_roundtrip`, `synthetic_all_types`, `text_fidelity` — fail the same way with the harness of the commit before this phase on the same page, so they are not of this phase; a first whole run, made while three other jobs used the machine, failed four more (`model_manager`, `agent_history`, `user_run`, `history_marks`), which pass on an idle machine. Three defects of the suite were met and fixed on the way: the rename of the handle's variable had damaged seven circuit texts of `tests/mcp/e2e.mjs` (six rows failed until they were restored); the row of the dialog's counter read the dialog 200 ms after the calls while the dialog asks for the status once a second; the busy row's run had a budget of 1.5 s that its own calls could outlast — the last two fail the same way in the suite of the commit before. Not run: the packaged program (the suites ran the debug build), a start on the developer's desktop.

## Backlog

Items deferred from the current implementation cycle (each with a return trigger):
- Windows and macOS builds — return when: the acceptance of Phase 11 passed and the developer asks for them; they are built on those systems, and the pace of a hidden window is measured for each engine.
- An AppImage beside deb, rpm and the archive — return when: a user of a distribution without both package formats reports that the archive does not serve.
- Functions of the page moved into the core ([C_DSH_03_04](./desktop-shell.concept.md#C_DSH_03_04)) — return when: a measurement names a function the page is too slow for.
- A lower engine floor — return when: a user of an older distribution reports the refusal; then the engine layer and A1 run on that version ([SP_DSH_DEC_04](./desktop-shell.sp.md#SP_DSH_DEC_04)).
- Clients of the local network — todo `TD_20261229_100700_network-clients`; mobile builds — todo `TD_20261229_094600_mobile-builds`; both return at the acceptance or on the developer's request.
- The stateless protocol revision `2026-07-28` — the backlog item of [PL_MCP](./mcp-server.plan.md), now for the core's protocol layer — return when: an agent host the bridge serves stops speaking the initialize-based revisions.
- Native texts of the core in the user's language — return when: a user asks for it; until then they are English ([SP_DSH_02_01](./desktop-shell.sp.md#SP_DSH_02_01)).
- Dialogs of the page in place of the browser's `alert` and `confirm` (39 and 7 uses) — return when: Windows and macOS builds start; whether those engines show a page's `alert` and `confirm` in the shell's window is not known.
- Tauri 3 — return when: a stable release exists.

## Design Decisions  {#PL_DSH_DEC}

### DEC_01 — What serves the MCP protocol in the core?  {#PL_DSH_DEC_01}

> **Status:** resolved (agent)
> **Date:** 2026-12-29
> **Decision owner:** agent (PlanAuthor)
> **Level:** plan

**Question:** The present server uses the JavaScript SDK for message dispatch and its own HTTP handling. Does the core use the Rust SDK (`rmcp`) or its own dispatch?

**Options considered:**
| Option | Consequence |
|--------|-------------|
| A — own JSON-RPC dispatch on the HTTP library | Every status, header and text of [SP_MCP_02_01](./mcp-server.sp.md#SP_MCP_02_01) is code of this plan; the served surface is seven methods; a later protocol revision is written by hand |
| B — `rmcp` with sessions off and plain JSON answers | The SDK follows the protocol's revisions; its transport decides statuses, headers and error texts, and each difference from the specified endpoint needs a wrapper or a change of SP_MCP that agent hosts see |

**Decision:** A.
**Rationale:** The endpoint is a single-answer POST without sessions and streams, about 450 lines in the present server, and the end-to-end suite compares statuses and texts. The specification promises agents the same behaviour from both servers; with A that promise is held by code the plan owns. The protocol layer is one module, so B stays possible behind it.
**Rejected because:** B — equality with the specified endpoint would be reached by working against the SDK's transport, and its gain, new revisions for free, serves a backlog item.

### DEC_02 — How does the tool catalogue reach the core?  {#PL_DSH_DEC_02}

> **Status:** resolved (agent)
> **Date:** 2026-12-29
> **Decision owner:** agent (PlanAuthor)
> **Level:** plan

**Question:** Until the acceptance two servers serve one catalogue of 15 tools with their schemas and descriptions. Where is its one source?

**Options considered:**
| Option | Consequence |
|--------|-------------|
| A — descriptors and schemas are dumped from the present catalogue into JSON files the core builds in; a test fails when the files are stale | One source at every moment: the JavaScript catalogue until Phase 12, the JSON files after it; the tool logic is still written twice until then |
| B — the catalogue is written again in Rust by hand | Two sources for half the project's life; a description changed in one place is found only by a comparison test |

**Decision:** A.
**Rationale:** The descriptions and schemas are data, and the agent skill is checked against them; a generated copy cannot drift without a failing test.
**Rejected because:** B — it invites the drift the comparison would then have to catch.

### DEC_03 — What shows the core's native dialogs?  {#PL_DSH_DEC_03}

> **Status:** resolved (agent)
> **Date:** 2026-12-29
> **Decision owner:** agent (Implementer)
> **Level:** plan

**Question:** The plan named `tauri-plugin-dialog` for the engine message, the close question and the file dialogs. In Phase 4 the plugin's start script, which it adds to every page, replaced `window.alert` and `window.confirm`: an alert of the page showed nothing (the page has no dialog permission), and `confirm` returned a promise, which the page's code — written for an answer at once — took for a yes. The page has 39 uses of `alert` and 7 of `confirm`, one of them the question before a file changed outside is overwritten.

**Options considered:**
| Option | Consequence |
|--------|-------------|
| A — the dialog library `rfd` directly, the one the plugin is built on | No start script; the page's `alert` and `confirm` stay the engine's; a few lines of our own to show a dialog on the main thread |
| B — the plugin, with a dialog permission for the page | `alert` works; `confirm` still answers later, so every use in the page has to be rewritten first |
| C — the plugin, and a start script of ours that puts the engine's functions back | Depends on the order of two start scripts and on what the plugin replaces in a later version |

**Decision:** A.
**Rationale:** With the plugin removed, the engine showed the page's alert inside the window and the automation interface read and answered it; the engine message and the close question work through `rfd` in the window checks of Phase 4. `rfd` was already in the dependency lock through the plugin.
**Rejected because:** B — a change of 46 places of the page for a dependency's side effect; C — fragile.


### DEC_04 — What drives the page in the shell and engine layers?  {#PL_DSH_DEC_04}

> **Status:** resolved (agent)
> **Date:** 2026-12-29
> **Decision owner:** agent (Implementer)
> **Level:** plan

**Question:** The plan named `tauri-driver` over the installed `WebKitWebDriver`, and asked that Phase 5 decide first whether `tauri-driver` adds anything over the engine's server driven directly.

**Options considered:**
| Option | Consequence |
|--------|-------------|
| A — `WebKitWebDriver` directly | Nothing to install beyond the engine's package; the capability names the program (`webkitgtk:browserOptions`); the launcher starts the server under the session bus of the start |
| B — `tauri-driver` in front of it | One more tool to build with `cargo install` on every machine that runs the layer; on Linux it starts `WebKitWebDriver` and passes the requests on, translating one capability |

**Decision:** A.
**Rationale:** The window checks of Phase 4 and the seven scenarios of Phase 5 run this way. On Windows `tauri-driver` wraps another server; the choice is made again when a Windows build starts (backlog).
**Rejected because:** B adds a build step and a process and gives nothing the layer uses on Linux.


### DEC_05 — What opens an address in the user's default program?  {#PL_DSH_DEC_05}

**Status:** resolved (agent) · **Owner:** agent (Implementer) · **Level:** plan

**Question:** `links.openExternal` hands an address to the user's default program. The plan named `tauri-plugin-opener`, on the condition that its start script leaves the page's links alone.

**Decision:** A — the core starts the system's own tool for it (`xdg-open` on Linux) with the address as its one argument, and does not wait for it.

**Rationale:** on Linux the plugin does the same through a library; without it no start script of a plugin runs in the pages — the dialog plugin showed what such a script can change ([DEC_03](#PL_DSH_DEC_03)) — and the core has one dependency fewer. The address is checked before ([SP_DSH_03_04](./desktop-shell.sp.md#SP_DSH_03_04)) and never passes through a command line. A test stands in for the tool by a script on the search path.

**Rejected:** B — `tauri-plugin-opener` with its link handling switched off: a start script in every page for one call of the core; it returns with the Windows and macOS builds, where the system's tool differs, if a direct call there proves worse.

### DEC_06 — Which HTTP library carries the endpoint?  {#PL_DSH_DEC_06}

**Status:** resolved (agent) · **Owner:** agent (Implementer) · **Level:** plan

**Question:** the plan named `axum` 0.8, the library the prototype served with. The endpoint has one path, and [SP_MCP_02_01](./mcp-server.sp.md#SP_MCP_02_01) bounds the time the headers of a request may take.

**Decision:** A — `hyper` 1 with `tokio` directly: one connection loop per listener, the header limit as a setting of the connection, the body limit and the stop of a window in the loop itself.

**Rationale:** `axum::serve` has no setting for the header time, so the limit would need `hyper` under it anyway; one path needs no router; `hyper`, `hyper-util`, `http-body-util` and `tokio` are already in the lock through the shell, so the core gains no new crate. The answer to a request that is pending when its window closes — 503 with the request's id — is written in the same loop that sees the stop.

**Rejected:** B — `axum` 0.8 as planned: a router and an extractor layer for one path, and its own serve loop replaced to get the header limit.

## Changelog

| Date | Change |
|------|--------|
| 2026-12-29 | Initial version |
| 2026-12-29 | Design review, round 1: the test handle and the split of the MCP suite by shell (Phases 5, 7); the close prompt, help windows and the remembered window size (Phase 4); the link limit measured in Phase 4; wider docs sync (Phases 2, 9, 12) |
| 2026-12-29 | Design review, round 2: the handle is complete and the launcher also runs as the application wrapper of the bridge scenarios (Phase 5); the scripted answers start in Phase 4; the page writes the endpoint's log lines, the suite's table names everything that differs by shell (Phase 7); verification of the new rows (Phases 4, 6, 9); steps of A4 and A8 by hand (Phase 11) |
| 2026-12-29 | Design review, round 3: the handle gives a path to a file dialog and tells that one was asked; a launch takes a prepared home and may skip the wait for the endpoint; the launcher starts the program on a session bus of its own (Phase 5); the record of answered dialogs (Phases 4, 6); the page writes the endpoint's log lines from the status (Phase 7); the runtime line of the About page (Phase 3) |
| 2026-12-29 | Design review, round 4: the registry removes the unfinished record files too (Phase 7); the launcher keeps the address of its session bus and the NW.js scenarios stop reading the page's file inputs (Phase 5); the no-bus behaviour of the plugin is checked in Phase 4 |
| 2026-12-29 | Phase 1 done: the pace of a hidden window, the start script and the bound of the new store measured; the engine's timer slowing is switched off per window (Technology Decisions, Phase 4); the start step reports by itself and writes the shortest values first (Phase 9) |
| 2026-12-29 | Review of Phase 1: Phase 4 implements and verifies the hidden-window switch and its absence; Phase 5 verifies the hidden-window row by medians; Phase 9 keeps `MOVE_ROOM` free and reports `leftOut`; the results table states the times and the byte rule as measured |
| 2026-12-29 | Phase 2 done: the seam script, `ShellBridge`, `PathNames`; `PathFileAdapter` removed; the file contracts of the Agent API asynchronous; Verify wording about `nw.require('fs')` narrowed to the file and log code |
| 2026-12-29 | Phase 3 done: window, link and handler operations and the event `open` under `nwjs`; `DesktopOpen` over open requests; `LinkHandler` removed; static pages through `war/js/shell-page.js`; unit tests of the provider (`npm run test:shell-unit`). |
| 2026-12-29 | Review of Phase 3: the Callers row of Phase 3 says `LinkHandler` is removed |
| 2026-12-29 | Review of Phase 3, round 2: Phase 4 carries the test of the events the seam keeps |
| 2026-12-29 | Phase 4 done: the crate `src-tauri/`, the provider `core`, the close prompt and the software-drawing notice; DEC_03 — native dialogs through `rfd`, not the dialog plugin; the software renderer is found by the core; results of the window checks; notes for Phases 5 and 6; backlog item for the page's `alert` and `confirm` |
| 2026-12-29 | Review of Phase 4: the wording of the link-limit result (the core takes a link over the limit out) |
| 2026-12-29 | Phase 5 done: `tests/shell/` (WebDriver client, handle, launcher of the core, seven scenarios, `npm run test:shell`); the MCP suite under NW.js asks the handle only; DEC_04 — the layer drives `WebKitWebDriver` directly; the wrapper mode of the launcher and the suite's run against the core move to Phase 7 |
| 2026-12-29 | Review of Phase 5: the client's `ev` takes a script and a time, an alert that cannot be asked about is an error, weak and time-bound checks of the shell layer made exact, a test start has a runtime directory of its own; the Result names one run of all seven scenarios |
| 2026-12-29 | Phase 6 done: the core serves the file, log and link operations (`shell/files.rs`, `log.rs`, `links.rs`, the two file dialogs, the `busy` state); Open File of the page asks `files.chooseOpen`; DEC_05 — an address is opened with the system's tool, no opener plugin; scenarios `files` and `links` of the shell layer | Claude |
| 2026-12-29 | Review of Phase 6: the stale row of `tauri-plugin-opener` removed from the technology table; the Log row says what `shell/log.rs` holds; `Implements:` of Phase 6 completed; the Result names the run after the fixes and what the fixes left untested | Claude |
| 2026-12-30 | Phase 7 done: the endpoint, the registry and the relay in the core (`src-tauri/src/mcp/`), one tool; the page asks for its endpoint through the seam and answers relayed calls; the suite takes its shell from `MCP_SHELL`; DEC_06 — `hyper` directly, not `axum`; the wrapper mode of the launcher, the one-shell expectations and the 15-tool row move to Phase 8 |
| 2026-12-30 | Review of Phase 7: the Result names the runs after the fixes |
| 2026-12-30 | Phase 8 done: the 15 tools, the shaping, the resources and the file rule of agents in the core, held against cases recorded from the JavaScript server; the MCP suite, the bridge scenarios included, runs against either shell |
| 2026-12-30 | Review of Phase 8: the dump runs in every build of the page; the Result names the runs after the fixes |
| 2026-12-30 | Phase 9 done: the state file, the reader of the old store with three stores written by the NW.js application, the window start step with its test, the page's message, the scenario `profile` of the shell layer |
| 2026-12-30 | Review of Phase 9: the Result paragraph with what no check reached; the Verify line no longer names the old store in use |
| 2026-12-30 | Review of Phase 9, round 2: the Result names the runs after the last fix |
| 2026-12-30 | Phase 10 done: `package:core` and `build:core`, the bundle settings and icons, the start script of the archive with its test, the build's check of the page; the three sizes recorded; the todo stale-embedded-page closed as not reproduced |
| 2026-12-30 | Review of Phase 10: the three files replace those of the run before only together; `build:core:debug`; the Result names the runs after the fixes and what the acceptance has to look at |
| 2026-12-30 | Phase 11: the acceptance rows the agent runs alone recorded — A3 and A7 pass on the packaged program, A6 passes for a profile without user-set settings and models; the shell-layer parts of A2, A4, A8 pass; A1, A5 and the steps by hand are open for the developer |
| 2026-12-30 | Phase 12 done: NW.js, its provider, the Node MCP server and their build steps removed; the suites run one shell; the documents name one desktop runtime |
