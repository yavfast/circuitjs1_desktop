# Tests of the desktop shell

Two kinds of tests live here ([docs/desktop-shell.sp.md](../../docs/desktop-shell.sp.md) §02_11).

| What | Command | Needs |
|---|---|---|
| The seam of the page, `war/js/shell.js`, with a stand-in for each shell, and the start script of the core's windows, `src-tauri/js/start-step.js`, with a stand-in for the page's storage (`*.test.mjs`) | `npm run test:shell-unit` | node 22 or later |
| The start script of the plain archive, `scripts/core/start.sh`, in a folder laid out as the archive, with stand-ins for the program, the loader's tool and the message tool (`start-script.test.mjs`) | `npm run test:shell-unit` | node 22 or later |
| The engine and shell layers: the Tauri core in a window (`harness.mjs`) | `npm run test:shell` | the list below |

## The engine and shell layers

`harness.mjs` starts the core on a virtual display of its own, with a scratch home and a session bus per start, and drives the page of its first window through the engine's WebDriver server. The developer's session is kept out: the display, the session bus (on it a test start would end inside a copy of the program the developer runs), the runtime directory of the bus's services, the home and the profile are the start's own. One run at a time: the runs share the directory of their results.

### Requirements

- a built page and a built core: `npm run buildgwt`, then `npm run build:core:debug` (the page is put into the program when the core compiles, and the command checks that it is there)
- `Xvfb`, `xdotool`, `dbus-run-session`, `python3`
- `WebKitWebDriver` — the WebDriver server of WebKitGTK (Arch: package `webkit2gtk-4.1`; Debian and Ubuntu: `webkit2gtk-driver`). The layer talks to it directly; `tauri-driver` is not used: on Linux it only passes requests on to this server.

### Run

```bash
npm run test:shell                          # every scenario, about four minutes
node tests/shell/harness.mjs engine hidden  # a subset
CORE_BIN=/path/to/program npm run test:shell  # another build of the core
```

One line per check, `ok` or `FAIL`. Exit code: 0 when every check passes, 1 when one fails, 2 when the layer cannot run. Results: `<OUT_DIR>/results.json`; each start keeps its files in `<OUT_DIR>/run/<name>/` (`OUT_DIR` defaults to `circuitjs-shell-tests` in the temporary directory).

Do not pipe the output of a script that starts the core by hand under `dbus-run-session` into another command: the daemons of the private bus keep the pipe open. `harness.mjs` gives its children files, so its own output may be piped.

| Scenario | What it checks |
|---|---|
| `engine` | the page loads with no script error, a circuit is drawn, a simulation advances; the software-drawing notice is shown once per profile |
| `profile` | the move of the old profile on prepared scratch homes (`<OUT_DIR>/homes/`): every item the old page saw is stored and the mark set; a start after the state file was lost reports from the mark and keeps later data; after `done` the old profile is not looked for; a failed try is told and its retry replaces; an old profile that does not fit leaves the room free and names the keys left out. Needs `cargo` (it builds `examples/write_old_store.rs`) |
| `window` | the frame's title, what the seam refuses, the navigation guard, the page's own alert, a second window, a help window, refused new windows |
| `hidden` | an agent run in a hidden window takes at most 1.5 times a run in the shown window (SP_DSH_05_01) |
| `close` | close requests: a help window, an unmodified window, the page's prompt with Cancel and Discard; the remembered size |
| `question` | a page that does not answer a close request: scripted answers `wait` and `close`, then the native question itself |
| `starts` | second starts with a link, a file (it opens, linked), other arguments; the link limit; a first start with a link |
| `program` | an engine below the floor is refused; with no session bus every start is a program; two starts at once are one program |
| `files` | the core's file operations and their refusals; Open File, Save and Save As of the page through the two file dialogs (scripted answers); the page's log file, the log operations, the fallback of the log directory; the native file dialogs themselves and `busy` |
| `links` | an address opened with the system's tool and the refused ones; the handler of the application's links on, off, and a failed registration — `xdg-open` and `xdg-mime` are stood in for by scripts on the search path |

The last check, `user.untouched`, compares a digest of the developer's own profile of the program, registry and link handler file before and after the run.

### What the layer cannot reach

The engine gives its automation session the page of the first window only. A scenario sees other windows as frames of the display (title, size, close request) until the windows have endpoints of their own (PL_DSH Phase 7). The display has no window manager: which window a second start brings forward is not checked here.

## The handle

`handle.mjs` states what a scenario may ask of a running application, whatever the shell: data (`pid`, `runtime`, `home`) and calls (`ev`, `A`, `pressKey`, `click`, `openWindow`, `closeWindow`, `chooseFile`, `recordAgentCalls`, `agentCalls`, …). Two launchers build it:

- `launch.mjs` — the core, over WebDriver (`webdriver.mjs`), the shell's operations and the scripted answers of native dialogs. Its `ev` gives the value of a script once the file operations the page began have ended: file work of the page is asynchronous under the core. Run as a program (`launch.mjs wrapper <dir> <home> <display>`, through the script `coreWrapper` writes) it is the application the bridge scenarios of the MCP suite start: it keeps the core running under a session bus of its own and writes the address and the id of its WebDriver session into `<dir>`, and `attachCore(dir)` gives the handle of that program;
- the launcher of `tests/mcp/e2e.mjs` — NW.js, over the debugging protocol and the runtime's own calls.

A scenario of the MCP suite asks the handle and nothing else, so the same scenario can run against either shell; what differs by shell is listed in the specification, §02_11.
