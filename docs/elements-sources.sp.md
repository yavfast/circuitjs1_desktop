# Source Elements — Specification  {#SP_ESRC}

> **Code:** SP_ESRC
> **Status:** draft
> **Created:** 2026-04-19
> **Updated:** 2026-12-25
>
> **Concept:** [C_ESRC](./elements-sources.concept.md)
> **Depends on specs:** [SP_ELB](./element-base.sp.md), [SP_WFM](./waveforms.sp.md), [SP_GEO](./geometry.sp.md)
> **Used by specs:** io-framework, editor
> **Plan:** [elements-sources.plan.md](./elements-sources.plan.md)
> **Backing analysis:** [.dev_flow/onboard/analysis/domain-core__cat-sources.md](../.dev_flow/onboard/analysis/domain-core__cat-sources.md)
>
> Catalog and contracts for the 13 source elements.

## 01. Data Structures  {#SP_ESRC_01}

### 01_01. Per-element catalog  {#SP_ESRC_01_01}

| Element | Extends | Posts | V-src | Waveform / WF_* | Dump-type | Parameters | File:lines |
|---|---|---|---|---|---|---|---|
| VoltageElm (branch base) | CircuitElm | 2 | 1 | dynamic via `waveform` field | `'v'` (118) | waveform, freq, maxV, bias, phase, duty, rise time, internal resistance | VoltageElm.java:33-307 |
| DCVoltageElm | VoltageElm | 2 | 1 | WF_DC | `'v'` (via getDumpClass=VoltageElm.class) | maxV, bias | DCVoltageElm.java:26-43 |
| ACVoltageElm | VoltageElm | 2 | 1 | WF_AC | `'v'` (via getDumpClass=VoltageElm.class) | maxV, bias, freq, phase | ACVoltageElm.java:25-38 |
| RailElm | VoltageElm | 1 | 1 | WF_DC default | `'R'` (82) | inherited | RailElm.java:30-143 |
| ACRailElm | RailElm | 1 | 1 | WF_AC | `'R'` (via getDumpClass=RailElm.class) | maxV, bias, freq, phase | ACRailElm.java:25-42 |
| SquareRailElm | RailElm | 1 | 1 | WF_SQUARE | `'R'` (via getDumpClass=RailElm.class) | maxV, bias, freq, phase, duty | SquareRailElm.java:25-42 |
| VarRailElm | RailElm | 1 | 1 | WF_DC (frequency repurposed as slider value) | 172 | bias=min, maxV=max, frequency=slider, sliderText | VarRailElm.java:34-244 |
| ExtVoltageElm | RailElm | 1 | 1 | WF_AC placeholder; overrides getVoltage | 418 | name + inherited | ExtVoltageElm.java:31-105 |
| NoiseElm | RailElm | 1 | 1 | WF_NOISE | `'R'` (waveform=6 discriminator) | maxV, bias | NoiseElm.java:27-48 |
| CurrentElm | CircuitElm (not VoltageElm) | 2 | 0 | — | `'i'` (105) | currentValue, maxVoltage | CurrentElm.java:30-174 |
| SweepElm | CircuitElm (not VoltageElm) | 1 | 1 | — (custom phase accumulator) | 170 | minF, maxF, maxV, sweepTime, FLAG_LOG=1, FLAG_BIDIR=2 | SweepElm.java:30-310 |
| ControlledSourceElm (base) | CircuitElm | 2 | — | — | — | exprString | ControlledSourceElm.java |
| ControlledVoltageElm | ControlledSourceElm | 2 | 1 | — | 431 | expression of the voltage, `v(in)` | ControlledVoltageElm.java |
| ControlledCurrentElm | ControlledSourceElm | 2 | 0 | — | 432 | expression of the current, `.001*v(in)` | ControlledCurrentElm.java |
| BatteryElm | CircuitElm (not VoltageElm) | 2, 1 inner | 1 | — | 438 | chemistry, capacity, initial charge, cells, R0, R1, C1, voltage table | BatteryElm.java |

