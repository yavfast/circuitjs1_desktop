# Element Definitions  {#C_EDF}

> **Code:** C_EDF
> **Status:** approved
> **Created:** 2026-12-24
> **Updated:** 2026-12-24
> **Author:** main
> **Owner:** project developer
> **Complexity:** high
> **Criticality:** core
>
> **Depends on:** [C_ELB](./element-base.concept.md) (element contract), [C_SHM](./shared-models.concept.md) (scope of named models), [C_IOF](./io-framework.concept.md) (circuit files), [C_EIC](./edit-info-contract.concept.md) (parameter dialog), [C_UND](./commands-undo.concept.md) (history), [C_AGA](./agent-api.concept.md) (element catalogue)
> **Used by:** [C_EBL](./behaviour-language.concept.md), [C_DED](./definition-editor.concept.md), [C_MXC](./model-exchange.concept.md)
> **Spike:** [element-definition-format.spike.md](./element-definition-format.spike.md)
> **Specification:** [SP_EDF](./element-definitions.sp.md)
> **Plan:** to be created
>
> An element definition describes one type of circuit element as data: identity, pins, parameters, symbol, behaviour and a check. This concept says what a definition holds, where definitions live, how circuits and files carry them, and how built-in types move out of the code. Read it before any change to how elements are declared, saved or loaded. The language of the behaviour itself is in [C_EBL](./behaviour-language.concept.md).

## Contents

