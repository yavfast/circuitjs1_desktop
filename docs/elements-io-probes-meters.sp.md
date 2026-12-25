# IO, Probes, Meters, Displays — Specification  {#SP_EIO}

> **Code:** SP_EIO
> **Status:** draft
> **Created:** 2026-04-19
> **Updated:** 2026-12-25
>
> **Concept:** [C_EIO](./elements-io-probes-meters.concept.md)
> **Depends on specs:** [SP_ELB](./element-base.sp.md), [SP_UTL](./util-locale-log.sp.md), [SP_GEO](./geometry.sp.md), [SP_RND](./rendering-primitives.sp.md)
> **Used by specs:** circuit simulator, scope manager, editor, IO framework
> **Plan:** [elements-io-probes-meters.plan.md](./elements-io-probes-meters.plan.md)
>
> **Backing analysis:** [.dev_flow/onboard/analysis/domain-core__cat-io-probes-meters.md](../.dev_flow/onboard/analysis/domain-core__cat-io-probes-meters.md)
>
> Dense catalog of 13 elements across probes, series meters, IO drivers,
> and displays. Three MNA stamping patterns, one current-source meter,
> JSNI file bridges, ring-buffer recorder, stop-trigger semantics.

## 01. Element Catalog  {#SP_EIO_01}

