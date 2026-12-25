# Internal resistance, edges, voltage limit of sources

**Task ID:** task_20261225_230014_source-params
**Status:** `done`
**Started:** 2026-12-25 22:55
**Last updated:** 2026-12-25 23:08
**Autonomy:** full — "Продовжуй далі в автономному режимі. Роби все, що вважаєш за потрібне у цьому проєкті."
**Source:** TD_20261224_093025_source-params
**Contracts:** [SP_ESRC_02_08](../../docs/elements-sources.sp.md#SP_ESRC_02_08), [SP_ESRC_02_09](../../docs/elements-sources.sp.md#SP_ESRC_02_09), [SP_WFM_02_05](../../docs/waveforms.sp.md#SP_WFM_02_05)

## Problem

Sources were only ideal: a short or two sources side by side stopped the simulation, a square wave jumped, a current source reached any voltage. Circuits of Falstad's program with these parameters lost them.

## Decisions

- Zero by default: no node, no iteration, the same line in the file. Falstad's program gives a shorted ideal source 1 mΩ on its own; here it stays an error that is named, because 5000 A says nothing.
- The curve of the voltage limit has the middle of Falstad's and half its width, so that an open source stands within 1 % of the limit; the limit works for a negative current too, there it does not.
- Newton's method stops a step at the middle of the curve and finishes when the current agrees within a millionth; Falstad's program limits the steps in the fall and has no such test.
- Not for the sources with fields of their own at the end of the line (variable rail, external voltage, audio, data) nor for the antenna.
- The internal resistance has a row number of its own in the dialog (7) for every waveform, because sliders are saved with that number; `Editable.getRowAfter` leads over the gap.
- Left out: the high and low time instead of the frequency and the duty cycle. Sliders are saved with the number of the row, so a row that changes its meaning would turn a slider of the frequency into one of a time. The noise spectrum is left out too.

## Progress

- [x] Specification, code, texts (uk, ru), translation from XML
- [x] Live scenario `source_params` (26 checks), neighbours (xml_import, wiring_faults, agent_catalogue, falstad_curves, dialog_input, source_frequency, sliders, slider_scale, element_defects), unit tests
- [x] Review by a clean subagent: Review: two rounds, passed. Found and fixed: a slider of the frequency or the duty cycle became one of the internal resistance when the waveform changed; the leak of a current source was too big for picoamperes; commit
- Not checked: NW.js

## Current Work Item

**Next:** none

## Activity
- 2026-12-25 23:08 `main` — review findings fixed, committed
