# A latching relay with two coils

**Task ID:** task_20261226_013038_latching-relay
**Status:** `done`
**Started:** 2026-12-26 01:30
**Last updated:** 2026-12-26 01:41
**Autonomy:** full — «Продовжуй далі в автономному режимі. Роби все, що вважаєш за потрібне у цьому проєкті.»
**Source:** TD_20261224_093025_relay-models; upstream `8805404b` (`4dbbbab3`, `4bbcbc9d` for the rest)
**Contracts:** SP_EEM_02_06

## Problem

A latching relay had one coil that toggles; one with a set and a reset coil could not be drawn, and a file of Falstad's program with types 4 and 5 stopped the JSON export.

## Decisions

- The pulldown of open contacts and the relay models of an XML file were done before; named relay models in this program are left out: a relay is copied with its values, and a catalogue with a dialog, files and a scope per document costs more than it gives. Falstad's models are read into the values of the relay.
- Both coils know the same position; upstream lets each keep its own last act, so its reset and its new stamp lose the state.
- The position changes at the end of a step, so a failed step needs no rollback in the other coil.
- An example shows the relay with two push buttons.

## Progress

- [x] Coil, contact, formats, texts, documents, example
- [x] Live scenario `latching_pair`: 12 checks (7 of the first 9 fail on the build before); saved_pins, reset_repeats, state_after_load, operating_point, element_defects, agent_edit, render_text pass
- [x] A motor protection switch sets its contacts when it is stamped, and those of its own subcircuit only (an old defect the review found)
- [x] Review by a clean subagent: two rounds; fixed: after a reset the contacts of a motor protection switch stayed as the file had them, a switch in a subcircuit moved the contacts outside; the last fix, as the review proposed it, is covered by a check; commit

## Current Work Item

**Next:** none

## Activity

- 2026-12-26 01:30 — implemented and checked; not run in NW.js
- 2026-12-26 01:41 `main` — review findings fixed, committed
