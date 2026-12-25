# Task: `getDumpType()` becomes abstract

> **Task ID:** `task_20261225_082000_dumptype-abstract`
> **Created:** 2026-12-25 08:21
> **Last updated:** 2026-12-25 08:44
> **Status:** `done`
> **Contributors:** `main`
> **Autonomy:** `checkpoints`
> **Decision zone:** `concept` — always the developer's · `specification` — request: «зробити getDumpType() абстрактним»

## Current Work Item

| Field | Value |
|-------|-------|
| **Document** | `spec` — [element-base.sp.md](../../docs/element-base.sp.md) §01_04, §02_05, §03_01, §05_01, §06; plan [element-base.plan.md](../../docs/element-base.plan.md) Phase 11 |
| **Pipeline phase** | `commit` |
| **Role style** | `meticulous` — default |
| **Stage** | `working` — the application is used daily; no public release channel of this fork |
| **Traceable ID** | `SP_ELB` · `PL_ELB` Phase 11 |
| **Ticket** | n/a |

## Intent

- **Goal (why):** the compiler, not a throw at save time, names an element class that does not say which text-format type it has — request: «зробити getDumpType() абстрактним»; the backlog item `getDumpType()` of [element-base.plan.md](../../docs/element-base.plan.md) named what it takes
- **Target state:** `CircuitElm.getDumpType()` is abstract; an element with no text-format type says so with a value, not by leaving a default that throws; `GraphicElm` is abstract
- **Expected result:** the application builds on GWT 2.13.1 and saves, loads and lists every element type as before, the OTA among them (inferred: the old comment named a compiler fault with `OTAElm`)

## Description

Change class: standard — a contract of SP_ELB changes (§02_05, §03_01), no behaviour a user sees. Route: spec → plan → design sign-off → implement → build and live scenarios → review → commit sign-off.

Facts the design rests on, read from the code on 2026-12-25:

- Two concrete classes have no `getDumpType()` of their own or inherited: `CustomCompositeChipElm` (a drawing helper; `dump()` returns null, `hasDumpLine()` false; the JSON factory can still create it standalone) and `GraphicElm` (no `new GraphicElm` and no factory row; the base of `BoxElm`, `LineElm`, `TextElm`).
- Callers of `getDumpType()`: `CircuitElm.dumpTypeToken()` (used by `dump()` of `CircuitElm` and `VoltageElm`, and by `getDumpCode()`) and `CompositeElm.loadComposite()` (the type of an inner part read from a model line).
- `getDumpCode()` has one reader, `agent/Catalogue.measure()`; a null becomes `""` in the catalogue.
- The lowest text-format type in use is 65 (`'A'`); 0 is free.
- The old comment's advice ("try making small update to CompositeElm.java and try again") points at a stale incremental compile, the mode `npm run devmode` uses.

## Subtasks

### Subtask: abstract `getDumpType()`
> Author: `main` — Created: 08:21 — Last updated: 08:44 — Status: `done`

**Goal:** the spec, the plan phase and the code of the abstract `getDumpType()`, checked by one build and the live scenarios it touches.

**Phase start:** `▶ review · chat українська / docs English · style meticulous · rules structure (RULE_STRUCT_001), naming (RULE_NAMING_009), testing (RULE_TEST_006) · skills elements/element-authoring (2026-10-04, its default-site lines re-read in the code), gwt/build-pipeline (2026-12-24) · tools — · stage working`

