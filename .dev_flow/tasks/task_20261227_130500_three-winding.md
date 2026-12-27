# Task: Two transistors and a choke of three windings, a model by a sketch and a video

> **Task ID:** `task_20261227_130500_three-winding`
> **Created:** 2026-12-27 13:05
> **Last updated:** 2026-12-27 14:05
> **Status:** `done`
> **Contributors:** `main`
> **Autonomy:** `checkpoints`

## Current Work Item

| Field | Value |
|-------|-------|
| **Document** | `circuit` — [.dev_flow/cache/three-winding/](../cache/three-winding/README.md) |
| **Pipeline phase** | `verify` — the app is used to measure; its code does not change |
| **Traceable ID** | n/a |

## Intent

- **Target state:** «Зроби симуляцію для цієї схеми та визнач її характеристики»; «Роби все На віртуальному екрані»; «Пояснення до схеми: https://www.youtube.com/watch?v=1xfQPW-JPYQ»; «На ескізі можливі помилки. А також можуть бути не зображені паразитні опори, ємності та індуктивності. Внеси можливі поправки, щоб симуляція була наближена до демонстрації.»
- **Expected result:** a circuit file that opens in the app and its characteristics

## Subtasks

### Subtask: Model and characteristics
> Author: `main` — Created: 13:05 — Last updated: 14:05 — Status: `done`

**Decisions:**
- **Values.** From the video where the sketch has none; the rest is assumed and scanned (README).
- **Three circuits.** The one of the sketch, the one corrected to match the video, and the one with the ends of the windings swapped, which the meter of the author cannot tell apart.
- **Lamp.** A resistor: the thermal lamp element needs 0.4 s to warm up, a million steps and more.
- **Corrections.** The smallest set that gives an orange filament: one moved wire and one resistor. Rejected: 10 nF moved to a base (the frames show it as on the sketch), other joints of the windings (143 mW at most). A rival with the 10 nF behind the right resistor is kept in the README.

**Progress:**
- [x] Sketch and video read
- [x] Model, stability, scans; calculation and app agree
- [x] Files saved, opened again and measured: the same numbers
- [x] Corrected to match the video: plus on the other leg of the 10 nF, 100 Ohm at the right base, parasitics (README); saved, opened again, measured
- [x] Review by a clean subagent: no must, 7 should, 7 nit; all applied. The scans are kept in `variants.py` and were run again
- [x] Commit sign-off — the developer answered «Ок»
- [x] Commit

## Relevant Context

| Type | Name / Path | Note (added by) |
|------|-------------|-----------------|
| Result | `.dev_flow/cache/three-winding/README.md` | characteristics, corrections, assumptions, scans (main) |
| Circuits | `.dev_flow/cache/three-winding/three-winding-demo.txt`, `three-winding.txt`, `three-winding-swapped.txt` | with drawings (main) |
| Calculation | `.dev_flow/cache/three-winding/net.c`, `variants.py`, `osc.c` | (main) |
| Video | https://www.youtube.com/watch?v=1xfQPW-JPYQ | the demonstration (developer) |
