# Task: New functionality of the upstream repositories

> **Task ID:** `task_20261224_090346_upstream-adoption`
> **Created:** 2026-12-24 09:03
> **Last updated:** 2026-12-24 09:33
> **Status:** `done`
> **Contributors:** `main`
> **Autonomy:** `checkpoints`
> **Decision zone:** `concept`

## Current Work Item

| Field | Value |
|-------|-------|
| **Document** | adoption note — [pfalstad-circuitjs1.md](../../docs/ext_adoption/pfalstad-circuitjs1.md) |
| **Pipeline phase** | `adopt` |
| **Stage** | `working` — published fork with releases |
| **Traceable ID** | n/a |

## Intent

- **Goal (why):** the large refactoring makes syncing with the upstream repositories hard; the developer needs to know what is worth porting.
- **Target state:** every change of SEVA77/circuitjs1 and pfalstad/circuitjs1 since the fork is analysed.
- **Expected result:** a list of new functionality that can be ported to this project.

## Subtasks

### Subtask: upstream analysis and the port list
> Author: `main` — Created: 09:03 — Last updated: 09:33 — Status: `done`

**Progress:**
- [x] Fork points: SEVA77 `6edf7f8` (nothing after it), pfalstad `943b76fa` (3.1.3js, found by blob similarity)
- [x] All commit subjects after the base read; UI strings and classes compared with this project
- [x] Each listed commit checked for its branch and language; the listed defects compared with our code, not reproduced in the app
- [x] Two documents and the index row written
- [x] On the developer's request: all 922 commits compared for missing fixes (three read-only delegates, every location and commit checked); 18 fix and 33 feature records filed in the [register](../todos/_index.md)

**Activity:**
- 09:03 — `ext_repos/` added to `.gitignore`; clone of pfalstad/circuitjs1 there (the Java source is in its `origin/dev` branch)