- [1. Philosophy](#C_EDF_01) — why the interface and the logic of an element become data, and the boundary of this concept
- [2. Domain Model](#C_EDF_02) — the parts of a definition and the three places it can live
- [3. Mechanisms](#C_EDF_03) — loading, saving, one source for the interface, moving a built-in type, edge cases
- [4. Integration Points](#C_EDF_04) — what it needs from other concepts and what it offers
- [5. Design Decisions](#C_EDF_DEC) — goal, moved types, foreign definitions, editing; two proposed records from the specification

## 1. Philosophy  {#C_EDF_01}

### 1.1. Core Principle  {#C_EDF_01_01}

Today an element type exists only as code. A new element needs a new release, and a user cannot take an element out of the application or bring one in. The same facts about a type (its pins, parameters and defaults) are also repeated in the dialog, in both file formats and in the catalogue.

An **element definition** states these facts once, as data. The application derives the dialog, the saved form and the catalogue entry from it. Built-in and user-made elements have the same form.

The two halves of a definition are independent:
- **Interface** — how the element looks, connects and is configured. It is the larger half: drawing, saving, dialogs and constructors take about 60 % of the element code, the physics 17 %.
- **Behaviour** — what the element does in the simulation.

A definition with a complete interface may still name a behaviour that lives in the code. So every type has a definition from the start, and types move one by one.

### 1.2. Design Constraints  {#C_EDF_01_02}

**This concept is:** the content of a definition, its places and names, its travel with circuits and files, and the rule for moving built-in types.

**This concept is not:**
- a change of what a circuit file means: existing files load as before;
- a replacement for parts of the application that only look like elements: wires, ground, labels, meters, scopes, texts, audio and file sources (21 of 140 types) stay in the code and get an interface description only. The 11 types with their own mouse handling or live picture, such as switches and logic inputs, stay there too;
- a store or a sharing service: definitions travel as files and inside circuits;
- the editing of definitions, which is [C_DED](./definition-editor.concept.md).

**Invariants:**
- **Nothing outside its own element.** A definition can affect only the simulation and the picture of its own element. The one exception is a script's request that a time step end at a given moment. Equations cannot reach further by their nature. A script runs only in isolation and after the user's confirmation ([C_EBL_03_04](./behaviour-language.concept.md#C_EBL_03_04)).
- **One circuit never changes another.** A definition that arrives with a circuit is visible in that circuit only.
- **Self-contained circuits.** A saved circuit carries every non-built-in definition it uses.
- **Built-in definitions are read-only.** A user changes a copy under another name.

**What exists and why it is not enough.** Four kinds of named models can already be made by users and saved with a circuit: subcircuits, logic tables, and diode and transistor parameters ([C_SHM](./shared-models.concept.md)). Each sets the behaviour of one fixed type. None can declare pins with a symbol and parameters together with new physics. They stay. A definition may refer to them, and a subcircuit is one of its kinds of behaviour.

**Rollback.** Built-in types keep their code version until their equations are accepted, so a type can return to code by changing the behaviour its definition names. Circuits without defined elements are saved as before and do not depend on this concept.

## 2. Domain Model  {#C_EDF_02}

### 2.1. Key Entities  {#C_EDF_02_01}

```
Element definition
 ├─ Identity     name, version, format version, summary, category, origin, licence
 ├─ Interface
 │   ├─ Pins         name, place on the symbol, "may stay unconnected"
 │   ├─ Parameters   name, label, unit, default, allowed range or choices
 │   ├─ Symbol       shapes and texts, coloured by pin voltage or by state
 │   └─ Readings     named quantities for the scope and the information panel
 ├─ Behaviour    exactly one of:  equations │ circuit │ built-in
 └─ Check        a small circuit with expected values (optional)
```

| Behaviour | Meaning | Who writes it |
|---|---|---|
| **equations** | text in the behaviour language, for physics and for clocked logic, with a script where equations are not enough | users, and built-in types that have moved |
| **circuit** | a circuit of other elements, as a subcircuit today | users, and import from SPICE |
| **built-in** | the name of a behaviour in the code | the application only |

**Pins that depend on a parameter.** A gate has as many inputs as its parameter says. A definition can state that a pin repeats by a parameter, and that a pin or parameter is present only under a condition.

**A placed element** holds the definition name, its parameter values, its position and its saved state. It never holds a copy of the definition.

**Places.** A definition lives in one of three:

| Place | Contents | Changed by |
|---|---|---|
| Built-in set | types shipped with the application | a release |
| User library | definitions the user keeps between sessions | the user |
| Circuit | definitions the circuit uses that are not built in | loading, pasting and editing in that circuit |

**Names.** Built-in types and user definitions are named separately: a placed element says whether its type is built in or defined. A later release can therefore add a built-in "Battery" without touching circuits that carry their own "Battery". Between the circuit and the library, the circuit's own definition is used.

### 2.2. Data Flows  {#C_EDF_02_02}

```
definition file ──import──► check ──► user library ──place──► circuit
circuit file ───open──────► check ──► the circuit's own definitions
circuit's definition ──"add to library"──► user library ──export──► definition file
built-in type ──export──► definition file (interface; equations when it has them)
```

## 3. Mechanisms  {#C_EDF_03}

### 3.1. One source for the interface  {#C_EDF_03_01}

The parameter list of a definition drives everything that names a parameter today: the rows of the edit dialog, sliders, defaults, both saved forms and the catalogue for agents. Adding a parameter means adding one entry. This takes over two abstractions already recorded in the audit backlog: one table of element types (BL-A07) and one parameter descriptor (BL-A08).

The first definitions of built-in types are produced by the application itself. It already reports pins, parameters, units, defaults and a drawing for all 140 types. Labels (half are missing) and symbols that change with state or size are completed by hand.

### 3.2. Loading and checking  {#C_EDF_03_02}

> **Criticality:** critical

1. **Read.** The format version is compared first. A newer major version is refused with a message.
2. **Check the interface.** Pin and parameter names are unique, defaults lie in their ranges, and the symbol places every pin.
3. **Check the behaviour.** Equations are read and prepared ([C_EBL_03_01](./behaviour-language.concept.md#C_EBL_03_01)). For a circuit, every type and definition it uses must exist, and it must not contain itself.
4. **Accept or refuse as a whole.** Nothing of a refused definition is used, and it never enters the user library. A circuit keeps the text of its refused definition only to write it back, so that saving loses nothing.

Unknown fields are kept and written back, so a file from a newer minor version survives a round trip.

### 3.3. Saving with a circuit  {#C_EDF_03_03}

Both circuit formats carry the definitions a circuit uses, including those used inside other definitions, each before the first one that needs it. The self-describing format has a place for models already. In the older text format all defined elements share one type number and name their definition, as subcircuits do today. History snapshots use the text format, so Undo restores definitions together with the elements.

### 3.4. Moving a built-in type  {#C_EDF_03_04}

> **Criticality:** critical

A type moves from code to equations only through the **reference comparison**: the same circuits run with both versions, and their voltages, currents and frequencies must agree within a stated tolerance.

| Result | Action |
|---|---|
| Agrees, and the speed is acceptable | the definition names its equations; the code version is removed in a later release |
| Differs because the code version is wrong (shown by an independent solution) | the equations are accepted, and the change is listed in the release notes |
| Differs otherwise, or too slow | the type stays in code |

The spike shows that both outcomes occur: eight circuits agreed within 0.02 % of the signal swing, and on the ninth the code version was the wrong one.

### 3.5. Edge Cases  {#C_EDF_03_05}

- **Missing definition.** An element whose definition is absent is kept with its position, connections and parameter values, drawn as a marked box, and takes no part in the simulation. Saving keeps it unchanged.
- **Refused definition, or a script the user did not allow.** It is treated as missing, with the reason shown.
- **A definition changes while elements use it.** Values of parameters that still exist are kept, new ones take their defaults, removed ones are dropped. Pins are matched by name, and the user is told about connections that are lost.
- **Paste brings a different definition with a used name.** Both are kept: the new one gets a free name, and the pasted elements use it, as with other models ([C_SHM_03_03](./shared-models.concept.md#C_SHM_03_03)).
- **Import into the library under a used name.** The application asks before it replaces a definition.
- **Deleting from the library.** Circuits that use the definition are not affected, since they carry it.
- **Older versions of the application.** They do not know defined elements and skip them. Circuits without defined elements stay readable by them.

## 4. Integration Points  {#C_EDF_04}

### 4.1. Dependencies  {#C_EDF_04_01}

- **[C_SHM](./shared-models.concept.md)** — the scope of named models. The invariant "one circuit never changes another" needs models that belong to a circuit. This is the circuit tier of [C_SHM_03_03](./shared-models.concept.md#C_SHM_03_03); definitions are one more kind of model in it.
- **[C_ELB](./element-base.concept.md)** — a defined element fulfils the same contract as any other element, so the simulator, the editor and the file formats need no special case.
- **[C_EIC](./edit-info-contract.concept.md)** — the dialog is unchanged; its rows are produced from the parameter list.
- **[C_IOF](./io-framework.concept.md)** — the definition section of both circuit formats.
- **[C_UND](./commands-undo.concept.md)** — placing, editing and replacing a definition are ordinary history steps.
- **[C_AGA](./agent-api.concept.md)** — the catalogue lists defined elements next to built-in ones.

### 4.2. API Surface  {#C_EDF_04_02}

- **Library:** list, import, export, add from a circuit, rename, delete.
- **Lookup:** the definition for an element of a given circuit.
- **Check:** a report for a definition without storing it, for the definition editor, for import and for agents.
- **Reference comparison:** two versions of a type over a set of circuits, with a report of differences and speed.

## 5. Design Decisions  {#C_EDF_DEC}

### DEC_01 — How far does the separation go?  {#C_EDF_DEC_01}

> **Status:** resolved
> **Date:** 2026-12-24
> **Decision owner:** developer
> **Level:** concept

**Question:** Do definitions only add user elements, or do the built-in ones move out of the code too?

**Options considered:**
| Option | Consequence |
|--------|-------------|
| A — Both; built-in types move one at a time | One form for all elements; duplicated code goes away; long work with a comparison for each type |
| B — User elements only | Smaller; two ways to declare an element remain |

**Decision:** A
**Rationale:** The request is to separate elements from the code. The built-in kind of behaviour lets every type have a definition at once and move separately.
**Rejected because:** B keeps the duplicated dialog, saving and drawing code.

### DEC_02 — Which circuits get the equations of a moved type?  {#C_EDF_DEC_02}

> **Status:** resolved
> **Date:** 2026-12-24
> **Decision owner:** developer
> **Level:** concept

**Question:** When a built-in type passes the comparison and moves to equations, do existing circuits use the new version?

**Options considered:**
| Option | Consequence |
|--------|-------------|
| A — All circuits | One version of each type; results may change within the tolerance, or where the old version was wrong |
| B — New elements only; old files keep the code version | Old results stay exactly the same; both versions are maintained without end |

**Decision:** A
**Rationale:** The comparison protects results, and only A lets the code version be removed.
**Rejected because:** B keeps two versions of every moved type without end.

### DEC_03 — What happens to definitions that arrive with someone's circuit?  {#C_EDF_DEC_03}

> **Status:** resolved
> **Date:** 2026-12-24
> **Decision owner:** developer
> **Level:** concept

**Question:** Do definitions from an opened circuit enter the user library?

**Options considered:**
| Option | Consequence |
|--------|-------------|
| A — They work in that circuit; the user adds them to the library by a command | The library holds only what the user chose |
| B — They are added automatically | Available everywhere at once; the library fills with foreign elements and name conflicts |

**Decision:** A
**Rationale:** Opening a file should not change the user's own collection.
**Rejected because:** B fills the library with elements the user did not choose.

### DEC_04 — How does a user write or change a definition?  {#C_EDF_DEC_04}

> **Status:** resolved
> **Date:** 2026-12-24
> **Decision owner:** developer
> **Level:** concept

**Question:** Does the application have an editor for definitions?

**Options considered:**
| Option | Consequence |
|--------|-------------|
| A — A text editor in the application with a check and error places | An element can be created without other programs; the symbol is written as text |
| B — Files only, edited elsewhere | Smallest; every correction needs a new import |
| C — A visual editor for pins, parameters and symbol, with text for the behaviour | Most convenient; a large separate part of the interface |

**Decision:** C
**Rationale:** The developer chose the most convenient way to make an element over the smaller text editor that was recommended. The editor is a concept of its own: [C_DED](./definition-editor.concept.md).
**Rejected because:** A leaves the symbol to be written as text; B needs another program and a new import for each correction.

### DEC_05 — Does a circuit keep a definition that was refused?  {#C_EDF_DEC_05}

> **Status:** proposed
> **Date:** 2026-12-24
> **Decision owner:** developer
> **Level:** concept
> **Proposed by:** agent (SpecAuthor), while the specification was written

**Question:** [§3.2](#C_EDF_03_02) step 4 said that nothing is stored from a refused definition. A circuit that is loaded and saved again would then lose the definition and every element of it for good.

**Options considered:**
| Option | Consequence |
|--------|-------------|
| A — The circuit keeps the text of its refused definition, only to write it back. Nothing of it is used, and it never enters the user library | Saving loses nothing; a newer version of the application, or a corrected file, can use it |
| B — Nothing is kept | The concept stays as approved; a save after a load removes the definition from the file |

**Recommendation:** A. Step 4 of [§3.2](#C_EDF_03_02) already reads as A ([SP_EDF_02_02](./element-definitions.sp.md#SP_EDF_02_02)); with B it is taken back.

### DEC_06 — What does an element without a definition keep of its connections?  {#C_EDF_DEC_06}

> **Status:** proposed
> **Date:** 2026-12-24
> **Decision owner:** developer
> **Level:** concept
> **Proposed by:** agent (SpecAuthor), while the specification was written

**Question:** [§3.5](#C_EDF_03_05) says that an element whose definition is absent is kept with its position, connections and parameter values. Without the definition its posts cannot be computed.

**Options considered:**
| Option | Consequence |
|--------|-------------|
| A — The element has no posts while its definition is absent. The wires around it keep their own ends and connect again when the definition returns | Records stay as they are; the circuit is open at that place meanwhile, and the connectivity report says so |
| B — The places of the posts are written in every record of a defined element | Connections are shown without the definition; every record grows, and stored places can disagree with the layout |

**Recommendation:** A, as [SP_EDF_DEC_05](./element-definitions.sp.md#SP_EDF_DEC_05) has it: "connections" then means the wires, which stay where they are.
