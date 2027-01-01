---
skill: agent-run-behaviour
domain: automation
topics: [agent-run, determinism, reset, initial-state, throughput, sweep, time-step, quantization, rng, noise, stop-trigger, convergence, solver-quality]
source: prototype
updated: 2026-12-31
---

# How Agent API runs behave: determinism, initial state, throughput, time-step traps

## Context

Measured for [docs/circuit-script-language.spike.md](../../../docs/circuit-script-language.spike.md) (Entry 2, 2026-10-02).
- **Build:** the draft-compiled `target/site` build.
- **Browser:** the live harness `eval` scenario in headless Chromium 153 — not the desktop shell's engine (the system WebKitGTK since 2026-12-30; throughput numbers were not re-measured there, solver steps per second were equal on the one machine compared, [gwt/desktop-shell](../gwt/desktop-shell.md) pitfall 15).
- **Runs:** in a background document.
- **Timing:** page-side; MCP overhead is not included.

The defects found there were fixed in `722f9f9` (2026-10-02, E_AGT fix round); the Pitfalls below give the state after that fix. The measurements were taken before it.

Read it before writing sweeps, Monte Carlo or repeatable checks over `run` ([SP_AGA](../../../docs/agent-api.sp.md) §02 `run`), or when the C_AGS skill tells agents how to run experiments.

## Key concepts

- **Determinism.** With `reset: true` and the same span, repeated runs were bit-identical. SP_AGA §02_10 and C_AGA_03_04 now state it as "from reset; noise sources excepted".
  - Circuits covered: RC, relaxation oscillator, buck converter, class-D, 555, two oscillators, a 20-BJT op-amp, and a VCVS loop forced into step halving and forced steps.
  - It held across:
    - a stopped vs. a free-running visible tab (different slice boundaries);
    - fixed vs. adaptive step;
    - two browser sessions.
- **Three different starting states:**
  - **Fresh import:** the state saved in the file.
  - **Reset:** initial conditions.
  - **Run without `reset`:** continues from where the last run ended (`tStart` = previous `tEnd`).

  Example: a relaxation oscillator runs at 113 Hz from the file state, but after a reset its capacitor reaches only 0.149 V in 20 ms. An experiment must name its start.
- **Changing a value for the next run point.** `applyEdits [{op: "set", id, properties: {...}}]` (atomic, re-analyses, clamps reported as `value_adjusted`), then `run {reset: true}`. That is two calls per sweep point; there is no batch operation.
- **Large circuits: a reset run costs one stamp.** Since 2026-10-05 a `reset: true` run resolves its probes on the node analysis and stamps once, after the reset (before, it stamped twice: a 2000-node linear grid paid 2 × 21.7 s of dense LU). The stamp is still O(m³) per analysis — see `simulator/solver-performance.md`; a sweep over a large circuit pays it on every edit.
- **Throughput.** A 20-point sweep, each point an edit plus a reset run:

  | Circuit | Steps/s | Per run | 20-point sweep |
  |---|---|---|---|
  | RC, 5 elements, 1001 steps | 60k | 27–36 ms | 0.67 s (~1780 runs/min) |
  | Relaxation oscillator, 2001 steps | 19k | 107–129 ms | ~500 runs/min (estimated) |
  | Buck converter, MOSFET + diode, 2001 steps | 9.3k | 217–270 ms | 5.0 s (~240 runs/min) |
  | 20-BJT op-amp, 107 elements, 5000 steps | 1.5k | 3.3 s | 68 s (~18 runs/min) |

  - Fixed cost is ~8 ms per `run` and 3.5–31 ms per `applyEdits`.
  - A free-running visible tab cuts throughput to 50–65 %.
  - Concurrent runs in one app instance take turns on one JS thread, so there is no parallel speedup.
  - A non-converging circuit drops to ~85 steps/s.

## Usage in this project

- **Pass `reset` explicitly on every run** of a sweep or Monte Carlo point.
- **The first sample is the solved start state, or the first timestep.** Since `722f9f9` a run samples its start state only when the circuit is solved (`CircuitSimulator.isSolved`). After an import, an edit or a reset the first sample follows the first timestep, so `samples` = `steps` (otherwise `steps + 1`). Before the fix that sample read unsolved nodes as 0 V.
- **Set the time step with `simControl` `configure`** when the file's step does not suit the experiment. Since `722f9f9` both a loaded and a configured step are kept exactly, also across tab activation.
- **Bound every run with `budgetMs`** (100 ms–120 s). Chain runs without `reset` for longer spans.
- **Check solver issues before trusting a waveform.** On non-convergence the solver recovers with gmin/shunt panic levels and forced steps instead of stopping. A run reports `convergence_failed` once, `solver_stop` and the `recovering` flag (`DiagnosticsOps.java:80`).

## Pitfalls

- **Time-step quantization — fixed in `722f9f9`** (audit BL-D01).
  - Before the fix, text import and tab activation called `Scrollbar.setValue`, which fired the slider command and rewrote `maxTimeStep` to the nearest 1-2-5 value capped at 10 µs (15.625 µs → 10 µs on import; a configured 1 ms → 10 µs on activation).
  - Code now moves the bar with `setValueWithoutCommand`; only a user moving the bar sets a table step (see [simulator/time-step-control](../simulator/time-step-control.md) pitfall 6).
  - On a build older than `722f9f9`, call `configure` after the import and do not activate the tab afterwards.
