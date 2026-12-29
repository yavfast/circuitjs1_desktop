# Platform Bridge: GWTUtils  {#C_PLT}

> **Code:** C_PLT
> **Status:** active
> **Created:** 2026-04-19
> **Updated:** 2026-12-28
> **Author:** onboard
>
> **Depends on:** none (Layer 0 leaf)
> **Used by:** `CircuitRenderer`,
> `CircuitEditor`, `UndoManager`, `CircuitLoader`, `JsonCircuitImporter`
> (CSS helpers)
> **Spike:** [desktop-runtime.spike.md](./desktop-runtime.spike.md)
> **Specification:** [SP_PLT](./platform-bridge.sp.md)
> **Plan:** [platform-bridge.plan.md](./platform-bridge.plan.md)
>
> Thin glue between the Java/GWT client and the underlying browser / NW.js
> runtime. `GWTUtils` provides small CSS-on-Widget sugar. The concept also
> holds the choice of the desktop runtime (§3.3).
>
> **2026-10-01:** `PlatformUtils` (URL opening + runtime probes) was deleted as dead code (no caller; PL_AUDIT_20260930_173830 BL-A01). The URL-opening text below is kept as history and marked *(removed)*.

## 1. Philosophy  {#C_PLT_01}

### 1.1. Core Principle  {#C_PLT_01_01}

The simulator needs to (a) open help links and external URLs in a way that
works both in the browser and inside the NW.js desktop bundle, and (b)
apply CSS declarations to GWT `Widget`s without repeating the
`widget.getElement().getStyle()…` boilerplate everywhere. These two needs
share only the fact that they touch browser APIs, so they are colocated as
"platform bridge".

### 1.2. Design Constraints  {#C_PLT_01_02}

- GWT-only; JSNI methods access `window`, `navigator`, and `nw.Shell`.
- Fail open on URL opening: if NW.js isn't available, fall back to
  `window.open`; if even that fails, log and move on.
- `GWTUtils.setStyles` validates argument shape (pairs), throwing
  `IllegalArgumentException` on odd count.
- `PlatformUtils` uses `com.google.gwt.core.client.GWT.log` for logging
  (keeps Layer-0 invariant intact).

## 2. Domain Model  {#C_PLT_02}

### 2.1. Key Entities  {#C_PLT_02_01}

- **PlatformUtils** *(removed 2026-10-01)* — static utility. Public methods: `openURL(String)`,
  `getPlatformInfo()`, `isURLOpeningSupported()`. JSNI private methods:
  `openURLWithJavaScript` (tries `nw.Shell.openExternal`, else
  `window.open`), `openURLWithSystemCommand` (AI_TODO / unimplemented).
- **GWTUtils** — static utility. Methods: `setStyle(Widget, prop, value)`,
  `setStyles(Widget, String... pairs)`, plus family helpers for common CSS
  properties (flex, position, etc.).

### 2.2. Data Flows  {#C_PLT_02_02}

- *(removed)* Action/menu click → `ActionManager`/`MenuManager` → `PlatformUtils.openURL(url)`
  → JSNI `openURLWithJavaScript` → NW.js shell or `window.open` →
  external browser or new tab.
- UI setup → widget construction → `GWTUtils.setStyle(...)` or
  `setStyles(...)` → DOM style mutations.

## 3. Mechanisms  {#C_PLT_03}

### 3.1. Core Algorithm  {#C_PLT_03_01}

*(removed)* `openURL`: null/empty → false. Try `openURLWithJavaScript`. On exception,
fall back to `openURLWithSystemCommand` (currently a stub). Log outcome via
`GWT.log`.

`getPlatformInfo`: JSNI probe that serializes NW.js + `nw.Shell` presence
and platform name to JSON.

`setStyles`: iterates varargs in pairs; throws if odd length; delegates each
pair to the underlying DOM style API.

### 3.2. Edge Cases  {#C_PLT_03_02}

- NW.js unavailable → falls back to `window.open` (may be blocked by popup
  blocker depending on event origin).
