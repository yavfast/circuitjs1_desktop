# Op-Amp and Analog-Signal Elements — Specification  {#SP_EOA}

> **Code:** SP_EOA
> **Status:** draft
> **Created:** 2026-04-19
> **Updated:** 2026-12-26
>
> **Concept:** [C_EOA](./elements-opamps-analog.concept.md)
> **Depends on specs:** [SP_ELB](./element-base.sp.md), [SP_GEO](./geometry.sp.md), expression-engine spec
> **Used by specs:** io-framework, editor
> **Plan:** [elements-opamps-analog.plan.md](./elements-opamps-analog.plan.md)
> **Backing analysis:** [.dev_flow/onboard/analysis/domain-core__cat-opamps-analog.md](../.dev_flow/onboard/analysis/domain-core__cat-opamps-analog.md)
>
> Catalog and contracts for the 18 op-amp / analog-signal elements.

## 01. Data Structures  {#SP_EOA_01}

### 01_01. Per-element catalog  {#SP_EOA_01_01}

| Element | Extends | Posts | V-sources | Linear? | Dump-type | Parameters | File:lines |
|---|---|---|---|---|---|---|---|
| OpAmpElm | CircuitElm | 3 (in-, in+, out) | 1 | no | `'a'` (97) | maxOut, minOut, gbw (unused), gain, saved V(in-)/V(in+) | OpAmpElm.java:33-392 |
| OpAmpSwapElm | OpAmpElm | 3 | 1 | no | — (getDumpClass=OpAmpElm.class) | inherits; sets FLAG_SWAP | OpAmpSwapElm.java:24-36 |
| OpAmpRealElm | CompositeElm | 5 (in-, in+, out, V+, V-) | via subnetlist | depends on children | 409 | modelType (LM741 / LM324 / LM324v2), slewRate, currentLimit, capValue | OpAmpRealElm.java:14-369 |
| OTAElm | CompositeElm | 5 (in+, in-, Iabc, Ibias, out) | via subnetlist | depends on children | 402 | posVolt (+5..+20V), negVolt (-20..-5V) | OTAElm.java:12-211 |
| ComparatorElm | CompositeElm | 3 (in-, in+, out) | via subnetlist (OpAmp+Switch+Ground) | yes (inherits children) | 401 | FLAG_SMALL, FLAG_SWAP, drawing size | ComparatorElm.java:12-152 |
| SchmittElm | InvertingSchmittElm | 2 | 1 | yes | 182 | inherits; non-inverting transfer | SchmittElm.java:31-123 |
| InvertingSchmittElm | CircuitElm | 2 | 1 | yes | 183 | slewRate (V/ns), lowerTrigger, upperTrigger, logicOnLevel, logicOffLevel | InvertingSchmittElm.java:33-247 |
| VCVSElm | VCCSElm | inputCount+2 | 1 | no | 212 | expr, exprString, inputCount | VCVSElm.java:27-149 |
| VCCSElm | ChipElm | inputCount+2 | 0 | no | 213 | expr, exprString, inputCount | VCCSElm.java:34-274 |
| CCVSElm | VCCSElm | inputCount+2 (pairs) | 1 spice / 1+inputPairCount normal | no | 214 | expr, inputCount (even), FLAG_SPICE | CCVSElm.java:31-267 |
| CCCSElm | VCCSElm | inputCount+2 (pairs) | 0 spice / inputPairCount normal | no | 215 | expr, inputCount (even), FLAG_SPICE | CCCSElm.java:31-269 |
| CC2Elm | ChipElm | 3 (X, Y, Z) | 1 | yes (linear stamps) | 179 | gain (±1) | CC2Elm.java:28-119 |
| CC2NegElm | CC2Elm | 3 | 1 | yes | — (getDumpClass=CC2Elm.class) | gain=-1 | CC2NegElm.java:5-12 |
| VCOElm | ChipElm | 6 (Vi, Vo, C, C, R1, R2) | 3 | no | 158 | cResistance=1e6 const, internal cDir | VCOElm.java:28-142 |
| PhaseCompElm | ChipElm | 3 (I1, I2, O) | 1 | no | 161 | internal ff1, ff2 | PhaseCompElm.java:28-103 |
| AnalogMuxElm | ChipElm | 2^n inputs, n select, Z | 0 | no | 440 | select bits n (1–6), r_on, r_off, threshold, FLAG_PULLDOWN | AnalogMuxElm.java |
| GyratorElm | CircuitElm | 4 (P1+, P2+, P1-, P2-) | 0 | yes | 441 | width, gyration resistance | GyratorElm.java |
| NortonAmpElm | OpAmpElm | 3 (in-, in+, out) | 1 | no | 442 | as OpAmpElm, 0–12 V | NortonAmpElm.java |

