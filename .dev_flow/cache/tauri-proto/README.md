# Tauri 2 prototype (2026-12-29)

The scratch application behind [tauri-migration.spike.md](../../../docs/tauri-migration.spike.md): the unchanged built page in a Tauri 2 window, and an HTTP server in the same process that serves the page to the local network and passes a request to the page of a window. Throwaway code — a record of what was checked, not a base for the shell.

- `src-tauri/` — `tauri` 2.13.1, `axum` 0.8.9 (`Cargo.lock` holds the exact set). `src/lib.rs`: the commands `relay_answer`, `ping`, `echo`, `probe_result`; the routes `/api/info`, `/api/page`, `/api/window`, `/api/report`, `/lan-check.html`, every other address from the built-in assets. `js/relay.js` is the page's end of the relay, `js/finish.js` and `js/probe.js` the speed probe (from `../engine-speed-probe/probe.js`), `js/lancheck.js` the check a network client runs.
- `package.json` — the CLI as the npm package `@tauri-apps/cli` 2.13.1.
- `result_probe_tauri_2.13.1.json` — the probe in the Tauri window, one run, real Wayland display.
- `result_lan_client.json` — what headless Chromium with a phone's profile reported after it took the page from the network address.

Build and run, in a scratch directory outside the project (the page is copied in, icons are generated):

```
cp -r <project>/target/site site
magick site/icon.png -background none -gravity center -extent 211x211 -resize 512x512 app-icon.png
npm install && npx tauri icon app-icon.png
CARGO_TARGET_DIR=<dir on a disk> npx tauri build --ci        # 8 min, 1.3 GB
PROBE_OUT=$PWD/probe.json PROTO_PORT=7341 <target>/release/circuitjs-proto   # probe, exits by itself
LAN_OUT=$PWD/lan.json PROTO_PORT=7341 <target>/release/circuitjs-proto       # server; then open http://<address>:7341/
```

The server of the prototype has no protection: it listens on all interfaces and lets any client call the JS API of the page. Run it in a trusted network only.

## Phase 1 of the plan (2026-12-29)

`phase1/` holds the measurements of [PL_DSH Phase 1](../../../docs/desktop-shell.plan.md#PL_DSH_P1). For them `src-tauri/` gained a command `save` (a file of the test in `PROTO_OUT`), a start script read at run time (`PROTO_INIT`), the relay method `__eval`, a relay limit of 180 s, and `PROTO_FEATURES_OFF` — engine features switched off by name on the window's settings.

- `hidden.mjs`, `kwin.sh`, `cover.py` — the pace of an agent run with the window visible, minimised, covered and on another virtual desktop, on a KDE Wayland session (it creates a virtual desktop and removes it) → `result_hidden_kde_wayland.json`.
- `xhid.mjs` — a shorter run (span 100 ms, not the calibrated 773 ms of `hidden.mjs`) with the window unmapped on a virtual X display, where the engine learns that the page is hidden → `result_hidden_x_default.json`, and with `PROTO_FEATURES_OFF=HiddenPageDOMTimerThrottling` → `result_hidden_x_feature_off.json` (the file does not record that the variable was set; its name and the 151 ticks are the signs).
- `m23.mjs`, `init.js` — what a start script sees and can do, and the bound of the page's storage → `result_start_script_and_store.json`.

Run on a virtual display: `env -u WAYLAND_DISPLAY GDK_BACKEND=x11 xvfb-run -a node <script> <binary> <scratch directory>`.
