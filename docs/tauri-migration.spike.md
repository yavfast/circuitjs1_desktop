# Spike: Feasibility of the migration to Tauri 2

> **Status:** concluded
> **Created:** 2026-12-29
> **Updated:** 2026-12-29
> **Author:** main
> **Time-box:** 1 session; one release build of the prototype
> **Scope:** external (the Tauri 2 documentation, the CLI reference, the repositories `tauri-apps/plugins-workspace` and `tauri-apps/wry`), prototype (a scratch application around the built page `target/site`; no project code is changed)
> **Mode:** single
>
> **Target concept:** [C_DSH](./desktop-shell.concept.md)
> **Serves:** the unverified items of C_DSH (no prototype was built before the concept); the developer's two new inputs of 2026-12-29 — the server part belongs to the Rust application, and clients on mobile devices of the local network are planned
> **Question(s):** (1) Does a Tauri 2 application with the unchanged built page build, start and run on this machine, and how large is its package? (2) Can the server part live in the native core — an HTTP server in the application's process that reaches the page of a window and returns its answer? (3) Can a client on the local network get the page and reach the core through that server, and what does a Tauri application for a mobile device need on this machine?

## Context

[C_DSH](./desktop-shell.concept.md) was written from two earlier spikes and one measurement of the engine's speed; no Tauri application was built. The developer asked for the checks that show the migration is possible, pointed at the CLI reference `https://v2.tauri.app/reference/cli/` and at the repositories of the official plugins and of the webview library, and added two requirements: «Серверна частина повинна бути частиною застосунку на rust» and «у планах підтримка мобільних клієнтів з локальної мережі». During the spike the developer moved the builds for mobile devices out of it: «збірки для мобільних пристроїв - це у todo» (`TD_20261229_094600_mobile-builds`).

## Exploration Log

### Entry 1 — 2026-12-29 — The documentation and the two repositories

**What was tried / researched:** the CLI reference, the prerequisites, the pages on development, distribution, capabilities, calling Rust and WebDriver tests of `v2.tauri.app`; the README of `tauri-apps/plugins-workspace` (branch `v2`) and the source of its `localhost` plugin; the README of `tauri-apps/wry`.

**Findings:**
- The stable line is 2: CLI 2.13.1, crate `tauri` 2.13.1 (with `wry` 0.58.2, `tao` 0.38.0). Version 3 exists as `3.0.0-alpha.7` only. The CLI comes as a ready binary in the npm package `@tauri-apps/cli`; `cargo install tauri-cli` is not needed.
- A page without a bundler is a supported case: `build.frontendDist` names a directory of static files, and `app.withGlobalTauri` gives the page `window.__TAURI__` with no npm package of the page's own.
- Commands of the CLI the migration uses: `info` (checks the environment), `dev` (`--no-dev-server`, `--no-watch`, `--config`), `build` (`--bundles`, `--no-bundle`, `--ci`, `--target`, `--debug`), `bundle` (packages an already built binary), `icon` (all icon sizes from one image), `android init / dev / build / run`, `ios …` (a macOS host only), `permission`, `capability`, `migrate`.
- A call from the page to the core returns a promise; no synchronous form exists. A large body can travel raw (`tauri::ipc::Response`, `Request`), a stream through a channel.
- Every command registered with `invoke_handler` is open to every window of the application by default; a page from a remote origin gets commands only through a capability with `remote.urls`. On Linux and Android the core cannot tell a request of an embedded frame from one of the window.
- The official `localhost` plugin serves the application's built-in assets over HTTP with `tiny_http` through `app.asset_resolver()`; its address defaults to `localhost` and is a builder parameter, its documentation warns of "considerable security risks". The same resolver is open to the application's own server.
- Official plugins with the needs of C_DSH, all for Windows, macOS and Linux: `single-instance`, `deep-link`, `dialog`, `fs`, `opener`, `window-state`, `log`, `store`, `cli`, `updater`. `single-instance`, `window-state`, `cli` and `updater` do not exist on Android and iOS; `fs`, `shell`, `localhost`, `websocket` are untested there. All plugins require Rust 1.94.
- `wry`: WebKitGTK 4.1 on Linux, WebView2 on Windows, WKWebView on macOS and iOS, the system WebView on Android. A child webview inside a window works on Linux under X11 only. A request body in a custom protocol on Linux needs WebKitGTK 2.40 (feature `linux-body`).
- Distribution formats of the bundler on Linux: `deb`, `rpm`, AppImage; Windows installers are built on Windows, macOS bundles on macOS — the pages read name no cross-building from Linux.
- Tests through WebDriver cover Windows, Linux and macOS desktops (`tauri-driver`; `WebKitWebDriver` is installed here), not mobile systems.

**Open questions:**
- Whether a Windows or macOS package can be produced without a machine of that system (a hosted build runner is the usual answer) — not examined.

---

