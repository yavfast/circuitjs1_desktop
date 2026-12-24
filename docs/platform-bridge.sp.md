# Platform Bridge — Specification  {#SP_PLT}

> **Code:** SP_PLT
> **Status:** active
> **Created:** 2026-04-19
> **Updated:** 2026-12-24
>
> **Concept:** [C_PLT](./platform-bridge.concept.md)
> **Depends on specs:** — (Layer 0)
> **Used by specs:** ActionManager, MenuManager, CircuitRenderer, CircuitEditor, UndoManager, CircuitLoader, JsonCircuitImporter specs (populated at Layer 3)
> **Plan:** [platform-bridge.plan.md](./platform-bridge.plan.md)
>
> URL opening + browser/NW.js probing (`PlatformUtils`) and CSS-on-Widget
> helpers (`GWTUtils`); desktop runtime and packaging (§02_06); build variants
> and compiler settings (§02_07).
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

**Release targets.** Linux x64 is the only desktop target: `npm run build` packages it, and it is the one that is tested (developer's decisions, 2026-12-23 and 2026-12-24). The build script carries no other target; a new one is one more call of the packaging step with its platform and architecture. There is no 32-bit Linux build of NW.js.

**Packaging.** `nw-builder` downloads the normal flavour from `dl.nwjs.io` into `out/nwjs_cache`, checks it against the published SHA-256 list, and writes `out/<platform>-<arch>/CircuitJS1 Desktop Mod/` with the executable `CircuitSimulator` and the application in `package.nw/` (macOS: inside the app bundle). The archive and the checksum list stay in the cache; the version list is fetched on every build, so packaging needs a network connection.

**Linux menu entry.** `CircuitSimulator.desktop` works from any folder: `Exec` finds the executable next to the file, and `Icon` is a theme icon name. The build script writes the file itself, because `nw-builder` puts absolute paths of the build machine into it.

**Network use.** `chromium-args` in `war/package.json` switch off Chromium's background networking and component updates, which the present Chromium otherwise starts by itself. Observed remaining requests on a fresh profile: the spelling dictionary of the system language and one start request to `www.google.com`.

**Remote debugging.** The release (normal flavour) opens no `--remote-debugging-port`; use the SDK flavour (`npx nw --remote-debugging-port=<port> --user-data-dir=<dir> target/site`).

**Errors.** A failed download, checksum or packaging step ends `npm run build` with a non-zero exit code. An interrupted download can leave a damaged file in the cache, which the next build would use again; the error message names the files to delete.

### 02_07. Build variants and compiler settings  {#SP_PLT_02_07}

> Implements: [C_PLT_03_04](./platform-bridge.concept.md#C_PLT_03_04). Code: `pom.xml`, `circuitjs1.gwt.xml`, `scripts/dev_n_build.js`, `package.json`.

**Variants.**

| Variant | Command | Output | Notes |
|---------|---------|--------|-------|
| Web | `npm run buildgwt` | `target/site/` | Static files. `npm start`, the live tests and the MCP tests run this folder. In a browser the NW.js manifest `package.json` and the MCP server script are inert. |
| Linux x64 desktop | `npm run build` | `out/linux-x64/CircuitJS1 Desktop Mod/` | Builds the web variant, then packages it ([§02_06](#SP_PLT_02_06)). |

`npm run package` packages the existing `target/site/` without a compile, so a folder that was just tested is shipped as it is; when the folder is absent it builds the web variant first, as `npm start` does. `npm run full` deletes `target/` and builds both variants.

**Versions.** `pom.xml` is the only place that names the GWT version (the `org.gwtproject:gwt` BOM) and the version of `gwt-maven-plugin`. Present values: GWT 2.13.1, plugin 1.4.0; the plugin needs Maven 3.9 or newer. The build runs on JDK 17, on a Linux host.

**Maven run.** The build script deletes `target/site/` and runs `mvn prepare-package -DskipTests`:

1. `javac` compiles the sources — a fast check before the long step.
2. The GWT compiler writes the module into `target/site/circuitjs1/`.
3. The static files of `war/` are copied into `target/site/`, without the files only development uses (the exclusion list is in `pom.xml`).

The run makes no WAR and no sources archive, and installs nothing into the local Maven repository. `target/site/` is deleted first because every compile gives its script a new name, and an old one would stay in the output.

**Compiler settings.** `pom.xml` sets them as properties, so a `-D` on the command line overrides one for a single run:

| Property | Value | Meaning |
|----------|-------|---------|
| `gwt.style` | `DETAILED` | readable names in the script |
| `gwt.draftCompile` | `true` | a fast compile without optimisation |

The module produces one script for all browsers (`collapse-all-properties`) and takes stack traces from the browser (`compiler.stackMode` = `native`) ([PL_PLT_DEC_01](./platform-bridge.plan.md#PL_PLT_DEC_01)).

**Development mode.** `npm run devmode` runs `mvn gwt:devmode`: it serves `war/` as static files on port 8888 and recompiles the module when the page is reloaded; the NW.js SDK opens that address. No servlet container is involved. The code server answers on port 9876; the compiler's unit cache of development mode lies in `target/gwt/gwt-unitCache/` (`pom.xml`, the `default-cli` execution), not in the project root.

**Errors.** A failed Maven run ends the npm script with a non-zero exit code, and packaging does not start.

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
| build | `npm run buildgwt` | clean or used `target/` | `target/site/circuitjs1/` holds one `*.cache.js`; the run makes no new `*.war` (files of an older build stay in `target/` until `npm run full` or `npm run clean`); nothing changes under `~/.m2/repository/com/lushprojects` |
| build | `npm run buildgwt`, then the live tests | — | the results equal those of the run before the compiler change |
| build | a Java error in the sources | — | exit code is not 0; `npm run build` does not package |
| development mode | `npm run devmode` | — | `http://127.0.0.1:8888/circuitjs.html` is served and the page loads the module |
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
| 2026-12-24 | §02_07: build variants (web, Linux x64 desktop), GWT 2.13.1, Maven run without WAR and install, compiler settings; §02_06: Linux x64 is the only desktop target. |
