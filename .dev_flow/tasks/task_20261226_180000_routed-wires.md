# Wires around the elements

**Task ID:** task_20261226_180000_routed-wires
**Status:** `done`
**Started:** 2026-12-26 11:05
**Last updated:** 2026-12-26 11:59
**Autonomy:** full — «Продовжуй далі в автономному режимі. Роби все, що вважаєш за потрібне у цьому проєкті.»; this task: «Продовжуй 1 та 2» (2 = routed wires), «Паралельно можеш вдосконалювати інструменти для ші-агентів»
**Source:** TD_20261224_093025_routed-wires
**Contracts:** [SP_EDI_02_15](../../docs/canvas-editor.sp.md#SP_EDI_02_15), [SP_AGA_02_04](../../docs/agent-api.sp.md#SP_AGA_02_04)

## Problem

Every corner of a wire is drawn by hand, a moved element leaves its wires behind, and an agent has to find the coordinates of every corner.

## Decisions

- No element of its own for a routed wire, as the original program has: a way becomes plain wires at once. Files, older versions, the split of wires, the export and the agent know nothing new.
- The router works on marks of places and knows no circuit (`WireRouter`, unit tests); `RoutePlanner` puts the elements in; `WireFollower` lays the wires of moved elements.
- Following a moved element is an option, off at first: it gives up the form of the wires.
- `SymbolBody` moved out of `SymbolOverlap`: the layout check and the router take one model. For the way it is not enough (8 px less than the pins on each side): a chip is closed over its case, another part over the box of its pins.
- The agent's `wire` joins nets, not pins: the third wire to a pin would have no free side else. The editor's tool goes to the place the user chose.
- No way: the editor lays a straight wire, the agent gets `no_route`; a wire with a corner on a foreign pin would be a short.

## Progress

- [x] Spec, code, MCP schemas and texts, skill (toolsVersion 1.5), manual, uk and ru texts
- [x] Live scenario `routed_wires` (33 checks), unit tests `WireRouterTest`
- [x] Review by a clean subagent: round 1 FAIL (a contact between two followed wires, a scope lost on the way back, slow refusals), round 2 FAIL (a floating scope that stayed after the release); all fixed, the last one as proposed and covered by a check; commit

## Current Work Item

**Next:** none

## Activity

- 2026-12-26 11:37 `main` — code, scenario and documents done
- 2026-12-26 11:59 `main` — review findings fixed, committed
