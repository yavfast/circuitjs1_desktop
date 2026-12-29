---
skill: desktop-shell
domain: gwt
topics: [nw-js, desktop-shell, packaging, package-size, locales, pak-info, app-mode, installed-browser, loopback-helper, system-webview, webkitgtk, frame-rate, xvfb]
source: research
updated: 2026-12-29
verified: local probes 2026-12-24 (NW.js 0.123.0 normal, Chromium 158, Linux x64, Xvfb); desk research of docs/desktop-shell.spike.md
---

# Desktop shell: what the NW.js package holds and how the page runs outside it

## Context

The desktop build is the compiled page inside NW.js. Two questions return whenever its size or its engine is discussed: what may be cut from the package, and what the page loses outside NW.js. The measurements are in [docs/desktop-shell.spike.md](../../../docs/desktop-shell.spike.md); this file keeps what is reusable.

## Key concepts

- **The package is the engine.** Linux x64: 585 MB unpacked, 211 MB as tar.gz. The application (`package.nw`) is 39 MB unpacked and 3.2 MB as tar.gz. `libnw.so` is 317 MB and already stripped.
- **`--app` mode.** A Chromium-family browser started with `--app=<url> --user-data-dir=<dir>` shows the page alone, without tabs and address bar. The page sees `display-mode: standalone`.
- **Helper.** A small program beside such a window that serves the files and does what the page cannot: files by path, a listening socket.

## Usage in this project

- `target/site` runs unchanged in `chromium --app` when served from a loopback port (20 requests, the only miss is `favicon.ico`). `tests/live` relies on the same: the page works without `nw`.
- Outside NW.js the page lacks exactly two things: files by path (`PathFileAdapter`, `LogManager`) and the MCP listener (see [agent-mcp-surface](../automation/agent-mcp-surface.md)).
- NW.js starts an application from a directory given as an argument (`tests/mcp/e2e.mjs` does it), so a runtime and an application can be shipped apart.
- The probe scripts are in [.dev_flow/cache/desktop-shell-spike/](../../cache/desktop-shell-spike/README.md).

## Pitfalls

