# Task: Old leftovers of the previous build and tooling

> **Task ID:** `task_20261224_190900_old-leftovers`
> **Created:** 2026-12-24 19:09
> **Last updated:** 2026-12-24 21:39
> **Status:** `done`
> **Contributors:** `main`
> **Autonomy:** `checkpoints`
> **Decision zone:** `concept` — always the developer's

## Current Work Item

| Field | Value |
|-------|-------|
| **Document** | `.dev_flow/roles/` (removed); follow-up of [task_20261224_140547_build-settings](task_20261224_140547_build-settings.md) |
| **Pipeline phase** | `commit` |
| **Role style** | `default` — default |
| **Stage** | `working` — the application is used daily; no public release channel of this fork |
| **Traceable ID** | `PL_PLT` (Phase 5 follow-up) |
| **Ticket** | n/a |

## Intent

- **Goal (why):** nothing of the old build and of the old tooling stays where it only takes space or misleads — request: «Прибери старе, що вже не буде використовуватися»
- **Target state:** no output of the build before GWT 2.13.1 in `target/` and in `~/.m2`; no npm package the scripts do not use; no agent role brief of a closed epic
- **Expected result:** the build, the packaging and the tests work as before; the next clean-context subagent gets no brief of the closed epic E_AGT

## Description

Change class: trivial — no behavior change. The developer answered the completion report of the build-settings task, which listed what was left over.

## Subtasks

### Subtask: remove the leftovers

> Author: `main` — Created: 19:09 — Last updated: 19:12 — Status: `done`

**Removed, untracked (no commit):**

| What | Size | Why unused |
|---|---|---|
| `target/circuitjs1mod-1.3.2/`, `target/circuitjs1mod-1.3.2.war`, `target/circuitjs1mod-1.3.2-sources.jar`, `target/maven-archiver/` | 192 MB | output of the build of 09:00, before the build stopped making a WAR |
| `~/.m2/repository/com/lushprojects/circuitjs1/circuitjs1mod/` | 75 MB | the WAR the old build installed; nothing depends on it and the build installs nothing now |
| `~/.m2/repository/org/gwtproject/{gwt,gwt-dev,gwt-user}/2.12.2`, `gwt-servlet/`, `net/ltgt/gwt/maven/gwt-maven-plugin/1.2.0` | 43 MB | the versions before the update; no `pom.xml` under `~/Projects` names them; Maven downloads them again if an old commit is built |
| `node_modules/maven` (`npm prune`) | under 1 MB | removed from `package.json` by 9a8a277; `esbuild` and `nw` checked after the prune |
| `.classpath` | 2 KB | an Eclipse file without `.project` and `.settings`; left the index in 9a8a277 (content in `9a8a277^:.classpath`) |
| the scratchpad of this session | 562 MB | logs and test output of the build-settings task |

**Removed, tracked (this commit):** `.dev_flow/roles/implementer.ai.md`, `.dev_flow/roles/reviewer.ai.md`, `.dev_flow/roles/_index.yaml` — overlays written for the phases of the closed epic E_AGT (another repository path and branch, GWT 2.12, `mvn clean install`, their own report format). The review of the build-settings task got the reviewer overlay and followed its report format in place of the one of the skill. The two links of [task_E_AGT](task_E_AGT.md) to these files are now plain text with the commit that holds them.

**Kept on purpose:**

| What | Why |
|---|---|
| `templates/` (locale helper of the original program) | still fits the locale files; not part of the build |
| `docs/ext_adoption/webnative.md` (names Inno Setup, NW.js 0.64.1) | an analysis dated 2026-06-21: a record of that date, not a description of the project |
| `out/nwjs_cache/`, `node_modules/nw/*.tar.gz`, `target/gwt/` | caches the current build and packaging read |
| the `getDumpType()` workaround ([element-base.plan.md](../../docs/element-base.plan.md)) | code in use; whether GWT 2.13.1 still needs it takes a compile of the element classes, which another task edits now |
| scratchpads of other sessions, `/tmp/circuitjs1-desktop/` | belong to other sessions and tasks |

**Progress:**

