# Text, shapes and the values beside the elements

**Task ID:** task_20261226_021614_text-and-shapes
**Status:** `done`
**Started:** 2026-12-26 02:12
**Last updated:** 2026-12-26 02:25
**Autonomy:** full — «Продовжуй далі в автономному режимі. Роби все, що вважаєш за потрібне у цьому проєкті.»
**Source:** TD_20261224_093025_text-and-shapes; upstream `bbabf4b0`, `e6293994`, `c0d39b90`, `ceb43618`, `bed5f27a`
**Contracts:** [SP_EGR](../../docs/elements-graphic-overlay.sp.md) §01_04, 01_05, 02_03, 02_04

## Problem

A text took a line break only as the characters `\\n` typed by hand, and a backslash at its end broke the reading. Boxes and lines had one look. The values beside the elements were always of 12 px and had no Ω.

## Decisions

- The colour is chosen by a check box, not by comparing with the default as Falstad's program does: a user on a white background can really have black.
- Filled boxes are drawn first instead of being moved to the front of the list, as Falstad's program does: the numbers of the elements, the hints and the history stay as they are.
- Not taken over: snapping of shapes off the grid, resizing with Shift, the look of the last shape for a new one.
- The size of the values and the sign of the ohm are settings of the program, as upstream.

## Progress

- [x] Spec, code, texts in Ukrainian and Russian
- [x] Unit test `textAndShapes`; live scenario `text_shapes`: 21 checks, 17 fail on the build before
- [x] Neighbours: render_text, agent_catalogue, agent_edit, dialog_input, rotate_parts, mirrored_parts, json_models, xml_import; a picture looked at
- [x] Review by a clean subagent: passed in the second round; the first found that the picture of a circuit with a filled box started over up to five times and then missed changes (fixed, check pictureOnce), documents of the settings behind, very large numbers (fixed); commit

## Current Work Item

**Next:** none

## Activity

- 2026-12-26 02:12 started
- 2026-12-26 02:25 `main` — review findings fixed, committed
