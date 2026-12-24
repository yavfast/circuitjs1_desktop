# Definition Editor — Specification  {#SP_DED}

> **Code:** SP_DED
> **Status:** draft
> **Created:** 2026-12-24
> **Updated:** 2026-12-24
>
> **Concept:** [C_DED](./definition-editor.concept.md)
> **Depends on:** [SP_EDF](./element-definitions.sp.md) (the definition document, its check, the library, replacing a definition), [SP_EBL](./behaviour-language.sp.md) (issues with places, names, consent), [SP_DOC](./document-model.sp.md) (documents, session), [SP_TAB](./ui-tabs.sp.md) (tab strip), [SP_EDI](./canvas-editor.sp.md) (canvas, grid, gestures), [SP_UND](./commands-undo.sp.md) (history), [SP_SHM](./shared-models.sp.md) (tiers, transfer, naming), [SP_DSP](./dialog-specialized.sp.md) (the subcircuit dialog), [SP_AGA](./agent-api.sp.md) (document handles)
> **Used by:** [SP_MXC](./model-exchange.sp.md)
> **Plan:** to be created
>
> Defines the editor of element definitions: the editor document that holds a draft and its trial circuit, the four views and their gestures, the continuous check and where each issue is shown, the trial that follows the draft, saving to the library or to a circuit, and what survives a restart. Read it before planning or writing any screen of the editor.

## Contents

