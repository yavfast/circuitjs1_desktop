# Sequential Logic Elements — Specification  {#SP_ELS}

> **Code:** SP_ELS
> **Status:** draft
> **Created:** 2026-04-19
> **Updated:** 2026-12-24
>
> **Concept:** [C_ELS](./elements-logic-sequential.concept.md)
> **Depends on specs:** [SP_ELB](./element-base.sp.md)
> **Used by specs:** io-framework, editor
> **Plan:** [elements-logic-sequential.plan.md](./elements-logic-sequential.plan.md)
> **Backing analysis:** [.dev_flow/onboard/analysis/domain-core__cat-logic-sequential.md](../.dev_flow/onboard/analysis/domain-core__cat-logic-sequential.md)
>
> Catalog and contracts for the 12 sequential-logic elements (+ 2
> misfiled combinational adders).

## 01. Data Structures  {#SP_ELS_01}

### 01_01. Per-element catalog  {#SP_ELS_01_01}

| Element | Extends | Inputs (pins) | Outputs (pins) | Internal state | Dump type | File:lines |
|---|---|---|---|---|---|---|
| LatchElm | ChipElm | bits × I + Ld, optional R, S, 1–2 × /IE and /OE | bits × O | lastClock (level of Ld); per-output pins[i].state | 168 | LatchElm.java:27-129 |
| DFlipFlopElm | ChipElm | D, CLK, optional R/S | Q, /Q | lastClock, justLoaded | 155 | DFlipFlopElm.java:28-202 |
| JKFlipFlopElm | ChipElm | J, CLK, K, optional R | Q, /Q | lastClock, justLoaded | 156 | JKFlipFlopElm.java:28-189 |
| TFlipFlopElm | ChipElm | T, CLK, optional R/S | Q, /Q | lastClock | 193 | TFlipFlopElm.java:28-160 |
| CounterElm | ChipElm | CLK, R, optional U/D | bits × Q (MSB-first) | lastClock; counter value in pins[i].value | 164 | CounterElm.java:29-201 |
| Counter2Elm | ChipElm | CLK, CLR, EnP, EnT, LOAD, bits × I | bits × Q, RCO | lastClock, carry | 421 | Counter2Elm.java:28-190 |
| Counter74177Elm | ChipElm | bits × I, CLK1, optional CLK2, LOAD, CLR | bits × Q | lastClock (CLK1), lastRippleClock; pins[i].value | 444 | Counter74177Elm.java |
| Counter74193Elm | ChipElm | bits × I, U, D, CLR, LD | bits × Q, CO, BO | lastClock (U), lastDown; pins[i].value | 445 | Counter74193Elm.java |
| RingCounterElm | ChipElm | CLK, R, optional CE | bits × Q (one-hot) | lastClock; one-hot in pins[i].value; justLoaded | 163 | RingCounterElm.java:28-177 |
| SeqGenElm | ChipElm | CLK, optional R | Q | int[] data, bitCount, bitPosition, clockstate | 188 | SeqGenElm.java:33-257 |
| PisoShiftElm | ChipElm | LD, CLK, SER (new-bhvr), bits × D | Q | boolean[] data, dataIndex (circular), lastClock, loadState | 186 | PisoShiftElm.java:29-186 |
| SipoShiftElm | ChipElm | D, CLK | bits × Q | lastClock; shift reg in pins[i].value | 189 | SipoShiftElm.java:29-138 |
| MonostableElm | ChipElm | CLK (trigger) | Q, /Q | lastClock (level of the input), triggered, lastRisingEdge (double), delay (double), retriggerable, FLAG_INVERT_TRIGGER=2 | 194 | MonostableElm.java:29-162 |
| TimerElm (555) | ChipElm | DIS, TRIG, THRES, VCC, CTL, RST, optional GND | OUT | out, triggerSuppressed; no lastClock (analog comparator) | 165 | TimerElm.java:28-270 |
| HalfAdderElm | ChipElm | A, B | S, C | none (combinational) | 195 | HalfAdderElm.java:26-78 |
| FullAdderElm | ChipElm | bits × A, bits × B, Cin | bits × S, Cout | none (combinational ripple-carry in single timestep) | 196 | FullAdderElm.java:27-125 |

## 02. Contracts  {#SP_ELS_02}

### 02_01. Canonical rising-edge detection  {#SP_ELS_02_01}

    if (pins[clk].value && !lastClock) {
        // clocked logic
    }
    // async reset check (overrides clocked output)
    lastClock = pins[clk].value;

Polarity variants: JKFlipFlop `FLAG_POSITIVE_EDGE`, Counter `FLAG_NEGATIVE_EDGE`
(XOR-style check).

### 02_02. LatchElm edge vs level  {#SP_ELS_02_02}

- Default: edge-triggered. Copy inputs to outputs only when
  `pins[loadPin].value && !lastClock`.
- `FLAG_NO_EDGE`: transparent latch. Copy as long as Ld is high.
- Options, all off by default; the bits are the ones of Falstad's program:

  | Flag | Pin | Does |
  |---|---|---|
  | 8 | R | all bits 0 while it is high; with flag 128 ("Invert Reset") while it is low |
  | 16 | S | all bits 1 while it is high; it comes before R, and R before a load |
  | 32, 64: 1 or 2 pins of each | /IE | a load happens only when every one is low |
  | | /OE | the outputs are on only when every one is low |