### Entry 2 — 2026-12-29 — The prototype builds (own investigation: closes the gap "no Tauri application was built")

**What was tried / researched:** a scratch application: `src-tauri` with `tauri` 2, `axum` 0.8 and `tokio`; `frontendDist` is an unchanged copy of `target/site` (21 MB); the window is created in `setup` with an initialization script, so the page's files carry no change. `npx tauri info`, `npx tauri icon`, `npx tauri build --ci` with the bundle targets `deb` and `rpm`.

**Findings:**
- `tauri info` accepts the machine as it is: Manjaro, KDE on Wayland, `webkit2gtk-4.1` 2.54.5, `rsvg2`, rustc and cargo 1.100.0. Nothing was installed for the build but the npm package of the CLI.
- One release build from an empty cache: 276 crates, 8 min 01 s on four cores; the cargo target directory takes 1.3 GB.
- The binary with the whole page inside is 9.8 MB (stripped). Each of the `deb` and `rpm` packages is 4.66 MiB. The NW.js package of the same page is 211 MB as `tar.gz`.

**Open questions:**
- AppImage was not built (the bundler downloads its tools at the first run).
- The time of an incremental build after a change of the core alone was not measured.

---

### Entry 3 — 2026-12-29 — The page runs in the window (own investigation: checks the claim of C_DSH that the page stays a complete web application under the shell)

**What was tried / researched:** the speed probe of [.dev_flow/cache/engine-speed-probe/](../.dev_flow/cache/engine-speed-probe/README.md) injected by the window's initialization script, on the real display, one run; at its end 200 calls of an empty command, five round trips of a 1 MB string, and a look at the page's environment.

**Findings:**
- The page loads from the origin `tauri://localhost` and reports no script error. Example circuits are fetched from the built-in assets by the page's relative addresses.
- Frames per second: `lrc` 45.7, `555square` 48.7, `alu74181` 46.2, `multiplier4` 47.4, `qam-256` 22.6 — the numbers of the bare WebKitGTK window measured before the concept (47.4, 46.7, 44.9, 46.7, 27.0). The Tauri layer costs nothing that this probe sees.
- `localStorage` works on that origin; `window.print`, `AudioContext` and the three audio formats are present (their presence, not their behaviour).
- A call to the core and back takes about 1 ms (the clock of WebKitGTK ticks in whole milliseconds); 1 MB of text there and back as JSON takes 22 ms.

**Open questions:**
- Printing, sound and a hidden window were not exercised.
- The synchronous file operations of `PathFileAdapter` have no synchronous counterpart; C_DSH DEC_05 already answers this with asynchronous shell operations.

---

### Entry 4 — 2026-12-29 — The server in the core (own investigation: checks the developer's requirement that the server part is part of the Rust application)

**What was tried / researched:** in the same process an `axum` server bound to `0.0.0.0:<port>`, started on the runtime of Tauri (`tauri::async_runtime::spawn`). Routes: `/api/info` answered by the core alone; `/api/page` passes `{window, method, args}` to the page of the named window as an event, the page calls its JS API and answers with a command, the core returns the answer to the HTTP client; `/api/window` opens one more window; every other address is answered from the built-in assets (`asset_resolver`). Requests were sent with `curl` to the machine's address in the local network, `192.168.1.100`.

**Findings:**
- The server listens on all interfaces from inside the application's process; the page, the GWT script and an example circuit arrive over the network address with the right content types, an unknown address gives 404. No file of the page lies on the disk beside the binary.
- The relay works: `importCircuit` with the text of `lrc.txt`, `setSimRunning(true)`, `getTime` and `exportCircuit` sent over HTTP were executed by the page of the desktop window; `getTime` took 33 ms end to end.
- A second window opened by the core has its own page: `getTime` gave 0 there while the first window's circuit went on. One process, one server, the windows addressed by label.
- Memory with two windows: the core process 253 MB of resident memory, each page process 312–351 MB, the network process 55 MB.

**Open questions:**
- The MCP protocol itself (Streamable HTTP, the tool catalogue, schemas) was not written in Rust here; the relay is the part it rests on.
- No check of the `Origin` header, no token, no TLS in the prototype.

---

### Entry 5 — 2026-12-29 — A client of the local network (own investigation: checks the developer's plan of clients on mobile devices)

**What was tried / researched:** headless Chromium 159 with the window size and the user agent of a phone opened `http://192.168.1.100:<port>/lan-check.html` (the page plus a check script, served by the core). `tauri android init` with the Android SDK found on the machine.

**Findings:**
- The page taken from the core's server runs as the web variant: it imported `lrc.txt`, the simulation advanced, seven elements were counted. `window.__TAURI__` is absent there — a client of the network has no shell operations; whatever it needs of the core it asks over HTTP.
- From that page a request to `/api/info` was answered by the core, and a request to `/api/page` by the page of the desktop window: a client of the network can work with its own circuit, with the core, and with a window of the desktop application.
- The Android tools are present: SDK and NDK 27.0 and 28.2 under `~/Android/Sdk`, the Rust targets `aarch64-linux-android`, `armv7-linux-androideabi`, `x86_64-linux-android`, Java 17. `tauri android init` generated the project (minimum SDK 24). No APK was built — the developer filed the mobile builds as a todo.

