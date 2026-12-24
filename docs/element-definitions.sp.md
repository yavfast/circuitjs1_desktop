# Element Definitions — Specification  {#SP_EDF}

> **Code:** SP_EDF
> **Status:** draft
> **Created:** 2026-12-24
> **Updated:** 2026-12-24
>
> **Concept:** [C_EDF](./element-definitions.concept.md)
> **Depends on:** [SP_SHM](./shared-models.sp.md) (tiers and loading of named models), [SP_IOF](./io-framework.sp.md) (circuit files), [SP_AGA](./agent-api.sp.md) (type catalogue, issue form, model entries), [SP_EIC](./edit-info-contract.sp.md) (dialog rows), [SP_ELB](./element-base.sp.md) (element contract), [SP_ADJ](./adjustable-sliders.sp.md) (sliders), [SP_SCP](./scope-visualization.sp.md) (scope plots), [SP_UND](./commands-undo.sp.md) (history), [SP_EBL](./behaviour-language.sp.md) (the check and the run of an `equations` text)
> **Used by:** [SP_EBL](./behaviour-language.sp.md), [SP_DED](./definition-editor.sp.md), [SP_MXC](./model-exchange.sp.md)
> **Plan:** to be created
>
> Defines the definition document of one element type (identity, pins, parameters, layout, symbol, readings, behaviour, check), the records of a defined element and of a definition in both circuit formats, and the operations on definitions: check, loading with a circuit, lookup, user library, export, replacing a definition in use, and the conformance of built-in definitions with the code. Read it before changing how an element type is declared, saved, loaded or listed. The text of `equations` behaviour, scripts and the user's consent to them belong to [SP_EBL](./behaviour-language.sp.md); the editor to [C_DED](./definition-editor.concept.md); SPICE and Verilog-A to [C_MXC](./model-exchange.concept.md). The reference comparison of [C_EDF_03_04](./element-definitions.concept.md#C_EDF_03_04) is [SP_EBL_02_12](./behaviour-language.sp.md#SP_EBL_02_12).

## Contents

