# Simulator Engine — Specification  {#SP_SIM}

> **Code:** SP_SIM
> **Status:** active
> **Created:** 2026-04-19
> **Updated:** 2026-12-25
>
> **Concept:** [C_SIM](./simulator-engine.concept.md)
> **Depends on specs:** [SP_ELB](./element-base.sp.md), [SP_UTL](./util-locale-log.sp.md), [SP_MDS](./math-dsp.sp.md), [SP_SHM](./shared-models.sp.md)
> **Used by specs:** [SP_SLV](./linear-solver.sp.md), [SP_EBL](./behaviour-language.sp.md)
> **Plan:** [simulator-engine.plan.md](./simulator-engine.plan.md)
>
> Backing analysis: `.dev_flow/onboard/analysis/layer3__simulator-core.md`.
> Defines the MNA solver engine contracts, Newton-loop invariants,
> stamping API, adaptive-dt and panic-recovery semantics.

## 01. Data Structures  {#SP_SIM_01}

> Implements: [C_SIM_02](./simulator-engine.concept.md#C_SIM_02)

### 01_01. CircuitSimulator state  {#SP_SIM_01_01}

Time fields:
| Field | Type | Default | Description |
|-------|------|---------|-------------|
| t | double | 0 | simulation time (s) |
| timeStep | double | maxTimeStep | current step (may shrink) |
| maxTimeStep | double | setup | ceiling |
| minTimeStep | double | setup | floor; halving refuses below this |
| timeStepAccum | double | 0 | fraction accrued toward `timeStepCount++` |
| timeStepCount | int | 0 | user-visible step count (scope sampling) |
| adjustTimeStep | bool | true | master switch for adaptive halving |
| minFrameRate | int | 20 | → `frameTimeLimit = 50 ms` |

Topology:
| Field | Type | Description |
|-------|------|-------------|
| elmList | ArrayList<CircuitElm> | authoritative list |
| elmArr / scopeElmArr | CircuitElm[] | packed snapshots rebuilt post-stamp |
| nodeList | ArrayList<CircuitNode> | node 0 = ground |
| nodeMap | HashMap<Point,NodeMapEntry> | cleared after stamping |
| wireInfoList | ArrayList<WireInfo> | wires excluded from matrix |
| voltageSources | CircuitElm[] | packed per-VS slots |

Matrix:
| Field | Type | Description |
|-------|------|-------------|
| linearSystem | solver.LinearSystem | the MNA system ([SP_SLV](./linear-solver.sp.md)): store, RowInfo per unknown, reduced system and snapshot, dense or sparse path; replaces the former `circuitMatrix`/`origMatrix`/`circuitRightSide`/`origRightSide`/`circuitRowInfo`/`circuitPermute`/`circuitMatrixSize`/`circuitNeedsMap` |
| nodeVoltages / lastNodeVoltages | double[] | current / fallback |
| circuitNonLinear | bool | any element nonlinear |

Convergence:
| Field | Type | Default | Description |
|-------|------|---------|-------------|
| converged | bool | true | reset at Newton-iter start; elements write false |
| subIterations | int | 0 | current Newton iter (elements read) |
| nonConvergenceRecoveryEnabled | bool | true | educational-mode toggle |
| nonConvergencePanicLevel | int (0-3) | 0 | escalator |
| nonConvergenceStreak | int | 0 | consecutive failed frames |
| nonConvergenceCooldown | int | 0 | consecutive calm frames (decays panic at 30) |
| nonConvergenceExtraGmin | double | 0 | extra gmin at junctions |
| nonConvergenceNodeShuntR | double | ∞ | node-to-GND shunt |
| singularStabilizersActive | bool | false | persistent gmin + VS diag padding |

Stop state: `stopMessage: String`, `stopElm: CircuitElm`,
`warningMessage`, `warningElm`.

Invariants:
- `nodeList.get(0)` is always ground.
- The reduced system has `m ≤ n` unknowns; "a circuit is stamped" means `linearSystem.hasSystem()`.
- After `resetSolverState()` the solver holds no system (`linearSystem.drop()`) and `needsStamp=true`.
- `sanitizeStampValue` clamps to `±1e12`, maps NaN→0, sets `converged=false` on out-of-range.

### 01_02. Diode state  {#SP_SIM_01_02}

| Field | Type | Description |
|-------|------|-------------|
| simulator | CircuitSimulator | back-ref (mutable via setter) |
| n0, n1 | int | node indices from `stamp(n0,n1)` |
| leakage | double | Shockley Is |
| zvoltage | double | Zener breakdown |
| vscale, vdcoef | double | forward coef = 1/vscale |
| vt, vzcoef | double | 0.025865 V, 1/vt |
| vcrit, vzcrit | double | Newton-limit thresholds |
| zoffset | double | reverse-region shift |
| lastvoltdiff | double | last linearization point |

### 01_03. SimulationContextAware  {#SP_SIM_01_03}

Single method `setSimulationContext(CircuitDocument)`. Implementers:
`DiodeModel`, `TransistorModel`, `CustomLogicModel`, `EditDialog`.

## 02. Contracts  {#SP_SIM_02}

### 02_01. analyzeCircuit  {#SP_SIM_02_01}

Purpose: rebuild netlist topology and flag for re-stamp.

Processing:
    FUNCTION analyzeCircuit():
        clearStopState(); clearWarnState()
        nonConvergencePanicLevel = 0; streak = 0; cooldown = 0
        singularStabilizersActive = false
        makePostDrawList()
        needsStamp = true

### 02_02. preStampAndStampCircuit  {#SP_SIM_02_02}

Purpose: build matrix skeleton + populate linear stamps + LU-factor.

Processing:
    IF the node allocation of this analysis was made by analyseNodes() and not used yet: skip it
    ELSE retry up to 10 times: preStampCircuit(false)
    stampCircuit()

`analyseNodes()` (2026-10-05, PL_AGA backlog "importCircuit scales") runs the same
retried `preStampCircuit(false)` without `stampCircuit`, marks the allocation for the
next `preStampAndStampCircuit`, and calls every element's `applyStampedValues()` (the
fields a stamp shows in the drawing: current source current, potentiometer
resistances). `CircuitDocument.ensureNodesAnalysed()` uses it for the agent's
connectivity, records and mutations; the stamp (the MNA system and, for a linear
circuit, its factorization) is left to the next run, reading or frame. `findUnconnectedNodes` is one
breadth-first pass over the element connection graph (seeds in ascending node order,
same groups as the former fixpoint passes).