> Implements: [C_EIO_02](./elements-io-probes-meters.concept.md#C_EIO_02)

### 01_01. Element Table  {#SP_EIO_01_01}

| Element | Extends | Posts | V-sources | Role | Dump |
|---|---|---|---|---|---|
| `LogicInputElm` | `SwitchElm` | 1 | 1 | Drives hi/lo (or 3-level/numeric) via voltage source | `'L'` 76 |
| `LogicOutputElm` | `CircuitElm` | 1 | 0 | Reads V0; displays L/H; optional 1 MΩ pulldown | `'M'` 77 |
| `DataInputElm` | `RailElm` | 1 | 1 (inherited) | File playback as voltage rail | 424 |
| `OutputElm` | `CircuitElm` | 1 | 0 | Voltage label; plot X/Y marker | `'O'` 79 |
| `DecimalDisplayElm` | `ChipElm` | `bitCount` (1-16) | 0 | Bit-pack → decimal | 419 |
| `ScopeElm` | `CircuitElm` | **0** | 0 | Embeds `Scope` manager | 403 |
| `ProbeElm` | `CircuitElm` | 2 | 0 | Voltmeter + wave stats; optional series R | `'p'` 112 |
| `TestPointElm` | `CircuitElm` | 1 | 0 | Single-ended ProbeElm + text label | 368 |
| `DataRecorderElm` | `CircuitElm` | 1 | 0 | Ring buffer → Blob URL | 210 |
| `StopTriggerElm` | `CircuitElm` | 1 | 0 | Halts sim on threshold cross + delay | 408 |
| `AmmeterElm` | `CircuitElm` | 2 | 1 (0 V) | Series current meter | 370 |
| `OhmMeterElm` | `CurrentElm` | 2 | 0 (inherited) | Injects probe current → R=V/I | 216 |
| `PowerMeterElm` | `WattmeterElm` | 4 (V−,V+,I+,I−) | 1 (0 V) | Wattmeter: current path and voltage input | 437 |
| `WattmeterElm` | `CircuitElm` | 4 (two lines) | 2 (0 V) | Wattmeter in both lines | 420 |

Invariants:
- Probes/displays have zero voltage sources (except meters).
- Ammeter/Wattmeter survive `isRemovableWire` — current row is
  load-bearing.
- `ScopeElm.canViewInScope()==false` (no nesting).
- `WattmeterElm.hasGroundConnection=false`.

### 01_02. Stamping Patterns  {#SP_EIO_01_02}

| Pattern | Elements | Stamp |
|---|---|---|
| No stamp | OutputElm, TestPointElm, DataRecorderElm, StopTriggerElm, LogicOutputElm (default) | — |
| Resistor | PowerMeterElm (voltage input, 10 MΩ); ProbeElm (10 MΩ default); LogicOutputElm + FLAG_PULLDOWN (1 MΩ) | `stampResistor` |
| Ideal 0-V VS | AmmeterElm, WattmeterElm (both lines), PowerMeterElm (current path) | `stampVoltageSource(a,b,vs,0)` |
| Current source | OhmMeterElm (via CurrentElm) | `stampCurrentSource` |
| Voltage source | LogicInputElm, DataInputElm (via RailElm) | `stampVoltageSource`; `updateVoltageSource` per step |
| Chip protocol | DecimalDisplayElm | inherits ChipElm |
| Graphic embed | ScopeElm | no stamp; embeds Scope.dump() |

## 02. Contracts  {#SP_EIO_02}

### 02_01. Probe Statistics  {#SP_EIO_02_01}

`ProbeElm` and `TestPointElm` share `VoltageReadings`: the modes, their names,
texts and values. The number of a mode is saved in the text format, so a new
one goes to the end; an unknown number reads the voltage.

| Number | JSON `mode` | Reading |
|---|---|---|
| 0 | `voltage` | present voltage |
| 1, 10 | `rms`, `average` | means of the last period |
| 2, 3, 4 | `max`, `min`, `p2p` | extremes of the last period and their difference |
| 5 | `binary` | 0 below 2.5 V, else 1 |
| 6, 7 | `frequency`, `period` | of the last period, Hz and s |
| 8, 9 | `pulse_width`, `duty_cycle` | time above the midpoint, s and part of the period |

`WaveformMeter` computes them, the RMS current of `AmmeterElm` and the average power of the wattmeters:

- **Time** is the simulated one (`CircuitSimulator.t`), taken once per finished
  step. The means are weighted by the length of the steps.
- **A period** runs from one rising crossing of the midpoint to the next. The
  midpoint lies between the extremes of the period before; a crossing must
  clear it by 10 % of the peak-to-peak value, so ringing, further local peaks
  and ripple below that start no period.
- **Ripple on a slower signal** is found first. A second finder takes the
  range of a long time instead of that of the period before. Its signal is
  measured once it has found two periods in a row that differ by at most 25 %
  and are over 1.5 times those of the ripple: after about three slow periods
  from the start. After a long constant or a larger signal this can take as
  long as that lasted, at worst three times. The ripple is back when the slow
  signal has no crossing for three of its periods, or its periods differ.
  A slow change that does not repeat (a supply that starts, a step of the load)
  leaves the readings to the ripple. Ripple over about a tenth of the
  peak-to-peak value of the slow signal may stay the signal measured.
- **Without a period** — a constant, less than one period so far, or no
  crossing for three periods — the extremes and means are those of the recent
  samples (at least 16 steps, longer while the signal changes), and frequency, period, pulse width and duty cycle are 0. A
  peak-to-peak value under 1 nV (1 fA) or 1e-7 of the value is rounding of the
  solver, no signal.
- **Reset** clears all readings.

Mode `voltage` and `binary` read the present voltage, also of a circuit restored
while paused. The info box shows it and, in another mode, its reading.

### 02_02. Series Ammeter  {#SP_EIO_02_02}

Processing logic:

    stamp():
        stampVoltageSource(node0, node1, voltSource, 0)
    calculateCurrent():
        current = voltSources[voltSource]   # row current from MNA solve

**Label.** `ProbeElm` and `AmmeterElm` have an optional `label`: drawn before the reading (alone when the voltmeter shows no value) and read by the expressions of controlled sources as `v(label)` and `i(label)` ([SP_ESRC_02_07](./elements-sources.sp.md#SP_ESRC_02_07)). It is the last, escaped field of the text line and the JSON key `label`, both written only when it is not empty.

### 02_03. DataRecorder Buffer  {#SP_EIO_02_03}

- Ring buffer `data[dataCount]`; `dataPtr` write index; `dataFull` wrap flag.
- Export pulls from `dataPtr` forward when full, else `0..dataPtr`.
- Header: `# time step = <dt> sec\n` + one double per line.

### 02_04. StopTrigger  {#SP_EIO_02_04}

Stops the simulation at a **crossing** of `triggerVoltage`, never because the voltage is beyond the level already
(`>=` or `<=` by `type`). A crossing needs a finished step with the voltage on the near side before it; the watch for
one begins at the load, at Reset, after each counted crossing, and when the level, the type, the duration or the
count is changed to another value.

Processing logic (stepFinished), `beyond = comparison(getNodeVoltage(0), triggerVoltage, type)`:

    IF not beyond:            armed = true; crossed = false
    ELSE IF armed:
        IF not crossed:       crossed = true; crossingTime = simulator.t
        IF simulator.t - crossingTime >= requiredDuration:
            armed = crossed = false; crossings++
            IF not triggered AND crossings >= requiredCount:
                triggered = true; triggerTime = simulator.t
    IF triggered AND simulator.t >= triggerTime + delay:
        triggered = false; crossings = 0; stopped = true
        circuitDocument.stopTriggerFired(this)        # clears the running flag, ends an agent run

- `requiredDuration` (s, default 0): a time beyond the level that is shorter is no crossing.
- `requiredCount` (default 1): the crossing with this number stops; the count starts again after the stop.
- Run after a stop goes on to the next crossing.
- What the watch has seen is not saved: a loaded circuit and an undone edit start a new watch.
- Text line: `… triggerVoltage type delay [requiredDuration requiredCount]`; the last two only when one differs from
  its default (older versions ignore them). JSON: `required_duration`, `required_count`.
- The info box shows `waiting for the next crossing` while the voltage is beyond the level and was not on the near side
  yet, and `(crossings/requiredCount)` for a count over 1.

Known limit: a gate whose stored output is not the settled one gets its level a step late: after a JSON import or in a
newly built circuit the output starts low. That is a crossing, and a trigger on it stops there once.

### 02_05. Wattmeters  {#SP_EIO_02_05}

| | `PowerMeterElm` (JSON `PowerMeter`) | `WattmeterElm` (JSON `Wattmeter`) |
|---|---|---|
| Menu | Add Wattmeter | Add Wattmeter in Both Lines |
| Terminals | I+, I−: a wire for the current; V+ beside I+, V− beside I−: 10 MΩ | two lines, both pass through |
| Voltage | V+ − V− | first line − second line |
| Current | from I+ to I− | of the first line |

Both show the power `P` they measure, not one they take: positive when it flows to the load. The mode is the
present power (0, JSON `instantaneous`) or the average of the last whole period (1, `average`), taken from the
power at each step by `WaveformMeter` (§02_01); the info box shows both. A `PowerMeterElm` that is placed or comes
from JSON without `mode` shows the average, a line of text without the field the present power.

- **Fields.** `width`, the distance of the second pair of terminals: down from a horizontal element, to the right
  of a vertical one, for both directions of the first pair; negative on the other side. A mirroring changes the sign
  when the element lies along the mirror.
- **Text.** `437` and `420`: `width`, then the mode when it is not 0.
- **Labels.** `PowerMeterElm` writes the names of the terminals in the box when it is at least 32 wide and long enough for
  them (80 with the large grid, 56 with the small one);
  dragging makes it at least 32 wide.
- A closed loop of wires beside a current path is no error: the path has 1 mΩ then ([SP_ELB_02_07](./element-base.sp.md#SP_ELB_02_07)).
- Falstad's `WattmeterTrue` is a `PowerMeterElm`, its `meter` the mode ([SP_IOF_01_08](./io-framework.sp.md#SP_IOF_01_08)).

## 03. Validation Rules  {#SP_EIO_03}

### 03_01. Input Validation  {#SP_EIO_03_01}

- `ProbeElm.getConnection(n1, n2) == (resistance != 0)` — R=0 isolates.
- `AmmeterElm.isWireEquivalent==true` but **not** removable wire.
- `WattmeterElm.hasGroundConnection=false`; canViewInScope=true.
- `ScopeElm.getPostCount()==0`; `canViewInScope()==false`.
- `LogicInputElm.hasGroundConnection(0)==true`.
- `DecimalDisplayElm.setChipEditValue` clamps `[1,16]` (dialog caps 8 —
  silent widening).
- `DataInputElm`: `sampleLength > 0`, another value is refused.
- `DataInputElm.fileNumCounter` / `dataFileMap` persist across delete —
  `clearCache()` only release path.
- `StopTriggerElm`: a negative required duration and a required count below 1 are refused, the old value stays.

## 04. State Transitions  {#SP_EIO_04}

### 04_01. DataRecorder  {#SP_EIO_04_01}

    [empty] --sample--> [partial] --dataPtr>=dataCount--> [full/wrap]
    [*]     --reset-->  [empty]   (dataPtr=0, dataFull=false)

### 04_02. StopTrigger  {#SP_EIO_04_02}

    [new watch]     --V on the near side--> [armed]
    [armed]         --V beyond the level for requiredDuration--> crossings++ → [new watch]
    crossings == requiredCount → [triggered(t0)] --t-t0>=delay--> [stopped], crossings = 0
    [*] --Reset, another condition--> [new watch], crossings = 0

## 05. Verification Criteria  {#SP_EIO_05}

### 05_01. Functional Expectations  {#SP_EIO_05_01}

| Contract | Scenario | Input | Expected |
|---|---|---|---|
| AmmeterElm | 1 A through branch | — | getCurrent()=1.0 |
| ProbeElm | V(a)-V(b)=3.3V, R=10MΩ | — | V reading=3.3, current≈0 |
| VoltageReadings | 500 Hz sine, 5 V, with 1.5 V of the 5th harmonic | — | 500 Hz, RMS 3.69 V |
| VoltageReadings | 5 V constant, then 3 V | — | RMS, average, max 5 V, then 3 V; 0 Hz |
| WattmeterElm, PowerMeterElm | 10 V, 100 Ω | — | 1 W; −1 W with the current path turned |
| PowerMeterElm | sine of 10 V, 100 Ω, then with a coil of 100 Ω reactance | average | 0.5 W, 0.25 W |
| OhmMeterElm | 100 Ω resistor | — | R=100 Ω ±1% |
| StopTriggerElm | V crosses 2.5 V rising | delay=0 | sim stops within 1 timestep; Run goes on to the next crossing |
| StopTriggerElm | V is 5 V from the start | level 1 V, `>=` | does not stop, after a load and Reset too |
| StopTriggerElm | 1 kHz square wave, required duration 0.3 ms | duty 0.2, then 0.5 | stops only with duty 0.5 |
| DataRecorderElm | 1000 samples, capacity 512 | — | dataFull=true, oldest overwritten |
| DataInputElm | 3-sample file, FLAG_REPEAT | t>file duration | wraps to sample 0 |
| DecimalDisplayElm | input 0b1010, bitCount=4 | — | renders "10" |

### 05_02. Invariant Checks  {#SP_EIO_05_02}

| Invariant | Verification |
|---|---|
| Ammeter isRemovableWire==false | assertion |
| ScopeElm postCount==0 | assertion |
| Probe R=0 → isolated | property test |

### 05_03. Integration Scenarios  {#SP_EIO_05_03}

| Scenario | Preconditions | Steps | Expected |
|---|---|---|---|
| X-Y plot | Output at plotX + Output at plotY | draw | markers labeled X/Y |
| ScopeElm save/load | Scope configured, dump, reload | — | waveform restored |
| StopTrigger after delay | threshold crossed t=1s, delay=0.5s | run | stops at t≈1.5s |

### 05_04. Edge Cases and Boundaries  {#SP_EIO_05_04}

| Case | Input | Expected |
|---|---|---|
| DataInputElm EOF | past last sample, no REPEAT | output stays at the last sample |
| DataInputElm file | a line is no number, or the file has none | a message; the numbers that can be read are played, 0 V without any |
| DecimalDisplayElm, many bits | 16 bits, 65535 | the number is moved and made smaller to stay in the chip beside the pin labels |
| DataRecorder reset mid-full | — | dataPtr=0, buffer NOT zeroed (stale past dataPtr) |
| ScopeElm dump null | embedded Scope.dump() returns null | dump corruption (Issue #12) |

## Changelog

| Date | Change |
|------|--------|
| 2026-04-19 | Initial version |
| 2026-12-24 | Readings of the voltmeter, test point and ammeter by simulated time over whole periods; mode `average` |
| 2026-12-24 | DataInputElm: a file without numbers, sample length; DecimalDisplayElm: wide numbers |
| 2026-12-24 | §02_04, §04_02: the stop trigger stops at a crossing, not at a level that holds; required duration and count |
| 2026-12-25 | §02_05: a wattmeter with a voltage input; average power; both wattmeters can be mirrored and turned |
| 2026-12-25 | §02_02: label of the voltmeter and the ammeter (task_20261225_084800_two-terminal-sources) |
