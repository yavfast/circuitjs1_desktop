# Spike: A lighter desktop shell than NW.js

> **Status:** concluded
> **Created:** 2026-12-24
> **Updated:** 2026-12-24
> **Author:** main
> **Time-box:** 1 session; ≤15 external sources for each of the two researchers; local probes of a few minutes each
> **Scope:** codebase + external + small local probes (sizes, a trial start); no prototype of a shell
> **Mode:** single — the external part is split by subject between two researchers that run in parallel (ready-made shells · a shell of our own); they return their findings and main writes this file
>
> **Target concept:** [C_PLT](./platform-bridge.concept.md) §3.3 "Desktop Runtime" (update, if a change is chosen)
> **Serves:** —
> **Question(s):**
> 1. Which ready-made shells lighter than NW.js can carry this application, and what does each cost?
> 2. What would a shell written for this project look like, and what would it cost to build and to keep?
> 3. How much lighter can the present NW.js package become without a change of shell?

## Context

The earlier spike [desktop-runtime.spike.md](./desktop-runtime.spike.md) (2026-12-23) compared an updated NW.js, Electron and Tauri. It left "Neutralinojs, Electrobun and similar" unexamined and did not consider a shell of our own. The project then moved to the official NW.js 0.123.0, and the Linux package grew from 68 MB to about 211 MB as tar.gz (560 MB unpacked). This spike asks whether a lighter carrier exists or can be built.

"Lighter" is measured by the download size, the size on disk, and the work to build and keep the shell.

**What a shell must give this application** (from Entry 1 of the earlier spike and the [agent-mcp-surface](../.dev_flow/skills/automation/agent-mcp-surface.md) skill):

| # | Need | Where it is used today |
|---|------|------------------------|
| R1 | A Chromium-grade engine: the canvas is redrawn on every frame and the solver is plain JavaScript | the whole page; `tests/live` runs on headless Chromium |
| R2 | Files by path: read, write, native Open and Save As dialogs, a log file | `PathFileAdapter`, `LogManager` (`nw.require('fs')`) |
| R3 | The MCP server: Streamable HTTP on `127.0.0.1:7311…7330`, one per window, with direct calls into the page (`CircuitJS1Agent`) | `mcp/server` bundle loaded by the page; needs Node `http`, `os`, `fs` |
| R4 | Windows: a second window as a separate process, a close prompt for unsaved changes, a minimum size, the title and version | `ActionManager`, `MenuManager`, `war/js/sys.js` |
| R5 | External links in the system browser, printing, clipboard, audio | 5 HTML pages, `CirSim.printCanvas` |
| R6 | Windows x64 / ia32 / arm64, Linux x64 / arm64, macOS x64 / arm64 | the target list of `scripts/dev_n_build.js` |
| R7 | Work with no network; a profile that survives an update | local pages, `localStorage` |
| R8 | An end-to-end test of the real shell | `tests/mcp/e2e.mjs` under Xvfb |

**The ambitious target:** a download under 10 MB that starts like a browser tab and keeps R1–R8, with no browser engine for the project to ship or update. What stands in its way: a bundled Chromium is about 200 MB compressed wherever it comes from, so a package under 10 MB must use an engine that is already on the machine, and then the engine differs from user to user.

## Exploration Log

### Entry 0 — 2026-12-24 — ideas of main, written before any external source was read

Each idea is a hypothesis; its check is named.

