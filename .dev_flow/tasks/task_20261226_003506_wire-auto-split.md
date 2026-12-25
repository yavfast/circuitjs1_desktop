# Wires split by themselves

**Task ID:** task_20261226_003506_wire-auto-split
**Status:** `done`
**Started:** 2026-12-26 00:36
**Last updated:** 2026-12-26 00:55
**Autonomy:** full — "Продовжуй далі в автономному режимі. Роби все, що вважаєш за потрібне у цьому проєкті."
**Source:** TD_20261224_093025_wire-auto-split
**Contracts:** [SP_EDI_02_13](../../docs/canvas-editor.sp.md#SP_EDI_02_13)

## Problem

A pin in the middle of a wire or of a lead looks joined and has no contact; the program only marks it red. To join it, the wire had to be split by hand first.

## Decisions

- As in the original program, a gesture that ends with a pin on a wire or on a lead splits it; a new wire joins free pins and dots on its way.
- One rule for all gestures: what they brought together is joined, what lay so before is left. The pins before the gesture are kept from the press on.
- A part with two pins put onto a wire comes into the line; the original program shorts it. A voltmeter stays beside the wire.
- A drag of a row, a column or of everything joins nothing. Paste and the agent do not either: the agent gets `post_on_wire_body`.

## Progress

- [x] Code (`WireJoiner`), documents
- [x] Live scenario `wire_joins`, 29 checks (12 of the first 19 fail on the build before)
- [x] Neighbours: mouse_gestures, history_steps, undo, paste, toolbar_drag, selection_tools, shortcut_keys, net_highlight, grid_pins, rotate_parts, mirrored_parts, agent_edit
- [x] Review by a clean subagent: three rounds; fixed: old contacts at a shortened lead became joined, wires under a part were removed where nothing was put onto them, a release took seconds in large circuits; commit
- Not checked: NW.js, touch

## Current Work Item

**Next:** none

## Activity

- 2026-12-26 00:35: written, checked, sent to review
- 2026-12-26 00:55 `main` — review findings fixed, committed