1. **Half of `locales/` is waste.** 228 `.pak.info` files (71 MB) are by-products of the Chromium build; nothing reads them. `nw-builder` has no option to drop them or the locales: remove them after it has run.
2. **The application language follows the engine's.** With only `en-US.pak` left the application came up in English on a Ukrainian system: the engine falls back to English when its own locale file is missing. Keep the Chromium locale file (with its `_FEMININE`, `_MASCULINE`, `_NEUTER` variants) for every language that has a `locale_*.txt`. Chromium names differ from ours: `pt-BR`/`pt-PT`, `zh-CN`/`zh-TW`, `cs`, `nb`.
3. **`chrome_crashpad_handler` cannot be removed.** Without it NW.js stops at start with `FATAL … crashpad_linux.cc: Check failed: client.StartHandler`.
4. **Trimming barely shrinks the download.** Removing 39 languages and every `.pak.info` takes 111 MB off the disk but 18 MB off a gzip archive. xz in place of gzip takes 61 MB off (211 → 150 MB; 144 MB with trimming).
5. **`swiftshader/` and `nw_200_percent.pak`** could be removed in one start on a virtual display with no GPU. Not checked with a GPU or on Windows.
6. **A program started from a Wayland session ignores Xvfb.** NW.js and Chromium open on the real display unless `WAYLAND_DISPLAY` is unset or `--ozone-platform=x11` is given. `tests/mcp/e2e.mjs` unsets it.
7. **In `--app` mode all windows share one browser process.** A second start on the same `--user-data-dir` hands its address to the running browser and exits in about 0.1 s. `new_instance` of NW.js has no equivalent; the browser process ends when the last window closes.
8. **The close prompt in a plain browser is generic.** `beforeunload` shows the browser's own text, and only after the user has touched the page.
9. **Browser features appear in an `--app` window.** A "translate this page" bubble opened over an English page on a Ukrainian system.
10. **`PathFileAdapter` is synchronous.** `stat`, `read` and `write` return at once and have six callers (`ActionManager`, `DesktopOpen`, `CircuitInfo`, `LoadFile`, `CirSim`, `agent/FileOps`). A synchronous request from the page to a loopback server works in Chromium 158, so a helper can serve them without reworking the callers.
11. **Settings belong to an origin.** `localStorage` under NW.js sits on a `chrome-extension://` origin; a page served from `http://127.0.0.1:<port>` starts empty, and a different port is a different store.
12. **A second start kills the running program when its arguments are long.** Measured with NW.js 0.123.0: 31.5 KB arrive, with 40 KB the running program gets SIGKILL and its unsaved work is gone. Links go through `war/scripts/open-link.sh`, which replaces an argument over 30000 characters.
13. **A second start tells every window.** The event `open` of `nw.App` fires in each window with an array of one string, the whole command line (items with spaces in double quotes, `"` as `\"`), and every window, also a later one, sees the arguments of the first start in `nw.App.argv`. A Web Lock picks the window that answers (`DesktopOpen`).
14. **The system webview is not Chromium on Linux and macOS.** Reports of late 2026 still show WebKitGTK slower than Chromium with a silent fall back to software drawing; no canvas comparison for this application exists. On Windows the system webview (WebView2) is Chromium.
15. **WebKitGTK was not slower on the one machine measured.** 2026-12-29, WebKitGTK 2.54.5 against Chromium 159, Intel HD 520, real Wayland display, the built page: 45–47 frames/s against 57–62 on `lrc`, `555square`, `alu74181`, `multiplier4`; 27 against 20 on `qam-256`; solver steps per second equal. GTK 3 draws at a whole scale: with a 1.25 display scale the canvas was 2400×1404 against Chromium's 1500×877. Scripts and results: [.dev_flow/cache/engine-speed-probe/](../../cache/engine-speed-probe/README.md). Not measured: no GPU, other GPUs, older engine versions.
16. **WebKitGTK does not speak Chromium's debugging protocol.** `tests/live/harness.mjs` and `tests/mcp/e2e.mjs` drive the page over it; a shell on WebKitGTK is driven through WebDriver (`WebKitWebDriver`).
17. **A Tauri 2 shell was built and run here (2026-12-29).** CLI and crate 2.13.1 (`wry` 0.58.2); the CLI is the npm package `@tauri-apps/cli`, nothing else was installed. The unchanged `target/site` as `frontendDist`, `withGlobalTauri` for `window.__TAURI__`, the window's initialization script for code the page does not carry. First release build 8 min and 1.3 GB of cargo target on four cores; binary with the page inside 9.8 MB, `deb` and `rpm` 4.66 MiB each. Frame rates equal the bare WebKitGTK window of pitfall 15; a call to the core about 1 ms, 1 MB of text there and back 22 ms. Sources and results: [.dev_flow/cache/tauri-proto/](../../cache/tauri-proto/README.md); spike [tauri-migration.spike.md](../../../docs/tauri-migration.spike.md).
18. **A call from the page to a Tauri core is a promise, never synchronous**, and a page that did not come from the application's own protocol has no `window.__TAURI__`: a browser of the local network that takes the page from the core's HTTP server is the web variant and reaches the core by HTTP only.
19. **The core serves its built-in page over HTTP with `app.asset_resolver().get(path)`** — the official `localhost` plugin does the same with `tiny_http`. A server on the runtime of Tauri (`tauri::async_runtime::spawn`) reaches a page by an event to the window's label (`emit_to`) and gets the answer by a command; in the page listen with `getCurrentWebviewWindow().listen`, the form the prototype used.
20. **Do not wrap a build in `/usr/bin/time` without a check that it exists**: `cmd; tail log` then reports exit 0 of `tail` for a build that never started. The package `time` was installed on this machine on 2026-12-29.
21. **The page storage of the NW.js application is a key-value store on disk, and opening it changes it** (measured 2026-12-29 on a profile of NW.js 0.123.0): it lies in `~/.config/CircuitSimulator/Default/Local Storage/leveldb`; an entry of the page is `_chrome-extension://pgijdldanopkibmbacmkoonnhnemghoi` + NUL + key, key and value each a prefix byte (0 = UTF-16LE, 1 = Latin-1) and the string. A library that opens the store recovers its log and may write files, so read a copy, never the profile. A direct read equalled what the page saw, also after the store grew a table file. Scripts: `.dev_flow/cache/old-profile-trial/`.
22. **`npm start` and the packaged NW.js application share one profile** (`~/.config/CircuitSimulator`, by the manifest name): a test that starts NW.js without `--user-data-dir` and a scratch `HOME` writes into the developer's own settings.
23. **`tauri-plugin-single-instance` finds the running program on Linux by a name on the D-Bus session bus made from the app identifier (`<identifier>.SingleInstance`), not by the home directory**; with no session bus it warns and starts normally (source: `plugins/single-instance/src/platform_impl/linux.rs` of tauri-apps/plugins-workspace v2, read 2026-12-29; `Builder::dbus_id` overrides the name). A test start with a scratch home on the desktop's bus hands its arguments to the developer's running copy and exits 0 — start test copies under `dbus-run-session` (`/usr/bin/dbus-run-session` here).
24. **WebKitGTK slows the timers of a page it knows to be hidden, and one engine feature stops that** (measured 2026-12-29, 2.54.5, the Tauri prototype). Hidden, a 16 ms interval fired 9 times in 3 s in place of 148, and an agent run went from 0.4–1.0 s to 10.9 s. With the feature `HiddenPageDOMTimerThrottling` off the hidden page ran at full pace. The switch is `webkit_settings_set_feature_enabled` over the list of `webkit_settings_get_all_features`; the Rust crate `webkit2gtk` 3.1.0 leaves these functions out, so the core declares the C functions itself and passes `settings.as_ptr()` (the `glib` version must be the one of `Cargo.lock`, 0.22, or `as_ptr` is not found). The window is reached with `WebviewWindow::with_webview`.
25. **Whether the engine learns that a window is hidden depends on the desktop.** On KDE Plasma 6.8 (Wayland) `document.hidden` stayed false for a minimised window, a covered one and one on another virtual desktop, so nothing was slowed there. On an X display the engine learns it when the window is unmapped: under `Xvfb` with no window manager `xdotool windowunmap <id>` makes `document.hidden` true — the cheap way to test the hidden case. Window states on KDE are set by a KWin script through `qdbus6 org.kde.KWin /Scripting` (`loadScript <absolute path> <name>`, `run` on `/Scripting/Script<id>`, `unloadScript`); `print` of such a script lands in the user journal.
26. **The page storage of WebKitGTK holds about 5 MiB and counts bytes** (2.54.5): one byte per character of ASCII text, two per Cyrillic character (nothing between them was measured) — 5.24 million characters of Latin text, 2.62 million of Cyrillic, one item or many; past it `setItem` throws `QuotaExceededError`. Chromium is taken to cost every character the same (not measured), so a profile of NW.js with much text outside Latin can be larger than the new store.
27. **A start script of a Tauri window runs before any script of the page and can already do everything** (`initialization_script`): the document is loading, no script element exists, the storage is writable and persistent, `window.__TAURI__.core.invoke` is answered in about 10 ms. Tauri 2.13 runs it in the main frame only, except on Windows, where it also reaches subframes (`initialization_script_for_all_frames` is the call for every frame) — keep the guard `window.top === window.self` for that.
28. **Do not make a page test wait for `requestAnimationFrame`.** In the prototype's window on the real display it gave no callback in 3 s in one session of 2026-12-29, though it had run at the screen's rate earlier that day and ran at 62 a second on `Xvfb`; the page's timers ran at full pace all the while. The page itself draws from a timer.

## References

- [docs/desktop-shell.spike.md](../../../docs/desktop-shell.spike.md) — ready-made shells, a shell of our own, package trimming (2026-12-24)
- [docs/desktop-runtime.spike.md](../../../docs/desktop-runtime.spike.md) — NW.js against Electron and Tauri (2026-12-23)
- [build-pipeline](build-pipeline.md), [automation/agent-mcp-surface](../automation/agent-mcp-surface.md)
