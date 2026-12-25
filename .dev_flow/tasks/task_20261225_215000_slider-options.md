# Logarithmic sliders and steps

**Task ID:** task_20261225_215000_slider-options
**Status:** `done`
**Started:** 2026-12-25 21:50
**Last updated:** 2026-12-25 22:05
**Autonomy:** full — "Продовжуй далі в автономному режимі. Роби все, що вважаєш за потрібне у цьому проєкті."
**Source:** TD_20261224_093025_slider-options
**Contracts:** [SP_ADJ_01_03](../../docs/adjustable-sliders.sp.md#SP_ADJ_01_03), [SP_ADJ_02_03](../../docs/adjustable-sliders.sp.md#SP_ADJ_02_03), [SP_ADJ_02_06](../../docs/adjustable-sliders.sp.md#SP_ADJ_02_06), [SP_IOF_02_07](../../docs/io-framework.sp.md#SP_IOF_02_07)

## Problem

A slider over several decades of ohms or farads leaves all the small values in its first position. A value cannot be kept to whole steps. Seven examples of Falstad were taken with a linear slider in place of their logarithmic one.

## Decisions

- Limits, scale and step belong to each value, not to the scroll bar, so values that share a bar may have different ones.
- The bar keeps its 101 positions; the arrows and the wheel go to the next position that changes a value.
- Potentiometers that turn together need no new field of the element: sliders can be shared already. The group number of an XML file becomes a shared slider.
- The dialog tells a logarithmic scale with a limit of zero; a file with one is read as linear.
- Bit 1 of the flags and the last field of the `38` line are those of the original program.

## Progress

- [x] Code, specification, texts (uk, ru), seven examples
- [x] Live scenario `slider_scale` (18 checks, 13 of the first 16 fail on the build before); neighbours xml_import, dialog_input, sliders, history_steps, undo, paste, loadstate, falstad_curves; unit tests
- [x] Review by a clean subagent: PASS; the arrow skipped a step when the value lay between two, the list of sliders to share missed some after linked potentiometers, the step of an XML slider applies to those that share it: fixed, checks stepsBetween and xmlLinkedPots; commit
- Not checked: NW.js

## Current Work Item

**Next:** none

## Activity

- 2026-12-25 21:50 `main` — started
- 2026-12-25 22:05 `main` — review findings fixed, committed
