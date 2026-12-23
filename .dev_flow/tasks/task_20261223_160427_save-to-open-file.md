# Task: Fix — Save writes to the opened file

> **Task ID:** `task_20261223_160427_save-to-open-file`
> **Created:** 2026-12-23 15:45
> **Last updated:** 2026-12-23 16:40
> **Status:** `done`
> **Contributors:** `main`
> **Autonomy:** `checkpoints`

## Current Work Item

| Field | Value |
|-------|-------|
| **Document** | `code` — [SP_FBR_02_05](../../docs/browser-file-bridge.sp.md#SP_FBR_02_05), [PL_FBR Phase 7](../../docs/browser-file-bridge.plan.md) |
| **Pipeline phase** | `fix` — closed |
| **Traceable ID** | C_FBR · SP_FBR · PL_FBR |

## Intent

- **Goal (why):** Save must not lose the user's work (TD_20261223_153334_save-to-open-file).
- **Expected result:** Save changes the opened file; "modified" goes away only after a write; no file is overwritten with content the user has not seen.

## Subtasks

### Subtask: fix
> Author: `main` — Created: 15:45 — Last updated: 16:40 — Status: `done`

- [x] Spec, code, live scenario `user_save` (6 rows)
- [x] Review: round 1 FAIL (a stale or incomplete document could overwrite its file) → file stamp and link rules; round 2 FAIL (dropped wires and scopes, lost model names) → fixed as proposed, covered by the scenario, no third round
- [x] Checks: `user_save` 6/6 and agent `files` 11/11 on NW.js 0.64.1; `user_save` before the last fixes also on 0.123.0; 335 bundled examples load as text with nothing reported as left out
- [x] Commit sign-off
- Unverified: the real native dialog (cancel, overwrite question), Windows and macOS
