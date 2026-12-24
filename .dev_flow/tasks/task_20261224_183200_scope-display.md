# Task: the scope picture is wrong or lost

**ID:** task_20261224_183200_scope-display
**Status:** `done`
**Autonomy:** `full — "Продовжуй наступні задачі в автономному режимі, але перед початком кожної стискай контекст"`
**Source:** [TD_20261224_093025_scope-display-fix](../todos/upstream-fixes.md)
**Specs:** [SP_SCP_02_07](../../docs/scope-visualization.sp.md#SP_SCP_02_07), [SP_SCP_02_08](../../docs/scope-visualization.sp.md#SP_SCP_02_08), [SP_SCP_02_09](../../docs/scope-visualization.sp.md#SP_SCP_02_09)
**Last updated:** 2026-12-24 18:54

## Goal

The picture, the scales and the saved settings of a scope are right.

## Decisions (resolved, delegated)

- The scales of X and Y go into the fields of voltage and current of the text line: the program reads them from there, and the examples have them there. Upstream stores one scale per unit (9a637f50), which would lose one of two voltages.
- The X/Y scale fits by powers of two around the origin, as before, and now also gets smaller. The free range, the margin and the shared X axis of upstream (f81dcafd) are not taken: a new function, not a fix.
- A scope read from a file does not depend on "Save as Default" at all: with trigger and scale in the defaults, files without them would have changed.
- Found on the way: a manual scale in the first scope of a session was infinite (0 divisions, also in 943b76fa); a saved default that cannot be read stopped the creation of any scope; a default saved from an X/Y scope switched the trigger off in new ones.

- After the first review: "Separate" copies the manual scale, position, coupling and trigger of the scope it takes apart; before, the new scopes had none of them.

## Seen, not changed

- The program's text export of an X/Y scope written before this task holds other numbers than the picture had; they are only the start of the automatic scale.

## Progress

- [x] Reproduced: 10 of 13 checks of `scope_display` fail on e91bc4c; a trace highlighted while the splitter is dragged was not reproduced, its guard is taken from upstream
- [x] Contract, code, scenario `scope_display`, `XYScaleTest`
- [x] Review by a clean subagent: FAIL (the scale of an axis at exactly zero, a flat scope in the circuit stopped the simulation, defaults in JSON scopes, three smaller ones), then PASS; its three minor remarks are fixed, checked by the scenario only; commit

**Next:** none

## Activity

- 2026-12-24 18:32 `main` — started
- 2026-12-24 18:54 `main` — review passed, committed