- `openURLWithSystemCommand` is unimplemented — AI_TODO marker kept.
- `setStyles` with odd varargs → `IllegalArgumentException`.

### 3.3. Desktop Runtime  {#C_PLT_03_03}

The desktop application is the compiled page inside an official, unmodified
NW.js build. NW.js was kept and updated rather than replaced; the reasons and
the conditions for moving to Electron are in the
[spike](./desktop-runtime.spike.md).

- **One version for everything.** Development, tests and packaging use the
  same NW.js version, named in one place. Development and tests take the SDK
  flavour (developer tools, remote debugging), releases the normal one.
- **Official source.** Builds come from the NW.js download server and their
  checksums are verified. The earlier size-optimised build of a third party
  had one release and no security updates.
- **What this costs.** The Linux download is about three times larger, and there
  is no build for 32-bit Linux.
- **Linux x64 only.** It is the one desktop target that is built and tested
  ([§3.4](#C_PLT_03_04)).
- **Keeping up.** The version is a plain dependency: raise it, run the
  end-to-end tests, look at the packaged application.

### 3.4. Build Variants  {#C_PLT_03_04}

Two variants are built, and both hold the same compiled page (developer's
decision, 2026-12-24):

- **Web** — a folder of static files that any web server can serve and a
  current browser opens.
- **Linux x64 desktop** — that folder inside NW.js ([§3.3](#C_PLT_03_03)).

Other targets (Windows, macOS, other architectures) are added when they are
needed; until then the build scripts carry nothing for them.

- **What is tested is what is shipped.** The tests run the web variant, and
  the desktop package is made from the same folder.
- **Only what a variant needs.** A build makes no archive, report or copy that
  no variant uses, and writes nothing outside the project folder.
- **One place per version.** The compiler version is named in `pom.xml` only,
  the runtime version in `package.json` only.

### 3.5. Links and Files from Outside  {#C_PLT_03_05}

A circuit opens in the desktop application from a link, as it does in a
browser, and from a file named on the command line.

- **One address, two targets.** `circuitjs1://open?ctz=…` carries the circuit
  in the same form as the web address `circuitjs.html?ctz=…`.
- **A link opens a circuit and nothing else.** It names no file and no
  command: any web page can offer one, and a page of the application can reach
  the files of the user. For the same reason text of a circuit is never shown
  as HTML ([SP_MEN_02_07](./menus-actions.sp.md#SP_MEN_02_07)).
- **The user decides.** The program takes over the links of its scheme only
  when the user switches that on, and gives them back when it is switched off.
- **One window answers.** A second start hands its arguments to the running
  program; the circuit opens there once, in a tab of its own.
- **A long link must not end the program.** NW.js kills the running program
  when a second start brings more than about 32 KB of arguments (measured with
  0.123.0), so longer links are stopped before the start.

## 4. Integration Points  {#C_PLT_04}

### 4.1. Dependencies  {#C_PLT_04_01}

- `com.google.gwt.core.client.GWT` (logging) — `PlatformUtils`.
- `com.google.gwt.user.client.ui.Widget` — `GWTUtils`.
- JSNI browser APIs: `window.open`, `nw.Shell.openExternal`, `navigator`.
- No project-internal dependencies.

### 4.2. API Surface  {#C_PLT_04_02}

- `GWTUtils.setStyle(Widget, String, String)`.
- `GWTUtils.setStyles(Widget, String...)`.
- Additional `GWTUtils` family helpers for common CSS properties (flex,
  display, etc.).

## Changelog

| Date | Change |
|------|--------|
| 2026-04-19 | Initialized from existing codebase via onboard procedure |
| 2026-10-01 | `PlatformUtils` deleted (dead code, BL-A01); concept now covers `GWTUtils` only. |
| 2026-12-23 | §3.3: desktop runtime — official NW.js, one version for development, tests and releases. |
| 2026-12-24 | §3.4: two build variants, web and Linux x64 desktop; other targets leave the build scripts. |
| 2026-12-28 | §3.5: links `circuitjs1://` and files from the command line. |
