# IO, Probes, Meters, Displays — Specification  {#SP_EIO}

> **Code:** SP_EIO
> **Status:** draft
> **Created:** 2026-04-19
> **Updated:** 2026-12-24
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
| `WattmeterElm` | `CircuitElm` | 4 (I+,I−,V+,V−) | 2 (0 V) | P = Vd × I | 420 |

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
| Optional resistor | ProbeElm (10 MΩ default); LogicOutputElm + FLAG_PULLDOWN (1 MΩ) | `stampResistor` |
| Ideal 0-V VS | AmmeterElm, WattmeterElm (both pairs) | `stampVoltageSource(a,b,vs,0)` |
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

`WaveformMeter` computes them, and the RMS current of `AmmeterElm`:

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

### 02_03. DataRecorder Buffer  {#SP_EIO_02_03}

- Ring buffer `data[dataCount]`; `dataPtr` write index; `dataFull` wrap flag.
- Export pulls from `dataPtr` forward when full, else `0..dataPtr`.
- Header: `# time step = <dt> sec\n` + one double per line.

### 02_04. StopTrigger  {#SP_EIO_02_04}

Processing logic (stepFinished):

    v = getNodeVoltage(0)
    IF not triggered AND comparison(v, triggerVoltage, type):
        triggered = true; triggerTime = simulator.t
    IF triggered AND simulator.t >= triggerTime + delay:
        triggered = false; stopped = true
        circuitDocument.setSimRunning(false)

## 03. Validation Rules  {#SP_EIO_03}

### 03_01. Input Validation  {#SP_EIO_03_01}

- `ProbeElm.getConnection(n1, n2) == (resistance != 0)` — R=0 isolates.
- `AmmeterElm.isWireEquivalent==true` but **not** removable wire.
- `WattmeterElm.hasGroundConnection=false`; canViewInScope=true;
  canFlipX/Y=false.
- `ScopeElm.getPostCount()==0`; `canViewInScope()==false`.
- `LogicInputElm.hasGroundConnection(0)==true`.
- `DecimalDisplayElm.setChipEditValue` clamps `[1,16]` (dialog caps 8 —
  silent widening).
- `DataInputElm`: `sampleLength > 0`, another value is refused.
- `DataInputElm.fileNumCounter` / `dataFileMap` persist across delete —
  `clearCache()` only release path.
- `StopTriggerElm.reset()` clears `triggered` but not `stopped` (benign).

## 04. State Transitions  {#SP_EIO_04}

### 04_01. DataRecorder  {#SP_EIO_04_01}

    [empty] --sample--> [partial] --dataPtr>=dataCount--> [full/wrap]
    [*]     --reset-->  [empty]   (dataPtr=0, dataFull=false)

### 04_02. StopTrigger  {#SP_EIO_04_02}

    [idle] --V crosses threshold--> [armed(triggerTime)]
    [armed(t0)] --t-t0>=delay--> [stopped → idle]

## 05. Verification Criteria  {#SP_EIO_05}

### 05_01. Functional Expectations  {#SP_EIO_05_01}

| Contract | Scenario | Input | Expected |
|---|---|---|---|
| AmmeterElm | 1 A through branch | — | getCurrent()=1.0 |
| ProbeElm | V(a)-V(b)=3.3V, R=10MΩ | — | V reading=3.3, current≈0 |
| VoltageReadings | 500 Hz sine, 5 V, with 1.5 V of the 5th harmonic | — | 500 Hz, RMS 3.69 V |
| VoltageReadings | 5 V constant, then 3 V | — | RMS, average, max 5 V, then 3 V; 0 Hz |
| WattmeterElm | 5 V × 1 A load | — | getPower()=5 W |
| OhmMeterElm | 100 Ω resistor | — | R=100 Ω ±1% |
| StopTriggerElm | V crosses 2.5 V rising | delay=0 | sim stops within 1 timestep |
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
| WattmeterElm V-pair | V+/V− shorted by design | works only when load is inside current loop |
| ScopeElm dump null | embedded Scope.dump() returns null | dump corruption (Issue #12) |

## Changelog

| Date | Change |
|------|--------|
| 2026-04-19 | Initial version |
| 2026-12-24 | Readings of the voltmeter, test point and ammeter by simulated time over whole periods; mode `average` |
| 2026-12-24 | DataInputElm: a file without numbers, sample length; DecimalDisplayElm: wide numbers |
