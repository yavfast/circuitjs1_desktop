# Platform Bridge: GWTUtils  {#C_PLT}

> **Code:** C_PLT
> **Status:** active
> **Created:** 2026-04-19
> **Updated:** 2026-12-31
> **Author:** onboard
>
> **Depends on:** none (Layer 0 leaf)
> **Used by:** `CircuitRenderer`,
> `CircuitEditor`, `UndoManager`, `CircuitLoader`, `JsonCircuitImporter`
> (CSS helpers)
> **Spike:** [desktop-runtime.spike.md](./desktop-runtime.spike.md) (the runtime choice of 2026-12-23, superseded — §3.3)
> **Specification:** [SP_PLT](./platform-bridge.sp.md)
> **Plan:** [platform-bridge.plan.md](./platform-bridge.plan.md)
>
> Thin glue between the Java/GWT client and the browser it runs in.
> `GWTUtils` provides small CSS-on-Widget sugar. The concept also holds the
> build variants (§3.4) and the links and files given to the program (§3.5);
> the desktop runtime is the shell of [C_DSH](./desktop-shell.concept.md) (§3.3).
>
> **2026-10-01:** `PlatformUtils` (URL opening + runtime probes) was deleted as dead code (no caller; PL_AUDIT_20260930_173830 BL-A01). The URL-opening text below is kept as history and marked *(removed)*.

## 1. Philosophy  {#C_PLT_01}

### 1.1. Core Principle  {#C_PLT_01_01}

