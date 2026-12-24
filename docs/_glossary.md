# CircuitJS1 Desktop — Glossary

> Canonical domain vocabulary, shared across all concepts. Loaded with _index.md. Started 2026-10-01 with the agent-automation terms of [E_AGT](./agent-automation.epic.md); older concepts predate it.

## Terms

### Agent automation

**Agent API**
The transport-free set of operations through which an AI agent creates, edits, inspects, simulates and debugs circuits ([C_AGA](./agent-api.concept.md)).
_Avoid_: JS API (that is the older `CircuitJS1` scripting global), MCP API

**Element ID**
The stable, human-readable identity of an element within one document (`R1`, `R_load`), kept through edits, undo/redo and JSON save/reload; reloading a legacy text file reassigns the same IDs deterministically.
_Avoid_: element index, element key, element name

**Document handle**
The session-stable identity of one open circuit tab, used to address it from the Agent API.
_Avoid_: tab id, doc index

**Grid cell**
The agent's coordinate unit: one standard editor grid pitch, independent of the small-grid display preference.
_Avoid_: grid unit, pixel (when meaning cells)

**Post**
A connection point of an element, named `elementId.pinName` with a pin name unique within the element.
_Avoid_: terminal, pin position, node (a node is electrical, a post is geometric)

**Net**
A set of posts joined electrically through coincidence, wires, same-named labels or ground.
_Avoid_: node (in agent-facing text), connection

**Connectivity report**
The list of nets and their members together with the connectivity issues of a document.
_Avoid_: lint, netlist dump, topology check

**Issue**
One coded problem with its severity, location, involved elements and a fix hint. Connectivity, validation, import and solver diagnostics all use the same issue form.
_Avoid_: warning (a severity, not the record), error message

**Agent transaction**
The open group of agent edits on a document since its last checkpoint.
_Avoid_: batch, session

**Checkpoint**
A sealed agent transaction stored as one undo entry that carries the agent's comment.
_Avoid_: snapshot (that is the undo storage form), savepoint

**Probe**
A measured quantity (net voltage, post voltage, element voltage/current/power): sampled at every step of an agent-controlled run, or read once at the current instant.
_Avoid_: scope (the on-screen oscilloscope view), trace

**Instance registry**
The per-user record of running app instances and their MCP endpoints.
_Avoid_: discovery file, port file

**MCP bridge**
The stdio program that connects stdio-only agent hosts and shell scripts to an app instance's endpoint ([C_MCB](./mcp-bridge.concept.md)).
_Avoid_: MCP client (the agent host is the protocol client), proxy server

### Simulator solver

**Solve path**
The way one analysis solves the MNA system: the dense path (full-table elimination, the solver of the original simulator) or the sparse path (storage and elimination over non-zeros) ([C_SLV](./linear-solver.concept.md)).
_Avoid_: solver backend, engine (the engine is all of C_SIM)

**Solver mode**
The user's or API's choice of solve path: `Auto` (by reduced size), `Dense` or `Sparse`; a session default with an unsaved per-document override.
_Avoid_: solver type, matrix mode

**Pattern**
The set of matrix positions any stamp has touched in the current analysis; the sparse path's symbolic analysis is built on it.
_Avoid_: sparsity structure (in agent-facing text), topology (that is the circuit's connectivity)

**Refactorization**
A factorization that reuses the pattern, ordering and pivot sequence of the last full one and recomputes only the values; falls back to a full factorization when pivot growth is too large.
_Avoid_: re-LU, fast factor

### Elements as data

**Element definition**
The description of one element type as data: identity, pins, parameters, symbol, behaviour and check ([C_EDF](./element-definitions.concept.md)).
_Avoid_: component file, element template, model (a model is a named parameter set or subcircuit of [C_SHM](./shared-models.concept.md))

**Defined element**
A placed element whose type is an element definition that is not built in.
_Avoid_: custom element, user component

**Behaviour**
The part of a definition that says what the element does in the simulation: equations, a circuit, or a built-in behaviour named by the definition.
_Avoid_: logic (that is digital behaviour only), physics

**Contribution**
A statement in the behaviour language that adds a current between two points or holds a voltage between them ([C_EBL](./behaviour-language.concept.md)).
_Avoid_: stamp (the solver entries derived from it)

**Limiter**
A hint in the behaviour language that a voltage may move only so far in one iteration.
_Avoid_: clamp (that changes the result, a limiter does not)

**Reference comparison**
Running the same circuits with the code version and the equations of a type, with a stated tolerance; it decides whether a built-in type moves to equations.
_Avoid_: regression test, golden test

**User library**
The definitions a user keeps between sessions.
_Avoid_: catalogue (that is the list of all types and models available now)

### Component models

**Session model**
A named diode, transistor, logic or subcircuit model that every open circuit sees: built in, stored across sessions, made in a dialog, or defined by an agent ([C_SHM](./shared-models.concept.md#C_SHM_03_03)).
_Avoid_: global model, shared model

**Own model**
A named model that one circuit brought with it (by its file, a paste, an import) because its definition differs from the session model of that name, or the session has none. Only that circuit sees it, and there it hides the session model.
_Avoid_: local model, document model

## Flagged ambiguities

- **Node vs net** — the simulator's "node" is a solver row; agent-facing text says "net" for the electrical set of posts and "post" for a connection point. Existing simulator concepts keep "node".