## 02. Contracts  {#SP_EOA_02}

### 02_01. OpAmpElm piecewise-linear companion  {#SP_EOA_02_01}

Three regions:

| Region | Condition | Slope dx | Offset x |
|--------|-----------|----------|----------|
| linear | `|vd| < maxAdj/gain` | `gain` | midpoint |
| upper sat | `vd > maxAdj/gain` | `1e-4` | `maxOut` |
| lower sat | `vd < −maxAdj/gain` | `1e-4` | `minOut` |

Stamp: `(vn, in-) = +gain`, `(vn, in+) = −gain`, `(vn, out) = 1`,
RHS = offset. Convergence: `|Δvd| > 0.1 V` or out-of-rail by >0.1 V →
`converged=false`. A random number of the circuit (`solverRandom(4) == 1`, [SP_SIM_02_05](./simulator-engine.sp.md#SP_SIM_02_05)) kicks limit cycles.

**Overload.** Up to 1000 A the output is an ideal source. Past it the output
voltage sags by 1 mΩ: `Vout = x + r·(I − sign(I)·1000 A)`, stamped as
`(vn, vn) = −r` and its right side. `I` is the output current of the last
iteration; a change of the overload state → `converged=false`. The rail check
above applies to `Vout` without the sag: current forced into an output at its
rail moves it outside the rails. An output that
drives a P-N junction into another ideal source has a finite solution only
this way.

### 02_02. VCCS-family finite-difference Jacobian  {#SP_EOA_02_02}

One class, `SourceFunction`, holds the expression, its state and the linearization of all controlled sources, also of the two-terminal ones ([SP_ESRC_02_06](./elements-sources.sp.md#SP_ESRC_02_06)). Its inputs are the pins of the element, then the names of the expression ([SP_ESRC_02_07](./elements-sources.sp.md#SP_ESRC_02_07)): a voltage between two nodes or the current of an ammeter. The element stamps the slopes (`stampPinSlope`, `stampVoltageSlope`, `stampCurrentSlope`) and the rest.

For each Newton iteration:

1. Set `exprState.values[i] = V_i` for every input `i ∈ [0..inputCount)`, and the value of every name.
2. Evaluate `v0 = expr.eval(exprState)`.
3. For each input i: `Δv = v − lastV`, at least 1e-6 V (1e-9 A for a
   current input),
   `dx = (expr(v) − expr(v − Δv)) / Δv`.
4. Stamp partial via appropriate primitive (per SP_EOA_01 table).
5. `rs -= dx * x_i`; stamp final RHS (or current source).
6. If `|V_i − lastV_i| > getConvergeLimit()` → `converged=false` (a tenth of
   it, in amperes, for a current input).
7. **Output check.** The solved output, taken from the linearization stamped
   in the previous iteration at the solved inputs, must agree with `v0`:
   a difference above `max(floor, 0.1 % of |v0|)` → `converged=false`. The
   floor is 1 µV for a voltage output and 1 nA for a current output. It holds
   for VCVS, VCCS, CCVS and CCCS: an input that settled within its own limit
   does not prove the output of a steep function.
   **Exit.** A function that jumps inside a negative feedback loop (a
   comparator, a bang-bang regulator) may have no solution in a step. From
   the fifth mismatch in one attempt at a step the way between the inputs of
   the last two iterations is halved 36 times, towards the larger change: a
   change that stays, above the tolerance and above 1/16 of the whole change,
   is a jump. After 20 more mismatches (settled inputs or not) settled inputs
   are then enough. A smooth function, however steep, is held for 100 mismatches
   with settled inputs; with an adaptive time step the step is halved
   before that. Limit: a jump found in an attempt stays found, so a function
   with a jump close to a steep smooth part may still pass a few unsolved
   steps.

`getConvergeLimit()` = 0.001 V initially, relaxed to 0.1 V after 200
sub-iterations.

### 02_03. CCVS/CCCS current sensing  {#SP_EOA_02_03}

- Stamp `stampVoltageSource(n1, n2, vn, 0)` across each input pair.
- Solver sets `pins[i+1].current = +I_vs`.
- `setCurrent(vn, c)` demuxes by matching `voltSource` to pin index.
- `FLAG_SPICE` path: skip zero-volt dummy sources; use externally
  supplied `VoltageElm`s resolved via `setParentList()`.

### 02_04. Schmitt state machine  {#SP_EOA_02_04}

InvertingSchmittElm:

    state=false (out at logicOffLevel):
        if V(in) < lowerTrigger: state = true
    state=true (out at logicOnLevel):
        if V(in) > upperTrigger: state = false

Non-inverting `SchmittElm`: opposite polarity. Slew: per-step output
change capped at `slewRate * timeStep * 1e9` V (note the 1e9 because
slewRate is in V/ns).

### 02_05. Composite analog elements  {#SP_EOA_02_05}

- `OpAmpRealElm` — three model strings (`model741String`,
  `lm324ModelString`, `lm324v2ModelString`). Slew rate tuned via
  compensation cap `C = 30e-12 / (slewRate / 0.6)`. Current limit
  adjusts output-stage resistors + transistor betas. `FLAG_FLIP` (4) puts the
  inputs and the supplies on the other side ([SP_EDI_02_06](./canvas-editor.sp.md#SP_EDI_02_06)).
- `OTAElm` — 2 RailElm supplies (±9 V) + 15 transistors with
  Iabc / Ibias programming inputs.
- `ComparatorElm` — OpAmpElm + AnalogSwitchElm + GroundElm. Op-amp's
  sign gates switch to ground, producing 0 V / Hi-Z output.

### 02_06. VCO internal oscillator  {#SP_EOA_02_06}

- 6 posts: Vi (control), Vo (output), 2 cap pins, R1 (sense-VS = k·Vi),
  R2 (5 V supply).
- Internal state: `cCurrent`, `cDir ∈ {+1, -1}`.
- Thresholds: `vo<2.5 && vc>4.5` → latch `vo=5`, `dir=-1`;
  `vo>2.5 && vc<0.5` → latch `vo=0`, `dir=+1`.
- Output swing: 0–5 V. Frequency set by external R, C; Vi modulates.
- Permanent 1 MΩ across cap pins to avoid singular matrix.

### 02_07. Phase comparator  {#SP_EOA_02_07}

- Two edge-triggered flip-flops `ff1`, `ff2`.
- `ff1` set on rising I1; `ff2` set on rising I2.
- Both set → both reset.
- Output: high if ff1 only, 0 V if ff2 only, Hi-Z (stamp `1` on VS
  diagonal) otherwise.
- Threshold: inherited `getThreshold()` (half highVoltage).

### 02_08. Analog multiplexer  {#SP_EOA_02_08}

`AnalogMuxElm`: the select pins (high above `threshold`) choose which of the inputs is joined with `Z`.

- The chosen input is joined with `Z` through `r_on` (20 Ω), in both directions: a source at `Z` reaches the input. The select pins take no current.
- With the pulldown (default) every input and `Z` have `r_off` (10 GΩ) to ground and the other inputs are cut off; without it `r_off` lies between them and `Z`. As in the analog switch ([C_EOA](./elements-opamps-analog.concept.md)).
- A step reads the select pins in every iteration, and takes three of them at least after a load.
- Text: `440 … selectBits r_on r_off threshold`. JSON `AnalogMultiplexer`: `select_bits`, `on_resistance`, `off_resistance`, `threshold`, `pulldown`. Values out of range leave the default.

### 02_09. Gyrator  {#SP_EOA_02_09}

`GyratorElm`: the voltage of each port makes the current of the other: `I1 = V2 / R`, `I2 = −V1 / R`, the current of a port counted into its plus pin. It neither takes nor gives power. A capacitor C at port 2 is a coil of `R²·C` at port 1.

- Two voltage-controlled current sources, no state. Each port has `10⁶·R` across it: a source at one port and nothing at the other has no solution otherwise. The open port then shows a very high voltage, as an ideal gyrator would.
- The second line of pins lies at `width` from the first one, negative above it or to its left; it can be mirrored and turned.
- Text: `441 … width R`. JSON `Gyrator`: `resistance`, `width`. Falstad's program does not save the resistance: a gyrator of its file has 1 kΩ and the width 32, which is what that program shows as well.

### 02_10. Norton amplifier  {#SP_EOA_02_10}

`NortonAmpElm`, as an LM3900: the output rises while the current into `in+` is larger than that into `in-`.

- Each input is a diode to ground (the default model). The two are alike, so equal currents make equal voltages, and the op-amp of [§02_01](#SP_EOA_02_01) compares these voltages. Both inputs lie one diode drop above ground, as in the real part.
- With feedback the currents are equal: an input of `V` over `R1` at `in+` and `Rf` from the output to `in-` give `Vout = Vd + (V − Vd)·Rf/R1`.
- The output goes from 0 to 12 V by default. An input that is driven below ground takes only the leakage of its diode; with both below ground the output follows the higher voltage.
- Text: `442`, fields of `OpAmpElm`. JSON `NortonAmp`, keys of `OpAmp`.
- Falstad's `<nor>` has `in+` as its first pin and at the top; the translator changes both over, also in a subcircuit. There `in-` lies at 0 V instead of a diode drop, so an output with feedback is lower by `Vd`.

## 03. Validation Rules  {#SP_EOA_03}

- OpAmpElm: `gain ∈ [10, 1_000_000]` via EditInfo. Legacy `FLAG_LOWGAIN`
  → 1000; no flag → 100000.
- OpAmpElm: out-of-rail by >0.1 V, without the overload sag →
  `converged=false`.
- OpAmpRealElm: editing model rebuilds composite (`ei.newDialog = true`).
- OTAElm: EditInfo range enforces `posVolt ∈ [5,20]`, `negVolt ∈ [-20,-5]`.
- InvertingSchmittElm: auto-swap lower/upper if inverted; thresholds
  ∈ [0.01, 5] V.
- VCCSElm: Expr parse error → `Window.alert`; expr=null → doStep skips.
- CCVSElm/CCCSElm: odd inputCount rejected (inputs are differential
  pairs).
- CCVSElm `getConnection(n1,n2) = n1/2 == n2/2`.
- OpAmpElm `getConnection() = false`, `hasGroundConnection(2)=true`.

## 04. State Transitions  {#SP_EOA_04}

Schmitt state machine — see 02_04. VCO direction flip — see 02_06.

## 05. Verification Criteria  {#SP_EOA_05}

### 05_01. Functional Expectations  {#SP_EOA_05_01}

| Element | Scenario | Expected |
|---------|----------|----------|
| OpAmpElm | linear region | `Vout = gain · Vd`, clipped to [minOut, maxOut] |
| InvertingSchmittElm | Vi crosses upperTrigger | output snaps low (with slew) |
| VCCSElm | expr = `a*b` | output current = `V(in0)·V(in1)` |
| VCCS, VCVS, CCVS, CCCS | square-law function of a 1 mV or 1 µA input | the output equals the function of the input at every step, within 0.1 % |
| CCVSElm | `abs(dadt)` in a 1 H, 10 µF loop | output is `|di/dt|`, never negative |
| VCVSElm | `5*tanh(5000*(b-a))` follower through an RC pair, adaptive step | the output equals the function at every step |
| VCVSElm | `a<b?5:0`, the input decays from 1 mV to 0 | the output stays 0 |
| VCCS, VCVS, CCVS, CCCS | function that jumps at a threshold, in a negative feedback loop | the loop regulates; no recovery, no forced steps |
| OpAmpElm | saturated output into 220 µF, or held by an ideal 40 V source through 10 mΩ | converges without recovery |
| OpAmpElm | saturated output into a diode, or a base-collector junction, held by an ideal source | converges without recovery; the output sags below the rail |
| VCOElm | Vi step | output frequency changes accordingly |
| PhaseCompElm | two aligned clocks | output Hi-Z steady |
| AnalogMuxElm | 1–4 V at the inputs, 1 kΩ at Z; a source at Z | Z follows the chosen input over 20 Ω; only the chosen input gets the voltage |
| GyratorElm | 5 V at port 1, 2 kΩ at port 2, R = 1 kΩ | V2 = 10 V, I1 = 10 mA, no power |
| GyratorElm | 1 µF at port 2, beside a coil of 1 H, a square wave over 1 kΩ | the same voltage within 0.1 % at every step |
| NortonAmpElm | 5 V over 1 MΩ, feedback 1 MΩ; two different currents without feedback | Vout = 5 V; 12 V or 0 V |

## Changelog

| Date | Change |
|------|--------|
| 2026-04-19 | Initial version |
| 2026-12-24 | §02_01: output overload past 1000 A. §02_02: the output check, finer current difference; §05_01 rows |
| 2026-12-24 | A text line with `FLAG_GAIN` but no gain value has the gain 100000 |
| 2026-12-24 | §02_05: the real op-amp can be mirrored in every direction |
| 2026-12-25 | §02_02: one class for the output function, names as inputs (task_20261225_084800_two-terminal-sources) |
| 2026-12-26 | §02_08–§02_10: analog multiplexer, gyrator, Norton amplifier (task_20261226_005554_analog-elements) |
