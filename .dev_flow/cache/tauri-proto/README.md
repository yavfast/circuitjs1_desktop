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
