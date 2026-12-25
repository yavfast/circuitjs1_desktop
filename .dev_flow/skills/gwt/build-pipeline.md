---
skill: build-pipeline
domain: gwt
topics: [maven, gwt-compile, npm, nw-builder, packaging, java17]
source: onboard
updated: 2026-12-25
---

# Build Pipeline

## Context

circuitjs1 desktop is a dual-toolchain project: **Maven + GWT** compiles
Java to browser JavaScript; **npm + nw-builder** wraps the result into a
NW.js native desktop app. You must understand both halves before touching
`pom.xml` or `scripts/dev_n_build.js`.

## Key concepts

**Language level.** Java 17 source/target per `pom.xml` (RULE_STYLE_001).
GWT 2.13.1 is the compiler (the `org.gwtproject:gwt` BOM in `pom.xml` is
the only place that names the version; `gwt-maven-plugin` 1.4.0 needs
Maven 3.9+); it supports Java 17 syntax but emulates a **subset** of the
JDK. Forbidden: `java.awt.*`, `java.io.*`, threads,
reflection, `java.nio.*` (RULE_STYLE_002).

**Two build variants** (SP_PLT §02_07).
1. Web — `target/site/`: the GWT-compiled module in
   `target/site/circuitjs1/` (one `*.cache.js`: the module collapses all
   permutations) plus the static files of `war/`. `npm start`, the live
   tests and the MCP tests run this folder.
2. Linux x64 desktop — `out/linux-x64/CircuitJS1 Desktop Mod/`: the web
   variant packaged with NW.js by `nw-builder`. No other target is in the
   build script.

`war/circuitjs1/` is the module output of devmode only; a build never
reads it.

**Maven run.** `mvn prepare-package -DskipTests`: javac, then
`gwt:compile` straight into `target/site/`, then the copy of `war/`
(exclusions in `pom.xml`). No WAR, no install into `~/.m2`. The build
script deletes `target/site/` first — every compile names its script
anew. Compiler settings are the properties `gwt.style` (`DETAILED`) and
`gwt.draftCompile` (`true`); a `-D` overrides one for a single run, e.g.
`mvn prepare-package -DskipTests -Dgwt.draftCompile=false`.

**npm scripts** (`package.json`):

| Script | Purpose |
|---|---|
| `npm run dev` | Interactive menu of the steps below (node `scripts/dev_n_build.js`) |
| `npm run devmode` | `mvn gwt:devmode`: serves `war/` on port 8888 (static files), recompiles on page reload; opens the NW.js SDK on it |
| `npm run check` | `--checksteps`: lists which steps have run and when; it compiles nothing |
| `npm run buildgwt` | The web variant into `target/site/` |
| `npm run package` | `--package`: packages the existing `target/site/` without a compile |
| `npm run build` | `--buildall`: `buildgwt`, then `package` |
| `npm run full` | `--fullrebuild`: deletes `target/`, then `build` |
| `npm start` | `--rungwt`: NW.js SDK on `target/site/` (builds it when absent) |
| `npm run test:unit` | `mvn -q test`: plain-JVM JUnit tests in `src/test/` |

**GWT compile cost is the bottleneck.** A full compile is ~minutes; a
devmode recompile is seconds. Prefer `npm run devmode` for inner-loop
work; run `npm run buildgwt` before commit.

**JSNI is checked at GWT-compile time**, not Maven-compile time — many
bugs only surface during `buildgwt`, not during IDE/javac.

## Usage in this project

- Release version lives in `circuitjs1.java:39` (`versionString =
  "3.1.3js"`); bump on release (the value ends up inside exported
  `.circuitjs.txt` files).
- `shortRelaySupported = false` (`circuitjs1.java:43`) — compile-time
  flag for URL-shortened circuit sharing, disabled in this fork.
- The locale catalog is **fetched at runtime** (`circuitjs1.java:110-134`)
  from `GWT.getModuleBaseURL() + "locale_<lang>.txt"`, not baked into the
  compile. Translations live under `war/circuitjs1/`.