**Open questions:**
- The client and the server ran on one machine; a real phone in the network was not used. No firewall is active here, another machine may have one.
- How the page's layout and input behave on a small touch screen was not examined.
- What a client of the network is for the user — its own circuits, a view of the desktop's circuit, or an agent — is not stated yet; it decides which requests the server offers and how they are protected.

## Alternatives Considered

| # | Approach | Pros | Cons | Verdict |
|---|----------|------|------|---------|
| 1 | The server part in the native core: an HTTP server of the application's own (`axum`) on the runtime of Tauri, serving the built-in assets and passing requests to the pages | One process and one binary; routes, addresses and protection in the project's hands; shown working in the prototype | The MCP protocol is rewritten in Rust (C_DSH DEC_03 already says so) | feasible — the developer's requirement |
| 2 | The official `localhost` plugin for the page plus a server of the application's own for the rest | Less code for the static part | Two servers and two ports; `tiny_http`, no routes of its own; "untested" on mobile systems | rejected — the application's own server does the same in fifteen lines |
| 3 | The window of the desktop loads the page from the core's HTTP server and not from the built-in protocol | One origin and one transport for the window and for a client of the network | The window's page is then a remote origin: commands need a `remote` capability, and any process of the machine reaches the same address; the settings of the origin depend on the port | needs a decision in C_DSH — the prototype kept the built-in protocol for the window |
| 4 | A Tauri application on the mobile device instead of a browser client | Shell operations on the device; works without the desktop | A build per system, iOS from macOS only; several plugins are absent there | filed as `TD_20261229_094600_mobile-builds` by the developer |

## Conclusion

**Verdict:** the migration is feasible on this machine. The unchanged built page runs in a Tauri 2 window at the speed of the bare engine; the package is 4.66 MiB against 211 MB; the server part lives in the Rust process, serves the page to the local network and reaches the page of any window; a browser client of the network gets a working page and reaches the core. Nothing found blocks C_DSH.

**Key constraints discovered:**
- A call from the page to the core is asynchronous only; the synchronous file operations of the page are reworked (C_DSH DEC_05).
- A client of the network has no `window.__TAURI__`: the operations it needs exist as HTTP requests of the core's server, so an operation offered to both kinds of page has two transports or one shared (HTTP) transport.
- A server open to the local network has no protection of its own: the address it listens on, the `Origin` check, a token and the set of requests open to the network are design matter (C_MCP DEC_02 keeps the loopback address by default and names reaching the private network an explicit setting).
- On Linux the core cannot tell a frame's request from the window's; commands are open to every window by default.
- Tests of the packaged application go through WebDriver, not through Chromium's debugging protocol; the page's tests stay on headless Chromium (C_DSH DEC_07).
- Windows and macOS packages need a machine or a hosted runner of that system; iOS needs macOS.
- The first release build takes eight minutes and 1.3 GB on this machine; the web variant must keep building without it (already a constraint of C_DSH).

**Recommendations for the concept:**
- Add the core's server as an entity of its own to C_DSH: one HTTP server per program, serving the page from the built-in assets, the agent relay and MCP, with the windows addressed by label — this also supports the proposed DEC_06 (one program, several windows), which the prototype showed working.
- Add the client of the local network as an actor: a browser that takes the page from the core's server; state what it may do (the open question of Entry 5) before the specification.
- Record a decision on the transport of shell operations for such a client, and one on the protection of the server when it listens beyond the loopback address.
- Keep the window on the built-in protocol unless a reason for row 3 appears.
- Keep out of C_DSH: the applications for mobile devices (the todo), version 3 of Tauri (alpha).
- Carry to the acceptance list what this spike did not exercise: printing, sound, a hidden window, AppImage, a real phone in the network, the MCP protocol in Rust against the present end-to-end tests.

**Prototype verdict:** not asked — the prototype uses no code of the project and stays a scratch application; place: the session's scratch area, sources kept in the cache (below).

**Artifacts to keep:**
- [.dev_flow/cache/tauri-proto/](../.dev_flow/cache/tauri-proto/README.md) — the sources of the prototype (`src-tauri`: `Cargo.toml`, `Cargo.lock`, `tauri.conf.json`, the capability, `lib.rs`, the four page scripts), the probe result and the result of the network client.

**Artifacts to discard:**
- the scratch directory of the prototype in the session's workspace (the copy of the page, `node_modules`, the generated icons and Android project);
- `target/proto-tauri-target/` — the cargo target directory, 1.3 GB, with the built binary and the two packages; kept until the developer has looked at the prototype, removed by `npm run full` or by hand.
