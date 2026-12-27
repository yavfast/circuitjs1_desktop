# Transistor and Tube Elements — Specification  {#SP_ETR}

> **Code:** SP_ETR
> **Status:** draft
> **Created:** 2026-04-19
> **Updated:** 2026-12-27
>
> **Concept:** [C_ETR](./elements-transistors.concept.md)
> **Depends on specs:** [SP_ELB](./element-base.sp.md), [SP_SHM](./shared-models.sp.md)
> **Used by specs:** io-framework, editor
> **Plan:** [elements-transistors.plan.md](./elements-transistors.plan.md)
> **Backing analysis:** [.dev_flow/onboard/analysis/domain-core__cat-transistors.md](../.dev_flow/onboard/analysis/domain-core__cat-transistors.md)
>
> Catalog and contracts for the 13 transistor and tube elements.

## 01. Data Structures  {#SP_ETR_01}

### 01_01. Per-element catalog  {#SP_ETR_01_01}

| Element | Extends | Model | Polarity | Posts | V-sources | Non-linear | Dump-type | File:lines |
|---|---|---|---|---|---|---|---|---|
| TransistorElm (base) | CircuitElm | TransistorModel + per-elm `beta` | `pnp` flag: +1 NPN / -1 PNP | 3 (B,C,E) | 0 | yes | `'t'` (116) | TransistorElm.java:1-807 |
| NTransistorElm | TransistorElm | inherited | +1 (super false) | 3 | 0 | yes | `'t'` | NTransistorElm.java:1-37 |
| PTransistorElm | TransistorElm | inherited | -1 (super true) | 3 | 0 | yes | `'t'` | PTransistorElm.java:1-37 |
| MosfetElm (base) | CircuitElm | per-instance `vt`, `beta` + 2 Diode helpers (body diodes) | `pnp` + FLAG_PNP=1 | 3 or 4 with FLAG_BODY_TERMINAL | 0 | yes | `'f'` (102) | MosfetElm.java:1-728 |
| NMosfetElm | MosfetElm | inherited | +1 | 3/4 | 0 | yes | `'f'` | NMosfetElm.java:1-36 |
| PMosfetElm | MosfetElm | inherited | -1 | 3/4 | 0 | yes | `'f'` | PMosfetElm.java:1-36 |
| JfetElm | MosfetElm | per-instance `vt`, `beta` + 2 Diode helpers (gate junctions) | inherited `pnp` | 3 (showBulk=false) | 0 | yes (inherited) | `'j'` | JfetElm.java:1-301 |
| NJfetElm | JfetElm | inherited | +1 | 3 | 0 | yes | `'j'` | NJfetElm.java:1-32 |
| PJfetElm | JfetElm | inherited | -1 | 3 | 0 | yes | `'j'` | PJfetElm.java:1-13 |
| DarlingtonElm | CompositeElm | two NTransistorElm children | stored on elm + mutated into child pnp | 3 external | 0 | yes (any child) | 400 | DarlingtonElm.java:1-174 |
| NDarlingtonElm | DarlingtonElm | inherited | +1 | 3 | 0 | yes | 400 | NDarlingtonElm.java:1-16 |
| PDarlingtonElm | DarlingtonElm | inherited | -1 | 3 | 0 | yes | 400 | PDarlingtonElm.java:1-14 |
| TriodeElm | CircuitElm | per-instance `mu`, `kg1` only | N/A (unidirectional) | 3 (plate, grid, cathode) | 0 | yes | 173 | TriodeElm.java:1-325 |

### 01_02. BJT stamp block  {#SP_ETR_01_02}

Dense 3×3 conductance + 3-entry RHS per iteration:

    Base row:      gpi + gmu
    Collector row: gmu + go
    Emitter row:   gpi + gm + go
    RHS: stampRightSide with ceqbe, ceqbc (linearised equiv currents)

### 01_03. MOSFET stamp block  {#SP_ETR_01_03}

2×3 block into drain / source rows only (gate is zero-current in
square-law):

    rs = -pnp*ids0 + Gds*vds + gm*vgs
    stamp Gds, gm into (drain, source, gate) matrix entries
    stamp rs into RHS

Body-diode branch (optional): two `Diode.doStep` calls.

### 01_04. Triode stamp block  {#SP_ETR_01_04}

2×3 block (plate row ≅ drain, cathode row ≅ source). Grid row NOT
stamped in the plate block — grid current goes through an explicit
6 kΩ / 1e8 Ω resistor.

With `ival = Vgk + Vpk/μ ≥ 0` and `q = 1.5·√ival / kg1`, the slopes are
`gm = ∂I/∂Vgk = q` and `Gds = ∂I/∂Vpk = q/μ`.

## 02. Contracts  {#SP_ETR_02}

### 02_01. Polarity flag  {#SP_ETR_02_01}

