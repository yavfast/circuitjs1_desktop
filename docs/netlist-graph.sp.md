# Netlist Graph — Specification  {#SP_NET}

> **Code:** SP_NET
> **Status:** active
> **Created:** 2026-04-19
> **Updated:** 2026-12-25
>
> **Concept:** [C_NET](./netlist-graph.concept.md)
> **Depends on specs:** [SP_ELB](./element-base.sp.md), [SP_GEO](./geometry.sp.md)
> **Used by specs:** —
> **Plan:** [netlist-graph.plan.md](./netlist-graph.plan.md)
>
> Backing analysis: `.dev_flow/onboard/analysis/layer3__circuit-state.md`.

## 01. Data Structures  {#SP_NET_01}

> Implements: [C_NET_02](./netlist-graph.concept.md#C_NET_02)

### 01_01. CircuitNode  {#SP_NET_01_01}

| Field | Type | Required | Default | Description |
|-------|------|----------|---------|-------------|
| links | ArrayList<CircuitNodeLink> | yes | new | edges to element posts |
| internal | boolean | yes | false | true for element-internal nodes |

Invariants:
- `nodeList.get(0).internal == false` and represents ground.
- `links` is appended by `makeNodeList` only.

### 01_02. CircuitNodeLink  {#SP_NET_01_02}

| Field | Type | Required | Description |
|-------|------|----------|-------------|
| num | int | yes | post index 0..postCount+internalNodeCount-1 |
| elm | CircuitElm | yes | element owning the post |

### 01_03. NodeMapEntry  {#SP_NET_01_03}

Package-private.

| Field | Type | Default | Description |
|-------|------|---------|-------------|
| node | int | -1 | global node index; -1 = unassigned |

Constructors: `NodeMapEntry()` → -1; `NodeMapEntry(int n)` → n.

### 01_04. WireInfo  {#SP_NET_01_04}

Package-private.

| Field | Type | Description |
|-------|------|-------------|
| wire | CircuitElm | the wire element |
| neighbors | List<CircuitElm> | non-wire neighbors on chosen side |
| post | int | 0 or 1 — which end's neighbors we read |

Plus `CircuitElm.hasWireInfo: boolean` flag (set when resolved).

### 01_05. RowInfo  {#SP_NET_01_05}

Package-private. Constants: `ROW_NORMAL=0`, `ROW_CONST=1`.

| Field | Type | Default | Description |
|-------|------|---------|-------------|
| type | int | ROW_NORMAL | row category |
| mapCol | int | 0 | reduced column index (no sentinel) |
| mapRow | int | 0 | reduced row index |
| value | double | 0 | pre-solved value when ROW_CONST |
| rsChanges | boolean | false | right-side re-stamped per Newton iter |
| lsChanges | boolean | false | left-side re-stamped per Newton iter |
| dropRow | boolean | false | row is eliminated by simplification |

Invariant: simplification must set `mapRow`/`mapCol` before any
stamping uses them (no sentinel to detect misuse).

### 01_06. FindPathInfo  {#SP_NET_01_06}

Type constants: `INDUCT=1`, `VOLTAGE=2`, `SHORT=3`, `CAP_V=4`.

| Field | Type | Description |
|-------|------|-------------|
| simulator | CircuitSimulator | back-ref for node lookup |
| visited | int[] (static) | node → number of the last search that visited it; one array for all searches |
| dest | int | target node |
| firstElm | CircuitElm | element under validation |
| type | int | filter mode |
| contactPost1, contactPost2 | int | SHORT: the contact under test; other contacts of firstElm may be in the loop |
| outputPost | int | VOLTAGE: the output under test; another output of firstElm may be joined to it |
| throughOutput | boolean | result: the path ended at the ideal output of an element |

## 02. Contracts  {#SP_NET_02}

### 02_01. Wire closure  {#SP_NET_02_01}

Purpose: collapse wire-equivalent posts into shared `NodeMapEntry`.

Processing:
    FOR each removable-wire elm:
        a = nodeMap.get(elm.getPost(0)); b = nodeMap.get(elm.getPost(1))
        IF a==null AND b==null:
            entry = new NodeMapEntry(); nodeMap.put(both, entry)
        ELSIF a==null: nodeMap.put(post0, b)
        ELSIF b==null: nodeMap.put(post1, a)
        ELSIF a != b:
            // merge: redirect every key of the smaller entry to the other one (each entry
            // lists its keys while the closure runs; no scan of the whole map)
            FOR each k in keys(smaller of a, b): nodeMap.put(k, larger)

### 02_02. Node allocation  {#SP_NET_02_02}

Purpose: assign each post to a `CircuitNode`.

Processing:
    FOR each elm:
        FOR each post j in elm:
            p = elm.getPost(j)
            entry = nodeMap.getOrCreate(p)
            IF entry.node == -1:
                entry.node = nodeList.size()
                cn = new CircuitNode(); cn.internal = false
                nodeList.add(cn)
            cn = nodeList.get(entry.node)
            cn.links.add(new CircuitNodeLink(j, elm))
            elm.setNode(j, entry.node)
        FOR each internal node i:
            (same, but cn.internal = true)

### 02_03. calcWireInfo readiness ordering  {#SP_NET_02_03}

Processing:
    FOR each wi in wireInfoList, a wire that is not ready goes to the end of the list:
        partition wi.wire's node links by post 0 vs post 1
        pick side whose neighbors are all non-wire OR already hasWireInfo
        IF chosen: wi.post = side; wi.neighbors = list; wi.wire.hasWireInfo = true
        IF every wire left was tried since the last one resolved: cutWireRings()

`cutWireRings`: the wires left form rings, or wait for one. The current around a ring of ideal
wires is arbitrary and the ring is one node of the matrix, so one wire of each ring gets no
current (no neighbors). The wires left are edges between their end points; all grounds share one
point, and so do the labeled nodes with one text. An edge whose ends are joined already closes a
ring and is cut (union-find, grounds and labels first, so that a wire is cut if possible). Only
such a wire may be cut: the wire between two rings carries a real current. What stays has no
ring and resolves.

Each cut wire is the solver event "wire loop detected" (`wire_loop` of the Agent API). The user
gets no message, because voltages and all other currents are right.

### 02_04. FindPathInfo.validateElement  {#SP_NET_02_04}

Purpose: validate + repair one element.

Processing (each case that applies to ce):
    InductorElm:
        fp = new FindPathInfo(sim, INDUCT, ce, ce.nodes[1])
        IF NOT fp.findPath(ce.nodes[0]): ce.reset()
    CurrentElm:
        fp = INDUCT without elm-match; IF no path: ce.setBroken(true)          // with a voltage limit it stays whole (SP_ESRC_02_09)
    VCCSElm:
        fp over output-current path; IF none: ce.broken = true
    ControlledCurrentElm: as CurrentElm
    2-post VoltageElm without internal resistance, ControlledVoltageElm:
        fp = VOLTAGE; IF loop found: fault "Voltage source/wire loop with no resistance!"
    each post j with ce.isIdealOutput(j) (SP_ELB_02_07: rail without internal resistance, logic input, output of a gate, chip or op-amp):
        fp = VOLTAGE from the post to ground
        IF the path ends at a ground or a source to ground: fault "Path to ground with no resistance!"
        IF it ends at another ideal output (not at another pin of a subcircuit on the same inner node): fault "Outputs or voltage sources joined with no resistance!"
    an element with contacts (SP_ELB_02_07) that is not a removable wire:
        fp = SHORT from one post of the contact to the other, other contacts of ce included
        ce.setInWireLoop(loop found)       // no fault: the contact gets 1 mΩ and shares the current
    CapacitorElm:
        fp = SHORT: IF shorted AND series resistance * capacitance < maxTimeStep: ce.shorted()
                    // the charge is gone within a step; a longer discharge is simulated
        ELSE IF series resistance = 0:
            fp = CAP_V: IF loop of ideal capacitors, sources and ideal outputs: ce.setSeriesResistance(0.1); return false
    return true

- **Fault.** Under recovery: `sim.warn(message, ce)`, stabilizers on, return true; else `sim.stop`, return false. The element is drawn in red, last ([SP_EDI_02_04](./canvas-editor.sp.md#SP_EDI_02_04)). A later message of the same analysis (singular matrix, no convergence) is recorded and does not replace the shown one, which names the cause.
- **One pass.** `validateCircuit` goes on after a repaired capacitor and asks for one new analysis for all of them. A capacitor with resistance is never repaired, so the analyses end.
- **Names.** `validateCircuit` then warns "Unknown name in an expression" with the element and the name (`getUnknownReference`); the simulation goes on, the name reads 0. In the same way it warns "The definition of a subcircuit is missing" and "The pins of a part do not fit the definition of its subcircuit" ([SP_ELB_02_06](./element-base.sp.md#SP_ELB_02_06)).
- **Limit.** Contacts inside a subcircuit are not checked for loops; a loop there still gives an unnamed matrix message.

## 03. Validation Rules  {#SP_NET_03}

- `makeNodeList` is the only writer of `CircuitNode.links`.
- `nodeMap` is cleared after `calcWireInfo`.
- `linearSystem.rowInfo().length == linearSystem.fullSize()` (one RowInfo per unknown, [SP_SLV_01_03](./linear-solver.sp.md#SP_SLV_01_03)).
- `validateElement` may call `sim.stop` (strict) or `sim.warn` +
  enable stabilizers (recovery) — never throws.

## 04. State Transitions  {#SP_NET_04}

Per analyze pass:

    [empty] --calculateWireClosure--> [nodeMap merged]
    [nodeMap merged] --makeNodeList--> [nodeList built]
    [nodeList built] --calcWireInfo--> [wires resolved]
    [wires resolved] --validateCircuit--> [ready-to-stamp]
    [ready-to-stamp] --stampCircuit + LinearSystem.reduce--> [RowInfo finalized]

## 05. Verification Criteria  {#SP_NET_05}

### 05_01. Functional Expectations  {#SP_NET_05_01}

| Contract | Scenario | Expected |
|----------|----------|----------|
| wire closure | 3 wires meeting | single shared NodeMapEntry |
| makeNodeList | simple RC | 2 nodes (+ ground), links populated |
| calcWireInfo | linear wire chain | neighbors resolved in ≤ n passes |
| validateElement (inductor no path) | floating inductor | ce.reset() called; returns true |
| validateElement (cap loop) | ideal cap in voltage loop | seriesResistance=0.1; returns false (re-stamp) |
| validateElement (cap with resistance) | cap across a battery | unchanged; the circuit runs |
| validateElement (output) | gate output on ground | warning that names the gate |
| validateElement (contacts) | two SPDT switches in parallel | no warning; each carries half of the current |

### 05_02. Invariant Checks  {#SP_NET_05_02}

| Invariant | Verification |
|-----------|-------------|
| node 0 ground | nodeList.get(0) after setGroundNode |
| rings of wires cut | live scenario `wiring_faults`: the bridge between two rings carries its current in any order of the wires |
| RowInfo ROW_CONST implies dropRow | for each i: type==ROW_CONST ⇒ dropRow |
| WireInfo.post ∈ {0,1} | assert per entry |

### 05_03. Integration Scenarios  {#SP_NET_05_03}

| Scenario | Steps | Expected |
|----------|-------|----------|
| Complex wire mesh | solver runs | matrix size matches unique non-wire nodes + 1 (ground) |
| Floating subcircuit | analyze | unconnected nodes list non-empty, repaired at stamp |
| Cap-voltage loop | load pathological ckt | seriesResistance inserted, sim runs |

### 05_04. Edge Cases  {#SP_NET_05_04}

| Case | Expected |
|------|----------|
| Wire with 3+ posts | WireInfo.post assumption breaks (current limitation) |
| RowInfo unread before stamping | mapCol/mapRow==0, may misroute |
| Empty elmList | analyze completes, matrix 0×0 |

## Changelog

| Date | Change |
|------|--------|
| 2026-04-19 | Initialized from existing codebase via onboard procedure. |
| 2026-10-05 | §02_01: a merge re-points the smaller key group (was a scan of the whole node map per merge; PL_AGA backlog "importCircuit scales"). |
| 2026-12-24 | §02_03 a ring of wires is cut at a wire that closes it, without a message; §02_04 ideal outputs, contacts in a loop, capacitors with resistance left alone, one pass (task_20261224_194100_validation-messages) |
| 2026-12-25 | §02_04 controlled sources with two terminals, unknown names (task_20261225_084800_two-terminal-sources) |
| 2026-12-25 | §02_04 sources with internal resistance, current sources with a voltage limit (task_20261225_230014_source-params) |
