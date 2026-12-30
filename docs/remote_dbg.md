# CircuitJS1 Remote Debug System

Remote debugging system for CircuitJS1 that enables remote control, diagnostics, and AI-assisted circuit manipulation over WebSocket connections.

## Quick Start

### 1. Start Debug Server

```bash
cd server
npm install    # First time only
npm start
```

Server runs on **http://localhost:3030**

### 2. Connect CircuitJS1

Open CircuitJS1 with the remote-debug URL parameter:

```
http://127.0.0.1:8888/circuitjs.html?remote-debug=my-session-id
```

Or use menu: **Options → Remote Debug**

---

## Which page it drives

The agent is a script of the page (`war/scripts/remote-debug-agent.js`), loaded when the address has `?remote-debug=<channel>`; it needs nothing but a browser. The usual page is the one development mode serves:

```bash
npm run devmode          # serves war/ on http://127.0.0.1:8888/circuitjs.html
```

A built web variant works the same way: serve `target/site/` (after `npm run buildgwt`) with any static web server and open `circuitjs.html?remote-debug=<channel>&remote-debug-server=http://127.0.0.1:3030`. `scripts/open_web_dbg.sh` starts a Chromium-family browser on the development address with its own debugging port.

The harness has not been run against a window of the desktop application ([SP_DSH](./desktop-shell.sp.md)): a window shows the page built into the program, and this document describes the browser page only.

### 3. Open Web Viewer

Navigate to:

```
http://localhost:3030/?channel=my-session-id
```

The channel ID must match between CircuitJS1 and the viewer.

---

## Features

| Feature | Status | Description |
|---------|--------|-------------|
| Remote Console | ✅ | Execute JavaScript via CircuitJS1 API |
| Console Interception | ✅ | Auto-capture console.log/warn/error to dashboard |
| Screenshots | ✅ | Capture circuit canvas (PNG/SVG) |
| Simulation Control | ✅ | Start/Stop/Step/Reset |
| Telemetry Streaming | ✅ | Real-time element voltage/current/power |
| Element Editing | ✅ | Modify element properties remotely |
| AI Chat | 🔜 | AI-assisted circuit analysis |

---

### Console Interception

When the agent script is loaded, it automatically intercepts:
- `console.log()` → INFO log
- `console.warn()` → WARN log  
- `console.error()` → ERROR log
- `console.info()` → INFO log
- Uncaught exceptions
- Unhandled promise rejections

All intercepted logs appear in the dashboard Console tab with `[agent]` prefix.

### Document Info

The agent sends a `document_info` event after connecting. The server also caches the latest `document_info` per channel and replays it to viewers that connect later (so the dashboard still shows document metadata even if it was opened after the agent).

## JavaScript API Examples

### Get Simulation Info

```javascript
CircuitJS1.getSimInfo()
// { time: 0.001234, running: true, elementCount: 15, ... }
```

### Control Simulation

```javascript
CircuitJS1.setSimRunning(true);   // Start
CircuitJS1.setSimRunning(false);  // Stop
CircuitJS1.stepSimulation();       // Single step
CircuitJS1.resetSimulation();      // Reset to t=0
```

### Access Elements

```javascript
// Get all element IDs
CircuitJS1.getElementIds()

// Get element info
CircuitJS1.getElementInfo("R1")

// Modify element property
CircuitJS1.setElementProperty("R1", "resistance", 2200)
```

### Export/Import Circuits

```javascript
// Export to JSON
const json = CircuitJS1.exportAsJson();

// Import from JSON
CircuitJS1.importFromJson(jsonString);
```

---

## Message Protocol

Communication between viewer and agent uses JSON messages over Socket.IO.

### Core Messages

| Message | Direction | Description |
|---------|-----------|-------------|
| `execute` | Viewer→Agent | Execute JS command |
| `execute_result` | Agent→Viewer | Command result |
| `screenshot` | Viewer→Agent | Capture canvas |
| `sim_control` | Viewer→Agent | Simulation control |
| `telemetry_subscribe` | Viewer→Agent | Start streaming |
| `element_update` | Viewer→Agent | Modify element |
| `document_log` | Agent→Viewer | Per-circuit log |

### Example: Execute Command

```json
// Request
{ "type": "execute", "command": "CircuitJS1.getTime()" }

// Response
{ "type": "execute_result", "success": true, "result": "0.00123" }
```

---

## Configuration

### URL Parameters

| Parameter | Description | Example |
|-----------|-------------|---------|
| `remote-debug` | Channel ID for debug session | `?remote-debug=abc123` |
| `remote-debug-server` | Custom server URL | `?remote-debug-server=http://host:3030` |

### Environment Variables (Server)

| Variable | Default | Description |
|----------|---------|-------------|
| `PORT` | 3030 | Server port |
| `CORS_ORIGIN` | `*` | Allowed origins |

---

## File Structure

```
server/
├── remote-debug-server.js    # Main server
├── public/
│   └── index.html            # Web viewer dashboard
└── package.json

src/main/webapp/scripts/
└── remote-debug-agent.js     # Client agent

war/
├── circuitjs.html            # Modified for agent loading
└── scripts/
    └── remote-debug-agent.js # Deployed agent
```

---

## Security Notes

> ⚠️ Remote debugging exposes full JavaScript execution access **by design** — this is intended diagnostic/automation functionality under a **localhost-only** trust model. See the settled [Trust Model & Design Decision](./remote_dbg_concept.md#trust-model--design-decision-settled-2026-06-21).

- Localhost-only, operator-initiated: the agent is inert unless a session is opted in (URL param or Options → Remote Debug)
- Channel ID acts as basic authentication (long random UUID)
- Run the debug server on localhost (`127.0.0.1`)
- The full-`eval` execution is intentional for trusted viewers; the optional command-allowlist, loopback enforcement, and auth layer are required only if ever exposed beyond localhost

---

## Changelog

### v0.2.0 (in progress)
- Tabbed log interface (console + per-document)
- Menu integration (Options → Remote Debug)
- AI Chat tab (planned)

### v0.1.0
- Initial implementation
- Socket.IO server with channel sessions
- Web viewer dashboard
- Agent script with full API access