- **Noise is not reproducible.**
  - Noise sources draw from one static, unseeded `java.util.Random` (`RandomUtils.java:7`, used by `NoiseWaveform`).
  - The random numbers of oscillating gates and op-amps come from a generator of the circuit that starts anew with every reset and load (`CircuitSimulator.solverRandom`, SP_SIM_02_05, since 2026-12-25). Before that latches such as `jkff.txt` settled at random.
  - Monte Carlo draws must be made by the client, with its own seed, and applied with `applyEdits`.
- **`goodIterations` belongs to the circuit** (since 2026-12-25). Before, it was a local of `stepLoop`, and the results of a circuit that halves its step (`ujtosc.txt`) depended on where a slice ended.
- **What a reset keeps:** switches, the angle of a motor, the contents of an SRAM (also what an earlier run wrote). Relays go back to the position the circuit was opened with.
- **A stop trigger ends an agent run** (since `722f9f9`, SP_AGA_DEC_05). A `StopTriggerElm` firing during a run ends it with reason `stop_trigger`, adds a `stop_trigger` warning naming the element, and clears the running flag. A trigger that fired before the run (free-running) is cleared at run start. Before the fix it only cleared the free-run flag.
- **Physics limits.**
  - The temperature is fixed at 27 °C (`Diode.java:67-68`).
  - No element has tolerances.
  - Only transient analysis exists; the UI "Find DC Operating Point" is likely a no-op (unverified).
  - The step is fixed and halves only on Newton failure, with no truncation-error control or breakpoints. Accuracy rests on the chosen step.
- **The bundled `ujtosc.txt` fails at analysis** ("Exception in UNI1.stamp(): TypeError").

## Throughput measured on 2026-12-31 (run-speed spike)

Headless Chromium 159, a background document, runs without probes, steps per second on the draft build / on an optimized GWT compile: `lrc.txt` (7 elements) 76 600 / 120 700; `multivib-a.txt` 11 100 / 21 800; `opint-invert-amp.txt` (20 BJT, 107 elements) 2 130 / 3 050; `alu74181.txt` 3 490 / 3 760; a 300-section diode ladder 512 / 595. About a fifth of the wall time of every run is the overhead of slices (the zero-timer yield and the interface updates on slice entry), whatever the circuit. Several runs at once need an engine instance per Web Worker; the GWT script does not load in a Worker as built ([docs/run-speed.spike.md](../../../docs/run-speed.spike.md), M5).

## Throughput of the optimized compile, both engines (2026-12-31, task one-run-speed)

Since PL_PLT Phase 6 `target/site/` is the optimized compile. Steps per second of a full-speed run on a background document, draft / optimized script of the same sources, medians of three runs:

- Headless Chromium: `lrc.txt` 83 100 / 127 800; `multivib-a.txt` 14 800 / 22 900; `opint-invert-amp.txt` 2 370 / 3 180; `alu74181.txt` 4 170 / 5 160; diode ladder of 300 sections 566 / 641.
- WebKitGTK 4.1 (MiniBrowser on a virtual display, the engine of the shell's window): 96 700 / 172 000; 22 800 / 32 700; 3 460 / 4 170; 6 200 / 7 700 (run alone); 864 / 1 180. WebKitGTK is 1.2–1.8 times faster than Chromium on the same script here.
- In WebKitGTK a figure depends on what the page ran before: `alu74181.txt` after `lrc.txt` drops to about 6 000–6 400 on both scripts, and one session gave 3 290 on the optimized script. Compare scripts in sessions with the same order of circuits, and repeat a surprising figure before believing it.
- Since PL_APC Phase 10 (same day) the next slice starts as a page task (`util/PageTask`, a message channel) and not on a zero-delay timer: the idle tenth of the wall time is gone (10.8 % → 1.4 %), steps per second rose 1.12–1.13 over the figures above (`lrc.txt` 145 500, `opint-invert-amp.txt` 3 700 in Chromium). A 10 ms timer of the page still fires during a run, about every second slice in Chromium; a pointer Stop lands within 20 ms in both engines.
- With PL_SLV Phase 7 (loops for the per-step array copies) the figures of the product in headless Chromium are: `lrc.txt` 166 700; `multivib-a.txt` 34 800; `opint-invert-amp.txt` 4 160; `alu74181.txt` 5 940; diode ladder of 300 sections 806 steps per second — 2.0, 2.4, 1.75, 1.4 and 1.4 times the draft build before the task.
- Kit: `.dev_flow/cache/run-speed-spike/m1/run_bench.mjs` (Chromium) and `m1/run_bench_webkit.mjs` (WebKitGTK); both take absolute paths.

## References

- [docs/circuit-script-language.spike.md](../../../docs/circuit-script-language.spike.md) Entry 2; [background-documents](background-documents.md); [simulator/time-step-control](../simulator/time-step-control.md); [simulator/newton-raphson-loop](../simulator/newton-raphson-loop.md)