`int pnp ∈ {+1, -1}`. N/P subclasses exist only to:

- Pass `true/false` for `pnpflag` to super ctor.
- Override `getDumpClass()` to return the base class so text-format
  dump type stays unique per base.
- Override `getShortcut()` on NPN, NMOS, PMOS (not on JFET / Darlington
  which are menu-only).

Consequence: a `NTransistorElm` dumped and reimported may come back as
`TransistorElm` with positive pnp, depending on factory path. The
subclass is a "new blank element" convenience.

### 02_02. Darlington composition  {#SP_ETR_02_02}

- Hard-coded netlist: `"NTransistorElm 1 2 4\rNTransistorElm 4 2 3"`.
- `modelExternalNodes = {1, 2, 3}` (B, C, E).
- Child `pnp` mutated in place by the Darlington ctor after super
  construction.
- Simulation fully delegated to children via CompositeElm default
  implementations.
- Gummel-Poon runs twice per Newton iteration; shared internal node
  (child1 E = child2 B) couples them through the matrix.

### 02_03. JFET add-on stamps  {#SP_ETR_02_03}

- Two `Diode` instances (`diodeGS`, `diodeGD`) stamped in `JfetElm.stamp`
  with polarity-aware orientation (anode on gate for n-JFET, cathode on
  gate for p-JFET).
- `JfetElm.doStep` calls `super.doStep` (MOSFET square-law) then steps
  both diodes.
- **Leakage of the gate.** The junctions are default diodes, which leak 0.17 uA
  in reverse: too much for a gate held through megohms. With
  `gate_saturation_current` (A, up to 1 mA; row "Gate Saturation Current") each is
  an ideal junction with this saturation current (1 pA for a 2N4117A); 0, the
  default, keeps the default diodes. Text line: the value stands behind the
  values of the MOSFET and before the voltages, with flag 512; SPICE gets the
  same junctions.
- `getCurrentIntoNode(n)`: `{ post 0 (gate): -(Igs+Igd), post 1: +Igs+ids,
  post 2: -ids+Igd }`; `Igs`/`Igd` are computed in `stepFinished` (since
  2026-10-04; before they stayed 0).