- [01. Data Structures](#SP_EDF_01) — the definition document and its parts, interface expressions, the records in circuit files, the report of a check
- [02. Contracts](#SP_EDF_02) — check, loading, lookup, library, export, replacing a definition, the defined element, the catalogue, conformance, changes to other specifications
- [03. Validation Rules](#SP_EDF_03) — issue codes of a check, limits, who may write what
- [04. State Transitions](#SP_EDF_04) — a definition across its places, the status of a placed element, the stages of a built-in type
- [05. Verification Criteria](#SP_EDF_05) — expected outcomes, invariants, integration scenarios, edge cases
- [06. Reversibility](#SP_EDF_06) — how the feature is withdrawn
- [07. Design Decisions](#SP_EDF_DEC) — nine forks resolved at specification level

## 01. Data Structures  {#SP_EDF_01}

> Implements: [C_EDF_02](./element-definitions.concept.md#C_EDF_02)

Notation: `T?` optional, `T[]` list, `Expr` an interface expression ([§01_05](#SP_EDF_01_05)) or a number. Lengths are in **grid cells**; one cell is 16 pixels at the standard grid.

### 01_01. DefinitionDocument  {#SP_EDF_01_01}

A JSON object in UTF-8. One document describes one element type.

| Field | Type | Required | Default | Constraints | Description |
|-------|------|----------|---------|-------------|-------------|
| schema | `{format: string, version: string}` | yes | — | `format` = `circuitjs-element`; `version` = `MAJOR.MINOR`, written `1.0` | Format gate, read first |
| name | DefinitionName | yes | — | [§01_02](#SP_EDF_01_02) | Name of the type within its place |
| version | string | no | `""` | at most 20 chars | The author's version; shown, never compared |
| summary | string | yes | — | 1..80 chars, one line | Menu label and catalogue summary, in English |
| description | string | no | `""` | at most 4000 chars | Help text |
| category | string | no | `""` | at most 40 chars | Submenu in the add menu |
| origin | `{author: string?, source: string?, licence: string?}` | no | `{}` | each at most 200 chars | Provenance; kept through every copy and export |
| idPrefix | string | no | first three letters of `name`, upper-cased, digits dropped (`E` if none) | `^[A-Z]{1,4}$` | Prefix of generated Element IDs |
| pins | Pin[] | yes | — | 1..256 after repetition | [§01_03](#SP_EDF_01_03) |
| parameters | Parameter[] | no | `[]` | at most 100 | [§01_04](#SP_EDF_01_04); list order is the dialog order |
| layout | Layout | yes | — | — | [§01_06](#SP_EDF_01_06) |
| symbol | Shape[] | no | `[]` | at most 500 | [§01_07](#SP_EDF_01_07) |
| readings | Reading[] | no | `[]` | at most 32 | [§01_08](#SP_EDF_01_08) |
| behaviour | Behaviour | yes | — | — | [§01_09](#SP_EDF_01_09) |
| check | Check | no | absent | — | [§01_10](#SP_EDF_01_10) |
| internal | bool | no | false | — | A part of other definitions, made by an import ([SP_MXC_01_09](./model-exchange.sp.md#SP_MXC_01_09)) |
| builtin | BuiltinPart | built-in set only | absent | — | [§01_11](#SP_EDF_01_11) |

Invariants:
- **Unknown fields.** A field this specification does not name is kept and written back unchanged by every operation that writes the document, at every object level. It has no other effect.
- **Canonical text.** The document written with the fields in the order of this specification, unknown fields after them sorted by name, no insignificant white space, and every number in its shortest form that reads back exactly. Two definitions are **equal** when their canonical texts are equal.
- **No copy in elements.** A placed element names a definition and never holds one ([§01_12](#SP_EDF_01_12)).
- **Internal definitions.** A definition with `internal` true is not in the add menu, the catalogue or the list of the library. It is stored, copied, renamed and deleted with the definitions whose `circuit` behaviour names it, and is deleted when the last of them goes.
- **Data only.** No field is executed as code of the page. The `equations` text is translated by the application ([C_EBL_DEC_04](./behaviour-language.concept.md#C_EBL_DEC_04)).

### 01_02. Names  {#SP_EDF_01_02}

| Name | Form | Scope and uniqueness |
|------|------|----------------------|
| DefinitionName | `^[A-Za-z0-9][A-Za-z0-9_.+-]{0,39}$`, case-sensitive (the ModelName of [SP_AGA_01_13](./agent-api.sp.md#SP_AGA_01_13)) | unique within one place: the user library, or one circuit |
| Qualified type name | `def:<DefinitionName>` | the one string that names a defined type wherever a type is named: the `type` of an element in JSON, the Agent API, the catalogue, the placement mode. A built-in type name never contains `:` |
| Identifier | `^[A-Za-z_][A-Za-z0-9_]{0,31}$`, case-sensitive | one namespace per definition for pin identifiers, parameter names, reading names and `let` names |
| PinName | `^[A-Za-z0-9_+\-/#:]{1,16}$` | unique within the definition; with a repeat index appended it is the pin name of a Post |

Reserved identifiers: `i`, `pin`, `pi`, `true`, `false`, the function names of [§01_05](#SP_EDF_01_05), and every keyword and every function, operator and limiter name of the behaviour language ([SP_EBL_01_01](./behaviour-language.sp.md#SP_EBL_01_01), [SP_EBL_01_04](./behaviour-language.sp.md#SP_EBL_01_04)): `electrical`, `real`, `start`, `analog`, `accepted`, `script`, `function`, `begin`, `end`, `if`, `else`, `for`, `while`, `V`, `I`, `tan`, `atan`, `tanh`, `noise`, `ddt`, `idt`, `pnjlim`, `steplim`, `rangelim`.

Built-in type names and DefinitionNames are separate sets: `Battery` and `def:Battery` are different types.

### 01_03. Pin  {#SP_EDF_01_03}

| Field | Type | Required | Default | Constraints | Description |
|-------|------|----------|---------|-------------|-------------|
| name | PinName | yes | — | — | Name of the Post |
| id | Identifier | no | `name` when it is an Identifier, else absent | — | The name expressions and the behaviour use for the pin |
| label | string | no | `name` | at most 16 chars | Text drawn at the pin in a `box` layout |
| optional | bool | no | false | — | An unconnected pin is not reported by the connectivity report |
| repeat | Expr | no | absent | value 0..256, whole | The pin is present this many times; instance *k* (from 1) is named `<name><k>`, and `i` = *k* in its expressions |
| when | Expr | no | absent | — | The pin is present only while the value is not zero |
| at, x, y | `"start"` \| `"end"`, Expr, Expr | `axis` layout: `at` | `x` = 0, `y` = 0 | whole numbers of cells | Place in an `axis` layout ([§01_06](#SP_EDF_01_06)) |
| side, pos | `"N"` \| `"S"` \| `"W"` \| `"E"`, Expr | `box` layout: both | — | `pos` whole, 0 or more | Place in a `box` layout |
| bubble, clock, lineOver | bool | no | false | `box` layout only | Inversion circle, clock mark, line over the label |

Invariants:
- `repeat`, `when` and the place of a pin may name parameters and `let` names only.
- The **post order** of an element is the order of `pins`, repeated instances in index order, absent pins left out.
- No two present pins of one element have the same place.

### 01_04. Parameter  {#SP_EDF_01_04}

| Field | Type | Required | Default | Constraints | Description |
|-------|------|----------|---------|-------------|-------------|
| name | Identifier | yes | — | lower case: `^[a-z][a-z0-9_]{0,31}$` | Property key in JSON and the Agent API, name in the text record and in expressions |
| label | string | no | `name` | at most 60 chars, English | Label of the dialog row; translated for display as other labels are |
| kind | `"quantity"` \| `"number"` \| `"bool"` \| `"text"` | yes | — | the kinds of PropertyInfo ([SP_AGA_01_05](./agent-api.sp.md#SP_AGA_01_05)) | Value kind |
| unit | string | `quantity`: yes | — | at most 8 chars | Unit suffix (`Ohm`, `F`, `H`, `V`, `A`, `Hz`, `s`, `W`, …) |
| default | number \| string \| bool | yes | — | of the kind; a `quantity` also as a unit string (`"4.7k"`) | Value of a freshly placed element |
| min, max | number | no | no limit | `min` ≤ `max`; `quantity` and `number` only | Allowed range, inclusive |
| integer | bool | no | false | `number` only | Only whole values |
| choices | `{value: number \| string, label: string}[]` | no | absent | 2..64, values unique; `number` and `text` only | The row is a list of these values |
| slider | `{min: number, max: number}` | no | `min`/`max` when both are given | `min` < `max` | Seed range of a slider; a hint, not a limit |
| adjustable | bool | no | true for `quantity` and `number` without `choices` | — | Whether a slider may be made for it |
| multiline | bool | no | false | `text` only | The row is a text area |
| when | Expr | no | absent | names other parameters only | The dialog row is present only while the value is not zero; the value is kept either way |
| description | string | no | `""` | at most 400 chars | Help text of the row |

Invariants:
- **Value rule.** A value outside `min`..`max` is moved to the nearer limit; a fractional value of an `integer` parameter is rounded to the nearest whole value; a value that is not among `choices` is refused. An adjusted value is reported as `value_adjusted` with the effective value ([SP_AGA_03_03](./agent-api.sp.md#SP_AGA_03_03) "Ranges").
- **Row number.** Row *n* of the element's dialog is its *n*-th present parameter, counted from 0 in list order. Sliders refer to this number ([SP_ADJ](./adjustable-sliders.sp.md)). A slider of a defined element follows its parameter, not the number: when the set of present parameters of the element changes, its sliders are re-pointed by parameter name ([§02_07](#SP_EDF_02_07)).
- A `text` parameter cannot be named in an expression.
- A `bool` value is 1 or 0 in an expression.

### 01_05. Interface expression  {#SP_EDF_01_05}

A text that gives a number from the parameters of one element. It is the expression subset of the behaviour language, and [SP_EBL_01_04](./behaviour-language.sp.md#SP_EBL_01_04) keeps these meanings.

| Part | Allowed |
|------|---------|
| Literals | decimal numbers with an optional exponent; `true` (1), `false` (0); `pi` |
| Names | parameters, `let` names defined earlier in the list, `i` inside a repeated pin or shape, `pin.x` and `pin.y` inside a shape that names a pin |
| Operators | `+ - * / %`, unary `-` and `!`, `< <= > >= == !=`, `&&`, `\|\|`, `? :`, parentheses; C precedence |
| Functions | `floor ceil round abs min max sqrt pow exp ln sin cos` |
| Truth | zero is false, anything else is true; comparisons give 1 or 0 |

- **Draw-time names.** In a Shape only, an expression may also name a reading, a state variable and an element `name[k]` of a state array of the behaviour ([SP_EBL_01_02](./behaviour-language.sp.md#SP_EBL_01_02)); an index outside the array gives zero. Such an expression is evaluated at every drawing; all others when a parameter changes.
- **Failure.** An expression that does not parse or names something unknown is `expression_error` at the check. A value that is not finite at run time is handled by the rule of the field that holds it ([§02_07](#SP_EDF_02_07) "Refused values"; a shape with such a value is not drawn).

### 01_06. Layout  {#SP_EDF_01_06}

How the posts and the symbol follow the two points of a placed element.

| Field | Type | Required | Default | Constraints | Description |
|-------|------|----------|---------|-------------|-------------|
| kind | `"axis"` \| `"box"` | yes | — | — | — |
| let | `{name: Identifier, value: Expr}[]` | no | `[]` | at most 32, evaluated in order | Named values for pins and shapes |
| length | number | no | 4 | `axis` only; whole, 1..64 | Distance between the two points of a freshly placed element |
| width, height | Expr | no | smallest box that holds every pin | `box` only; whole, 1..64 | Size of the box |

**`axis`.** The element lies along the line from point 1 to point 2. Three frames share the same directions: `x` runs from point 1 towards point 2, `y` is perpendicular and positive to the right of that direction, so for an element pointing right the frame equals the screen and the Grid cell frame. Their origins are point 1 (`start`), point 2 (`end`) and the midpoint (`body`). A pin is placed in the frame its `at` names; its post is that place rounded to a pixel as existing elements round interpolated points. The element can be stretched and turned freely.

**`box`.** The element is a rectangle with pins on its sides, as a chip: geometry, size, flips, the small-size flag and the drawing of the box, the pin stubs and the labels are those of the chip elements ([SP_ELB_01_02](./element-base.sp.md#SP_ELB_01_02)). The definition's `summary` is not drawn; `name` is drawn inside the box. Shapes use the frame `box`: origin at the pin grid origin of the box, `x` to the right, `y` down.

Derived geometry kind of the catalogue ([SP_AGA_01_05](./agent-api.sp.md#SP_AGA_01_05)): `two_point` for an `axis` layout whose pins are exactly one at `start` and one at `end`, both at (0, 0); `single` for an `axis` layout with exactly one pin, at `start` (0, 0); otherwise `derived`.

### 01_07. Shape  {#SP_EDF_01_07}

One drawn item of the symbol. Points are `[Expr, Expr]` in cells.

Common fields:

| Field | Type | Default | Description |
|-------|------|---------|-------------|
| shape | string | — (required) | One of the kinds below |
| frame | `"body"` \| `"start"` \| `"end"` (`axis`); `"box"` (`box`) | `body`; `box` | Frame of its points |
| when | Expr | absent | Drawn only while the value is not zero |
| repeat | Expr | absent | Drawn this many times (0..256), with `i` from 1 |
| colour | Colour | see below | — |

| Kind | Fields | Meaning |
|------|--------|---------|
| `lead` | `pin`: pin identifier; `to`: Point | A line from the post of the pin to the point. Drawn once for each instance of a repeated pin, with `i`, `pin.x`, `pin.y` of that instance. Carries the current dots of the pin |
| `line` | `points`: Point[2..64]; `current`: reading name? | An open line through the points; with `current`, dots move along it by that reading |
| `polygon` | `points`: Point[3..64]; `fill`: bool = false | A closed outline, optionally filled |
| `circle` | `centre`: Point; `r`: Expr; `fill`: bool = false | — |
| `arc` | `centre`: Point; `r`: Expr; `ry`: Expr = `r`; `from`, `to`: Expr in degrees | Part of a circle or an ellipse; 0° points along `x`, 90° along `y` |
| `curve` | `points`: Point[4] | A cubic curve: start, two control points, end |
| `text` | `at`: Point; `text`: string (at most 80 chars); `align`: `"start"` \| `"middle"` \| `"end"` = `middle`; `size`: `"normal"` \| `"small"` = `normal` | Text, always upright |
| `value` | `text`: string (at most 80 chars) | The value label beside the body, placed and shown as value labels of existing elements are |
| `grid` | `at`: Point; `cols`, `rows`: Expr (whole, 1..128); `cell`: Expr = 0.25; `source`: name of a state array; `first`: Expr = the lower bound of the array | Dots in rows from `at`, `cell` cells apart. Dot *k* (from 0, row by row) is lit while element `first` + *k* of the array is not zero; a lit dot has the `colour`, another is drawn dim. An element outside the array counts as zero |

- **Colour.** Absent: the element colour, which follows selection and the colour settings; a `lead` defaults to `{pin: <its pin>}`. `{pin: <pin identifier>}`: the voltage colour of that pin. `{rgb: [Expr, Expr, Expr], alpha: Expr?}`: components 0..255, `alpha` 0..1 (default 1), values outside are limited.
- **Templates.** `{<name>}` in a `text` or `value` string is replaced by the value of that parameter or reading, formatted with its unit as the application formats quantities, or by the number of that state variable. An unknown name is `expression_error`.
- **Bounding box.** The box of the posts and of all shapes at the current parameter values, with readings and state variables at their initial values.
- **No interaction.** A shape has no mouse behaviour ([C_EDF_01_02](./element-definitions.concept.md#C_EDF_01_02)).

### 01_08. Reading  {#SP_EDF_01_08}

A named quantity for the scope and the information panel.

| Field | Type | Required | Default | Constraints | Description |
|-------|------|----------|---------|-------------|-------------|
| name | Identifier | yes | — | — | — |
| label | string | no | `name` | at most 40 chars | Shown name |
| unit | string | no | `""` | at most 8 chars | Unit of the value |
| source | `{element: string, quantity: "voltage" \| "current" \| "power"}` | `circuit` behaviour: yes | — | names an inner element | Where the value comes from; with `equations` the text assigns it, and `source` is not allowed |

- **Standard quantities.** Every defined element also offers `voltage` (between its first two posts; absent with one post), `current` (into its first post) and `power` (the sum over its posts of voltage times current into the post). They are the `quantities` of its catalogue entry.
- **Scope value.** A scope plot of reading *k* (from 0, in list order) has the value code 16 + *k* in both circuit formats; the codes below 16 keep their meaning ([SP_SCP](./scope-visualization.sp.md)).
- **Information panel.** It shows the `summary`, then every reading as `label = value unit`, the first eight.

### 01_09. Behaviour  {#SP_EDF_01_09}

Exactly one kind.

| Kind | Fields | Allowed in |
|------|--------|------------|
| `equations` | `text`: string, at most 64 KiB, in the behaviour language | every place |
| `circuit` | `elements`: Inner[1..500] | every place |
| `builtin` | — (the behaviour is that of `builtin.type`) | the built-in set only |

Inner (one element of a `circuit` behaviour):

| Field | Type | Required | Constraints | Description |
|-------|------|----------|-------------|-------------|
| id | string | yes | `^[A-Za-z][A-Za-z0-9_]{0,15}$`, unique in the list | Name for readings and messages |
| type | string | yes | a built-in type that the subcircuit builder can create ([SP_AGA_01_13](./agent-api.sp.md#SP_AGA_01_13) "Inner references"), or a qualified type name | — |
| pins | map PinName → net name | yes | every pin the inner element has at its properties | A net name equal to a pin identifier of the definition is that pin; an instance of a repeated pin is written `id[k]` with a whole number `k` from 1; `gnd` is the ground of the circuit; any other name is a net inside the element. A value under which a named instance is absent is a refused value ([§02_07](#SP_EDF_02_07)) |
| properties | map key → value \| `{expr: Expr}` | no | keys of the inner type; an `expr` names parameters of the definition only | Values as in an element specification of the Agent API; an `expr` is evaluated whenever a parameter changes |

Invariants:
- A definition does not contain itself, directly or through other definitions.
- A qualified type name in `type`, and a model name in `properties`, mean what they mean in the place that holds the definition ([§02_03](#SP_EDF_02_03)).
- An inner element has no position and no symbol of its own.

### 01_10. Check  {#SP_EDF_01_10}

A small circuit with expected values, run on request ([§02_01](#SP_EDF_02_01) `runCheck`), never during a load.

| Field | Type | Required | Constraints | Description |
|-------|------|----------|-------------|-------------|
| cases | Case[] | yes | 1..20 | — |
| Case.name | string | yes | 1..40 chars, unique | — |
| Case.parameters | map parameter name → value | no | — | Values of the element under test |
| Case.elements | Inner[] | yes | 1..50; net names only, no pins of the definition; exactly one entry has `type` = `self` | The test circuit |
| Case.span | number | yes | seconds, more than 0 | Simulated time |
| Case.maxStep | number | no | seconds; default: `span` / 1000; `span` / `maxStep` at most 100000 | Fixed time step |
| Case.expect | `{net: string?, reading: string?, value: number, tolerance: number}[]` | yes | 1..20; exactly one of `net`, `reading`; `tolerance` ≥ 0, absolute | Value at the end of the run: the voltage of a net, or a reading of the element under test |

### 01_11. BuiltinPart  {#SP_EDF_01_11}

Present only in the definitions of the built-in set. It ties a definition to a type in the code.

| Field | Type | Required | Default | Description |
|-------|------|----------|---------|-------------|
| type | string | yes | — | Built-in type name; equal to `name` of the document |
| aliases | string[] | no | `[]` | Other names that create the type |
| dumpCode | string | yes | — | Type code of the text format |
| menu | string | no | `""` | Menu path of the type; empty: not in the add menu |
| drives | (`"parameters"` \| `"symbol"`)[] | no | `[]` | The parts the application takes from this definition instead of from the code ([§04_03](#SP_EDF_04_03)) |
| store | map parameter name → `{token: int?, flag: int?, inverted: bool = false}` | `drives` has `parameters`: for every parameter | — | Where the text format keeps the value: token `token` (from 0) after the common fields of an element record, or the bit `flag` of the element flags (`bool` only) |

Invariants:
- **Type table.** The fields `type`, `aliases`, `dumpCode`, `idPrefix`, `summary`, `menu` of all built-in definitions form the one table of element types. Names, aliases and dump codes are unique across it, and every `type` has exactly one constructor in the code.
- **Saved forms unchanged.** A type with `drives` writes and reads exactly the text record and the JSON properties it did from the code, token for token and key for key, and numbers its dialog rows as before.
- **Fit.** A type stays without `parameters` in `drives` while its text record has a value that is not one token or one flag bit of one parameter, or its dialog has a row that is not a parameter (an action, a link, an embedded control, a file picker).

### 01_12. Record of a defined element  {#SP_EDF_01_12}

> **Criticality:** critical

A placed element of a defined type, in each circuit format.

| Format | Record |
|--------|--------|
| JSON | an ElementEntry ([SP_IOF_01_04](./io-framework.sp.md#SP_IOF_01_04)) with `type` = the qualified type name and `properties` = one key per parameter; `state` (only when state is exported) = one key per state variable of the behaviour |
| Text | `431 x y x2 y2 flags <name> <token>*` and the optional description. `<name>` is the DefinitionName; each token is `<parameter>=<value>` or `$<state variable>=<value>`; names and values are escaped as model lines escape them ([SP_SHM_01_03](./shared-models.sp.md#SP_SHM_01_03) helpers) |

- **Values.** Written losslessly, as existing elements write theirs. Every parameter is written, also one at its default.
- **Order.** Tokens and keys are written in the order of `parameters`, state after them; they are read in any order.
- **Unknown names.** A token or key that names no parameter or state variable of the definition is kept by the element and written back unchanged; a missing one takes the default, or the initial state.
- **State.** The text record carries the state variables always; JSON as other elements carry state. State arrays and the memory of rate and integral operators are saved as [SP_EBL_01_08](./behaviour-language.sp.md#SP_EBL_01_08) defines.
- **Flags.** 0 for an `axis` layout; the chip flags for a `box` layout.
- **Older builds** skip record 431 and line `@` as unknown lines, and an unknown JSON type as an unknown type, with their usual messages.

### 01_13. Record of a definition in a circuit  {#SP_EDF_01_13}

A definition is the fifth kind of named model, `element` ([SP_AGA_01_13](./agent-api.sp.md#SP_AGA_01_13)).

| Format | Record |
|--------|--------|
| JSON | an entry of `models`: `{kind: "element", name: DefinitionName, definition: DefinitionDocument}` |
| Text | one line `@ <name> <canonical text>`, both escaped as model lines are |

- **What is written.** A circuit writes every definition its elements use, and every definition and model those use, each before the first line or entry that needs it, once per export.
- **Refused entries.** A definition that the check refused is written back exactly as it was read ([§02_02](#SP_EDF_02_02)). One whose text is not a JSON object is written to a JSON file in the ModelText form `{kind, name, modelText}` with its `@` line ([SP_AGA_01_13](./agent-api.sp.md#SP_AGA_01_13)).
- **Name agreement.** The `name` of an entry and the `name` of its document must be equal, otherwise the entry is refused.

### 01_14. DefinitionReport  {#SP_EDF_01_14}

Result of a check.

| Field | Type | Description |
|-------|------|-------------|
| ok | bool | No issue of severity `error` |
| issues | Issue[] | The Issue form of the glossary: code ([§03_01](#SP_EDF_03_01)), severity, message, fix hint; `at` = the path of the field (`pins[2].name`), and for `behaviour_error` also line and column in the text |
| name | DefinitionName? | When it could be read |
| pins, parameters, readings | name lists? | At the default values, when `ok` |
| stateNames, arrayNames | Identifier[]? | State variables and state arrays the behaviour declares, when `ok` |
| hasScript | bool | The behaviour text holds a script ([SP_EBL_01_05](./behaviour-language.sp.md#SP_EBL_01_05)), or, for a `circuit` behaviour, a definition it uses does, directly or through others. Consent is always that of the definition whose own text holds the script |

### 01_15. Library entry  {#SP_EDF_01_15}

The user library is the session tier of the kind `element` ([SP_SHM_01_05](./shared-models.sp.md#SP_SHM_01_05)). Every entry is kept in the application's persistent storage under a key made from the kind and the name, as its canonical text, and is read back at the start of the session.

Invariants:
- The library holds only definitions whose report is `ok`.
- An entry that cannot be read or checked at the start is left in the storage untouched, is not in the library, and is listed with its issues by `list`.
- The built-in set is not part of the library, and nothing is ever written to it at run time.

## 02. Contracts  {#SP_EDF_02}

### 02_01. checkDefinition and runCheck  {#SP_EDF_02_01}

> **Criticality:** critical

Purpose: decide whether a definition can be used, without storing it. Used by loading, the library, the definition editor and agents.

Input:
| Parameter | Type | Required | Constraints |
|-----------|------|----------|-------------|
| source | text \| DefinitionDocument | yes | text at most 256 KiB |
| place | `"builtin"` \| `"library"` \| a document | yes | Where names are looked up ([§02_03](#SP_EDF_02_03)); `"builtin"` only for the application's own set |
| pending | definitions and models of the same load or batch | no | Names that will exist; a `circuit` behaviour may use them |

Output: DefinitionReport. The call changes nothing.

Errors: none are raised; every failure is an issue of the report, also an input that is not JSON.

Processing logic:

    FUNCTION checkDefinition(source, place, pending):
        doc ← read source as JSON                       # failure → not_json, stop
        gate: schema.format, then major version         # unknown → format_unknown; newer major → version_newer; stop
        check every field against §01: presence, type, constraints, limits (§03_02)
        check names: forms, one namespace, reserved identifiers
        parse every expression; resolve its names        # draw-time names are resolved after the behaviour
        evaluate let, repeat, when, pin places and layout sizes at the default values
        check: pin count, no two pins at one place, whole cells, every default inside its range and choices
        IF builtin part present OR behaviour.kind = builtin: require place = "builtin"   # else builtin_only
        behaviour:
            equations → prepare the text with the pins (each with the parameters its repeat and when name, through let names too, and its number of instances at the default values), parameters, readings and let names (SP_EBL_02_01); its issues are behaviour_error; take stateNames, arrayNames, hasScript, usedPins, drivenPins
            circuit   → every inner type exists in place ∪ pending; its pins and property keys exist; no definition contains itself; every reading has a source
                        hasScript ← true when a definition it uses, directly or through others, holds a script
        resolve draw-time names of shapes against readings, stateNames and arrayNames
        check the Check part: structure only, it is not run
        RETURN report

`runCheck(source, place) → {case: string, passed: bool, got: number[], issues: Issue[]}[]` runs each case of `check` in a circuit of its own that is never shown: fixed step, from the initial state, and compares the values at the end. It is refused with `invalid_definition` when the report is not `ok`, and with `not_allowed` when the behaviour holds a script the user has not allowed. A case whose run stops with a solver error fails with that issue.

### 02_02. Loading definitions with a circuit  {#SP_EDF_02_02}

> **Criticality:** critical

Purpose: bring the definitions of a circuit file, a paste or an Undo snapshot into the document.

A definition entry or line is loaded as a model of the kind `element` under the rules of [SP_SHM_02_06](./shared-models.sp.md#SP_SHM_02_06), with these terms:
- its model line is the `@` line with the canonical text, so "equal definition" means equal definitions;
- it is linkable only while the circuit tier hides none of the definitions and models its `circuit` behaviour uses, directly or through other definitions;
- no agent call uses the mode `SESSION` for this kind, because its session tier is the user library ([§01_15](#SP_EDF_01_15)): `defineModel` and the agent path of `importCircuit` store a definition as one of the own definitions of the call's document, the active document when the call names none. The create-only rule holds against what that document sees: a name that its own definitions or the library hold with other content is `name_taken`, and an equal definition is accepted without a copy.

So a content replacement empties the circuit's own definitions first, an equal visible definition is linked and not copied, a paste that brings a different definition under a used name stores it under the first free `<name>-2`, `<name>-3`, … and the pasted elements use that name, and a load never changes the user library.

Additional rules:
1. **Check first.** Each definition is passed to `checkDefinition` with the document as place and the entries of the same load as pending. Definitions are read in file order, which puts dependencies first.
2. **Refused.** A definition whose report is not `ok` becomes a **refused entry** of the circuit tier: its text as read and its issues. It is never used, never linked, never copied to the library, and is written back unchanged. The user sees one message per load that names the refused definitions and their first issue; an import report gets one `value_adjusted` warning per entry.
3. **Unreadable name.** An entry or line whose name cannot be read is skipped and reported as other unreadable model lines are.
4. **Elements.** Each record of [§01_12](#SP_EDF_01_12) becomes an element whose status follows [§02_03](#SP_EDF_02_03). The element is created also when its definition is missing or refused.
5. **Late definition.** A definition that arrives after an element that names it is applied at the end of the load, when elements look their definitions up again, as for other models.

Errors: a load is never rejected because of a definition. The agent path of `importCircuit` is the exception, as for other model kinds: an entry that is not `ok` is `invalid_value` and rejects the import ([SP_AGA_03_12](./agent-api.sp.md#SP_AGA_03_12)).

### 02_03. Lookup and element status  {#SP_EDF_02_03}

Purpose: the definition a name means in a given place.

`resolve(place, name) → {status, definition?, issues?}`:

| Place | Search order |
|-------|--------------|
| a document | the document's own definitions (refused entries included), then the user library |
| `"library"` | the user library |

| Status | Condition |
|--------|-----------|
| `resolved` | A definition is found, its report is `ok`, and it is allowed ([SP_EBL_02_09](./behaviour-language.sp.md#SP_EBL_02_09)) |
| `not_allowed` | Found and `ok`, but it holds a script the user has not allowed |
| `refused` | A refused entry is found first |
| `missing` | Nothing is found |

A found entry ends the search: a refused entry of the circuit hides a library definition of the same name.

**Definitions inside a definition.** A definition with a `circuit` behaviour takes the worst status among its own and those of every definition it uses in the same place, directly or through others, in the order `missing`, `refused`, `not_allowed`, `resolved`. The issues name the inner definition. Its consent question ([SP_EBL_02_09](./behaviour-language.sp.md#SP_EBL_02_09)) lists every scripted definition it uses that is not allowed. So an element is never built with a placeholder inside it.

### 02_04. Library operations  {#SP_EDF_02_04}

Purpose: manage the definitions a user keeps between sessions.

| Operation | Input | Output | Effect |
|-----------|-------|--------|--------|
| list | — | `{name, summary, category, version, origin, hasScript}[]` sorted by name, and the unreadable stored entries with their issues | none |
| import | definition text; `replace: bool = false`; `from: document?` | `{name, report}` | adds the definition under its name. With `from`, the definitions and models its `circuit` behaviour uses that the library does not hold are taken from that document and stored with it ([SP_SHM_02_07](./shared-models.sp.md#SP_SHM_02_07)); they are the pending entries of its check |
| export | name | the definition as text: the document, indented, fields in the order of this specification | none |
| addFromCircuit | document, name | `{name, report}` | copies a circuit's own definition into the library, with the definitions and models its `circuit` behaviour uses ([SP_SHM_02_07](./shared-models.sp.md#SP_SHM_02_07)) |
| rename | old name, new name | `{name}` | the entry gets the new name; `circuit` behaviours of other library definitions that name it are rewritten to the new name |
| delete | name | — | removes the entry and its stored text |

Errors:
| Code | Condition | Guidance |
|------|-----------|----------|
| invalid_definition | The report is not `ok` (import, addFromCircuit) | The report is returned; nothing is stored |
| name_taken | The name is in the library and `replace` is false (import, addFromCircuit), or the new name is taken (rename) | The user is asked "A definition named X already exists. Replace it?"; an agent gets the error and never replaces |
| unknown_definition | The name is not in the library (export, rename, delete), or not among the circuit's own definitions (addFromCircuit) | — |
| invalid_name | The new name is not a DefinitionName | — |
| storage_failed | The persistent storage refused the write | The library is left as it was before the call |

- **Before an entry is replaced, renamed or deleted**, every open document that uses it gets it as one of its own definitions, with what it depends on ([SP_SHM_02_08](./shared-models.sp.md#SP_SHM_02_08)), so no open circuit changes.
- **Equal import.** Importing a definition equal to the stored one succeeds and changes nothing.
- **File name.** A definition file is suggested as `<name>.elm.json`. A file is recognised by `schema.format`, never by its name.

### 02_05. exportDefinition  {#SP_EDF_02_05}

Purpose: the definition of any type as a file.

Input: `type` — a built-in type name or alias, or a qualified type name with the document that gives it meaning; `format`: `"definition"` (default), `"spice"` or `"verilog-a"`. Output: the definition text in the form of library `export`; for the other formats the result of the exchange ([SP_MXC_02_07](./model-exchange.sp.md#SP_MXC_02_07), [SP_MXC_02_08](./model-exchange.sp.md#SP_MXC_02_08)).

- **Built-in type.** The output is the built-in definition without `builtin.drives` and `builtin.store`. Its `behaviour` is `builtin`, so the file documents the type and cannot be imported as a user definition (`builtin_only`).
- **Defined type.** The document of the resolved definition; a refused entry is exported as it was read.

Errors: `unknown_type`; with a `format` other than `"definition"` also `unknown_format` and `not_exportable` ([SP_MXC_03_01](./model-exchange.sp.md#SP_MXC_03_01)).

### 02_06. replaceDefinition  {#SP_EDF_02_06}

> **Criticality:** critical

Purpose: change the definition a circuit uses under one name, while elements use it. The definition editor and the command "use the library's version" call it.

Input: `document`; `name` — the name the document's elements use now; `definition` (text or document), whose own `name` may differ: then the entry and its elements take that name in the same step; `dryRun: bool = false`; `history: bool = true`. Output: `{report, changes: Change[]}`, where a Change is `{kind: "value_dropped" | "value_adjusted" | "connection_lost" | "slider_removed" | "plot_removed", element: Element ID, name: string?, at: cell point?}`; `name` is the parameter, pin or reading.

Errors: `invalid_definition` (the new one is not `ok`); `name_taken` (its `name` differs from `name` and is already among the document's own definitions); nothing changes.

Processing logic:

    FUNCTION replaceDefinition(document, name, definition):
        report ← checkDefinition(definition, document); IF NOT ok: FAIL invalid_definition
        IF definition.name ≠ name AND the document's own definitions hold definition.name: FAIL name_taken
        open one history step
        store the definition as the document's own under its own name, in place of the entry `name` and of a refused entry too
        FOR each element of the document with the name `name`, placeholders included:
            the element takes the definition's name
        IF definition.name ≠ name: the circuit behaviours of the document's other own definitions that name `name` are rewritten to the definition's name
            parameters: same name and same kind → value kept, then the value rule (§01_04);
                        new → default; gone or of another kind → dropped                 → Change value_dropped / value_adjusted
            unknown tokens kept by the element are tried as parameters again
            posts: recomputed from the layout
            FOR each old post where another element's post or a wire end lies:
                IF no new post of the element lies there                               → Change connection_lost {element, pin, at}
            sliders of the element: re-pointed by parameter name; removed when the parameter is gone or not adjustable   → Change slider_removed
            scope plots of the element: re-pointed by reading name; removed when the reading is gone                → Change plot_removed
            state: the initial state of the new behaviour
        close the history step; the circuit is analysed again
        RETURN report, changes

- One Undo restores the old definition, elements, sliders and plots together ([SP_UND](./commands-undo.sp.md)), because history snapshots carry definitions ([§01_13](#SP_EDF_01_13)).
- The user is shown the list of changes when it has a `connection_lost`, `value_dropped`, `slider_removed` or `plot_removed`.
- **A rename** changes no element of another definition: an inner element that named the old type names the new one, with the same pins and values. So it adds no Change, and a `dryRun` reports nothing for it.
- **`dryRun`.** The report and the changes are computed and nothing is changed: no definition is stored, no element, slider or plot is touched, no history step is opened. The definition editor shows this list before a save ([SP_DED_02_10](./definition-editor.sp.md#SP_DED_02_10)).
- **`history` = false.** The replacement is not a history step. Only the definition editor uses it, for the trial circuit of an editor document ([SP_DED_02_09](./definition-editor.sp.md#SP_DED_02_09)).

### 02_07. The defined element  {#SP_EDF_02_07}

Purpose: how an element of a defined type fulfils the element contract ([SP_ELB_02](./element-base.sp.md#SP_ELB_02)). No part of the simulator, the editor or the file formats treats it specially.

| Contract | Resolved element | Placeholder (`missing`, `refused`, `not_allowed`) |
|----------|------------------|---------------------------------------------------|
| Posts | from pins and layout, in post order | none |
| Drawing | the shapes of the symbol; for a `box` layout the chip drawing, then the shapes | a dashed box over its two points, at least two cells each way, with `?` and the definition name |
| Dialog | one row per present parameter, built from the Parameter ([SP_EIC_01_03](./edit-info-contract.sp.md#SP_EIC_01_03)): `choices` → list, `bool` → checkbox, `multiline` → text area, `quantity` → number with unit, `number` → number without unit, `text` → text; `min`/`max` and `slider` seed the range | one read-only row with the reason and the first issue |
| Information panel | [§01_08](#SP_EDF_01_08) | the definition name and the reason |
| Simulation | `equations`: the structured behaviour ([SP_EBL_02_04](./behaviour-language.sp.md#SP_EBL_02_04)); `circuit`: its inner elements, built and solved as those of a subcircuit, with internal nets | takes no part: no nodes, no matrix entries |
| Saving | [§01_12](#SP_EDF_01_12) | the record it was read from, unchanged; between formats, names are kept and values are written as text |
| Connectivity report | as any element; an unconnected `optional` pin is not an issue | one issue `definition_unusable` (warning) with the reason |

- **Refused values.** A parameter value under which a `repeat` is outside 0..256 or not whole, a pin place or a layout size is not a finite whole number, the pin count leaves 1..256, two pins share a place, a `circuit` behaviour names an instance of a repeated pin that is absent, or the behaviour cannot be structured ([SP_EBL_02_02](./behaviour-language.sp.md#SP_EBL_02_02)), is refused: the element keeps its previous value, and the caller gets `invalid_value` naming the parameter. The dialog shows the message and stays open.
- **Dependent rows.** Changing a parameter that a `when`, a `repeat` or the layout names rebuilds the dialog and recomputes the posts, as a row that reopens the dialog does today. When the change alters the set of present parameters, the sliders of the element are re-pointed by parameter name in the same step, as in [§02_06](#SP_EDF_02_06); a slider whose parameter is no longer present is removed, and the user is told which. The change and the sliders it moved or removed are one history step.
- **Placement.** A freshly placed element has the default values. With an `axis` layout a click without a drag gives the length `layout.length` to the right; with a `box` layout the size is that of the box.
- **Re-resolution.** When a definition of a name appears, changes or becomes allowed in a place — a library import, rename or delete, `replaceDefinition`, a paste, the user's consent to a script — every element of that name in the open documents that see the place takes its new status. A placeholder that becomes resolved is built from its kept names and values by the parameter rules of [§02_06](#SP_EDF_02_06); a resolved element that becomes a placeholder keeps its record.

### 02_08. Catalogue and placement  {#SP_EDF_02_08}

Purpose: defined types are listed and placed next to built-in ones.

- **Catalogue entry.** The TypeInfo ([SP_AGA_01_05](./agent-api.sp.md#SP_AGA_01_05)) of a defined type is derived from its definition:

| TypeInfo field | Source |
|----------------|--------|
| type | the qualified type name; `aliases` empty; `dumpCode` = `431` |
| idPrefix | `idPrefix` |
| geometry, pins, defaultSize, derivedPostsAtDefault | layout and pins at the default values ([§01_06](#SP_EDF_01_06)) |
| quantities | the standard quantities, then the reading names ([§01_08](#SP_EDF_01_08)) |
| properties | one PropertyInfo per parameter: `key` = `name`, `kind`, `default`, `unit`, `label`, `sliderMin`/`sliderMax` from `slider`, `choices` as given |
| summary (index form) | `summary` |

- **Scope of the catalogue.** The built-in types are the same for every document. The defined types of a document are those `resolve` finds for it with the status `resolved`; without a document, those of the library.
- **Add menu.** A menu "Defined elements" lists the resolved definitions of the active document and of the library, by `category`, then by `summary`. Choosing one arms the placement of its qualified type name. The menu is rebuilt when the active document or the library changes. In an editor document the type of its draft is listed first ([SP_DED_02_09](./definition-editor.sp.md#SP_DED_02_09)).
- **Factories.** Both element factories create a defined element for the text code `431` and for a JSON type that starts with `def:` ([RULE_ARCH_005](../.dev_flow/rules/architecture.md)).

### 02_09. Conformance of built-in definitions  {#SP_EDF_02_09}

Purpose: keep the shipped definition of a built-in type equal to what the code does, while the code is the source of a part.

`conformance(type) → Issue[]` compares the built-in definition with the type's catalogue entry measured from the code ([SP_AGA_02_01](./agent-api.sp.md#SP_AGA_02_01)):

| Part | Must agree |
|------|------------|
| Type table | `type`, `aliases`, `dumpCode`, `idPrefix`, and `summary` with the menu label |
| Pins | names in post order, and the places of the posts, at the default values |
| Parameters | for every property key: a parameter of that name with the same kind, default and unit. A parameter may add `label`, ranges, `choices` and help |
| Rows (`parameters` in `drives`) | the labels and kinds of the dialog rows, in order, at the default values |

- Every difference is an issue `conformance` that names the type and the field. The check runs over all built-in types in the test harness; the application does not run it.
- The first built-in definitions are produced by the application from the catalogue and a rendering of each type, and are then completed by hand ([C_EDF_03_01](./element-definitions.concept.md#C_EDF_03_01)).
- **Availability.** The built-in set is readable before the first circuit is loaded.

### 02_10. Changes to other specifications  {#SP_EDF_02_10}

These contracts change with this specification. The plan applies each change to its document before any code.

| Document | Change |
|----------|--------|
| [SP_SHM_01_05](./shared-models.sp.md#SP_SHM_01_05) | A fifth kind `element`; its session tier is persistent ([§01_15](#SP_EDF_01_15)); a tier may hold a refused entry |
| [SP_SHM_02_06](./shared-models.sp.md#SP_SHM_02_06) | For the kind `element` the row of agent `importCircuit` has the mode `CIRCUIT`: no load writes the session tier of this kind ([§02_02](#SP_EDF_02_02)) |
| [SP_IOF_01_04](./io-framework.sp.md#SP_IOF_01_04), [SP_IOF_01_05](./io-framework.sp.md#SP_IOF_01_05) | `models` entries of the kind `element`; element types `def:<name>`; text record `431` and line `@`; scope value codes from 16 |
| [SP_AGA_01_05](./agent-api.sp.md#SP_AGA_01_05), [SP_AGA_02_01](./agent-api.sp.md#SP_AGA_02_01) | `listTypes` and `describeType` take an optional document and include its defined types; PropertyInfo `choices` for a parameter with `choices` |
| [SP_AGA_01_13](./agent-api.sp.md#SP_AGA_01_13), [SP_AGA_03_11](./agent-api.sp.md#SP_AGA_03_11) | Model kind `element` in `defineModel`, `listModels`, AgentCircuit `models`, create-only; "Scope": a definition an agent defines is its document's own, never the session's ([§02_02](#SP_EDF_02_02)); a new call for `checkDefinition`; library `list`, `import` (never `replace`), `export` |
| [SP_AGA_03_05](./agent-api.sp.md#SP_AGA_03_05), [SP_AGA_03_06](./agent-api.sp.md#SP_AGA_03_06) | Connectivity issue `definition_unusable`; error codes `invalid_definition`, `unknown_definition`, `invalid_name`, `storage_failed`, `not_allowed` |
| [SP_SCP](./scope-visualization.sp.md) | Plot value codes from 16 for the readings of a defined element; a reading's `unit` labels its plot, also outside V, A, W and Ohm ([§01_08](#SP_EDF_01_08)) |
| [SP_ADJ](./adjustable-sliders.sp.md) | The sliders of a defined element are re-pointed by parameter name when its definition is replaced or its set of present parameters changes ([§02_06](#SP_EDF_02_06), [§02_07](#SP_EDF_02_07)) |
| [SP_EIC_01_03](./edit-info-contract.sp.md#SP_EIC_01_03) | A read-only text row, for the placeholder |

## 03. Validation Rules  {#SP_EDF_03}

### 03_01. Issue codes of a check  {#SP_EDF_03_01}

Every code is of severity `error` unless marked.

| Code | Condition |
|------|-----------|
| not_json | The source is empty or is not a JSON object |
| format_unknown | `schema` is absent, or `schema.format` is not `circuitjs-element`, or `schema.version` is not `MAJOR.MINOR` |
| version_newer | The major version is higher than the application's; the message names both versions |
| field_missing | A required field is absent |
| field_invalid | A field has another type, a value outside its constraints, or is not allowed with the kind or layout it stands in |
| name_invalid | A name does not have its form, or is reserved |
| name_repeated | Two names of one namespace are equal, or two pin names, or a repeated pin name collides with another pin name |
| expression_error | An expression does not parse, names something unknown or not allowed where it stands, or is not finite at the default values |
| default_out_of_range | A default is outside `min`..`max`, not whole for `integer`, or not among `choices` |
| pin_place | A pin is not at a whole cell, two present pins share a place, or no pin is present at the default values |
| behaviour_error | An issue of the behaviour text, with its rule ([SP_EBL_03_01](./behaviour-language.sp.md#SP_EBL_03_01)), line and column |
| unknown_type | An inner element names a type that does not exist in the place, or cannot be inside a definition |
| unknown_property | An inner element names a pin or a property key its type does not have, or leaves a pin out |
| cycle | The definition contains itself |
| builtin_only | A `builtin` behaviour or a BuiltinPart outside the built-in set |
| too_large | A limit of [§03_02](#SP_EDF_03_02) is exceeded |
| minor_newer (info) | The minor version is higher than the application's; unknown fields are kept |
| pin_unused (warning) | A pin that an `equations` behaviour neither reads nor contributes to, or that no inner pin of a `circuit` behaviour is connected to |
| pin_open (info) | A pin that an `equations` behaviour reads and gives no contribution: an input that draws no current, which is normal for a logic input ([C_EBL_03_05](./behaviour-language.concept.md#C_EBL_03_05)) |

One parse rule serves every reader: files, circuit entries, text lines, the library storage and agent calls all pass through `checkDefinition`.

### 03_02. Limits  {#SP_EDF_03_02}

| Item | Limit |
|------|-------|
| Definition text | 256 KiB |
| `equations` text | 64 KiB |
| Pins after repetition | 256 |
| Parameters / readings / `let` names | 100 / 32 / 32 |
| Shapes; points of one shape; repetitions of one shape; dots of one `grid` | 500; 64; 256; 16 384 |
| Inner elements of a `circuit` behaviour | 500 |
| Depth of definitions inside definitions | 8 |

### 03_03. Who may write what  {#SP_EDF_03_03}

| Place | Written by | Never written by |
|-------|------------|------------------|
| Built-in set | a release of the application | any operation at run time |
| User library | the user's commands of [§02_04](#SP_EDF_02_04); an agent's `import` without `replace` | a load, a paste, Undo, an agent's replace, rename or delete |
| A circuit's own definitions | loads of that document, pastes into it, `replaceDefinition`, an agent's create-only `defineModel` and `importCircuit` | another document |
| Persistent storage of the library | the library operations only | — |

- A definition from a circuit reaches the library only through `addFromCircuit`.
- A definition is never stored in the library, and never used, before its report is `ok`.
- Text of a definition is never passed to the page as code, and never built into markup without escaping: `summary`, `label`, `description` and `text` strings are shown as plain text.

## 04. State Transitions  {#SP_EDF_04}

### 04_01. A definition across its places  {#SP_EDF_04_01}

    [file] --import--> [library] --place an element--> [linked by a circuit]
    [circuit file] --load--> [circuit's own]  or  [refused entry]
    [circuit's own] --addFromCircuit--> [library]
    [library] --export--> [file]

| From | To | Condition | Side effects |
|------|----|-----------|--------------|
| file | library | `import`, report `ok`, name free or replacement confirmed | stored; open documents that used the old entry get it as their own; placeholders of that name are re-resolved |
| library | linked by a circuit | an element of that type is placed, and the circuit has no own definition of the name | nothing is copied; the definition is written with the circuit when it is saved |
| linked | circuit's own | the library entry is about to be replaced, renamed or deleted | the circuit gets a copy; its elements do not change |
| circuit file | circuit's own | load, report `ok`, and no equal visible definition | — |
| circuit file | refused entry | load, report not `ok` | message; elements of the name are placeholders |
| refused entry | circuit's own | `replaceDefinition` with a definition that is `ok` | the elements are re-resolved |
| circuit's own | — | content replacement of the document, or the document closes | the entry goes with the document |
| library | — | `delete` | the stored text is removed; open documents that used it keep a copy |

The application stopping in the middle of a library write leaves either the old or the new stored text of that entry, never a part of one. An entry found unreadable at the next start follows [§01_15](#SP_EDF_01_15).

### 04_02. Status of a placed element  {#SP_EDF_04_02}

    [resolved] <--re-resolution--> [missing | refused | not_allowed]

| From | To | Condition | Side effects |
|------|----|-----------|--------------|
| — | any | the element is loaded, pasted or placed | status by `resolve` ([§02_03](#SP_EDF_02_03)) |
| placeholder | resolved | re-resolution finds a usable definition ([§02_07](#SP_EDF_02_07)) | posts appear at their places; wires that end there are connected again; the circuit is analysed again |
| resolved | placeholder | its definition is gone or was replaced by a refused entry (a paste or an Undo that removes it) | posts disappear; the record is kept; the circuit is analysed again |

A status change by a load or a library operation is not a history step of its own.

### 04_03. Stages of a built-in type  {#SP_EDF_04_03}

| Stage | `drives` | `behaviour` | Source of each part |
|-------|----------|-------------|---------------------|
| Described | `[]` | `builtin` | everything from the code; the definition is checked by conformance |
| Parameters from data | `["parameters"]` | `builtin` | dialog rows, defaults, both saved forms and the catalogue properties from the definition |
| Symbol from data | `["parameters", "symbol"]` | `builtin` | also posts and drawing from the definition |
| Moved | — | `equations` | everything from the definition; the BuiltinPart keeps only the type table fields |

- A type advances one stage at a time and may stay at any stage; the 21 types that are part of the application and the 11 with their own mouse handling stay at Described ([C_EDF_01_02](./element-definitions.concept.md#C_EDF_01_02)).
- **Entering "Parameters from data"** needs: the text and JSON round trip of the example circuits unchanged, and conformance of the rows.
- **Entering "Symbol from data"** needs: equal posts for every configuration in the example circuits, and the developer's acceptance of the picture.
- **Entering "Moved"** needs the reference comparison ([C_EDF_03_04](./element-definitions.concept.md#C_EDF_03_04)).
- A stage is left backwards by removing the part from `drives`, or by naming the `builtin` behaviour again, while the code version exists.

## 05. Verification Criteria  {#SP_EDF_05}

### 05_01. Functional Expectations  {#SP_EDF_05_01}

| Contract | Scenario | Input | Expected outcome | Test |
|----------|----------|-------|------------------|------|
| checkDefinition | Valid definitions | one `axis` definition with a repeated pin, one `box` definition, one `circuit` behaviour | `ok`, pins and parameters as declared | keep |
| checkDefinition | Each error code | one faulty document per code of [§03_01](#SP_EDF_03_01) | that code, with the path of the field; nothing stored | keep |
| checkDefinition | Newer versions | `schema.version` 2.0; 1.7 with an unknown field | `version_newer`; `ok` with `minor_newer`, and the field survives import and export | — |
| Loading | Circuit with its definition | a file with one definition and two elements | elements resolved; library unchanged | — |
| Loading | Refused definition | a file whose definition has a cycle | one message; elements are placeholders; saving gives the same definition text and element records | keep |
| Loading | Paste with a different definition of a used name | copy from document A into B | B has `<name>-2`; pasted elements use it; older elements unchanged | — |
| resolve | Circuit before library | the same name in both, different | the circuit's own definition | — |
| Library | import, export, rename, delete | a valid file | stored, listed, the exported text equals the canonical content; survives a restart | — |
| Library | Name taken | import of a different definition, `replace` false | `name_taken`; the library unchanged | — |
| replaceDefinition | Parameter and pin changes | new version: one parameter added, one removed, one pin moved | values kept by name; `value_dropped`, `connection_lost`; one Undo restores all | keep |
| Defined element | Round trip | text → JSON → text of a circuit with defined elements | equal text | keep |
| Catalogue | Defined type | `describeType("def:X", doc)` | TypeInfo by [§02_08](#SP_EDF_02_08) | — |
| exportDefinition | Built-in type | every type of the catalogue | a document that passes the check with place `builtin` | keep |
| Conformance | All built-in types | the shipped set | no issue | keep |

### 05_02. Invariant Checks  {#SP_EDF_05_02}

| Invariant | Verification method | Test |
|-----------|---------------------|------|
| A load never changes the user library | list the library before and after loading a file with definitions | keep |
| One circuit never changes another | two documents with different definitions of one name; edit one, read the other | — |
| `checkDefinition` and `runCheck` change nothing | compare the tiers, the storage and the open documents before and after | — |
| A placeholder is saved unchanged | load and save a file without its definition, in both formats; compare the records | keep |
| Circuits without defined elements are written as before | the round trip of the example circuits gives the same text | keep |
| A type with `drives` keeps its saved forms | the same round trip, before and after the type changes stage | keep |
| Unknown fields survive | import and export a definition with an unknown field at three levels | — |
| The built-in set is never written | no operation of this specification takes it as a target | — |

### 05_03. Integration Scenarios  {#SP_EDF_05_03}

| Scenario | Preconditions | Steps | Expected result | Test |
|----------|--------------|-------|-----------------|------|
| A foreign circuit | empty library | open a file with a definition; place one more element of it; save; restart; open | the same circuit and result; the library still empty | — |
| From circuit to library | the file above is open | `addFromCircuit`; new document; place the element | the element works in the new document; saving it writes the definition | — |
| Undo across a definition change | a circuit with elements, a slider and a scope plot of a defined type | `replaceDefinition`; Undo; Redo | each state complete: definition, elements, slider, plot | keep |
| A definition arrives later | a circuit with placeholders of `def:X` | import X into the library | the placeholders become elements and connect to the wires at their posts | — |
| Agent creates and uses a type | — | `checkDefinition`; `defineModel` of kind `element`; `add` an element of `def:X`; run | the element simulates; a second `defineModel` with a different definition is `name_taken` | — |
| An older build | a file with defined elements | open it in a build without this feature | the other elements load; the defined ones are reported as skipped | — |

### 05_04. Edge Cases and Boundaries  {#SP_EDF_05_04}

| Case | Input | Expected behavior | Test |
|------|-------|-------------------|------|
| Repeat count 0 | a gate parameter set to 0 inputs | the pin is absent; refused when no pin is left | — |
| Value that breaks the layout | a parameter that puts two pins at one place | `invalid_value`; the previous value stays | keep |
| Definition at the size limit | 256 KiB; one byte more | accepted; `too_large` | — |
| Depth of definitions | 8 levels; 9 levels | accepted; `too_large` | — |
| A refused entry hides the library | a refused `X` in the circuit, a good `X` in the library | elements are `refused`; "use the library's version" resolves them | — |
| Unknown token | a text record with `zz=1` that names no parameter | kept and written back; used when a later definition has `zz` | — |
| Storage refuses a write | the persistent storage is full | `storage_failed`; the library as before | — |
| Stored entry damaged | a stored text cut in half | not in the library; listed with `not_json`; the storage untouched | — |
| Non-finite draw-time value | a shape whose radius divides by a state variable that is 0 | that shape is not drawn in that frame; nothing else changes | — |

## 06. Reversibility  {#SP_EDF_06}

### 06_01. Rollback Strategy  {#SP_EDF_06_01}

| Aspect | Rollback approach |
|--------|-------------------|
| Data/state changes | Circuits without defined elements are written exactly as before, so they need nothing. Circuits with defined elements keep loading in a build without the feature, which skips those elements and lines and reports them |
| Artifacts | The stored library entries stay in the persistent storage under their own keys and are ignored by a build without the feature; a later build reads them again. The built-in definition files are removed with the feature |
| Dependent modules | [C_EBL](./behaviour-language.concept.md), [C_DED](./definition-editor.concept.md) and [C_MXC](./model-exchange.concept.md) cannot exist without this specification. The kind `element` is removed from the model kinds |
| External contracts | The Agent API loses the kind `element`, the `def:` types and the definition calls; the text code `431` and the line `@` stay reserved |
| Built-in types | A type goes back one stage by its `drives` or its behaviour ([§04_03](#SP_EDF_04_03)) while its code exists. After the code of a moved type is removed, going back means restoring that code from the repository |

A full rollback after users have saved circuits with defined elements loses those elements when such a circuit is opened and saved again by a build without the feature. The minimum safe state is therefore to keep reading record `431` and line `@` as placeholders.

## 07. Design Decisions  {#SP_EDF_DEC}

### DEC_01 — What is the form of a definition?  {#SP_EDF_DEC_01}

> **Status:** resolved (agent)
> **Date:** 2026-12-24
> **Decision owner:** agent (SpecAuthor)
> **Level:** specification

**Question:** Is a definition a JSON document, a text in a syntax of its own, or a Verilog-A file with extra attributes?

**Options considered:**
| Option | Consequence |
|--------|-------------|
| A — A JSON document; the behaviour is a text field in it | Fits the `models` section of circuit files and agent calls; unknown fields survive; the visual editor writes structure, not text |
| B — One text syntax for everything | Pleasant to write by hand; a second parser for pins, parameters and symbol; hard to keep unknown parts |
| C — A Verilog-A file with attributes | Close to a standard; no place for symbol, dialog and layout |

**Decision:** A
**Rationale:** The interface is edited visually ([C_EDF_DEC_04](./element-definitions.concept.md#C_EDF_DEC_04)), so its form should suit programs; the part people write, the behaviour, stays plain text.
**Rejected because:** B needs a parser that only this format uses. C leaves most of the interface outside the file.

### DEC_02 — How does a symbol follow the placement?  {#SP_EDF_DEC_02}

> **Status:** resolved (agent)
> **Date:** 2026-12-24
> **Decision owner:** agent (SpecAuthor)
> **Level:** specification

**Question:** Which layouts does a definition have?

**Options considered:**
| Option | Consequence |
|--------|-------------|
| A — Two: `axis` (along the two points, three frames) and `box` (the chip rectangle) | Covers stretched two-terminal parts, three-terminal devices, gates and chips; `box` needs no drawing |
| B — `box` only | Smallest; no resistor, transistor or gate could ever move to data |
| C — Free coordinates with a rotation | One rule; an element cannot stretch between its points, as every two-terminal element does today |

**Decision:** A
**Rationale:** A trial expressed a gate with 2 to 5 inputs, with post places equal to the code, and a contact drawn by its state (`.dev_flow/cache/element-def-spike/symtrial.mjs`). The trial proves the post places and the drawing by state; its field names are those of the trial, and the fields of this specification are the ones of [§01_06](#SP_EDF_01_06).
**Rejected because:** B excludes most built-in types. C changes how elements are placed and wired.

### DEC_03 — How does an element name its definition?  {#SP_EDF_DEC_03}

> **Status:** resolved (agent)
> **Date:** 2026-12-24
> **Decision owner:** agent (SpecAuthor)
> **Level:** specification

**Question:** The concept keeps built-in and defined names apart. In what form?

**Options considered:**
| Option | Consequence |
|--------|-------------|
| A — One string, `def:<name>`, wherever a type is named | Every place that takes a type name works unchanged: JSON `type`, agent calls, catalogue, placement mode |
| B — A fixed type `Defined` and a separate field for the name | Every such place needs a second field |

**Decision:** A
**Rationale:** The type name is passed through many contracts as one string.
**Rejected because:** B changes each of those contracts.

### DEC_04 — How are parameter values written in the text format?  {#SP_EDF_DEC_04}

> **Status:** resolved (agent)
> **Date:** 2026-12-24
> **Decision owner:** agent (SpecAuthor)
> **Level:** specification

**Question:** By position, as existing elements, or by name?

**Options considered:**
| Option | Consequence |
|--------|-------------|
| A — `name=value` tokens | A record stays meaningful without its definition and after the definition changes; longer lines |
| B — By position in the parameter list | Shortest; a changed or missing definition makes the values unreadable |

**Decision:** A
**Rationale:** A placeholder must keep and return its values, and a replaced definition must find them by name.
**Rejected because:** B breaks both cases.

### DEC_05 — Does a placeholder keep posts?  {#SP_EDF_DEC_05}

> **Status:** resolved (agent)
> **Date:** 2026-12-24
> **Decision owner:** agent (SpecAuthor)
> **Level:** specification
> **Concept question:** the concept keeps such an element "with its connections"; what that means is the developer's, recorded as [C_EDF_DEC_06](./element-definitions.concept.md#C_EDF_DEC_06) (`proposed`)

**Question:** An element without a usable definition cannot compute its posts. Are they stored in its record?

**Options considered:**
| Option | Consequence |
|--------|-------------|
| A — No posts; wires keep their own ends and connect again when the definition returns | Records stay as small as other elements'; the circuit around is open at that place meanwhile |
| B — Post places written in every record | Connections visible without the definition; every record grows, and stored places can disagree with the layout |

**Decision:** A
**Rationale:** The placeholder takes no part in the simulation either way; the wires already hold the places.
**Rejected because:** B stores derived data that can go stale.

### DEC_06 — How do built-in types get their definitions?  {#SP_EDF_DEC_06}

> **Status:** resolved (agent)
> **Date:** 2026-12-24
> **Decision owner:** agent (SpecAuthor)
> **Level:** specification

**Question:** Is the definition of a built-in type a shipped file, and when does the application start to use it?

**Options considered:**
| Option | Consequence |
|--------|-------------|
| A — Shipped files for all types; each part (parameters, symbol, behaviour) is taken from the file only after its stage is entered; conformance guards the rest | Every type is described from the first release; each step is small and reversible |
| B — Generated at run time from the code until a type moves completely | No drift; hand-made labels and symbols have nowhere to live; a type moves in one large step |
| C — All types switch to data at once | One release; 140 types of risk together |

**Decision:** A
**Rationale:** The concept moves types one at a time ([C_EDF_DEC_01](./element-definitions.concept.md#C_EDF_DEC_01)); stages make the interface movable before the behaviour language exists.
**Rejected because:** B gives no place for the hand-completed parts. C cannot be compared type by type.

### DEC_07 — How do sliders and scope plots refer to a defined element?  {#SP_EDF_DEC_07}

> **Status:** resolved (agent)
> **Date:** 2026-12-24
> **Decision owner:** agent (SpecAuthor)
> **Level:** specification

**Question:** Saved sliders name a dialog row by number, and scope plots a value by code. Do defined elements keep that?

**Options considered:**
| Option | Consequence |
|--------|-------------|
| A — Keep numbers in files (row of the present parameters; code 16 + reading); re-point by name when a definition is replaced | Both circuit formats and both subsystems unchanged |
| B — Names in files | Robust to any change; a new form in two formats, the slider and the scope code |

**Decision:** A
**Rationale:** A file carries its definitions and the parameter values, so the numbers in it always agree with them. In a running circuit they can diverge at two moments, a replacement of the definition and a change of the set of present parameters, and both re-point the sliders by name.
**Rejected because:** B changes two saved forms for no case that A leaves open.

### DEC_08 — What is the form of a `circuit` behaviour?  {#SP_EDF_DEC_08}

> **Status:** resolved (agent)
> **Date:** 2026-12-24
> **Decision owner:** agent (SpecAuthor)
> **Level:** specification

**Question:** A list of elements joined by named nets, or the saved form of today's subcircuits?

**Options considered:**
| Option | Consequence |
|--------|-------------|
| A — Elements with named nets and properties, where a property may be an expression of the outer parameters | Readable; parameters reach inner elements; the natural target of a SPICE import |
| B — The subcircuit model line | Exists already; positional text records without names; no parameters |

**Decision:** A
**Rationale:** An imported SPICE subcircuit has parameters and nets, not positions ([C_MXC](./model-exchange.concept.md)). Subcircuits of the kind `subcircuit` stay as they are.
**Rejected because:** B cannot pass a parameter inside.

### DEC_09 — Where is the user library kept?  {#SP_EDF_DEC_09}

> **Status:** resolved (agent)
> **Date:** 2026-12-24
> **Decision owner:** agent (SpecAuthor)
> **Level:** specification

**Question:** In the application's storage, or as a folder of files?

**Options considered:**
| Option | Consequence |
|--------|-------------|
| A — The application's persistent storage, one entry per definition; files through import and export | Works the same in the desktop and the browser build; stored subcircuits already live there |
| B — A folder of definition files | Users manage files directly; desktop only; the folder can change behind the application |

**Decision:** A
**Rationale:** One behaviour for both builds, and one rule for all stored models.
**Rejected because:** B has no browser form and needs watching of the folder.

## Changelog

| Date | Change |
|------|--------|
| 2026-12-24 | Initial version |
| 2026-12-24 | With [SP_EBL](./behaviour-language.sp.md): state arrays in the report and in draw-time names, shape `grid`, a value the behaviour cannot be structured with is refused, links to the language specification |
| 2026-12-24 | With [SP_DED](./definition-editor.sp.md): `replaceDefinition` takes `dryRun` and `history`; the add menu of an editor document lists its draft first |
| 2026-12-24 | With [SP_MXC](./model-exchange.sp.md): field `internal`; `exportDefinition` takes `format` |
| 2026-12-24 | Pre-commit review: agent-defined definitions belong to the document; more reserved names; sliders follow parameters; status counts inner definitions; `replaceDefinition` renames; `import` takes `from`; `pin_open` |
