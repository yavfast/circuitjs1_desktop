# Task: Build settings and GWT update

> **Task ID:** `task_20261224_140547_build-settings`
> **Created:** 2026-12-24 14:05
> **Last updated:** 2026-12-24 15:05
> **Status:** `done`
> **Contributors:** `main`
> **Autonomy:** `checkpoints`
> **Decision zone:** `concept` — always the developer's · `build targets` — request: «потрібно лише два варіанти збірки: web та linux desktop, інші додадуться при необхідності»

## Current Work Item

| Field | Value |
|-------|-------|
| **Document** | `code` — [PL_PLT Phase 5](../../docs/platform-bridge.plan.md), [SP_PLT_02_07](../../docs/platform-bridge.sp.md#SP_PLT_02_07) |
| **Pipeline phase** | `commit` |
| **Role style** | `default` — default |
| **Stage** | `working` — the application is used daily; no public release channel of this fork |
| **Traceable ID** | `C_PLT` / `SP_PLT` / `PL_PLT` |
| **Ticket** | n/a |

## Intent

- **Goal (why):** the build does only what is needed now and runs on the current GWT; nothing unused stays in the project settings
- **Target state:** two build variants, web and Linux x64 desktop; GWT at the current release; no unused build steps, dependencies or files
- **Expected result:** `npm run buildgwt` gives the web application, `npm run build` the Linux package; the live tests pass as before the change; the parallel task `task_20261224_133457_json-small-parts` is not disturbed (inferred from «Синхронізуйся з паралельним агентом»)

## Description

Carries out TD_20261224_130735_gwt-update and the developer's request of 2026-12-24 to check the project and build settings, remove what is unused and optimise.

## Audit findings (before the change)

| Where | Finding |
|---|---|
| `pom.xml` | GWT 2.12.2 (current 2.13.1); `gwt-maven-plugin` 1.2.0 (current 1.4.0) |
| `pom.xml` | the build runs `mvn clean install`: a 73 MB WAR, a 118 MB exploded copy and a sources JAR are made on every build, and the WAR is copied into `~/.m2` (75 MB); none is used |
| `pom.xml` | unused: `maven-site-plugin`, `maven-project-info-reports-plugin`, `maven-source-plugin`, `maven-war-plugin`, `gwt-servlet`, the `gwt:test` goal; plugin parameters that do not exist (`warName`, `codeServerPort`) |
| GWT module | two permutations of 18 MB each (Firefox and Chromium engines), `compiler.stackMode=emulated` (every statement instrumented) |
| `scripts/dev_n_build.js` | targets and menu items for Windows and macOS; `rm -rf target` followed by `mvn clean`; cleaning of a `gwt-unitCache` folder that does not exist; the npm package `maven` only starts `mvn` |
| `war/` | `web2exe.json` and `README.md` of an old packager (the first is shipped in the package); `WEB-INF/web.xml` for a servlet container that is not used |
| root | `.classpath` (tracked and ignored), `tmp/`, `tmp_nw_remote_debug.nw`; an older AI memory system: `ai_memory/`, `ai_mem.sh`, `ai_skills`, `.ai/`, `scripts/ai_skills_memory/`, `GEMINI.md`, `.github/` |
| `.gitignore` | `package-lock.json` ignored; a duplicate and a commented line |
| docs | `docs/project.md` names Inno Setup and Windows installers that are not in the project |

## Decisions

- `resolved (developer)` — PL_PLT_DEC_01: one permutation, native stack mode, draft compile for every build · PL_PLT_DEC_02: remove the older AI memory system · PL_PLT_DEC_03: keep `run_dev_web.sh`, `open_web_dbg.sh`, `run_release_debug.sh`, `run_dev_app.sh`; remove `debug_runner.js`, `debug-logger.js` — [PL_PLT Phase 5](../../docs/platform-bridge.plan.md)

## Subtasks

### Subtask: build settings and GWT 2.13.1
> Author: `main` — Created: 14:05 — Last updated: 15:05 — Status: `done`

**Goal:** design, change and check the build settings; update GWT.

**Phase start:** `▶ plan · chat українська / docs English · style default · rules testing (RULE_TEST_001, 006, 007), style (RULE_STYLE_001) · skills gwt/build-pipeline (updated 2026-12-24), gwt/desktop-shell (2026-12-24) · tools — · stage working`

**Progress:**
- [x] Audit of the settings; sync with the parallel agent
- [x] Concept §3.4, spec §02_07, plan Phase 5 drafted
- [x] Design sign-off — PL_PLT_DEC_01: (a) one script, draft; PL_PLT_DEC_02: (a) remove all; PL_PLT_DEC_03: keep four shell scripts, remove `debug_runner.js` and `debug-logger.js`; approved: GWT 2.13.1, build without a WAR, web and Linux x64 desktop only, removal of the old tools' files
- [x] Implement plan Phase 5 steps 1–5: `pom.xml`, `circuitjs1.gwt.xml`, `scripts/dev_n_build.js`, `package.json`, `.gitignore`, deletions, documents, skill, rule
- [x] One build: `npm run buildgwt` on 3dc055f plus the build files — success, 86 s, one `*.cache.js` of 13.6 MB (was two of 17.9 MB), `target/site` 18 MB (was 39 MB), no new WAR, `~/.m2` untouched
- [x] Tests on the new build: live 37 pass / 10 fail — 3 known before (`roundtrip`, `textfid`, `synth`), `draw_failures` is the parallel task's new scenario for code the build of 14:21 does not hold (fails the same on the GWT 2.12 build of 3dc055f) and leaves an error dialog that failed `scope_float`, `agent_docs`, `agent_ids`, `user_run` after it — the four and `history_marks` pass on the new build when run without it; `agent_bg` (timing) fails `r1SliceBound` on both builds under load — to run alone on an idle machine; unit 56 pass; `test:mcp` 65 pass / 0 fail / 24 skipped (bridge dependencies not installed, manual, groups not selected)
- [x] Acceptance checks of spec §05_01: devmode serves `http://127.0.0.1:8888/circuitjs.html`, code server on 9876, NW.js window opens, recompile succeeds; `npm run package` 10 s, the packaged application starts and loads the default circuit (its instance record carries the circuit's title)
- [x] Found by the devmode check: the unit cache landed in `./gwt-unitCache` (99 MB) — moved to `target/gwt/gwt-unitCache` by the `default-cli` execution in `pom.xml`; checked by a second devmode start; the compile execution's configuration is unchanged (effective POM)
- [x] Review round 1 (clean-context subagent): WARNINGS — no `must`; 9 `should` (blocking: criticality unstated) and 7 `prefer` (advisory). All nine fixed; of the advisory ones fixed: lock-file blank lines, the `gwt-unitCache/` ignore line, the plan's wording on two parameters, the index row, `isSiteBuilt()` with `circuitjs.html`, the build host in the spec
- [x] Review round 2 (`confirm`, main context): every prescribed fix is in the delta; `node --check`, `npm run package` (exit 0), `npm run buildgwt` (exit 0) after the fixes
- [x] Verify on the tree that is committed (6765a6c plus this task's files; build of 14:51, 77 s, one `*.cache.js` of 13.7 MB): `draw_failures`, `scope_float`, `agent_docs`, `agent_ids`, `user_run`, `history_marks`, `undo`, `paste`, `loadstate` pass; `roundtrip` and `textfid` fail as before with results identical to the GWT 2.12 build of the same commit (the parallel session's `site_6765a6c`; `roundtrip_summary.json` equal); `agent_bg` run alone passes (40 checks); `npm run check` lists the four steps
- [x] Commit sign-off (developer, 15:03): commit — yes; `docs/skills_graph_concept.md` stays removed; no push
- [x] Commit (paths of this task only; `.classpath` leaves the index, stays on disk)

**Review Rounds:**

| Round | Baseline (tree) | Scope | Mode | Level | Result | carry_over |
|-------|-----------------|-------|------|-------|--------|------------|
| 1 | `c7e60c5fbba256f767235e3bdca1238f2cae5e55` | full — first round | full | standard — a Standard change of build configuration, script and documents; criticality unstated | WARNINGS: 9 blocking (`should`), 7 advisory | none after the fixes |
| 2 | read as the delta from round 1's baseline; closed on the tree of the commit sign-off | delta | confirm — contained fixes of non-`must` findings | — | PASS | none |

Advisory findings left open: `.dev_flow/roles/implementer.ai.md` and `reviewer.ai.md` are briefs of the closed epic E_AGT (another repository path and branch, "GWT 2.12", `mvn clean install`); `docs/ext_adoption/webnative.md` cites Inno Setup "per project.md".

**Work list:** closed — no carry. Reported at the commit sign-off: the removal of `docs/skills_graph_concept.md` outside the approved list (confirmed), the kept `scripts/icons/`, `docs/project_context.yaml` and `.classpath` on disk, the corrected JUnit sentence of `CLAUDE.md`, agent decisions PL_PLT_DEC_04…08, PL_AUDIT_20260930_173830_DEC_01 resolved, todo TD_20261224_145600_history-marks-order, the second build. Unobserved: the failure path of the build script (read, not run); `npm run build` and `npm run full` as whole chains. Offered, not done: the `getDumpType()` workaround of `docs/element-base.plan.md` (its trigger, a GWT version change, has fired). After the commit: a message to the parallel session.

**Activity:**
- 14:50 — review friction: the role file `.dev_flow/roles/reviewer.ai.md` named in the brief is a brief of the closed epic E_AGT and conflicts with the report format of `phases/review.md` — the reviewer followed the brief; `package-lock.json` was left out of the review diff as generated, and its doubled newlines were found only from the snapshot; under zsh `git show $S:path` needs `"$S":path`; the brief did not say whether `history_marks` failed in the baseline full run
- 14:51 — the first build (14:21) no longer matched the tree to commit after the parallel commit 6765a6c; a second build was made from the final tree and the comparison with GWT 2.12 repeated on the same sources
- 14:20 — phase checklist files (`.dev_flow/checklists/`) not generated for `do`, `specification`, `plan`: the start items were walked from the sources in context; generation needs about 250 KB of skill text read for a task about build settings

## Coordination Notes

- 14:10 [main] — session «circuitjs1: моделі перезаписуються» (task_20261224_133457_json-small-parts): it builds in its own copy under `/tmp`, so the shared `target/` and `war/` are free; it does not touch `pom.xml`, `package.json`, `scripts/`, `README.md`, `CLAUDE.md`, `build-pipeline.md`; its uncommitted Java and `tests/live` changes are in the shared tree. Owed to it: a message when `pom.xml` moves to GWT 2.13.1, and one after the commit.
- 14:22 [main] — the parallel task is committed (3dc055f); its GWT 2.12 build of that commit is the baseline for the live tests; known failures before this task, by its word: `roundtrip`, `textfid` (part), `synth`; commits of both sessions go by explicit path lists, nothing is staged before the commit
- 14:39 [main] — the build of 14:21 was made from the shared tree while the parallel task `render-freeze` had started: the parallel session says its Java was written 14:22–14:25, after the build, so the build is 3dc055f plus this task's build files; the live comparison used the working tree's harness on both builds. Evidence limit: the six shared failures are equal by failed-check lists, not by a clean copy of HEAD
- 14:39 [main] — process: phase checklist files are absent (`.dev_flow/checklists/` holds `research.md` only); the gates were walked from the phase files
- 14:07 [main] — upstream: 0 incoming · 10 unpushed (oldest 4 hours)

## Blocking Issues

No blockers yet.

## Relevant Context

| Type | Name / Path | Note (added by) |
|------|-------------|-----------------|
| Concept | `docs/platform-bridge.concept.md` | §3.3 desktop runtime, §3.4 build variants — `main` |
| Spec | `docs/platform-bridge.sp.md` | §02_06 packaging, §02_07 build — `main` |
| Skill | `.dev_flow/skills/gwt/build-pipeline.md` | to update with the change — `main` |
| Todo | `TD_20261224_130735_gwt-update` | what GWT 2.13 changes for this project — `main` |
| Decision | `PL_AUDIT_20260930_173830_DEC_01` | release build profile; PL_PLT_DEC_01 answers it — `main` |

## Shared Activity Log

- 14:05 [main] — created task
- 15:05 [main] — task done: GWT 2.13.1, one compiled script, build without a WAR, web and Linux x64 desktop variants, old tooling removed
