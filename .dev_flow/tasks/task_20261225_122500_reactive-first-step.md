# Capacitors, coils and transformers lose a part of their state on a load and Undo

**Task ID:** task_20261225_122500_reactive-first-step
**Status:** `done`
**Started:** 2026-12-25 12:14
**Last updated:** 2026-12-25 13:18
**Autonomy:** full — "Продовжуй наступні задачі в автономному режимі, але перед початком кожної стискай контекст"
**Source:** TD_20261225_120500_reactive-first-step, TD_20261225_121000_chip-source-edit
**Contracts:** [SP_ELC_02_06](../../docs/elements-logic-combinational.sp.md#SP_ELC_02_06), [SP_EXP_02_08](../../docs/expression-engine.sp.md#SP_EXP_02_08), `stepFailed()` in [SP_ELB](../../docs/element-base.sp.md)

## Goal

After a file is opened, an Undo or a paste, a circuit with capacitors, coils and transformers goes on exactly as it would have without it.

## Reproduced on 526531b

| Element | First step after a text load | Later |
|---|---|---|
| capacitor, polarized capacitor | -0.1 % (half of the change of the step) | stays |
| inductor | +0.25 % (text only, JSON has the pin voltages) | stays |
| varactor | -1.3 % (text only) | fades |
| transformer, custom transformer | -78 % | +11 % |
| tapped transformer | -60 % | +16 % |

The transformers lost their currents too, in text and JSON: the analysis writes the voltage of a grounded node, and `calculateCurrent()` made the current zero from it before the first step.

## Decisions (resolved, delegated)

- **Save the second value**, not a first step with backward Euler: only this goes on exactly as before, and the other elements do the same since b66af50.
- **Nothing is written** with backward Euler or for zero, so unrun files stay as they were.
- **`Inductor` and the transformers** keep their loaded currents until the first step (`CoilMemory`). Relays and the DC motor share `Inductor`.
- **Found on the way and fixed:** the relay coil lost its coil current from JSON; the VCO chip lost its high output; a reset of a varactor kept its current.
- **Found by the review and fixed, most of it older:** a transformer inside a subcircuit lost its settings and state on a text load (its place stayed in its entry; such entries are read now); coils at zero volts got a false kick from JSON; an edit of a loaded DC motor cleared its currents; a step that did not converge left its currents in coils, relays and motors, in a run as well (now taken back by `CircuitElm.stepFailed()`); the VCO was a step late at an edge; a custom transformer read a description as its gap.
- **Both relays** save how far they are on the way between their positions.
- **The controlled chip sources** keep their last step when an edit leaves the number of inputs as it was.

## Checked over the examples

170 examples with reactive elements, waveform sources replaced by constant ones: 100 steps, save, load, 11 steps. 165 go on as before within 0.1 %. The rest: a transmission line (its waves are not in the text), a unijunction transistor (0.1 % for one step), `deltasigma`, `pll` and `tone-decoder` (a clock edge moves by a step).

## Left out, records of their own

- Fuses, lamps, memristors, the motor protection switch and sweeps advance in each attempt of a step (by reading).
- The time of the circuit starts from zero on a load, so waveform sources jump to their phase at zero.
- Two pins of one name in the JSON export.

## Progress

- [x] Specification
- [x] Code
- [x] Live: `state_after_load` (new `reactiveGoOn`, `reactiveCases`, `sourceEdit`), 15 neighbours, `solver_corpus` strict: 327 of 328 identical, `grid2.txt` as before
- [x] Review by a clean subagent: round 1 FAIL (6 must-fix, most of them older), round 2 FAIL (3 more about a step that did not converge), round 3 FAIL (an attempt given up for a singular matrix was not taken back); all fixed as proposed and covered by checks; no fourth round; commit
- Not checked: NW.js, an undo of these elements through the UI, a stop inside a step, unit tests (their code is not touched)

## Current Work Item

**Next:** none

## Activity

- 2026-12-25 12:14 `main` — started; the defects reproduced
- 2026-12-25 13:18 `main` — review findings fixed, committed