- With /OE pins each bit is a source at an inner node. 1 Ω joins it with its pin while the outputs are on; a pin that is off has 100 MΩ to ground. The bits are kept and can change while the outputs are off, and it is the bits that a file saves, not the voltages of the pins.
- A change of these options keeps the bits.
- Pins in the text line and in subcircuits: I…, O…, Ld, R, S, /IE…, /OE….

### 02_03. Counter variants  {#SP_ELS_02_03}

- CounterElm — synchronous up/down; modulus via dialog (0 = natural
  2^bits roll); async reset pin with configurable polarity
  (`invertreset` flag).
- Counter2Elm — 74161/163-style: `EnP`/`EnT` enables, synchronous
  parallel LOAD, RCO = `carry && pins[ent].value`. CLR claimed
  synchronous but actually evaluated unconditionally (async in practice).
- RingCounterElm — one-hot shifter, default 10 bits; optional CE
  clock-inhibit (bits≥3); auto-recovers when all bits zero.

### 02_04. Shift registers  {#SP_ELS_02_04}

- PisoShift — circular `boolean[] data` + `dataIndex`. LOAD rising-edge
  copies pins[D…] into data, sets `dataIndex=0` (new bhvr) or `-1`
  (legacy "skip first bit"). CLK rotates. Optional SER pin fills vacated
  slot when `FLAG_NEW_BEHAVIOR`.
- SipoShift — shifts pin values directly: `pins[DATA+i+1].value =
  pins[DATA+i].value` from i=bits-2 down; `pins[2].value = pins[0].value`.
  No load/reset pins.

### 02_05. SeqGenElm  {#SP_ELS_02_05}

- Bit-stream packed into `int[] data` (32 bits per int), logical length
  `bitCount`.
- `nextBit()` advances on rising CLK; wraps or stays low (per
  `FLAG_PLAY_ONCE`).
- Optional R pin via `FLAG_HAS_RESET` rewinds `bitPosition`.
- Legacy `FLAG_NEW_VERSION=2` — ctor bit-reverses old 8-bit dumps.
- The text line ends with `bitPosition` and the level of Q (1/0) once a bit
  has been put out; the JSON state has `bitPosition` and `clockstate`. A
  generator loaded with a position waits as the other sequential chips do
  (load guard); one without it starts with the first bit.

### 02_06. MonostableElm  {#SP_ELS_02_06}

- Rising edge on CLK sets `triggered=true`, `lastRisingEdge=simulator().t`.
- Fires until `sim.t > lastRisingEdge + delay`.
- Retriggerable mode: rising edge while triggered restarts timer.
- `delay` in seconds, default 0.01.
- While the pulse lasts, the text line ends with the time since the edge (JSON
  state: `sinceEdge`), and the pulse goes on after a load for the rest of it.
- Still a digital chip (`isDigitalChip()=true` default).

### 02_07. TimerElm (555)  {#SP_ELS_02_07}

