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

**App instance**
One window of the desktop application with its page and its documents; the windows of one program are separate instances that share a process ([C_MCP](./mcp-server.concept.md) §2.1).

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

**Qualified type name**
The one string that names a defined type wherever a type is named: `def:` followed by the definition name ([SP_EDF_01_02](./element-definitions.sp.md#SP_EDF_01_02)).
_Avoid_: custom type, definition id

**Placeholder**
A placed element whose definition is missing, refused or not allowed: kept with its record, drawn as a marked box, without posts and outside the simulation.
_Avoid_: broken element, ghost element

**Refused entry**
The text of a definition that failed its check, kept by a circuit only to be written back.
_Avoid_: invalid model, bad definition

**Layout**
The rule by which the posts and the symbol of a defined element follow its two points: `axis` or `box`.
_Avoid_: geometry (that is the catalogue's kind of post placement), frame (one coordinate system of a layout)

**Interface expression**
A formula over the parameters of one element that places pins and shapes, repeats them or makes them present.
_Avoid_: formula field, script (a script is part of a behaviour)

**Conformance**
The agreement of a built-in type's shipped definition with what its code reports; checked for every built-in type in the test harness.
_Avoid_: reference comparison (that compares simulation results)

**Structural expression**
An expression of a behaviour text whose value is known once the parameter values are known: literals, parameters and repetition variables ([SP_EBL_01_03](./behaviour-language.sp.md#SP_EBL_01_03)). It decides which pins, repetitions and array sizes an element has.
_Avoid_: constant expression, compile-time expression

**Repetition**
A `for` outside the script of a behaviour text, written out once for each value of its variable when the element is built. Nothing loops while the circuit runs.
_Avoid_: loop (a loop exists only in a script), generate block

**State array**
A declared array of numbers an element keeps between time steps; the memory block of [C_EBL](./behaviour-language.concept.md).
_Avoid_: buffer, memory (alone)

**Step attempt**
One try of the simulator at a time step. A repeated step is a new attempt from the same moment, and the element first restores its state.
_Avoid_: iteration (one solution inside an attempt), tick

**Values-only evaluation**
One evaluation of the equations at the accepted voltages, without slopes and with limiters passing their argument; it gives the currents, the readings and the operator memory of the step.
_Avoid_: final iteration, post-step

**Consent store**
The list of scripted definitions the user allowed, by the digest of their content; kept by the application, never in a circuit.
_Avoid_: whitelist, trusted list

**Reference comparison**
Running the same circuits with the code version and the equations version of a built-in type and comparing the results within a stated tolerance ([SP_EBL_02_12](./behaviour-language.sp.md#SP_EBL_02_12)).
_Avoid_: conformance (that compares the interface, not results)

**Draft**
The definition being edited in the definition editor. It may be wrong; it replaces a stored definition only when it is saved ([SP_DED_01_02](./definition-editor.sp.md#SP_DED_01_02)).
_Avoid_: working copy, unsaved definition

**Editor document**
A document that carries a draft; its circuit is the trial circuit of that draft.
_Avoid_: editor tab (the tab shows it), definition document (that is the file form of a definition)

**Trial circuit**
The circuit of an editor document, where the author tries the element. It is never what the editor saves.
_Avoid_: test circuit (a check case is one), sandbox

**Trial definition**
The newest version of a draft that passed the check, held as the editor document's own definition and used by its trial circuit.
_Avoid_: preview definition

**Preview values**
The parameter values, readings, state and pin voltages the Symbol view of the definition editor draws with; never saved in a definition.
_Avoid_: test values

**Locked coordinate**
A coordinate of a pin or shape given by an expression; it does not follow a drag and is edited as text.
_Avoid_: frozen, pinned

**Foreign item**
One model, subcircuit or module found in a file of another simulator's format ([SP_MXC_01_02](./model-exchange.sp.md#SP_MXC_01_02)).
_Avoid_: entry, external model

**Device template**
One of the definitions shipped for the model exchange (`spice-diode`, `spice-bjt`, `spice-mos1`, `spice-jfet`); an imported device model that the built-in model cannot hold becomes a copy of it with the model's values.
_Avoid_: generic model, base model

**Source part**
The internal definition that holds the controlled and behavioural sources of one imported subcircuit as equations.
_Avoid_: helper, glue

**Internal definition**
A definition that is only a part of other definitions; it is listed nowhere and travels with its users.
_Avoid_: hidden definition, private definition

**Simplified model**
An imported model in which a parameter that has an effect was not applied; it is stored only after the user, or the agent by name, accepts it.
_Avoid_: approximate model, partial import

**Neutral value**
A value of a foreign model parameter at which the parameter has no effect, so leaving it out changes nothing.
_Avoid_: default (the default of a parameter may have an effect)

**Dialect**
The simulator whose meaning of expressions an import follows, or an export writes: `ngspice`, `ltspice`, or `auto` for the forms that mean the same in both.
_Avoid_: flavour, variant

### Component models

**Session model**
A named diode, transistor, logic or subcircuit model that every open circuit sees: built in, stored across sessions, made in a dialog, or defined by an agent ([C_SHM](./shared-models.concept.md#C_SHM_03_03)).
_Avoid_: global model, shared model

**Own model**
A named model that one circuit brought with it (by its file, a paste, an import) because its definition differs from the session model of that name, or the session has none. Only that circuit sees it, and there it hides the session model.
_Avoid_: local model, document model

### Desktop shell

**Native core**
The small program of the desktop application that owns the windows and does what a page cannot: files by path, the log file, links from outside, the MCP endpoints ([C_DSH](./desktop-shell.concept.md#C_DSH_02_01)).
_Avoid_: backend, host, main process

**Shell operation**
A named request of the page to the native core, answered later with a result or a refusal; the page has no other way to the machine ([C_DSH](./desktop-shell.concept.md#C_DSH_03_01)).
_Avoid_: command, native call

**Agent relay**
The path that carries one Agent API call from the MCP server in the native core into the page of a window, and its answer back.
_Avoid_: bridge (the MCP bridge is another thing), proxy

**Shell provider**
The one of two answers behind the shell seam that a page uses for its whole life: `core` (the native core) or `none` (a plain browser) ([SP_DSH](./desktop-shell.sp.md#SP_DSH_01_01)).
_Avoid_: backend, platform, runtime adapter

**Window start step**
Code the native core runs in a window before any script of the page; it writes the moved items of the old profile into the page's storage ([SP_DSH](./desktop-shell.sp.md#SP_DSH_02_08)).
_Avoid_: init script, preload

**Application window**
A window the native core created for the application's own page; start arguments and agent endpoints belong to application windows only ([SP_DSH](./desktop-shell.sp.md#SP_DSH_02_04)).
_Avoid_: main window

**Help window**
A window of the native core that a link of the page opened on a built-in file other than the application's page; it has no endpoint and gets no core events ([SP_DSH](./desktop-shell.sp.md#SP_DSH_02_04)).
_Avoid_: popup, child window

**Acceptance list**
The checks on Linux x64 by which the developer accepted the desktop shell on 2026-12-30, before the NW.js variant was removed ([C_DSH](./desktop-shell.concept.md#C_DSH_03_08)).

**Core server**
The one part of the native core that listens on the network; it holds the MCP endpoint of every window, and everything the application offers over the network is offered by it ([C_DSH](./desktop-shell.concept.md#C_DSH_03_10)).
_Avoid_: backend, web server, second server

**Network client**
A browser on another device of the local network that reaches the core server; planned, not built by the migration. A page it takes from the core is a web variant with no shell operations ([C_DSH](./desktop-shell.concept.md#C_DSH_03_10)).
_Avoid_: mobile client (an application built for a mobile device is another thing), remote window

## Flagged ambiguities

- **Node vs net** — the simulator's "node" is a solver row; agent-facing text says "net" for the electrical set of posts and "post" for a connection point. Existing simulator concepts keep "node".
