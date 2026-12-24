# Definition Editor  {#C_DED}

> **Code:** C_DED
> **Status:** approved
> **Created:** 2026-12-24
> **Updated:** 2026-12-24
> **Author:** main
> **Owner:** project developer
> **Complexity:** high
> **Criticality:** supporting
>
> **Depends on:** [C_EDF](./element-definitions.concept.md) (what is edited), [C_EBL](./behaviour-language.concept.md) (check of the behaviour text), [C_EDI](./canvas-editor.concept.md) (drawing area and its gestures), [C_DOC](./document-model.concept.md) (tabs), [C_UND](./commands-undo.concept.md) (history)
> **Used by:** [C_MXC](./model-exchange.concept.md) (placing the pins of an imported model)
> **Spike:** —
> **Specification:** [SP_DED](./definition-editor.sp.md)
> **Plan:** to be created
>
> A visual editor for element definitions: the symbol and pins are drawn, the parameters are filled in a table, and the behaviour is written as text with a live check. This concept says what the editor covers and how the author tries the element while writing it. Read it before designing the screens of the editor.

## Contents

- [1. Philosophy](#C_DED_01) — one place to make and try an element, and what the editor does not do
- [2. Domain Model](#C_DED_02) — the draft, its four views and its starting points
- [3. Mechanisms](#C_DED_03) — drawing, checking, trying, saving, edge cases
- [4. Integration Points](#C_DED_04) — what it needs and offers
- [5. Design Decisions](#C_DED_DEC) — where the editor opens

## 1. Philosophy  {#C_DED_01}

### 1.1. Core Principle  {#C_DED_01_01}

Making an element is a cycle: draw, describe, try, correct. The editor keeps the whole cycle in one place. The author sees the element as it will look in a circuit and can run it before saving.

### 1.2. Design Constraints  {#C_DED_01_02}

**This concept is:** editing of definitions in the user library and in the open circuit.

**This concept is not:**
- a visual programming tool: the behaviour is text;
- a general drawing program: a symbol is made of lines, curves, filled shapes and texts;
- a replacement for making a subcircuit from a drawn circuit. That command stays, and its result can be opened here to give it a symbol and parameters.

**What exists.** The dialog for subcircuits places pins around a box and sets its size. It has no shapes, parameters or behaviour. The circuit editor has the grid, selection, zoom and history that a symbol editor needs too.

**Rollback.** The editor only produces definitions, and those can also be imported as files. Removing it leaves every definition usable.

## 2. Domain Model  {#C_DED_02}

### 2.1. Key Entities  {#C_DED_02_01}

**Draft** — the definition being edited. It may be incomplete or wrong. It replaces the stored definition only when the author saves it.

| View | Edits | How |
|---|---|---|
| Symbol | shapes, texts, pin places, colours bound to a pin voltage or a state | drawing on the grid |
| Parameters | name, label, unit, default, range or choices, conditions | table |
| Behaviour | equations, sections, script | text with error places |
| Trial | a small circuit with the element | the ordinary circuit editor and scope |

**Starting points:** an empty definition, a copy of a built-in type, a definition from the library or the circuit, a subcircuit, an imported model.

### 2.2. Data Flows  {#C_DED_02_02}

```
starting point ─► draft ─► check ─► symbol, parameters, trial are refreshed
                    ▲                         │
                    └──────── author ◄────────┘
draft without errors ──save──► library or circuit
```

## 3. Mechanisms  {#C_DED_03}

### 3.1. Symbol and pins  {#C_DED_03_01}

A new definition gets a box with its pins, so an element works before anything is drawn. Pins lie on the circuit grid. Pin names are shared by all views: renaming a pin renames it in the behaviour text. Where a pin repeats by a parameter, the author draws one pin and the direction in which it repeats.

A copy of a built-in type starts with its exported drawing. Parts of a built-in symbol that react to the simulation are not in that drawing, and the author binds them again.

### 3.2. Continuous check  {#C_DED_03_02}

The draft is checked after each change with the same check as an import ([C_EDF_03_02](./element-definitions.concept.md#C_EDF_03_02)). An error is shown in the view it belongs to: a line of text, a row of the table, or a pin.

### 3.3. Trial  {#C_DED_03_03}

The trial circuit uses the draft, not the saved definition. The author can keep the trial circuit with measured values as the definition's own check. Circuits that already use the definition do not change until it is saved.

### 3.4. Edge Cases  {#C_DED_03_04}

- **Saving with errors.** The draft can be kept, but it does not replace a working definition.
- **Saving a definition used in the circuit.** The rules for a changed definition apply ([C_EDF_03_05](./element-definitions.concept.md#C_EDF_03_05)); the author sees which elements lose a connection before saving.
- **Built-in type opened.** It is shown read-only, with an offer to copy it.
- **Behaviour that lives in the code.** A copy keeps the symbol and parameters; the author must write the behaviour.
- **The application closes with an unsaved draft.** The draft is restored with the session, as unsaved circuits are.

## 4. Integration Points  {#C_DED_04}

### 4.1. Dependencies  {#C_DED_04_01}

- **[C_EDF](./element-definitions.concept.md)** — the form of a definition and its check.
- **[C_EBL](./behaviour-language.concept.md)** — errors with places, names for completion.
- **[C_EDI](./canvas-editor.concept.md)** — grid, selection, zoom and gestures, shared with the circuit editor.
- **[C_DOC](./document-model.concept.md)** — a tab that holds a draft instead of a circuit.
- **[C_UND](./commands-undo.concept.md)** — a draft has its own history.

### 4.2. API Surface  {#C_DED_04_02}

- **Open** a starting point; **save** to the library or the circuit; **place pins** for an imported model.

## 5. Design Decisions  {#C_DED_DEC}

### DEC_01 — Where does the editor open?  {#C_DED_DEC_01}

> **Status:** resolved
> **Date:** 2026-12-24
> **Decision owner:** developer
> **Level:** concept

**Question:** Is the editor a tab next to the circuits or a dialog over the circuit?

**Options considered:**
| Option | Consequence |
|--------|-------------|
| A — A tab of its own | Room for four views; the author moves freely between the editor and circuits; tabs must learn to hold something other than a circuit |
| B — A dialog | Smaller change; the circuit is covered, and only one definition is open at a time |

**Decision:** A
**Rationale:** The cycle of drawing and trying needs both the element and a circuit in reach.
**Rejected because:** B covers the circuit the author tries the element in.