**Progress:**
- [x] Facts read from the code (classes without the method, callers, free value)
- [x] Spec SP_ELB §01_04, §02_05, §03_01, §05_01, §06 and the concept wording
- [x] Work list `spec` walked — end items 3 (— 3) · check 0 · report 2 · open 0
- [x] Plan PL_ELB Phase 11
- [x] Work list `plan` walked — end items 1 (— 0) · check 0 · report 4 · open 0
- [x] Design sign-off — form of the "no text-format type" answer: A, the constant `NO_DUMP_TYPE`; devmode: one run, asked by the developer; approved: the spec, concept and plan edits and the five files of Phase 11
- [x] Code of Phase 11: `CircuitElm`, `CustomCompositeChipElm`, `GraphicElm`; RULE_STRUCT_001 and the skill `elements/element-authoring`
- [x] `mvn compile` clean; `npm run buildgwt` succeeded (one script, 14.2 MB); live `agent_catalogue` 36 checks and `undo` pass; `synth` fails on a subset of what the build of 2026-12-24 14:50 fails on (nothing new; `notCreated`, `exportFailed` empty); `describeType`: Resistor `r`, OTA `402`, CustomCompositeChip none, Text `x`, Box `b`, Line `423`, Scope `403`
- [x] One devmode compile on a virtual display, over the unit cache of 2026-12-24: OTA added and exported as a `402` line, the standalone chip added and written as no line, no page exception
- [x] Review round 1 (clean context, level standard): no blocking finding, three advisories; two applied and confirmed in round 2, the third left open for the developer
- [x] Harvest: the way to check a devmode compile without a window is pitfall 9 of the skill `gwt/build-pipeline`
- [x] Commit sign-off 1 — the developer: apply the review advisory first (the default `hasDumpLine()` answers from `getDumpType()`); no push
- [x] The advisory's code: `mvn compile` clean; second `npm run buildgwt` succeeded; `agent_catalogue` and `undo` pass, `synth` equal to the first run field by field; a document with a standalone chip and a resistor exports the resistor line only; review round 3 (confirm) passed
- [x] Commit sign-off 2 — the developer: commit, no push
- [x] Work list `review` walked — end items 2 (— 0) · check 0 · report 4 · open 0

**Activity:**
- 08:43 — the delta of round 3 between two snapshot trees also showed a commit of the other session (HEAD moved between the snapshots); the task's own paths were read from it by name
- 08:43 — the second build waited for a live harness run of another session to end: both use `target/site/`
- 08:40 — the open advisory became the developer's decision at the commit sign-off: the default `hasDumpLine()` reads `getDumpType()`; SP_ELB §02_05 and Phase 11 say so
- 08:38 — review advisory not applied: let the base `hasDumpLine()` answer from `getDumpType()` so that "no text-format type" is said once; it changes SP_ELB §02_05 again and needs a second GWT build
- 08:38 — reviewer friction: two of its listings were cut by the context editor (11.7 KB and 4.7 KB set aside), read in more calls
- 08:34 — verify ran before review: the build and the live scenarios are the checks the review reads; `synth` compared with a run on the packaged build of 2026-12-24 14:50, since no run record of the last build existed
- 08:24 — design sign-off: the developer asked for one devmode run, against the recommendation to check the full build only
- 08:21 — upstream: 0 incoming · 29 unpushed (oldest 22 hours)
- 08:21 — the uncommitted files of the task `examples-and-curves` (another session, `done`) share no path with this task; the build of this task compiles them too

## Review Rounds

| Round | Scope | Mode | Level | Baseline | Verdict | Carry-over (identity → severity, recurrence, prescribed fix[, bypassed list]) |
|-------|-------|------|-------|----------|---------|--------------------------------------------------------------------------------|
| 1 | full (round 1) | full | standard — a contract of the element base class changes, most of the diff is documents | `3210f37f8a27de765bd1c55e901266a5261a3824` | WARNINGS | — (advisories: `rules/structure.md:56#docs:hasDumpLine` → prefer, applied; `element-base.sp.md:350#docs:changelog-order` → prefer, applied; `CircuitElm.java:434#design:three-places` → prefer, open) |
| 2 | delta | confirm | — | `8d2f53d18087fe6b4ec9335248e6855617b09eb7` | PASS | — |
| 3 | delta (the advisory `CircuitElm.java:434#design:three-places`, applied on the developer's word) | confirm | — | `d30b4bf14761dadee60661a33e4a8e9363bdc1a6` | PASS | — |

## Coordination Notes

- 08:21 [main] — upstream: 0 incoming · 29 unpushed (oldest 22 hours)

## Blocking Issues

No blockers.

## Proportionality

## Relevant Context

| Type | Name / Path | Note (added by) |
|------|-------------|-----------------|
| Spec | `docs/element-base.sp.md` | §02_05 persistence contract, §03_01, §05_01 — `main` |
| Plan | `docs/element-base.plan.md` | Phase 11; the backlog item this task carries out — `main` |
| Rule | `.dev_flow/rules/structure.md` | RULE_STRUCT_001 names the default that throws — `main` |
| Skill | `.dev_flow/skills/elements/element-authoring.md` | the override table and pitfall 1 name the default that throws — `main` |

## Shared Activity Log

- 08:44 [main] — subtask "abstract `getDumpType()`" → done; task done
- 08:21 [main] — created task

---

*This is a shared file. Each contributor owns their own subtask block and their own tagged entries in shared sections. See `phases/status.md` (dev-flow skill) for the full protocol.*
