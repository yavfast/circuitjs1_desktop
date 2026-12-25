# Complex IC Elements — Specification  {#SP_ECH}

> **Code:** SP_ECH
> **Status:** draft
> **Created:** 2026-04-19
> **Updated:** 2026-12-24
>
> **Concept:** [C_ECH](./elements-chips.concept.md)
> **Depends on specs:** [SP_ELB](./element-base.sp.md), [SP_UTL](./util-locale-log.sp.md), [SP_GEO](./geometry.sp.md), [SP_RND](./rendering-primitives.sp.md)
> **Used by specs:** circuit element factory, renderer, file I/O glue
> **Plan:** [elements-chips.plan.md](./elements-chips.plan.md)
>
> **Backing analysis:** [.dev_flow/onboard/analysis/domain-core__cat-complex-ics.md](../.dev_flow/onboard/analysis/domain-core__cat-complex-ics.md)
>
> Dense catalog, per-element contracts, stamping strategies and validation
> rules for the seven Complex IC elements (ADC, DAC, Mux, DeMux,
> SevenSegDecoder, SevenSeg, SRAM, ROM, the bank of multiplexers).

## 01. Element Catalog  {#SP_ECH_01}

> Implements: [C_ECH_02](./elements-chips.concept.md#C_ECH_02)

### 01_01. Element Table  {#SP_ECH_01_01}

| Element | Extends | Pins (postCount) | V-sources | Mem/State | Dump-type | Key params |
|---|---|---|---|---|---|---|
| `ADCElm` | ChipElm | `bits + 2` (D0..Dn-1, In, V+) | `bits` | pin values | 167 | `bits`, V+ pin reference |
| `DACElm` | ChipElm | `bits + 2` (D0..Dn-1, O, V+) | 1 | none | 166 | `bits`, V+ pin reference |
| `DeMultiplexerElm` | ChipElm | `2^selectBitCount + selectBitCount + 1` | `2^selectBitCount` | pin values | 185 | `selectBitCount` (1..6), `FLAG_IDLE_HIGH=16` |
| `MultiplexerElm` | ChipElm | `2^sbc + sbc + 1 [+invQ] [+STR]` | 1 or 2 | pin values | 184 | `selectBitCount` (1..6/8 mismatch), `FLAG_INVERTED_OUTPUT=2`, `FLAG_STROBE=4` |
| `SevenSegDecoderElm` | ChipElm | segments + 4 (+BI); 7, 14 or 16 segments | one per segment | pin values | 197 | `FLAG_ENABLE=2`, `FLAG_BLANK_F=4`, `FLAG_14_SEGMENTS=32`, `FLAG_16_SEGMENTS=64` |
| `SevenSegElm` | ChipElm | `segmentCount` (+1 if diodes) | **0** | `Diode[]` | 157 | `baseSegmentCount ∈ {7,14,16}`, `extraSegment ∈ {NONE,DP,COLON}`, `diodeDirection ∈ {-1,0,1}` |
| `SRAMElm` | ChipElm | `2 + addressBits + dataBits` | `dataBits` | `HashMap<Integer,Integer>`, address, internal nodes | 413 | `addressBits` (2..16), `dataBits` (2..16), contents |
| `ROMElm` | SRAMElm | `1 + addressBits + dataBits` | `dataBits` | as SRAMElm | 443 | as SRAMElm |
| `GangedMultiplexerElm` | ChipElm | `3 × count + 1 [+count invY] [+STR]` | `count` or `2 × count` | pin values | 446 | `count` (1..16, new: 4), `FLAG_INVERTED_OUTPUT=2`, `FLAG_STROBE=4` |

Invariants:
- All extend `ChipElm` and use `setupPins()` + `execute()` / overridden
  `doStep()`.
- `isDigitalChip()==false` for ADC/DAC/SevenSegElm — suppresses the
  High-Logic-Voltage edit row.
- Only `SRAMElm`, `ROMElm` and `SevenSegElm` (with diodes) declare
  `nonLinear() == true`.
- `SevenSegElm.getVoltageSourceCount() == 0` — passive display-only.

### 01_02. Conversion Numerics (ADC/DAC)  {#SP_ECH_01_02}

- **ADC:** `imax = (1 << bits) - 1`; `val = imax * V(In) / V(V+)`; int cast,
  clamp `[0, imax]`; no rounding; LSB pin at bottom, MSB at top on east side.
- **DAC:** bit `i = V(Di) > getThreshold()`; `v = ival * V(V+) / ((1<<bits)-1)`;
  single voltage source updated in overridden `doStep()`.

### 01_03. Mux/DeMux Decode  {#SP_ECH_01_03}

- Little-endian select decoding: `sel = Σ(pins[outCount + i].value << i)`.
- Mux: forward `pins[sel].value` to Q; strobe blanks output (active-high);
  `/Q` added via second voltage source when `FLAG_INVERTED_OUTPUT` set.
- `GangedMultiplexerElm` (74157, 74158): `count` multiplexers of two inputs. S low takes A*n* to Y*n*, S high B*n*, for all together; STR high makes every Y low; the option adds an inverted output beside each Y. Pins in the text line and in subcircuits: A1, B1, A2, B2, …, S, Y1…, /Y1…, STR.
- DeMux: clear all outputs, route input to `pins[sel]`. With "Keep Inactive Outputs High (74139)" the others are high; the input goes to the selected one as it is, so with the input low the selected output is the low one.
- Decoder: the outputs a, b, … are the segments of `SevenSegElm` with the same number of segments, in its order; the digits 0–9 and A–F.

### 01_04. SRAM State Model  {#SP_ECH_01_04}

- Storage: sparse `HashMap<Integer,Integer> map`; unwritten cells = 0.
- Internal nodes: one per `dataBits`; bridged to external D-pin via
  1 Ω while the outputs are enabled; otherwise the pin has 1e8 Ω to ground, so
  that a free pin is low and does not show the data. While WE is asserted the
  1e8 Ω goes to the internal source: a pin that its driver lets go shortly
  before the end of the write keeps the cell.
- Read: push `highVoltage` per '1' bit to internal source.
- Write: on `stepFinished`, if WE asserted, sample D-pins by threshold and
  `map.put(addr, data)`.
- Contents as text, in the dialog and in the JSON property `contents` (left out when no cell is written): lines `address: value value …`, decimal, `0x…` or `0b…`, not negative; blank lines and further spaces are allowed. When a part is no number, the contents stay as they are: the dialog stays open and names that part ([SP_EIC_02_02](./edit-info-contract.sp.md#SP_EIC_02_02)), a JSON load writes it to the log.
- A text nobody changed is not handed over: what the circuit wrote while the dialog was open stays.
- A reset keeps the contents, as it keeps the position of a switch ([SP_SIM_02_05](./simulator-engine.sp.md#SP_SIM_02_05)).
- Contents from a file: one byte per value, or two (the high one first) when the memory has more than 8 data bits; a lone last byte is a high one.

### 01_05. SevenSeg Rendering  {#SP_ECH_01_05}

- Three geometry LUTs: `display7[]` (7 straight), `display14[]` (14 incl.
  diagonals), `display16[]` (16 with fills).
- Two-pass draw: diagonals first, then straights.
- Optional DP/colon rendered as rotated square offset right of grid.
- Drive modes:
  - `diodeDirection==0` — pure logic (red/darkred fill).
  - `diodeDirection==1` — common-cathode LED, gnd pin added.
  - `diodeDirection==-1` — common-anode LED, Vcc pin added.

### 01_06. Pin names and the end point  {#SP_ECH_01_06}

- A pin name is written in the font of the chip, shrunk until it fits. In a chip wider than two cells a name on the left or right side has more room (`2.5 + width - 3` cells), except in a row where a pin of the top or bottom side has its name. A chip with a label in its middle has that room only without top and bottom pins.
- The end point of a chip is not drawn. While a chip is placed, it goes at most one cell past the right side: farther out it would widen the bounds of the circuit (centring, image export).

### 01_07. ROM  {#SP_ECH_01_07}

`ROMElm` is an SRAM without the pin WE: only the dialog and the file change its contents ([§01_04](#SP_ECH_01_04), the same text, file button and JSON property `contents`). Pins in the text line and in subcircuits: OE (active low), A*n*…A0, D*n*…D0. An open OE is low, so the outputs are on. The options of Falstad's SRAM, which its dialog shows for the ROM too, change nothing there and are not read.

## 02. Contracts  {#SP_ECH_02}

### 02_01. Per-element Stamping Contract  {#SP_ECH_02_01}

Purpose: define how each element participates in MNA stamping.

| Element | Stamp strategy | Voltage sources | Newton-nonlinear? |
|---|---|---|---|
| ADCElm | `bits` one-per-bit VS stamped once in ChipElm.stamp | bits | no |
| DACElm | 1 VS; update every doStep | 1 | no |
| MultiplexerElm | 1 VS (+1 if invQ); update via execute | 1–2 | no |
| DeMultiplexerElm | `2^sbc` VS; route per select | 2^sbc | no |
| SevenSegDecoderElm | one VS per segment; update via execute | 7, 14, 16 | no |
| SevenSegElm | no VS; optional diodes via stampNonLinear + doStep | 0 | yes (if diodes) |
| SRAMElm, ROMElm | `dataBits` internal VS + per-bit switched resistor | dataBits | yes |
| GangedMultiplexerElm | 1 VS per output; update via execute | count, 2 × count | no |

### 02_02. Persistence  {#SP_ECH_02_02}

Inputs (all dumps):
| Parameter | Type | Required | Constraints |
|-----------|------|----------|-------------|
| super.dump() | string | yes | ChipElm prefix (type, x, y, flags) |

Per-element appended tokens:
- ADC/DAC: `bits` (via ChipElm dump of highVoltage + bits).
- Mux/DeMux: `selectBitCount`; GangedMultiplexer: `count`.
- SevenSeg: `baseSegmentCount extraSegment diodeDirection`.
- SRAM, ROM: `addressBits dataBits` + runs `addr v0 v1 … -1` … terminator `-2`.

Errors:
| Code | Condition | Guidance |
|------|-----------|----------|
| PARSE_FAIL_SWALLOW | empty catch on tokens | defaults applied silently |
| SRAM_DUMP_CORRUPT | parseNumber fails mid-run | remainder of map discarded |

### 02_03. Step Contract  {#SP_ECH_02_03}

Holds for every `ChipElm` whose logic is in `execute()`, sequential and custom logic included.

| Hook | When | What a chip does |
|---|---|---|
| `startIteration()` | at the start of every attempt of a time step | on the first attempt: reads the input pins from the finished previous step, runs `execute()`; until a step finishes, further attempts do nothing |
| `doStep()` | every Newton iteration | writes the output voltage sources from `pins[i].value`; never reads a logic input into state |
| `stepFinished()` | once per finished step | ends the load guard (below) once the circuit has settled |

- A value that appears only while the step converges never changes a chip's state.
- A step retried with a smaller time step, or forced through without a solution, keeps the outputs and state of its first attempt until a step finishes (`CircuitSimulator.finishedSteps`): an edge is neither taken twice nor lost.
- An output answers its input one time step later, in linear and nonlinear circuits alike.
- `PhaseCompElm` keeps its edge memory in `startIteration()` too. Conversions without state (DACElm, SRAM read, VCO, controlled sources) stay in `doStep()`.
- **Load guard.** A saved circuit keeps the outputs of its chips but not the level of their clocks, and a clock or a reset that comes through other parts arrives some steps after the load. A chip that keeps state (`skipExecuteAfterLoad`) therefore does not run after a load (text, undo, paste, JSON state) until the circuit has settled: from the second finished step on, no node moved by a tenth of the chip's high level or more within a step. A circuit that keeps switching ends the guard after 20 steps. Then the chip takes the present levels as the previous ones: a clock that is high by then is not an edge. A real edge within the guard is not counted.
- The guard is armed by `ChipElm` itself, for every chip; it holds the sequential chips of [SP_ELS](./elements-logic-sequential.sp.md) (except `TimerElm`; `SeqGenElm` when it was loaded with a position), `PhaseCompElm` when it was loaded with its flip-flops and a custom logic chip whose rules have a transition (`+`, `-`) or read an output, unless the file does not say which of its tri-state outputs were off (older files). Other chips compute from the first step, or from the second when their outputs are saved ([SP_ELC_02_06](./elements-logic-combinational.sp.md#SP_ELC_02_06)), so that what they drive can settle.
- `reset()` ends the load guard: the first Reset after a load gives the same run as every later one, and a clock that is high at t = 0 is an edge then. A chip whose clocks rest high (`Counter74193Elm`) arms the guard again (`guardAfterReset`), else every run would begin with a false count.

## 03. Validation Rules  {#SP_ECH_03}

### 03_01. Input Validation  {#SP_ECH_03_01}

- ADC/DAC: `bits >= 2` required; lower values silently rejected.
- DeMultiplexerElm: `selectBitCount` clamped to 1..6; 0 upgraded to 2.
- MultiplexerElm: UI declares 1..8 but setter enforces ≤ 6 — **known
  inconsistency** (Issue #3).
- SevenSegElm: bad tokens fall through to `setDefaults()`.
- SRAMElm: `addressBits`/`dataBits` clamped `[2, 16]`; contents by §01_04.
- `ChipElm.setEditValue`: a number or a checkbox that brings the present value is not handed over. Taking it over would build the pins anew, and OK without a change would clear the state of the chip.
- SevenSegElm diode update: `stepFinished` clamps common-pin current to
  ±1e12 A; marks `simulator.converged = false` on NaN.
- All seven ctors swallow dump parse failures silently.

## 04. State Transitions  {#SP_ECH_04}

### 04_01. Lifecycle  {#SP_ECH_04_01}

    [fresh]   --ctor-->   [configured]
    [configured] --stamp--> [stamped]
    [stamped] --startIteration/execute, doStep--> [stamped']
    [stamped'] --stepFinished--> [stamped] | [SRAM: map updated]
    [any]     --setChipEditValue--> [configured]  (triggers re-analyze)
    [any]     --reset()--> [configured]  (clears the pins; the contents of an SRAM stay)

## 05. Verification Criteria  {#SP_ECH_05}

### 05_01. Functional Expectations  {#SP_ECH_05_01}

| Contract | Scenario | Input | Expected outcome |
|----------|----------|-------|------------------|
| ADCElm | V(In)=2.5, V(V+)=5, bits=8 | analog | code=127 (floor, no round) |
| DACElm | input=0b10101010, bits=8, V(V+)=5 | digital | O ≈ 3.33 V |
| MultiplexerElm | sel=0b10, in[2]=high | digital | Q=high |
| MultiplexerElm | strobe asserted | — | Q forced low |
| Step contract | a diode holds Clk above the threshold when its driver opens (sharpie7#864) | Clk 5 V → 4.6 V | no edge for the flip-flop, counter, custom logic and phase comparator on it; live scenario `chip_sampling` |
| DeMultiplexerElm | sel=3, Q=high | digital | out[3]=high, others low |
| SevenSegDecoderElm | inputs=0b0001 | digital | segment map matches `1` |
| SevenSegDecoderElm | BI asserted | — | all segments low |
| SevenSegElm | common-cathode, seg high | diode=default-led | current > 0, brightness>0 |
| SRAMElm | WE=0, D=0xA5 → WE=1, addr=7 | digital | map.get(7) == 0xA5 |
| SRAMElm | OE deasserted | digital | D-pin high-Z, external drive ok, a free pin is low |
| ROMElm, GangedMultiplexerElm | every address; every combination of the inputs | digital | live scenario `digital_chips` |

### 05_02. Invariant Checks  {#SP_ECH_05_02}

| Invariant | Verification method |
|-----------|-------------------|
| SevenSegElm.VoltageSourceCount == 0 | unit test on getVoltageSourceCount |
| SRAM map sparse | HashMap size ≤ writes performed |
| Mux sel clamp | property test on setChipEditValue(n=1, value=8) |

### 05_03. Integration Scenarios  {#SP_ECH_05_03}

| Scenario | Preconditions | Steps | Expected result |
|----------|--------------|-------|-----------------|
| ADC→DAC round-trip | 8-bit ADC → 8-bit DAC, V+=5 V common | ramp V(In) 0..5 | V(O) tracks V(In) within ±LSB |
| SRAM save/load | fill 10 cells, save file, load | round-trip dump | all 10 cells restored |
| Mux cascade | 2×4-to-1 feeding 2-to-1 | stable selects | output matches expected 8-to-1 logic |

### 05_04. Edge Cases and Boundaries  {#SP_ECH_05_04}

| Case | Input | Expected behavior |
|------|-------|-------------------|
| SRAM negative map value | user types `-5` in textarea | refused, contents unchanged |
| SevenSegElm LED shorted to rail | diode direct short | current clamped ±1e12, non-converged flagged |
| Mux with sbc=7 via UI | setEditValue(7) | silently clamped to 6 |
| SRAM contentsOverride | two SRAMs + one upload | **static leak** — other SRAM picks up text |

## Changelog

| Date | Change |
|------|--------|
| 2026-12-26 | Decoders for 14 and 16 segments, a demultiplexer as a 74139; a list in the dialog of a chip that nobody changed keeps its state (task_20261226_001836_logic-options) |
| 2026-12-26 | §01_07 ROM; §01_03 bank of multiplexers 74157; §01_04 a disabled output of a memory is pulled down to ground, it showed the data through 1e8 Ω |
| 2026-12-25 | §01_04: a reset keeps the contents of an SRAM (task_20261225_154900_run-repeats) |
| 2026-12-24 | SRAM: logic voltage of the chip, contents in JSON, unreadable contents are refused, 16-bit files; OK without a change keeps the state of a chip |
| 2026-12-25 | §02_03 sequence generator, phase comparator and tri-state custom logic under the load guard (task_20261225_120500_unsaved-state) |
| 2026-12-24 | The load guard lasts until the circuit has settled and covers latches, shift registers, monostables and custom logic with state |
| 2026-12-24 | Chips read their inputs and run `execute()` once per time step, not on every Newton iteration; Reset ends the load guard |
| 2026-04-19 | Initial version |
| 2026-12-24 | §01_06 added: room of the pin names, the end point stays at the chip |