- [x] Survey: `target/`, `out/`, `node_modules`, ignored files, `~/.m2`, `.dev_flow/roles/`, root folders
- [x] Untracked leftovers removed: `target/` 354 → 162 MB, `~/.m2/repository` 267 → 150 MB; `npm ls` shows no extraneous package
- [x] Role overlays removed; links of `task_E_AGT.md` reworded
- [x] Review round 1 (clean-context subagent, level `quick`): PASS — no finding; every remaining reference to the removed overlays reads true, nothing live depends on them, the statements of this file agree with the repository
- [x] Commit sign-off (developer, 19:12): commit — yes; no push
- [x] Commit (paths of this task only)

**Next:** — (task closed; intent: met)

**Review Rounds:**

| Round | Baseline (tree) | Scope | Mode | Level | Result | carry_over |
|-------|-----------------|-------|------|-------|--------|------------|
| 1 | `4ff5316f727706fa1c9a146df5dddc6462f6d0e3` | full — first round | full | quick — a trivial-class change with no code; its reach is the references to the deleted files | PASS | none |
| 1 (second subtask) | `dda3994ee865036744b30be1dcdefec137694eca` | full — first round of the subtask | full | quick — two documents, no code; what matters is whether each statement about the code is true | FAIL: 4 blocking (`should`), 2 advisory | none after the fixes |
| 2 (second subtask) | delta from `dda3994ee865036744b30be1dcdefec137694eca` | delta | confirm — contained fixes of non-`must` findings | — | PASS | none |

**Unobserved:** no build was run after the removals — none of the removed files is read by `pom.xml`, `scripts/dev_n_build.js` or the tests (checked by search, not by a run).

### Subtask: the `getDumpType()` workaround, revisited

> Author: `main` — Created: 21:04 — Last updated: 21:39 — Status: `done`

The developer's «Продовжуй» (21:03) after the report that named this as the one open item; the tree was clean by then (the other session had committed).

Found by reading, no build (a script over `client/**/*.java` that matched 142 descendants of `CircuitElm`, then a search in each candidate): two concrete classes have no `getDumpType()` in their chain — `CustomCompositeChipElm` and `GraphicElm` (the base of `BoxElm`, `LineElm`, `TextElm`). `CircuitElm.getDumpCode()` catches the `IllegalStateException` of the default and returns null for "no text-format type"; `agent/Catalogue.measure()` reads it. So the non-abstract default is a contract in use: the method becomes abstract only after `CustomCompositeChipElm` gets an explicit "no text type" answer and `GraphicElm` (never instantiated itself) is made abstract — a contract change, not a cleanup.

Changed: the backlog item and the decision row of [element-base.plan.md](../../docs/element-base.plan.md) record the revisit and its result; [SP_ELB](../../docs/element-base.sp.md) §02_05, §03_01 and §05_01, [C_ELB](../../docs/element-base.concept.md) §1.2 and §3.2 and the rule file `rules/structure.md` now give both reasons for the default and name `getDumpCode()`; code untouched.

**Progress:**

- [x] Revisit by reading the code; backlog item and changelog of `docs/element-base.plan.md` updated
- [x] Review round 1 (clean-context subagent, level `quick`): FAIL — no `must`; 4 `should` (blocking: criticality unstated), all in documents: the spec still said "required" with no word of `getDumpCode()`; "cannot become abstract" claimed too much; the plan's decision row and the concept and the rule gave the compiler workaround as the only reason. All four fixed; the stale line numbers of the touched lines replaced by method names. The facts about the code were confirmed (exactly two concrete classes without the method; `agent/Catalogue` the only reader)
- [x] Review round 2 (`confirm`, main context): every prescribed fix is in the delta
- [x] Commit sign-off (developer, 21:39): commit — yes; no push
- [x] Commit (five files of this subtask)

**Next:** — (task closed; intent: met — the workaround stays, with the reason recorded)

**Unobserved:** whether GWT 2.13.1 still miscompiles an abstract `getDumpType()` for `OTAElm` — needs the abstract form, a compile and a run of an OTA circuit; not done, because the abstract form is not possible without a contract change.

## Coordination Notes

- 19:10 `main` — the tree holds the uncommitted files of `task_20261224_185500_wheel-and-zoom` (another session); none is touched. The commit of this task goes by an explicit path list.

## Blocking Issues

None.

## Shared Activity Log

- 19:09 — task opened from the developer's answer to the completion report of the build-settings task
- 19:11 — review friction: the reviewer's `cat` of the diff (235 lines) and its `git grep` output were cut by the context editor (16347, 7478 and 12781 characters set aside) and took extra reads
