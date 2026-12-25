# Saturable cores and the resistance of a coil

**Task ID:** task_20261226_012019_core-saturation
**Status:** `done`
**Started:** 2026-12-26 01:20
**Last updated:** 2026-12-26 01:30
**Autonomy:** full — «Продовжуй далі в автономному режимі. Роби все, що вважаєш за потрібне у цьому проєкті.»
**Source:** TD_20261224_093025_core-saturation; upstream `1f2bf901`, `f14e009c`, `7d20b7bc`
**Contracts:** SP_EMG_02_05

## Problem

Coils and transformers were linear at any current: no inrush, no blocking oscillator with a saturating core. Values of Falstad's files were ignored with a message.

## Decisions

- Upstream takes the inductance from the start of each step. Here the flux is the state of a step (implicit): the volt-seconds are exact at every step length, and the runaway that upstream had to fix cannot happen.
- The curve is that of upstream, so its files mean the same. A coil keeps a thousandth of its inductance; in a transformer the leakage does this (the thousandth there doubled the inductance of a full core and halved the inrush against upstream).
- The mode of the last step decides how a current is read from the voltages: the analysis after the DC operating point sets voltages before the first step.
- The new values stand after the voltages of the text line, so older files and older versions of this program read it.
- Tapped and custom transformers stay linear, as upstream.
- The recorded curve of the transformer is compared for the first half: later, one point near a knee differs by 14 %, and upstream's own scheme moves to our value when its step gets smaller (0.68, 0.80, 0.81 at 5, 0.5, 0.05 us for one such point).

## Progress

- [x] Model, formats, XML, dialogs, texts
- [x] Three examples, three recorded curves, unit test of the translator
- [x] Live scenario `core_saturation`: 17 checks (12 of the first 15 fail on the build before)
- [x] Neighbours: falstad_curves 48, xml_import, agent_catalogue, agent_edit, json_models, reset_repeats, operating_point, element_defects, saved_pins, state_after_load, rotate_parts
- [x] Review by a clean subagent: passed in the second round; fixed: a changed saturation current or inductance made the current of a saturating coil jump or stopped the run, an infinite limit in a file; commit

## Current Work Item

**Next:** none

## Activity

- 2026-12-26 01:20 — implemented and checked; not run in NW.js
- 2026-12-26 01:30 `main` — review findings fixed, committed