| # | Idea | Check that would confirm it |
|---|------|------------------------------|
| I1 | **Trim, do not replace.** Keep NW.js; drop the locale files the application has no translation for, drop unused libraries, compress with xz or zstd | measure the package before and after |
| I2 | **No shell at all** (removes the problem). The application is a web page. A small helper program serves the files, opens them in the user's installed Chromium-family browser as an application window (`--app`), and gives the page the file and MCP services over a local connection | a trial start of `target/site` in `chromium --app`; R2–R4 mapped onto the helper |
| I3 | **A shared runtime** (taken from another domain: the Java runtime, Flatpak runtimes, the Steam runtime). The application package holds only the application; the NW.js runtime is installed once, by a system package or a first-start download, and is shared by every version | the size of the package without the runtime; whether NW.js starts an application from a directory |
| I4 | **Our own host on the system webview** (WebKitGTK, WebView2, WKWebView) with native code for files and MCP | canvas and JavaScript speed of this application in WebKitGTK against Chromium |
| I5 | **Our own host on an engine the system provides as a library** (Qt WebEngine or CEF from the distribution) | whether it exists outside Linux without bundling |
| I6 | **Move the MCP server out of the page.** The page connects out to a helper or to the bridge, which listens on the port. This removes the need for Node in the page and opens I2, I4 and a plain browser build | how `mcp/server` splits into transport and page calls |
| I7 | **An installed web application** with the browser's own file and socket interfaces | which of them exist outside managed devices |

### Entry 1 — 2026-12-24 — ready-made shells (researcher A; 15 external sources)

**Finding:** no ready-made shell gives all three of a download under 10 MB, a Chromium-grade engine on every machine, and Node in the page.

- Shells of a few MB use the system webview (WebKitGTK on Linux) or an installed browser. None of them runs the MCP bundle in the page.
- Shells that bundle Chromium or CEF are 60–150 MB. Against a trimmed NW.js (144 MB as xz) that is at most 2.4 times smaller, not 20 times.
- Every candidate needs idea I6 first: the MCP server leaves the page and reaches it over the shell's own channel.

| Candidate (version, date) | Engine: Windows / Linux / macOS | Minimal download | Files, MCP server, windows | Verdict for this application |
|---|---|---|---|---|
| Electrobun 2.0.9-beta.52 (2026-12-24), MIT | WebView2 / WebKitGTK 4.1 / WKWebView, or a bundled CEF | about 61 MB with CEF; 12 MB on the system webview (1.x documentation) | a Bun main process with Node interfaces and calls in both directions | fits with losses: beta releases only, no Windows ia32, macOS 14+, Linux needs GTK 3 and WebKitGTK installed even with CEF |
| `deno desktop` (Deno 2.9.10, 2026-12-22), MIT | system webview, or a bundled CEF | about 40 MB / about 150 MB | a Deno process with a Node compatibility layer | fits with losses: no `.deb`/`.rpm`/MSI, the CEF variant is heavier than Electron |
| Tauri 3 alpha.7 with `tauri-runtime-cef` (2026-12-13) | bundled CEF | "hundreds of MB larger" than the webview variant | Rust backend, no Node | does not fit now: alpha, Windows renderers run without a sandbox |
| Tauri 2, Pake | system webview | 2–10 MB | Rust backend; Pake has none | does not fit: the objections of the earlier spike stand |
| Neutralinojs 6.11.0 (2026-11-30), MIT | `window` mode: system webview; `chrome` mode: installed Chrome, Chromium or Edge | a few MB¹ | native file and dialog interface; no Node; the MCP server as a separate process¹ | fits with a loss: the MCP server needs its own runtime or a rewrite; `chrome` mode shows an error when no Chromium-family browser is installed |
| Wails 3.2.0 (2026-12-23), MIT | system webview | about 10 MB¹ | Go backend; the MCP server rewritten in Go | fits with losses: R1 on Linux unproven |
| WebUI 2.5.0-beta.3 (2025-03-07), MIT | any installed browser | library under 1 MB¹ | backend in C, Go, Deno or Bun | does not fit: no release in 12 months |
| Electron, trimmed | bundled Chromium | 118 MB zip; installers 103–127 MB | as in the earlier spike | fits; about 0.6 of the NW.js size at the restructuring cost already known |
| Installed web application, Isolated Web App | the user's Chrome or Edge | 0 | file handles instead of paths; no listening socket | does not fit alone (see below) |

¹ From the researcher's memory, not re-checked against a source today.

Dropped: Gluon (archived 2023-11), Verso (archived 2025-10), Lorca (no push since 2024-08), Ultralight and Sciter (own engines, proprietary), Photino (last release 2025-01).

**Evidence** (the first four re-read by main):

