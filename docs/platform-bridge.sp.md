# Platform Bridge — Specification  {#SP_PLT}

> **Code:** SP_PLT
> **Status:** active
> **Created:** 2026-04-19
> **Updated:** 2026-12-23
>
> **Concept:** [C_PLT](./platform-bridge.concept.md)
> **Depends on specs:** — (Layer 0)
> **Used by specs:** ActionManager, MenuManager, CircuitRenderer, CircuitEditor, UndoManager, CircuitLoader, JsonCircuitImporter specs (populated at Layer 3)
> **Plan:** [platform-bridge.plan.md](./platform-bridge.plan.md)
>
> URL opening + browser/NW.js probing (`PlatformUtils`) and CSS-on-Widget
> helpers (`GWTUtils`); desktop runtime and packaging (§02_06).
>
> Backing analysis: [.dev_flow/onboard/analysis/root-utils.md](../.dev_flow/onboard/analysis/root-utils.md)

## 01. Data Structures  {#SP_PLT_01}

> Implements: [C_PLT_02](./platform-bridge.concept.md#C_PLT_02)

### 01_01. PlatformUtils (removed 2026-10-01, BL-A01 — IDs SP_PLT_01_01, 02_01..02_03 stay reserved)  {#SP_PLT_01_01}

Stateless static utility. No fields.

### 01_02. GWTUtils  {#SP_PLT_01_02}

Stateless static utility. No fields.

## 02. Contracts  {#SP_PLT_02}

### 02_01. PlatformUtils.openURL(String url) — removed  {#SP_PLT_02_01}

Purpose: Open `url` externally.
Input:
| Parameter | Type | Required | Constraints |
|-----------|------|----------|-------------|
| url | String | yes | non-null, non-empty |

Output: `boolean` — true if a handler was invoked.
Errors: `null`/empty → false.

Logic:
    IF url == null OR url.isEmpty(): return false
    try openURLWithJavaScript(url)  # nw.Shell.openExternal or window.open
    IF exception: try openURLWithSystemCommand(url)  # currently stub
    log outcome via GWT.log; return success

### 02_02. PlatformUtils.getPlatformInfo() — removed  {#SP_PLT_02_02}

Output: JSON string describing NW.js presence, `nw.Shell` availability, and
navigator.platform.

### 02_03. PlatformUtils.isURLOpeningSupported() — removed  {#SP_PLT_02_03}

Output: `boolean` — true if NW.js shell or `window.open` is reachable.

### 02_04. GWTUtils.setStyle(Widget w, String prop, String value)  {#SP_PLT_02_04}

Purpose: Apply a single CSS property on a widget's element.
Logic: `w.getElement().getStyle().setProperty(prop, value)`.

### 02_05. GWTUtils.setStyles(Widget w, String... pairs)  {#SP_PLT_02_05}

Purpose: Apply multiple CSS properties in one call.
Errors: `IllegalArgumentException` if `pairs.length` is odd.
Logic: iterate `pairs` two at a time, delegate to `setStyle`.

### 02_06. Desktop runtime and packaging  {#SP_PLT_02_06}

> Implements: [C_PLT_03_03](./platform-bridge.concept.md#C_PLT_03_03). Code: `scripts/dev_n_build.js`, `package.json`.

**Version.** The `nw` entry of `devDependencies` in `package.json` is the only place that names the NW.js version, as `<version>-sdk`. The build script takes `<version>` from it for the release. The key in `allowScripts` repeats the entry, because npm runs the install script of `nw` only for an approved version.

**Finding the binary.** Scripts and tests ask the `nw` package (`findpath()`, asynchronous). They do not spell out the folder inside `node_modules/nw`: its name contains version, platform and flavour.

**Release targets.** Linux x64 is the supported target: `npm run build` packages it, and it is the one that is tested (developer's decision, 2026-12-23). The menu of `npm run dev` can still package Windows (x64, ia32) and macOS (x64, arm64); these packages are untested with the present version, and the runtime needs Windows 10 or macOS 13 at least. There is no 32-bit Linux build of NW.js.

**Packaging.** `nw-builder` downloads the normal flavour from `dl.nwjs.io` into `out/nwjs_cache`, checks it against the published SHA-256 list, and writes `out/<platform>-<arch>/CircuitJS1 Desktop Mod/` with the executable `CircuitSimulator` and the application in `package.nw/` (macOS: inside the app bundle). The archive and the checksum list stay in the cache; the version list is fetched on every build, so packaging needs a network connection.

**Linux menu entry.** `CircuitSimulator.desktop` works from any folder: `Exec` finds the executable next to the file, and `Icon` is a theme icon name. The build script writes the file itself, because `nw-builder` puts absolute paths of the build machine into it.

**Network use.** `chromium-args` in `war/package.json` switch off Chromium's background networking and component updates, which the present Chromium otherwise starts by itself. Observed remaining requests on a fresh profile: the spelling dictionary of the system language and one start request to `www.google.com`.

**Remote debugging.** The release (normal flavour) opens no `--remote-debugging-port`; use the SDK flavour (`npx nw --remote-debugging-port=<port> --user-data-dir=<dir> target/site`).

**Errors.** A failed download, checksum or packaging step ends `npm run build` with a non-zero exit code. An interrupted download can leave a damaged file in the cache, which the next build would use again; the error message names the files to delete.

## 03. Validation Rules  {#SP_PLT_03}

- `openURL`: null/empty URL → false, no side effects.
- `setStyles`: varargs length must be even.
- JSNI calls are guarded against missing globals (`nw`, `window.open`).

## 04. State Transitions  {#SP_PLT_04}

N/A — stateless utilities.

## 05. Verification Criteria  {#SP_PLT_05}

### 05_01. Functional Expectations  {#SP_PLT_05_01}

| Contract | Scenario | Input | Expected outcome |
|----------|----------|-------|------------------|
| openURL | NW.js available | `"https://example.com"` | `nw.Shell.openExternal` called; returns true |
| openURL | browser only | same | `window.open` called; returns true |
| openURL | null | `null` | false, no side effects |
| setStyles | even pairs | `"color","red","font-size","12px"` | both properties set |
| packaging | `npm run build` on Linux | version of `package.json` | the packaged application starts, `process.versions.nw` equals that version, the MCP server answers |
| packaging | wrong checksum or no network | — | exit code is not 0; no "completed" message |
| setStyles | odd pairs | `"color"` alone | IllegalArgumentException |

### 05_02. Invariant Checks  {#SP_PLT_05_02}

| Invariant | Verification method |
|-----------|--------------------|
| `setStyles` pair length even | argument check in each call |

### 05_03. Integration Scenarios  {#SP_PLT_05_03}

| Scenario | Preconditions | Steps | Expected result |
|----------|--------------|-------|-----------------|
| Help menu URL | `ActionManager` hooked | user clicks Help → `openURL(helpUrl)` | external browser/tab opens |
| Flex layout setup | editor init | `GWTUtils.setStyles(panel, "display","flex", "flex-direction","column")` | DOM updated |

### 05_04. Edge Cases and Boundaries  {#SP_PLT_05_04}

| Case | Input | Expected behavior |
|------|-------|-------------------|
| `openURLWithSystemCommand` fallback | NW.js absent and `window.open` throws | logs; returns false (stub path) |
| popup blocker | non-user-gesture context | `window.open` returns null; openURL returns false |

## Changelog

| Date | Change |
|------|--------|
| 2026-04-19 | Initialized from existing codebase via onboard procedure |
| 2026-10-01 | `PlatformUtils` contracts removed (dead code, BL-A01). |
| 2026-12-23 | §02_06: desktop runtime and packaging (NW.js 0.123.0, official build). |
