# Combinational Logic Elements — Specification  {#SP_ELC}

> **Code:** SP_ELC
> **Status:** draft
> **Created:** 2026-04-19
> **Updated:** 2026-04-19
>
> **Concept:** [C_ELC](./elements-logic-combinational.concept.md)
> **Depends on specs:** [SP_ELB](./element-base.sp.md), [SP_WFM](./waveforms.sp.md), [SP_GEO](./geometry.sp.md)
> **Used by specs:** io-framework, editor, sequential-logic
> **Plan:** [elements-logic-combinational.plan.md](./elements-logic-combinational.plan.md)
> **Backing analysis:** [.dev_flow/onboard/analysis/domain-core__cat-logic-combinational.md](../.dev_flow/onboard/analysis/domain-core__cat-logic-combinational.md)
>
> Catalog and contracts for the 10 combinational-logic elements plus
> the InvertingSchmitt trigger.

## 01. Data Structures  {#SP_ELC_01}

### 01_01. Per-element catalog  {#SP_ELC_01_01}

| Element | Extends | Posts (in→out) | V-src | Int.nodes | Dump-type | Parameters | File:lines |
|---|---|---|---|---|---|---|---|
| GateElm (abstract) | CircuitElm | N+1 (N in, 1 out) | 1 | 0 | — | inputCount, highVoltage, FLAG_SMALL=1, FLAG_SCHMITT=2, FLAG_INVERT_INPUTS=4, FLAG_DEMORGAN=8, propagationDelay (s) | GateElm.java:32-386 |
| AndGateElm | GateElm | N+1 | 1 | 0 | 150 | inherited | AndGateElm.java:28-128 |
| NandGateElm | AndGateElm | N+1 | 1 | 0 | 151 | inherited, isInverting=true | NandGateElm.java:26-54 |
| OrGateElm | GateElm | N+1 | 1 | 0 | 152 | inherited | OrGateElm.java:28-152 |
| NorGateElm | OrGateElm | N+1 | 1 | 0 | 153 | inherited, isInverting=true | NorGateElm.java:26-54 |
| XorGateElm | OrGateElm | N+1 | 1 | 0 | 154 | inherited; hides FLAG_INVERT_INPUTS row | XorGateElm.java:27-72 |
| XnorGateElm | XorGateElm | N+1 | 1 | 0 | 439 | inherited, isInverting=true | XnorGateElm.java |
| InverterElm | CircuitElm | 2 (in, out) | 1 | 0 | `'I'` (73) | slewRate (V/ns), highVoltage, FLAG_DEMORGAN=8 | InverterElm.java:31-207 |
| InvertingSchmittElm | CircuitElm | 2 (in, out) | 1 | 0 | 183 | slewRate, lowerTrigger, upperTrigger, logicOnLevel, logicOffLevel | InvertingSchmittElm.java:33-247 |
| TriStateElm | CircuitElm | 3 (in, out, enable) | 1 | 1 | 180 | r_on, r_off, r_off_ground, highVoltage; FLAG_FLIP, FLAG_FLIP_X, FLAG_FLIP_Y | TriStateElm.java:32-293 |
| DelayBufferElm | CircuitElm | 2 (in, out) | 1 | 0 | 422 | delay (s), threshold (V), highVoltage | DelayBufferElm.java:32-203 |
| ClockElm | RailElm | 1 (out) | 1 | 0 | `'R'` (82) via inheritance + FLAG_CLOCK=1 | WF_SQUARE fixed; maxVoltage=2.5, bias=2.5, frequency=100 | ClockElm.java:25-46 |

Invariants:

- `GateElm.getPostCount() == inputCount + 1`.
- `getVoltageSourceCount() == 1` (hard-coded).
- Output is always post `inputCount` (last post).
- `getConnection(n1,n2) = false`; `hasGroundConnection(inputCount) = true`.

### 01_02. GateElm contract for concrete leaves  {#SP_ELC_01_02}

| Override | Required? | Purpose |
|----------|-----------|---------|
| `abstract boolean calcFunction()` | yes | AND/OR/XOR fold of `getInput(i)` |
| `abstract String getGateName()` | yes | info-panel label |
| `boolean isInverting()` | no (default false) | NAND/NOR bubble |
| `boolean isAndFunction()` | yes | body of an AND or of an OR gate, and its IEC text ("&", "≥1") |
| `boolean hasDeMorganSymbol()` | no (default true) | XOR and XNOR have no second symbol |
| `String getGateText()` | no | IEC text of another gate ("=1") |

