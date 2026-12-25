# Electromechanical Elements — Specification  {#SP_EEM}

> **Code:** SP_EEM
> **Status:** draft
> **Created:** 2026-04-19
> **Updated:** 2026-12-24
>
> **Concept:** [C_EEM](./elements-electromechanical.concept.md)
> **Depends on specs:** [SP_ELB](./element-base.sp.md), [SP_UTL](./util-locale-log.sp.md), [SP_GEO](./geometry.sp.md), [SP_RND](./rendering-primitives.sp.md), [SP_EPS](./elements-passives.sp.md)
> **Used by specs:** circuit element factory, simulator, cat-switches (cross-ref)
> **Plan:** [elements-electromechanical.plan.md](./elements-electromechanical.plan.md)
>
> **Backing analysis:** [.dev_flow/onboard/analysis/domain-core__cat-electromechanical.md](../.dev_flow/onboard/analysis/domain-core__cat-electromechanical.md)
>
> Catalog of 6 elements: DC motor, 3-phase motor, integrated relay, split
> coil+contact pair, time-delay relay. Shared companion-inductor physics
> and label-based coil→contact coupling.

## 01. Element Catalog  {#SP_EEM_01}

> Implements: [C_EEM_02](./elements-electromechanical.concept.md#C_EEM_02)

### 01_01. Element Table  {#SP_EEM_01_01}

| Element | Extends | Posts | Int.nodes | V-src | Electrical state | Mechanical state | Dump |
|---|---|---|---|---|---|---|---|
| `DCMotorElm` | `CircuitElm` | 2 | 4 | 2 | `ind.current`, L, R | angle, speed, coilCurrent, inertiaCurrent, J, b, K, Kb, gearRatio | 415 |
| `ThreePhaseMotorElm` | `CircuitElm` | 6 | 7 | 2 | coilCurrents[5], xformMatrix[5][5] | angle, speed, filteredSpeed, J, b | 427 |
| `RelayElm` (integrated) | `CircuitElm` | `2 + 3·poleCount` | 1 | 0 | coilCurrent, ind, coilR; per-pole switchCurrent | d_position ∈ [0,1], i_position ∈ {0,1,2}, onState, switchingTime | 178 |
| `RelayCoilElm` | `CircuitElm` | 2 | 1 | 0 | coilCurrent, avgCurrent, ind, coilR | state ∈ {0..3}, switchPosition, lastTransition, type | 425 |
| `RelayContactElm` | `CircuitElm` | 2 | 0 | 0 | switchCurrent via r_on/r_off | i_position via setPosition | 426 |
| `TimeDelayRelayElm` | `ChipElm` | 4 (Vin, gnd, in, out) | 0 | 0 | onResistance/offResistance | poweredState, onState, lastTransition | 414 |

Invariants:
- All relay/motor coils use `Inductor.FLAG_BACK_EULER`.
- `nonLinear()==true` for RelayElm, RelayContactElm, TimeDelayRelayElm
  (state-switched resistor each Newton iter).
- `RelayElm` pole count clamped to `[1, 4]`.
- `RelayElm` flag 16 (`FLAG_PULLDOWN`, JSON `pulldown`, checkbox "Pulldown Resistor"): an open contact has `r_off` to ground and none to its pole; between the contacts the pole keeps `r_off` to both. New relays and older files do not have it; relays of Falstad 4.0+ do.
- `ThreePhaseMotorElm` pole pairs `Zp=2` hardcoded.
- Motor `reset()` clears the coil currents and the speed, NOT the angle (intentional). The state in the text line: [SP_ELC_02_06](./elements-logic-combinational.sp.md#SP_ELC_02_06).

### 01_02. Physics Quick Reference  {#SP_EEM_01_02}

| Quantity | DC motor | 3-phase motor |
|---|---|---|
| Back-EMF | `Kb·ω` (VS) | `vs1,vs2 = f(ω, Lm, Lr, i)` (VS) |
| Torque | `K·i_armature` (VS → indInertia) | `Zp·√3/2·Lm·(...)` integrated in code |
| Inertia `J` | Companion L indInertia | Manual Euler `ω += Δt(τ-bω)/J` |
| Friction `b` | Stamped R to ground | Subtracted in Euler |
| Angle | `θ += ω·Δt` startIteration | `θ += ω·Δt` startIteration |
| Flip allowed | Yes | `canFlipX/Y == false` |

### 01_03. Relay Coil FSM  {#SP_EEM_01_03}

`RelayCoilElm.state ∈ {0=wait-on, 1=turning-on, 2=on, 3=turning-off}`.

- `avgCurrent = exp(-Δt·1000)·prev + (1-exp)·|coilCurrent|` (≈1 kHz RC).
- Transitions: see Concept §3.1.
- 6 type modes: NORMAL (symmetric), ON_DELAY, OFF_DELAY, LATCHING, and the two coils of one
  latching relay, LATCHING_SET and LATCHING_RESET ([SP_EEM_02_06](#SP_EEM_02_06)).

### 01_04. Timing Comparison  {#SP_EEM_01_04}

| Property | TimeDelayRelayElm | RelayCoilElm (ON/OFF_DELAY) |
|---|---|---|
| Coil model | 10 kΩ sense R (no inductance) | Full L/R coil with Inductor |
| Delay trigger | V threshold 2.5 V | Current threshold (onCurrent/offCurrent, 20/15 mA) |
| Smoothing | None | 1 kHz exp avg |
| Output | Single 2-terminal R | Arbitrary N contacts by label |
| Base class | `ChipElm` | `CircuitElm` |

## 02. Contracts  {#SP_EEM_02}

### 02_01. Label Broadcast (RelayCoilElm → RelayContactElm)  {#SP_EEM_02_01}

    FUNCTION setSwitchPositions(self):
        FOR each elm in elmList:
            IF elm instanceof RelayContactElm AND elm.label == self.label:
                elm.setPosition(1 - self.switchPosition, self.type)

Invoked: (a) in `stamp()` for initial sync; (b) in `startIteration`
whenever `oldSwitchPosition != switchPosition`.

NC/NO inversion happens **at the contact** (`1 - i_position` if
`FLAG_NORMALLY_CLOSED`). The same label may drive a mix of NO and NC
contacts.

### 02_02. DC Motor doStep  {#SP_EEM_02_02}

    updateVoltageSource(node4→gnd, voltSources[1], coilCurrent * K)   # torque
    updateVoltageSource(node3→node1, voltSources[0], inertiaCurrent * Kb)  # back-EMF
    ind.doStep(V_armature); indInertia.doStep(V_inertia)

### 02_03. 3-phase Motor stamp (once per analysis)  {#SP_EEM_02_03}

    build 5x5 xformMatrix; CircuitMath.invertMatrix(xformMatrix, 5)
    multiply by ts = Δt
    stampConductance for each diagonal
    stampVCCurrentSource for each off-diagonal
    stampResistor Rs on 3 stator + 1.5·Rr on 2 rotor bars
    stampVoltageSource for vs1, vs2 (rotor EMF placeholders)

The coil currents stay: `stamp()` also runs when the circuit or the time step changes. Only `reset()` clears them.

### 02_04. TimeDelayRelay stepFinished  {#SP_EEM_02_04}

    new_powered = (V_Vin - V_gnd) > 2.5
    IF new_powered != poweredState:
        lastTransition = t; poweredState = new_powered
    IF t > lastTransition + (poweredState ? onDelay : offDelay):
        onState = poweredState

### 02_06. A latching relay with two coils  {#SP_EEM_02_06}

The set coil (type 4, JSON `latching_set`, letter S) and the reset coil (type 5, `latching_reset`, letter R) with one label are the coils of one relay.

- **Movement.** A coil acts once, when it has pulled in (`onCurrent` for `switchingTime`): the set coil brings the contacts into the switched position, the reset coil back to the position of rest. Losing the current moves nothing. While both have current, the one that pulled in last counts.
- **One position.** `switchPosition` is the same in every coil of the pair. It changes at the end of a step (`stepFinished`), not in `startIteration`: a coil could not put the other one back after a failed step. In the search for the operating point it changes the same way, at once.
- **Coils that do not agree** (a file of Falstad's program, where each coil keeps its own last act; a coil added, renamed or changed in type) are put right at the next analysis: the first contact with the label tells the position, without a contact it is the position of rest.
- **Reset:** back to the position the circuit was opened with, as every split relay; `RelayContactElm` keeps its own opened position too, which decides when the coils do not agree. What moves a contact sets it again when it is stamped: the coils, and `MotorProtectionSwitchElm`, which a reset closes. Both find their contacts among the elements of their own subcircuit (`setParentList`).
- **Text:** field `type` of the coil, 0 to 5; any other number is a plain coil.

## 03. Validation Rules  {#SP_EEM_03}

### 03_01. Input Validation  {#SP_EEM_03_01}

- `DCMotorElm.setEditValue`: every parameter `> 0` (inductance, J, b, K,
  Kb, resistance); `inductance`/`J` change re-creates companion Inductor
  with current continuity.
- `ThreePhaseMotorElm.setEditValue`: coupling coefficient clamped `(0,1)`.
- `RelayElm`: `poleCount >= 1`, no upper limit in the dialog and the text format; JSON import clamps to
  `[1, 64]`. `reset()` puts
  `onState` back to the one the circuit was opened with (`openedOn`: the text
  constructor, the JSON state; false for a new relay), so that a run from a
  reset repeats ([SP_SIM_02_05](./simulator-engine.sp.md#SP_SIM_02_05)) and a relay
  flip-flop is not left with neither relay on. `RelayCoilElm.reset` does the same
  with `state` and `switchPosition`; its contacts take their position from it when
  it is stamped.
- `RelayElm` "Use New Model" migration button sets `switchingTime =
  5e-3` when `switchingTime == 0`.
- `TimeDelayRelayElm.setChipEditValue`: `onResistance > 0`,
  `offResistance > 0`; `onDelay`/`offDelay` NOT guarded → negative
  values fire immediately.
- Label de-duplication: **none** — two coils sharing label compete.
- `RelayContactElm.applyJsonProperties`: accepts Boolean only for
  `normally_closed`/`iec_symbol`; RelayElm uses tolerant `getJsonBoolean`.

## 04. State Transitions  {#SP_EEM_04}

### 04_01. DC Motor per-step lifecycle  {#SP_EEM_04_01}

    [stamped] → startIteration → angle += ω·Δt →
        doStep (torque VS, back-EMF VS, ind.doStep) → solve →
        calculateCurrent (coilCurrent, inertiaCurrent, speed) →
        stepFinished

### 04_02. RelayCoil FSM  {#SP_EEM_04_02}

See C_EEM_03_01; LATCHING toggles `switchPosition ^= 1` on state 1→2.

### 04_03. TimeDelayRelay  {#SP_EEM_04_03}

    [off] --V>2.5 → mark edge, start onDelay--> [armed] --delay elapsed--> [on]
    [on]  --V≤2.5 → mark edge, start offDelay--> [armed'] --elapsed--> [off]

## 05. Verification Criteria  {#SP_EEM_05}

### 05_01. Functional Expectations  {#SP_EEM_05_01}

| Contract | Scenario | Input | Expected |
|---|---|---|---|
| DCMotorElm | V=12 V step, no load | — | speed ramps to steady-state ≈ V/Kb |
| DCMotorElm | steady-state with load | torque load = T | speed = (V - R·T/K)/Kb |
| ThreePhaseMotorElm | 3-phase AC on stator | balanced | rotor spins, τ>0 |
| RelayElm | I > onCurrent for > switchingTime | — | contacts flip; switchCurrent updates |
| RelayCoilElm LATCHING | two ON pulses | — | toggles position on each pulse |
| RelayCoilElm LATCHING_SET, LATCHING_RESET | a pulse at each in turn | — | on after the first, off after the second; live scenario `latching_pair` |
| RelayContactElm | setPosition(1, NORMAL) | — | stamps r_on between common and NO |
| TimeDelayRelayElm | V_Vin crosses 2.5 V, onDelay=1s | — | onState flips after 1 s |

### 05_02. Invariant Checks  {#SP_EEM_05_02}

| Invariant | Verification |
|---|---|
| Coil broadcast idempotent | repeat setSwitchPositions → same contact states |
| 3-phase inv. matrix stable | couplingCoef ∈ (0,1) property test |
| A relay keeps all its poles through JSON | live scenario `saved_pins` |
| The pull-down of a relay is read from XML and written to text and JSON | live scenario `xml_import` |

### 05_03. Integration Scenarios  {#SP_EEM_05_03}

| Scenario | Preconditions | Steps | Expected |
|---|---|---|---|
| Coil → 3 contacts | 1 coil + 3 contacts same label | energize | all 3 contacts actuate |
| MotorProtection → RelayContacts | MPS + N contacts | heat to i2t | MPS blows; contacts update |
| DC motor sim reset | running motor | reset | currents and speed zero, angle preserved |

### 05_04. Edge Cases and Boundaries  {#SP_EEM_05_04}

| Case | Input | Expected |
|---|---|---|
| Two coils same label | — | last-write-wins per iteration (no warning); a set and a reset coil are one relay (§02_06) |
| TimeDelayRelay negative onDelay | — | fires immediately (no guard) |
| RelayElm switchingTime=0 | — | falls back to old model formula |
| RelayCoilElm.setParentList | base takes ArrayList | overrides it since 2026-10-05 (the Vector overload was never called: `stamp()` threw, `latchingrelay.txt`) |

## Changelog

| Date | Change |
|------|--------|
| 2026-04-19 | Initial version |
| 2026-10-05 | RelayCoilElm `setParentList` overrides the base again (SP_AGA §06_01 item 31). |
| 2026-12-24 | §03_01: JSON import keeps up to 64 poles of a relay; it cut them to four. |
| 2026-12-24 | §01_01: pull-down of the open contacts of a relay (flag 16), as Falstad 4.0+ has it. |
| 2026-12-24 | §02_03: a new stamp of the three-phase motor keeps its coil currents |
| 2026-12-26 | §02_06: set coil and reset coil of a latching relay; the text beside the mouse tells the position of the contacts, it said "off" always; that of a contact tells the state of the relay, as the coil does. |