Fixed structural contract from `VoltageElm`:
- Posts: 2; Pin names: `{minus, plus}` (post 1 is driven `voltage` above post 0; [SP_AGA_DEC_06](./agent-api.sp.md#SP_AGA_DEC_06); JSON 2.0 `positive`/`negative` are import aliases for post 0/1). `CurrentElm`: `{in, out}` (current leaves at `out`); `OhmMeterElm`: `{com, probe}`; `RailElm` and subclasses: `{output}`.
- `getVoltageSourceCount() == 1`; dump type `'v'` (118);
  `getIdPrefix() == "V"`.
- Voltage-diff convention: `V(1) − V(0)`; power: `-Vd · I`.
- Dump always writes 5 waveform params (freq, maxV, bias, phase, duty)
  regardless of type.

## 02. Contracts  {#SP_ESRC_02}

### 02_01. Waveform-driven source  {#SP_ESRC_02_01}

- `createWaveformInstance()` builds strategy via
  `Waveform.create(type, old)` and syncs `waveform` int to
  `waveformInstance.getType()`.
- All lifecycle hooks (`stamp/doStep/stepFinished/getVoltage/draw/
  getInfo/getEditInfo/setEditValue/getJsonTypeName/
  getJsonProperties/applyJsonProperties`) delegate to the strategy.
- Editor slot 1 is a waveform chooser (8 choices); setting it recreates
  the strategy and resets bias/duty on trait change.

### 02_02. RailElm (1-post)  {#SP_ESRC_02_02}

- `getPostCount()=1`; `getVoltageDiff() = getNodeVoltage(0)`;
  `hasGroundConnection(0) = true`.
- `stamp()` calls `waveformInstance.stampRail(this)`.
- `doStep()` updates only when `!waveformInstance.isDC()`.
- `draw()` fully overridden to render rail label + lead + glyph via
  `waveformInstance.drawRail`.
- Pin names: `{output}`. `FLAG_CLOCK=1` reused by `ClockElm`
  (different category) for the square-rail CLK label.

### 02_03. VarRailElm  {#SP_ESRC_02_03}

- Waveform forced to WF_DC (via `createSlider`); `frequency` field
  repurposed as current slider value.
- `getVoltage()` returns `waveformInstance.frequency` directly.
- `doStep()` always updates the voltage source (slider can move anytime).
- Binds to Adjustable keyed by `(this, EDIT_VOLTAGE=3)`; syncs
  minValue/maxValue/sliderText.
- `delete()` removes label/slider widgets + calls
  `adjustableManager.deleteSliders(this)`.

### 02_04. CurrentElm  {#SP_ESRC_02_04}

- `stamp()`: if `broken`, `stampResistor(n0, n1, 1e8)` and zero current;
  else `stampCurrentSource(n0, n1, currentValue)`.
- Without a voltage limit no `doStep` / `stepFinished` (current is constant across analysis); with one: §02_09.

### 02_05. SweepElm  {#SP_ESRC_02_05}

- `stamp()`: `stampVoltageSource(0, node0, vs)` (free, per-step-updated).
- `setParams()`: linear `fadd = dir·Δt·(maxF−minF)/sweepTime`, `fmul=1`;
  log `fadd=0`, `fmul=(maxF/minF)^(dir·Δt/sweepTime)`.
- `startIteration()`: `v = sin(freqTime)·maxV`; advance phase
  `freqTime += 2π·frequency·Δt`; update frequency by fmul+fadd; flip
  `dir` at boundaries when FLAG_BIDIR, else wrap.
- `doStep()`: `updateVoltageSource(0, node0, vs, v)`.
- `reset()`: frequency = minF, phase = 0, dir = 1.
- JSON state preserves `frequency`, `freqTime`, `dir`, `v`, the text line the
  first three ([SP_ELC_02_06](./elements-logic-combinational.sp.md#SP_ELC_02_06)),
  so the sweep resumes mid-cycle after import, Undo and paste.

### 02_06. Controlled source with two terminals  {#SP_ESRC_02_06}

- Text line `431|432 x1 y1 x2 y2 flags expression` (escaped); JSON `ControlledVoltageSource`, `ControlledCurrentSource` with `expression`; pins `{minus, plus}` and `{in, out}`, as the independent sources. ID prefixes `CV`, `CI`.
- **Voltage:** V(1) − V(0) is the expression. `stamp()`: non-linear row and `stampVoltageSource(node0, node1, vs)`. It takes part in the search for source loops as `VoltageElm` does ([SP_NET_02_04](./netlist-graph.sp.md#SP_NET_02_04)).
- **Current:** the expression flows from post 0 to post 1 inside the source (the arrow). Without a current path it is 100 MΩ and carries 0. For the current path of other sources and inductors it is a path, as VCCS: `v(x)/1000` is a resistor. The price: two of them in series that disagree are not found, and the node between them goes to an enormous voltage. The agent is told of a source without a path as of an independent one (`current_source_no_path`).
- `doStep()`: `SourceFunction.solve` ([SP_EOA_02_02](./elements-opamps-analog.sp.md#SP_EOA_02_02)) with no inputs of its own.
- Edit row 0 is the expression, linked to the help page; an error in it is told as in VCCS.
- Info box: the expression, V, I, P, and each name nothing has.

### 02_07. What a name means  {#SP_ESRC_02_07}

`SourceFunction.resolve(siblings)`, called by `setParentList` before every stamp; siblings are the elements of the circuit, or of the subcircuit the source is in.

| Name | Searched in this order | Value |
|------|------------------------|-------|
| `v(x)` | `LabeledNodeElm` with the text `x`; voltmeter with the label `x` | node voltage; V(0) − V(1) of the voltmeter |
| `i(x)` | ammeter with the label `x` | its current, from post 0 to post 1 |

- Exact comparison, case counts. The first of several meters with one label is taken.
- Not found: the value is 0 and the validation warns "Unknown name in an expression", naming the source, or the subcircuit instance that holds it.
- Renaming a label or a meter does not change the expressions that name it.

### 02_08. Internal resistance  {#SP_ESRC_02_08}

- `VoltageElm.internalResistance`, 0 by default: the source is ideal, as it always was. Above 0 the ideal source drives an inner node (`getSourceNode()`), and the resistance lies between that node and the last terminal.
- `hasSourceParams()`: `VoltageElm` and `RailElm` with the classes written as `v` and `R`. Not `VarRailElm`, `ExtVoltageElm`, `AudioInputElm`, `DataInputElm` (fields of their own end their lines) and `AntennaElm`.
- **A source with resistance is no ideal one** (`isIdealSource()`): it is left out of the search for loops of sources and wires, and a rail with resistance is no ideal output ([SP_NET_02_04](./netlist-graph.sp.md#SP_NET_02_04)). So it can be shorted, or joined with another source, and the simulation goes on. An ideal one that is shorted still stops the simulation and is named; it does not get a resistance on its own, as it does in Falstad's program.
- The voltage, power and current shown are those at the terminals; the info box has the resistance as `Ri`.
- **Dialog.** The row after those of the waveform, and always number 7, which no waveform uses ([SP_WFM_02_03](./waveforms.sp.md#SP_WFM_02_03)): sliders are saved with the number of a row, and one of a frequency must not become one of the resistance when the waveform changes. `Editable.getRowAfter(n)` leads over the gap. A value below 0 becomes 0, and the dialog tells it.
- **Formats.** Text: two more fields at the end, `riseTime internalResistance`, written only when one of them is above 0. JSON: `internal_resistance`, only when above 0. Falstad's XML: `ir`.

### 02_09. Voltage limit of a current source  {#SP_ESRC_02_09}

- `CurrentElm.maxVoltage`, 0 by default: no limit. Dialog row 1, `Max Voltage (0 = unlimited)`. An ohmmeter has none.
- With a limit U the current I flows up to about 0.96·U and falls to nothing just above it: `i(v) = I / (1 + exp((v − 0.975·U) / (0.0025·U)))`, `v` counted in the direction the source drives. The middle is that of Falstad's program. A leak of a millionth of I at U (10⁻¹⁵ S at least) keeps the matrix regular, so an open source stands within 1 % of U.
- The source is non-linear then. A Newton step that would pass the middle of the curve stops there: the curve is concave before and convex after it, so the steps go to the solution from any start. The step is finished when the current the matrix used and that of the curve agree within a millionth of I.
- Such a source is never `broken`: without a current path its voltage stands at the limit. An inductor may take its current from it.
- **Formats.** Text: a field at the end, only with a limit. JSON: `max_voltage`. Falstad's XML: `mv`.

### 02_10. Battery  {#SP_ESRC_02_10}

`BatteryElm`: a source whose voltage follows the charge that is left. Pins `minus`, `plus`; current out of `plus` discharges it.

- **Circuit.** An ideal source of the open voltage from `minus` to an inner node, then R0 and, in series with it, R1 beside C1 up to `plus`. R0 acts at once, R1 with the time constant R1·C1. R1 beside C1 is one resistance and one source by backward Euler, so there is one inner node.
- **Open voltage.** A table of points "charge in percent = voltage of a cell", straight lines between them, the first and the last voltage outside. A point outside 0–100 % is allowed, only the line to it counts; of two points for one charge the later one counts. Five kinds bring their table and their typical capacity, R0, R1 and C1: `alkaline`, `li_ion` (default), `nimh`, `nicd`, `lead_acid`. The kind `custom` has a table of its own.
- **Cells in series.** The parameters are those of one cell. `n` cells give n times the voltage and the resistances, a capacitance of C1 / n, and the same capacity.
- **Charge.** After each step `charge −= I·dt / (3600·capacity)`; a current into `plus` charges the battery, to 100 % at most. A battery is not harmed by anything, there is no message for a deep discharge or a charge above 100 %.
- **A charge that moves far in one step** (small capacity, long step). The voltage at the start of the step would then make the charge run to and fro between two batteries for ever. So when the steepest part of the voltage curve changes the voltage by more than 1 % of R0 · I in a step (`fast`), the voltage is that of the end of the step and the element is non-linear: on one piece of the curve it is a straight line of the current, a resistance in the row of the source; the iteration goes from piece to piece until the end of the step lies on the one it was worked out with. Otherwise the element is linear and costs nothing.
- **An empty one** loses its voltage: the open voltage falls in a straight line from that at 0 % to zero while one more tenth of the capacity is drawn (`charge` from 0 to −0.1), and stays zero. The text shows 0 %. Without this an empty battery would deliver power for ever.
- **Reset** brings the initial charge back, R1 beside C1 at rest. A battery that has not been used (`charge` equal to the initial one) takes another initial charge at once. The operating point ([SP_SIM_02_07](./simulator-engine.sp.md#SP_SIM_02_07)) charges C1 and draws nothing.
- **A short is no error:** R0 is at least 1 µΩ, and the ideal source never lies between the terminals.
- **Ground.** In a circuit without a ground, a rail and a voltage source the `minus` of the first battery is the ground.
- **Dialog.** Another kind brings its values into all rows; the number of the cells and the initial charge stay. The table is a text, one point a line; a part that is no point is told and the table stays.
- **Shown** beside the plates: the open voltage and the charge in percent. A real battery takes hours to discharge and a time step is microseconds: to see it, choose a small capacity or a longer time step.
- **Loading.** Fields a line does not have are the typical ones of the kind; a point of the table that cannot be read is left out, in Falstad's XML the battery is left out and named.
- **Formats.** Text: `438 … chemistry capacity initialCharge cells r0 r1 c1 charge slowDrop [table]`, the kinds numbered 0–4 in the order above, −1 for `custom`, which alone writes its table (`0=3 50=3.5 100=4.2`). JSON type `Battery`; what is not named is what is typical for the kind; state `charge`, `polarization_voltage`. Falstad's XML `<Battery>`: one cell, his kinds have the same numbers.

## 03. Validation Rules  {#SP_ESRC_03}

- `VoltageElm` dump-ctor wraps token parsing in try/catch; falls back
  to `createWaveformInstance()` with whatever parsed (tolerates
  truncated legacy dumps).
- Legacy `FLAG_COS=2` → cleared, `phaseShift=π/2`.
- `FLAG_PULSE_DUTY=4` — if absent on pulse waveform, coerce `dutyCycle`
  to `1/(2π) ≈ 0.159`.
- On waveform-type change: DC→zero bias; Pulse→`defaultPulseDuty`;
  out-of-Pulse→0.5.
- `VarRailElm.setEditValue` auto-swaps bias/maxVoltage if max < bias.
- `VarRailElm.getEditInfo` returns null when `waveformInstance == null`
  (load-time race guard).
- `CurrentElm.stamp` broken-path stamp (100 MΩ); ctor-from-dump default
  `currentValue = 0.01 A` on parse error.
- `SweepElm.setEditValue` clamps minF / maxF to `1/(8·timeStep)`.
- `SweepElm.startIteration` re-runs `setParams()` when `timeStep` changes.
- `ExtVoltageElm.setVoltage` ignores NaN.

## 04. State Transitions  {#SP_ESRC_04}

Waveform type editor-slot-1 change:

| From | To | Side effects |
|------|----|---------------|
| any | DC | `bias=0` |
| non-Pulse | Pulse | `dutyCycle=defaultPulseDuty` |
| Pulse | non-Pulse | `dutyCycle=0.5` |
| any | any | recreate strategy via `Waveform.create` |

## 05. Verification Criteria  {#SP_ESRC_05}

### 05_01. Functional Expectations  {#SP_ESRC_05_01}

| Element | Scenario | Expected |
|---------|----------|----------|
| DCVoltageElm | 12V DC across R | steady I = V/R |
| ACVoltageElm | 1V 60Hz sine | `V = sin(2π·60·t)` |
| RailElm | DC against ground | stamp once, no per-step update |
| VarRailElm | slider change | `doStep` updates VS every step |
| CurrentElm | no path | broken=true → 100MΩ stand-in |
| VoltageElm | 9 V, 1 Ω, load 8 Ω; shorted | 8 V, 1 A; 9 A without a stop |
| RailElm | with resistance, on another rail or on ground | a current, no message; an ideal one is named as before |
| CurrentElm | 10 mA, limit 8 V: 400 Ω, 7.3 kΩ, open | 4 V; the limit; the limit |
| BatteryElm | 3 Ah Li-ion, 1 A for 1000 s | 9.26 % drawn; the table less 45 mV |
| BatteryElm | two of 1 µAh side by side, 100 % and 50 %, step 1 ms | the current falls from step to step, the sum of the charges stays |
| BatteryElm | shorted; empty; charged by a source | about 93 A without a stop; falls to 0 V; stops at 100 % |
| SweepElm | log sweep minF→maxF | frequency multiplicatively advances |
| ControlledCurrentElm | `v(x)/1000` across node x | the current of a 1 kΩ resistor |
| ControlledVoltageElm | `i(a)*100` with an ammeter `a` | the voltage follows the ammeter in the same step |
| both, VCVS, VCCS, CCVS, CCCS | an unknown name | 0, one warning that names the source |
| both | in a subcircuit, made by Create Subcircuit | reads the labels inside; a label of the same text outside changes nothing |
| both | the nine `cs-*` circuits of Falstad's program | the recorded curves |
| NoiseElm | random samples | `noiseValue` latched per step |

### 05_02. Invariant Checks  {#SP_ESRC_05_02}

- `getVoltageSourceCount()` is always 1 for voltage-driven sources,
  0 for CurrentElm.
- A battery never gives a voltage the other way round because it is empty.
- Dump format carries 5 waveform params regardless of actual type; a line without a rise time, an internal resistance or a voltage limit is that of older versions.
- VarRailElm Adjustable entry exists for the lifetime of the element.

## Changelog

| Date | Change |
|------|--------|
| 2026-04-19 | Initial version |
| 2026-12-25 | §02_06, §02_07: controlled sources with two terminals, what a name in an expression means (task_20261225_084800_two-terminal-sources) |
| 2026-12-25 | §02_08, §02_09: internal resistance, voltage limit of a current source (task_20261225_230014_source-params) |
| 2026-12-25 | §02_10: battery (task_20261225_231254_battery) |