- A page cannot listen on a TCP port outside an Isolated Web App, and those exist only on ChromeOS in an enterprise-only mode: "Direct Sockets are only available on Isolated Web Apps which are only available on ChromeOS" ([blink-dev, 2026-06-12](https://www.mail-archive.com/blink-dev@chromium.org/msg16753.html)). This closes idea I7.
- Neutralinojs has a ready "installed Chromium as the window" mode — idea I2 as a product ([modes](https://neutralino.js.org/docs/configuration/modes/)).
- `deno desktop` exists since Deno 2.9.0; a shared CEF runtime that "would drop binary sizes to a few MB per app" is on its roadmap, not shipped ([comparison](https://docs.deno.com/runtime/desktop/comparison/)).
- Locale files and `.pak.info` files are the removals called safe for NW.js: "These files are not needed and can be safely removed" ([nwjs-installer](https://github.com/Kruithne/nwjs-installer)). `nw-builder` has no option for either.
- Tauri's bundled-Chromium runtime is alpha; the first build downloads about 1 GB of CEF per platform ([Tauri 3 CEF](https://v3.tauri.app/develop/cef/)).
- Electrobun with a bundled CEF still depends on WebKitGTK 4.1 and GTK 3 on Linux ([compatibility](https://docs.electrobun.dev/electrobun/guides/compatability/)).
- WebKitGTK 2.54 (2026-09-16) draws only through Skia on the GPU; no comparison against Chromium was found ([highlights](https://webkitgtk.org/2026/09/16/webkitgtk-2.54-highlights.html)).
- NW.js has two official flavours, `normal` and `sdk`; no smaller one exists.

**Not confirmed:** one search summary claimed that Deno was acquired and deprecated in October 2026; nothing else supported it.

**Follow-up:** whether the MCP bundle runs under Bun; the real size of an Electrobun 2.0 package with CEF.

### Entry 2 — 2026-12-24 — local probes: trial starts (main)

Each start ran the real program on a virtual display (Xvfb) for 25 seconds; the window list and a screenshot were taken.

**A trimmed copy of the Linux package** (hard-link copy of `out/linux-x64`, removed afterwards):

| Variant | What was removed | Result |
|---|---|---|
| 18 languages | 39 Chromium languages and every `.pak.info` | starts; the page is drawn; title in Ukrainian (system language) |
| English only | every locale file but `en-US.pak` | starts, but the application comes up **in English**: its language follows the engine's, and the engine falls back to English when its own locale file is missing |
| No extras | the `swiftshader/` directory and `nw_200_percent.pak` (plus locales down to English and Ukrainian) | starts; the canvas is drawn. Checked on this machine only, with no GPU in the virtual display |
| No crash handler | `chrome_crashpad_handler` | **does not start**: `FATAL … crashpad_linux.cc: Check failed: client.StartHandler` |

**Finding:** the Chromium locale file of every language the application is translated to must stay; the crash handler must stay.

**The built page in an installed browser** (idea I2): `target/site` served by a plain static server on a loopback port and opened with `chromium --app=http://127.0.0.1:<port>/circuitjs.html --user-data-dir=<dir>` (Chromium 158).

- The window holds the page alone: no tab strip, no address bar. Its title is the page title.
- The page loads with 20 requests and one miss (`favicon.ico`); the circuit, menus and sliders are drawn.
- Not exercised: file dialogs, a second window, printing, the close prompt.

**Finding:** the application already runs unchanged as an application window of an installed Chromium; what it lacks there is exactly R2 (files by path) and R3 (the MCP server).

### Entry 3 — 2026-12-24 — a shell written for this project (researcher B; desk research and short probes, no prototype)

**Finding:** a shell of our own is feasible in one form only — design D1, a small helper program plus the user's installed Chromium-family browser as an application window. It reaches the ambitious target on paper: about 3 MB of application plus a helper of a few MB.

| Design | Download | What is lost of R1–R8 | To build | To keep | Main risk | Verdict |
|---|---|---|---|---|---|---|
| D1 — helper + installed Chromium (`--app`) | application 3.2 MB (measured) + helper: a few MB in Go or Rust (not measured), or 29 MB (xz) as a Bun executable (measured, Linux x64) | R1 kept, but the engine version differs per user. R6: a browser must be present. R7: a fixed port for the page and a one-time move of the settings | hundreds of lines of helper; hundreds changed in `PathFileAdapter`, `LogManager`, `ActionManager`, `sys.js`, `mcp/server` (`http.js`, `index.js`); 34 link lines in the help pages | the helper rarely; the `--app` behaviour at each Chrome major | `--app` has no promise behind it; a machine with no Chromium-family browser | worth a prototype |
| D3 — own host on the system webview | under 5 MB (not measured) | R1 lost on Linux (WebKitGTK) and macOS; dialogs, several windows, printing and the close prompt all written by hand | thousands of lines of C++ or Rust over three OS interfaces | three engines | slow canvas with a silent fall back to software drawing on Linux | only as the Windows leg of D1 (WebView2 is Chromium) |
| D4 — own engine build | minimal CEF 132–173 MB; the trimmed NW.js of a third party was 68 MB | none | build infrastructure; the switch set does not carry over to a new Chromium | a build of 4–21 hours per target, 7 targets, every Chromium major | one developer, a 4-core machine | not worth it |
| D5 — shared runtime | application 3.2 MB; the runtime 198 MB once | R7: the first start needs the network unless a full package is offered too | a launcher with a downloader, 100–300 lines per OS | follow NW.js versions | offline first start | as an update channel only: it does not shrink the first download |

**Helper language (D2).** A Go or Rust helper is a few MB but cannot run the MCP bundle, so it only passes bytes between the port and the page. A JavaScript runtime runs the bundle as it is but weighs much more: Bun 62–161 MB depending on the version, Deno 68–105 MB, a Node single executable 120–150 MB.

**Evidence:**

- The application alone is 3.2 MB as tar.gz (2.3 MB as xz). Everything else in the package is NW.js.
- The MCP bundle runs outside a page. Under Node 26.13.1 and Bun 1.4.4, with a shim of three globals (`window`, `require`, `nw.App.manifest.version`), `initialize` returned 200 and `tools/list` returned 15 tools. The only gate is `isDesktopRuntime()` in `mcp/server/src/index.js`.
- The server's whole coupling to the page is the object `{callAsync, reportError}` handed to `createAgentClient` in `agent.js`.
- `PathFileAdapter` is synchronous: `stat`, `read` and `write` return a result at once, and `LoadFile`, `CirSim`, `CircuitInfo`, `ActionManager` and `agent/FileOps` call it. A file service outside the page needs a synchronous request to the helper or an asynchronous rework of those callers.
- `localStorage` belongs to an origin, port included, and NW.js uses a `chrome-extension://` origin. A page served from a loopback port needs a fixed port and a one-time move of the settings.
- The `--app` switch is in the Chromium switch list as of 2026-12-23. In 2022 Google said it "was deprecated before this research was published"; no removal announcement was found ([switch list](https://peter.sh/experiments/chromium-command-line-switches/), [2022 report](https://thehackernews.com/2022/10/hackers-can-use-app-mode-in-chromium.html)).
- Earlier attempts ended for lack of people, not at a technical wall: carlo unmaintained since 2020 and archived 2026-04-19 ([issue](https://github.com/GoogleChromeLabs/carlo/issues/163)); Gluon archived 2024-02-23, its author calling the idea not "reliable enough for production" ([issue](https://github.com/gluon-framework/gluon/issues/78)).
- Firefox has no equivalent mode; its web applications keep the browser frame and are on by default only on Windows ([Firefox docs](https://firefox-source-docs.mozilla.org/browser/components/taskbartabs/docs/index.html)).
- On Windows the Chromium engine is present without the Edge browser: the WebView2 runtime is on every Windows 11 device and on most Windows 10 devices, and Microsoft says an application cannot count on Edge itself ([distribution](https://learn.microsoft.com/en-us/microsoft-edge/webview2/concepts/distribution)).
- WebKitGTK 2.54 gains 35 % on MotionMark against its own older drawing path; reports of November–December 2026 still show applications slower than in Chromium ([Igalia](https://blogs.igalia.com/carlosgc/2026/09/21/skia-compositor-for-wpe-webkit-and-webkitgtk/), [Betaflight #5871](https://github.com/betaflight/betaflight-configurator/issues/5871)).
- An own Chromium or CEF build needs 16 GB of memory, 120–150 GB of disk and about 4 hours on 16 cores ([CEF build guide](https://chromiumembedded.github.io/cef/master_build_quick_start.html)). The 68 MB NW.js build came from about 120 build switches, not from removing one large part ([nw.js_mod](https://github.com/SEVA77/nw.js_mod)).
- Distribution packages of a shared runtime exist but drift: Arch carries `electron39`–`electron44`; AUR `nwjs-bin` is one version behind.
- The MCP specification requires an `Origin` check (403 on a wrong one) and recommends binding to loopback; the project does both ([transport](https://modelcontextprotocol.io/specification/2026-07-28/basic/transports/streamable-http)). A helper port that serves files needs more: a `Host` check, an `Origin` check on the WebSocket upgrade, no CORS allowance, and a secret made at each start.

**How the MCP server would change for D1** — two ways:

1. **The server stays in the page; the helper passes bytes.** `index.js` asks the helper for a port instead of calling `http.createServer`; `http.js` takes request frames instead of Node request objects; the helper accepts HTTP on `7311…7330` and writes the instance records. `protocol`, `tools`, `resources`, `schemas`, `shaping` and `validate` do not change. The helper stays a few MB.
2. **The server moves into the helper.** It runs unchanged in Bun or Node; only the object handed to `createAgentClient` becomes a proxy over a WebSocket, about 50 lines on each side. The helper is then 29–90 MB.

**Follow-up:** the behaviour of an `--app` window (second window, close prompt, close detection, a second start on the same profile) — Entry 4.

### Entry 4 — 2026-12-24 — local probe: what a page gets in an `--app` window (main)

`target/site` was served from a loopback port and opened with `chromium --app=<url> --user-data-dir=<dir>` (Chromium 158, virtual display); a script asked the page over the debugging port.

| Question | Result |
|---|---|
| Is the page told it is an application? | yes: `display-mode: standalone` matches |
| File dialogs of the browser | present: `showOpenFilePicker`, `showSaveFilePicker`, `showDirectoryPicker` (a loopback address is a secure context). They give file handles, not paths |
| A synchronous request to the loopback server | works: status 200. So `PathFileAdapter` can keep its synchronous form against a helper |
| A second window (`window.open`) | opens as a separate window without tabs or address bar. Its title is the address until the page sets one |
| Window size from the page (`resizeTo`) | works: 1000×650 became 420×300. No minimum size is enforced by the browser |
| A second start on the same profile | the second process hands the address to the running browser and exits in 0.13 s; a new window appears. Windows are therefore **not** separate processes, unlike `new_instance` in NW.js today |
| The close prompt | the generic `beforeunload` prompt appears after the user has touched the page; choosing "stay" keeps the page. The application's own text cannot be shown |
| End of the browser process | it exits with code 0 when the last window closes — the helper can watch the process |
| Browser features that leak into the window | a "translate this page" bubble appeared over the English About page under a Ukrainian system |

**Finding:** the window behaviour that design D1 needs is there in Chromium 158. Three differences from NW.js are visible already: one browser process for all windows, a generic close prompt, and browser features (translation) that must be switched off by the helper's start options or by the page.

**Not checked:** printing, the taskbar icon and window grouping, the minimum size, Chrome and Edge on Windows and macOS.

### Entry 5 — 2026-12-24 — local probe: how small the present package can get (main)

Linux x64 package of NW.js 0.123.0, normal flavour; sizes in MB of 10⁶ bytes, archives made from a tar stream. The 560 MB of the Context section is the same package counted in units of 2²⁰ bytes.

| Package | Unpacked | gzip -6 | xz -6 | zstd -19 |
|---|---|---|---|---|
| As built today | 585 | 211 | 150 | not measured |
| Trimmed: 18 Chromium languages of 57, no `.pak.info` | 474 | 193 | 144 | 147 |
| The application alone (`package.nw`) | 39 | 3.2 | 2.3 | — |

- The `locales` directory is 124 MB on disk, and 71 MB of it are 228 `.pak.info` files — by-products of the Chromium build that nothing reads at run time.
- Trimming the locales takes 111 MB off the disk but only 18 MB off a gzip archive and 6 MB off an xz one: these files compress well already.
- The archive format matters more than the trimming: xz in place of gzip takes 61 MB off.
- The engine is the floor: `libnw.so` (317 MB) and `libnode.so` (46 MB) are already stripped. The trimmed runtime without the application is 141 MB as xz.
- Removing the `swiftshader` directory and `nw_200_percent.pak` (Entry 2) would save about 3 MB more in an archive; it was checked on one machine only.

**Finding:** without a change of shell the Linux download can go from 211 MB to about 144 MB (a third less) and the installed size from 585 MB to 474 MB. Nothing in this direction comes near the 68 MB of the earlier third-party build.

---

## Alternatives Considered

Download sizes are for Linux x64. "Researcher A" covered ready-made shells, "researcher B" a shell of our own.

| # | Approach | Pros | Cons | Verdict |
|---|----------|------|------|---------|
| 1 | **Keep NW.js, trim the package** (idea I1): drop `.pak.info` and unused Chromium languages, archive with xz | 211 → 144 MB download, 585 → 474 MB installed; a change of the build script only; R1–R8 untouched | still a 144 MB download; the engine stays ours to update | fits — the safe step, measured (Entries 2 and 5) |
| 2 | **Application-only update for NW.js** (ideas I3, D5): offer `package.nw` (3.2 MB) beside the full package | an update is 3 MB for anyone who has the runtime | the first download does not shrink; the runtime version must match | fits as an addition to row 1 |
| 3 | **Helper + installed Chromium-family browser as an application window** (ideas I2 + I6, D1) | download expected under 10 MB with a Go or Rust helper (the helper was not built or measured); no engine to ship or update; the page runs there unchanged (Entries 2 and 4); the same rework gives a plain browser build | the engine version differs per user; one browser process for all windows; generic close prompt; a machine with no Chromium-family browser needs a fall-back; `--app` carries no promise from Google; hundreds of lines of helper and of changes in the page | worth a prototype — the only way to the ambitious target. Favoured by researcher B; researcher A names its ready-made form (row 4) |
| 4 | **Neutralinojs in `chrome` mode** — row 3 as a product | the helper, the file interface and the dialogs come ready; a few MB; MIT; 7 releases in the last year | no HTTP listener for the MCP server: a separate process is still needed; its details were not re-checked today | a candidate for the helper of row 3, to be compared with an own helper in the prototype |
| 5 | **Electrobun with a bundled CEF** | about 61 MB; the MCP server stays JavaScript, in a Bun process; the same engine for every user | beta releases only; no Windows ia32; macOS 14+; Linux still needs GTK 3 and WebKitGTK installed; the MCP server leaves the page all the same | does not fit now. Researcher A's boldest pick; it gives about 2.4 times against row 1 where row 3 gives 20 for the same rework of the page |
| 6 | **Electron, trimmed** | 103–127 MB; strong maintenance | the restructuring costed in the earlier spike, for a gain of 1.1–1.4 times against row 1 | stays the fall-back named in the earlier spike, not a way to a light package |
| 7 | **`deno desktop`** | 40 MB on the system webview, 150 MB with CEF; Node compatibility layer | the light variant has the WebKitGTK problem, the CEF variant is heavier than Electron; half a year old | does not fit |
| 8 | **System-webview shells**: Tauri 2, Wails 3, Neutralinojs `window` mode, an own host (I4, D3) | 2–10 MB | R1 unproven on Linux: WebKitGTK is still reported slower than Chromium, and no canvas comparison exists; an own host means dialogs, windows and printing written by hand for three engines | does not fit on Linux and macOS; on Windows the system webview is Chromium (WebView2) and can serve row 3 when no browser is found |
| 9 | **Own Chromium, NW.js or CEF build** (I5, D4) | full control of the size (68 MB was reached once) | 120–150 GB of disk and hours per target for each Chromium major; out of reach for one developer | not worth it |
| 10 | **Installed web application with browser sockets** (I7) | no download at all | a page cannot listen on a port outside ChromeOS enterprise devices; files come as handles, not paths | does not fit alone; the file pickers remain usable inside row 3 |

**Where the two researchers disagree.** Researcher A would take a bundled engine of about 60 MB (row 5) to keep one engine for every user; researcher B would take the installed browser (row 3) to reach a few MB. The trade is the decision input: **the same engine on every machine** against **a download twenty times smaller**. It cannot be settled inside this spike.

**Where they agree.** Every option lighter than rows 1–2 starts with the same step: the page stops depending on Node — the MCP server's listening socket and the file access move behind a seam (idea I6). That step is worth costing on its own, because it also gives the browser build.

## Conclusion

**Verdict:**

1. *Ready-made lighter shells* — none gives a download under 10 MB together with a Chromium-grade engine on every machine and Node in the page. The light ones use the system webview or an installed browser; the ones with their own Chromium are 60–150 MB.
2. *A shell of our own* — feasible in one form: a small helper program plus the user's installed Chromium-family browser as an application window. The application then is a download of 3 MB plus a helper of a few MB. The probes show the page working there unchanged; the helper itself was not built.
3. *The present package* — can lose a third of its download (211 → 144 MB) by a build-script change, and updates can be 3 MB.

**Key constraints discovered:**

- A page cannot listen on a network port without Node. Any shell without Node in the page needs the MCP listener in another process.
- `PathFileAdapter` is synchronous and has five callers; a file service outside the page must answer synchronously (a synchronous request to loopback works) or those callers are reworked.
- Settings live in `localStorage`, which belongs to an origin. NW.js uses a `chrome-extension://` origin; a page served from a loopback port needs a fixed port and a one-time move of the settings.
- When trimming NW.js: the Chromium locale file of each application language must stay (the application language follows the engine's), and `chrome_crashpad_handler` must stay (the program does not start without it).
- In an `--app` window all windows share one browser process, the close prompt is the generic one, and browser features such as page translation appear unless switched off.

**Recommendations for the concept** (options for [C_PLT](./platform-bridge.concept.md) §3.3; the choice is the developer's):

- **Option A — trim now.** Rows 1 and 2: locale and `.pak.info` removal after `nw-builder`, an xz archive, and an application-only archive beside it. A change of `scripts/dev_n_build.js` and one line of §3.3 ("the Linux download is about three times larger" becomes "about twice"). Small, independent of everything else.
- **Option B — a light edition beside the full one.** Row 3, in steps that each stand alone: (1) a seam in the page for files and for the MCP listener, with NW.js as its first implementation — this is also the browser build; (2) a prototype of the helper (an own one against Neutralinojs `chrome` mode), on Linux and Windows; (3) the decision whether the light edition is offered beside the NW.js package or replaces it. The NW.js package stays as the edition that works on any machine with no browser installed.
- **Option C — a smaller bundled engine** (rows 5 and 6). Not recommended: it needs step (1) of option B as well and then gives 1.1–2.4 times where option B gives twenty.

Recommended: A now, and B as the direction, starting with step (1). A and B do not compete.

**Open questions** (each with what would close it):

- Canvas and solver speed of this application in WebKitGTK against Chromium — a frame counter in both on one machine. Matters only if row 8 returns.
- `--app` on Windows and macOS with Chrome and Edge: taskbar icon and grouping, printing, minimum window size — the probe script on those systems.
- Whether a Go or Rust helper for the seven targets stays within a few MB — a cross-compiled static server with a WebSocket.
- How many users have no Chromium-family browser (macOS with Safari only, Linux with Firefox only) — not measurable here; decides whether the light edition can ever be the default.
- Whether the removal of `swiftshader` is safe on machines with a GPU and on Windows — a start of a trimmed package there.

**Artifacts to keep:** the three probe scripts, in [.dev_flow/cache/desktop-shell-spike/](../.dev_flow/cache/desktop-shell-spike/README.md).

**Artifacts to discard:** the session work directory with the reports' raw material, screenshots, the trimmed copies (already removed) and researcher B's 90 MB trial executable.
