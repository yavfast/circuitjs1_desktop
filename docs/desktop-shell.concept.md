# Desktop Shell: a native core around the page  {#C_DSH}

> **Code:** C_DSH
> **Status:** active
> **Created:** 2026-12-29
> **Updated:** 2026-12-30
> **Author:** main
> **Owner:** app-shell maintainers (desktop runtime integration)
> **Complexity:** high — a second toolchain, a native core to keep, and a rewritten MCP server
> **Criticality:** supporting
>
> **Depends on:** [C_PLT](./platform-bridge.concept.md) (build variants), [C_AGA](./agent-api.concept.md) (the operations the server projects), [C_MCP](./mcp-server.concept.md) and [C_MCB](./mcp-bridge.concept.md) (endpoint and registry contracts), [C_FBR](./browser-file-bridge.concept.md) (files), [C_LOG](./session-logging.concept.md) (log file), [C_MEN](./menus-actions.concept.md) (windows, links)
> **Used by:** —
> **Spike:** [desktop-runtime.spike.md](./desktop-runtime.spike.md), [desktop-shell.spike.md](./desktop-shell.spike.md); engine speed probe of 2026-12-29 ([DEC_04](#C_DSH_DEC_04)); [tauri-migration.spike.md](./tauri-migration.spike.md) — a prototype built and run on 2026-12-29; its findings stand in [§3.10](#C_DSH_03_10) and in the decisions
> **Specification:** [desktop-shell.sp.md](./desktop-shell.sp.md)
> **Plan:** [desktop-shell.plan.md](./desktop-shell.plan.md)
>
> The desktop application runs on Tauri 2, which replaced NW.js on 2026-12-30: the compiled page is shown by the browser engine of the operating system, and a small native core beside it does what a page cannot do — files, windows, links from outside, the MCP server. Read this concept before changing how the desktop variant is built, started, tested or packaged, or where the MCP server lives. It defines the parts, the seam between page and core, the move of user data, the acceptance that ended the life of the NW.js variant, and what the shell keeps ready for clients of the local network.

## Contents

- [1. Philosophy](#C_DSH_01) — why the shell changes, the four goals, what stays fixed, what this concept is and is not
- [2. Domain Model](#C_DSH_02) — page, core, core server, engine, shell operations, windows, endpoints, and how a request travels
- [3. Mechanisms](#C_DSH_03) — the seam, windows and starts, the MCP server in the core, what may move into the core, user data, packaging, testing, acceptance, the seam for clients of the local network
- [4. Integration Points](#C_DSH_04) — the concepts this one rewrites when it becomes active, and what it exposes
- [5. Design Decisions](#C_DSH_DEC) — eight decisions of the developer, one of the agent, and one the developer delegated to the agent

## 1. Philosophy  {#C_DSH_01}

### 1.1. Core Principle  {#C_DSH_01_01}

The desktop application is the same compiled page as the web variant, plus a **native core**. The page is drawn by the engine that the operating system already has; the core is a small program that owns the windows and gives the page the few things a page cannot do alone.

The change serves four goals, named by the developer (2026-12-29):

| # | Goal | What it means here |
|---|------|--------------------|
| G1 | A small package | No browser engine is shipped. A system package of the prototype is 4.7 MB; the NW.js package was 211 MB |
| G2 | Independence from NW.js | The engine is updated by the operating system, and the shell has a larger project behind it |
| G3 | Windows and macOS | One shell and one packaging tool reach the other systems when they are needed |
| G4 | Functions in the core | Work that a page does badly or cannot do may live in the native core |

### 1.2. Design Constraints  {#C_DSH_01_02}

- **The page stays a complete web application.** The web variant of [C_PLT §3.4](./platform-bridge.concept.md#C_PLT_03_04) keeps working in a plain browser with no core. Both variants hold the same compiled page.
- **The page asks, the core does.** The page has no general access to the machine. It reaches the core only through named shell operations ([§3.1](#C_DSH_03_01)).
- **The server part belongs to the core.** Whatever the application offers over the network is offered by the core itself — no helper program and no second runtime beside it (the developer, 2026-12-29: «Серверна частина повинна бути частиною застосунку на rust»).
- **The engine is the system's.** Its version differs from user to user and is not the project's to update.

| System | Engine | Family |
|--------|--------|--------|
| Linux | WebKitGTK | WebKit |
| macOS | WKWebView | WebKit |
| Windows | WebView2 | Chromium |

- **Linux x64 is the one desktop target.** It is the only target built and accepted, as [C_PLT §3.4](./platform-bridge.concept.md#C_PLT_03_04) says. G3 is met by the choice of shell; a build for another system is a later task with its own acceptance.
- **The web variant needs no native toolchain.** Building and testing the page does not require the compiler of the core.
- **Rollback.** The NW.js variant stayed buildable until the acceptance of [§3.8](#C_DSH_03_08); since its removal on 2026-12-30 the way back is the project history. The shell reads the old profile and never writes to it ([§3.5](#C_DSH_03_05)), so an NW.js application of an older release still opens its own data.
- **Maintenance.** The app-shell maintainers keep the core. It is the first native code of the project, and it is kept small on purpose ([§3.4](#C_DSH_03_04)).
- **Access.** The concept needs no credential and no privileged resource.

**This concept IS:** the parts of the desktop application, the seam between page and core, windows and starts, the place of the MCP server, the move of user data, packaging, how the shell is tested, and the acceptance that removes NW.js.

**This concept IS NOT:** the tools and results of the MCP server ([C_MCP §3.4](./mcp-server.concept.md#C_MCP_03_04) keeps them), the Agent API, the simulator, a build for Windows or macOS, an application for a mobile device, or a client of the local network — for the last one it holds the seam of [§3.10](#C_DSH_03_10) and nothing more ([DEC_09](#C_DSH_DEC_09)).

**What already exists.** The choice of the runtime is in [C_PLT §3.3](./platform-bridge.concept.md#C_PLT_03_03), links and files from outside in [C_PLT §3.5](./platform-bridge.concept.md#C_PLT_03_05), the hosting of the MCP server in [C_MCP §3.1–3.3](./mcp-server.concept.md#C_MCP_03_01). They described the NW.js application until the acceptance and now refer to this concept. A new concept was needed, not an extension of C_PLT: the shell becomes a module with code of its own, and C_PLT is a leaf utility concept. The two spikes rejected a system-webview shell for two reasons; [DEC_01](#C_DSH_DEC_01) says what changed. A prototype of the new shell was built and run on the development machine ([tauri-migration.spike.md](./tauri-migration.spike.md)); where this concept says "prototype", it means that one.

## 2. Domain Model  {#C_DSH_02}

### 2.1. Key Entities  {#C_DSH_02_01}

| Entity | Role |
|--------|------|
| **Page** | The compiled application: editor, simulator, Agent API. The same in both variants |
| **Engine** | The system's browser engine that draws the page and runs its code |
| **Native core** | One program per user session. Owns the windows, the files, the log file, the core server, the links from outside |
| **Core server** | The one part of the core that listens on the network. It holds the endpoint of every window |
| **Shell operation** | A named request of the page of a window to the core, answered later with a result or a refusal |
| **Core event** | A message of the core to one page: a circuit to open, a request to close, an agent call |
| **Window** | One page in one frame. Each window has its own documents and its own simulator, and a name the core addresses it by |
| **Endpoint** | The MCP address of one window ([C_MCP §2.1](./mcp-server.concept.md#C_MCP_02_01)) |
| **Agent relay** | The path that carries one Agent API call from the core into the page of a named window and its answer back |
| **Network client** | Planned, not built here: a browser on another device of the local network that reaches the core server ([§3.10](#C_DSH_03_10)) |
| **Old profile** | The data the NW.js application left on the machine: settings, stored models, the open circuits |
| **Acceptance list** | The checks the developer accepted the new shell by before NW.js was removed ([§3.8](#C_DSH_03_08)) |

```
   Agent host, bridge                       Network client (planned)
        │ HTTP, this machine                      ┆ HTTP, local network
  ┌─────▼─────────────────────────────────────────▼──────┐
  │  Core server: one endpoint per window                │
  │ ─ ─ ─ ─ ─ ─ ─ ─ ─ ─ ─ ─ ─ ─ ─ ─ ─ ─ ─ ─ ─ ─ ─ ─ ─ ─  │   one program
  │  Native core: windows · files · log · links          │
  └───▲──────────┬───────────────▲──────────┬────────────┘
      │ shell    │ core          │ shell    │ core
      │ operation│ event         │ operation│ event
  ┌───┴──────────▼────┐     ┌────┴──────────▼────┐
  │  Window 1: Page   │     │  Window 2: Page    │     Engine of the system
  │  editor·simulator │     │  editor·simulator  │     draws every page
  │  Agent API        │     │  Agent API         │
  └───────────────────┘     └────────────────────┘
```

### 2.2. Data Flows  {#C_DSH_02_02}

```
Save      Page ──"write this text to this path"──► Core ──► file ──► result ──► Page
Agent     Agent host ──HTTP──► Core server: endpoint of a window ──► protocol, tool, checks ──► Agent relay ──► Page: Agent API ──► answer ──► host
Link      System ──second start with a link──► running Core ──► picks a window ──► core event "open this circuit"
Close     User closes a window ──► Core ──► core event "may I close?" ──► Page answers or prompts ──► Core closes or keeps
```

## 3. Mechanisms  {#C_DSH_03}

### 3.1. Shell operations  {#C_DSH_03_01}

Every place of the page that needs the desktop goes through one seam with two answers behind it: the native core, and "not available" in a plain browser. The page code above the seam does not know which one answers. Until the acceptance a third answer, the NW.js runtime, stood behind the same seam; the last column of the table says what each group was there.

| Group | Operations | Under NW.js, before the seam |
|-------|-----------|-------|
| Files | look at a path, read, write with a check that the file did not change, choose a path to open or to save | file access of the embedded runtime, in the page |
| Log | append to the log file, write a log file whole | the same |
| Windows | open a new window, close this window, answer a request to close it, set the title | runtime window calls |
| Links | open an address in the system browser; register and release the link scheme of [C_PLT §3.5](./platform-bridge.concept.md#C_PLT_03_05) | runtime shell call; a system command started from the page |
| Application | the first call of a page: the version and the name of the application, and what the core tells a page at its start | the runtime's manifest |
| Agent endpoint and relay | start the endpoint of this window with the user's server settings, read its state, answer an agent call that the core delivered | — (the server starts in the page and calls the Agent API directly) |
| User data | report the one-time move of the old profile ([§3.5](#C_DSH_03_05)) as done | — |

- **Operations answer later.** The page continues when the answer arrives ([DEC_05](#C_DSH_DEC_05)).
- **Only the page of a window may ask.** The core gives shell operations to the pages it opened itself. A page that reached a browser any other way is a web variant and gets "not available".
- **Plain data in, plain data out.** An operation takes and returns values that can travel as a message; it never hands the page an object of the core. The same operations can then be carried another way ([§3.10](#C_DSH_03_10)).
- **A short, fixed list.** The core accepts the operations of this table and nothing else. A file operation of the user takes any file the user names, as Open and Save do today; a file action of an agent keeps its bound to circuit files, and the core checks that bound itself ([SP_DSH DEC_03](./desktop-shell.sp.md#SP_DSH_DEC_03)).
- **Help pages use the same seam.** Their links to external sites go through the "open an address" operation, not through runtime calls written into each page.

### 3.2. Windows and starts  {#C_DSH_03_02}

- **One program, several windows** ([DEC_06](#C_DSH_DEC_06)). "New window" opens another window of the running program. Each window keeps a page of its own, and where the engine gives each page its own process, a page that hangs does not stop the others.
- **A second start hands over.** It passes its arguments — a link or a file path — to the running program and ends. The core picks the window that answers and sends it one core event; the page no longer has to agree among windows on who answers.
- **The page decides about closing.** The core asks the page before a window closes; the page shows its own unsaved-changes prompt and answers.
- **What a window keeps.** The size of the window returns at the next start, and the help links of the page open windows of the program, as they do today.
- **A link opens a circuit and nothing else.** The rules of [C_PLT §3.5](./platform-bridge.concept.md#C_PLT_03_05) stand. The length limit that guarded NW.js is what senders of links were promised; it was measured again for the new shell and stays ([SP_DSH §05_04](./desktop-shell.sp.md#SP_DSH_05_04)).

### 3.3. The MCP server in the core  {#C_DSH_03_03}

The MCP server leaves the page and is written again as a part of the core ([DEC_03](#C_DSH_DEC_03)).

- **In the core:** the core server — listening, the `Origin` check, the protocol, the catalogue of tools and resources with their schemas, argument checks, result shaping, the instance registry.
- **In the page:** the Agent API, with its contracts unchanged in what they take and return. Its two file contracts answer later, as every shell operation does ([DEC_05](#C_DSH_DEC_05)). It stays free of any transport ([C_AGA](./agent-api.concept.md)).
- **Between them:** the agent relay. A tool that reaches the simulator sends one agent call to the page of its window and waits for the answer. The prototype carried import, run control, time and export this way; one call took about 33 ms from the request to the answer.
- **Loopback unless set.** The core server listens on the local machine only; reaching it from the private network is the explicit setting of [C_MCP DEC_02](./mcp-server.concept.md#C_MCP_DEC_02), unchanged.
- **One endpoint per window.** The contract of [C_MCP DEC_01](./mcp-server.concept.md#C_MCP_DEC_01) stays: every application window is reachable at its own port, and the registry lists them. Several records now share one process, so a record is told apart by its window, not by its process.
- **The same surface for agents.** Tool names, arguments, results and resources do not change with the shell; the end-to-end tests written for the server that ran in the page are the reference the core's server is held against ([§3.7](#C_DSH_03_07)).
- **File work runs in the core.** The file system part of an agent's file action — the path rule, reading, writing — is done by the core; the page checks the content, as it does for the user's Open and Save, and asks for files through the same shell operations.

### 3.4. What may move into the core  {#C_DSH_03_04}

G4 is bounded by one rule: **a function moves into the core when a page cannot do it, or when the web variant does not need it.** A function that both variants need stays in the page, so that it exists once.

- **Moved by this concept:** files by path, the log file, windows, the link scheme, the MCP server.
- **Not moved:** the simulator, the editor, the file formats, the Agent API.
- **Later candidates** are not designed here. A candidate returns with a measured need that the page cannot meet, and with the cost of keeping two implementations equal named beside it.

### 3.5. User data moves once  {#C_DSH_03_05}

Settings, stored subcircuit models and the open circuits live in the page's storage, and that storage belongs to the address the page is loaded from. The new shell loads the page from another address, so it starts empty.

- **One move.** At its first start the new shell takes over the data of the old profile, and the user is not asked to do anything. An item the new store has no room for is not moved: it remains in the old profile's folder, and the user is told which ([DEC_10](#C_DSH_DEC_10)). The new store is taken to hold less text outside Latin than the old one: its bound was measured, the old one's was not.
- **Read only.** The old profile is never changed.
- **Not twice.** After the move the new store is the only one in use; a later start does not read the old profile again.
- **How the data is read:** the core reads a copy of the old store itself ([DEC_08](#C_DSH_DEC_08), [SP_DSH §02_08](./desktop-shell.sp.md#SP_DSH_02_08)).

### 3.6. Packaging and the engine  {#C_DSH_03_06}

- **System packages and a plain archive** ([DEC_04](#C_DSH_DEC_04)). They hold the application and the core and depend on the system's engine. No package carries an engine. The page travels inside the program: a window takes it from there, not from a folder beside the program and not from the core server.
- **A named oldest engine.** The specification names the oldest engine version the application is accepted with. On an older or missing engine the program says so at start and does not open a broken window.
- **No network.** The application starts and works with no network, as before.
- **One place per version.** The shell version is named in one place, as [C_PLT §3.4](./platform-bridge.concept.md#C_PLT_03_04) asks for the compiler and the runtime.

### 3.7. Testing  {#C_DSH_03_07}

The live tests drive the page through the debugging protocol of Chromium, which the Linux engine does not speak. The tests split by what they check ([DEC_07](#C_DSH_DEC_07)):

| Layer | Runs in | Checks |
|-------|---------|--------|
| Page | headless Chromium, the web variant | editor, simulator, formats, Agent API — as today |
| Shell | the packaged application on a virtual display, driven through the engine's standard automation interface and through MCP | files, windows, starts, links, the MCP server |
| Engine | the same packaged application | a short set: the page loads, draws, runs a circuit. Printing and sound are checked by hand in the acceptance (A5): automation cannot see their effect |

"What is tested is what is shipped" of [C_PLT §3.4](./platform-bridge.concept.md#C_PLT_03_04) keeps holding for the compiled page; for the engine it is replaced by the engine layer.

### 3.8. Acceptance and the end of NW.js  {#C_DSH_03_08}

Both shells existed side by side until the acceptance list on Linux x64 was decided on ([DEC_02](#C_DSH_DEC_02)):

| # | Check |
|---|-------|
| A1 | Drawing and simulation speed on a real display with a GPU, measured with the probe of [DEC_04](#C_DSH_DEC_04), are not below those of the bare engine on the same day by more than a tenth; a circuit below that is reported, and the developer decides on it |
| A2 | Open, Save, Save As with the native dialogs; a changed file is not overwritten unasked; the log file is written |
| A3 | The MCP end-to-end tests pass against the new server: what an agent sees is the same under both shells; what differs — how a test drives the application, one process for several windows, and the few checks only one shell can make — is named in the specification, and nothing else differs |
| A4 | A second window; a second start with a link and with a file; the unsaved-changes prompt |
| A5 | External links, printing, clipboard, sound |
| A6 | The data of an old profile is there after the first start, and the NW.js application still opens that profile |
| A7 | The application starts with no network; the package size is recorded |
| A8 | An agent call is answered, and a running simulation goes on, while the window is minimised or covered |

A5, A6 and A8 hold what the prototype did not exercise: printing, sound, the old profile, a hidden window.

The rule: when the list passes, the NW.js variant is removed in one step — its packaging, its dependency, the NW.js answer behind the seam, and the server that runs in the page — and [C_PLT §3.3–3.5](./platform-bridge.concept.md#C_PLT_03_03) and [C_MCP §3.1–3.3](./mcp-server.concept.md#C_MCP_03_01) are rewritten in the same step.

**Carried out on 2026-12-30.** The developer accepted the list as it stood: A3 and A7 had passed, A6 with a scratch profile, and the rows and steps that need a desktop and a hand — A1, A5, parts of A2, A4 and A8 — stay the developer's to run ([PL_DSH Phase 11](./desktop-shell.plan.md#PL_DSH_P11)). The removal followed in one step ([PL_DSH Phase 12](./desktop-shell.plan.md#PL_DSH_P12)); the Tauri shell is the only desktop runtime.

### 3.9. Edge Cases  {#C_DSH_03_09}

| Case | Behaviour |
|------|-----------|
| The engine is missing or older than the named version | A message at start names what to install; no window opens |
| The engine draws without a GPU | The application works, slowly; the specification says how the user is told |
| The page of one window stops answering | Its endpoint answers agent calls with an error after a time limit; other windows go on |
| The base port is taken | The next free port, as in [C_MCP §3.2](./mcp-server.concept.md#C_MCP_03_02) |
| The move of user data fails | The application starts with empty settings, tells the user, leaves the old profile alone and tries the move again at the next start; the old data then replaces what the empty start stored by itself |
| A fractional display scale | The Linux engine draws at a whole scale: in the probe the canvas held 2.56 times the pixels of Chromium's. Speed is accepted at that size (A1) |
| Sound needs system media components that are absent | The application runs without sound and logs it |
| The core server cannot listen | The windows open and work: a window does not depend on the server. Agents cannot connect, and the log says why |

### 3.10. The seam for clients of the local network  {#C_DSH_03_10}

The developer plans clients of the local network: a phone or a tablet that opens the application in its browser from the desktop machine, and agents on another machine. This migration does not build them ([DEC_09](#C_DSH_DEC_09)). It shapes the shell so that they need no second server and no change of the seam of [§3.1](#C_DSH_03_01).

| Planned use | What the shell already gives | What its own concept decides |
|-------------|------------------------------|------------------------------|
| Own circuits on the device | The core carries the page and can hand it out; a browser that takes it runs the web variant (prototype: a browser with a phone's identity loaded the page from the core over the network address and simulated) | Whether and at which address the page is offered |
| Files of the desktop machine | File operations are named requests with plain data ([§3.1](#C_DSH_03_01)) | The carrier of these requests over the network; which folders a client sees |
| A circuit shared with a desktop window | The agent relay reaches the page of any window by the window's name | How two pages keep one circuit |
| Agents from the network | The listening address setting of [C_MCP DEC_02](./mcp-server.concept.md#C_MCP_DEC_02) | — |

Rules that hold from this migration on:

- **One server.** Everything the application offers over the network is offered by the core server. A later use adds requests to it; it does not add a server.
- **A page from the network is a web variant.** It has no shell operations ([§3.1](#C_DSH_03_01)). What such a page may ask of the core is a request of the core server, named by the concept that adds it.
- **Nothing new is open.** Until that concept exists, the core server answers MCP and nothing else, and listens as [§3.3](#C_DSH_03_03) says.

## 4. Integration Points  {#C_DSH_04}

### 4.1. Dependencies  {#C_DSH_04_01}

- [C_PLT](./platform-bridge.concept.md) — §3.3–3.5 were rewritten at the removal of NW.js: the desktop variant of §3.4 is this shell.
- [C_MCP](./mcp-server.concept.md) — §3.4 (tools, shaping) is the contract the new server keeps; §3.1–3.3 were rewritten at the removal of NW.js, and its DEC_03 (protocol layer for the embedded runtime) is marked superseded.
- [C_MCB](./mcp-bridge.concept.md) — reads the registry; a record per window in one process must stay readable for it.
- [C_AGA](./agent-api.concept.md) — reached through the agent relay; unchanged except the timing of its two file contracts ([DEC_05](#C_DSH_DEC_05)).
- [C_FBR](./browser-file-bridge.concept.md), [C_LOG](./session-logging.concept.md), [C_MEN](./menus-actions.concept.md), [C_APE](./app-entrypoint.concept.md) — their runtime calls move behind the seam.
- The engine of the system and the Tauri 2 shell.

### 4.2. API Surface  {#C_DSH_04_02}

- **To the page:** the shell operations of [§3.1](#C_DSH_03_01) and the core events (open a circuit, close request, agent call).
- **To agent hosts, the bridge and the command-line client:** the endpoint and the registry of C_MCP, unchanged in form.
- **To the system:** the link scheme and the file arguments of C_PLT §3.5.
- **To the build:** a third step beside "compile the page" and "package": build the core. The first build of the prototype took eight minutes on the development machine.
- **To a later client of the local network:** the core server and the rules of [§3.10](#C_DSH_03_10).

## 5. Design Decisions  {#C_DSH_DEC}

### DEC_01 — Which shell carries the desktop application?  {#C_DSH_DEC_01}

> **Status:** resolved
> **Date:** 2026-12-29
> **Decision owner:** developer
> **Level:** concept

**Question:** Does the desktop application stay on NW.js or move to another shell, and to which?

**Options considered:**
| Option | Consequence |
|--------|-------------|
| A — keep NW.js, trim the package | 144 MB download; nothing else changes; the engine stays the project's to update |
| B — a helper program plus the user's installed Chromium-family browser | A few MB; needs such a browser on the machine; the application-window mode carries no promise from its vendor |
| C — Electron | About 0.6 of the NW.js size; a restructuring of the same order as D |
| D — Tauri 2 on the system's engine | A few MB; a native core in a new language for the project; a WebKit engine on Linux and macOS |

**Decision:** D — the developer's request «міграція на Tauri2», with the goals G1–G4.
**Rationale:** D is the only option that meets G1, G2 and G3 together and gives G4 a place. The spikes rejected it for two reasons: no measured drawing speed on WebKitGTK, and an MCP server that needs a server-side runtime in the page. The first is measured now ([DEC_04](#C_DSH_DEC_04)); the second is removed by [DEC_03](#C_DSH_DEC_03). The prototype then showed the unchanged page running under the shell with no script error: four of the five probe circuits within 5 % of the bare engine and the fifth 16 % lower, in one run each.
**Rejected because:**
- A — misses G1 and G2.
- B — recommended by [desktop-shell.spike.md](./desktop-shell.spike.md); gives no native core (G4) and depends on a browser the user may not have.
- C — misses G1.

### DEC_02 — Does the new shell replace NW.js?  {#C_DSH_DEC_02}

> **Status:** resolved
> **Date:** 2026-12-29
> **Decision owner:** developer
> **Level:** concept

**Question:** Is there one desktop edition or two?

**Options considered:**
| Option | Consequence |
|--------|-------------|
| A — replace after acceptance | Both shells until the acceptance list passes, then one |
| B — two editions for good | Works on any machine; two shells and two sets of shell tests to keep |
| C — replace at once | Least code; no way back while the new shell is unproven |

**Decision:** A — «Замінює після приймання».
**Rationale:** One edition to keep, with a way back for as long as it is needed.
**Rejected because:**
- B — doubles the upkeep that G2 is meant to reduce.
- C — leaves no rollback.

### DEC_03 — Where does the MCP server live?  {#C_DSH_DEC_03}

> **Status:** resolved
> **Date:** 2026-12-29
> **Decision owner:** developer
> **Level:** concept

**Question:** A page cannot listen on a port; which part serves MCP?

**Options considered:**
| Option | Consequence |
|--------|-------------|
| A — the server stays in the page; the core holds the port and passes requests | The server code is kept; the core stays thin |
| B — the unchanged server in a bundled server-side runtime beside the core | No rewrite; 30–90 MB more, against G1 |
| C — the server is written again in the core | A full rewrite; the page loses the server; G4 is met by the largest candidate |

**Decision:** C — «Переписати на Rust».
**Rationale:** The developer's choice, in line with G4. The agent recommended A for the smaller change.
**Rejected because:**
- A — keeps server code in the page that the web variant does not use.
- B — gives up the small package.

**Consequences accepted:** every tool that reaches the simulator pays one hop through the agent relay; the tool catalogue and result shaping exist again in the language of the core and are held to the present end-to-end tests; C_MCP DEC_03 loses its subject.

### DEC_04 — Which engine does a Linux user get?  {#C_DSH_DEC_04}

> **Status:** resolved
> **Date:** 2026-12-29
> **Decision owner:** developer
> **Level:** concept

**Question:** The same engine for everyone, or a small download?

**Options considered:**
| Option | Consequence |
|--------|-------------|
| A — the system's WebKitGTK | A few MB; the engine version differs per user and is updated by the distribution |
| B — one file that carries its own WebKitGTK | About 80–100 MB (estimate, not measured); one engine for everyone, the project's to update |
| C — both | Two formats to check |

**Decision:** A — «Системний WebKitGTK».
**Rationale:** G1 and G2. The fear behind the spikes' rejection — slow canvas drawing — was measured on one machine and not found:

| Circuit | Chromium 159: frames/s | WebKitGTK 2.54.5: frames/s | Solver steps/s, Chromium / WebKitGTK |
|---------|------------------------|-----------------------------|---------------------------------------|
| `lrc` | 56.8 | 47.4 | 1663 / 1661 |
| `555square` | 62.5 | 46.7 | 831 / 829 |
| `alu74181` | 60.9 | 44.9 | 61 / 51 |
| `multiplier4` | 62.6 | 46.7 | 188 / 189 |
| `qam-256` | 19.6 | 27.0 | 290 / 299 |

Conditions: the built page from a loopback server, a 1200×800 window on a real Wayland display, Intel HD Graphics 520, 4 s of free run after 2 s of warm-up, one run each. Chromium drew a 1500×877 canvas (scale 1.25), WebKitGTK a 2400×1404 one (scale 2). Scripts and results: [.dev_flow/cache/engine-speed-probe/](../.dev_flow/cache/engine-speed-probe/README.md).

**Rejected because:**
- B — the project would update an engine again.
- C — a second format with no user asking for it.

**Not covered by the measurement:** a machine with no GPU, other GPU vendors, older WebKitGTK versions, macOS. A1 of the acceptance list repeats the measurement in the packaged application.

### DEC_05 — Do shell operations answer at once or later?  {#C_DSH_DEC_05}

> **Status:** resolved (agent)
> **Date:** 2026-12-29
> **Decision owner:** agent (ConceptAuthor)
> **Level:** specification

**Question:** File operations return their result at once today and have six callers; the core answers by message.

**Options considered:**
| Option | Consequence |
|--------|-------------|
| A — operations answer later; the callers continue on the answer | The six callers are reworked once; the same form on every engine. The file contracts of the Agent API (`openFile`, `saveFile`) answer later too, which a script that calls them and reads the result at once will see |
| B — the page waits for the core inside the call | The callers stay; needs a request to the core that blocks the page |

**Decision:** A.
**Rationale:** One form that does not depend on engine behaviour, and G3 means three engines.
**Rejected because:** B — the shell gives the page no request that waits: its documentation names none, and the prototype found none.

### DEC_06 — One program with several windows, or a program per window?  {#C_DSH_DEC_06}

> **Status:** resolved
> **Date:** 2026-12-29
> **Decision owner:** developer
> **Level:** concept

**Question:** "New window" starts a separate program today; what does it do in the new shell?

**Options considered:**
| Option | Consequence |
|--------|-------------|
| A — one program, several windows | One core holds every endpoint and receives every second start; a failure of the core closes all windows |
| B — a program per window | As today; links from outside need an agreement among programs on who answers; several cores in memory |

**Decision:** A — «Одна програма».
**Rationale:** It removes the agreement among windows that C_PLT §3.5 needs today and fits how the shell hands a second start to the running program. Pages stay apart where the engine gives each its own process. In the prototype a second window opened by the core held a page of its own, and the core reached each page by the name of its window; on Linux each page ran in its own process of 0.31–0.35 GB.
**Rejected because:** B — keeps the hardest part of the present design for no gain a user sees.

### DEC_07 — What do the live tests run on?  {#C_DSH_DEC_07}

> **Status:** resolved
> **Date:** 2026-12-29
> **Decision owner:** developer
> **Level:** concept

**Question:** The live tests need Chromium's debugging protocol; the shipped Linux engine has none.

**Options considered:**
| Option | Consequence |
|--------|-------------|
| A — page tests stay on headless Chromium; shell and engine layers run in the packaged application | The large test set is untouched; page behaviour that differs between engines is caught only by the short engine layer |
| B — all live tests move to the shipped engine | Tests what users run; the whole harness is rewritten for another automation interface |

**Decision:** A — «Chromium + шари».
**Rationale:** The page logic is engine-neutral code compiled once; the risk that is new sits in the shell and in drawing, and the two new layers cover it.
**Rejected because:** B — a rewrite of the largest test asset of the project before any defect shows the need.

### DEC_08 — How does the new shell read the old profile?  {#C_DSH_DEC_08}

> **Status:** resolved
> **Date:** 2026-12-29
> **Decision owner:** developer
> **Level:** concept

**Question:** The old data sits in the storage format of the NW.js engine.

**Options considered:**
| Option | Consequence |
|--------|-------------|
| A — the core reads the old store directly | Works for every user at the first start; depends on reading a foreign storage format |
| B — the NW.js application writes its data to a plain file that the new shell reads | A simple format; only users who ran that last NW.js version carry their data over |

**Decision:** A — «Ядро читає копію».
**Rationale:** The trial read of a real profile of NW.js 0.123.0 returned every key unchanged, in three states of the store, the last with a table file ([SP_DSH DEC_01](./desktop-shell.sp.md#SP_DSH_DEC_01)).
**Rejected because:** B — it leaves out every user who does not start one last NW.js release first.
**Resolution trigger:** the design sign-off.

### DEC_09 — Does this migration build the client of the local network?  {#C_DSH_DEC_09}

> **Status:** resolved
> **Date:** 2026-12-29
> **Decision owner:** developer
> **Level:** concept

**Question:** The developer plans clients on mobile devices of the local network; the prototype showed a browser of the network working with a page taken from the core. Is that client part of the migration?

**Options considered:**
| Option | Consequence |
|--------|-------------|
| A — the seam only | The shell keeps one server and the rules of §3.10; the client gets a concept of its own after the acceptance. The migration does not wait for it |
| B — part of the migration | The client is designed here and joins the acceptance list; NW.js stays until it works |
| C — a concept of its own now | Two designs at once, the second resting on a shell that is not accepted yet |

**Decision:** A — «Лише шов». The planned uses are all four of §3.10 — own circuits, files of the desktop machine, a circuit shared with a window, agents from the network: «Це поки все у todo, але передбачити таку можливість».
**Rationale:** None of the four uses is needed to replace NW.js, and each needs decisions of its own: what is offered to the network, by which carrier, and how the server is protected beyond the local machine.
**Rejected because:**
- B — ties the removal of NW.js to a function the present application does not have.
- C — designs against a shell that has not passed its acceptance.

**Return:** the todo `TD_20261229_100700_network-clients`, after the acceptance of [§3.8](#C_DSH_03_08) or on the developer's request.

### DEC_10 — Which items are left out when the old profile does not fit the new store?  {#C_DSH_DEC_10}

> **Status:** resolved (delegated)
> **Date:** 2026-12-29
> **Decision owner:** agent (Implementer) — delegated by the developer: «продовжуй в автономному режимі»
> **Level:** concept

**Question:** Phase 1 measured that the new store holds about 5 MiB counted in bytes (`NEW_STORE_SIZE` of [SP_DSH §01_09](./desktop-shell.sp.md#SP_DSH_01_09)), and that Cyrillic text costs two bytes a character. An old profile that NW.js accepted can then be larger than the new store, so the sentence of [§3.5](#C_DSH_03_05) "The user loses nothing" did not hold for it as written. Which of the user's items does the move leave out, and what becomes of them?

**Options considered:**
| Option | Consequence |
|--------|-------------|
| A — the shortest values first; what does not fit stays in the old profile and is named to the user | Settings, small models and small circuits always enter; the items left out are the largest — a long session of open circuits or a large stored model. The user reads their names and the folder that still holds them. No list of key names to keep in step with the page |
| B — by kind: settings, then models, then open circuits, by a list of key names | The order follows what the user would miss most; the core holds a list of the page's key names, which changes with the page, and a large item of an early kind still pushes out many small ones |
| C — the move is refused whole when the profile does not fit | Nothing is cut; the user of such a profile starts the new shell empty and keeps everything only in NW.js, which is removed after the acceptance |
| D — the core keeps the items left out in files of its own and feeds them to the page later | Nothing stays behind; a second store beside the page's, with its own rules of reading and writing, for a case no profile has shown yet |

**Decision:** A. The sentence of §3.5 is reworded: an item with no room is not moved, it remains in the old profile's folder, and the user is told which.
**Rationale:** The old profile is never changed ([§3.5](#C_DSH_03_05) "Read only"), so an item left out is not destroyed. The one real profile read in the trial holds 4.45 million characters and fits while its text is Latin. A needs no knowledge of the page's keys.
**Rejected because:** B — a list of names in the core for an order nobody has asked for; C — loses everything to save one item; D — a second store before any profile needs it.
**Left for the developer:** the decision was taken under the order of autonomy and is named in the report of the phase. A known limit: once NW.js is removed after the acceptance, no program reads the old profile's folder, so an item left out is then reached only with an old release; option D, or an export of the items left out into plain files, answers that and can be weighed when a profile shows the case. A different answer changes the order of the loop in [SP_DSH §02_08](./desktop-shell.sp.md#SP_DSH_02_08) and nothing else.

## Changelog

| Date | Change |
|------|--------|
| 2026-12-29 | Initial version |
| 2026-12-29 | DEC_08 resolved by the trial of the specification; the log operations and the agent's file work reworded to what the specification defines |
| 2026-12-29 | Design review, round 1: DEC_08 moved to the developer as `proposed`; the operation table of §3.1 names the endpoint, the close answer and the move report; the file contracts of the Agent API answer later (§3.3, DEC_05) |
| 2026-12-29 | Design review, round 2: A1 compares with the bare engine and says what a failed circuit means; A3 names what differs by shell (§3.8); "application window" in §3.3 |
| 2026-12-29 | Design review, round 3: A3 also names the checks only one shell can make (§3.8) |
| 2026-12-29 | Design sign-off: DEC_08 resolved by the developer (the core reads a copy); §3.1 says which files an operation takes, after SP_DSH DEC_03 |
| 2026-12-29 | §3.5 "One move" reworded after the measurement of the new store: an item with no room is not moved, remains in the old profile's folder and the user is told; new record DEC_10, decided by the agent under the developer's order of autonomy |
| 2026-12-30 | The acceptance list accepted by the developer and NW.js removed (PL_DSH Phases 11 and 12): §3.8 records the step as carried out; the statements that named two shells side by side — the summary, the rollback constraint and "What already exists" of §1.2, the seam's answers in §3.1, §3.2, §3.3, §4.1 — say what holds now. The decisions are unchanged |