- `isDigitalChip()=false`; `nonLinear()=true`.
- `stamp()`: 5 kΩ VCC→CTL + 10 kΩ CTL→GND (divider holds CTL at ⅔ Vcc).
- `startIteration()` comparator logic:
  - If `V(THRES) > V(CTL)`: out=false.
  - If `½(V(CTL)+Vgnd) > V(TRIG)`: out=true.
  - If `V(RST) < 0.7V above ground`: out=false, `triggerSuppressed=true`.
  - Nothing of this in the first step after a text load with a saved state
    ([SP_ELC_02_06](./elements-logic-combinational.sp.md#SP_ELC_02_06)): a
    reset pin still at 0 V would end the pulse.
- `doStep()` stamps output driver: pull-up Vcc→OUT via 1 Ω when high;
  DIS→GND via 10 Ω and OUT→GND via 1 Ω when low.
- `calculateCurrent()` manually computes currents from Ohm's law for
  each resistor segment.
- Optional ground pin (`FLAG_GROUND`).

### 02_08. Counters 74177 and 74192/74193  {#SP_ELS_02_08}

Both have 1 to 30 bits (JSON `bits`), a load and a clear that act on levels, not on clock edges, and the clear comes first.

`Counter74177Elm` (JSON `PresettableCounter`):

- Bit 0 changes when CLK1 falls; the bits above it are a counter of their own that counts when CLK2 falls. With flag 2 ("Single Clock", JSON `single_clock`), and with one bit, there is no CLK2 and bit 0 clocks the others.
- CLR low clears. LOAD low takes the inputs over as long as it lasts, so the chip is also a latch.
- Pins in the text line and in subcircuits: I0…, CLK1, CLK2, LOAD, CLR, Q0….

`Counter74193Elm` (JSON `UpDownCounter`):

- It counts up when U rises and down when D rises; the other clock rests high. When both rise in one step, it counts up.
- CLR high clears, LD low loads.
- CO is low while the number is the last one and U is low, BO while it is 0 and D is low: they are the clocks U and D of the next stage.
- Flag 2 ("Decade Counter (74192)", JSON `decade`): 4 bits, 0 to 9. A number above 9, loaded from the inputs, goes on to 0 when it counts up (in Falstad's program 15 goes on to 6).
- The first level of a clock after a load or a reset is no edge ([SP_ECH_02_03](./elements-chips.sp.md#SP_ECH_02_03)); Falstad's program counts it, so its runs begin with 1. CO and BO keep to their rule meanwhile.
- Pins: Q*n*…Q0, I*n*…I0, U, D, CLR, LD, CO, BO.

## 03. Validation Rules  {#SP_ELS_03}

- LatchElm / CounterElm / PisoShiftElm / RingCounterElm — `setChipEditValue`
  rejects `bits < 2` (`< 3` for ring counter).
- `SeqGenElm` ctor clamps `bitCount ≤ data.length * Integer.SIZE`.
- `SeqGenElm` swallows `NoSuchElementException` on corrupted dumps →
  bitCount=0, constant zero output.
- `MonostableElm` / `TimerElm` do not validate `delay > 0`.
- Every chip here except `TimerElm` and the adders keeps its
  saved state through the load guard ([SP_ECH §02_03](./elements-chips.sp.md#SP_ECH_02_03)):
  neither the zeros of the first step nor a clock, load or reset level that
  arrives late changes it. `reset()` ends the guard.
- `PisoShiftElm` saves its register in the text line and, as the string
  `register` (`"0101"`, the bit at the output first), in the JSON state. With
  the old behavior, between LOAD and the first clock no bit is at the output
  yet: the text line ends with `-1`, the JSON state has `not_clocked`. An
  export does not change the register.
- `Counter2Elm` orders `setupPins(); setPoints(); allocNodes();` to
  keep pin indices fresh.

## 04. State Transitions  {#SP_ELS_04}

### 04_01. D flip-flop  {#SP_ELS_04_01}

| From Q | Rising edge with D | To Q |
|--------|--------------------|------|
| 0 | 0 | 0 |
| 0 | 1 | 1 |
| 1 | 0 | 0 |
| 1 | 1 | 1 |

Async R sets Q=0; async S sets Q=1. Q̄ = !Q maintained.

### 04_02. JK flip-flop  {#SP_ELS_04_02}

| J | K | Q' |
|---|---|----|
| 0 | 0 | Q |
| 0 | 1 | 0 |
| 1 | 0 | 1 |
| 1 | 1 | !Q |

### 04_03. Monostable  {#SP_ELS_04_03}

| State | Event | Next |
|-------|-------|------|
| idle | rising edge (with "Invert Trigger", flag 2, a falling one; a circle at the input) | triggered, start timer |
| triggered (retriggerable) | rising edge | restart timer |
| triggered (non-retriggerable) | rising edge | ignore |
| triggered | `t > lastRisingEdge + delay` | idle |

## 05. Verification Criteria  {#SP_ELS_05}

### 05_01. Functional Expectations  {#SP_ELS_05_01}

| Element | Scenario | Expected |
|---------|----------|----------|
| DFlipFlop | clock pulse with D=1 | Q=1, /Q=0 |
| TFlipFlop | two clock pulses with T=1 | Q returns to start |
| JKFlipFlop | J=K=1, two clocks | Q toggles each edge |
| CounterElm 4-bit | 16 clocks | wraps to 0 |
| Counter2Elm | LOAD high, CLK | loads parallel inputs |
| Counter74177Elm, Counter74193Elm | the recorded runs of Falstad's program: counting, load, clear | the same curves (`falstad_curves`); live scenario `digital_chips` |
| Counter74193Elm | two decades joined by CO and BO, 25 up, 30 down | 25, then 95 |
| RingCounterElm | N clocks (N=bits) | one-hot returns to start |
| PisoShiftElm | LOAD then shift | outputs bits serially |
| SipoShiftElm | shift N bits | parallel outputs hold them |
| SeqGenElm | FLAG_PLAY_ONCE | stops at bitCount |
| MonostableElm | trigger | output high for `delay` seconds |
| TimerElm | classic 555 astable | oscillates per R/C timing |
| HalfAdderElm | A=B=1 | S=0, C=1 |
| FullAdderElm | N-bit add with carry | ripple-propagated sum in one timestep |

## Changelog

| Date | Change |
|------|--------|
| 2026-12-26 | §02_08 counters 74177 and 74192/74193 |
| 2026-12-26 | §02_02 set, reset and enable pins of a latch; a monostable started by a falling edge (task_20261226_001836_logic-options) |
| 2026-12-25 | §02_05, §02_06 position of the sequence generator and the pulse of a monostable in the text line (task_20261225_120500_unsaved-state) |
| 2026-12-24 | Latches, shift registers and monostables take no false edge after a load; the guard lasts until the circuit has settled; the PISO register is in the JSON state |
| 2026-12-24 | Chips read their inputs and run `execute()` once per time step, not on every Newton iteration; Reset ends the load guard |
| 2026-04-19 | Initial version |
