# Measuring in the scope

**Task ID:** task_20261225_234554_scope-measure
**Status:** `done`
**Started:** 2026-12-25 23:35
**Last updated:** 2026-12-25 23:55
**Autonomy:** full — "Продовжуй далі в автономному режимі. Роби все, що вважаєш за потрібне у цьому проєкті."
**Source:** TD_20261224_093025_scope-measure
**Contracts:** [SP_SCP_02_11](../../docs/scope-visualization.sp.md#SP_SCP_02_11), [SP_SCP_02_04](../../docs/scope-visualization.sp.md#SP_SCP_02_04), [SP_SCP_02_05](../../docs/scope-visualization.sp.md#SP_SCP_02_05)

## Problem

The scope told the value at one point only. The distance of two points, the peak-to-peak value, the phase and the level of a line of the spectrum had to be worked out by hand.

Found on the way: with a trigger the cursor used the time base of the picture before, so on a running circuit it jumped away from the mouse and told a wrong time.

## Decisions

- As in the original program: a drag with the left button, two new readings, 0 dB at the highest line.
- Differences from it: the value difference goes from the earlier point to the later one (there the time has no sign and the value has); the start follows the trigger; the frequency of the interval is shown too; a scope in the circuit does not measure, because a drag moves it.
- The phase comes from the whole periods the other readings use, not from the largest line of an FFT, whose angle depends on where the picture is cut. It is told of two voltages too, not only of a voltage and a current.
- Bits 24 and 25 of the flags: 22 and 23 are taken here. JSON has the new keys only when they are set, so other files do not change.
- Left out: charge as a value of a scope, brightness and colour of X/Y pictures (optional in the record).

## Progress

- [x] Specification, code, unit tests
- [x] Live scenario `scope_measure`, 18 checks (11 fail on the build before)
- [x] Neighbours: scope_readings, scope_display, scope_export, scope_float, mouse_gestures
- [x] Review by a clean subagent: two rounds by a clean subagent: the logarithmic spectrum of signals under 1e-8, a drag out of the window, a change of the tab during a drag fixed; passed; commit
- Not checked: NW.js, touch

## Current Work Item

**Next:** none

## Activity
- 2026-12-25 23:45 `main` — implemented and checked, review started
- 2026-12-25 23:55 `main` — review findings fixed, committed
