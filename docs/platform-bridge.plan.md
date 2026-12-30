# Implementation Plan: Platform Bridge  {#PL_PLT}

> **Code:** PL_PLT
> **Status:** completed
> **Created:** 2026-04-19
> **Updated:** 2026-12-30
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
| Client compile target | GWT 2.13 | one script for a browser and for the window of the desktop shell |
| URL opening *(removed with `PlatformUtils`, 2026-10-01)* | was: NW.js `nw.Shell.openExternal`, then `window.open`, then a system command that was never written | an external link is now the shell operation `links.openExternal` ([SP_DSH_02_05](./desktop-shell.sp.md#SP_DSH_02_05)) |
| CSS plumbing | thin JSNI-free sugar over `Style.setProperty` | minimal surface |

## Progress

- [DONE] Phase 1 — PlatformUtils (URL opening + probes) *(deleted 2026-10-01 as dead code, BL-A01)*
- [DONE] Phase 2 — GWTUtils (CSS sugar)
- [dropped] Phase 3 — System-command URL fallback *(its class was deleted 2026-10-01; the desktop shell opens external links, [SP_DSH_02_05](./desktop-shell.sp.md#SP_DSH_02_05))*
- [DONE] Phase 4 — NW.js 0.123.0
- [DONE] Phase 5 — Build settings and GWT 2.13.1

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
| Windows and macOS | menu items kept, not tested — replaced by Phase 5 (developer, 2026-12-24): the menu items and the targets are removed | the developer needs Linux x64 only for now (2026-12-23) |
| arm64 for Linux and Windows | not added | nobody asked; a new target is a specification change since Phase 5 (the targets table is gone) |

### Phase 5 — Build settings and GWT 2.13.1 [DONE]

Implements: [SP_PLT_02_07](./platform-bridge.sp.md#SP_PLT_02_07), [SP_PLT_02_06](./platform-bridge.sp.md#SP_PLT_02_06) (release targets). Carries out TD_20261224_130735_gwt-update.

1. `pom.xml`:
   - GWT BOM 2.13.1, `gwt-maven-plugin` 1.4.0.
   - Removed: `maven-site-plugin`, `maven-project-info-reports-plugin`, `maven-source-plugin`, `maven-war-plugin`, the `gwt-servlet` dependency, the `gwt:test` goal, the plugin parameters that do not exist for the goals in use (`warName`, `codeServerPort`), that repeat a default (`sourceLevel`) or have no effect in this project (`classpathScope`: no provided or system dependency; `localWorkers`: one permutation), the repeated compiler level.
   - Compiler settings as the properties `gwt.style` and `gwt.draftCompile`.
   - The module is compiled straight into `target/site/`; the copy of `war/` moves from the `install` phase to `prepare-package`.
2. `circuitjs1.gwt.xml`: one permutation, native stack mode (PL_PLT_DEC_01).
3. `scripts/dev_n_build.js`: Linux x64 is the only target; `mvn prepare-package` started directly (the npm package `maven` leaves `package.json`); `target/site/` deleted before a build, all of `target/` by `full` and `clean`; a shorter menu; `--package`; no cleaning of a `gwt-unitCache` folder that never exists.
4. Files that leave the project: `war/web2exe.json`, `war/README.md`, `war/WEB-INF/web.xml`, `tmp/`, `tmp_nw_remote_debug.nw`, `.classpath` (tracked although ignored); `.gitignore` without the duplicate and commented lines, and `package-lock.json` tracked from now on. More by PL_PLT_DEC_02 and PL_PLT_DEC_03.
5. Documents: README, `CLAUDE.md`, `project.md`, `_framework.md`, the "GWT 2.12" rows of the technology tables, the skill `gwt/build-pipeline`, the rules `style.md`, `naming.md` and `testing.md` (line references into `pom.xml`, the JUnit status), the build block of `JS_API.md`.
6. Checks, one compile: `npm run buildgwt`, `npm run test:live` compared with the previous run, `npm run test:unit`, `npm run test:mcp`, the start of `npm run devmode` with the page served, `npm run package` and the start of the packaged application.

**Decisions of the developer:**

Decision owner of the three: developer.

| ID | Level | Question | Options | Recommendation | Status |
|----|-------|----------|---------|----------------|--------|
| <a id="PL_PLT_DEC_01"></a>PL_PLT_DEC_01 | specification | Compiler output. Now: two permutations of 18 MB, emulated stack mode, draft compile. Answers PL_AUDIT_20260930_173830_DEC_01. | (a) one permutation and native stack mode, draft compile for every build; (b) as (a), and an optimised compile for `npm run build`, after a measurement of compile time and speed (two more compiles); (c) no change | (a): smaller and faster with one tested build; (b) ships code other than the tested one and doubles the checks | resolved (developer, 2026-12-24): (a) |
| <a id="PL_PLT_DEC_02"></a>PL_PLT_DEC_02 | plan | The older AI memory system: `ai_memory/` (96 files), `ai_mem.sh`, `ai_skills`, `.ai/`, `scripts/ai_skills_memory/`, `GEMINI.md`, `.github/`, `docs/context_rules/`, `docs/skills_rules/`, `docs/search_test_cases.md`. | (a) remove all of it (it stays in the git history); (b) leave it, outside this task | (a): `.dev_flow/` replaced it, and its instructions for other assistants point at files nobody updates | resolved (developer, 2026-12-24): (a). Removed with it by the executor, outside the list the developer saw: `docs/skills_graph_concept.md` (the concept of that system) — confirmed by the developer at the commit sign-off |
| <a id="PL_PLT_DEC_03"></a>PL_PLT_DEC_03 | plan | Helper scripts that repeat menu items or each other: `run_dev_app.sh`, `run_dev_web.sh` with `open_web_dbg.sh`, `run_release_debug.sh`, `debug_runner.js`, `debug-logger.js`. | keep the ones the developer names | keep `run_dev_web.sh` with `open_web_dbg.sh` (named in `CLAUDE.md`) and `run_release_debug.sh`; remove `debug_runner.js` and `run_dev_app.sh` | resolved (developer, 2026-12-24): keep `run_dev_web.sh`, `open_web_dbg.sh`, `run_release_debug.sh`, `run_dev_app.sh`; remove `debug_runner.js` and `debug-logger.js` |

**Decisions of the executor:**

Decision owner of the five: agent (plan-author); status of each: resolved (agent), 2026-12-24. None is at a level of the task's decision zone.

| ID | Level | Question | Choice | Why |
|----|-------|----------|--------|-----|
| <a id="PL_PLT_DEC_04"></a>PL_PLT_DEC_04 | plan | Packaging type in `pom.xml` | `war` stays, the build stops at `prepare-package` | the lifecycle up to that phase is what the build needs; `gwt-app` brings module generation the project does not use |
| <a id="PL_PLT_DEC_05"></a>PL_PLT_DEC_05 | specification | Clean policy | `target/site/` before every build, all of `target/` on request | an old script must never stay in the output; whether the kept compiler work folder shortens a compile was not measured (the task ran one compile) |
| <a id="PL_PLT_DEC_06"></a>PL_PLT_DEC_06 | plan | Other Maven plugins and JUnit | versions unchanged | not asked; their newest releases are betas or a major step |
| <a id="PL_PLT_DEC_07"></a>PL_PLT_DEC_07 | plan | `nw-builder` 4.28.1 → 4.28.2 | unchanged | the runtime was updated and checked on 2026-12-23. **Superseded 2026-12-30:** `nw-builder` left the project with NW.js ([C_DSH_DEC_02](./desktop-shell.concept.md#C_DSH_DEC_02)); the packages are made by the packaging tool of the shell ([SP_DSH_02_10](./desktop-shell.sp.md#SP_DSH_02_10)) |
| <a id="PL_PLT_DEC_08"></a>PL_PLT_DEC_08 | plan | `package-lock.json` | tracked | the direct dependencies are pinned, the transitive ones are not |

## Backlog

No open item. The three items transcribed from the analysis "Issues" section
concerned `PlatformUtils` — the system-command fallback of `openURL`, its
Desktop API strategy outside NW.js, and negative tests of URL opening. The
class was deleted on 2026-10-01 (BL-A01), and since the removal of NW.js an
external link is opened by the desktop shell, through its system tool
([SP_DSH_02_05](./desktop-shell.sp.md#SP_DSH_02_05)); its tests are those of
[SP_DSH_05](./desktop-shell.sp.md#SP_DSH_05).

## Changelog

| Date | Change |
|------|--------|
| 2026-04-19 | Initialized from existing codebase via onboard procedure |
| 2026-12-23 | Phase 4: NW.js 0.123.0. |
| 2026-12-24 | Phase 5: build settings and GWT 2.13.1. |
| 2026-12-30 | PL_DSH Phase 12, the removal of NW.js: Technology Decisions and the backlog no longer name NW.js as the present runtime; Phase 3 dropped; PL_PLT_DEC_07 (`nw-builder`) marked superseded. Phases 4 and 5 are kept as they were carried out. |