`preStampCircuit` order: wire closure → ground pick → makeNodeList →
calcWireInfo → nonlinear detect / VS slot alloc → findUnconnectedNodes
→ validateCircuit → callAnalyzeHook.

`stampCircuit` order: `linearSystem.beginStamp(n, analysisCount)` →
connectUnconnectedNodes (1e8 Ω to GND) → stampSingularMatrixStabilizers if
enabled → stampNonConvergenceStabilizers if panic>0 → ce.stamp() loop
(try/catch → stop) → reduce ([SP_SLV_02_04]) → selectPath with the
document's mode ([SP_SLV_02_05]) → if linear: factor once.

Errors:
| Code | Condition | Guidance |
|------|-----------|----------|
| WIRE_LOOP | ring of wires | one wire of it gets no current; event only, no message ([SP_NET_02_03](./netlist-graph.sp.md#SP_NET_02_03)) |
| WIRING_FAULT | source loop, or an output on ground or on another source ([SP_NET_02_04](./netlist-graph.sp.md#SP_NET_02_04)) | warn with the element (recovery) or stop |
| MATRIX_ERROR | reduction pivot-not-found ([SP_SLV_02_04]) | stop or enable stabilizers |
| SINGULAR | factor returns a SingularityReport ([SP_SLV_01_09]; dense or sparse path) | enable stabilizers → restamp; escalate panic 3 on persistent fail |

### 02_03. runCircuit(didAnalyze)  {#SP_SIM_02_03}

Purpose: advance simulation by one frame (multiple timesteps within
50 ms budget, gated by `stepRate`).

Processing (abbreviated):
    stepRate = 160 * cirSim.getIterCount()
    if 1000 >= stepRate * (now - lastIterTime) and not didAnalyze: return
    frameStart = now; frameBudget = 50 ms
    WHILE not done:
        if goodIterations >= 3 and timeStep < maxTimeStep:
            timeStep = min(timeStep*2, maxTimeStep); restamp; goodIterations = 0
        ce.startIteration() for all
        subIterCount = 300 if panic>0 else 100 if canHalveDt else 5000
        FOR subIter in 0..subIterCount:
            subIterations = subIter
            converged = true
            restoreSnapshot(nonlinear)   // B always, A when nonlinear
            ce.doStep() for all   // may set converged=false
            if converged and subIter > 0: break
            if nonlinear: factor() else skip
            applySolvedRightSide(solve())
            if linear: break
        if subIter == subIterCount:       // Newton failed
            if adjustTimeStep and timeStep/2 > minTimeStep:
                timeStep /= 2; undoFailedStep(); restamp; retry
            else if recoveryEnabled:
                streak++; panic = min(3, panic+1)
                if panic >= 3 and streak >= 3:
                    force-advance t; skip element updates; continue
                undoFailedStep(); restamp; continue
            else: stop("Convergence failed!", firstOffender); return
        // successful Newton
        if subIter < 3: goodIterations++ else goodIterations = 0
        if subIter < 8 and panic>0: cooldown++; if cooldown>=30: panic--; cooldown=0
        t += timeStep; timeStepAccum += timeStep
        if timeStepAccum >= maxTimeStep: timeStepCount++; timeStepAccum -= maxTimeStep
        ce.stepFinished(); calcWireCurrents()
        scopeManager.timeStep(); callTimeStepHook()
        lastNodeVoltages = nodeVoltages.copy()
        if rate-met or frame-budget-exceeded: break

### 02_04. Stamping primitives  {#SP_SIM_02_04}

All primitives route through `sanitizeStampValue(x)`:

- `stampMatrix(i,j,x)`, `stampRightSide(i,x)`, `stampRightSide(i)`,
  `stampNonLinear(i)`.
- `stampResistor(n1,n2,r)`, `stampConductance(n1,n2,g)`.
- `stampVoltageSource(n1,n2,vs,v)`, `stampVoltageSource(n1,n2,vs)`,
  `updateVoltageSource(n1,n2,vs,v)`.
- `stampVCVS(n1,n2,coef,vs)`, `stampVCCS(n1,n2,nc1,nc2,g)` a.k.a.
  `stampVCCurrentSource`.
- `stampCCCS(...)`, `stampCCVS(...)`.
- `stampCurrentSource(n1,n2,i)`.

### 02_05. Reset  {#SP_SIM_02_05}

`resetSolverState()`: `linearSystem.drop()` (store, reduced system, factors,
carried state, counters), null `nodeVoltages`, `lastNodeVoltages`,
`voltageSources`, etc.; clear `circuitNonLinear`, `voltageSourceCount`,
`singularStabilizersActive`; set `needsStamp=true`.

`clearStopState()`: null `stopMessage`, `stopElm`, `warningMessage`, `warningElm`.

`BaseCirSim.resetAction()`: renderer needsAnalysis → clear doc error →
`clearStopState` → `resetSolverState` → t=timeStepAccum=timeStepCount=0
→ elm.reset() for all → scope.resetGraph() → with `operatingPointOnReset`
the DC operating point (§02_07) → `needAnalyze()`. `CircuitJS1.resetSimulation()`
stops the circuit and does the same.

**A run from a reset repeats.** The same circuit gives the same numbers to the
last bit after every reset, and after a load followed by a reset:

- **Random numbers of the solution.** A gate leaves an oscillation, and an op-amp
  a limit cycle, by a random number: `CircuitSimulator.solverRandom(bound)`. Each
  circuit has its own generator, and `resetSolverState()` starts it anew, so a
  latch without a given state settles the same way each time. Noise sources draw
  from the unseeded `RandomUtils` and do not repeat.
- **State of the elements.** `reset()` clears everything the next step reads: also
  the last values of an iteration, `current` and the phase of a source.
- **What stays.** Switches stay as the user set them, a motor keeps the angle of its
  rotor, and an SRAM keeps its contents: they are a part of the circuit, which the
  file has too, and a reset would destroy what the circuit or the user wrote. A run
  that writes to an SRAM can therefore differ from the one before it. A relay goes back to the position the circuit was opened with (at rest a
  relay flip-flop would be left with neither relay on); an Undo opens the circuit
  of its entry in this sense.
- **The length of a slice.** `goodIterations` belongs to the circuit, not to one call
  of `stepLoop`, whose length depends on the clock. An analysis sets it to 0
  together with `timeStep = maxTimeStep`.

### 02_06. Diode.doStep(voltdiff)  {#SP_SIM_02_06}

Processing:
    IF |voltdiff - lastvoltdiff| > 0.01: simulator.converged = false
    voltdiff = limitStep(voltdiff, lastvoltdiff)   // SPICE pnjlim
    lastvoltdiff = voltdiff
    gmin = leakage * 0.01 + simulator.getExtraConvergenceGmin()
    IF simulator.subIterations > gminStartIter:
        gmin += exp(-9*ln(10) * (1 - subIter/gminDenom))  // ramp to 0.1 S
    IF voltdiff >= -zvoltage + zoffset:   // forward / fwd-zener
        geq = vdcoef*leakage*exp(voltdiff*vdcoef) + gmin
        nc = (exp(voltdiff*vdcoef) - 1)*leakage - geq*voltdiff
    ELSE:                                  // reverse-zener
        // composite Shockley + Zener; geq = derivative
    simulator.stampConductance(n0, n1, geq)
    simulator.stampCurrentSource(n0, n1, nc)

`gminStartIter` = 100 normal / 10 panic; `gminDenom` = 3000 / 300.

### 02_07. DC operating point  {#SP_SIM_02_07}

`findOperatingPoint()` puts a circuit that was just reset where it comes to rest with
constant sources. The menu item "Find DC Operating Point" does it once, after a reset; the
option of the circuit "Auto-Run DC Operating Point on Reset" (`operatingPointOnReset`)
after every reset: the button, `resetSimulation()`, the agent's `reset`. A file is opened
as it was saved, without it.

    dcAnalysisFlag = true
    analyzeCircuit(); preStampAndStampCircuit()
    steps until two in a row change no node voltage by 1 µV, at most 50
    dcAnalysisFlag = false
    not found (not settled, a stop, an exception, a step forced without convergence):
        reset the state again; message "No DC operating point found"
    needAnalyze()        // the matrix is that of the DC mode

While `dcAnalysisFlag` is set:

- **Time and records.** `t` and `timeStepCount` stand still. Scopes, `onanalyze` and
  `ontimestep` see nothing, the readings of meters and the stop triggers neither, a stop does
  not stop the document, and Newton has 300 iterations a step, without a smaller time step.
- **Capacitors** are open (`1e10` Ω; also a varactor's), **coils** and the windings of
  transformers short circuits (1 mΩ) without coupling. The voltages and currents they come
  to are the state the run starts from.
- **Sources** that change with time give their offset, a sweep 0 V. In the function of a
  controlled source `t` and `timestep` are 0 and every rate is 0, so an integral keeps its
  start value.
- **Motors.** A DC motor turns at the speed it comes to: friction makes it proportional to the
  current, so the back emf is stamped as a resistance `K·Kb/b`. The shaft of a three-phase
  motor stands.
- **Delays** are skipped: the slew rate of inverters and Schmitt triggers, the delay buffer,
  the switching time of relays and the delays of a time delay relay. The contacts of a relay
  move from the second step on, when the current of its coil is known, so a relay that holds
  itself stays on.
- **What stays at its start**: a lamp is cold, a fuse and a motor protection switch too, a
  memristor keeps its width, a transmission line passes nothing. A monostable whose input is on starts its pulse with the run.

A circuit that has not settled after 50 steps (a ring oscillator) has no such point.
`Math.exp` arguments clamped to `[−700, 700]`.

## 03. Validation Rules  {#SP_SIM_03}

- Elements may not stamp after `stop` has been called.
- `sanitizeStampValue` must be used for every scalar entering the matrix.
- Newton loop must not compare `converged` before subIter 1
  (`converged && subIter > 0`).
- `resetSolverState` must leave `needsStamp=true`.

## 04. State Transitions  {#SP_SIM_04}

Simulator lifecycle:

    [uninit] --ctor--> [idle]
    [idle]   --analyzeCircuit--> [needsStamp]
    [needsStamp] --preStampAndStampCircuit--> [ready]
    [ready]  --runCircuit--> [ready] (normal frame)
    [ready]  --stop--> [stopped]
    [stopped] --clearStopState+resetSolverState--> [needsStamp]

Panic escalator: 0 → 1 → 2 → 3 on convergence fail;
decrements by 1 after 30 calm frames.

## 05. Verification Criteria  {#SP_SIM_05}

### 05_01. Functional Expectations  {#SP_SIM_05_01}

| Contract | Scenario | Expected |
|----------|----------|----------|
| stampResistor | r=1kΩ | ±1e-3 at four corners |
| analyzeCircuit | resistor + VS | nodeList size = 2, voltageSourceCount=1 |
| runCircuit | linear RC | exponential decay to within 0.1% of analytic |
| Diode.doStep | forward bias 0.7 V | converges in <10 Newton iters |
| panic escalation | pathological osc | reaches panic 3, keeps running |

### 05_02. Invariant Checks  {#SP_SIM_05_02}

| Invariant | Verification |
|-----------|-------------|
| node 0 ground | assert first entry in nodeList |
| reduced system | `linearSystem.size() ≤ linearSystem.fullSize()`; dense tables are m × m (SP_SLV §05_02 covers the solver's own invariants) |
| clamp sets converged=false | stamp NaN → converged must be false |
| reset→needsStamp | after resetSolverState: needsStamp must be true |

### 05_03. Integration Scenarios  {#SP_SIM_05_03}

| Scenario | Steps | Expected |
|----------|-------|----------|
| Diode full-wave rectifier | load, run 100 ms | no stops, waveform rectified |
| Singular matrix (floating node) | unconnected R, run | stabilizers engage, not stopped |
| Reset after convergence stop | load bad ckt, stop, resetAction | setSimRunning(true) succeeds |
| DC operating point | live scenario `operating_point`: circuits worked out by hand, an amplifier, relays, `vco.txt` without such a point, the formats, the dialog | the values by hand; 2000 further steps move nothing |
| A run from a reset repeats | live scenario `reset_repeats`: 16 examples and an FM source, run from a reset after a load, after a run and after a second load; `ujtosc.txt` in 41 short runs and in one | every net and the saved state of the elements are equal |
| Same curves as Falstad's program | live scenario `falstad_curves`: 45 circuits of its regression tests, which hold 75 kinds of elements, run from a reset | each recorded value within 1 % of the curve's span of the window's highest value here, or of a neighbour window's |

Known differences from its recordings, not in that scenario: a P-channel MOSFET counts drain and source the other way; a JFET has a gate-drain junction as well as a gate-source one, so its gate leakage is double; an edge may fall one step later; chaotic circuits part with time.

### 05_04. Edge Cases  {#SP_SIM_05_04}

| Case | Expected behaviour |
|------|--------------------|
| NaN stamp | clamp to 0, converged=false |
| Stamp >1e12 | clamp, converged=false |
| Wire loop | warn (recovery) / stop (strict) |
| All elements converge subIter=0 | break after first solve (linear) |

## Changelog

| Date | Change |
|------|--------|
| 2026-12-25 | §02_07: the DC operating point is found, also after every reset |
| 2026-12-25 | §02_05: a run from a reset repeats; §02_03: `goodIterations` is kept between slices (task_20261225_154900_run-repeats) |
| 2026-04-19 | Initialized from existing codebase via onboard procedure. |
| 2026-10-05 | §02_02: `analyseNodes` (node allocation without the stamp), linear `findUnconnectedNodes` (PL_AGA backlog "importCircuit scales"). |
| 2026-10-05 | PL_SLV delivered: §01_01 Matrix fields replaced by `linearSystem` (SP_SLV), §02_02 stamp order and errors, §02_03 Newton pseudocode, §02_05 reset and §05_02 invariant name the solver operations. |
| 2026-12-25 | §05_03: curves recorded by Falstad's program (task_20261225_074600_examples-and-curves) |
| 2026-12-24 | §02_02 errors: a ring of wires is no warning; wiring faults name the element (task_20261224_194100_validation-messages) |