The simulator needs to apply CSS declarations to GWT `Widget`s without
repeating the `widget.getElement().getStyle()…` boilerplate everywhere. The
second need this concept once held — opening help links and external URLs both
in a browser and on the desktop — went with `PlatformUtils`; an external link
is now the operation "open an address" of the shell seam
([C_DSH §3.1](./desktop-shell.concept.md#C_DSH_03_01)).

### 1.2. Design Constraints  {#C_PLT_01_02}

- GWT-only.
- *(removed with `PlatformUtils`)* JSNI methods access `window`, `navigator`, and `nw.Shell`; fail open on URL opening: if NW.js isn't available, fall back to
  `window.open`; if even that fails, log and move on.
- `GWTUtils.setStyles` validates argument shape (pairs), throwing
  `IllegalArgumentException` on odd count.
- *(removed)* `PlatformUtils` uses `com.google.gwt.core.client.GWT.log` for logging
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

*(removed)* `getPlatformInfo`: JSNI probe that serializes NW.js + `nw.Shell` presence
and platform name to JSON.

`setStyles`: iterates varargs in pairs; throws if odd length; delegates each
pair to the underlying DOM style API.

### 3.2. Edge Cases  {#C_PLT_03_02}

- *(removed)* NW.js unavailable → falls back to `window.open` (may be blocked by popup
  blocker depending on event origin).
- *(removed)* `openURLWithSystemCommand` is unimplemented — AI_TODO marker kept.
- `setStyles` with odd varargs → `IllegalArgumentException`.

### 3.3. Desktop Runtime  {#C_PLT_03_03}

The desktop application is the compiled page inside the desktop shell of
[C_DSH](./desktop-shell.concept.md): a native core that shows the page in the
browser engine of the operating system. Which shell carries the application,
and why, is [C_DSH_DEC_01](./desktop-shell.concept.md#C_DSH_DEC_01); the
parts, the packages and the engine are
[C_DSH §2](./desktop-shell.concept.md#C_DSH_02) and
[§3.6](./desktop-shell.concept.md#C_DSH_03_06).

What this concept keeps of the runtime:

- **Linux x64 only.** It is the one desktop target that is built and tested
  ([§3.4](#C_PLT_03_04)).
- **The page names the application.** The name and the version of the
  application are written once, in the manifest of the web variant; the shell
  takes them from there.

**Earlier choice — superseded 2026-12-30.** From 2026-12-23 this section held
the choice of an official, unmodified NW.js build as the runtime — one version
for development, tests and releases, taken from the NW.js download server with
verified checksums — after the [spike](./desktop-runtime.spike.md) had weighed
replacing it. That choice is replaced by
[C_DSH_DEC_01](./desktop-shell.concept.md#C_DSH_DEC_01) and
[C_DSH_DEC_02](./desktop-shell.concept.md#C_DSH_DEC_02): the Tauri shell
replaced NW.js after the acceptance. The spike stays as the record of the
reasons of that time.

### 3.4. Build Variants  {#C_PLT_03_04}

Two variants are built, and both hold the same compiled page (developer's
decision, 2026-12-24):

- **Web** — a folder of static files that any web server can serve and a
  current browser opens.
- **Linux x64 desktop** — that page inside the desktop shell
  ([§3.3](#C_PLT_03_03)), as system packages and a plain archive
  ([C_DSH §3.6](./desktop-shell.concept.md#C_DSH_03_06)).

Other targets (Windows, macOS, other architectures) are added when they are
needed; until then the build scripts carry nothing for them.

- **What is tested is what is shipped.** The tests run the web variant, and
  the desktop packages are made from the same folder. For the engine, which
  differs between the tests of the page and the desktop, the engine test layer
  of [C_DSH §3.7](./desktop-shell.concept.md#C_DSH_03_07) stands in.
- **The page is compiled with optimization.** The speed of a run is a property of the product: the optimized page steps a circuit 1.1–1.8 times faster than the unoptimized one (five circuits, two engines; [SP_PLT_02_07](./platform-bridge.sp.md#SP_PLT_02_07)), and its compile takes no longer (measured 2026-12-31, [run-speed.spike.md](./run-speed.spike.md)). The one compiled page of both variants is therefore the optimized one. A check that needs the unoptimized script compiles it for itself, beside the page, and that script is never packaged. Developer's decision of 2026-12-31 ([PL_PLT_DEC_09](./platform-bridge.plan.md#PL_PLT_DEC_09)); it replaces the choice of 2026-12-24 for an unoptimized compile.
- **Only what a variant needs.** A build makes no archive, report or copy that
  no variant uses, and writes nothing outside the project folder. The web
  variant needs no toolchain of the shell.
- **One place per version.** The compiler version is named in `pom.xml` only,
  the application version in the manifest of the web variant only, the shell
  version in the manifest of the core only.

### 3.5. Links and Files from Outside  {#C_PLT_03_05}

A circuit opens in the desktop application from a link, as it does in a
browser, and from a file named on the command line.

- **One address, two targets.** `circuitjs1://open?ctz=…` carries the circuit
  in the same form as the web address `circuitjs.html?ctz=…`.
- **A link opens a circuit and nothing else.** It names no file and no
  command: any web page can offer one, and the desktop application can reach
  the files of the user. For the same reason text of a circuit is never shown
  as HTML ([SP_MEN_02_07](./menus-actions.sp.md#SP_MEN_02_07)).
- **The user decides.** The program takes over the links of its scheme only
  when the user switches that on, and gives them back when it is switched off.
- **One window answers.** A second start hands its arguments to the running
  program; the circuit opens there once, in a tab of its own. Reading the
  arguments and choosing the window is the shell's part
  ([C_DSH §3.2](./desktop-shell.concept.md#C_DSH_03_02)); opening the circuit
  is the page's.
- **A long link must not end the program.** Senders of links are promised
  30000 characters; the shell refuses a longer link as a whole, with a
  message, and goes on.

## 4. Integration Points  {#C_PLT_04}

### 4.1. Dependencies  {#C_PLT_04_01}

- *(removed)* `com.google.gwt.core.client.GWT` (logging) — `PlatformUtils`.
- `com.google.gwt.user.client.ui.Widget` — `GWTUtils`.
- *(removed)* JSNI browser APIs: `window.open`, `nw.Shell.openExternal`, `navigator`.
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
| 2026-12-30 | PL_DSH Phase 12, the removal of NW.js: §3.3 — the desktop runtime is the shell of C_DSH, the choice of 2026-12-23 marked superseded by C_DSH_DEC_01 and C_DSH_DEC_02; §3.4 — the desktop variant is that shell's packages, one place per version names the manifests; §3.5 — the shell reads the arguments and refuses a long link; the remaining `PlatformUtils` statements of §1, §3.1, §3.2 and §4.1 marked *(removed)*. |
| 2026-12-31 | §3.4: the compiled page is the optimized one; a check that needs the unoptimized script compiles its own (PL_PLT_DEC_09). |
