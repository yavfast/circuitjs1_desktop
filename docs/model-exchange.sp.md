# Model Exchange — Specification  {#SP_MXC}

> **Code:** SP_MXC
> **Status:** draft
> **Created:** 2026-12-24
> **Updated:** 2026-12-26
>
> **Concept:** [C_MXC](./model-exchange.concept.md)
> **Depends on:** [SP_EDF](./element-definitions.sp.md) (definitions, the library, the check), [SP_EBL](./behaviour-language.sp.md) (equations), [SP_DED](./definition-editor.sp.md) (correction of pins), [SP_SHM](./shared-models.sp.md) (diode and transistor models, naming), [SP_AGA](./agent-api.sp.md) (model parameters, type names, agent calls)
> **Used by:** —
> **Plan:** to be created
>
> Defines the translation of foreign element models: which SPICE statements are read and what each becomes, the device templates for models the built-in elements cannot hold, the report of everything changed or left out, the proposal of pins, and the writing of SPICE subcircuits and Verilog-A modules. Read it before adding a reader or a writer of a foreign model format.

## Contents

- [01. Data Structures](#SP_MXC_01) — stages, items, report, SPICE text, statements, device models, templates, expressions, source part, Verilog-A subset
- [02. Contracts](#SP_MXC_02) — inspect, import, translation of models and subcircuits, pin proposal, storing, export, user interface, agent calls, changes to other specifications
- [03. Validation Rules](#SP_MXC_03) — report codes, limits, what is never done
- [04. State Transitions](#SP_MXC_04) — outcome of an item
- [05. Verification Criteria](#SP_MXC_05) — functional, invariants, integration, edge cases
- [06. Reversibility](#SP_MXC_06) — rollback
- [07. Design Decisions](#SP_MXC_DEC) — six decisions of this specification

## 01. Data Structures  {#SP_MXC_01}

> Implements: [C_MXC_02](./model-exchange.concept.md#C_MXC_02)

### 01_01. Formats and stages  {#SP_MXC_01_01}

| Stage | Format | Direction | Covered |
|-------|--------|-----------|---------|
| 1 | `spice` | import | device models and subcircuits of the core ([§01_05](#SP_MXC_01_05)) |
| 1 | `spice` | export | definitions with a `circuit` behaviour; diode and transistor models; copies of the device templates |
| 2 | `verilog-a` | export | definitions with an `equations` behaviour inside the subset ([§01_10](#SP_MXC_01_10)) |
| 3 | `verilog-a` | import | modules inside the same subset |

A stage is complete on its own and is released without the later ones ([C_MXC_DEC_01](./model-exchange.concept.md#C_MXC_DEC_01)). A request for a format and direction that the build does not have is refused with `unknown_format`.

### 01_02. ForeignItem  {#SP_MXC_01_02}

One importable thing found in a file.

| Field | Type | Description |
|-------|------|-------------|
| id | string | `<kind>:<name>` in lower case; unique in the file, the later of two equal names is `…#2` |
| kind | `"model"` \| `"subcircuit"` \| `"module"` | — |
| name | string | As written in the file |
| device | `"diode"` \| `"npn"` \| `"pnp"` \| `"nmos"` \| `"pmos"` \| `"njf"` \| `"pjf"` \| other text | `model` only: the type word of the statement |
| pins | string[] | `subcircuit`, `module`: the node or port names of the header, in order |
| parameters | `{name, default}[]` | Parameters of the header |
| needs | id[] | Other items of the file it uses; they are imported with it |
| line | int | First line of the item |
| importable | bool | False when the reading already found an error for it |

### 01_03. ReportItem  {#SP_MXC_01_03}

The Issue form of the glossary with a place in the foreign text.

| Field | Type | Description |
|-------|------|-------------|
| code | string | [§03_01](#SP_MXC_03_01) |
| severity | `"error"` \| `"warning"` \| `"info"` | An `error` means the item is not produced |
| item | id? | Absent for an issue of the whole file |
| line, column | int? | From 1, in the file as given; a continued statement reports its own line |
| source | string? | The statement or token, at most 80 chars |
| message | string | Names the construct and what was done with it |

- **Nothing silent.** Every statement of a chosen item is either translated exactly, or has a ReportItem ([C_MXC_01_01](./model-exchange.concept.md#C_MXC_01_01)).
- **Order.** Items of the file first, then by item in file order, then by line.

### 01_04. ImportResult and ExportResult  {#SP_MXC_01_04}

ImportResult, one per chosen item and one per needed item:

| Field | Type | Description |
|-------|------|-------------|
| id | id | — |
| outcome | `"model"` \| `"definition"` \| `"refused"` | — |
| name | ModelName | The name it has here ([§02_06](#SP_MXC_02_06)) |
| modelKind | `"diode"` \| `"transistor"` | `model` only |
| model | ModelSpec | `model` only ([SP_AGA_01_13](./agent-api.sp.md#SP_AGA_01_13)) |
| definition | DefinitionDocument | `definition` only; it has passed `checkDefinition` |
| parts | DefinitionDocument[] | Internal definitions it needs ([§01_09](#SP_MXC_01_09)), dependencies first |
| simplified | bool | A parameter with an effect was not applied ([§02_03](#SP_MXC_02_03)) |
| pinNotes | `{pin, text}[]` | For the definition editor ([SP_DED_01_02](./definition-editor.sp.md#SP_DED_01_02)) |
| stored | bool | Whether the result was stored by the call |

ExportResult: `{text: string, fileName: string, report: ReportItem[]}`; `text` is absent when the report has an `error`.

### 01_05. SPICE text and the core  {#SP_MXC_01_05}

**Text rules.**
- Letter case has no meaning outside quoted file names. Names are kept as first written.
- A statement is one line with its continuation lines; a continuation line begins with `+`.
- A line that begins with `*` is a comment. `;` begins a comment to the end of the line. `$` begins one when a space or the line start stands before it.
- The first line of a file is a title and is skipped, unless it begins with `.` or `*`.
- **Numbers.** A number may be followed by a scale: `T` 1e12, `G` 1e9, `MEG` 1e6, `K` 1e3, `M` 1e-3, `MIL` 25.4e-6, `U` 1e-6, `N` 1e-9, `P` 1e-12, `F` 1e-15. Letters after the scale are a unit and are ignored (`10pF`, `1kOhm`). Every number is written into the result as a plain number, because the scale letters of the behaviour language differ ([SP_EBL_01_01](./behaviour-language.sp.md#SP_EBL_01_01)).
- **Expressions** stand in `{ }` or in single quotes, and after `=` in a behavioural source.
- **Ground** is the node `0`; `gnd` is ground only in the dialect `ltspice`.

**Statements of the core.** Everything else is outside the core ([§02_04](#SP_MXC_02_04) "Outside the core").

| Statement | Read as |
|-----------|---------|
| `.model <name> <type>(<key>=<value> …)` with the type `D`, `NPN`, `PNP`, `NMOS`, `PMOS`, `NJF`, `PJF` | A device model ([§01_06](#SP_MXC_01_06)); parentheses optional |
| `.subckt <name> <nodes…> [params:] [<key>=<value> …]` … `.ends` | A subcircuit; a parameter list with or without the word `params:` |
| `.param <key>=<value> …` | Inside a subcircuit: a derived value, substituted into every use. Outside: a value of the file, substituted the same way |
| `.include <file>`, `.lib <file>` | A reference to another file ([§02_01](#SP_MXC_02_01)) |
| `.lib <section>` … `.endl` | A section; its items are listed with the section name |
| `.end` | End of the text |
| `R`, `C`, `L` lines | Resistor, capacitor, inductor: two nodes and a value; `IC=` on `C` and `L` |
| `V`, `I` lines | A source with a `DC` value or a bare value |
| `E`, `G` lines | Voltage-controlled source: linear (`<n+> <n-> <c+> <c-> <gain>`), `VALUE={…}`, `POLY(n)` |
| `F`, `H` lines | Current-controlled source: linear (`<n+> <n-> <V name> <gain>`), `POLY(n)` |
| `B` lines | Behavioural source `V=<expr>` or `I=<expr>` |
| `D`, `Q`, `M`, `J` lines | A device with its model name; `Q` with an optional fourth node and area; `M` with `W=`, `L=`, `M=`; `D` and `J` with an optional area |
| `X` lines | An instance of a subcircuit with parameter values |

### 01_06. Device models  {#SP_MXC_01_06}

For each device kind: the parameters the built-in model of the application holds, the parameters the template adds, and those that are **neutral** at the stated value.

| Kind | Built-in model keeps | Template adds (default) | Neutral |
|------|----------------------|--------------------------|---------|
| Diode `D` | `IS`, `RS`, `N`, `BV` — the SPICE column of [SP_AGA_01_13](./agent-api.sp.md#SP_AGA_01_13) | `IBV` (1e-3), `CJO` (0), `VJ` (1), `M` (0.5), `FC` (0.5), `TT` (0), area (1) | `IBV` without `BV` |
| Bipolar `NPN`, `PNP` | `IS`, `BR`, `NF`, `NR`, `ISE`, `ISC`, `NE`, `NC`, `VAF`, `VAR`, `IKF`, `IKR`; `BF` is the element's `beta` | `BF` (100), `RB`, `RC`, `RE` (0), `CJE`, `CJC` (0), `VJE`, `VJC` (0.75), `MJE`, `MJC` (0.33), `FC` (0.5), `TF`, `TR` (0), area (1) | `IRB`, `RBM` equal to `RB` or absent; `XTF`, `VTF`, `ITF`, `PTF`, `CJS` at 0; `XCJC` at 1 |
| MOS level 1 `NMOS`, `PMOS` | — | `VTO` (0), `KP` (2e-5), `LAMBDA` (0), `GAMMA` (0), `PHI` (0.6), `W`, `L` (1e-4), `RD`, `RS` (0), `IS` (1e-14), `CBD`, `CBS` (0), `PB` (0.8), `MJ` (0.5), `CGSO`, `CGDO` (0), multiplier (1) | `LEVEL` at 1; `CGBO`, `CJ`, `CJSW`, `RSH` at 0; `TOX`, `UO` when `KP` is given; `NSUB` when `GAMMA` and `PHI` are given |
| Junction FET `NJF`, `PJF` | — | `VTO` (−2), `BETA` (1e-4), `LAMBDA` (0), `RD`, `RS` (0), `IS` (1e-14), `CGS`, `CGD` (0), `PB` (1), area (1) | `B` at 0 or absent |

In every kind: `TNOM`, `EG`, `XTI`, `XTB` and the other temperature coefficients are reported with `temperature_fixed`, and `KF`, `AF` with `noise_ignored`; neither makes a model simplified. The application simulates at one temperature, the one its thermal voltage stands for ([SP_EBL_01_04](./behaviour-language.sp.md#SP_EBL_01_04)), and takes every model at its nominal values.

### 01_07. Device templates  {#SP_MXC_01_07}

Four definitions shipped with the application as data of the exchange: `spice-diode`, `spice-bjt`, `spice-mos1`, `spice-jfet`. Each is an ordinary definition ([SP_EDF_01_01](./element-definitions.sp.md#SP_EDF_01_01)) with an `equations` behaviour, the symbol of the matching built-in element, one parameter per SPICE parameter of [§01_06](#SP_MXC_01_06) named in lower case, a parameter `polarity` (1 or −1) where the kind has two polarities, and `check` cases. They are not in the library and not in the add menu; an import copies one. The default of a parameter is the value in parentheses in [§01_06](#SP_MXC_01_06); a parameter that the built-in model keeps has the value of the application's `default` model of that kind ([SP_AGA_01_13](./agent-api.sp.md#SP_AGA_01_13)).

| Template | Pins (post order) | Behaviour |
|----------|-------------------|-----------|
| `spice-diode` | `anode`, `cathode` | The built-in diode equations for `IS`, `N`, `BV`, with `RS` as an inner node; breakdown current `IBV` at `BV`; junction charge and transit charge below |
| `spice-bjt` | `base`, `collector`, `emitter` | The built-in transistor equations (Gummel–Poon) with `BF` as a parameter; `RB`, `RC`, `RE` as inner nodes; two junction charges; transit charges `TF`·(forward current) and `TR`·(reverse current) |
| `spice-mos1` | `gate`, `source`, `drain`, `body` | Square law: threshold `VTO` + `GAMMA`·(√(`PHI` − v_bs) − √`PHI`); below it no current; triode `KP`·(W/L)·(v_gs − v_th − v_ds/2)·v_ds·(1 + `LAMBDA`·v_ds); saturation `KP`/2·(W/L)·(v_gs − v_th)²·(1 + `LAMBDA`·v_ds); two body diodes with `IS`; `CBD`, `CBS` as junction charges; constant `CGSO`·W and `CGDO`·W |
| `spice-jfet` | `gate`, `source`, `drain` | Saturation `BETA`·(v_gs − `VTO`)²·(1 + `LAMBDA`·v_ds); triode `BETA`·v_ds·(2·(v_gs − `VTO`) − v_ds)·(1 + `LAMBDA`·v_ds); two gate diodes with `IS`; constant `CGS`, `CGD` |

- **Junction charge.** Capacitance `C0`/(1 − v/`VJ`)^`M` for v below `FC`·`VJ`, and its straight continuation above: `C0`/(1 − `FC`)^(1 + `M`)·(1 − `FC`·(1 + `M`) + `M`·v/`VJ`). The charge is its integral from 0, entered with `ddt`.
- **Transit charge.** `TT` times the diode current, entered with `ddt`.
- **Area and multiplier.** Currents and capacitances are multiplied, resistances divided.
- **Polarity.** For −1 every pin voltage and every current is negated.
- **Symmetric devices.** Drain and source exchange roles when v_ds is negative.
- **Agreement.** With the added parameters at their defaults, `spice-diode` and `spice-bjt` agree with the built-in diode and transistor by the reference comparison ([SP_EBL_02_12](./behaviour-language.sp.md#SP_EBL_02_12)); `spice-mos1` and `spice-jfet` agree with the built-in MOSFET and JFET for `VTO` and the built-in `beta` (`KP`·W/L, and 2·`BETA`).

### 01_08. Expressions  {#SP_MXC_01_08}

A SPICE expression becomes an expression of the behaviour language ([SP_EBL_01_04](./behaviour-language.sp.md#SP_EBL_01_04)).

| SPICE | Becomes |
|-------|---------|
| `+ - * /`, unary `-`, parentheses, comparisons, `&&`, `\|\|`, `!` | the same |
| `abs sqrt exp sin cos tan atan tanh min max floor ceil` | the same |
| `ln(x)`, `log(x)` | `ln(x)` |
| `log10(x)` | `ln(x) / ln(10)` |
| `sinh(x)`, `cosh(x)` | by `exp` |
| `u(x)`, `stp(x)` | `x > 0 ? 1 : 0` |
| `uramp(x)` | `max(x, 0)` |
| `sgn(x)` | `x > 0 ? 1 : (x < 0 ? -1 : 0)` |
| `limit(x, a, b)` | `min(max(x, min(a, b)), max(a, b))` |
| `if(c, a, b)`; `c ? a : b` | `c ? a : b`; in the dialect `ltspice` the condition of `if` is `c > 0.5` |
| `V(a)`, `V(a,b)` | the same, with the pin identifiers of the source part |
| `I(<V name>)` | the current of that source's branch ([§01_09](#SP_MXC_01_09)) |
| `time` | `$abstime` |
| `temp`, `temper` | 27, with `temperature_fixed` |
| `pi` | `pi` |
| a parameter name | the parameter, or its substituted value |

Power forms differ between simulators, so they follow the dialect of the import ([§02_02](#SP_MXC_02_02)):

| Form | `ngspice` | `ltspice` | `auto` |
|------|-----------|-----------|--------|
| `x ** y`, `pow(x, y)` | `pow(abs(x), y)` | `pow(x, y)` | `pow(x, y)` with `dialect_power` |
| `x ^ y` | `pow(abs(x), y)` | 1 when exactly one of `x`, `y` is above 0.5, else 0 | `dialect_needed` |
| `pwr(x, y)` | `x < 0 ? -pow(-x, y) : pow(x, y)` | `pow(abs(x), y)` | `dialect_needed` |
| `pwrs(x, y)` | `unsupported_function` | `x < 0 ? -pow(-x, y) : pow(x, y)` | `dialect_needed` |
| `&`, `\|` | `unsupported_function` | logic on operands above 0.5 | `dialect_needed` |

Any other function, `table`, `ddt`, `sdt`, `idt`, `delay`, random and frequency-domain forms are `unsupported_function`.

### 01_09. Source part  {#SP_MXC_01_09}

The controlled and behavioural sources of one subcircuit are gathered into one **internal definition** with an `equations` behaviour.

| Aspect | Rule |
|--------|------|
| Name | `<subcircuit name>.src`, cut to fit a DefinitionName |
| Flag | `internal: true` ([§02_10](#SP_MXC_02_10)): not listed anywhere; stored, copied and deleted with the definition that uses it |
| Pins | One per net that any gathered source touches or reads, named `n1`, `n2`, … in order of first use; `box` layout; no symbol |
| Parameters | Those parameters of the subcircuit that the gathered expressions name |
| Text | One contribution per source, in file order, each with a comment that holds the source line |
| Use | One inner element `src` of the subcircuit's `circuit` behaviour, of the type `def:<name>.src` |

Contributions:

| Source | Contribution |
|--------|--------------|
| `E` linear | `V(p,n) <+ gain * V(cp,cn);` |
| `G` linear | `I(p,n) <+ gain * V(cp,cn);` |
| `E`/`G` with `VALUE`, `B` with `V=` or `I=` | `V(p,n) <+ <expr>;` or `I(p,n) <+ <expr>;` |
| `POLY(n)` | The polynomial of the dialects' common rule written out: constant, the linear terms in input order, then the products of second and higher degree in the standard order |
| `F`, `H` linear | `I(p,n) <+ gain * I(sp,sn);` and `V(p,n) <+ gain * I(sp,sn);` |
| A `V` source whose current is read | `V(sp,sn) <+ <dc value>;` — the source moves into the source part, because the language reads a current only of a pair that holds a voltage contribution |

A subcircuit without such sources has no source part.

### 01_10. Verilog-A subset  {#SP_MXC_01_10}

What is written (stage 2) and read (stage 3). The differences of the two languages are listed in [SP_EBL_DEC_01](./behaviour-language.sp.md#SP_EBL_DEC_01); this table says what the exchange does with each.

| Definition | Module | Note |
|------------|--------|------|
| `name` | module name, characters outside letters, digits and `_` replaced by `_` | `name_changed` |
| pins, by identifier | ports, `inout` and `electrical` | a pin without an identifier gets `p<k>` |
| a repeated pin | unrolled at the default values, `<id><k>` | `repetition_unrolled`; on import ports are single |
| `electrical m;` | the same | — |
| parameter `quantity`, `number` | `parameter real <name> = <default> from [min:max];` | a missing limit is `inf` |
| parameter `number` with `integer`, `bool` | `parameter integer`; a `bool` with `from [0:1]` | — |
| parameter `text`; `choices`, `label`, `unit`, `description` | a comment after the parameter | `value_dropped` for a `text` parameter |
| locals | `real` declarations | added on export, removed on import |
| `analog` section | `analog` block | — |
| `function f(a, b)` | `analog function real f; input a, b; real a, b;` … `endfunction` | — |
| `if`, `else`, `begin … end`, assignments, `<+`, `V()`, `I()`, `ddt`, `idt` | the same | the second and third argument of `ddt` and `idt` are dropped with `value_dropped` |
| `pnjlim(x, vt, vcrit)` | `$limit(x, "pnjlim", vt, vcrit)` | read back the same way |
| `steplim`, `rangelim` | their first argument | `limiter_dropped`: the result of a converged step is the same |
| `$abstime`, `$vt` | the same | — |
| `round(x)` | `floor(x + 0.5)` for `x` ≥ 0, `ceil(x − 0.5)` below | — |
| reading | `real` variable, with a comment that names it a reading | on import a variable so marked is a reading |
| `summary`, `description`, `origin`, the symbol | comments at the head; the symbol is not written | — |
| `start`, `accepted` or `script` section; a state array; `$dt`, `$step_at`, `noise()`; a `for` that is not over a repeated pin | — | `not_exportable` |

Read only: `` `include `` of the standard disciplines and constants is accepted and skipped; `$temperature` is 300.15 with `temperature_fixed`; `$strobe`, `$display` and attributes are skipped with `skipped_command`; `branch` declarations are substituted. Events other than `@(initial_step)` on plain assignments, `transition`, `absdelay`, `laplace` forms, `$bound_step`, disciplines other than `electrical`, vector ports and `generate` are `unsupported_statement`.

## 02. Contracts  {#SP_MXC_02}

> Implements: [C_MXC_03](./model-exchange.concept.md#C_MXC_03), [C_MXC_04](./model-exchange.concept.md#C_MXC_04)

### 02_01. inspect  {#SP_MXC_02_01}

Purpose: say what a foreign file holds, changing nothing.

Input:
| Parameter | Type | Required | Constraints |
|-----------|------|----------|-------------|
| text | string | yes | at most 4 MiB |
| fileName | string | no | for the format guess and the origin |
| format | `"spice"` \| `"verilog-a"` | no | default: guessed |
| files | map file name → text | no | the texts of referenced files the caller already has |

Output: `{format, items: ForeignItem[], missing: string[], report: ReportItem[]}`.

Processing logic:

    FUNCTION inspect(text, fileName, format, files):
        IF text holds a zero character, or more than 2 % of its characters are not printable text: report not_text; RETURN
        IF text holds a protection marker (.prot, .protect, an "encrypted" header line): report encrypted for the protected span
        format ← given, else: verilog-a when a line begins with "module " and a later one with "endmodule"; else spice
        read statements (§01_05 or §01_10); a statement that cannot be read → syntax, and reading goes on at the next statement
        FOR each reference to another file: IF files has it: read it in place (depth at most 8) ELSE add its name to missing
        list every model, subcircuit and module with what it needs
        analysis commands and output commands → skipped_command, once per kind with the count

- **No fetching.** A referenced file is never read from the disk or the network by the application on its own; the user is asked for each name in `missing` and may skip it ([C_MXC_03_03](./model-exchange.concept.md#C_MXC_03_03)). Items that need a skipped file are listed with `importable` false and `missing_file`.
- **Protected spans** are never read past their marker; their items are not listed.
- **Nested subcircuit definitions** (a `.subckt` inside a `.subckt`) are `unsupported_statement` for the outer item.

### 02_02. importItems  {#SP_MXC_02_02}

> **Criticality:** critical

Purpose: translate chosen items into models and definitions, with the report.

Input:
| Parameter | Type | Required | Default | Constraints |
|-----------|------|----------|---------|-------------|
| text, fileName, format, files | as `inspect` | yes | — | — |
| items | id[] | yes | — | 1..200 ids of the inspection |
| dialect | `"auto"` \| `"ngspice"` \| `"ltspice"` | no | `auto` | `spice` only |
| acceptSimplified | id[] | no | `[]` | Items the caller accepts as simplified |
| store | bool | no | false | Store the results ([§02_06](#SP_MXC_02_06)) |

Output: `{results: ImportResult[], report: ReportItem[]}`.

Processing logic:

    FUNCTION importItems(...):
        inspect; order the chosen items and what they need, dependencies first; a cycle → cycle for each item in it
        FOR each item in that order:
            model      → translateModel (§02_03)
            subcircuit → translateSubcircuit (§02_04)
            module     → by the subset table (§01_10)
            IF the item has an error: outcome refused; every item that needs it: refused with unknown_reference
            IF simplified AND id not in acceptSimplified: outcome refused with simplified_not_accepted
            a definition: set origin (below); propose pins and symbol (§02_05); checkDefinition with the earlier results as pending
                          not ok → refused with invalid_definition and the issues of the check
        IF store: store the results that are not refused (§02_06)

- **All or nothing per item.** A subcircuit is produced only when every statement in it was translated ([C_MXC_03_01](./model-exchange.concept.md#C_MXC_03_01)). An item is never produced in part.
- **Origin.** `origin.source` = the file name and the item name. `origin.author` and `origin.licence` = the comment lines of the head of the file and those directly before the item that hold the words copyright, license, licence or the sign ©, joined and cut to the field limit; when cut, the whole comment block goes into `description`. The comment block directly before or after a subcircuit header also becomes the `pinNotes`, split by the node names it mentions.
- **Never executed.** No part of the foreign text runs, and none becomes a `script` section ([C_MXC_01_02](./model-exchange.concept.md#C_MXC_01_02)). The translated text has only an `analog` section.
- **The same input gives the same output**, text for text.

### 02_03. translateModel  {#SP_MXC_02_03}

Purpose: one `.model` becomes a built-in model or a copy of a template.

    FUNCTION translateModel(item, use):                 # use: chosen by the user, or needed by a subcircuit
        FOR each parameter of the statement:
            in "built-in keeps" or "template adds" of its kind → taken
            neutral at its value; temperature; noise         → reported as info, not applied
            listed for the kind but with an effect at its value → parameter_ignored; simplified ← true
            not listed at all                                 → parameter_unknown; simplified ← true
        LEVEL other than 1 for a MOS model → unsupported_level (error)
        a type word outside §01_05 → unsupported_element (error)
        IF kind is diode or bipolar AND every taken parameter is in "built-in keeps"
           AND (kind is diode OR use is needed-by-a-subcircuit OR BF is absent or 100):
              outcome model: a ModelSpec of the kind with those parameters
        ELSE  outcome definition: a copy of the template with name, summary = the model name, the taken parameters as defaults, polarity

- **`BF`.** The forward gain is a value of the built-in element, not of its model. Inside a subcircuit the inner transistor carries it as `beta`. A model imported for direct use with another gain becomes a definition, so that the gain is not lost.
- **Simplified** results say so in `description`: "Simplified on import: <parameters> were not applied."
- **An area** other than 1 makes the instance use the definition form. A fourth node on a `Q` line does not: it is not connected ([§02_04](#SP_MXC_02_04)).

### 02_04. translateSubcircuit  {#SP_MXC_02_04}

> **Criticality:** critical

Purpose: one `.subckt` becomes a definition with a `circuit` behaviour.

    FUNCTION translateSubcircuit(item):
        pins ← the header nodes; parameters ← the header parameters (kind number, default = the number given)
        a default written as an expression of other header parameters → its value at their defaults, with value_dropped
        substitute .param values into their uses, in parentheses
        FOR each line of the body:
            R, C, L, V, I, D, Q, M, J, X → one Inner by the table below
            E, G, F, H, B, and a V source whose current is read → the source part (§01_09)
            anything else → unsupported_element or unsupported_statement (error)
        nets: node 0 → gnd; a header node → the pin; any other node → an inner net of that name
        a value in braces or quotes → {expr} by §01_08, naming parameters of the definition only

| Line | Inner type | Pins | Properties |
|------|------------|------|------------|
| `R` | `Resistor` | `pin1`, `pin2` | `resistance` |
| `C` | `Capacitor` | `pin1`, `pin2` | `capacitance`; `IC=` → `initial_voltage` |
| `L` | `Inductor` | `pin1`, `pin2` | `inductance`; `IC=` → `initial_current` |
| `V` | `VoltageSourceDC` | `plus` = first node, `minus` = second | the DC value |
| `I` | `CurrentSource` | the current flows through the source from the first node to the second | `current` |
| `D` | `Diode`, or `ZenerDiode` for a model with `BV`, or `def:<model>` | `anode`, `cathode` | `model`; `area` for a definition |
| `Q` | `TransistorNPN` / `TransistorPNP`, or `def:<model>` | `collector`, `base`, `emitter` in the order of the line | `model`, `beta` = `BF`; `area` for a definition |
| `M` | `def:<model>` | `drain`, `gate`, `source`, `body` in the order of the line | `w`, `l`, `m` |
| `J` | `def:<model>` | `drain`, `gate`, `source` | `area` |
| `X` | `def:<subcircuit>` | the pins of that definition in order | its parameters |

- **Outside the core.** Coupled inductors `K`, lines `T`, `O`, `U`, switches `S`, `W`, digital and code-model devices `A`, other device letters, sources with a waveform (`PULSE`, `SIN`, `PWL`, `EXP`, `SFFM`), `TABLE`, `LAPLACE` and `FREQ` forms, `.func`, `.global`, `.ic`, `.nodeset`, temperature coefficients on a line (`TC=`), and model types not listed in [§01_05](#SP_MXC_01_05). Each is reported with its line and makes the item `refused`.
- **A dialect-only construct** inside the core's statements is reported with `dialect_needed` or `unsupported_function` and its line ([C_MXC_03_03](./model-exchange.concept.md#C_MXC_03_03)).
- **A fourth node of `Q`** would be the substrate of `CJS`, which neither the built-in model nor the template has: the node is not connected, with `node_ignored`.
- **Parameter names** become lower-case identifiers; a name that is reserved or taken gets the suffix `_p`, with `name_changed`.
- **Limits.** More than 500 inner elements, or more than 256 pins, is `too_large` ([SP_EDF_03_02](./element-definitions.sp.md#SP_EDF_03_02)).

### 02_05. Pin proposal  {#SP_MXC_02_05}

Purpose: give an imported definition pins and a symbol that work before the author corrects them.

- **Names.** A header node that begins with a letter and is a PinName keeps its name; any other, and a name that is a reserved identifier ([SP_EDF_01_02](./element-definitions.sp.md#SP_EDF_01_02)), becomes `p<k>` with *k* its position from 1. The original node name is put in the pin's note.
- **Box.** `layout` `box`; the first half of the pins (rounded up) on side `W` from the top, the rest on side `E` from the top; no shapes.
- **Known parts.** When the pin names, compared without case, are exactly one of the sets {`a`, `k`}, {`anode`, `cathode`}, {`c`, `b`, `e`}, {`collector`, `base`, `emitter`}, {`d`, `g`, `s`}, {`drain`, `gate`, `source`}, the definition gets the layout, pin places and symbol of the device template of that kind. For {`d`, `g`, `s`} and {`drain`, `gate`, `source`} the template is `spice-jfet` when the first inner device with the letter `M` or `J` is a `J`, and otherwise `spice-mos1` without its `body` pin and the lead to it. The polarity of the symbol is that of the first inner device of the kind, and the N kind when there is none.
- **Templates** keep their own pins and symbol.
- **Correction.** A definition result is opened in the definition editor with the starting point `imported` and its `pinNotes` ([SP_DED_02_13](./definition-editor.sp.md#SP_DED_02_13)).

### 02_06. Storing  {#SP_MXC_02_06}

- **Names.** A foreign name becomes a ModelName: characters outside the pattern are replaced by `_`, and it is cut to 40 characters; a change is reported with `name_changed`. Two items of one import that get the same name are told apart by `-2`, `-3`.
- **A model** is added to the session's models of its kind by the rules of naming and replacing ([SP_SHM_02_08](./shared-models.sp.md#SP_SHM_02_08)): an equal entry is used as it is; a different entry of that name is replaced only after the user's answer.
- **A definition** is imported into the library ([SP_EDF_02_04](./element-definitions.sp.md#SP_EDF_02_04)), its `parts` and the models it names first.
- **Agents never replace.** A call of an agent gets `name_taken` for a different entry of that name; nothing of that item is stored.
- **One item fails, the others stay.** Each item with what it needs is stored on its own; `stored` says which were.

### 02_07. exportSpice  {#SP_MXC_02_07}

The export of a whole circuit as a netlist exists already and is another thing: [SP_IOF_02_09](./io-framework.sp.md#SP_IOF_02_09). Its lines for the elements inside are the ones to use here.

Purpose: write a definition with a `circuit` behaviour as a subcircuit, and a diode or transistor model or a copy of a device template as a `.model`.

Input: a definition (name and place) or a model (kind and name). Output: ExportResult; file name `<name>.lib`.

    FUNCTION exportSpice(definition):
        IF it is a copy of a device template: write its .model (below); RETURN
        IF behaviour is builtin, or equations that is not a source part: not_exportable
        write the head comment: name, summary, description, origin, licence, "dialect: ngspice"
        write every definition and model it needs first, each once
        .subckt <name> <pins in post order> params: <number, quantity and bool parameters with defaults>
        one comment line per parameter that has a label, unit, limits or choices
        FOR each inner element: the line of the table of §02_04 read backwards
            an inner source part → its contributions as B, E, G, F, H and V lines
            an inner copy of a device template → its .model, and a D, Q, M or J line that names it
            {expr} → an expression in braces by the table below
            another inner type → not_exportable naming the type
        .ends

| Language | Written |
|----------|---------|
| operators, comparisons, `&&`, `\|\|`, `!`, `c ? a : b` | the same; a space before `?` |
| `abs sqrt exp ln sin cos tan atan tanh min max floor ceil` | the same |
| `pow(x, y)` | `pow(x, y)` with `power_sign`: the target takes the magnitude of the base |
| `round`, `%` | by `floor` |
| `pi`, numbers | written as plain numbers |

- **All or nothing.** With one `not_exportable` no text is returned.
- **Transistor gain.** An inner transistor with a `beta` writes its model with `BF`; two gains for one model write two models, the second named `<model>_bf<k>`.
- **Pin and net names** are written with characters outside letters, digits and `_` replaced by `_`; `gnd` is written `0`.
- **Text parameters** are left out with `value_dropped`; one that an inner property uses is `not_exportable`.
- **The symbol, the readings and the check cases are not exported** ([C_MXC_03_02](./model-exchange.concept.md#C_MXC_03_02)); the report says so once with `value_dropped`.
- **A model** is written as `.model <name> D(…)` or `NPN(…)` / `PNP(…)` with the SPICE names of [SP_AGA_01_13](./agent-api.sp.md#SP_AGA_01_13).
- **A copy of a device template** is a definition whose `behaviour` and parameter names are equal to those of a template of [§01_07](#SP_MXC_01_07); its name, symbol, defaults and other parts may differ. It is written as `.model <name> <type word>(…)`: the type word from the template and the default of `polarity`, then every parameter whose default differs from the default of the same parameter in the template ([§01_07](#SP_MXC_01_07)), under its SPICE name. So a model that an import stored as a definition goes back as a parameter set ([C_MXC_02_01](./model-exchange.concept.md#C_MXC_02_01)). `W` and `L` are written in the `.model` like the others, as the import reads them there. The defaults of the area and the multiplier belong to a device line, not to a `.model`: one that differs from its default is written in a comment line and reported with `value_dropped`.
- **An inner copy** is written as a `D`, `Q`, `M` or `J` line that names the model, with `area`, `w`, `l` and `m` from its properties. Another property that differs from the copy's default writes one more model, named `<model>_v<k>`, as for a transistor gain.
- **A changed behaviour.** A definition whose behaviour text or parameter names differ from the template's is no longer a copy and is `not_exportable`.

### 02_08. Verilog-A export and import  {#SP_MXC_02_08}

- **exportVerilogA(definition)** writes one module by [§01_10](#SP_MXC_01_10); file name `<name>.va`. A `circuit` or `builtin` behaviour, and every row of the table marked `not_exportable`, refuse the export with that code. The head holds the standard includes and the same comment block as the SPICE export.
- **Import of a module** reads the subset the export writes, plus the read-only rows. Ports become pins with the port names; a parameter comment written by the export is read back into `label`, `unit`, `choices` and `description`. The module body becomes the `analog` section; locals lose their declarations.
- **Round trip.** A definition that is exported without a warning and imported again is equal to the original in its pins, parameters and behaviour text, apart from white space and comments.

### 02_09. User interface and agent calls  {#SP_MXC_02_09}

- **Import model.** A command next to "Definitions library". It asks for a file, runs `inspect`, and shows the items with their kind, pins count and line, a tick for each, the dialect choice, and the file-level report. For each name in `missing` it asks for the file once.
- **Result.** After the translation each item shows its outcome and its report. A simplified item is ticked off until the user ticks "Keep the simplified model". Refused items show their errors with the lines of the file. "Add to library" stores what is ticked; "Edit symbol" opens one definition in the definition editor instead.
- **Export.** The library dialog and the context menu of a defined element offer "Export as" with the definition file, SPICE and Verilog-A, each enabled when the stage exists. The dialogs of diode and transistor models offer "Export as SPICE model". The report is shown before the file is written; a refused export shows its reasons and writes nothing.
- **Terms of use.** Every export of a definition whose `origin` has a source or a licence, in any format, first shows: "This element comes from <source>. Its terms of use may not allow passing it on." with the licence text, and continues on the user's answer.
- **Agents.** Three calls: `inspectModelFile` = `inspect`; `importModelFile` = `importItems` with `store` true, never replacing, with `acceptSimplified` given explicitly; `exportDefinition` ([SP_EDF_02_05](./element-definitions.sp.md#SP_EDF_02_05)) takes `format`. Agents get the terms-of-use text as a `warning` in the report and no question.

### 02_10. Changes to other specifications  {#SP_MXC_02_10}

| Specification | Change |
|---------------|--------|
| [SP_EDF_01_01](./element-definitions.sp.md#SP_EDF_01_01) | Field `internal: bool = false`. An internal definition is not in the add menu, the catalogue or the library list; it is stored, copied, renamed and deleted with the definitions that name it, and deleted when the last of them goes |
| [SP_EDF_02_05](./element-definitions.sp.md#SP_EDF_02_05) | `exportDefinition` takes `format`: `definition` (default), `spice`, `verilog-a` |
| [SP_DED_02_13](./definition-editor.sp.md#SP_DED_02_13) | The library dialog gets "Import model" and "Export as"; every export shows the terms-of-use reminder |
| [SP_AGA](./agent-api.sp.md) | Calls `inspectModelFile` and `importModelFile`; the report codes of [§03_01](#SP_MXC_03_01) |
| [SP_DSP](./dialog-specialized.sp.md) | The model dialogs of diodes and transistors get "Export as SPICE model" |

## 03. Validation Rules  {#SP_MXC_03}

### 03_01. Report codes  {#SP_MXC_03_01}

| Code | Severity | Condition |
|------|----------|-----------|
| not_text | error | The file is binary |
| encrypted | error | A protected or encrypted span |
| unknown_format | error | A format or direction the build does not have |
| syntax | error | A statement that cannot be read |
| unsupported_element | error | A device letter or model type outside the core |
| unsupported_statement | error | A statement outside the core inside an item |
| unsupported_level | error | A MOS model of a level other than 1 |
| unsupported_function | error | A function or form of an expression that has no translation |
| dialect_needed | error | A form whose meaning depends on the simulator, with the dialect `auto` |
| unknown_reference | error | A model, subcircuit or source name that is not found, or whose item was refused |
| missing_file | error | A referenced file was not supplied |
| cycle | error | A subcircuit that contains itself |
| too_large | error | A limit of [§03_02](#SP_MXC_03_02) or of a definition |
| invalid_definition | error | The produced definition failed its check; the issues follow |
| simplified_not_accepted | error | A simplified item the caller did not accept |
| not_exportable | error | A definition, or a part of it, that the target format cannot hold |
| parameter_ignored | warning | A known parameter with an effect at its value was not applied |
| parameter_unknown | warning | A parameter that is not listed for the kind |
| dialect_power | warning | A power form translated without a dialect |
| power_sign | warning | An exported power whose base may be negative |
| name_changed | warning | A name was changed to fit |
| node_ignored | warning | A node that is not connected |
| value_dropped | warning | A part that the target format does not hold |
| terms_of_use | warning | An exported definition whose `origin` has a source or a licence (agents) |
| skipped_command | info | An analysis or output command, listed and skipped |
| temperature_fixed | info | A temperature parameter or value was taken as nominal |
| noise_ignored | info | A noise parameter |
| limiter_dropped | info | A limiter written as its argument |
| repetition_unrolled | info | A repeated pin written at the default values |

### 03_02. Limits  {#SP_MXC_03_02}

| Limit | Value |
|-------|-------|
| Text of one file | 4 MiB |
| Depth of file references | 8 |
| Items listed from one file | 5000; beyond it `too_large` for the file, and the first 5000 are listed |
| Items of one import call | 200 |
| Length of one statement with its continuations | 64 KiB |
| Nesting of subcircuit uses | 8, the depth of definitions inside definitions ([SP_EDF_03_02](./element-definitions.sp.md#SP_EDF_03_02)) |

### 03_03. What is never done  {#SP_MXC_03_03}

- Foreign text is never executed and never becomes a script.
- No file is fetched by the application on its own.
- No manufacturer's model is shipped with the application; the templates hold textbook equations only ([C_MXC_01_02](./model-exchange.concept.md#C_MXC_01_02)).
- No whole circuit is exported as a netlist by these contracts.
- No analysis or output command of a file is run.
- No item is produced in part, and no approximation is made without a ReportItem.

## 04. State Transitions  {#SP_MXC_04}

### 04_01. Outcome of an item  {#SP_MXC_04_01}

| From | To | Trigger |
|------|----|---------|
| listed | not importable | the reading found an error; a needed file is missing |
| listed | translated | every statement translated |
| listed | refused | an error of the translation, of a needed item, or of the check |
| translated | simplified, waiting | a parameter with an effect was not applied |
| simplified, waiting | translated | the caller accepts it |
| simplified, waiting | refused | the caller does not accept it |
| translated | stored | `store`, or "Add to library" |
| translated | in the editor | "Edit symbol"; the editor's Save stores it |
| translated | not stored | `name_taken` for an agent; the user's "no" to a replacement |

## 05. Verification Criteria  {#SP_MXC_05}

### 05_01. Functional Expectations  {#SP_MXC_05_01}

| Contract | Scenario | Input | Expected outcome | Test |
|----------|----------|-------|------------------|------|
| inspect | Mixed file | two `.model`, one `.subckt`, `.tran`, `.print` | three items; one `skipped_command` per command kind | keep |
| inspect | Binary | a file with zero characters | `not_text`; no items | — |
| inspect | Missing include | `.include other.lib`, not supplied | `missing` = [`other.lib`]; items that need it are not importable | keep |
| numbers | Scales | `1MEG`, `1M`, `10pF`, `2.2K`, `1MIL` | 1e6, 1e-3, 1e-11, 2200, 2.54e-5 | keep |
| translateModel | Plain diode | `.model D1 D(IS=1e-14 RS=0.5 N=1.8)` | a diode model with the three keys | keep |
| translateModel | Diode with capacitance | the same with `CJO=4p TT=5n` | a definition from `spice-diode` with those defaults | keep |
| translateModel | Transistor for direct use | `.model Q1 NPN(IS=1e-14 BF=250)` | a definition from `spice-bjt` with `bf` 250 | keep |
| translateModel | Unknown parameter | `.model D2 D(IS=1e-14 FOO=3)` | `parameter_unknown`; simplified; refused until accepted | keep |
| translateModel | Neutral parameter | a bipolar model with `XTF=0` | no warning; not simplified | — |
| translateModel | MOS level 3 | `.model M1 NMOS(LEVEL=3 …)` | `unsupported_level`; refused | — |
| translateSubcircuit | Divider with a parameter | two resistors, `params: r=1k`, values `{r}` and `{2*r}` | a `circuit` definition; parameter `r`; inner properties as expressions | keep |
| translateSubcircuit | Controlled sources | an `E`, a `G` and an `F` that reads `V1` | a source part with three contributions and the branch of `V1`; one inner element `src` | keep |
| translateSubcircuit | Transistor inside | `Q1 c b e QMOD` with `BF=180` | inner `TransistorNPN` with `model` and `beta` 180; a transistor model | keep |
| translateSubcircuit | Outside the core | a `K` line | `unsupported_element` with its line; the item refused, others produced | keep |
| expressions | Dialect | `V={V(a)^2}` with `auto`, then `ngspice`, then `ltspice` | `dialect_needed`; `pow(abs(V(a)), 2)`; the logic form | keep |
| pins | Numbered nodes | `.subckt OPA 1 2 3 4 5` with a comment block naming the nodes | pins `p1`…`p5`, three on `W` and two on `E`; notes from the comments | keep |
| pins | Known part | a subcircuit with pins `D G S` | the layout and symbol of `spice-mos1` without the `body` pin; with a `J` device inside, those of `spice-jfet` | — |
| exportSpice | Template copy | an imported MOS model, stored as a copy of `spice-mos1` | a `.model` that the import reads back to an equal copy | keep |
| exportSpice | Subcircuit | the divider above | a `.subckt` that the import reads back to an equal definition | keep |
| exportSpice | Not exportable | a definition with a `start` section inside | `not_exportable`; no text | keep |
| Verilog-A | Export and back | a resistor with a thermal term, parameters with limits | equal pins, parameters and behaviour text after the round trip | keep |

### 05_02. Invariant Checks  {#SP_MXC_05_02}

| Invariant | Verification method | Test |
|-----------|---------------------|------|
| Nothing silent | for a corpus of files, every statement of a chosen item is either found in the result or has a ReportItem with its line | keep |
| Nothing of the foreign text runs | no produced definition holds a `script` section, over the same corpus | keep |
| Inspect changes nothing | compare the library, the session models and the documents before and after | — |
| Every produced definition passes the check | `checkDefinition` on every result of the corpus | keep |
| The same input gives the same output | import twice, compare the texts | — |
| Templates agree with the built-in elements | reference comparison at the default added parameters | keep |
| No fetching | an import with references makes no file or network request of its own | — |
| Origin survives | import, save in a circuit, reload, export: `origin` is in every form | keep |

### 05_03. Integration Scenarios  {#SP_MXC_05_03}

| Scenario | Preconditions | Steps | Expected result | Test |
|----------|---------------|-------|-----------------|------|
| Model to circuit | a file with a transistor model and an amplifier subcircuit that uses it | Import model; tick both; Add to library; place the amplifier; run | the amplifier works; the circuit file holds the definition, its source part and the model | keep |
| Correct the pins | the result above with numbered pins | Edit symbol; rename and move pins; Save | the library entry has the corrected pins; the notes are not stored | — |
| Simplified kept | a diode model with an unlisted parameter | tick "Keep the simplified model"; store | stored; `description` names the parameter | — |
| Agent import | an agent with the same file | `inspectModelFile`, `importModelFile` without `acceptSimplified` | the simplified item is refused; the others are stored; a taken name is `name_taken` | keep |
| Out and back | a definition made in the editor with a `circuit` behaviour | Export as SPICE; import the file | an equal definition | keep |
| Terms of use | an imported definition | Export as definition file | the reminder with the source and licence comes first | — |

### 05_04. Edge Cases and Boundaries  {#SP_MXC_05_04}

| Case | Input | Expected behavior | Test |
|------|-------|-------------------|------|
| Empty file | no statements | no items; no error | — |
| Title line that looks like a statement | first line `R1 a b 1k` | skipped as the title | — |
| Continuation at the file start | a first line beginning with `+` | `syntax` | — |
| Two models of one name | the same name twice in a file | two items, the second with `#2`; names here end in `-2` | — |
| Subcircuit uses a later one | `X` before the `.subckt` it names | resolved; dependency order in the results | keep |
| Subcircuit contains itself | through a second subcircuit | `cycle` for both | — |
| Name too long or with other characters | a 60-character name with `$` | cut and replaced, `name_changed` | — |
| Parameter named like a pin | `params: a=1` with a pin `a` | the parameter becomes `a_p`, `name_changed` | — |
| 501 inner elements | a large subcircuit | `too_large`; refused | — |
| A `V` source read by two sources | `F1` and `H1` name `V1` | one branch in the source part, read twice | keep |
| Protected part in the middle | `.prot` … `.unprot` around one model | that span `encrypted`; the rest listed | — |
| File over the size limit | 5 MiB | `too_large`; nothing read | — |
| Equal model already in the session | import the same file twice | the second import uses the existing entries; nothing is duplicated | keep |

## 06. Reversibility  {#SP_MXC_06}

### 06_01. Rollback Strategy  {#SP_MXC_06_01}

| Aspect | Rollback approach |
|--------|-------------------|
| Data/state changes | Imported definitions and models are ordinary library entries and session models; they stay usable without the exchange. Internal definitions stay tied to their users by [SP_EDF](./element-definitions.sp.md) |
| Artifacts | The readers, the writers, the four templates and the import dialog are removed. Exported files stay valid for other simulators |
| Dependent modules | The library dialog and the model dialogs lose their import and export commands. Nothing else depends on the exchange |
| External contracts | The Agent API loses `inspectModelFile`, `importModelFile` and the `format` of `exportDefinition`. The field `internal` stays in the definition format |

## 07. Design Decisions  {#SP_MXC_DEC}

### DEC_01 — What does a device model become when the built-in model cannot hold it?  {#SP_MXC_DEC_01}

> **Status:** resolved (agent)
> **Date:** 2026-12-24
> **Decision owner:** agent (SpecAuthor)
> **Level:** specification

**Question:** The concept asks for "a definition with equations". Where do the equations come from?

**Options considered:**
| Option | Consequence |
|--------|-------------|
| A — A copy of a shipped template definition with the model's values as defaults | The equations are data, checked once against the built-in elements, readable and editable by the user |
| B — The importer writes an equations text for each model | The same equations hidden in the importer; every model gets a text nobody has checked |
| C — Such models are refused | Nearly every published transistor model is refused |

**Decision:** A
**Rationale:** The device equations do not depend on the model; only the numbers do. A definition already separates the two.
**Rejected because:** B hides checked knowledge in code; C removes the purpose of the import.

### DEC_02 — Where do controlled and behavioural sources of a subcircuit go?  {#SP_MXC_DEC_02}

> **Status:** resolved (agent)
> **Date:** 2026-12-24
> **Decision owner:** agent (SpecAuthor)
> **Level:** specification

**Question:** A `circuit` behaviour is a list of inner elements, and a source with an expression is not an element type.

**Options considered:**
| Option | Consequence |
|--------|-------------|
| A — One internal `equations` definition per subcircuit holds all of them | One form for linear, polynomial and free expressions; a current is read where the language allows it; one more definition travels with the subcircuit |
| B — The built-in controlled source elements | No extra definition; their expressions have their own functions and inputs, and a free expression over many nets does not fit them |
| C — One internal definition per source | Simple mapping; dozens of definitions for one operational amplifier model |

**Decision:** A
**Rationale:** The concept maps a source with an expression to equations. One part per subcircuit keeps the number of definitions at two.
**Rejected because:** B needs a second translator for another expression form; C floods every circuit file.

### DEC_03 — How are differences between SPICE dialects handled?  {#SP_MXC_DEC_03}

> **Status:** resolved (agent)
> **Date:** 2026-12-24
> **Decision owner:** agent (SpecAuthor)
> **Level:** specification

**Question:** The same text means different things in different simulators: `^` is a power in one and a logic operator in another, and `pwr` keeps or drops the sign.

**Options considered:**
| Option | Consequence |
|--------|-------------|
| A — A dialect choice of the import (`auto`, `ngspice`, `ltspice`); with `auto` a form that differs is an error that asks for the choice | Never a wrong guess; the user answers one question for the files that need it |
| B — Guess the dialect from the file | No question; a wrong guess gives a model that runs and is wrong |
| C — Only the forms that mean the same everywhere | No question; many usable files are refused |

**Decision:** A
**Rationale:** A silent approximation is what the concept forbids. The meanings in the table were read from the manuals of the two simulators.
**Rejected because:** B fails silently; C refuses files that one answer would import.

### DEC_04 — What happens with a transistor's gain?  {#SP_MXC_DEC_04}

> **Status:** resolved (agent)
> **Date:** 2026-12-24
> **Decision owner:** agent (SpecAuthor)
> **Level:** specification

**Question:** SPICE keeps `BF` in the model. The application keeps the gain on the element, and a transistor model has no such key.

**Options considered:**
| Option | Consequence |
|--------|-------------|
| A — Inside a subcircuit the inner transistor carries the gain; a model imported for direct use with a gain other than the element's default becomes a definition from the template | Nothing is lost in either use; directly imported transistors are usually definitions |
| B — Always a transistor model, with a note to set the gain by hand | The familiar element; the model is wrong until the user reads the note |
| C — Add the gain to the transistor model | Exact; a change of the model format and of every saved circuit that has one |

**Decision:** A
**Rationale:** A model that gives a wrong gain unless a note is read is a silent approximation in practice.
**Rejected because:** B loses the value; C is a change of the shared models that this feature does not need.

### DEC_05 — Which SPICE is written?  {#SP_MXC_DEC_05}

> **Status:** resolved (agent)
> **Date:** 2026-12-24
> **Decision owner:** agent (SpecAuthor)
> **Level:** specification

**Question:** An export must choose one meaning for expressions.

**Options considered:**
| Option | Consequence |
|--------|-------------|
| A — The dialect of the open simulator `ngspice`, named in the head comment | One documented target that anyone can run; other simulators read the parts without expressions |
| B — A dialect choice on export | Wider use; every expression form needs a second, separately checked writer |

**Decision:** A
**Rationale:** The exported file names its dialect, and its own import reads it back, which makes the round trip checkable inside the application.
**Rejected because:** B doubles the writer before there is a user for the second dialect.

### DEC_06 — What about parameters that cannot be applied?  {#SP_MXC_DEC_06}

> **Status:** resolved (agent)
> **Date:** 2026-12-24
> **Decision owner:** agent (SpecAuthor)
> **Level:** specification

**Question:** The concept lets the user keep a simplified model. How is "has an effect" decided, and what does an agent do?

**Options considered:**
| Option | Consequence |
|--------|-------------|
| A — A table of neutral values per kind; anything else unapplied marks the item simplified, which is refused until accepted by name | Predictable; an agent cannot store a simplified model by oversight |
| B — Every unapplied parameter is only a warning | Fewer steps; simplified models spread without anyone deciding |

**Decision:** A
**Rationale:** The decision belongs to the user ([C_MXC_03_03](./model-exchange.concept.md#C_MXC_03_03)), and a warning that needs no answer is not a decision.
**Rejected because:** B turns the user's decision into a default.

## Changelog

| Date | Change |
|------|--------|
| 2026-12-24 | Created from [C_MXC](./model-exchange.concept.md) |
| 2026-12-24 | Pre-commit review: a copy of a device template is exported as a `.model`; the pin proposal tells a MOS part from a junction FET; subcircuit nesting 8; a header default that is an expression; a fourth node on `Q` never changes the form |