- MOSFET/JFET pin names and reported quantities
  ([SP_AGA_DEC_08](./agent-api.sp.md#SP_AGA_DEC_08)): post 1 is the source of
  an n-channel and the drain of a p-channel device; `getCurrent()` is the
  current into the drain terminal (positive into the drain for both
  polarities), `getVoltageDiff()` drain minus source; the scope keeps `ids`
  and post 2 minus post 1.
- Defaults: `vt = -4 V`, `β = 0.00125` (Hayes/Horowitz p.155).

- Side flags of JFET, Darlington and triode: [SP_EDI_02_06](./canvas-editor.sp.md#SP_EDI_02_06).

### 02_04. Saved operating point  {#SP_ETR_02_04}

A circuit may hold its state in transistors (a memory cell, a bistable
multivibrator), so they save where they were and start from there.

- **Text.** A BJT line has `Vbc Vbe` (base minus collector, base minus
  emitter); a MOSFET or JFET line ends with `Vg V1 V2`, the voltages of posts
  0, 1 and 2, after `vt beta` (and the values of [§02_07](#SP_ETR_02_07)). The three are written together, and only when
  one of them is not zero; a line without them, or with a `#` description in
  their place, loads as before, and older versions ignore them.
- **JSON.** The pin voltages of the state give the same values.
- **First step.** The first Newton iteration of every attempt at the first
  step after a load uses the saved voltages, without the per-iteration limits
  of §03; the next iterations go on from there, with the limits. A point that
  does not lead to a solution is given up: in panic mode; by a MOSFET or JFET
  also after four attempts at the step, and at once when the first solution
  is more than 20 V away from it at post 1 or 2 (voltages of another circuit,
  as in a pasted copy). Then it starts from zero, and the step goes on. A junction voltage starts no
  higher than `vcrit + 10·vt`. That step takes at least 7 iterations
  (`MIN_ITERATIONS_AFTER_LOAD`), so that gates, inverters and switches, which
  do not save their outputs, answer their real inputs before it is accepted.
  A chip without state answers a step later, and a switch in the way takes
  more iterations: a memory cell whose select line comes through them may
  still be overwritten after a text load. After a JSON load it is kept.
- **Before the first step** a dump writes the loaded values again.
- `reset()` drops them.

### 02_06. Stored charge of a bipolar transistor  {#SP_ETR_02_06}

A model with a junction capacitance or a transit time ([SP_SHM_01_02](./shared-models.sp.md#SP_SHM_01_02)) needs time to switch;
without them (the default) the transistor has no charge, and its matrix is the one of [§01_02](#SP_ETR_01_02) alone.

- **Charge**, as in SPICE (`bjtload.c`): base-emitter = depletion charge of CJE, VJE, MJE + TF · forward current / qb (for
  Vbe > 0; qb also depends on Vbc, so there is a cross slope); base-collector = depletion charge of CJC, VJC, MJC + TR · reverse
  current. Above half of the potential the depletion capacitance goes on as a straight line (FC = 0.5).
- **Integration** (`StoredCharge`): the current into a junction is the change of its charge over the step, linearized in every
  iteration as a conductance beside a source. Backward Euler in the first step after a start, then the trapezoidal rule with a
  share of 0.55 for the new current: with 0.5 a transistor with a transit time and no capacitance rings from step to step
  without end.
- **Start.** The charge follows from the junction voltages: those of the saved circuit after a load ([§02_04](#SP_ETR_02_04)), the
  present ones after a change of the model or the DC operating point, zero after a reset. The current starts from zero. The file
  does not hold the charge.
- During the search for the DC operating point ([SP_SIM_02_07](./simulator-core.sp.md#SP_SIM_02_07)) no charge moves.
- The currents of the posts include those into the charge; their sum is zero.
- A step with a charge has settled when both junction voltages change by less than 1 mV (for its first 30 iterations; then the
  common rule of 1 %).
- `CircuitMath.isConverged` takes a change below 1 nV as settled for every transistor: the rounding of a voltage near zero,
  a collector as high as the base, never gets below 1 % and cost hundreds of iterations a step.
- Not there: the resistances RB, RC, RE, the part of CJC beyond RB (XCJC), the capacitance of the substrate (CJS), the change of
  TF with the current and the voltage (XTF, VTF, ITF, PTF).

### 02_07. Channel-length modulation and gate capacitances  {#SP_ETR_02_07}

Three values of every MOSFET and JFET, all 0 by default; with zeros the element is the one of [§01_03](#SP_ETR_01_03).

| Value | Field, JSON key | Meaning |
|-------|-----------------|---------|
| λ, 1/V, ≥ 0 | `lambda`, `channel_length_modulation` | The channel current is multiplied by `1 + λ·Vds`, in the linear region too, so it stays continuous |
| Cgs, F, ≥ 0 | `sourceCapacitance`, `gate_source_capacitance` | Constant capacitance from the gate to the source |
| Cgd, F, ≥ 0 | `drainCapacitance`, `gate_drain_capacitance` | The same to the drain |

- Source and drain are the pins of these names ([SP_AGA_DEC_08](./agent-api.sp.md#SP_AGA_DEC_08)), post 2 and 1 of a p-channel
  device. (Falstad's program puts Cgs at post 1 of both polarities, so at the drain of its p-channel devices.)
- **Integration**: `StoredCharge` with backward Euler. A gate often stands straight at a source, where a jump of the voltage gives
  a current in its own step; the trapezoidal rule would ring after it.
- **Start**: as [§02_06](#SP_ETR_02_06): the charge follows from the saved voltages, from the present ones after a change of a
  capacitance or the DC operating point, zero after a reset or when the saved voltages are given up. While the operating point is
  looked for, a capacitance is a resistor of 1e10 Ω, as a capacitor is.
- The pin currents include those through the capacitances, so `getCurrent()` (the drain current) does; the scope's `ids` is that of
  the channel, and the power is that of the channel (and of the body diodes of a MOSFET). `getConnection` joins the gate with the channel when a capacitance is there: such a gate may float.
- **Files**: flag 256 of a text line says that `λ Cgs Cgd` stand after `beta`, before the saved voltages; it is set exactly when one of
  them is not zero, also after an edit of the raw flags. An impossible value counts as 0. JSON writes each key only when its value is not zero.
- **Dialog**: rows 6, 7 and 8, whatever options stand before (`getRowAfter`), because sliders are saved with the row.

## 03. Validation Rules  {#SP_ETR_03}

- **`TransistorElm.limitStep`** — SPICE-style Newton voltage limit on
  `vbe` and `vbc`; sets `converged=false` when limiting fires.
  `maxDelta=2·vt` (20·vt in panic).
- **`TransistorElm` NaN/Inf guards** — on `qb`, `dqbdve`, `dqbdvc`,
  `gpi`, `gmu`, `go`, `gm`, `ceqbe`, `ceqbc`, `ib`, `ic`, `ie`.
- **`TransistorElm.stepFinished`** — `|I| ≤ 1e12`; over-limit →
  `converged=false`.
- **`TransistorElm` gmin escalation** — an extra junction conductance that
  grows from 1e-9 S to 0.1 S. It is driven by the transistor's own count of
  iterations in which it had not converged, within one attempt at a time
  step (over 100; over 20 in panic), never by the simulator's
  `subIterations`: a slow part elsewhere adds no current to a transistor
  that has settled.
- **`TransistorElm.badIters`** — steps in a row that needed the escalation;
  at 200 (normal) / 1M (panic) the escalation stops.
- **`MosfetElm.nonConvergence`** — adaptive: diff<10 mV always OK;
  looser than 0.1 % after subIterations>10 and even looser >100.
- **`MosfetElm`** — `maxDelta=0.5` V (5 V panic); cutoff/saturation
  `Gds = max(1e-8, getExtraConvergenceGmin())`.
- **`TriodeElm`** — fixed ±0.5 V per-iteration limit on grid/cathode;
  convergence tol 0.01 V.
- **Breakdown limits:** none in category — no zener-style reverse-
  breakdown on BJT, no gate-oxide breakdown on MOSFET.

## 04. State Transitions  {#SP_ETR_04}

No explicit state machines — all sequential work is Newton iteration
state (lastvbc/lastvbe, lastv0/1/2, etc.).

## 05. Verification Criteria  {#SP_ETR_05}

### 05_01. Functional Expectations  {#SP_ETR_05_01}

| Element | Scenario | Expected |
|---------|----------|----------|
| NTransistorElm | NPN common-emitter, small-signal | ic ≈ β·ib, vce > 0 |
| NMosfetElm | Vgs > Vt, Vds small | linear region, ids ≈ β·(Vgs-Vt)·Vds |
| NMosfetElm | saturation | ids ≈ ½β·(Vgs-Vt)² |
| NJfetElm | reverse-biased gate | gate diodes off, square-law channel |
| NJfetElm, `gate_saturation_current` 1 pA | gate at -3 V through 1 GOhm; text and JSON reload | the gate stays at -3 V (with default diodes it does not), also after a reload |
| DarlingtonElm | gain = β₁ · β₂ | current amplification |
| two cross-coupled MOSFETs, JFETs or BJTs of either polarity | text or JSON save and load, undo | the side that conducted conducts again |
| two PNP current source | shares a supply with an oscillating transformer stage | its current stays steady, no spikes |
| NTransistorElm, PTransistorElm | square wave through 100 kΩ, TF = 0.1 µs, β = 100 | collector voltages of ngspice within 0.03 V; PNP mirrored |
| a transistor whose model has no charge | any circuit | the run and the model line are those of a program without charges |
| NMOS, PMOS, JFETs with Cgs and Cgd | a gate swinging behind 1 kΩ, a resistor at the drain | the run of the same circuit with capacitors at the pins |
| TriodeElm | plate load line | ids = ival^1.5/kg1; grid conducts via 6kΩ when Vgk>0 |

### 05_02. Invariant Checks  {#SP_ETR_05_02}

- All elements report 0 voltage sources.
- BJT / MOSFET symmetry under N↔P via `pnp` flag.
- Darlington sum-over-children post/vs counts yield 3 external / 0 vs.

### 02_05. The look a circuit shares  {#SP_ETR_02_05}

All transistors of a circuit are drawn alike, and so are its MOSFETs: `CircuitDocument.symbolFlags`
(`SymbolFlags`) holds the circle of the transistors and the digital symbol and hidden bulk of the MOSFETs,
as flag bits. An element takes them in `setPoints()`, and in `draw()` when they changed.

- **Set by** the element dialog, in the circuit of the element, whose elements take it at once, also when
  another tab is shown (a save writes the flags of each element); by a load, from the saved flags of the last
  such element (`takeSymbolFlags`; text line, JSON `_flags`). A JFET has neither look: it says nothing of the MOSFETs and keeps its own flags.
- **Not by** the parts of a subcircuit or of a built-in composite, nor by a paste into a circuit that has such
  elements: the pasted ones take its look. Into a circuit without any, they bring theirs.
- A new tab and new content start with the default look. An Undo restores the flags with the text; an agent's rejected call
  puts them back (`DocumentSnapshot`).

## Changelog

| Date | Change |
|------|--------|
| 2026-12-26 | §02_07: channel-length modulation and gate capacitances of MOSFETs and JFETs (task_20261226_024926_mosfet-dynamics) |
| 2026-12-26 | §02_06: junction capacitances and transit times; a junction voltage near zero settles (task_20261226_023808_transistor-charge) |
| 2026-12-25 | §02_05: the look of transistors and MOSFETs belongs to the circuit, not to the session |
| 2026-12-24 | §02_04: MOSFETs and JFETs save their voltages in the text format; all transistors start from the saved ones |
| 2026-04-19 | Initial version |
| 2026-12-24 | §01_04: triode slopes named. §03: gmin escalation follows the transistor's own convergence; §05_01 row |
| 2026-12-24 | §02_03: JFETs, Darlingtons and triodes can be mirrored |
| 2026-12-26 | §02_05: a JFET keeps its own flags (task_20261226_092659_subcircuit-view) |
| 2026-12-27 | §02_03: the leakage of a JFET gate can be set (task_20261227_085000_led-converter) |
