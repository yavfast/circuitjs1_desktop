# Implementation Plan: Platform Bridge  {#PL_PLT}

> **Code:** PL_PLT
> **Status:** completed
> **Created:** 2026-04-19
> **Updated:** 2026-12-23
>
> **Concept:** [C_PLT](./platform-bridge.concept.md)
> **Specification:** [SP_PLT](./platform-bridge.sp.md)
> **Depends on plans:** none
> **Used by plans:** higher-layer menu/editor plans that open URLs or style
> widgets.
>
> Retrospective plan covering as-built `PlatformUtils` and `GWTUtils`.

## Goal

Document the as-built state and record the outstanding `AI_TODO` marker for
Desktop API / `xdg-open` integration in `openURLWithSystemCommand`.

## Technology Decisions

| Decision | Choice | Rationale |
|----------|--------|-----------|
| Language | Java 17 source | project-wide |
| Client compile target | GWT 2.12 | browser/NW.js target |
| URL opening primary path | NW.js `nw.Shell.openExternal` | native desktop behavior when bundled |
| URL opening fallback | `window.open` | works in plain browser |
| System-command fallback | TODO (`xdg-open` / Desktop API) | documented but not implemented |
| CSS plumbing | thin JSNI-free sugar over `Style.setProperty` | minimal surface |

## Progress

- [DONE] Phase 1 — PlatformUtils (URL opening + probes) *(deleted 2026-10-01 as dead code, BL-A01)*
- [DONE] Phase 2 — GWTUtils (CSS sugar)
- [backlog] Phase 3 — System-command URL fallback
- [DONE] Phase 4 — NW.js 0.123.0

## Phases

### Phase 1 — PlatformUtils (`client/PlatformUtils.java`) [DONE]

Implements: [SP_PLT_02_01](./platform-bridge.sp.md#SP_PLT_02_01)–[SP_PLT_02_03](./platform-bridge.sp.md#SP_PLT_02_03)

Shipped: `openURL`, `getPlatformInfo`, `isURLOpeningSupported`,
`openURLWithJavaScript` (JSNI NW.js + window.open), stub
`openURLWithSystemCommand` with AI_TODO / AI_THINK markers.

### Phase 2 — GWTUtils (`client/GWTUtils.java`) [DONE]

Implements: [SP_PLT_02_04](./platform-bridge.sp.md#SP_PLT_02_04)–[SP_PLT_02_05](./platform-bridge.sp.md#SP_PLT_02_05)

Shipped: `setStyle`, `setStyles` (pair validation), plus family helpers
(flex/display/position family — full list in source).

### Phase 4 — NW.js 0.123.0 [DONE]

Implements: [SP_PLT_02_06](./platform-bridge.sp.md#SP_PLT_02_06)

1. `package.json`: `nw` 0.123.0-sdk with its install approval, `nw-builder` 4.28.1.
2. `scripts/dev_n_build.js`: version from `package.json`; official download; asynchronous `findpath()`; targets in one table without 32-bit Linux; theme icon in the Linux menu entry; a failed step ends with an error.
3. `scripts/debug_runner.js` and `tests/mcp/e2e.mjs`: binary through `findpath()`.
   `war/package.json`: background networking and component updates of Chromium off.
4. Documents that name the old version or its folder: README, `project.md`, `remote_dbg.md`, `tests/mcp/README.md`, the skills `gwt/build-pipeline` and `automation/agent-mcp-surface`.
5. Checks: `npm start`, `npm run build`, `npm run test:mcp`, the packaged application, the main functions by mouse and keyboard.

**Decisions (agent, under the developer's full autonomy):**

| Question | Choice | Why |
|----------|--------|-----|
| `nw-builder`: keep 4.6.4 or update | update to 4.28.1 | verifies checksums; made for the current macOS bundle layout |
| 32-bit Linux | dropped | no official build |
| Windows and macOS | menu items kept, not tested | the developer needs Linux x64 only for now (2026-12-23) |
| arm64 for Linux and Windows | not added | nobody asked; one table row when needed |

## Backlog

Items transcribed from the analysis "Issues" section and AI_TODO markers:

- **Implement `openURLWithSystemCommand`** — currently a stub. Wire up
  `xdg-open` (Linux), `open` (macOS), `start` (Windows) when running under
  NW.js with shell access; gate on `isURLOpeningSupported`.
- **AI_TODO / AI_THINK in `PlatformUtils.openURL`** — Desktop API fallback
  strategy for non-NW.js runtimes not yet decided.
- **No negative tests** for popup-blocker / missing NW.js scenarios — add
  scripted devmode checks when test harness is extended.

## Changelog

| Date | Change |
|------|--------|
| 2026-04-19 | Initialized from existing codebase via onboard procedure |
| 2026-12-23 | Phase 4: NW.js 0.123.0. |
