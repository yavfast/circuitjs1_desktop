# Drag elements from the toolbar

**Task ID:** task_20261225_232416_toolbar-drag
**Status:** `done`
**Started:** 2026-12-25 23:24
**Last updated:** 2026-12-25 23:41
**Autonomy:** full — "Продовжуй далі в автономному режимі. Роби все, що вважаєш за потрібне у цьому проєкті."
**Source:** TD_20261224_093025_toolbar-drag
**Contracts:** [SP_EDI_02_10](../../docs/canvas-editor.sp.md#SP_EDI_02_10)

## Problem

An element could only be placed in two steps: choose it, then draw it on the circuit; the mode stayed on it afterwards.

Found on the way: `setMaxTimeStep` and `setTimeStep` of the JS API left capacitors and coils with the old step (0.48 V instead of 3.16 V in a probe).

## Decisions

- As in the original program since 2026, with four differences: the element is held by its middle; a ground and a rail stand the usual way up; let go outside the circuit, nothing is placed (there it stays at its last place inside); a gate and an op-amp get the length their body needs.
- The gesture of a press on the canvas is used, with its history step, its release and its lost release, so there is no second way to finish an element.
- Both calls of the JS API now go through the simulator, which stamps the circuit again. The bar of the time step was always right.
- The icon of a palette does not change by a drag, because the mode does not.

## Progress

- [x] Specification, code
- [x] Live scenario `toolbar_drag`, 16 checks; check `timeStep` in `reset_repeats`
- [x] Neighbours: mouse_gestures, undo, history_steps, shortcut_keys, net_highlight, scope_export, rotate_parts, source_frequency, operating_point
- [x] Review by a clean subagent: passed in two rounds by a clean subagent; commit
- Not checked: NW.js

## Current Work Item

**Next:** none

## Activity
- 2026-12-25 23:24 `main` — implemented and checked, review started
- 2026-12-25 23:38 `main` — review: another mouse button during the drag placed two elements, a switch held by its key stayed pressed, a drag back onto the icon chose its mode; all fixed. The extended scenario found that a dragged capacitor was drawn before it was laid out (error window), fixed
- 2026-12-25 23:41 `main` — review findings fixed, committed
