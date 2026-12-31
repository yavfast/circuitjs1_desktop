# Task: The scope properties dialog fits the window

> **Task ID:** `task_20261231_123600_scope-dialog-height`
> **Created:** 2026-12-31 12:36
> **Last updated:** 2026-12-31 13:29
> **Status:** `done`
> **Contributors:** `main`
> **Autonomy:** `checkpoints`

## Current Work Item

| Field | Value |
|-------|-------|
| **Document** | [dialog-specialized.sp.md](../../docs/dialog-specialized.sp.md) §01 inventory, constants |
| **Pipeline phase** | `fix` — done: reviewed and committed on the developer's yes |
| **Role style** | `formal` — default |
| **Stage** | `working` — the application is in use and released (inferred) |
| **Traceable ID** | SP_DSP |

## Intent

- **Goal (why):** the developer's report: «діалог параметрів осцилографа має велике порожнє поле знизу, через що не вміщається на екрані»
- **Target state:** the dialog has no empty field at its bottom and fits the window; the developer's directive during the work: «Кнопки дій для діалогу завжди повинні бути видимі, а контент можна скролити, якщо не вміщається»
- **Expected result:** the dialog ends at its last item; in a window lower than its content the sections scroll and OK / Save as Default stay in sight

## Subtasks

### Subtask: fix
> Author: `main` — Created: 12:36 — Last updated: 2026-12-31 13:29 — Status: `done`

**Findings (measured, headless Chromium, window 1400×813):**
- the table of the sections is made with 26 rows (28 for a transistor) and filled to 22: four rows without a widget, 17 px each, are shown when the last section is open
- the dialog was 879 px high: the sections Trigger and History were added after the thresholds `displayAll` / `displayScales` were set

**Progress:**
- [x] Cause confirmed by a failing check (`dialogNoEmptyRows`) on the build before the fix
- [x] Fix: `Grid.resizeRows` to the last item; the sections in a `dialogScroll` panel, the buttons below it; `Dialog.contentResized()` at the end of `updateUi` (a section opens, rows of the manual scale come and go)
- [x] Verify: `npm run buildgwt` (once for the fix, once after the review's code finding); `node tests/live/harness.mjs scope_measure scope_display` — 20 and 18 checks pass (new: `dialogNoEmptyRows`, `dialogButtonsInSight` in a window 520 px high)
- [x] Docs sync: SP_DSP (inventory row, layout line, changelog); rule `DialogButtonsStayInSight` (RULE_STRUCT_011, `should`) from the developer's directive
- [x] Review by a clean-context subagent — round 1 PASS: no `must`; three `should` (the clamp only on a section toggle; the test's override without `finally`; the rule's index entry under the wrong heading) and four advisories; all fixed but advisory 7 (anchors after the clamp: no breakage found, left)
- [x] Commit sign-off — the developer's «ок», 13:29

**Activity:**
- 12:40 — decision: the directive on buttons is applied to this dialog and recorded as a rule for dialogs; the other dialogs are not changed here (none reported; a sweep is a todo candidate named in the report)
- 12:44 — unobserved: the dialog in WebKitGTK (the shell) — the check ran in headless Chromium only; the styles used (`calc`, `vh`, `overflow`) are plain CSS

**Work list — `fix`:** done · 1 item: 1 report (other dialogs were not swept for the new rule — named in the closing report)

## Shared Activity Log

- 12:36 [main] — created task
- 13:29 [main] — subtask "fix" → done; task → done: the dialog ends at its last item, its sections scroll above the buttons
