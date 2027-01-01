---
skill: build-pipeline
domain: gwt
topics: [maven, gwt-compile, npm, tauri-build, packaging, java17]
source: onboard
updated: 2026-12-30
---

# Build Pipeline

## Context

circuitjs1 desktop is a dual-toolchain project: **Maven + GWT** compiles
Java to browser JavaScript; **npm + the Tauri CLI (cargo)** builds the
native shell `src-tauri/` with that page inside and packages it. You must
understand both halves before touching `pom.xml` or
`scripts/dev_n_build.js`.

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
   permutations) plus the static files of `war/`. The live tests serve
   this folder; a build of the shell puts its files inside the program.
2. Linux x64 packages of the Tauri shell — `out/linux-x64-core/`: a deb,
   an rpm and a plain archive of the release program with the web variant
   inside (SP_DSH §02_10). No other target is in the build script. The
   shell and MCP tests run the debug program
   (`src-tauri/target/debug/circuitjs1-desktop`).

`war/circuitjs1/` is the module output of devmode only; a build never
reads it.

**Maven run.** `mvn prepare-package -DskipTests`: javac, then
`gwt:compile` straight into `target/site/`, then the copy of `war/`
(exclusions in `pom.xml`). No WAR, no install into `~/.m2`. The build
script deletes `target/site/` first — every compile names its script
anew. Compiler settings are the properties `gwt.style` (`DETAILED`) and
`gwt.draftCompile` (`false`: the optimized compile, since 2026-12-31);
the output folder is the property `circuitjs.siteDir`. A `-D` overrides
one for a single run. `npm run buildgwt:draft` is that run with
`-Dgwt.draftCompile=true` into `target/site-draft/` (44 s; the optimized
one 66 s, both over a warm unit cache).

**npm scripts** (`package.json`):

| Script | Purpose |
|---|---|
| `npm run dev` | Interactive menu of the steps below (node `scripts/dev_n_build.js`) |
| `npm run devmode` | `mvn gwt:devmode` only: serves `war/` on port 8888 (static files), recompiles on page reload; open `http://127.0.0.1:8888/circuitjs.html` in a browser yourself |
| `npm run check` | `--checksteps`: lists which steps have run and when; it compiles nothing |
| `npm run buildgwt` | The web variant into `target/site/` |
| `npm run package` = `package:core` | `--packagecore`: release build of the shell over the existing `target/site/` (no GWT compile unless the folder is absent), then deb, rpm and archive |
| `npm run build` = `build:core` | `--buildcore`: `buildgwt`, then `package` |
| `npm run full` | `--fullrebuild`: deletes `target/` (not `src-tauri/target/`), then `build` |
| `npm start` = `start:core` | `--runcore`: debug build of the shell with `target/site/` inside (builds the page when absent), then starts it detached; arguments after the flag go to the program |
| `npm run build:core:debug` | The same debug build without a start; checks that the program holds the page of `target/site/` |
| `npm run test:unit` | `mvn -q test`: plain-JVM JUnit tests in `src/test/` |
| `npm run test:core` / `test:shell-unit` / `test:shell` / `test:mcp` / `test:live` | Rust tests of the core; node tests of the shell seam; the core in a window on a virtual display; the MCP suite against the core (`CORE_BIN` names another program); the page in headless Chromium |

**GWT compile cost is the bottleneck.** A full compile is ~minutes; a
devmode recompile is seconds. Prefer `npm run devmode` for inner-loop
work; run `npm run buildgwt` before commit.

**JSNI is checked at GWT-compile time**, not Maven-compile time — many
bugs only surface during `buildgwt`, not during IDE/javac.

## Usage in this project

- Release version lives in `circuitjs1.java:39` (`versionString =
  "3.1.3js"`); bump on release (the value ends up inside exported
  `.circuitjs.txt` files).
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
4. **The desktop runtime is the Tauri shell; its engine is not shipped.**
   The Tauri CLI is pinned in `package.json` (`@tauri-apps/cli`), the
   crates in `src-tauri/Cargo.lock`; the page runs in the system's
   WebKitGTK 4.1, so the engine version is the user's, not the build's.
   A changed page reaches the program only through a build of the shell
   (`npm run build:core:debug`, not the Tauri command directly). Build
   forms, packages and their pitfalls: [desktop-shell](desktop-shell.md)
   (pitfalls 32, 33, 72–77). Choice of runtime (2026-12-23):
   `docs/desktop-runtime.spike.md`. (NW.js and `nw-builder` were removed
   on 2026-12-30.)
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
   until `npm run full` or the `clean` item of `npm run dev`
   (`node scripts/dev_n_build.js --clean`, which also deletes `out/`).

9. **Devmode needs a display; a check of its compile does not need a
   window.** `mvn gwt:devmode` with `-Djava.awt.headless=true` ends at
   once (`HeadlessException` from its Swing panel). `xvfb-run -a mvn -o
   gwt:devmode` runs it on a virtual display; once ports 8888 and 9876
   listen, `SITE_DIR=war LOAD_TIMEOUT_MS=420000 EVAL='<expression>' node
   tests/live/harness.mjs eval` loads the page in headless Chromium, the
   code server compiles it (about 25 s over a warm unit cache) and the
   expression runs in the devmode-compiled page. Stop the `java` process
   that holds port 9876 afterwards.
10. **An optimized compile inlines the functions the probe scenarios
   replace.** `mvn prepare-package -DskipTests -Dgwt.draftCompile=false`
   (style `DETAILED` kept) took 72 s and 2.8 GB at the peak and gave a
   script of 15.5 MB; a full-speed run is 1.1–1.8 times faster on it than on
   the draft script (measured 2026-12-31, five circuits, headless Chromium
   and WebKitGTK; table in SP_PLT §02_07).
   `solver_corpus` passes on it, but `solver_defects`, `solver_paths`,
   `solver_options` and `element_defects` fail at once (`probeInstalled`,
   or a harness error): they look up functions of the script by their
   long names, and the optimizer inlined or removed them. They run on the
   draft script: `npm run buildgwt:draft`, `npm run test:live:draft`.
   A second trap of the optimized script: a string literal used more than
   once becomes a variable (`$intern_123`), so a pattern over the script
   text that expects `f('Name'` finds only the names used once — the
   harness reader of element type names saw 79 of 188 until it followed
   the variables.
11. **A method a live scenario calls on a page object must be kept.** The
    optimizer turns a method with one implementation into a static function
    or inlines it, so it is no member of the object in the script. The
    Java method gets `@JsMethod // kept on the object for the live tests
    [SP_PLT_02_07]` (the build passes `-generateJsInteropExports`); it then
    is a member under its Java name in both scripts. One overload of a name
    per class may carry it (a clash is a compile error); `@DoNotInline`
    does not help (it leaves a static function). The harness helper says
    `no script method <name> … needs @JsMethod` when one is missing. With
    the flag the members of `java.util.List` are `size` / `getAtIndex`.

## References

- `package.json` (scripts, devDeps)
- `src-tauri/` (`tauri.conf.json`, `Cargo.toml`, `build.rs`), `docs/desktop-shell.sp.md` §02_10
- `pom.xml` (Java 17, GWT 2.13.1, `gwt-maven-plugin` 1.4.0)
- `scripts/dev_n_build.js` (all npm entry points route here)
- README build section
- `.dev_flow/onboard/analysis/layer3__app-entry.md` §"onModuleLoad flow"
- Rules: RULE_STYLE_001, RULE_STYLE_002, RULE_TEST_001, RULE_TEST_002, RULE_TEST_005
