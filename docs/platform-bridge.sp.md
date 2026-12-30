# Platform Bridge — Specification  {#SP_PLT}

> **Code:** SP_PLT
> **Status:** active
> **Created:** 2026-04-19
> **Updated:** 2026-12-30
>
> **Concept:** [C_PLT](./platform-bridge.concept.md)
> **Depends on specs:** — (Layer 0)
> **Used by specs:** ActionManager, MenuManager, CircuitRenderer, CircuitEditor, UndoManager, CircuitLoader, JsonCircuitImporter specs (populated at Layer 3), [SP_DSH](./desktop-shell.sp.md)
> **Plan:** [platform-bridge.plan.md](./platform-bridge.plan.md)
>
> CSS-on-Widget helpers (`GWTUtils`); the manifest of the web variant and where
> the desktop packaging is specified (§02_06); build variants and compiler
> settings (§02_07); links and files from outside (§02_08, §02_09). The desktop
> runtime itself — the shell, its windows, starts and packages — is specified in
> [SP_DSH](./desktop-shell.sp.md). The contracts of the removed `PlatformUtils`
> (§02_01–§02_03) are kept as they were written, for their reserved IDs.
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

> Implements: [C_PLT_03_03](./platform-bridge.concept.md#C_PLT_03_03). Code: `war/package.json`, `scripts/dev_n_build.js`, `package.json`.

**Runtime.** The desktop application is the desktop shell of [SP_DSH](./desktop-shell.sp.md): a native core that shows the compiled page in the system's web engine. Its packages, their content, the engine it needs and the errors of a packaging run are specified in [SP_DSH_02_10](./desktop-shell.sp.md#SP_DSH_02_10) and [SP_DSH_02_09](./desktop-shell.sp.md#SP_DSH_02_09). This section holds what the page's side of the build contributes.

**The manifest of the web variant.** `war/package.json` holds the name, the version and the description of the application, and nothing else. It is the one source of the application version: the build of the web variant copies it into `target/site/`, and the desktop shell takes the version from it (`AppInfo.version`, [SP_DSH_01_04](./desktop-shell.sp.md#SP_DSH_01_04); "Versions" of [SP_DSH_02_10](./desktop-shell.sp.md#SP_DSH_02_10)). In a browser the file is inert.

**Release targets.** Linux x64 is the only desktop target: `npm run build` packages it, and it is the one that is tested (developer's decisions, 2026-12-23 and 2026-12-24). The build script carries no other target.

**Linux menu entry.** The menu entry of a package works from any folder: it names no path of the build machine. How the system packages and the plain archive each do this is in [SP_DSH_02_10](./desktop-shell.sp.md#SP_DSH_02_10).

**Tool versions.** `package.json` names the version of the packaging tool of the shell (`@tauri-apps/cli`); the version of the shell itself is named in the core's dependency manifest ([SP_DSH_02_10](./desktop-shell.sp.md#SP_DSH_02_10), "Versions").

**Network use.** The program makes no network request of its own, and the build needs the network only for declared dependencies ([SP_DSH_02_10](./desktop-shell.sp.md#SP_DSH_02_10), "Network").

### 02_07. Build variants and compiler settings  {#SP_PLT_02_07}

> Implements: [C_PLT_03_04](./platform-bridge.concept.md#C_PLT_03_04). Code: `pom.xml`, `circuitjs1.gwt.xml`, `scripts/dev_n_build.js`, `package.json`.

**Variants.**

| Variant | Command | Output | Notes |
|---------|---------|--------|-------|
| Web | `npm run buildgwt` | `target/site/` | Static files that any web server can serve. The live tests run this folder; the desktop variant holds it. In a browser the manifest `package.json` is inert, and every operation of the shell seam is refused ([SP_DSH_01_01](./desktop-shell.sp.md#SP_DSH_01_01)). |
| Linux x64 desktop | `npm run build` (the same: `npm run build:core`) | `out/linux-x64-core/`: a deb, an rpm and a plain archive | Builds the web variant, then the native core with the page inside and its packages ([SP_DSH_02_10](./desktop-shell.sp.md#SP_DSH_02_10)). Needs Rust and the system's WebKitGTK 4.1; the web variant does not. |

`npm run package` (the same: `npm run package:core`) packages the existing `target/site/` without a compile, so a folder that was just tested is shipped as it is; when the folder is absent it builds the web variant first. `npm run full` deletes `target/`, then builds the web variant and the packages. `npm start` (the same: `npm run start:core`) makes a debug build of the shell with the existing `target/site/` inside and runs it; `npm run build:core:debug` makes that build without a start.

**Versions.** `pom.xml` is the only place that names the GWT version (the `org.gwtproject:gwt` BOM) and the version of `gwt-maven-plugin`. Present values: GWT 2.13.1, plugin 1.4.0; the plugin needs Maven 3.9 or newer. The build runs on JDK 17, on a Linux host.

**Maven run.** The build script deletes `target/site/` and runs `mvn prepare-package -DskipTests`:

1. `javac` compiles the sources — a fast check before the long step.
2. The GWT compiler writes the module into `target/site/circuitjs1/`.
3. The static files of `war/` are copied into `target/site/`, without the files only development uses (the exclusion list is in `pom.xml`).

The run makes no WAR and no sources archive, and installs nothing into the local Maven repository. `target/site/` is deleted first because a compile of changed sources gives its script a new name, and an old one would stay in the output.

**Compiler settings.** `pom.xml` sets them as properties, so a `-D` on the command line overrides one for a single run:

| Property | Value | Meaning |
|----------|-------|---------|
| `gwt.style` | `DETAILED` | readable names in the script |
| `gwt.draftCompile` | `true` | a fast compile without optimisation |

The module produces one script for all browsers (`collapse-all-properties`) and takes stack traces from the browser (`compiler.stackMode` = `native`) ([PL_PLT_DEC_01](./platform-bridge.plan.md#PL_PLT_DEC_01)).

**Development mode.** `npm run devmode` runs `mvn gwt:devmode`: it serves `war/` as static files on port 8888 and recompiles the module when the page is reloaded. The page is opened in a browser at `http://127.0.0.1:8888/circuitjs.html`; no desktop window is started. No servlet container is involved. The code server answers on port 9876; the compiler's unit cache of development mode lies in `target/gwt/gwt-unitCache/` (`pom.xml`, the `default-cli` execution), not in the project root.

**Errors.** A failed Maven run ends the npm script with a non-zero exit code, and packaging does not start.

### 02_08. Links and files given to the program  {#SP_PLT_02_08}

> Implements: [C_PLT_03_05](./platform-bridge.concept.md#C_PLT_03_05). Code: `DesktopOpen`, `LoadFile`, `DocumentManager`. Where the arguments come from and which window gets them is the desktop shell's contract ([SP_DSH_02_06](./desktop-shell.sp.md#SP_DSH_02_06)).

**Link.** `circuitjs1://open?<parameters>`; the scheme and `open` in any letter case, a slash before `?` is accepted (browsers add it).

| Parameter | Meaning |
|-----------|---------|
| `ctz` | the circuit, `LZString.compressToEncodedURIComponent` of any format the program reads |
| `running` | `true` starts the simulation of the circuit; otherwise it is stopped |

Other parameters are ignored. The circuit opens as [SP_DOC_02_09](./document-model.sp.md#SP_DOC_02_09) says.

**Local web address.** The address of our own web version on this computer (`http(s)://` with the host `localhost`, `127.0.0.1` or `[::1]`, or `file://`) with `ctz` in its query is read as the link above, with the same parameters. The program takes the circuit out of the address and sends no request. An address of another site is ignored: its circuit format may differ.

**File.** An absolute path or a `file://` address of an existing regular file. It opens as with File → Open ([SP_FBR_02_02](./browser-file-bridge.sp.md#SP_FBR_02_02)), with its path, so Save writes to it; the size limit is the same, 2 MB. A relative path is ignored: the running program does not know the folder of the second start.

**Where the arguments come from.** The desktop shell reads the arguments of a first and of a second start, sorts them into open requests — a link, a file, a link that is too long — and hands them to one window as the core event `open` ([SP_DSH_02_06](./desktop-shell.sp.md#SP_DSH_02_06), OpenRequest of [SP_DSH_01_05](./desktop-shell.sp.md#SP_DSH_01_05)). The page reads no command line. Its part:

    FUNCTION DesktopOpen.start(sim):                  // the last step of start-up, in a window of the desktop shell only
        listen for the core event `open`; say app.hello
        ON open(requests): open each in its order — the circuit of a link, the file of a path — with one message per failure

- A page opened by File → New Window, and a page that was reloaded, get no start arguments: the shell gives each request once, to one window.
- A link over 30000 characters (`LINK_MAX` of [SP_DSH_01_09](./desktop-shell.sp.md#SP_DSH_01_09)) reaches the page as the request `too-long`; a link of that length that reaches `DesktopOpen` by another way is refused with the same message.

**Errors.** One message per link or file: a link without a readable circuit; a link that is too long; a file that does not exist, cannot be read or is too large.

### 02_09. Taking over the links of the scheme  {#SP_PLT_02_09}

> Implements: [C_PLT_03_05](./platform-bridge.concept.md#C_PLT_03_05). Code: `MenuManager`; the operations `links.handlerState` and `links.setHandler` of the shell seam, which the desktop shell carries out ([SP_DSH_02_05](./desktop-shell.sp.md#SP_DSH_02_05)).

Options → **Open circuitjs1:// Links in This Program** (a check item; Linux desktop only, absent elsewhere). It is on when the handler file exists and names this copy of the program. The item appears when the shell has answered that the links are supported, a moment after the menu is built.

- **On:** writes `$XDG_DATA_HOME/applications/circuitjs1-desktop.desktop` (default `~/.local/share`), then runs `xdg-mime default circuitjs1-desktop.desktop x-scheme-handler/circuitjs1`. An error is shown and the file is removed again.
- **Off:** removes that file. Nothing else is touched.

The entry has `MimeType=x-scheme-handler/circuitjs1;` only: circuits have no file type of their own, and the program must not become the default for every text file. It appears in the menu and under "Open with", so a `.txt` circuit opens from a file manager.

`Exec` starts the program directly with the link as its one argument; the path of the program is absolute, and a path with a character the Desktop Entry Specification reserves is in quotes ([SP_DSH_02_05](./desktop-shell.sp.md#SP_DSH_02_05)). No script stands between the entry and the program.

**A long link.** A sender of links is promised 30000 characters. A longer link does not end the running program and opens nothing: the shell takes it out of the arguments and the user gets the message of §02_08 ([SP_DSH_02_06](./desktop-shell.sp.md#SP_DSH_02_06); the limit as measured, [SP_DSH_05_04](./desktop-shell.sp.md#SP_DSH_05_04)).

`gio open` and `kde-open` start an entry whose program path has spaces; `xdg-open` outside a desktop environment does not: it does not read the quotes of `Exec` (measured 2026-12-28). There the program must lie in a folder without spaces or `$`, `%` — which holds for a program installed by a system package.

## 03. Validation Rules  {#SP_PLT_03}

- *(removed with `PlatformUtils`)* `openURL`: null/empty URL → false, no side effects.
- `setStyles`: varargs length must be even.
- *(removed with `PlatformUtils`)* JSNI calls are guarded against missing globals (`nw`, `window.open`).

## 04. State Transitions  {#SP_PLT_04}

N/A — stateless utilities.

## 05. Verification Criteria  {#SP_PLT_05}

### 05_01. Functional Expectations  {#SP_PLT_05_01}

| Contract | Scenario | Input | Expected outcome |
|----------|----------|-------|------------------|
| openURL *(removed)* | NW.js available | `"https://example.com"` | `nw.Shell.openExternal` called; returns true |
| openURL *(removed)* | browser only | same | `window.open` called; returns true |
| openURL *(removed)* | null | `null` | false, no side effects |
| setStyles | even pairs | `"color","red","font-size","12px"` | both properties set |
| packaging | `npm run build` on Linux | version of `war/package.json` | `out/linux-x64-core/` holds the three files of [SP_DSH_02_10](./desktop-shell.sp.md#SP_DSH_02_10) with that version in their names; the About page of the started program shows it ([SP_DSH_05_01](./desktop-shell.sp.md#SP_DSH_05_01), row "a static page") |
| packaging | a step of the run fails | — | exit code is not 0; no later step starts; the files of the run before stay |
| build | `npm run buildgwt` | clean or used `target/` | `target/site/circuitjs1/` holds one `*.cache.js`; the run makes no new `*.war` (files of an older build stay in `target/` until `npm run full` or `node scripts/dev_n_build.js --clean`); nothing changes under `~/.m2/repository/com/lushprojects` |
| build | `npm run buildgwt`, then the live tests | — | the results equal those of the run before the compiler change |
| build | a Java error in the sources | — | exit code is not 0; `npm run build` does not package |
| development mode | `npm run devmode` | — | `http://127.0.0.1:8888/circuitjs.html` is served and the page loads the module |
| link | program not running / running with other tabs | `circuitjs1://open?ctz=…` | one new tab with the circuit; the other tabs stay |
| link | two windows are open | same | the window [SP_DSH_02_06](./desktop-shell.sp.md#SP_DSH_02_06) names opens it, once |
| link | `running=true` / absent | same | the new tab runs / is stopped |
| link | damaged, or without a circuit | `circuitjs1://open?ctz=x` | a message; no tab |
| link | longer than 30000 characters | as an argument of a first or a second start | a message; the running program goes on |
| local web address | as an argument | `http://localhost:8000/circuitjs.html?ctz=…` | the circuit opens; no request is sent |
| file | path with spaces and quotes; `file://` address | first and second start | a tab linked to the file |
| arguments | page reloaded; File → New Window | started with a link | not opened again |
| take over the links | on, `xdg-open circuitjs1://…`, off | — | the circuit opens; the entry is gone after "off" |
| setStyles | odd pairs | `"color"` alone | IllegalArgumentException |

### 05_02. Invariant Checks  {#SP_PLT_05_02}

| Invariant | Verification method |
|-----------|--------------------|
| `setStyles` pair length even | argument check in each call |

### 05_03. Integration Scenarios  {#SP_PLT_05_03}

| Scenario | Preconditions | Steps | Expected result |
|----------|--------------|-------|-----------------|
| Help menu URL *(removed)* | `ActionManager` hooked | user clicks Help → `openURL(helpUrl)` | external browser/tab opens |
| Flex layout setup | editor init | `GWTUtils.setStyles(panel, "display","flex", "flex-direction","column")` | DOM updated |

### 05_04. Edge Cases and Boundaries  {#SP_PLT_05_04}

| Case | Input | Expected behavior |
|------|-------|-------------------|
| `openURLWithSystemCommand` fallback *(removed)* | NW.js absent and `window.open` throws | logs; returns false (stub path) |
| popup blocker *(removed)* | non-user-gesture context | `window.open` returns null; openURL returns false |

## Changelog

| Date | Change |
|------|--------|
| 2026-04-19 | Initialized from existing codebase via onboard procedure |
| 2026-10-01 | `PlatformUtils` contracts removed (dead code, BL-A01). |
| 2026-12-23 | §02_06: desktop runtime and packaging (NW.js 0.123.0, official build). |
| 2026-12-24 | §02_07: build variants (web, Linux x64 desktop), GWT 2.13.1, Maven run without WAR and install, compiler settings; §02_06: Linux x64 is the only desktop target. |
| 2026-12-28 | §02_08, §02_09: links `circuitjs1://` and files given to the program; taking over the scheme. |
| 2026-12-29 | PL_DSH Phase 3: §02_08, §02_09 — the arguments of a start, the agreement among windows and the handler of the links are code of the shell seam (`war/js/shell.js`); `DesktopOpen` handles open requests; `LinkHandler` removed; a link over 30000 characters given directly is refused as too long. |
| 2026-12-30 | PL_DSH Phase 10: §02_07 the third variant, the packages of the Tauri shell (`npm run build:core`, `npm run package:core`). |
| 2026-12-30 | Review of PL_DSH Phase 10: §02_07 `npm run full` names its two variants; the compiled script gets a new name when the sources changed. |
| 2026-12-30 | PL_DSH Phase 12, the removal of NW.js: the desktop runtime is the shell of [SP_DSH](./desktop-shell.sp.md). §02_06 holds the manifest of the web variant and refers to SP_DSH_02_10 for the packages; §02_07 has two variants and the present npm scripts, and development mode opens no desktop window; §02_08 — the arguments are read by the shell (SP_DSH_02_06), the page keeps `DesktopOpen`; §02_09 — the entry starts the program directly, `open-link.sh` is gone and the shell limits a long link; §03 and §05 — the rows of the removed `PlatformUtils` are marked, the packaging and link rows state the present behaviour. |
