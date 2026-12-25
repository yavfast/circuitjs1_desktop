# Analog multiplexer, gyrator, Norton amplifier

**Task ID:** task_20261226_005554_analog-elements
**Status:** `done`
**Started:** 2026-12-26 00:56
**Last updated:** 2026-12-26 01:11
**Autonomy:** full — "Продовжуй далі в автономному режимі. Роби все, що вважаєш за потрібне у цьому проєкті."
**Source:** TD_20261224_093025_analog-elements
**Contracts:** [SP_EOA_02_08](../../docs/elements-opamps-analog.sp.md#SP_EOA_02_08), [SP_EOA_02_09](../../docs/elements-opamps-analog.sp.md#SP_EOA_02_09), [SP_EOA_02_10](../../docs/elements-opamps-analog.sp.md#SP_EOA_02_10)

## Problem

Falstad's program got an analog multiplexer, a gyrator and a Norton amplifier. They were left out of its files, and four of its examples could not be taken over.

## Decisions

- Numbers 440–442: 431 and 432, which the record names, belong to controlled sources here.
- The Norton amplifier is an op-amp with a diode at each input, not a subcircuit of four parts as upstream. Its inputs both lie one diode drop above ground, as in the real part; upstream holds `in-` at 0 V.
- The first pin of upstream's amplifier is `in+`; the XML translator changes the pins over, in a subcircuit as well.
- The gyrator has a million times its resistance across each port, so one port may stay open.
- Upstream does not save the resistance of a gyrator (seen in its code): a file gives 1 kΩ, which is what that program shows after a load.
- `OpAmpElm` takes a missing JSON value from the element, not from the constants 15 V, −15 V and 100000: the same for an op-amp, and right for its subclass.

## Progress

- [x] Code, documents, texts in Ukrainian and Russian, four examples
- [x] Live scenario `analog_elements`: 17 checks (the build before has none of the elements); xml_import, falstad_curves, dialog_input, agent_docs, agent_catalogue, agent_edit, agent_models_sub, geom_posts, pin_names, element_defects, rotate_parts, mirrored_parts, render_text, reset_repeats, wire_joins and the unit tests pass
- [x] Review by a clean subagent: passed in two rounds; fixed: the text beside the mouse failed after the multiplexer got fewer select bits, limits of a cut line of the Norton amplifier, values that are not numbers, pins of a chip after updateElementProperties; commit
- Not checked: NW.js

## Current Work Item

**Next:** none

## Activity

- 2026-12-26 00:56: written, checked, sent to review
- 2026-12-26 01:11 `main` — review findings fixed, committed
