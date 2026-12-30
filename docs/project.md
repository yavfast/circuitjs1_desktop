# CircuitJS1 Desktop Project Documentation

## Overview

**CircuitJS1 Desktop** is a desktop adaptation of the popular CircuitJS1 electronic circuit simulator. It allows users to design, simulate, and analyze electronic circuits in an interactive graphical environment. The project is based on the open-source CircuitJS1 web simulator, providing additional desktop-specific features and packaging for standalone use.

### Key Features

- **Interactive Circuit Design:** Drag-and-drop interface for creating and editing circuits.
- **Real-Time Simulation:** Simulate circuit behavior with real-time updates.
- **Two build variants:** a web application and a desktop application for Linux x64.
- **Extensive Component Library:** Includes resistors, capacitors, transistors, diodes, and more.
- **Customizable:** Supports custom components and localization.
- **Offline Mode:** Fully functional without internet access.
- **AI agent access:** Every window of the desktop application has an MCP endpoint that agents (e.g. Claude Code) use to build, simulate and debug circuits (see [MCP server](#mcp-server-ai-agents)).

## Technology Stack

- **Java** (core simulator + GWT sources compiled to JavaScript)
- **JavaScript/HTML/CSS** (web interface, GWT-based frontend)
- **Maven** (build automation)
- **Node.js** (scripts for development and packaging)
- **Rust / Tauri 2** (the desktop shell: a native core over the system web engine, WebKitGTK on Linux)

## Project Structure

- `src/main/java/` — Java source code for the simulation engine and desktop application.
- `war/` — Web application resources for deployment.
- `src-tauri/` — The desktop shell: the native core in Rust (windows, files, links, the MCP endpoints) and the tool catalogue of the MCP server (`src-tauri/catalogue/*.json`).
- `mcp/` — What agents use beside the application: the stdio bridge (`mcp/bridge/`), the authoring skill (`mcp/skill/`), and the format text the server hands to agents (`mcp/server/agent-format.md`).
- `docs/` — Project documentation (this file, guides, etc.).
- `scripts/` — Development and build scripts (Node.js, shell scripts).
- `icons/` — Application icons for various platforms.
- `templates/` — Localization templates for different languages.
- `tests/` — Test circuit files and harnesses (`tests/live/` the page in headless Chromium, `tests/shell/` the desktop shell on a virtual display, `tests/mcp/` the MCP server end to end against the desktop shell).
- `target/` — Maven/GWT build output (compiled classes, GWT output, `target/site/`).

## Getting Started

### Prerequisites

- **Java JDK 17+**
- **Node.js 22.12+** (for development scripts)
- **Maven 3.9+** (for building Java components)
- **Rust (cargo) and the system package of WebKitGTK 4.1** (for the desktop shell only; the web variant needs neither)

The desktop application is the compiled page inside a Tauri 2 shell that uses the web engine of the system ([SP_DSH](./desktop-shell.sp.md)). Linux x64 is the only desktop target. The application version is set in `war/package.json` ([SP_PLT §02_06](./platform-bridge.sp.md#SP_PLT_02_06)); the build variants and the GWT version are described in [SP_PLT §02_07](./platform-bridge.sp.md#SP_PLT_02_07).

### Build and Run

1. **Install Node dependencies:**
   ```sh
   npm install
   ```

2. **Build and run (recommended workflow):**
   - Build only the GWT web app:
     ```sh
     npm run buildgwt
     ```
     Output: `./target/site/`
   - Run it in the desktop shell (a debug build of the shell with `./target/site` inside):
     ```sh
     npm start
     ```

   Notes:
   - `npm start` is the same as `npm run start:core`; a change of the page needs `npm run buildgwt` first.
   - `npm run build:core:debug` makes the debug build without a start; the tests of `tests/shell/` and `tests/mcp/` run that build.

3. **Full desktop build (packaging):**
   - Build the web app and package it for Linux x64:
     ```sh
     npm run build
     ```
   - Package the web app that is already built, without a compile:
     ```sh
     npm run package
     ```
   - Full rebuild (complete cleanup, then build and package):
     ```sh
     npm run full
     ```
   Output: `./out/linux-x64-core/` — a deb, an rpm and a plain archive ([SP_DSH §02_10](./desktop-shell.sp.md#SP_DSH_02_10)).

4. **GWT DevMode (for UI/Java iteration):**
   ```sh
   npm run devmode
   ```
   DevMode serves `war/` at `http://127.0.0.1:8888/circuitjs.html` — open it in a browser; no desktop window is started. It is separate from `target/site/`.

5. **Tests:** `npm run test:unit` (JUnit, the solver kernel and the model catalogue), `npm run test:live` (the page in headless Chromium), `npm run test:shell-unit`, `npm run test:core` (the Rust tests of the core), `npm run test:shell` (the shell on a virtual display), `npm run test:mcp` (the MCP server end to end).

### Parameters

- Runtime/debug options are controlled via scripts in `scripts/` and build flags; see the root README for the supported `npm` commands.

## Debugging Methods

- **Shell scripts:** `scripts/run_dev_web.sh` starts DevMode with a browser; `scripts/open_web_dbg.sh` starts a Chromium-family browser with a debugging port on the DevMode address.
- **Logs:** The desktop application writes the session log and the core's own log `shell-core.log` into its log directory ([SP_DSH §02_03](./desktop-shell.sp.md#SP_DSH_02_03)); the Show Logs dialog shows the session log.
- **Maven:** Use `mvnDebug` for remote debugging with IDEs.

## Additional Information

### MCP server (AI agents)

The desktop application is an [MCP](https://modelcontextprotocol.io) (Model Context Protocol) server: its native core serves, for every application window, a Streamable HTTP endpoint at `http://<host>:<port>/mcp` with 15 `circuit_*` tools and a few resources, projected onto the Agent API (`window.CircuitJS1Agent`, [JS_API.md](./JS_API.md#circuitjs1agent-agent-api), [agent-api.sp.md](./agent-api.sp.md)). Specification: [mcp-server.sp.md](./mcp-server.sp.md); concept and decisions: [mcp-server.concept.md](./mcp-server.concept.md).

- **Connect Claude Code:** `claude mcp add --transport http circuitjs http://127.0.0.1:7311/mcp` (use the URL the app shows).
- **Where the URL is shown:** Options → "MCP Server..." — status, instance ID, URLs (the local one; the LAN ones too once the server is opened to the network), tool calls in this run, and the connect command with a Copy button. The start-up log line also names the URL.
- **Ports:** the first window takes 7311; each further window ("New window" opens another window of the same program) takes the next free port up to 7330 (base port and range are preferences).
- **Instance records:** `~/.circuitjs1/instances/<pid>-<startedAtMs>.json` (mode 0600) lists each window's endpoint and its URLs for discovery (the windows of one program share the `pid`); removed when the window closes, stale records are safe to delete.
- **Security:** by decision [C_MCP_DEC_02](./mcp-server.concept.md#C_MCP_DEC_02) the server is always on and has **no token or other access control**. By default it listens on `127.0.0.1`, so only programs on the local machine can reach it: any local program can read and change open circuits, run simulations, and open or save `.txt`/`.json` circuit files with the user's permissions. The remaining bounds are the Origin rule — a request whose browser `Origin` header is not `localhost`, `127.0.0.1` or `[::1]` gets HTTP 403, so foreign web pages cannot call it — the restriction of file tools to circuit files, and the absence of any code-execution tool.
- **Opening it to the network:** Options → "MCP Server..." → set the listening address to `0.0.0.0` (or one LAN address of the machine) → Save → restart the app. Then any device on the local network that can reach the port can drive the app in the same way, without a token; the dialog lists the LAN URLs. Setting the address back to `127.0.0.1` closes it again.
- **Turning it off (rollback switch):** Options → "MCP Server..." → untick Enabled → Save → restart the app. With `mcpServerEnabled = false` the app opens no port and writes no instance record; the menu item reads "MCP Server... (off)". Settings apply at the next start; the preference keys are `mcpServerEnabled`, `mcpServerPort`, `mcpServerPortRange`, `mcpServerHost` ([user-preferences.sp.md](./user-preferences.sp.md)).
- **Sources and tests:** the server is part of the native core (`src-tauri/src/mcp/`); the tools and resources it lists are built from `src-tauri/catalogue/*.json`, and `mcp/server/agent-format.md` is the format text it hands out. `npm run test:core` runs the core's own tests; `npm run test:mcp` drives the desktop application end to end on a virtual display ([tests/mcp/README.md](../tests/mcp/README.md)).

### Localization

The `templates/` directory contains language templates for translation. To add a new language, create a new template file and update the `update_languages.sh` script.

### Web Version

`npm run buildgwt` builds the web version into `target/site/`: static files that can be deployed to a web server for online use.

### Licensing

See `LICENSE` for licensing details. This project is distributed under the GNU General Public License (GPL), version 2 or later.

### Contributing

Contributions are welcome. Please follow the existing code style and submit pull requests with clear descriptions. Refer to the `README.md` for guidelines.

### References

- [CircuitJS1 Original Project](https://github.com/sharpie7/circuitjs1)
- [GWT (Google Web Toolkit)](http://www.gwtproject.org/)

---

*For further details, refer to the README.md and comments in the source code.*
