# Task: Research — a lighter desktop shell than NW.js

> **Task ID:** `task_20261224_125508_light-shell-research`
> **Created:** 2026-12-24 12:55
> **Last updated:** 2026-12-24 13:40
> **Status:** `done`
> **Contributors:** `main`
> **Autonomy:** `checkpoints`
> **Decision zone:** `concept` — always the developer's

## Current Work Item

| Field | Value |
|-------|-------|
| **Document** | `spike` — [desktop-shell.spike.md](../../docs/desktop-shell.spike.md) |
| **Pipeline phase** | `research` |
| **Role style** | `exploratory` — default |
| **Stage** | `working` — the application is in use and released (inferred) |
| **Traceable ID** | n/a (spike; target concept C_PLT §3.3) |

## Intent

- **Goal (why):** the package on the official NW.js is about three times larger than before; find a lighter carrier for the desktop build.
- **Target state:** the developer knows which lighter shells exist, what a shell written for this project would be, and what each costs (inferred).
- **Expected result:** a comparison of NW.js with the ready-made alternatives and with a shell of our own, with a recommendation — request: «легша оболонка замість NW.js. Порівняти з існуючими альтернативами та з варіантом написати свою під цей проєкт».

## Description

A follow-up of [desktop-runtime.spike.md](../../docs/desktop-runtime.spike.md), which left the light shells unexamined. Asked after an `ask` on a TypeScript migration and on web and desktop builds. — `main`

## Subtasks

### Subtask: spike
> Author: `main` — Created: 2026-12-24 12:55 — Last updated: 2026-12-24 13:22 — Status: `done`

**Goal:** answer the three questions of the spike and bring the options back to the developer.

**Phase start:** `▶ research · chat Ukrainian / docs English · style exploratory · rules architecture (RULE_ARCH_008), testing (RULE_TEST_007) · skills gwt/build-pipeline, gwt/jsni-patterns, automation/agent-mcp-surface · tools — · stage working`

**Progress:**
- [x] Spike framed: questions, scope, time-box, the needs R1–R8, ideas of main before the sources
- [x] Investigated: two researchers (ready-made shells · a shell of our own) and five local probes of main (trimmed starts, the page in `chromium --app`, the `--app` window over the debugging port, archive sizes, the MCP bundle under Node and Bun)
- [x] Spike concluded: [desktop-shell.spike.md](../../docs/desktop-shell.spike.md) — ten alternatives, three options for C_PLT §3.3
- [x] Durable knowledge persisted: skill `gwt/desktop-shell.md` (new), two pitfalls in `automation/agent-mcp-surface.md`, a pointer in `gwt/build-pipeline.md`, cache entry `desktop-shell-spike`; the spike unblocks no decision record
- [x] Work list `research` walked — end items 7 (— 1) · check 0 · report 9 · open 1: open questions of the two reports → the spike's Conclusion, "Open questions", each with what would close it

**Activity:**
- 12:55 — the `ask` before this task missed [desktop-runtime.spike.md](../../docs/desktop-runtime.spike.md): it searched the docs for "TypeScript" only; found at this phase start through the Spikes list of `docs/_index.md`
- 13:00 — the first trimmed start opened on the developer's real display: `xvfb-run` does not override `WAYLAND_DISPLAY`; the probes now unset it and pass `--ozone-platform=x11` (pitfall 6 of `gwt/desktop-shell.md`)
- 13:11 — the size probe was stopped and replaced by a shorter one: zstd -19 of the full package ran over ten minutes; the full-package zstd figure is not measured
- 13:22 — delegates' friction: tool results were cut at 5–12 KB, below the 25 KB the briefs named (both researchers re-read in parts); the brief of researcher B excluded display work, so main ran the `--app` probes; the briefs lacked the compressed size of the application (3.2 MB); the cap of 15 sources left Neutralinojs, WebUI and Wails details unverified
- 13:22 — journal scan skipped: `.dev_flow/profile/` is absent and not ignored by git

## Coordination Notes

- 12:55 [main] — upstream: 0 incoming · 7 unpushed (oldest 3 hours)

## Blocking Issues

No blockers yet.

## Relevant Context

| Type | Name / Path | Note (added by) |
|------|-------------|-----------------|
| Spike | `docs/desktop-runtime.spike.md` | NW.js against Electron and Tauri; the binding to NW.js; the trial of 0.123.0 — `main` |
| Concept | `docs/platform-bridge.concept.md` §3.3 | the choice of the desktop runtime — `main` |
| Skill | `.dev_flow/skills/automation/agent-mcp-surface.md` | how the MCP server is hosted in the page — `main` |
| Skill | `.dev_flow/skills/gwt/desktop-shell.md` | what the NW.js package holds, what may be cut, the page outside NW.js — `main` |
| Cache | `.dev_flow/cache/desktop-shell-spike/` | probe scripts and the size report — `main` |

## Shared Activity Log

- 12:55 [main] — created task
- 13:22 [main] — {s:pin} segment `research`: two researchers and five local probes; no ready-made shell gives a few MB with a Chromium-grade engine and Node in the page; a shell of our own is feasible as a helper plus the installed Chromium-family browser (`--app`), shown by probes, not built; the present package can go 211 → 144 MB by trimming and xz; options A (trim), B (light edition in steps), C (smaller bundled engine) are in the spike's Conclusion — the choice is the developer's
- 13:22 [main] — subtask "spike" → done; task done (no commit: research route)
- 13:40 [main] — the developer asked for a commit («Закоміть ці зміни»); review round 1 — level `quick`, scope full, mode full, baseline `77237f089cff32e5293feaa217a302fca6f44a77`: WARNINGS, no blocking finding; the eight advisories applied and confirmed in the main context (locales 124 MB and 71 MB of `.pak.info`; ratios against the trimmed package 1.1–2.4; the helper size marked as not measured; the cache README names the two runs behind the report; `trim_start.sh` rejects an unknown variant; `appmode_probe.mjs` calls `import` without a shell); carry-over none

---

*This is a shared file. Each contributor owns their own subtask block and their own tagged entries in shared sections (Description paragraphs, Coordination Notes, Blocking Issues, Proportionality records, Relevant Context rows, Activity Log entries). Do not refactor others' content. Coordinate via Coordination Notes. See `phases/status.md` (dev-flow skill) for the full protocol.*