- [01. Data Structures](#SP_DED_01) — editor document, draft, target, starting point, history, symbol items, stored draft
- [02. Contracts](#SP_DED_02) — open, change, check, the four views, renaming, trial, save, close and restore, library dialog, changes to other specifications
- [03. Validation Rules](#SP_DED_03) — refusals, limits, who writes what
- [04. State Transitions](#SP_DED_04) — draft, trial definition, editor document
- [05. Verification Criteria](#SP_DED_05) — functional, invariants, integration, edge cases
- [06. Reversibility](#SP_DED_06) — rollback
- [07. Design Decisions](#SP_DED_DEC) — six decisions of this specification

## 01. Data Structures  {#SP_DED_01}

> Implements: [C_DED_02](./definition-editor.concept.md#C_DED_02)

### 01_01. Editor document  {#SP_DED_01_01}

An editor document is a document ([SP_DOC_01_01](./document-model.sp.md#SP_DOC_01_01)) with one more field.

| Field | Type | Required | Default | Constraints | Description |
|-------|------|----------|---------|-------------|-------------|
| draft | Draft | no | absent | set when the document is created, never added to or removed from a living document | Present: the document is an editor document, and its circuit is the **trial circuit** of the draft |

Invariants:
- **One kind for life.** A circuit document never becomes an editor document, and the reverse.
- **The circuit is only a trial.** The trial circuit is never the thing the editor saves. Save writes the draft ([§02_10](#SP_DED_02_10)).
- **The trial definition is the document's own.** The tier of the document's own definitions ([SP_SHM_01_05](./shared-models.sp.md#SP_SHM_01_05)) holds at most one entry written by the editor: the trial definition ([§02_09](#SP_DED_02_09)). The library is never changed by editing.
- **One editor per definition.** No two editor documents have the same target place and name ([§01_03](#SP_DED_01_03)), unless the name is empty.

### 01_02. Draft  {#SP_DED_01_02}

| Field | Type | Required | Default | Constraints | Description |
|-------|------|----------|---------|-------------|-------------|
| document | DefinitionDocument | yes | — | a JSON object; may fail the check | The definition being edited ([SP_EDF_01_01](./element-definitions.sp.md#SP_EDF_01_01)) |
| target | Target | yes | — | [§01_03](#SP_DED_01_03) | Where Save writes |
| baseline | string | no | absent | canonical text | The definition as it was opened or last saved; absent for a definition that was never stored |
| report | DefinitionReport | yes | — | of the last check of `document` | [SP_EDF_01_14](./element-definitions.sp.md#SP_EDF_01_14) |
| checkedText | string | yes | — | canonical text | The text `report` belongs to; the report is **current** when it equals the canonical text of `document` |
| trialText | string | no | absent | canonical text of a definition that passed the check | The trial definition now in the trial circuit |
| trialAllowed | bool | yes | [§02_09](#SP_DED_02_09) | — | A script of the draft may run in the trial circuit |
| history | DraftHistory | yes | empty | [§01_05](#SP_DED_01_05) | — |
| view | `"symbol"` \| `"parameters"` \| `"behaviour"` \| `"trial"` | yes | `symbol` | — | The view shown |
| selection | item references | yes | empty | items of `document.pins` and `document.symbol` | Selection of the Symbol view |
| preview | PreviewValues | yes | defaults | [§01_06](#SP_DED_01_06) | Values the Symbol view draws with |
| readOnly | bool | yes | false | true for a built-in definition | No change is accepted ([§02_12](#SP_DED_02_12)) |
| notes | `{pin: PinName, text: string}[]` | no | `[]` | at most 256; `text` at most 200 chars | Remarks of an import about pins ([§02_13](#SP_DED_02_13)); shown, never saved in the definition |

Invariants:
- **Modified.** The draft is modified when the canonical text of `document` differs from `baseline`, or `baseline` is absent and any field differs from the starting document. The document's modified state ([SP_DOC_01_03](./document-model.sp.md#SP_DOC_01_03)) is this value; changes of the trial circuit do not set it.
- **Structured.** `document` is always a JSON object of the definition form. Text that is not such an object is refused at the door ([§02_01](#SP_DED_02_01)) and never becomes a draft.
- **Unknown fields.** Fields the editor does not show are kept and written back unchanged ([SP_EDF_01_01](./element-definitions.sp.md#SP_EDF_01_01)).

### 01_03. Target  {#SP_DED_01_03}

| Field | Type | Required | Constraints | Description |
|-------|------|----------|-------------|-------------|
| place | `"library"` \| `"circuit"` \| `"none"` | yes | — | `none`: Save asks for a place |
| document | DocumentHandle | `circuit`: yes | an open circuit document | The circuit whose own definition is edited |
| name | DefinitionName | no | — | The name under which the definition is stored in the place; absent until the first save |

- **The target circuit closes.** `place` becomes `none`. The draft is kept.
- **The stored name and the draft's name may differ.** Save under another `document.name` is a rename in the place ([§02_10](#SP_DED_02_10)).

### 01_04. Starting point  {#SP_DED_01_04}

| Kind | Input | Draft document | Target | Baseline |
|------|-------|----------------|--------|----------|
| `empty` | — | [§02_01](#SP_DED_02_01) "Empty definition" | `none` | absent |
| `library` | name | the library entry | library, name | its canonical text |
| `circuit` | document, name | the document's own definition, a refused entry too | circuit, document, name | its canonical text |
| `builtin` | type | the exported definition ([SP_EDF_02_05](./element-definitions.sp.md#SP_EDF_02_05)) | `none` | absent; `readOnly` = true |
| `copy` | a definition document, a free name | the document under the new name | `none` | absent |
| `subcircuit` | subcircuit model name, the place that holds it | [§02_01](#SP_DED_02_01) "From a subcircuit" | `none` | absent |
| `imported` | definition document, notes | the document as given | library, no name | absent |

### 01_05. DraftHistory  {#SP_DED_01_05}

| Field | Type | Constraints | Description |
|-------|------|-------------|-------------|
| undo, redo | Entry[] | each at most 150, oldest dropped first | As the stacks of a circuit ([SP_UND_01_02](./commands-undo.sp.md#SP_UND_01_02)) |
| Entry.text | string | canonical text of the draft document before the change | — |
| Entry.view | view name | — | The view the change was made in; Undo shows it |
| Entry.selection | item references | — | Selection before the change |
| Entry.label | string | English, at most 40 chars | For the Undo and Redo menu labels ("Undo move pin") |

- **One entry per change.** One accepted DraftChange ([§02_02](#SP_DED_02_02)) is one entry. A drag is one entry, pushed when the button is released and only if something changed. Typing in one text field is one entry until 1 s passes without a key, the field loses the focus, or another change is made.
- **Not stored.** The history lives while the editor document is open and is not written to the session.

### 01_06. Symbol items and preview values  {#SP_DED_01_06}

The Symbol view edits two kinds of items: the pins and the shapes of the draft document. An item reference is `{list: "pins" | "symbol", index: int}`.

PreviewValues — what the Symbol view draws with, never saved in the definition:

| Field | Type | Default | Description |
|-------|------|---------|-------------|
| parameters | map name → value | the defaults | Values of the parameters |
| readings, state | map name → number | 0, and the initial value of a state variable | Values for shapes that name readings or state |
| pinVolts | map pin identifier → volts | 0 | For colours bound to a pin |
| length | cells | `layout.length` | Distance between the two points in an `axis` layout |

Snap steps, in cells of the circuit grid:

| What | Step | With the fine modifier held |
|------|------|-----------------------------|
| A pin | 1 | 1 |
| A point, centre or radius of a shape | 0.25 | 0.0625 |
| An angle of an arc | 15° | 1° |

A coordinate is **locked** when its value in the document is an expression that is neither a number nor the repetition form the editor writes itself, `<number> + (i - 1) * <number>`.

### 01_07. Stored draft  {#SP_DED_01_07}

The part of a session entry ([SP_DOC_02_04](./document-model.sp.md#SP_DOC_02_04)) that makes it an editor document.

| Field | Type | Required | Description |
|-------|------|----------|-------------|
| document | string | yes | The draft document as text |
| target | `{place, name?, title?}` | yes | A `circuit` target is stored with the title of its document, for the message of [§02_11](#SP_DED_02_11) |
| baseline | string | no | — |
| view | view name | yes | — |
| readOnly | bool | no | — |
| notes | as in the draft | no | — |

The trial circuit is the `data` of the same session entry, written as for any document; it carries the trial definition as the document's own.

## 02. Contracts  {#SP_DED_02}

> Implements: [C_DED_03](./definition-editor.concept.md#C_DED_03), [C_DED_04](./definition-editor.concept.md#C_DED_04)

### 02_01. openEditor  {#SP_DED_02_01}

Purpose: show a definition in an editor tab.

Input: a starting point ([§01_04](#SP_DED_01_04)). Output: the editor document, active.

Errors:
| Code | Condition | Guidance |
|------|-----------|----------|
| unknown_definition | The named definition, type or subcircuit does not exist in the place | — |
| not_json | The given text is not a JSON object, or has no definition format gate (`not_json`, `format_unknown`, `version_newer` of [SP_EDF_03_01](./element-definitions.sp.md#SP_EDF_03_01)) | The message of that issue; no tab opens |
| not_supported | The subcircuit holds an inner element that cannot be inside a definition | The message names the element type |

Processing logic:

    FUNCTION openEditor(start):
        IF an editor document has the same target place and name: activate it; RETURN it
        build the draft document, target and baseline from the starting point (§01_04)
        doc ← createDocument with the draft                    # SP_DOC_02_01; the circuit is empty
        copy into doc what the definition depends on            # SP_SHM_02_07: definitions and models its circuit behaviour names
        check the draft (§02_03)                                # sets report; a passing draft becomes the trial definition (§02_09)
        setActiveDocument(doc); view ← symbol
        RETURN doc

- **Empty definition.** `schema` 1.0; `name` empty; `summary` empty; `layout` `{kind: "box"}`; two pins `a` on side `W` and `b` on side `E`, both at `pos` 0; no parameters; `behaviour` `{kind: "equations", text: ""}`. It fails the check only for the missing name and summary, so the element works once those are filled in.
- **From a subcircuit.** `name` and pins come from the subcircuit model: pin names, sides and positions as its box has them, `layout` `box` with its size. `behaviour` is `circuit`, with one Inner per inner element and nets named after the model's nodes. `summary` is the model name. No parameters.
- **Copy.** The new name is the old one with the free suffix `-2`, `-3`, … among the library and the built-in names ([SP_SHM_02_08](./shared-models.sp.md#SP_SHM_02_08)). A BuiltinPart is left out. A `builtin` behaviour becomes `{kind: "equations", text: ""}`, and the editor says once: "The behaviour of this type is part of the application. Write the behaviour of the copy." Shapes of the source are copied as they are; a part the source drew from the code is not in the exported drawing ([C_DED_03_01](./definition-editor.concept.md#C_DED_03_01)).
- **Already open.** Opening the same stored definition again shows its tab; a second draft of one stored definition cannot exist.

### 02_02. changeDraft  {#SP_DED_02_02}

> **Criticality:** critical

Purpose: the one way the draft document changes. Every gesture, table cell and text field of the editor ends in one DraftChange.

| Change | Input | Effect on the draft document |
|--------|-------|------------------------------|
| set | field path, value | The field gets the value; an absent value removes an optional field |
| insert | list path, index, item | — |
| remove | list path, indexes | — |
| move | list path, from, to | List order: dialog order for parameters, drawing order for shapes, post order for pins |
| rename | `pin` \| `parameter` \| `reading` \| `let`, old, new | [§02_08](#SP_DED_02_08) |
| editText | field path, range, text | A text field changes; joins the open history entry of that field ([§01_05](#SP_DED_01_05)) |
| replace | definition document | The whole document; used by "Load from file" inside an editor |

Processing logic:

    FUNCTION changeDraft(change):
        IF draft.readOnly: refuse read_only
        before ← canonical text of draft.document
        apply the change
        IF canonical text unchanged: RETURN
        push or extend a history entry (before, view, selection, label); clear redo
        schedule the check (§02_03)
        refresh the modified state, the tab title and the views

- A change is never refused because it makes the draft wrong; the check reports it. It is refused only when it cannot be applied at all: `read_only`, `unknown_path` for a path that does not exist, `not_json` for a value that is not JSON.
- `replace` keeps the target and the baseline, so loading a file over a draft can be undone and saved as a new version of the same definition. When the new document holds a script and is not allowed ([SP_EBL_02_09](./behaviour-language.sp.md#SP_EBL_02_09)), the change sets `trialAllowed` to false, so the trial asks before that script runs ([§02_09](#SP_DED_02_09)). An undo of the change restores the earlier value.

### 02_03. Continuous check and issue places  {#SP_DED_02_03}

> **Criticality:** important

Purpose: the author always sees whether the draft can be used, and where it cannot.

    FUNCTION check():
        draft.report ← checkDefinition(draft.document, place = this editor document)      # SP_EDF_02_01; place = "builtin" for a read-only built-in draft
        draft.checkedText ← canonical text of draft.document
        show the issues at their places (table below)
        IF draft.report.ok AND NOT draft.readOnly: syncTrial()                            # §02_09; a built-in draft has no trial definition

- **When.** At once after every change except `editText`; 400 ms after the last `editText`; and before a view change, a save, an export and a trial run, whenever the report is not current.
- **Place of the check.** Names of inner types and models are looked up from the editor document: its own tier first, then the session ([SP_EDF_02_03](./element-definitions.sp.md#SP_EDF_02_03)). The same lookup applies when the definition is saved to a circuit that holds what it depends on.

Where an issue is shown, by the path in its `at`:

| Path begins with | View | Marked item |
|------------------|------|-------------|
| `name`, `summary` | header strip | the field |
| `version`, `description`, `category`, `origin`, `idPrefix` | Parameters | the field in the Details block |
| `pins[k]` | Symbol | pin *k* on the drawing and in the item list |
| `layout`, `symbol[k]` | Symbol | the layout panel; shape *k* on the drawing and in the item list |
| `parameters[k]`, `readings[k]` | Parameters | row *k* and the cell of the named field |
| `behaviour.text` | Behaviour | the line and column of the issue |
| `behaviour.elements[k]` | Behaviour | row *k* of the inner element table |
| `check` | Trial | the case in the list of kept cases |
| anything else, or no path | header strip | the issue list |

- The header strip always shows the state of the draft: "No problems", or the counts of errors and warnings; pressing it lists every issue, and choosing one shows its view and item.
- Each view tab shows the number of errors placed in it.
- An issue text is the `message` of the report with its fix hint. The editor adds no checks of its own, so a draft the editor calls good is good for every reader.

### 02_04. Editor tab and header strip  {#SP_DED_02_04}

- **Tab.** An editor document has a tab like any document ([SP_TAB](./ui-tabs.sp.md)). Its title is the draft's `name`, or "New element" while the name is empty, with the mark of an editor before it and the modified mark of circuits after it. The status mark of the tab is that of the trial circuit.
- **Header strip.** Below the tab strip: the fields `name` and `summary`, the check state, the target ("Library", "Circuit: <title>" or "Not saved"), and the commands Save and Save as. Then the four view tabs.
- **Views.** Symbol, Parameters and Behaviour fill the circuit area in place of the canvas. Trial shows the ordinary canvas with the trial circuit, its scopes, sliders and toolbar. The simulation of the trial circuit keeps running while another view is shown, as a circuit in the visible tab does.
- **Commands of the application in an editor tab.** Save and Save as act on the draft ([§02_10](#SP_DED_02_10)). The export commands of a circuit write the trial circuit, with the trial definition in it. A command that replaces the content of a document (new circuit, open file, open example) opens a new circuit tab. Undo and Redo follow [§02_09](#SP_DED_02_09) "History".
- **Settings shared with circuits.** Zoom, pan, grid display, the colour settings and the language are those of the application. No colour of the editor is fixed outside the colour settings.

### 02_05. Symbol view  {#SP_DED_02_05}

> **Criticality:** important

Purpose: place the pins and draw the shapes on the circuit grid, seeing the element as a circuit will show it.

**What is drawn.** The element at the preview values ([§01_06](#SP_DED_01_06)), pointing right, with the drawing rules of a placed element ([SP_EDF_02_07](./element-definitions.sp.md#SP_EDF_02_07)): posts, shapes in list order, the box and its labels in a `box` layout. The grid of cells is shown under it; the frame origins `start`, `end` and `body` are marked in an `axis` layout. A pin or shape whose expressions cannot be evaluated at the preview values is not drawn; it is marked in the item list. Zoom and pan are the gestures of the circuit canvas ([SP_EDI](./canvas-editor.sp.md)).

**Panels.** Tool strip; item list (pins, then shapes in drawing order); properties of the selection; layout panel (`kind`, `length` or `width` and `height`, the `let` list); preview panel (PreviewValues).

| Tool | Gesture | Result |
|------|---------|--------|
| Select | click; click with the add modifier; drag over empty space | Selection of one, of several, by rectangle |
| Select | drag a selected item | Moves every selected item by the same whole steps |
| Select | drag a handle of a selected shape | Moves one point, the radius, or an end angle |
| Select | double click on a segment of a `line` or `polygon`; remove key on a handle | Adds a point there; removes the point, within the point limits of the kind |
| Pin | click on a cell (`axis`), on a side of the box (`box`) | A pin there, named with the first free name of `p1`, `p2`, … |
| Lead | drag from a pin to a point | A `lead` of that pin; its frame is the one the pin is placed in |
| Line, Polygon | click point by point; double click or the confirm key ends | `line`, `polygon` |
| Circle, Arc | drag from the centre | `circle`; `arc` from 0° to 180°, changed by its handles |
| Curve | drag from start to end | `curve` with the control points at thirds of the way |
| Text, Value | click | `text` at the point; `value` (one per definition is offered) |
| Dots | drag a rectangle | `grid` with `cols` and `rows` that fill it; its `source` is chosen in the properties |

- **New shapes** get the frame `body` in an `axis` layout unless the tool says otherwise, and the element colour.
- **Frame change.** Changing the frame of a shape in the properties rewrites its numeric coordinates so that it stays where it is at the preview length.
- **Properties.** Every field of the selected pin or shape ([SP_EDF_01_03](./element-definitions.sp.md#SP_EDF_01_03), [SP_EDF_01_07](./element-definitions.sp.md#SP_EDF_01_07)) is a field of the panel. A coordinate, size, `when` and `repeat` accept a number or an expression. A colour is one of: element colour; voltage of a pin, chosen from the pins; fixed colour with a picker, each component also as an expression. This panel is where a shape is bound to a parameter, a reading or a state variable.
- **Locked coordinates.** A locked coordinate ([§01_06](#SP_DED_01_06)) does not follow a drag; the item moves only along its free coordinates, its handle is drawn as locked, and the properties panel edits the expression.
- **Repeated pin.** A pin whose `repeat` is set shows every instance at the preview values and one more handle on its second instance. Dragging that handle by whole cells sets the step: the place of the pin becomes `<first> + (i - 1) * <step>` in each coordinate (`pos` in a `box` layout). While `repeat` evaluates to less than 2 the handle is shown beside the pin.
- **Preview.** The handle of point 2 changes `preview.length` only, so the author sees how the symbol stretches. The preview panel sets parameter values, readings, state variables and pin voltages for the drawing. "Reset preview" returns the defaults.
- **Order.** "Forward" and "Backward" move the selected shapes in the list. Pins are reordered in the item list; the item list states that pin order is post order.
- **Copy and paste.** Copy, cut, paste and duplicate act on the selected pins and shapes. The editor clipboard is held by the session in memory, apart from the circuit clipboard, so items can be moved between editor tabs. A pasted pin whose name is taken gets the first free name with a number suffix. A pasted item lands one cell down and right of its source.
- **Layout kind change.** Changing `kind` asks once, then: pins keep their names and get default places of the new layout in order (`axis`: the first at `start`, the second at `end`, the rest in a column below `body`; `box`: alternately on `W` and `E`); shapes keep their coordinates with the default frame of the new layout.

### 02_06. Parameters view  {#SP_DED_02_06}

- **Details block.** `version`, `category`, `idPrefix`, `description`, `origin.author`, `origin.source`, `origin.licence`.
- **Parameter table.** One row per parameter, in list order; columns `name`, `label`, `kind`, `unit`, `default`, `min`, `max`. A row opens to show the rest: `integer`, `choices` as a small table, `slider`, `adjustable`, `multiline`, `when`, `description`. Cells that the kind does not allow are disabled, and changing the kind removes the fields the new kind does not allow.
- **Adding.** A new parameter is `{name: <first free of p1, p2, …>, kind: "number", default: 0}`.
- **Order.** Rows are moved by dragging. The table shows the row number each parameter has in the element dialog ([SP_EDF_01_04](./element-definitions.sp.md#SP_EDF_01_04) "Row number").
- **Changing a name** in the table is a `rename` change ([§02_08](#SP_DED_02_08)).
- **Reading table.** `name`, `label`, `unit`, and for a `circuit` behaviour `source` chosen from the inner elements and the three quantities.
- **Values as text.** A `quantity` default is typed and shown with unit prefixes ("4.7k"), as in an element dialog.

### 02_07. Behaviour view  {#SP_DED_02_07}

- **Kind.** A switch between `equations` and `circuit`. Switching asks before it discards a non-empty text or a non-empty inner list; the discarded part returns with Undo.
- **`equations`.** A plain text field with line numbers, the same fixed-width font as other code fields of the application, and marks at the issues of the check: the line is marked, the span from the issue's column to the end of its token is underlined, and the message is shown on hover and in a list under the text. Choosing an issue of the list puts the caret at its place.
- **Names.** A side list shows the names the text may use: pin identifiers, parameters, readings, `let` names, the declared state variables and arrays of the last passing check, the functions and system names of the language ([SP_EBL_01_01](./behaviour-language.sp.md#SP_EBL_01_01), [SP_EBL_01_04](./behaviour-language.sp.md#SP_EBL_01_04)). Choosing a name inserts it at the caret. While typing an identifier, the names that begin with the typed letters are offered.
- **Script.** When the text holds a script section, the view states: "This definition holds a script. A script runs only in circuits where the user allowed it."
- **`circuit`.** A table of the inner elements: `id`, `type`, the net of each pin, and the properties. A property cell accepts a value or an expression of the definition's parameters ([SP_EDF_01_09](./element-definitions.sp.md#SP_EDF_01_09)); this is how a subcircuit gets parameters. Rows can be added, removed and reordered. The inner circuit is not drawn here: a circuit drawn on the canvas becomes a `circuit` behaviour through the existing command that makes a subcircuit, and "Take from a subcircuit" replaces the inner list with that of a subcircuit model the user picks.
- **No visual programming.** The view offers no blocks or wires for equations ([C_DED_01_02](./definition-editor.concept.md#C_DED_01_02)).

### 02_08. Renaming  {#SP_DED_02_08}

> **Criticality:** important

Purpose: a name is shared by all views; changing it in one place changes it everywhere, in one history entry.

    FUNCTION rename(kind, old, new):
        IF new = old: RETURN
        set the name in its own field (pin name or id, parameter name, reading name, let name)
        FOR every interface expression of the document: replace the identifier token old by new
        IF behaviour.kind = equations: behaviour.text ← renameInText(text, old, new)     # SP_EBL: identifier tokens outside comments
        IF behaviour.kind = circuit: rename the net old in every inner element (kind = pin); rename in every {expr}
        templates of text and value shapes: {old} → {new}
        check.cases: keys of parameters and names of expected readings
        fields that name the entity directly: lead.pin, colour.pin, line.current, grid.source, reading keys of the preview

- **Pins.** The expressions and the behaviour use the pin's `id`. Changing `name` changes `id` with it while they were equal and the new name is an Identifier; otherwise only `name` changes and nothing else is rewritten.
- **Exact by construction.** Pins, parameters, readings, `let` names and the names a text declares share one namespace ([SP_EBL_01_03](./behaviour-language.sp.md#SP_EBL_01_03)), so a token equal to the old name can mean nothing else. The rewrite works on tokens and therefore also on a text that does not parse.
- **A taken or invalid new name** is applied as typed and reported by the check (`name_repeated`, `name_invalid`); the rewrite of other places is then skipped, so Undo and a corrected name lose nothing.

### 02_09. Trial  {#SP_DED_02_09}

> **Criticality:** critical

Purpose: the trial circuit always runs the newest version of the draft that can run, and nothing outside the editor document changes.

    FUNCTION syncTrial():                        # called by check() when the report is ok
        text ← canonical text of draft.document
        IF text = draft.trialText: RETURN
        IF the trial name (name inside trialText) differs from document.name:
            rename the document's own entry and its elements to the new name       # SP_SHM_02_08
        replaceDefinition(this document, document.name, draft.document, history = false)   # SP_EDF_02_06
        draft.trialText ← text
        IF the trial circuit holds no element at all: place one element of the type at the centre of the view, default values
        show the changes of the replacement in the Trial view (quietly, as a line of text)

- **While the draft has errors** the trial circuit keeps the last trial definition. The Trial view says: "The trial uses the last version without errors."
- **Before the first passing check** there is no trial definition, and the type is not offered for placing.
- **Placing.** The add menu of the editor document offers the draft's type first; all other types and definitions are offered as in a circuit.
- **Other circuits.** No open circuit, and no library entry, changes until Save ([C_DED_03_03](./definition-editor.concept.md#C_DED_03_03)).
- **History.** Undo and Redo act on the trial circuit while the Trial view is shown, and on the draft in the other three views; the menu labels follow. A trial sync is not a history step of the circuit. After an undo or a redo of the trial circuit the trial definition is applied again, because a history snapshot carries the definitions of its time ([SP_EDF_01_13](./element-definitions.sp.md#SP_EDF_01_13)).
- **Script in the trial.** `trialAllowed` starts true when the starting definition holds no script or is allowed ([SP_EBL_02_09](./behaviour-language.sp.md#SP_EBL_02_09)), and for a draft without a baseline that started without a script. A `replace` change that brings a script which is not allowed sets it to false ([§02_02](#SP_DED_02_02)). After a restore it is true only when the draft holds no script or the draft document is allowed ([§02_11](#SP_DED_02_11)). While it is false the Trial view shows, in place of running the script: "This definition came with a script. Allow it in this trial?" with the origin fields and a way to read the text. "Allow" sets `trialAllowed` for this editor document only and writes nothing to the consent store. While `trialAllowed` is true the trial definition counts as allowed inside this editor document, whatever its digest, so the author's own edits of the text need no new answer.
- **Keeping a check case.** "Keep as check" makes one case of `check.cases` ([SP_EDF_01_10](./element-definitions.sp.md#SP_EDF_01_10)) from the trial circuit as it stands: its elements with their values, wires merged into nets, the element under test as `self` with its parameter values; `span` = the simulated time now; `maxStep` = the circuit's largest time step; `expect` = the voltage of every net that carries a label, and every reading of the element, each with the tolerance 1 % of its magnitude and at least 1 µV, 1 µA or the same floor in its own unit. The case is listed in the Trial view with its name, expected values and tolerances, all editable.
- **Refusals of "Keep as check".** `trial_not_one` when the trial circuit holds no element of the type or more than one; `trial_too_large` over 50 elements; `not_supported` naming an element type that cannot be an inner element; `trial_not_run` at time 0; `trial_no_values` when there is neither a labelled net nor a reading.
- **Running the cases.** "Run checks" calls `runCheck` ([SP_EDF_02_01](./element-definitions.sp.md#SP_EDF_02_01)) on the current draft and shows pass or fail with the measured values for each case.

### 02_10. Save  {#SP_DED_02_10}

> **Criticality:** critical

Purpose: the draft replaces the stored definition, and the author sees the consequences first.

Input: `as`: `{place, document?, name?}` for Save as, absent for Save. Output: the stored name.

Errors:
| Code | Condition | Guidance |
|------|-----------|----------|
| draft_has_errors | The report is not `ok` | "The draft has errors and was not saved. It stays open and is kept with the session." The issue list is shown |
| read_only | A built-in definition | The copy command is offered |
| cancelled | The user answered no to a question below | Nothing changes: every question is asked before the first write |
| name_taken, storage_failed, invalid_definition | From the library or the circuit operation | As there; nothing changes |

Processing logic:

    FUNCTION save(as):
        IF draft.readOnly: FAIL read_only
        check() if the report is not current; IF NOT report.ok: FAIL draft_has_errors
        IF as given: target ← as   ELSE IF target.place = none: ask for the place and FAIL cancelled if none is given
        new ← document.name; old ← target.name
        own ← the draft's own behaviour text holds a script; inner ← the definitions the draft uses that have the status not_allowed
        IF (own AND NOT draft.trialAllowed) OR inner is not empty:
            raise the consent question for the draft and inner                   # SP_EBL_02_09; "Not now" → FAIL cancelled; "Allow" writes nothing yet
        CASE target.place:
          library:
            IF old absent or old ≠ new: IF new is in the library: ask "A definition named <new> already exists. Replace it?"
            ELSE IF the library entry differs from baseline: ask "The library's definition changed since you opened it. Replace it?"
            IF old given and old ≠ new: ask "Keep the old definition <old> too?" and remember the answer
            import the draft into the library with replace, from = this editor document   # SP_EDF_02_04: its dependencies come with it
            on the answer no: library delete old
          circuit:
            cur ← old when given, else new
            IF cur ≠ new AND the circuit's own definitions hold new: FAIL name_taken
            changes ← replaceDefinition(target document, cur, draft, dryRun = true)
            IF changes hold connection_lost, value_dropped, slider_removed or plot_removed:
                show them as a list, each with its element, and ask "Save and apply these changes?"   # no → FAIL cancelled
            replaceDefinition(target document, cur, draft)                       # the rename and the replacement are one history step of that circuit
        IF own: allow(draft.document); draft.trialAllowed ← true                 # SP_EBL_02_09; the only write of the consent store, after the definition is stored
        allow each definition of inner
        baseline ← canonical text; target.name ← new
        refresh the modified state and the tab title

- **Order.** Every question comes before the first write, the consent question included: its answer "Allow" is remembered and written to the consent store only after the definition is stored. A no to any question fails with `cancelled`, and so does `name_taken`, with nothing changed. The dry run reads the circuit under the name its elements use now, and the replacement that follows gives them the new name in the same history step ([SP_EDF_02_06](./element-definitions.sp.md#SP_EDF_02_06)).
- **Consent on a save.** A save allows the script of the draft's own behaviour text; a draft with a `circuit` behaviour has no script of its own and gets no consent record. When the draft's text holds a script and `trialAllowed` is false — a script that came with the definition or with a loaded file and that the user has not allowed — or when a definition the draft uses is `not_allowed`, the save first raises the consent question of [SP_EBL_02_09](./behaviour-language.sp.md#SP_EBL_02_09) for the draft and those definitions; "Not now" cancels the save.
- **Before the question about lost connections** the editor can show the target circuit with the affected elements selected ("Show in the circuit"), then returns to the question.
- **Save as into a circuit** offers the open circuit documents. The definition is stored as that circuit's own with what it depends on. When the circuit already has its own definition of that name, the save is a replacement with the preview above.
- **Save to the library never changes an open circuit**: before the entry is replaced, every open document that uses it gets it as its own ([SP_EDF_02_04](./element-definitions.sp.md#SP_EDF_02_04)).
- **A draft with errors is not lost.** It stays in its tab and in the session ([§02_11](#SP_DED_02_11)); "Save to file" of the editor writes any draft as a definition file, with a warning when it has errors, because such a file will be refused by an import.
- **Load from file** inside an editor replaces the draft document by a `replace` change after the door check of [§02_01](#SP_DED_02_01).

### 02_11. Closing and restoring  {#SP_DED_02_11}

- **Session.** An editor document is written to the session as any document, with the StoredDraft ([§01_07](#SP_DED_01_07)) beside its circuit. The draft is written on the same debounce as the circuits.
- **Restore.** A session entry with a stored draft becomes an editor document: the trial circuit is read first, then the draft; the check runs; `trialText` is the canonical text of the document's own definition of the trial name; `trialAllowed` is true when the draft holds no script or the draft document is allowed ([SP_EBL_02_09](./behaviour-language.sp.md#SP_EBL_02_09)), and false otherwise, because the allowance of a trial is not stored. A `circuit` target is matched to the restored document with the stored title; without a match the target is `none`, and the editor says once: "The circuit <title> is not open. Save will ask where to store the definition."
- **Closing the tab.** As for a circuit tab ([SP_DOC_02_03](./document-model.sp.md#SP_DOC_02_03)): the entry, with its stored draft, goes to the list of closed tabs and returns with "reopen closed tab". No question is asked.
- **Closing the application.** The unload question counts a modified draft as a modified document.
- **A stored draft that cannot be read** (not a JSON object) is restored as a circuit document holding the trial circuit, and the unreadable text is offered once as a file to save.

### 02_12. Built-in definitions  {#SP_DED_02_12}

- A built-in type is opened read-only: every field is shown, none accepts a change, and the header strip says "Built-in type. Make a copy to change it." with the command "Copy".
- The Behaviour view of a `builtin` behaviour shows: "The behaviour of this type is part of the application."
- The draft is checked with the place `"builtin"`, where a `builtin` behaviour is valid ([SP_EDF_02_01](./element-definitions.sp.md#SP_EDF_02_01)), and it has no trial definition.
- The Trial view works: the trial circuit starts with one element of the built-in type itself, and the add menu offers that type first.
- "Copy" opens the `copy` starting point ([§02_01](#SP_DED_02_01)) in a new editor tab.

### 02_13. Entry points and the library dialog  {#SP_DED_02_13}

| Command | Where | Opens |
|---------|-------|-------|
| New element definition | the menu that holds the subcircuit commands | `empty` |
| Edit definition | context menu of a defined element or of a placeholder | `circuit` when the definition is the circuit's own, `library` when it resolves to the library |
| Show definition | context menu of a built-in element | `builtin` |
| Open in the definition editor | the subcircuit dialog ([SP_DSP](./dialog-specialized.sp.md)) and the context menu of a subcircuit element | `subcircuit` |
| Definitions library | the same menu | the library dialog |
| Edit symbol (of a model import) | the import dialog ([SP_MXC_02_09](./model-exchange.sp.md#SP_MXC_02_09)) | `imported` |

- **Library dialog.** Opened through the dialog router like every dialog. It lists the library ([SP_EDF_02_04](./element-definitions.sp.md#SP_EDF_02_04) `list`) with name, summary, category, version, origin and a mark for a script; unreadable stored entries are listed with their issues. Commands: Edit, Copy, Import file, Export file, Rename, Delete, each calling the library operation of the same name with its questions; and "Import model" and "Export as" of the model exchange ([SP_MXC_02_09](./model-exchange.sp.md#SP_MXC_02_09)). Every export of a definition whose `origin` has a source or a licence first shows the terms-of-use reminder defined there.
- **Allowed scripts.** A second page of the dialog lists `listAllowed` ([SP_EBL_02_09](./behaviour-language.sp.md#SP_EBL_02_09)): name and the time of the consent, with "Forget" for one and "Forget all". This is the place where the user sees and withdraws consents.
- **Imported model.** The `imported` starting point opens the Symbol view with the notes of the import shown beside the item list: for each pin its order in the source and the remark of the importer. The author corrects names and places; Save stores the definition in the library.

### 02_14. Changes to other specifications  {#SP_DED_02_14}

| Specification | Change |
|---------------|--------|
| [SP_DOC_01_01](./document-model.sp.md#SP_DOC_01_01) | Field `draft`; `createDocument` takes an optional draft |
| [SP_DOC_02_04](./document-model.sp.md#SP_DOC_02_04) | A session entry may hold a stored draft; restore builds an editor document; the list of closed tabs keeps the entry form instead of a bare circuit text |
| [SP_DOC_01_03](./document-model.sp.md#SP_DOC_01_03) | The modified state of an editor document is that of its draft |
| [SP_TAB_01_02](./ui-tabs.sp.md#SP_TAB_01_02) | The tab of an editor document carries the editor mark and takes its title from the draft |
| [SP_UND_02_02](./commands-undo.sp.md#SP_UND_02_02) | Undo and Redo of an editor document are routed by the view; after an undo or redo of its circuit the trial definition is applied again |
| [SP_EDF_02_06](./element-definitions.sp.md#SP_EDF_02_06) | Inputs `dryRun` (compute the changes, change nothing) and `history` (false: no history step); a definition whose name differs renames the entry and its elements in the same step |
| [SP_EDF_02_04](./element-definitions.sp.md#SP_EDF_02_04) | Library `import` takes `from`, the document its dependencies are copied from |
| [SP_EDF_02_08](./element-definitions.sp.md#SP_EDF_02_08) | The add menu of an editor document lists the draft's type first |
| [SP_EBL_02_01](./behaviour-language.sp.md#SP_EBL_02_01) | Operation `renameInText(text, old, new)`: replaces identifier tokens outside comments; works on a text that does not parse |
| [SP_EBL_02_09](./behaviour-language.sp.md#SP_EBL_02_09) | `isAllowed` is also true for the trial definition inside its editor document while `trialAllowed` holds |
| [SP_EDI](./canvas-editor.sp.md) | The Symbol view shares zoom, pan and the grid display of the canvas; the circuit editor's gestures apply only to the Trial view |
| [SP_DSP](./dialog-specialized.sp.md) | The subcircuit dialog gets the command "Open in the definition editor"; the library dialog is a new dialog |
| [SP_AGA](./agent-api.sp.md) | An editor document is listed with `kind: "definition_editor"`; its trial circuit can be read and run; a call that would change the document's own definition of the trial name is refused with `draft_owned` |

## 03. Validation Rules  {#SP_DED_03}

### 03_01. Refusals of the editor  {#SP_DED_03_01}

| Code | Raised by | Condition |
|------|-----------|-----------|
| read_only | changeDraft, save | The draft is a built-in definition |
| draft_has_errors | save | The report is not `ok` |
| cancelled | save, layout kind change, behaviour kind change | The user declined a question |
| not_json | openEditor, Load from file, changeDraft | The text is not a definition document; a value of a change is not JSON |
| unknown_path | changeDraft | The change names a path the draft document does not have |
| name_taken | save | The new name is already among the target circuit's own definitions, or the library operation reports it |
| unknown_definition | openEditor | The starting definition does not exist |
| not_supported | openEditor (`subcircuit`), Keep as check | An element type that cannot be inside a definition |
| trial_not_one, trial_too_large, trial_not_run, trial_no_values | Keep as check | [§02_09](#SP_DED_02_09) |
| draft_owned | Agent API calls on an editor document | The call would change the trial definition |

Every refusal leaves the draft, the trial circuit, the library and all circuits as they were.

### 03_02. Limits  {#SP_DED_03_02}

| Limit | Value |
|-------|-------|
| Entries of a draft history stack | 150 |
| Delay of the check after typing | 400 ms |
| Pause that closes a typing history entry | 1 s |
| Notes of an import | 256 |
| Elements of a kept check case | 50 ([SP_EDF_01_10](./element-definitions.sp.md#SP_EDF_01_10)) |

The limits of a definition itself are those of [SP_EDF_03_02](./element-definitions.sp.md#SP_EDF_03_02) and are reported by the check, not enforced by the editor's fields.

### 03_03. Who may write what  {#SP_DED_03_03}

| Thing | Written by | Never by |
|-------|------------|----------|
| The draft document | `changeDraft` | the check, the trial, a restore of the trial circuit |
| The trial definition | `syncTrial` | the user's edits of the trial circuit, agents |
| The library | `save` with a library target, the library dialog | editing, the check, the trial |
| A circuit's own definition | `save` with that circuit as the target | editing, the check, the trial |
| The consent store | `save` of a draft with a script | the trial allowance |

## 04. State Transitions  {#SP_DED_04}

### 04_01. Draft  {#SP_DED_04_01}

| From | To | Trigger | Side effects |
|------|----|---------|--------------|
| — | clean | openEditor from a stored definition | baseline set |
| — | modified | openEditor `empty`, `copy`, `subcircuit`, `imported` | no baseline |
| clean | modified | a change that alters the canonical text | history entry |
| modified | clean | Undo back to the baseline text; save | — |
| modified | modified | save refused or cancelled | nothing stored |
| any | (closed) | tab closed | stored draft moves to the closed tabs |

### 04_02. Trial definition  {#SP_DED_04_02}

| From | To | Trigger |
|------|----|---------|
| none | version *n* | first passing check |
| version *n* | version *n*+1 | passing check of a different text |
| version *n* | version *n* | failing check; passing check of the same text |
| older version (after an undo of the trial circuit) | version *n* | the sync that follows every undo and redo |

### 04_03. Check state shown  {#SP_DED_04_03}

| State | Condition | Shown |
|-------|-----------|-------|
| current, good | report current and `ok`, no warnings | "No problems" |
| current, warnings | report current and `ok` with warnings | the count of warnings |
| current, errors | report current and not `ok` | the count of errors; the trial note of [§02_09](#SP_DED_02_09) |
| pending | report not current (inside the typing delay) | the last state, dimmed |

## 05. Verification Criteria  {#SP_DED_05}

### 05_01. Functional Expectations  {#SP_DED_05_01}

| Contract | Scenario | Input | Expected outcome | Test |
|----------|----------|-------|------------------|------|
| openEditor | Empty definition | New element definition | A tab "New element"; two pins; errors only for name and summary | — |
| openEditor | After name and summary | type both | "No problems"; the trial circuit holds one element | keep |
| openEditor | Same definition twice | Edit definition on two elements of one type | One editor tab | — |
| openEditor | From a subcircuit | a saved subcircuit with three pins | `circuit` behaviour, box with the same pin sides and positions, passes the check | keep |
| openEditor | Bad file | "Load from file" with a circuit file | `not_json`; the draft unchanged | — |
| changeDraft | Undo of a drag | move three shapes, Undo | all three back; one history entry | keep |
| changeDraft | Typing | type a line, wait 2 s, type another, Undo | only the second line is removed | — |
| check | Issue place | a parameter default above its `max` | row and cell marked in the Parameters view; the tab shows 1 | — |
| check | Behaviour issue | an unknown name on line 3 | line 3 marked; the caret goes there from the list | — |
| Symbol | Pin on the grid | drag a pin with the fine modifier | it lands on a whole cell | — |
| Symbol | Locked coordinate | a point with `x` = `w / 2`; drag it diagonally | only `y` changes | keep |
| Symbol | Repeated pin | `repeat` = `n`, drag the step handle one cell down | `y` = `0 + (i - 1) * 1`; preview `n` = 4 shows four pins | keep |
| rename | Parameter | rename `r` to `res`, used in a shape, a `when`, the text and a check case | every place changed; one Undo restores all | keep |
| rename | Text with a syntax error | the same with a missing semicolon in the text | the text is still rewritten | keep |
| trial | Follow the draft | change a default; open the Trial view | a newly placed element has the new default | keep |
| trial | Draft with an error | break the text | the trial keeps running the last good version; the note is shown | keep |
| trial | Keep as check | a divider with a labelled output, run 10 ms | one case with the output voltage and `span` 0.01; "Run checks" passes | keep |
| save | Library | save a new definition | listed in the library dialog; the draft is clean | — |
| save | Lost connection | remove a pin that a wire uses in the target circuit | the list names the element and the pin before anything changes; "no" changes nothing | keep |
| save | With errors | Save with an empty summary | `draft_has_errors`; the tab stays; the session holds the draft | — |
| restore | Restart | close the application with a modified draft | the tab returns with the draft, the view and the trial circuit | keep |
| builtin | Read-only | Show definition on a resistor, type in a field | `read_only`; "Copy" opens a draft named `Resistor-2` | — |

### 05_02. Invariant Checks  {#SP_DED_05_02}

| Invariant | Verification method | Test |
|-----------|---------------------|------|
| Editing changes no library entry and no other document | compare the library and every other document before and after a session of edits without Save | keep |
| The editor adds no checks of its own | a draft the editor shows as good is accepted by a library import of its file | keep |
| A trial sync is not a history step | the undo stack of the trial circuit has the same depth before and after edits of the draft | keep |
| The draft is the source of the trial definition | undo in the trial circuit, then compare the document's own definition with `trialText` | keep |
| Unknown fields survive | open a definition with an unknown field, change a pin, save, compare the field | — |
| Saving gives consent, the trial allowance does not | allow a script in the trial only; the consent store is unchanged until Save | keep |
| One history entry per change | count entries over a scripted series of changes | — |

### 05_03. Integration Scenarios  {#SP_DED_05_03}

| Scenario | Preconditions | Steps | Expected result | Test |
|----------|---------------|-------|-----------------|------|
| Make, try, save, use | empty library | new definition; draw a symbol; two parameters; a resistor behaviour; try it against a source; save; place it in a circuit tab | the circuit element behaves as in the trial; the circuit file holds the definition | keep |
| Edit a definition in use | a circuit with four elements of a circuit-owned definition | Edit definition; move a pin; Save; confirm | the four elements have new posts; the listed wires are detached; one Undo in the circuit restores everything | keep |
| Library changed elsewhere | a library definition open in an editor | import a newer file of the same name through the library dialog; Save in the editor | the question about the changed library entry; "no" keeps the imported one | — |
| Subcircuit to parametrised element | a subcircuit with a resistor inside | open in the editor; add parameter `r`; set the inner resistance to the expression `r`; save | a placed element changes its inner resistance with `r` | keep |
| Imported model | a draft from a model import with three pin notes | correct the pin places; Save | a library entry; notes are not in the stored definition | — |
| Target circuit closed | a draft with a circuit target | close the circuit tab; Save | the editor asks for a place | — |

### 05_04. Edge Cases and Boundaries  {#SP_DED_05_04}

| Case | Input | Expected behavior | Test |
|------|-------|-------------------|------|
| Name cleared after a passing check | empty the name field | errors shown; the trial keeps the last version under its old name | — |
| Name changed while the trial has elements | rename the definition | the trial elements follow to the new name | keep |
| All pins removed | delete every pin | `pin_place`; the Symbol view stays usable | — |
| Shape that cannot be evaluated | a radius `1 / n` with preview `n` = 0 | not drawn; marked in the item list; no failure of the view | — |
| Pasted pin with a taken name | paste a pin `a` into a draft that has `a` | named `a2` | — |
| Undo across views | change a parameter, switch to Symbol, Undo | the Parameters view is shown with the change undone | — |
| Undo in the Trial view | delete a trial element, Undo | the element returns; the draft is untouched | keep |
| Trial circuit emptied by the user | delete everything in the trial, then change the draft | one element is placed again | — |
| Script from a file | open an imported definition with a script | the trial asks before running it; the consent store is untouched | keep |
| Storage full on save | library target, storage refuses | `storage_failed`; the draft stays modified | — |
| Stored draft damaged | a session entry whose draft text is cut | a circuit tab with the trial circuit; the text offered as a file | — |
| History limit | 151 changes | the oldest entry is dropped; Undo works 150 times | — |
| Agent changes the trial definition | an agent call replaces the definition of the trial name | `draft_owned`; nothing changes | — |

## 06. Reversibility  {#SP_DED_06}

### 06_01. Rollback Strategy  {#SP_DED_06_01}

| Aspect | Rollback approach |
|--------|-------------------|
| Data/state changes | The editor stores definitions only through the operations of [SP_EDF](./element-definitions.sp.md); definitions made with it stay valid without it. Stored drafts in a session are ignored by a build without the editor: such an entry opens as a circuit tab with the trial circuit |
| Artifacts | The editor views, the library dialog and the editor clipboard are removed. No file format belongs to the editor |
| Dependent modules | [C_MXC](./model-exchange.concept.md) loses the correction of pin places and stores its proposal directly. The subcircuit dialog loses one command |
| External contracts | The Agent API loses the document kind `definition_editor` and the refusal `draft_owned`; the inputs `dryRun` and `history` of `replaceDefinition` may stay |

## 07. Design Decisions  {#SP_DED_DEC}

### DEC_01 — What is an editor tab made of?  {#SP_DED_DEC_01}

> **Status:** resolved (agent)
> **Date:** 2026-12-24
> **Decision owner:** agent (SpecAuthor)
> **Level:** specification

**Question:** Tabs hold circuit documents. What does a tab hold when it edits a definition?

**Options considered:**
| Option | Consequence |
|--------|-------------|
| A — A circuit document that also carries a draft; its circuit is the trial circuit | Tabs, session, closing, the canvas, scopes and the simulation serve the editor unchanged; one optional field in the document |
| B — A second kind of tab content with its own manager | Every part that lists or switches documents learns two kinds; the trial still needs a circuit document inside |

**Decision:** A
**Rationale:** The trial is an ordinary circuit, and the draft needs exactly one. The document's own tier of definitions already gives the trial a private place for the draft.
**Rejected because:** B rebuilds what a document already does and still embeds one.

### DEC_02 — What does the trial run while the draft has errors?  {#SP_DED_DEC_02}

> **Status:** resolved (agent)
> **Date:** 2026-12-24
> **Decision owner:** agent (SpecAuthor)
> **Level:** specification

**Question:** While typing, a draft is wrong most of the time. What do the trial elements do then?

**Options considered:**
| Option | Consequence |
|--------|-------------|
| A — Keep the last version that passed the check | The trial circuit keeps its wiring and keeps running; a note says which version runs |
| B — Turn into placeholders | The truth is visible at once; wires detach on every typing error and the circuit stops |

**Decision:** A
**Rationale:** A placeholder has no posts ([SP_EDF_DEC_05](./element-definitions.sp.md#SP_EDF_DEC_05)), so option B would destroy the trial circuit many times a minute.
**Rejected because:** B makes the trial unusable during the very activity it serves.

### DEC_03 — How do Undo and Redo act in an editor tab?  {#SP_DED_DEC_03}

> **Status:** resolved (agent)
> **Date:** 2026-12-24
> **Decision owner:** agent (SpecAuthor)
> **Level:** specification

**Question:** An editor tab has two things with a history: the draft and the trial circuit.

**Options considered:**
| Option | Consequence |
|--------|-------------|
| A — Two histories, chosen by the view: Trial acts on the circuit, the other views on the draft | Each history is the existing kind; the command always undoes what the author sees |
| B — One merged history | One sequence; every entry must carry both states, and the circuit history of documents would differ for editor documents |

**Decision:** A
**Rationale:** The concept gives the draft its own history ([C_DED_04_01](./definition-editor.concept.md#C_DED_04_01)). The circuit history stays exactly that of any document.
**Rejected because:** B changes the history of circuits for the sake of one kind of document.

### DEC_04 — How is a coordinate given by an expression changed on the drawing?  {#SP_DED_DEC_04}

> **Status:** resolved (agent)
> **Date:** 2026-12-24
> **Decision owner:** agent (SpecAuthor)
> **Level:** specification

**Question:** A point may be placed by an expression of parameters. What does dragging it do?

**Options considered:**
| Option | Consequence |
|--------|-------------|
| A — The coordinate is locked on the drawing and edited as text in the properties | A drag never destroys an expression; the author must use the panel for such points |
| B — A drag replaces the expression by a number | Every point can be dragged; a careless drag silently removes the tie to a parameter |
| C — The editor solves for a constant inside the expression | Works for simple forms only, and the rule for which forms is hard to predict |

**Decision:** A
**Rationale:** The tie to a parameter is the more valuable part and is invisible on the drawing; losing it must take a deliberate act.
**Rejected because:** B loses work without a sign; C behaves differently from one expression to the next.

### DEC_05 — How is a `circuit` behaviour edited?  {#SP_DED_DEC_05}

> **Status:** resolved (agent)
> **Date:** 2026-12-24
> **Decision owner:** agent (SpecAuthor)
> **Level:** specification

**Question:** The inner elements of a `circuit` behaviour have no positions. How does the author change them?

**Options considered:**
| Option | Consequence |
|--------|-------------|
| A — A table of inner elements with editable nets and properties; the inner circuit is drawn with the existing subcircuit command and taken over | Small; parameters are bound in the table; no second way to draw circuits |
| B — A drawn inner circuit inside the editor | Familiar picture; the definition would need positions of inner elements, which the format does not hold |

**Decision:** A
**Rationale:** The concept keeps the subcircuit command and asks the editor only for symbol and parameters ([C_DED_01_02](./definition-editor.concept.md#C_DED_01_02)).
**Rejected because:** B needs a change of the definition format for a picture that the source circuit already is.

### DEC_06 — When may a script run in the trial?  {#SP_DED_DEC_06}

> **Status:** resolved (agent)
> **Date:** 2026-12-24
> **Decision owner:** agent (SpecAuthor)
> **Level:** specification
> **Concept question:** which cases need no confirmation is the developer's, recorded as [C_EBL_DEC_06](./behaviour-language.concept.md#C_EBL_DEC_06) (`proposed`); this record is the form proposed there

**Question:** Consent is tied to the exact content of a definition ([SP_EBL_02_09](./behaviour-language.sp.md#SP_EBL_02_09)), and a draft changes with every key.

**Options considered:**
| Option | Consequence |
|--------|-------------|
| A — An allowance of the editor document: given at once for the author's own script and for an allowed starting definition, asked once for a script that came from elsewhere; the consent store is written only by Save | The trial works while editing; a foreign script still needs one explicit answer; nothing leaks to other circuits |
| B — Ask for consent on every changed text | Safe and unusable |
| C — Scripts never run in the trial | Safe; a script cannot be tried before it is saved |

**Decision:** A
**Rationale:** The risk the consent guards against is a script the user has not seen. In the editor the text is in front of the author, and the allowance never leaves the tab.
**Rejected because:** B and C defeat the trial for the definitions that need it most.

## Changelog

| Date | Change |
|------|--------|
| 2026-12-24 | Created from [C_DED](./definition-editor.concept.md) |
| 2026-12-24 | Pre-commit review: a save asks every question before the first write and renames inside the replacement; a save to the library carries the dependencies; a loaded file with a script closes the trial allowance; the allowance after a restore; a save asks before it allows a foreign script; a built-in draft is checked in the built-in place |
| 2026-12-24 | With [SP_MXC](./model-exchange.sp.md): the library dialog imports and exports models and shows the terms-of-use reminder |
