# Export to SPICE

**Task ID:** task_20261226_033709_spice-export
**Status:** `done`
**Started:** 2026-12-26 03:12
**Last updated:** 2026-12-26 03:59
**Autonomy:** full — «Продовжуй далі в автономному режимі. Роби все, що вважаєш за потрібне у цьому проєкті.»
**Source:** TD_20261224_093025_spice-export; upstream `d49acb2e`
**Contracts:** [SP_IOF_02_09](../../docs/io-framework.sp.md#SP_IOF_02_09), [SP_AGA_02_14](../../docs/agent-api.sp.md#SP_AGA_02_14)

## Problem

A circuit could not be taken to another simulator.

## Decisions

- Each element writes its own lines (`writeSpice`), in place of one exporter that knows all of them (upstream: about 2300 lines).
- What has no equivalent is left out and named first, never replaced in silence; what is simpler is named too.
- Dialect ngspice. Conditions in expressions are not read by LTspice.
- Logic is behavioural, with a lag of a quarter of a step; chips and the 555 are left out (a possible follow-up).

## Progress

- [x] Spec, code, texts in Ukrainian and Russian, manual §30, JS API, agent, MCP (`circuit_file` export `spice`)
- [x] 280 of 412 example circuits are exported whole (Falstad's exporter: 198)
- [x] Compared with a solver written from the SPICE definitions (no ngspice on this machine): about 256 of the 280 agree with the simulator within 2 %. The rest: samples on an edge, oscillators and chattering comparators, floating nodes, chaotic circuits, memristors; five where that solver does not converge, one too slow. Eight composed circuits with 60 elements of types that no example has agree
- [x] Live scenario `spice_export`: 31 checks (the first 23 were run on the build before: 20 fail); unit tests `SpiceValueTest`, `ExprParserTest`; MCP unit tests
- [x] Neighbours: agent_docs, agent_catalogue, dialog_input, command_search, shortcut_keys, scope_export, history_steps
- [x] Review by a clean subagent: Two rounds by a clean subagent: six must-fix findings in rare circuits (ground names, ideal sources on one net, capitals, sensed sources, odd powers, grounded pins) fixed and covered; round 2 passed, its two remarks taken over. Also run in NW.js; commit
- Not checked: ngspice and LTspice themselves, NW.js

## Current Work Item

**Next:** none

## Activity

- 2026-12-26 03:37 `main` — code applied; compared on all examples
- 2026-12-26 03:59 `main` — review findings fixed, committed
