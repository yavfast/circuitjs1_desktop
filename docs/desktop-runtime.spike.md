# Spike: Should NW.js be replaced as the desktop runtime?

> **Status:** concluded
> **Created:** 2026-12-23
> **Updated:** 2026-12-23
> **Author:** main
> **Time-box:** 1 session, ≤15 external sources
> **Scope:** codebase + external; then a trial run of NW.js 0.123.0 without changes to the project
> **Mode:** single
>
> **Target concept:** [C_PLT](./platform-bridge.concept.md) (update, if a change is chosen)
> **Serves:** —
> **Question(s):**
> 1. How tightly is the project bound to NW.js, and what does the present runtime cost?
> 2. What would an updated NW.js, Electron, Tauri and lighter shells give this application?
> 3. Should the project move, and under which conditions?

## Context

The release build runs on `0.64.1-mod1`, a third-party size-optimised build of NW.js. The question is whether another runtime would serve the project better.

## Exploration Log

### Entry 1 — 2026-12-23 — the present state

**What was tried / researched:** the NW.js use in `src/`, `war/`, `mcp/`, `scripts/` and `tests/`; the manifests of the official and the modified NW.js builds; the CISA list of exploited vulnerabilities.

**Findings:**
- **The runtime is old.** `0.64.1-mod1` is Chromium 101.0.4951.67 and Node 18.0.0. The base version dates from 2022-05-15. The [modified build](https://github.com/SEVA77/nw.js_mod) has had one release, 2024-04-18. Its Node has no OpenSSL.
- **Known holes.** The [CISA list](https://www.cisa.gov/known-exploited-vulnerabilities-catalog) of 2026-12-22 has 35 Chromium entries that this spike counted as newer than version 101. Which of them affect this build was not checked.
- **Exposure is limited but real.** The app loads local pages, not web sites. Its window has Node access and no CSP (audit ITEM-15), and users open circuit files made by others.
- **The binding is thin.** The GWT application does not depend on NW.js. The bound places are:

| Place | NW.js use |
|-------|-----------|
| `MenuManager`, `ActionManager` | `nw.Shell.openExternal`, `nw.Window.open` (new window), window close |
| `LogManager`, `PathFileAdapter` | `nw.require('fs')`, `nw.require('path')`; `PathFileAdapter` also accepts a plain Node `require` |
| `war/js/sys.js`, `war/about.html` | manifest title and version, minimum window size |
| 5 HTML pages (help, about, licences) | 34 lines with `nw.Shell` links |
| `mcp/server` | runs inside the page and calls `CircuitJS1Agent` directly; needs Node `http`, `os`, `fs` |
| `scripts/dev_n_build.js`, `tests/mcp/e2e.mjs` | packaging, start, end-to-end tests |

- **A new engine should suit the application.** The live scenarios pass on headless Chromium 158. This covers the page, not the desktop features.

### Entry 2 — 2026-12-23 — the alternatives

**What was tried / researched:** release data of [NW.js](https://nwjs.io/versions.json), [Electron](https://releases.electronjs.org/) and Tauri; archive sizes; the NW.js changelog and commit history; Electron's security guide; Tauri's documentation on webviews and Node sidecars; user reports on canvas speed in WebKitGTK.

**Findings:**

| | NW.js in use | NW.js current | Electron | Tauri 2 |
|---|---|---|---|---|
| Version | 0.64.1-mod1 | 0.123.0 (2026-12-20) | 45.8.2 (2026-12-18) | CLI 2.13.1 (2026-12-12) |
| Chromium | 101 | 160 | 156 | system webview; WebKitGTK on Linux |
| Node | 18.0.0, no OpenSSL | 26.12.1 | 24.24.0 | none; a separate sidecar process |
| Linux x64 archive | 68 MB | 197 MB | 118 MB | not measured; no bundled browser |

- **NW.js is maintained,** by a very small team: 99 of the latest 100 commits of 2026 are by one person. New Chromium versions arrive within days.
- **NW.js platforms.** 0.123.0 has builds for Windows x64, ia32 and arm64, Linux x64 and arm64, macOS x64 and arm64. There is no 32-bit Linux build.
- **NW.js stability.** The changelog since 0.65 records fixes for crashes in `nwsaveas`, menus and mixed-context mode. It shows no removal of an API this project uses.
- **Electron** receives fixes in several major versions at once (43, 44 and 45 on the same day). Its defaults switch off Node in the page, isolate contexts and sandbox the page ([security guide](https://www.electronjs.org/docs/latest/tutorial/security)); that is what ITEM-15 asks for.
- **Electron needs restructuring.** It wants a separate main process, a preload bridge for files, windows and links, and a decision on where the MCP server runs. In the main process the server would reach the simulator only by messages. Node access in the page would avoid that move and give up most of the security gain.
- **Tauri** has no Node, so the MCP server and file access need Rust code or a bundled Node process. On Linux the engine is WebKitGTK, and other projects report slow drawing there ([Betaflight](https://github.com/betaflight/betaflight-configurator/issues/5871), [Tauri #3988](https://github.com/tauri-apps/tauri/issues/3988)); no canvas 2D benchmark was found. This application redraws a canvas on every frame.

**Open questions** (the first two are answered in Entry 3):
- Do user settings and saved sessions survive the change of runtime version?
- Does the MCP server, bundled for Node 18, run on Node 26?
- Does `nw-builder` 4.6.4 package 0.123.0, or is a newer version needed?

---

### Entry 3 — 2026-12-23 — trial of NW.js 0.123.0

**What was tried / researched:** the official SDK build (checksum verified) with the present `target/site`, on Linux x64 under Xvfb, with scratch profiles; the project was not changed.

**Findings:**
- **MCP server:** `tests/mcp/e2e.mjs`, default group: 59 rows pass, none fails, on Node 26.12.1. Skipped: the bridge rows (no dependencies in `mcp/bridge`), and the slow, client and manual rows.
- **Profile:** a stored setting and the open circuit of a 0.64.1 profile were there after a start on 0.123.0; the page origin is the same. The way back, a new profile on the old version, was not tried.
- **Simulation:** `lrc`, `counter` and `alu74181` free-run without a stop or exception; "Run for" covers 100 ms and pauses.
- **Saving:** Save of an opened and changed file left that file unchanged, while the document was marked as saved. The cause is in the application (`CirSim.nodeSave` starts a download), so the runtime does not matter.
- **Speed was not compared.** The old version ran very slowly under Xvfb, which says nothing about a real display.

**Not checked:** a real display with GPU, native dialogs, printing, audio, Windows, macOS, the packaged build.

---

### Entry 4 — 2026-12-23 — the same trial driven by mouse and keyboard

NW.js 0.123.0 under Xvfb with the KDE file dialogs, compared with 0.64.1 where something looked wrong.

- **Works:** the native Save As and Open dialogs, "Run for...", drawing, zoom, picture export, clipboard, the unsaved-changes prompt. Audio plays without an error; it was not listened to.
- **Regression: printing gives an empty page.** 0.64.1 prints the circuit. The application calls `print()` before the picture is loaded; printing after the load shows it on both versions. Fixed the same day in `CirSim.printCanvas` and checked on both versions.
- **Not caused by the version:** panels that open over the menu; the same on 0.64.1.
- **Still not checked:** a GPU, Windows, macOS, the packaged build.

### Entry 5 — 2026-12-23 — after the update

The project moved to 0.123.0 the same day ([PL_PLT Phase 4](./platform-bridge.plan.md)). The packaged Linux application was checked by mouse, keyboard and MCP.

- `nw-builder` had to go to 4.28.1; its Linux launcher file holds absolute paths, so the build script writes that file.
- The present Chromium downloads its own components from Google at start; the application switches this off.
- A profile used by 0.123.0 still opens in 0.64.1.
- The package is 560 MB unpacked and about 211 MB as tar.gz.

## Alternatives Considered

| # | Approach | Pros | Cons | Verdict |
|---|----------|------|------|---------|
| 1 | Keep `0.64.1-mod1` | No work; smallest download | Chromium of 2022, no updates, frozen third-party build | rejected as a lasting state |
| 2 | Update to the current official NW.js | Current Chromium and Node with little change to the application | Archive about 3 times larger; depends on a very small team; Node stays in the page | recommended |
| 3 | Move to Electron | Larger project behind it; secure defaults; smaller than current NW.js; common packaging tools | New main process and bridge; the MCP server, build and end-to-end tests change | fallback, with triggers below |
| 4 | Move to Tauri | No bundled browser | Rust or a Node sidecar for the MCP server; different engine per system; slow canvas reports on Linux | rejected |
| 5 | Neutralinojs, Electrobun and similar | Small | Not examined beyond release dates; a system webview raises the same questions as Tauri | not examined |

## Conclusion

**Verdict:** do not replace NW.js now; update it. The weak point is the version in use, not the NW.js platform, and an update removes most of it for a small part of the cost of a move.

**Triggers for Electron:**
- NW.js has no release for three months, or lags Chromium by more than two major versions;
- the update fails on a defect that the project cannot work around;
- ITEM-15 is taken up as a full isolation of the page, which NW.js page-level Node does not give;
- signed installers or automatic updates become a requirement.

**Key constraints discovered:**
- The MCP server depends on Node inside the page. Any runtime without that needs a new link between the server and the simulator.
- The download grows from 68 MB to about 197 MB before packaging.

**Recommendations for the next step:**
- The trials found one obstacle, printing (Entry 4); it is fixed. Change the version, the download source and `nw-builder` in the build script, and check settings, sessions, saving, printing and audio.
- Do not write an abstraction over the runtime in advance; the bound places are few.

**Artifacts to keep:** —

**Artifacts to discard:** downloaded release lists in the session's scratch directory.
