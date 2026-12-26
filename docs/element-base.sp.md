# Element Base — Specification  {#SP_ELB}

> **Code:** SP_ELB
> **Status:** active
> **Created:** 2026-04-19
> **Updated:** 2026-12-26
>
> **Concept:** [C_ELB](./element-base.concept.md)
> **Depends on specs:** [SP_UTL](./util-locale-log.sp.md), [SP_GEO](./geometry.sp.md), [SP_RND](./rendering-primitives.sp.md), [SP_MDS](./shared-models.sp.md), [SP_EIC](./edit-info-contract.sp.md)
> **Used by specs:** [SP_EDF](./element-definitions.sp.md), [SP_EBL](./behaviour-language.sp.md)
> **Plan:** [element-base.plan.md](./element-base.plan.md)
>
> Backing analysis: `.dev_flow/onboard/analysis/domain-core__element-base.md`.
>
> Defines the fields, contract methods, constants, and state transitions of the 11 base files in `client/element/`: `BaseCircuitElm`, `CircuitElm`, `ChipElm`, `CompositeElm`, `CustomCompositeElm`, `CustomCompositeChipElm`, `CustomLogicElm`, `SwitchElm`, `GraphicElm`, `ElmGeometry`, `Inductor`.

## 01. Data Structures  {#SP_ELB_01}