- `circuitjs.html` hosts the compiled module and the Dropbox SDK
  `<script>` required for ImportFromDropbox JSNI (see `jsni-patterns.md`).

## Pitfalls

1. **Do not add dependencies that pull `java.io.*` or reflection.** They
   compile via Maven but fail at GWT-compile time, often with cryptic
   `Line X: The method Y is not emulated` errors.
2. **`npm run buildgwt` is the minimum gate** (RULE_TEST_001). A
   Java-level compile error will not be caught by `mvn compile` alone
   because GWT's translator is stricter. `npm run check` compiles
   nothing.
3. **Locale fetch can silently fail at runtime** (`circuitjs1.java:50-53`
   `onError` only logs). If a translation file is missing after a
   release, non-English users see raw keys.
4. **NW.js version is pinned** in `package.json` only (`nw:
   "0.123.0-sdk"`; the build script derives the release version from it,
   SP_PLT §02_06). To raise it: change `nw` and its `allowScripts` key,
   `npm install`, `npm run test:mcp`, `npm run build`, start the packaged
   app, then check printing, Web Audio, clipboard and the native file
   dialogs (they touch browser APIs that differ between Chromium
   versions). The binary's folder name contains the version: get the path
   from `findpath()` of the `nw` package (ESM, asynchronous). Choice of runtime, versions and sizes
   (2026-12-23): `docs/desktop-runtime.spike.md`. What the package holds and
   what may be cut from it: [desktop-shell](desktop-shell.md).
5. **Devmode verification requirement** (RULE_TEST_002, RULE_TEST_005):
   after simulator-core or editor changes, exercise an analog, a
   digital, and a subcircuit example in devmode — a GWT compile alone is
   insufficient.
6. **Devmode writes the compiler's unit cache into the current folder**
   (`./gwt-unitCache`, about 100 MB) unless the system property
   `gwt.persistentunitcachedir` is set. `pom.xml` sets it for the
   command-line goals (execution `default-cli`), so the cache lands in
   `target/gwt/gwt-unitCache/` (seen 2026-12-24, GWT 2.13.1).
7. **Which parameters a `gwt-maven-plugin` goal has** is read from the
   plugin's own descriptor, not from memory — they changed between 1.x
   releases (`warName`, `codeServerPort` and `classpathScope` are not
   parameters of `gwt:compile` in 1.4.0):
   `unzip -p ~/.m2/repository/net/ltgt/gwt/maven/gwt-maven-plugin/<version>/gwt-maven-plugin-<version>.jar META-INF/maven/plugin.xml`.
   What a goal really gets: `mvn help:effective-pom`.
8. **The build deletes `target/site/` only.** A WAR, an exploded copy or
   a sources JAR of a build made before 2026-12-24 stays in `target/`
   until `npm run full` or `npm run clean`.

9. **Devmode needs a display; a check of its compile does not need a
   window.** `mvn gwt:devmode` with `-Djava.awt.headless=true` ends at
   once (`HeadlessException` from its Swing panel). `xvfb-run -a mvn -o
   gwt:devmode` runs it on a virtual display; once ports 8888 and 9876
   listen, `SITE_DIR=war LOAD_TIMEOUT_MS=420000 EVAL='<expression>' node
   tests/live/harness.mjs eval` loads the page in headless Chromium, the
   code server compiles it (about 25 s over a warm unit cache) and the
   expression runs in the devmode-compiled page. Stop the `java` process
   that holds port 9876 afterwards.

## References

- `package.json` (scripts, devDeps)
- `pom.xml` (Java 17, GWT 2.13.1, `gwt-maven-plugin` 1.4.0)
- `scripts/dev_n_build.js` (all npm entry points route here)
- README build section
- `.dev_flow/onboard/analysis/layer3__app-entry.md` §"onModuleLoad flow"
- Rules: RULE_STYLE_001, RULE_STYLE_002, RULE_TEST_001, RULE_TEST_002, RULE_TEST_005
