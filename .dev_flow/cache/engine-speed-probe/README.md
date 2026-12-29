# Engine speed probe (2026-12-29)

The measurement behind [C_DSH DEC_04](../../../docs/desktop-shell.concept.md#C_DSH_DEC_04): frame rate and solver speed of the built page in WebKitGTK, the engine of a Tauri 2 shell on Linux, against Chromium. It is the starting point of acceptance check A1 of that concept.

- `server.py <site dir> <probe.js> <port> <result file>` — a loopback static server for `target/site`. It also serves `/probe.html`, which is `circuitjs.html` with the probe script appended, takes one `POST /result`, writes it to the result file and stops.
- `probe.js` — runs in the page after `oncircuitjsloaded`. For each of five example circuits it imports the text, measures a synchronous render of the stopped circuit (median of 7, the PNG encoding subtracted), then lets the circuit run: 2 s of warm-up, 4 s counted — frames (`CircuitJS1.onupdate`), the median frame interval, solver steps per wall second.
- `webkit_host.py <url> <seconds> [default|always|never]` — a window of 1200×800 with one WebKitGTK view (`webkit2gtk-4.1`, through the Python GObject bindings) and the given hardware acceleration policy.
- `result_webkitgtk_2.54.5.json`, `result_chromium_159.json` — one run each on Manjaro, Intel HD Graphics 520, a real Wayland display.

Run, WebKitGTK:

```
python3 server.py "$PWD/target/site" probe.js 18741 webkit.json &
python3 webkit_host.py http://127.0.0.1:18741/probe.html 75
```

Run, Chromium (a scratch profile directory):

```
python3 server.py "$PWD/target/site" probe.js 18742 chromium.json &
chromium --app=http://127.0.0.1:18742/probe.html --user-data-dir=<dir> --window-size=1200,800 --no-first-run
```

What to keep in mind when reading the numbers:

- Both windows open on the real display; on a virtual display neither engine uses the GPU.
- With a display scale of 1.25 Chromium draws a 1500×877 canvas and WebKitGTK (GTK 3, whole scales only) a 2400×1404 one — 2.56 times the pixels.
- The clock of WebKitGTK ticks in whole milliseconds, so an idle frame under 1 ms reads as 0.
- On the three lighter circuits the solver is paced by the speed setting, so equal steps per second there say nothing about the script engines; `alu74181` and `qam-256` are the loaded ones.
- One run each, no repetition: differences of a few percent are noise.
