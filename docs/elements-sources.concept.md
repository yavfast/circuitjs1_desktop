# Source Elements  {#C_ESRC}

> **Code:** C_ESRC
> **Status:** draft
> **Created:** 2026-04-19
> **Updated:** 2026-12-25
> **Author:** OnboardDocGen
>
> **Depends on:** [C_ELB](./element-base.concept.md), [C_WFM](./waveforms.concept.md), [C_GEO](./geometry.concept.md), [C_RND](./rendering-primitives.concept.md)
> **Used by:** element factory, editor, JS bridge (ExtVoltageElm), sliders manager (VarRailElm)
> **Spike:** —
> **Specification:** [SP_ESRC](./elements-sources.sp.md)
> **Plan:** [elements-sources.plan.md](./elements-sources.plan.md)
> **Backing analysis:** [.dev_flow/onboard/analysis/domain-core__cat-sources.md](../.dev_flow/onboard/analysis/domain-core__cat-sources.md)
>
> Voltage- and current-source element family. Voltage sources are
> waveform-driven via a `Waveform` strategy plugged into `VoltageElm`
> (or its single-terminal flavour `RailElm`). `CurrentElm` and `SweepElm`
> are non-waveform members with bespoke stamping.

## 1. Philosophy  {#C_ESRC_01}

### 1.1. Core Principle  {#C_ESRC_01_01}

All voltage sources delegate time-domain behaviour to a `Waveform` plug-in
owned by `VoltageElm`. Concrete subclasses are almost trivial wrappers
that pick a default `WF_*` constant, re-brand the JSON type name, and
register a keyboard shortcut. Rails are 1-post (pin-to-ground) variants
sharing the same waveform machinery. Non-waveform members (`CurrentElm`,
`SweepElm`) inject energy directly into the MNA RHS.

### 1.2. Design Constraints  {#C_ESRC_01_02}

- Exactly 1 voltage source per element except `CurrentElm` (0) and
  `SweepElm` (1 with bespoke accumulator).
- Rail subclasses inherit the 1-post topology from `RailElm`; 2-post
  voltage sources inherit from `VoltageElm`.
- DC sources short-circuit `doStep` and are stamped with a fixed value
  at `stamp()` time (`stampVoltageSource(n0, n1, vs, V)`).
- `dumpClass` aliasing: subclasses that only differ by `WF_*` return the
  parent class from `getDumpClass()` so they round-trip through the
  parent's text-dump parser.

## 2. Domain Model  {#C_ESRC_02}

### 2.1. Key Entities  {#C_ESRC_02_01}

Per-element name list (full catalog in SP_ESRC):

- 2-post voltage: `VoltageElm` (branch base), `DCVoltageElm`,
  `ACVoltageElm`
- 1-post rails: `RailElm`, `ACRailElm`, `SquareRailElm`, `VarRailElm`,
  `ExtVoltageElm`, `NoiseElm`
- Current source: `CurrentElm`
- Frequency sweep: `SweepElm`
- Controlled, two terminals: `ControlledVoltageElm`, `ControlledCurrentElm`
  (`ControlledSourceElm`)

Total: 13 concrete elements.

### 2.2. Data Flows  {#C_ESRC_02_02}

Waveform delegation (every `VoltageElm` lifecycle hook):

    ctor -> createWaveformInstance(WF_*)
    stamp() -> waveformInstance.stamp(this)
    doStep() -> waveformInstance.doStep(this)
    stepFinished() -> waveformInstance.stepFinished(this)
    getVoltage() -> waveformInstance.getVoltage(this)
    draw() -> battery glyph (DC) | waveformInstance.draw(g,c,this) (else)
    edit slot 1 -> recreate strategy via Waveform.create(type, old)

Rail differences: `stamp()` calls `waveformInstance.stampRail(this)`;
`doStep()` is skipped when the waveform is DC.

Current source (`CurrentElm`): `stamp()` checks `broken` flag — stamps a
`1e8 Ω` resistor if no current path exists, else
`stampCurrentSource(n0, n1, currentValue)`.

## 3. Mechanisms  {#C_ESRC_03}

### 3.1. Core Algorithms  {#C_ESRC_03_01}

**Waveform plug-in (see C_WFM):** `Waveform` strategy owns the
time-dependent value. 8 waveform variants: DC, AC, Square, Triangle,
Sawtooth, Pulse, Noise, Var. `VoltageElm` keeps an `int waveform` mirror
in sync with `waveformInstance.getType()`.

**Rail-vs-full source:** `RailElm` shrinks `VoltageElm` to 1 post by
overriding `getPostCount()=1`, `getVoltageDiff()=getNodeVoltage(0)`,
`hasGroundConnection(0)=true`, and delegating to
`waveformInstance.stampRail` / `drawRail`.

**DC fast path:** For `WF_DC`, the waveform's `stamp/stampRail` uses the
value-fixed `stampVoltageSource(n0, n1, vs, V)` form; `doStep` is
skipped; `getVoltage` returns `maxVoltage + bias` with no time dependence.

