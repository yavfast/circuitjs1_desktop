# Window checks of the Tauri core (PL_DSH Phase 4, 2026-12-29)

Scripts that started the debug build of `src-tauri/` on a virtual display and checked its windows, and what they recorded. They are evidence of Phase 4 and the seed of `tests/shell/` (Phase 5), not a test suite: they were run once, each against the build of its moment.

Machine: Manjaro, WebKitGTK 2.54.5, Tauri 2.13.1, Xvfb without a window manager, `/usr/bin/WebKitWebDriver`, `xdotool`.

## Run

    CORE_BIN=$PWD/src-tauri/target/debug/circuitjs1-desktop SITE_DIR=$PWD/target/site \
      timeout 300 .dev_flow/cache/shell-window-checks/run.sh s1.mjs > out.txt 2>/dev/null

- `run.sh` gives the script a session bus and a display of its own (`dbus-run-session`, `xvfb-run`), with Wayland switched off. A start on the desktop's bus would reach a copy of the program the user runs.
- Never pipe `run.sh` into another command: the daemons of the private bus keep the pipe open and the command hangs. Write to a file, read the file.
- Each run gets a scratch home (`run-<name>/home`), so no profile of the user is touched. A script writes its results after each step (`result-sN.json`).

## Files

| File | What |
|------|------|
| `lib.mjs` | a minimal W3C WebDriver client over `WebKitWebDriver` (capability `webkitgtk:browserOptions {binary, args}`, the program started with `TAURI_WEBVIEW_AUTOMATION=true`), a plain start of the program, X helpers |
| `wmdel.py` | sends a frame its close request (`WM_DELETE_WINDOW`) — the close button where no window manager runs |
| `s1.mjs` | the page: provider, `app.hello`, simulation, the frame title, refusals, the navigation guard, a hidden window's timers, `window.open`, a help window by a link |
| `s2.mjs` | the close flow: help window, unmodified and modified window, the page's prompt, a page that does not answer with scripted answers |
| `s3.mjs` | the remembered size; a second start with a link, a file, mixed arguments; a first start with a link |
| `s4.mjs` | the native close question without scripted answers |
| `s5.mjs` | the link limit of a second start: 30 000, 30 001, 60 000, 120 000 characters |
| `s6.mjs` | an older engine (debug variable `CIRCUITJS_SHELL_TEST_ENGINE`), no session bus, two starts at once |
| `s7.mjs` | the software renderer: the core's value, the page's notice and its preference |
| `s8.mjs` | whether a built program reads `target/site/` at run time (it does not) |
| `result-s*.json` | what each recorded; paths of the scratch run are written `<scratch>` |

## What they found

Results are in the table of `docs/desktop-shell.plan.md` Phase 4. Three defects were found and fixed in that phase: the dialog plugin replaced the page's `alert` and `confirm`; a page cannot see software drawing in WebKit; a build after a change of the page alone kept the old page.

## Limits

- The automation session drives the page of the first window only; a second window and a help window were seen as frames (`xdotool`).
- No window manager: focus and the choice of the target window by focus were not exercised.
- The result files of `s3`–`s6` and `s8` are of the first runs; `s1`, `s2` and `s7` ran again after the review fixes of Phase 4 (`s1` and `s2` answer the software-drawing notice of a fresh profile first; `s2` also presses Enter and Escape on the close prompt). The build each ran against is not kept.
- Do not run these scripts again: `tests/shell/` replaced them. Their `stopAll` ends only the direct child, so the services of each private bus stayed alive (46 processes were found and ended on 2026-12-29), and its `pkill` by the binary's path would also end a debug copy the developer runs.
