---
skill: desktop-shell
domain: gwt
topics: [nw-js, desktop-shell, packaging, package-size, locales, pak-info, app-mode, installed-browser, loopback-helper, system-webview, xvfb]
source: research
updated: 2026-12-28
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
10. **`PathFileAdapter` is synchronous.** `stat`, `read` and `write` return at once and have five callers. A synchronous request from the page to a loopback server works in Chromium 158, so a helper can serve them without reworking the callers.
11. **Settings belong to an origin.** `localStorage` under NW.js sits on a `chrome-extension://` origin; a page served from `http://127.0.0.1:<port>` starts empty, and a different port is a different store.
12. **A second start kills the running program when its arguments are long.** Measured with NW.js 0.123.0: 31.5 KB arrive, with 40 KB the running program gets SIGKILL and its unsaved work is gone. Links go through `war/scripts/open-link.sh`, which replaces an argument over 30000 characters.
13. **A second start tells every window.** The event `open` of `nw.App` fires in each window with an array of one string, the whole command line (items with spaces in double quotes, `"` as `\"`), and every window, also a later one, sees the arguments of the first start in `nw.App.argv`. A Web Lock picks the window that answers (`DesktopOpen`).
14. **The system webview is not Chromium on Linux and macOS.** Reports of late 2026 still show WebKitGTK slower than Chromium with a silent fall back to software drawing; no canvas comparison for this application exists. On Windows the system webview (WebView2) is Chromium.

## References

- [docs/desktop-shell.spike.md](../../../docs/desktop-shell.spike.md) — ready-made shells, a shell of our own, package trimming (2026-12-24)
- [docs/desktop-runtime.spike.md](../../../docs/desktop-runtime.spike.md) — NW.js against Electron and Tauri (2026-12-23)
- [build-pipeline](build-pipeline.md), [automation/agent-mcp-surface](../automation/agent-mcp-surface.md)