**SweepElm custom accumulator:** Lives outside the Waveform system.
Maintains its own `frequency`, `freqTime` (phase accumulator), `fadd` /
`fmul` (per-step coefficients), and `dir` (+1 / -1 for bidirectional
sweeps). `startIteration` computes `v = sin(freqTime)·maxV`, advances
phase, and updates frequency (linear fadd, log fmul).

**Controlled source with two terminals:** drawn as a diamond, as in textbooks.
It has no input pins: its expression reads the circuit by name, `v(label)`,
`v(voltmeter)` and `i(ammeter)`. A name is searched among the elements the
source stands with: the circuit, or the subcircuit it is part of. The source
keeps the element found and reads its voltage or current as solved, and stamps
the slope against its nodes or its current row. The solver has one matrix, so a
name needs no node, no link and no connection of its own. The function is solved
by the class all controlled sources share ([SP_EOA_02_02](./elements-opamps-analog.sp.md#SP_EOA_02_02)),
so names work in VCVS, VCCS, CCVS and CCCS too.

**Sources that are not ideal:** a voltage source and a rail can have an internal
resistance, a current source a limit of its voltage. Both are zero by default, and
then nothing changes: no node, no iteration, the same line in the file. A source with
resistance can be shorted or joined with another one, as a real one; an ideal one that
is shorted stays an error the user is told of, because the numbers would mean nothing
([SP_ESRC_02_08](./elements-sources.sp.md#SP_ESRC_02_08), [SP_ESRC_02_09](./elements-sources.sp.md#SP_ESRC_02_09)).

**Battery:** a source with a memory: the charge that is left. It is no `VoltageElm`,
because it has no waveform and its line in the file holds other values. Its voltage
comes from a table by the charge, behind one resistance that acts at once and one that
acts slowly. Voltages of real batteries are flat for most of the discharge and fall at
its end, and it is this end a user looks for, so an empty battery goes on down to zero
([SP_ESRC_02_10](./elements-sources.sp.md#SP_ESRC_02_10)).

**Names in a subcircuit:** a model has no labels, only node numbers. Create
Subcircuit therefore keeps the labels that an expression of the model names, as
elements of the model; names inside never meet names outside.

**Adjustable slider (VarRailElm):** Creates `Adjustable` entry in
`circuitDocument.adjustableManager` keyed by `(this, EDIT_VOLTAGE=3)`;
repurposes `waveformInstance.frequency` as the current slider value.

### 3.2. Edge Cases  {#C_ESRC_03_02}

- Legacy `FLAG_COS=2` → cleared on load, `phaseShift = π/2`.
- `FLAG_PULSE_DUTY=4` — when absent on pulse waveform, `dutyCycle` is
  coerced to `1/(2π)` (legacy default).
- On waveform-type change: into DC → zero bias; into Pulse →
  `dutyCycle = defaultPulseDuty`; out of Pulse → `dutyCycle = 0.5`.
- `VarRailElm.setEditValue` auto-swaps bias/maxVoltage if max < bias.
- `CurrentElm.broken` — set by analyzeCircuit when there is no current
  path; `stamp()` then stamps 100 MΩ stand-in to keep matrix non-singular.
- `SweepElm` clamps minF/maxF to `1/(8·Δt)` (Nyquist-ish stability).
- `ExtVoltageElm.setVoltage` ignores NaN.

## 4. Integration Points  {#C_ESRC_04}

### 4.1. Dependencies  {#C_ESRC_04_01}

- [C_ELB](./element-base.concept.md) — `CircuitElm`, `ElmGeometry`,
  `BaseCircuitElm`.
- [C_WFM](./waveforms.concept.md) — `Waveform` strategy and 8 subclasses.
- Adjustable subsystem (`adjustableManager`) — VarRailElm only.
- GWT `Scrollbar` / `Label` — VarRailElm only.
- `CustomLogicModel.escape/unescape` — ExtVoltageElm.
- `io.json.UnitParser` — CurrentElm `current` property.

### 4.2. API Surface  {#C_ESRC_04_02}

Dump-types: `'v'` (118) VoltageElm, `'R'` (82) RailElm family, `'i'`
(105) CurrentElm, `170` SweepElm, `172` VarRailElm, `418` ExtVoltageElm.
JSON type names cover `VoltageSource{DC,AC,Square,Triangle,Sawtooth,
Pulse,Noise,Var}`, `ACRail`, `SquareRail`, `VariableRail`,
`ExternalVoltage`, `CurrentSource`, `SweepGenerator`, `NoiseSource`.
JS bridge `ExtVoltageElm.setVoltage(v)` is the primary external-write
path.

## Changelog

| Date | Change |
|------|--------|
| 2026-04-19 | Initial version |
| 2026-12-25 | Two-terminal controlled sources, names in expressions (task_20261225_084800_two-terminal-sources) |
| 2026-12-25 | Sources that are not ideal, battery (task_20261225_231254_battery) |