Dump format: `super.dump() + inputCount + lastOutputVoltage + highVoltage`, then with a delay
[`propagationDelay` [the time left until the output changes]] ([§02_08](#SP_ELC_02_08)).
`setupVolts()` re-seeds input voltages on load so `lastOutput` remains
stable.

## 02. Contracts  {#SP_ELC_02}

### 02_01. N-input fold  {#SP_ELC_02_01}

| Gate | Fold | File:line |
|------|------|-----------|
| AND | `f=true; f &= getInput(i)` | AndGateElm.java:108-114 |
| OR  | `f=false; f |= getInput(i)` | OrGateElm.java:132-138 |
| XOR | `f=false; f ^= getInput(i)` | XorGateElm.java:45-51 |
| NAND | AND, then `isInverting` negates | inherited |
| NOR | OR, then `!f` | inherited |
| XNOR | XOR, then `!f`: high for an even number of high inputs | inherited |

`inputCount` editable 1–8; change calls `allocNodes(); setupVolts();
setPoints()`. Pins laid vertically with even-count zero-skip.

### 02_02. Input threshold and hysteresis  {#SP_ELC_02_02}

Simple mode: `getInput(x) = getNodeVoltage(x) > highVoltage * 0.5`.

Schmitt mode (`FLAG_SCHMITT`): hysteresis window
`[0.35·highVoltage, 0.55·highVoltage]`. Threshold selected by
`inputStates[x]` previous classification.

Invert-inputs (`FLAG_INVERT_INPUTS`): XOR with per-input bubble flag.
XorGateElm hides this row.

### 02_03. TriState  {#SP_ELC_02_03}

Topology: `VS(node3) — R(r_on|r_off) — node1 (out) — Rpulldown — ground`.

    open = V(enable) < highVoltage * 0.5
    R = open ? r_off : r_on
    stamp: VS(0, node3, voltSource)
           stampResistor(node3, node1, R)
           stampResistor(node1, 0, r_off_ground) if non-zero
    update: updateVoltageSource(0, node3, vs, in > Vh/2 ? Vh : 0)
    nonLinear() = true

Defaults: `r_on = 0.1 Ω`, `r_off = 1e10 Ω`, `r_off_ground = 1e8 Ω`
(fresh) / `0` (dump-loaded) — asymmetry.

### 02_04. DelayBuffer edge-timeout  {#SP_ELC_02_04}

See Concept mechanisms. One-pending-edge model; not FIFO.

### 02_05. InverterElm / InvertingSchmittElm slew  {#SP_ELC_02_05}

Per-step output change capped at `slewRate * timeStep * 1e9` V
(slewRate specified in V/ns). InverterElm captures
`lastOutputVoltage` in `startIteration`; InvertingSchmittElm reads it
mid-solve inside `doStep`.

### 02_06. Saved outputs  {#SP_ELC_02_06}

A circuit goes on after a load, an Undo or a paste from the levels it was
saved with. An element that started from zero volts at its input would put a
false level on its wires, for a step or for good.

- **Text.** What the element has to remember stands at the end of its line,
  after all parameters. Older versions ignore it; a line without it, or with
  a `#` description in its place, loads as before. Nothing is written before
  the first step.

  | Element | Values |
  |---|---|
  | InverterElm | output voltage |
  | SchmittElm, InvertingSchmittElm | output voltage, state (1/0) |
  | AND, OR, … gates with a delay | time until the output changes; only when a change is on its way |
  | DelayBufferElm | output voltage, time until the output follows the input (-1: it has) |
  | MultiplexerElm, DeMultiplexerElm, HalfAdderElm, FullAdderElm, SevenSegDecoderElm, ADCElm | one string with a digit (1/0) per output, in pin order |
  | CustomLogicElm with tri-state outputs | after the output voltages one string, 1 = this output is off |
  | SeqGenElm, MonostableElm | [SP_ELS_02_05](./elements-logic-sequential.sp.md#SP_ELS_02_05), [SP_ELS_02_06](./elements-logic-sequential.sp.md#SP_ELS_02_06) |
  | PhaseCompElm | its two flip-flops (1/0) |
  | TimeDelayRelayElm | powered (1/0), on (1/0), time since the last transition; only when one of the first two is 1 |
  | RelayElm | position (0…1), switched on (1/0); only on the way between its positions |
  | RelayCoilElm | average current, time since the last transition; only when the first is not zero |
  | TimerElm | output (1/0), suppressed trigger (1/0); only when one of them is 1 |
  | SparkGapElm, DiacElm, SCRElm | 1; only while the element conducts (TriacElm has its state among the parameters) |
  | SCRElm, TriacElm, second model | control state of the switch, when it is not zero; with a junction capacitance also the voltage across it ([SP_EDS_02_05](./elements-diodes-semis.sp.md#SP_EDS_02_05)) |
  | DCMotorElm | angle, coil current, speed |
  | ThreePhaseMotorElm | angle, speed, the five coil currents |
  | MotorProtectionSwitchElm | heat of the three poles |
  | SweepElm | frequency, phase, direction (1/-1) |
  | CapacitorElm, PolarCapacitorElm | current; only with trapezoidal integration, which needs it beside the voltage |
  | InductorElm, TransformerElm, TappedTransformerElm, CustomTransformerElm | voltage across each coil; only with trapezoidal integration, which needs it beside the currents |
  | VaractorElm | current of its capacitance |
  | VCOElm | 1; only when its output is high in the next step |
  | VCVSElm, VCCSElm, CCVSElm, CCCSElm, ControlledVoltageElm, ControlledCurrentElm | what their expression reads of the last step, [SP_EXP_02_09](./expression-engine.sp.md#SP_EXP_02_09) |

- **Input.** The input level is not saved: until the first step brings the
  real one, the element takes an input that keeps its output.
- **Chips without state** leave out their first run after a text load
  (`ChipElm.outputsLoaded`), because their inputs are not known yet; from the
  second step on they compute as always.
- **Times** are saved as the time that has passed or remains: a load starts
  the time of the circuit anew (an undo brings it back,
  [SP_UND_02_06](./commands-undo.sp.md#SP_UND_02_06)). The same holds for the JSON state
  (`remaining`, `sinceEdge`, `sinceTransition`).
- **TriStateElm, AnalogSwitchElm, AnalogSwitch2Elm** save nothing. In the
  first step after a text load they ask for at least four iterations, so that
  they answer the real level of their control.
- **Conducting elements** (spark gap, diac, triac, SCR) and the 555 timer keep
  the state they were loaded with for the whole first step (`keepsState`): it
  has no currents and no voltages to judge by. From the second step on they
  decide as always. The same holds for the JSON state.
- **Coils and capacitors** save nothing when the value is zero, which is what
  a reset gives and a line without it is read as. The JSON state has the same
  numbers: `current` of a capacitor, `coil_voltages` of an element with coils.
  Until the first step a coil keeps the current it was loaded with: the
  analysis writes the voltage of a grounded node, and the current is not
  computed from it. A JSON state without `coil_voltages` is of coils at zero;
  the voltage of an inductor is then that of its pins.
- **A step that did not converge** is taken back (`CircuitElm.stepFailed`)
  before it is tried again or given up: coils, relays and motors have the
  currents, positions and speeds of the last finished step again; a fuse, a
  motor protection switch, a lamp, a memristor, a sweep, a thyristor, a 555
  timer, the Schmitt triggers and a delay buffer have their heat, width, phase or state
  of it. A save after it has these too, and a run and a loaded circuit go on
  alike. Chips keep the outputs of the first attempt
  ([SP_ECH](./elements-chips.sp.md)).
- **Parts of a subcircuit** have the same values at the end of their entries.
  An entry of a transformer that begins with its type and place, as this
  program wrote it before, is read without them.
- **First step.** A load drops the node voltages of the circuit before it, so a
  first step that fails and is tried again starts from zero as well.
- **Not kept in the text:** the waves in a transmission line. They are two
  arrays of `delay / maxTimeStep` numbers, 2000 for a new line, and would
  stand in every file, link and undo step; without them the line settles again
  within a few delays. The JSON state has them up to 1000 steps.

### 02_07. De Morgan symbols  {#SP_ELC_02_07}

A gate has two symbols of the same function: `¬(a·b) = ¬a + ¬b`. `FLAG_DEMORGAN` ("De Morgan Symbol", JSON `de_morgan_symbol`) draws the other one:

- the body and the IEC text of AND and OR change places;
- each input and the output have a circle when they had none, and none when they had one. "Invert Inputs" counts as circles that are there, so an AND gate with inverted inputs becomes an OR body with one circle at the output;
- the inverter has its circle at the input;
- XOR and XNOR have no such symbol: the option is not offered and the flag has no effect.

Function, pins and size stay. Circles at the inputs touch the back of the body, also the curved one of an OR or an XOR (for an XOR only a file sets "Invert Inputs").

### 02_08. Delay of a gate  {#SP_ELC_02_08}

`propagationDelay` ("Propagation Delay (s)", JSON `propagation_delay`); 0, the default, is a gate as before: it answers within the step, or in the next one of a linear circuit.

- The inputs are read at the end of a step (`stepFinished`). When they ask for another output, the change is set to the time of that moment plus the delay. The output changes in the step that ends nearest to it, at the earliest in the next one.
- An input that goes back before that takes the change with it: a pulse shorter than the delay leaves no trace.
- During a step the output is a source with a known value, so a loop of gates with delays settles in every step and oscillates with a period that follows from the delays. The guard against gates that toggle in every step (`oscillationCount`) belongs to gates without a delay only.
- A new delay counts at once: a change on its way waits no longer than it.
- The search for the operating point ([SP_SIM_02_07](./simulator-engine.sp.md#SP_SIM_02_07)) knows no delay.
- A change that is on its way is saved: in the text line, in the JSON state as `remaining`.

## 03. Validation Rules  {#SP_ELC_03}

- `GateElm.setEditValue` enforces `inputCount >= 1`; `highVoltage ∈ [1,10]`.
- InverterElm / InvertingSchmitt / DelayBuffer dump-ctors swallow parse
  errors in bare `catch (Exception e)` → fall back to in-ctor defaults.
- TriStateElm `setEditValue` clamps `r_on`, `r_off`, `r_off_ground > 0`.
- InvertingSchmittElm `setEditValue` auto-sorts upper/lower trigger if
  user inverts; thresholds ∈ [0.01, 5] V.
- ClockElm overrides `getDumpClass` but not `getDumpType` — relies on
  inherited RailElm `'R'` token.

## 04. State Transitions  {#SP_ELC_04}

InvertingSchmittElm:

| From | To | Condition |
|------|----|-----------|
| low (logicOffLevel) | high | V(in) < lowerTrigger |
| high (logicOnLevel) | low | V(in) > upperTrigger |

TriStateElm:

| From | To | Condition |
|------|----|-----------|
| tri-stated | enabled | V(enable) > highVoltage/2 |
| enabled | tri-stated | V(enable) < highVoltage/2 |

## 05. Verification Criteria  {#SP_ELC_05}

### 05_01. Functional Expectations  {#SP_ELC_05_01}

| Element | Scenario | Expected |
|---------|----------|----------|
| AndGateElm | inputs (1,1,0) | out=0 |
| NandGateElm | inputs (1,1) | out=0 (inverted) |
| XorGateElm | (1,0,1) | out=0 |
| XnorGateElm | (0,0), (1,1); (1,0) | out=1; out=0 |
| three NAND gates in a ring, delay 100 ns | one edge on its way | each level lasts 300 ns |
| InverterElm | V(in) rising | output falls, slew-limited |
| InvertingSchmittElm | V(in) crossing thresholds | hysteretic switch |
| TriStateElm | enable=low | output Hi-Z (via r_off + pulldown) |
| DelayBufferElm | step input | output follows after `delay` seconds |
| ClockElm | 100 Hz default | 0→5V square wave, 50% duty |

## Changelog

| Date | Change |
|------|--------|
| 2026-12-26 | XNOR gate; §02_07 De Morgan symbols, §02_08 delay of a gate (task_20261226_001836_logic-options) |
| 2026-04-19 | Initial version |
| 2026-12-25 | §02_06 outputs and state at the end of the text line (task_20261225_120500_unsaved-state) |