> Implements: [C_ELB_02](./element-base.concept.md#C_ELB_02)

### 01_01. CircuitElm (fields)  {#SP_ELB_01_01}

Root abstract base (`extends BaseCircuitElm implements dialog.Editable`). File: `CircuitElm.java:50`. 1955 LOC.

| Field | Type | Required | Default | Constraints | Description |
|-------|------|----------|---------|-------------|-------------|
| `geom` | `ElmGeometry` | yes | new instance | private transient final | Single source of truth for geometry. Access via `geom()`. |
| `elementId` | `String` | yes | lazily generated | unique per document | Document-scoped id (e.g. `R1`, `C2`). |
| `circuitDocument` | `CircuitDocument` | yes | injected | — | Owner context (simulator, editor, renderer, settings). |
| `flags` | `int` | yes | `getDefaultFlags()` | bitfield | Per-element bit flags. |
| `voltSource` | `int` | yes | `-1` | single-source assumption | Default vsn assignment target. |
| `description` | `String` | no | null | — | User's trailing `# comment` on dump line. |
| `lastHandleGrabbed` | `int` | yes | `-1` | — | Drag-handle UI state. |
| `nodeStates[]` | `NodeState[]` | yes | size = postCount + internalNodeCount | lazy (allocNodes) | Per-node `{node, voltage}`. |
| `current` | `double` | yes | 0 | — | Element-through current. |
| `curcount` | `double` | yes | 0 | accumulated | Dot-animation phase. |
| `noDiagonal` | `boolean` | no | false | — | Horizontal/vertical only. |
| `selected` | `boolean` | no | false | — | Editor selection state. |
| `hasWireInfo` | `boolean` | no | false | — | Wire-closure optimization flag. |
| `ps1`, `ps2` | `Point` | yes | new | scratch, reused | Per-element reusable scratch points. |

Nested: `static final class NodeState { int node; double voltage; }`; `public final class Pin` (named-pin facade).

### 01_02. ChipElm (fields)  {#SP_ELB_01_02}

`public abstract class ChipElm extends CircuitElm`. File: `ChipElm.java:32`. 752 LOC.

| Field | Type | Default | Description |
|-------|------|---------|-------------|
| `csize`, `cspc`, `cspc2` | `int` | from `setSize(int)` | Cell size / spacing pixel constants. |
| `bits` | `int` | `defaultBitCount() == 4` | Configurable bit-width. |
| `highVoltage` | `double` | 5.0 | Logic-high rail (custom via FLAG_CUSTOM_VOLTAGE). |
| `sizeX`, `sizeY`, `flippedSizeX`, `flippedSizeY` | `int` | from `setupPins()` | Logical pin-grid dims. |
| `rectPointsX[]`, `rectPointsY[]` | `int[]` | 4 corners | Chip outline. |
| `pins[]` | `Pin[]` | from `setupPins()` | Pin array. |
| `lastClock` | `boolean` | false | Previous clock sample (edge detection). |
| `labelX`, `labelY` | `int` | — | Chip label center. |

Nested `public class Pin`: `Point post, stub, textloc`; `int pos, side, side0, voltSource, bubbleX, bubbleY`; `String text`; `boolean lineOver, bubble, clock, output, value, state, selected`; `double curcount, current`; `int[] clockPointsX, clockPointsY`.

### 01_03. SwitchElm (fields)  {#SP_ELB_01_03}

`public class SwitchElm extends CircuitElm`. Dump type `'s'` (115). File: `SwitchElm.java:33`.

| Field | Type | Default | Description |
|-------|------|---------|-------------|
| `position` | `int` | 0 | 0 = closed, 1 = open. |
| `posCount` | `int` | 2 | Discrete position count. |
| `momentary` | `boolean` | false | Spring-return on mouseUp. |
| `label` | `String` | null | Linked-switch group. |

### 01_04. GraphicElm (fields)  {#SP_ELB_01_04}

`public abstract class GraphicElm extends CircuitElm`. Drawing-only (no electrical role). `getPostCount() == 0`. Never instantiated itself: it leaves `getDumpType()` to its subclasses TextElm, BoxElm and LineElm.

### 01_05. ElmGeometry (fields)  {#SP_ELB_01_05}

`public final class ElmGeometry`. File: `ElmGeometry.java:12`. Package-private fields:

| Field | Type | Description |
|-------|------|-------------|
| `x1, y1, x2, y2` | `int` | Stored grid-coordinate endpoints: what the user or the file gave. `setPoints()` replaces them only in two cases: an SCR or triac too short for its gate collapses to zero length, and a CustomTransformer, whose end follows its description. |
| `point1, point2` | `Point` | Canonical endpoint objects (stable refs). |
| `lead1, lead2` | `Point` | Lead points: separate objects from point1/point2 (never aliased), set to the post positions by value on every geometry update until the element computes them. |
| `boundingBox` | `Rectangle` | Selection hit-test rect. |
| `drawnEndMoved` | `boolean` | True while `point2` is laid out off the stored endpoint by `setDrawnEnd(px, py)`. |
| `dx, dy, dsign, dn, dpx1, dpy1` | `int/double` | Derived; recomputed by `updatePointsFromEndpoints()`. |

### 01_06. Inductor (fields)  {#SP_ELB_01_06}

`public class Inductor` — companion-model helper, not a `CircuitElm` subclass. File: `Inductor.java:24`.

| Field | Type | Description |
|-------|------|-------------|
| `n0`, `n1` | `int` | Node indices (assigned at `stamp`). |
| `flags` | `int` | `FLAG_BACK_EULER = 2`; absence = trapezoidal. |
| `inductance` | `double` | L in henries. |
| `compResistance` | `double` | Companion resistor value (`2L/Δt` trapz or `L/Δt` back-Euler). |
| `current` | `double` | Inductor current (converged). |
| `curSourceValue` | `double` | Companion current-source value re-stamped each step. |

Invariants:
- `nodeStates.length == getPostCount() + getInternalNodeCount()` after `allocNodes()`.
- All geometry writes go through `geom()`; `x1/y1/x2/y2` are no longer direct fields on `CircuitElm`.
- `point1.{x,y} == (x1,y1)`, `point2.{x,y} == (x2,y2)` after `updatePointsFromEndpoints()`.
- An element whose endpoint also says on which side and how far its third pin stands (PotElm, SCRElm, TriacElm) draws its line on the axis with `setDrawnEnd(px, py)`: `point2`, `dn`, `dpx1`, `dpy1`, `dsign` and `lead2` follow the drawn line; `x2, y2, dx, dy` keep the stored endpoint. `setPoints()` called any number of times gives the same pins. `CircuitElm.getDrawnEnd()` gives the end of the drawn line.
- `dn == sqrt(dx² + dy²)` (possibly clamped to `minDn`).
- `lead1`, `lead2` are never null.

## 02. Contracts  {#SP_ELB_02}

> Implements: [C_ELB_03](./element-base.concept.md#C_ELB_03)

### 02_01. Simulation contract  {#SP_ELB_02_01}

| Method | Default | Purpose |
|--------|---------|---------|
| `getPostCount()` | 2 | External-facing post count. |
| `getInternalNodeCount()` | 0 | Hidden internal nodes (e.g. CustomLogicElm tri-state). |
| `getVoltageSourceCount()` | 0 | Voltage sources this element owns. |
| `allocNodes()` | size nodeStates[] | Called by ctor + on topology change. |
| `setNode(int p, int n)` | store in nodeStates[p].node | Called pre-stamp. |
| `setVoltageSource(int n, int v)` | assign single `voltSource` field | Multi-source elements must override. |
| `stamp()` | no-op | Contribute MNA entries. Called once per analysis. |
| `nonLinear()` | false | Force Newton iteration. |
| `startIteration()` | no-op | Pre-step hook. |
| `doStep()` | no-op | Per-Newton-iteration update. |
| `setNodeVoltage(int n, double c)` | store + call `calculateCurrent()` | Solver push-back. |
| `setNodeVoltageDirect(int n, double c)` | store only | Skip `calculateCurrent()` (JSON import, drawing). |
| `setCurrent(int vn, double c)` | `current = c` | Solver push-back of vsn current. |
| `calculateCurrent()` | no-op | Recompute current from node voltages. |
| `stepFinished()` | no-op | Post-convergence hook. |
| `stepFailed()` | no-op | The attempt is taken back (`CircuitSimulator.undoFailedStep`: also after a stop in `doStep()` and before a frame that ends to add stabilizers); an element puts back what `startIteration()` or the node voltages changed. |
| `reset()` | clear volts + curcount | Reset user action. |
| `getCurrent()` | `current` | — |
| `getCurrentIntoNode(int n)` | ±current for 2-terminal | Multi-port must override. |
| `getPower()` | `Vd * I` | — |
| `getVoltageDiff()` | `V0 - V1` | — |

### 02_02. Topology contract  {#SP_ELB_02_02}

| Method | Default | Called by |
|--------|---------|-----------|
| `getPost(int n)` | point1/point2 | Renderer, hit-test. |
| `getConnectedPost()` | point2 | Wire-closure opt. |
| `getConnectionNode(int n)` | `getNode(n)` | BFS. |
| `getConnection(int n1, int n2)` | true | Connectivity analysis. |
| `hasGroundConnection(int n1)` | false | Ground-ref analysis. |
| `isWireEquivalent()` | false | Optimization. |
| `isRemovableWire()` | false | Optimization. |
| `hasWires()` | `isWireEquivalent()` | Search for voltage loops and shorts. |
| `isWireBetween(int n1, int n2)` | wire-equivalent and connected | The same: two posts joined with no resistance inside. |
| `isIdealCapacitor()` | false | Matrix optimization. |
| `getUnknownReference(List siblings)` | null | Validation: a name of an expression that no sibling has, as `v(name)`; a composite asks its parts. |
| `canViewInScope()` | `postCount ≤ 2` | Scope binding. |
| `canFlipX/Y/XY()` | true/true/true | Editor flip support; `canRotate()` is derived from them ([SP_EDI_02_06](./canvas-editor.sp.md#SP_EDI_02_06)). |

### 02_03. Drawing contract  {#SP_ELB_02_03}

| Method | Default | Purpose |
|--------|---------|---------|
| `draw(Graphics g)` | no-op | Every visible element overrides. |
| `drawPosts(Graphics g)` | 7×7 ovals when highlighted | Post markers. |
| `drawHandles(Graphics, Color)` | — | Drag handles. |
| `isCenteredText()` | false | TextElm override. |
| `getVoltageColor(Graphics, double)` | palette lookup | Voltage-colored line. |
| `setPowerColor/setVoltageColor/setConductanceColor` | — | Color state. |
| `drawValues(Graphics, String, double)` | — | Value-label draw. |
| `getScopeValue(int)` / `getScopeUnits(int)` | current | Scope plotting. |

### 02_04. Editing contract  {#SP_ELB_02_04}

| Method | Default | Purpose |
|--------|---------|---------|
| `getEditInfo(int n)` | null | n-th dialog row; null terminates. |
| `setEditValue(int n, EditInfo ei)` | no-op | Pull user value back. |
| `getInfo(String[] arr)` | — | Fill info-pane (up to 20 slots). |
| `writeSpice(SpiceSheet)` | `false` for an element with posts | Writes its lines of a SPICE netlist; `false`: SPICE has no equivalent ([SP_IOF_02_09](./io-framework.sp.md#SP_IOF_02_09)). |
| `getShortcut()` | 0 | Creation keyboard shortcut. |
| `getBasicInfo(String[])` | — | Helper for 2-terminal. |
| `updateModels()` | no-op | For elements bound to named models. |

### 02_05. Persistence contract  {#SP_ELB_02_05}

Legacy text:
- `getDumpType()` — **abstract**: every concrete element answers. An element with a text-format type returns it (unique, RULE_NAMING_009). An element with no text-format type (`CustomCompositeChipElm`, a drawing helper) returns `NO_DUMP_TYPE` ([§06](#SP_ELB_06)) and overrides `dump()` to return null.
- `hasDumpLine()` — whether `dump()` writes a line; it agrees with `dump() != null`. The default is false when `getDumpType()` is `NO_DUMP_TYPE`, otherwise true; an element that writes a line only in some states overrides it (`ScopeElm`).
- `getDumpCode()` — the leading dump token (`"r"`, `"403"`), or null when `getDumpType()` is `NO_DUMP_TYPE`. Read by the agent catalogue.
- `dump()` — default `type x1 y1 x2 y2 flags`; subclasses append tokens. The leading token comes from `dumpTypeToken()`: the type as a character below 127, otherwise its number.
- `getDumpClass()` — returns `getClass()` (legacy).
- `dumpValues(Object...)` / `dumpValue(int|double|boolean)` — token helpers.
- `escape/unescape(String)` — delegate to `CustomLogicModel`.

JSON:
- `getJsonTypeName()` — defaults to class-name minus `Elm`.
- `getJsonProperties()` / `applyJsonProperties(Map)` — symmetric property bag.
- `getJsonState()` / `applyJsonState(Map)` — simulation state.
- `getJsonPinNames()` / `getJsonPinPosition(int)` — **deprecated**; prefer `getPins()`/`Pin.getPosition()`.
- `getJsonStartPoint()` / `getJsonEndPoint()` — emitted only when geometry != pin0/pin1.
- **Same pins after a load.** An element loaded from text or JSON has its pins where they were. What the text constructor derives from the flags or the endpoints, the JSON path derives too: the size of gates, op-amps, comparators and chips in `applyJsonFlags` (`FLAG_SMALL`), the winding distance of a transformer from its pins `p1`-`p2` (else from the box of its endpoints) and the height of a CustomTransformer from its pins in `applyJsonPinPositions`.
- **Pins that follow the properties.** When the names of the first two pins change with the properties (model of a custom logic chip or a subcircuit, bit count), the importer looks the start and the end up again under the new names.
- **JSON without `_endpoint` of a potentiometer, SCR or triac** (written before 2026-12-24, when the stored end was lost): the end is derived from the position of the third pin. The second pin stays where the file has it: a potentiometer takes the `FLAG_FLIP` that keeps its body on that line, and an end that would move the second pin is not taken.
- `getJsonBounds()`, `getJsonFlags()`, `applyJsonFlags(int)`, `applyJsonPinPositions(Map)`, `finalizeJsonImport()`.

### 02_06. Elements inside a composite  {#SP_ELB_02_06}

- **No geometry.** `CompositeElm.loadComposite` creates the inner elements from their dumps and never calls `setPoints()` on them; only a look inside gives them places ([§02_08](#SP_ELB_02_08)). What an element needs to simulate (arrays per pole, input states) is created with the element or on first use, never in `setPoints()` alone. Every element type works inside a subcircuit as it does alone.
- **Pins on one inner node.** Several external pins may name the same node of the model. The first of them carries the node; every other one gets a node of its own outside and an ideal wire to the first one: a voltage source of 0 V that the composite counts in `getVoltageSourceCount()`. So each pin has its own current, and wires outside may join the pins too. (A closed ring of such wires through several subcircuits is a loop without resistance, as a ring of ammeters is.) `getConnection` and `hasGroundConnection` treat the pins as one node.
- **An open pin.** `getConnection(n1, n2)` holds when a way inside leads from n1 to n2, or from both to the model's ground; `hasGroundConnection(n)` when one leads to the ground or to a grounded part. A pin that nothing inside connects (an input of a gate or of a controlled source, a name in an expression) is therefore found unconnected while nothing outside is on it, and is tied to ground through 100 MΩ like any other open input. The answer comes from the nodes of the model alone, never from what is on the pins outside, because it is found once for an instance (one search per pin) and the wiring may change later.
- **Wires and closed switches.** The solver takes them out of a circuit; inside a composite one that joins two different nodes is such an ideal wire too. A switch follows its present position, which the saved state of an instance may change against the definition. The text format saves such settings with every part, JSON as differences from the model ([SP_IOF_02_08](./io-framework.sp.md#SP_IOF_02_08)).
- **Wire with both ends on one node** (`CircuitSimulator.stampWire`): it carries no current instead of making the matrix singular.
- **An external pin on a node that no inner element uses** is accepted only when another pin is on that node; ground (node 0) is never a pin.
- **Labels.** A model holds a `LabeledNodeElm` for every label that an expression of its elements names; it has no effect but the name ([SP_ESRC_02_07](./elements-sources.sp.md#SP_ESRC_02_07)). It counts as a use of its node, so a pin may be read by an expression alone. Other labels are not kept.
- **The size of a new subcircuit** (`CustomCompositeModel.layoutPins`, for the editor and the agent). The box is as wide as the names of the west and east pins need at their full size, with the name of the subcircuit between them when a row stands in the middle; at most 10 columns for names. North and south pins keep away from the sides so far that the side names in their rows get 70 % of the full size. The widths are estimated from the letters, not measured, so a definition is the same on every computer. A box with north or south pins and the name of the subcircuit has at least two rows, so the name stands on no pin name. A size in a file is kept.
- **Names in the box** (`ChipElm.layoutTexts`). A side name takes the space up to the middle, to the name of the subcircuit or to the next vertical pin of its row, whichever is nearer, and shrinks only when that is not enough.
- **Contains itself.** An inner subcircuit is built from its saved state, which is finite, so a definition that names itself ends in a load error of that element, not in endless building. Create Subcircuit cannot make one: an inner model of the new name moves to a free name ([SP_SHM_02_07](./shared-models.sp.md#SP_SHM_02_07)). An instance saved without the settings of its parts takes those of the definition; a definition reached again on that way is the same load error.
- **Missing definition.** An instance of a subcircuit that nothing defines stays in the circuit: a box with the name and `?`, no parts, no pins. The text format writes back its line as it was read. JSON keeps the name, the place and the description; the settings of its parts are left out. The validation warns "The definition of a subcircuit is missing" with the name (`getMissingSubcircuit`), also when the instance is a part of another subcircuit. There it has the pins that the outer definition connects, each tied to ground through 100 MΩ.
    - It is built with its saved settings as soon as the models of the circuit are looked up again and the name is defined: by a later line of the same text, by "Import subcircuits only", by a model edit. Settings that do not fit the definition are left out, and so are those of an outer subcircuit whose own definition has other parts now.
    - The edit dialog offers the subcircuits to choose from. Create Subcircuit refuses a circuit or a selection that holds such an instance: what its pins connect is not known.
- **Settings that do not fit.** An instance takes the saved settings of its parts only when there are as many as the definition has parts, and each can be read; otherwise it is built with those of its definition. It happens after the subcircuit inside another one was replaced: the outer definition still holds settings of the old parts. The import of an instance line tells it (`value_adjusted`; `invalid_value` for an agent's content; `getLeftOutSettings`). Settings of as many parts of other kinds are not recognized.
- **A changed definition.** `updateModels()` runs after every change of a model and after "Import subcircuits only". An instance keeps its own settings:
    - The definition is as it was when the parts were built: the parts stay, with their settings and state, and look their own models up again.
    - It has the same parts (the same `nodeList`) with other settings: a setting that differs from the old definition stays (compared as [SP_IOF_02_08](./io-framework.sp.md#SP_IOF_02_08) does), every other one is taken from the new definition; none stays when the old definition cannot be built any more, because a subcircuit it uses has changed too. The state (charges) starts anew.
    - It has other parts: the instance takes the settings of the definition; those of its line in the text are tried first when they fitted no definition before.
    - An instance inside another subcircuit keeps all its settings when the definitions around it have settings for its parts (the outermost that has them counts); otherwise it follows its own definition as above.
    - An element of a text that is being loaded, whose definition follows the line and differs from the one the session has, is built again with the settings of its line (`reloadParts()`).
- **A definition that cannot be built.** "Import subcircuits only" builds an instance of every definition it read, for trial, after the last one (`ImportLifecycle.finalizeCircuitLoading`, `CustomCompositeElm.findBrokenDefinition`). A definition whose instance cannot be built, or that contains itself, directly or through others, is left out: a pin on a node that no part uses, an element class that does not exist, fewer settings than parts. The definition of that name stays as it was before the import, also when an earlier line of the content had another one of the name, and so do the instances that use it; a new name stays unknown. The diode, transistor and logic models that came with it from a JSON file are not taken either, unless a subcircuit that is taken uses them. The definitions that only use a left-out one are taken when they can be built without it. An alert names those left out; an import with a report tells it there (`addModelEntryProblem`). The trial leaves the models and the display flags of transistors as they were.
    - **The models a definition names.** The text format writes, before a definition, every model that it names and no line of the circuit has yet, also one that no instance uses (`ModelDependencies.linesToDump`); the JSON `models` section has them as well.
    - **In a file.** An instance whose definition is there and cannot be built, or contains itself, stays in the circuit like one without a definition: a box with the name and `?`, no pins, the line written back as read; inside another subcircuit it has the pins that the outer definition connects. The text format and the JSON `models` section write the definition back as it was, with the models it uses, and the text format also those that only the settings of the instance name (`ModelDependencies.linesToDump`). The validation warns "The definition of a subcircuit cannot be built" with the name (`getBrokenSubcircuit`), Create Subcircuit refuses it, and an agent's `importCircuit` refuses the content and its `applyEdits` the choice of that name (`invalid_value`). A definition of that name that can be built brings the parts back with the settings of the line. An instance whose settings name such a subcircuit for a part keeps that name for the part. An instance whose own settings can be built although the definition cannot works as before; JSON does not keep its settings, so it comes back from JSON without parts. In a cycle of definitions the outermost element of the cycle stays without parts.
- **Pins that do not fit.** A definition may list more or fewer pins for a part than the part has, for example after the subcircuit inside was replaced by another one of its name. The pins are matched in order. A listed pin that the part lacks connects nothing; a pin that the definition does not list is open. The nodes of both are tied to ground through 100 MΩ. The simulation goes on, and the validation warns "The pins of a part do not fit the definition of its subcircuit" with the name of the part (`getMisfitPart`).

### 02_07. Ideal outputs and contacts  {#SP_ELB_02_07}

What the validation of a circuit ([SP_NET_02_04](./netlist-graph.sp.md#SP_NET_02_04)) asks an element:

- **`isIdealOutput(n)`** — true when the element stamps an ideal voltage source from ground to post n: rails, logic inputs, AM, FM and sweep sources, gates, inverters, Schmitt triggers, delay buffers, op-amps, and the output pins of chips (of a VCO also R2, which holds 5 V). False for outputs with a resistance or a high-impedance state (tri-state buffer and custom logic with tri-state outputs, SRAM, phase comparator, timer) and for controlled sources, whose output lies between two posts. A subcircuit has the ideal outputs of its parts.
- **`isContact(n1, n2)`**, n1 < n2 — the posts are joined by a 0 V source of the element, not by way of a third post. An element stamps it by `stampContact(node1, node2, source)`, which adds 1 mΩ while `setInWireLoop(true)` holds: contacts in parallel then share the current, where ideal ones have no single solution.
- A new element with a source to ground at a post, or with a 0 V source between posts, follows these rules.

### 02_08. The sheet of a subcircuit  {#SP_ELB_02_08}

Purpose: a definition names its parts and their nodes, not where they stood or what joined them. The *sheet* (`CustomCompositeModel.layout`, `CompositeLayout`) adds that, so an instance can be shown at work ([SP_EDI_02_14](./canvas-editor.sp.md#SP_EDI_02_14)).

- **Text.** Lines joined by `\r`, in the order of the source circuit. For every part of `nodeList`, in that order: `x y x2 y2`. Between them the whole lines of the elements that a definition leaves out: wires, grounds, labels, texts, boxes and lines. The settings of the parts are in `elmDump` alone, so a renamed model or a changed setting leaves the sheet as it is. Undocked scopes are left out.
- **In the model line** it is the last field, escaped like the others. Older versions of this program, and Falstad's, read the fields before it and skip it.
- **Without a sheet** (`null`): a definition from an older file; a field with another number of parts than `nodeList`, a coordinate that is no whole number, a text or a label without its words, or a line of any other element. Everything but the look inside works as before.
- **Where it comes from.** Create Subcircuit and an agent's `defineModel` with `source` write it; of a selection it has the selected elements. The import of Falstad's XML takes it from the places of the elements there, when all of them have one. A subcircuit kept in the browser by an older version gets it from the circuit kept with it, when that circuit has the same parts with the same settings (`CompositeLayout.fromCircuit`).
- **Equal definitions.** A line without a sheet equals the same line with one ([SP_SHM_02_06](./shared-models.sp.md#SP_SHM_02_06)); lines with two different sheets are two definitions, but an agent may define either again ([SP_AGA_03_11](./agent-api.sp.md#SP_AGA_03_11)).
- **`CustomCompositeElm.placeParts()`** puts the running parts at their places (`takePlace`: the end points, then `setPoints()`; the two transformers take their size from the end points first) with the look of the symbols they were saved with, and creates the elements between them. It returns all in the order of the sheet. Whatever draws the parts, a frame or the measuring for the centred window, sets that look for each of them and gives the circuit its own back. No line that a part writes changes by it, and the simulation goes on as if nobody looked.
- **The circuit back.** "Load Model Circuit" of the edit dialog also works for a definition that came with a file: the circuit is put together from the sheet and the settings of the definition, with the models it uses.

### 02_09. One logic voltage for a subcircuit  {#SP_ELB_02_09}

Purpose: the same definition works with 5 V and with 3.3 V logic, without a second definition.

- `getLogicVoltage()` is the voltage an element gives for a logic 1, NaN for an element without one. It is known to gates, inverters, Schmitt triggers, tri-state and delay buffers, digital chips and logic inputs; a composite element has the one its parts share, 0 when they differ.
- `setLogicVoltage(v)` changes it, in a composite element for all parts at any depth. Thresholds with a value of their own (Schmitt triggers, delay buffer) keep their ratio to it; the others are half of it by definition. The low level of a Schmitt trigger or a logic input stays.
- **The row** "High Logic Voltage (0 = different ones)" is the last one of the edit dialog of a subcircuit that has such parts, built-in ones included. An unchanged value and 0 change nothing. It has no slider: its number depends on the other rows.
- The voltage is saved as every other setting of the parts of an instance ([SP_IOF_02_08](./io-framework.sp.md#SP_IOF_02_08)); no format changes.

## 03. Validation Rules  {#SP_ELB_03}

### 03_01. Input Validation  {#SP_ELB_03_01}

- A concrete element class without `getDumpType()` does not compile.
- `dumpTypeToken()` throws `IllegalStateException` when `getDumpType()` is `NO_DUMP_TYPE`: an element with no text-format type writes no line. `getDumpCode()` answers null for it and does not throw.
- `ChipElm.stamp()` logs `"voltage source count does not match number of outputs"` on mismatch (`ChipElm.java:329`).
- `ChipElm.writeOutput(n, v)` logs `"pin n is not an output!"` on non-output write.
- `ChipElm.setVoltageSource(j, vs)` logs `"setVoltageSource failed for <elm>"` when `j` exceeds output count.
- `CompositeElm.loadComposite()` throws `IllegalArgumentException` when no inner element uses the node of an external pin and no other pin shares it, or the pin is on ground.
- `Inductor.calculateCurrent()` guards `compResistance == 0` (pre-stamp).
- `ElmGeometry.movePoint()` rejects zero-length collapse.
- `CircuitElm.allowMove()` rejects exact-overlap with existing element.
- `CircuitElm.creationFailed()` = true → caller deletes on zero-size drag.
- `nodeStates[]` is self-healing via `getNodeState(i)` reallocation.

## 04. State Transitions  {#SP_ELB_04}

### 04_01. Element lifecycle  {#SP_ELB_04_01}

State diagram:

```
  constructed ──drag──> placed ──analyze──> analyzed
                         ▲                     │
                         │                     │  per timestep:
                         │                     ▼
                    user-edit          startIteration
                         ▲                     │
                         │                     ▼
                         │           (Newton loop if nonLinear)
                         │                     │
                         │                     ▼
                         │             doStep → solve
                         │                     │
                         │                     ▼
                         │           setNodeVoltage / setCurrent / calculateCurrent
                         │                     │
                         │                     ▼
                         │              stepFinished
                         │                     │
                         │                     ▼
                         └──reset──── (next step) ──┐
                                                    │
                              delete ──────────> removed
```

| From | To | Condition | Side effects |
|------|----|-----------|--------------|
| constructed | placed | user drag ends, size > 0 | `setPoints()` runs |
| placed | analyzed | CirSim.analyzeCircuit | `allocNodes → setNode* → setVoltageSource* → stamp` |
| analyzed | per-step | simulator tick | `startIteration`, then per-iteration `doStep` |
| any | analyzed | reset pressed | `reset()` clears state |
| any | removed | delete | `delete()` fires; dependents cleaned |

Ordering guarantees:
- `setNode` always before `stamp`.
- `setVoltageSource` always before `stamp` for elements with `voltageSourceCount > 0`.
- `stamp` runs once per topology; `doStep` may run many times per timestep.
- `setCurrent(vn, c)`: `vn` matches prior `setVoltageSource(n, vn)`.
- `stepFinished` runs last in the step.

## 05. Verification Criteria  {#SP_ELB_05}

### 05_01. Functional Expectations  {#SP_ELB_05_01}

| Contract | Scenario | Input | Expected outcome |
|----------|----------|-------|------------------|
| `dump/undump` | round-trip | element dump line | re-parsed element equals original (same flags, geometry, params) |
| `stamp/doStep` | linear element | R=1kΩ between two nodes | MNA row reflects 1/R conductance entries |
| `nonLinear` | diode | — | returns true; simulator uses Newton iteration |
| `setCurrent(vn,c)` | ChipElm | vn matches an output pin's voltSource | `pins[i].current == c` for that i |
| `getDumpType` | concrete element class without the method | — | compile error |
| `getDumpCode` | element with a text-format type | `ResistorElm`, `OTAElm` | `"r"`, `"402"` |
| `getDumpCode` | element with no text-format type | `CustomCompositeChipElm` | null |
| `dump` | element with no text-format type | `CustomCompositeChipElm` | null, and `hasDumpLine()` is false |

### 05_02. Invariant Checks  {#SP_ELB_05_02}

| Invariant | Verification |
|-----------|--------------|
| `nodeStates.length == postCount + internalNodeCount` | assert after `allocNodes` |
| All geometry reads/writes via `geom()` | static analysis — no direct x1/y1 writes outside `ElmGeometry` |
| `voltSource` single-assignment | check `voltageSourceCount ≤ 1` for elements that don't override `setVoltageSource` |
| `point1/point2` stable refs | identity unchanged across `setEndpoints` |
| Pins survive text, JSON, undo and repeated `setPoints()` | live scenario `saved_pins` |
| An element inside a subcircuit gives the node voltages it gives alone; shared pins | live scenario `subcircuit_inner` |

### 05_03. Integration Scenarios  {#SP_ELB_05_03}

| Scenario | Preconditions | Steps | Expected |
|----------|---------------|-------|----------|
| Composite netlist | CompositeElm with 3 children | analyze → stamp | `stamp()` forwards to each child; `nonLinear()` true iff any child is |
| Switch open | `position = 1` | connectivity BFS | `getConnection(n1,n2) == false`, not wire-equivalent |
| ChipElm output | pin marked output | `stamp + doStep` | stamps voltage source; `doStep` writes `p.value ? highVoltage : 0` |
| Inductor trapezoidal | L=1mH, Δt=10μs | `stamp + startIteration + doStep` | `compResistance = 2L/Δt = 200Ω`; `curSourceValue` updates each step |

### 05_04. Edge Cases and Boundaries  {#SP_ELB_05_04}

| Case | Input | Expected |
|------|-------|----------|
| Zero-size drag | x1==x2 && y1==y2 | `creationFailed() == true`; element discarded |
| Missing dump token | truncated line | try/catch in ctor; default-initialized where possible |
| Out-of-range `getNodeState(i)` | i >= nodeStates.length | `allocNodes()` re-runs; no IOOBE |
| Multi-source element w/o override | 2 voltage sources | silent bug — only the last one retained in `voltSource` |

## 06. Constants  {#SP_ELB_06}

CircuitElm: `NO_DUMP_TYPE = 0` — the `getDumpType()` of an element with no text-format type; no element type of the text format is 0 (the lowest is `'A'`, 65).

BaseCircuitElm: `PI`, `PI_2`, `CURRENT_TOO_FAST = 100`, `THICK_LINE_WIDTH = 2.0`, `SCALE_AUTO = 0`, `SCALE_1 = 1`, `SCALE_M = 2`, `SCALE_MU = 3`.

ChipElm flag bits: `FLAG_SMALL = 1`, `FLAG_FLIP_X = 1<<10`, `FLAG_FLIP_Y = 1<<11`, `FLAG_FLIP_XY = 1<<12`, `FLAG_CUSTOM_VOLTAGE = 1<<13`.

ChipElm side constants: `SIDE_N = 0`, `SIDE_S = 1`, `SIDE_W = 2`, `SIDE_E = 3`. `sideFlipXY[] = {W, E, N, S}`.

SwitchElm flags: `FLAG_IEC = 2`, `FLAG_LABEL = 4`. Shortcut `'s'`.

CompositeElm: `FLAG_ESCAPE = 1`.

CustomCompositeElm: `FLAG_SMALL = 2`. Dump type `410`.

CustomLogicElm: dump type `208`.

Inductor: `FLAG_BACK_EULER = 2`.

## Changelog

| Date | Change |
|------|--------|
| 2026-04-19 | Initialized from existing codebase via onboard procedure. |
| 2026-12-24 | §02_05, §03_01, §05_01: `getDumpType()` is required for an element with a text-format type; `getDumpCode()` returns null for one without (described from the code; no code change). |
| 2026-12-24 | §01_05 `setDrawnEnd`: the stored endpoint is no longer replaced by the drawn one; §02_05 same pins after a load, pins that follow the properties, JSON without `_endpoint` (task_20261224_133457_json-small-parts) |
| 2026-12-24 | §02_06 elements inside a composite: no geometry, pins on one inner node, inner wires; §02_02 `hasWires`, `isWireBetween` (task_20261224_144800_subcircuit-inner) |
| 2026-12-24 | §02_07 (new) ideal outputs and contacts (task_20261224_194100_validation-messages) |
| 2026-12-25 | §02_05, §03_01, §05_01, §06: `getDumpType()` is abstract; an element with no text-format type answers `NO_DUMP_TYPE`, and the default `hasDumpLine()` reads that answer; the default that throws is gone. §01_04: `GraphicElm` is abstract; `AntennaElm` is not its subclass (it extends `RailElm`). (task_20261225_082000_dumptype-abstract) |
| 2026-12-25 | §02_04, §02_06 an instance keeps its settings when a model changes (task_20261225_112800_instance-settings) |
| 2026-12-25 | §02_06 settings and pins of a part that do not fit the definition around it (task_20261225_104500_inner-pin-count) |
| 2026-12-25 | §02_06 an instance without a definition keeps its place (task_20261225_101200_missing-subcircuit) |
| 2026-12-25 | §02_02 `getUnknownReference`, §02_06 labels that expressions name, an open pin beside one that leads to ground (was "Matrix error") (task_20261225_084800_two-terminal-sources) |
| 2026-12-26 | §02_01: `writeSpice(SpiceSheet)`, an element writes its lines of a SPICE netlist (task_20261226_033709_spice-export) |
| 2026-12-26 | §02_08 added: the sheet of a subcircuit (task_20261226_092659_subcircuit-view) |
| 2026-12-26 | §02_09 added: one logic voltage for a subcircuit (task_20261226_110000_subcircuit-scopes) |
| 2026-12-26 | §02_06: the box of a new subcircuit is as wide as the names of its pins (task_20261226_190000_agent-friction-rest) |
