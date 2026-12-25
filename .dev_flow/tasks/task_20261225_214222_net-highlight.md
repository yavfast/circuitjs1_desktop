# Highlight a whole net

**Task ID:** task_20261225_214222_net-highlight
**Status:** `done`
**Started:** 2026-12-25 21:42
**Last updated:** 2026-12-25 21:52
**Autonomy:** full — "Продовжуй далі в автономному режимі. Роби все, що вважаєш за потрібне у цьому проєкті."
**Source:** TD_20261224_093025_net-highlight
**Contracts:** [SP_EDI_02_09](../../docs/canvas-editor.sp.md#SP_EDI_02_09)

## Problem

In a dense circuit it is hard to see by eye what a wire is joined with, the more so through labels and grounds.

## Decisions

- Wires and pins of the net are marked over the circuit. The original program colours whole elements that touch the net, so a net of the ground colours most of the circuit.
- The net is found from the drawing: the node numbers are out of date in a stopped circuit after an edit. `agent/Connectivity` reads those numbers and names nets, so it is not used here.
- The other half of the original commit (the wheel changes N to P in transistors) is left out: the wheel zooms here.

## Progress

- [x] Code, specification
- [x] 4451 wires of 403 examples compared with the nodes of the simulator; live scenario `net_highlight` (12 checks, 7 of the first 11 fail on the build before), neighbours
- [x] Review by a clean subagent: PASS; the key held while a tab or the window changed left the net shown: it is a state of the session now and released on blur, check releasedElsewhere; a stale pin after a hover of a slider fixed; commit
- Not checked: NW.js, unit tests

## Current Work Item

**Next:** none

## Activity

- 2026-12-25 21:42 `main` — started
- 2026-12-25 21:52 `main` — review findings fixed, committed
