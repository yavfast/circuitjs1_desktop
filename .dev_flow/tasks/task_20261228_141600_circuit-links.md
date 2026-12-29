# Task: Links that open a circuit in the browser and in the desktop application

> **Task ID:** `task_20261228_141600_circuit-links`
> **Created:** 2026-12-28 14:16
> **Last updated:** 2026-12-29 12:25
> **Status:** `done`
> **Contributors:** `main`
> **Autonomy:** `checkpoints`

## Current Work Item

| Field | Value |
|-------|-------|
| **Document** | [platform-bridge.sp.md](../../docs/platform-bridge.sp.md) §02_08, §02_09; [document-model.sp.md](../../docs/document-model.sp.md) §02_09; [import-export-ui.sp.md](../../docs/import-export-ui.sp.md) §02_01; [menus-actions.sp.md](../../docs/menus-actions.sp.md) §02_07 |
| **Pipeline phase** | `commit` |
| **Traceable ID** | SP_PLT, SP_DOC, SP_IEU, SP_MEN |


## Intent

- **Goal (why):** the developer wants to open a needed circuit by a link, in the browser or in the application
- **Target state:** «Продовжуй 1 та 2» — 1: the circuit of a link opens in a new tab beside the saved ones; 2: `circuitjs1://` opens a circuit in the application
- **Expected result:** both work with other tabs open; nothing that was open is lost

## Subtasks

### Subtask: Links
> Author: `main` — Created: 14:16 — Last updated: 2026-12-29 12:25 — Status: `done`

**Findings (measured, NW.js 0.123.0 SDK, Xvfb):**
- `CirSim.init` ignores the circuit of the address when `restoreSession()` returned true
- a second start sends `open` to every window: an array with one string, the whole command line; items with spaces in double quotes, `"` as `\"`
- every window, also one opened with `new_instance`, sees the arguments of the first start in `nw.App.argv`
- a link of 31 KB arrives; with 40 KB the running program is killed (SIGKILL) and a new one starts
- after a reload `performance` gives the navigation type `reload`; a Web Lock is held by one window
- the name of a subcircuit reaches `setHTML` through `CheckboxMenuItem`: a circuit with the name `<img src=x onerror=…>` ran a script when a menu was opened (headless Chromium, `target/site`)
- a file opens by command already: `mcp/bridge/bin/circuitjs-mcp.js launch <file> --app <program>`, 6.2 s with a start, 0.9 s into the running program (packaged build, Xvfb); the program itself reads no arguments

- the default circuit came over the circuit of a link at the first start of a new profile: it arrives by two requests and was read without a look at the active tab; fixed in `CircuitLoader`
- `xdg-open` outside a desktop environment does not read the quotes of `Exec`; `gio open` and `kde-open` do

**Review Rounds:**

| Round | Baseline | Mode, level | Result | Carry-over |
|-------|----------|-------------|--------|------------|
| 1 | `1bce9c59802188fbb9085fc79f01ff0c8239d24a` | full, standard: new input from outside, several modules | FAIL: 1 must, 5 should, 3 prefer | B1 (must): a broken `%` escape in a link is an uncaught exception, the web version does not start; fix: catch in `QueryParameters` |
| 2 | `9d5900d9736e62e81bcef88546016d0c4c3dcdb9` | full, standard, scope delta | WARNINGS: 0 must, 0 should, 2 prefer | none |
| 2 confirm | `6f082264498401c2927ddfc009bd603155d5e319` | confirm, main context (2026-12-29): the two fixes made after round 2 and their checks | PASS | none |

**Fix records (round 1):**
- B1 `QueryParameters.decode` keeps the raw value; the message comes from `CirSim.openLinkCircuit` (SP_DOC_02_09)
- W1 `CircuitLoader.isLoading`, used by `DocumentManager.isActiveBlank`; an example that arrives into a tab with elements is dropped (SP_DOC_02_09)
- W2 `LinkHandler.quote`: quotes only for reserved characters (SP_PLT_02_09)
- W3 `DesktopOpen.openLink` sets `running` in both cases (SP_PLT_02_08)
- W4 `circuitjs.html` keeps second starts from the beginning of the page, `DesktopOpen.listen` takes them (SP_PLT_02_08)
- W5 the last mentions of the short URL are removed from documents and locale files
- W6 the session is saved when an example arrives (SP_DOC_02_09)
- W7 `hideInfoBox` goes to the document of the link (`CirSim.init`)
- W8 checks added to `start_link`: brokenEscape, lateExample with a file, lateExampleKeepsWork, stoppedInBlankTab, entryStarts, linkWhileStarting
- round 2, P1: a dropped example no longer leaves its name on the tab and the window (`CircuitLoader.loadFileFromURL`); P2: `hideInfoBox` holds after a reload too (`CirSim.init`)
- Spotted: scope names in the menu "Add to Existing Scope" were escaped twice; `MenuManager.composeSelectScopeMenu` (SP_MEN_02_07)

**Decisions (executor):**
- an address of the own web version on this computer, with `ctz`, given as an argument is read as a link (the developer asked about addresses of a local server); no `GET /open` on the server in the application: a web page could call it without a question to the user, and it needs a running program and its port
- one lock decides which window answers; no choice by focus
- relative paths on the command line are ignored
- `text/plain` is not claimed; `.txt` opens through "Open with"
- a link carries `ctz`, `cct`, `running` only

**Decisions (developer):**
- no links to falstad.com: «Підтримку посилання на falstad.com можна прибрати з цього проєкту, бо формати файлів вже розійшлися». Export As Link gives a link to this program; the dead short-URL code goes with it; `links.html` loses its falstad.com links

**Decisions (developer, accepted at the design sign-off, 14:37):**
- the program takes over the scheme by a check item in Options, not by itself at start
- the escape of names in menus is part of this task

**Progress:**
- [x] Research and probes
- [x] Concept and specifications
- [x] Design sign-off (14:37)
- [x] Code
- [x] Tests: unit (split of the command line), live scenarios, NW.js on a virtual display
- [x] Review by a clean subagent (two rounds)
- [x] Commit sign-off — 2026-12-29 12:25: «Два коміти (Recommended)» — this task first, as a commit of its own; no push

**Files:** `CirSim`, `DocumentManager`, `LoadFile`, `ActionManager`, `MenuManager`, `CheckboxMenuItem`, `TabBarPanel`, `ExportAsUrlDialog`, new `DesktopOpen` and `LinkHandler`, `war/scripts/open-link.sh`, locale files, tests, `.dev_flow/cache/resonant-receiver/links.html`
