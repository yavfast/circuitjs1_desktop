# Model Exchange  {#C_MXC}

> **Code:** C_MXC
> **Status:** approved
> **Created:** 2026-12-24
> **Updated:** 2026-12-26
> **Author:** main
> **Owner:** project developer
> **Complexity:** medium
> **Criticality:** supporting
>
> **Depends on:** [C_EDF](./element-definitions.concept.md) (definitions), [C_EBL](./behaviour-language.concept.md) (equations), [C_DED](./definition-editor.concept.md) (placing pins), [C_SHM](./shared-models.concept.md) (diode and transistor parameters)
> **Used by:** —
> **Spike:** [element-definition-format.spike.md](./element-definition-format.spike.md)
> **Specification:** [SP_MXC](./model-exchange.sp.md)
> **Plan:** to be created
>
> Import and export of element models in the formats other simulators read: SPICE first, then a subset of Verilog-A. This concept says what is translated into what, what cannot be translated, and how the user learns about it. Read it before adding a foreign model format.

## Contents

- [1. Philosophy](#C_MXC_01) — exchange as translation with a report
- [2. Domain Model](#C_MXC_02) — which foreign form becomes which definition, and back
- [3. Mechanisms](#C_MXC_03) — import, export, edge cases
- [4. Integration Points](#C_MXC_04) — what it needs and offers
- [5. Design Decisions](#C_MXC_DEC) — the order of formats

## 1. Philosophy  {#C_MXC_01}

### 1.1. Core Principle  {#C_MXC_01_01}

Manufacturers publish models of real parts for SPICE simulators. Reading them gives users thousands of parts nobody has to describe again, and writing them lets an element made here work elsewhere.

No common format holds the symbol, parameters and logic together. So exchange is a **translation**: it carries what both sides can express, and a report names everything that was changed or left out. A silent approximation is never made.

### 1.2. Design Constraints  {#C_MXC_01_02}

**This concept is:** translation of single models and subcircuits.

**This concept is not:**
- export of a whole circuit as a SPICE netlist (it exists: [SP_IOF_02_09](./io-framework.sp.md#SP_IOF_02_09));
- running analyses or commands found in a foreign file: they are listed in the report and skipped;
- a collection of manufacturers' models: they are not shipped with the application, because their terms often forbid passing them on.

**Invariants:**
- Foreign text is never executed and never becomes a script. It is read into a definition and checked like any other.
- Every imported definition keeps its origin, and the licence text when the file has one.

**What exists.** The application reads neither format. It writes a whole circuit as a SPICE netlist ([SP_IOF_02_09](./io-framework.sp.md#SP_IOF_02_09)), and no single model. SPICE numbers differ from the application's own: letter case does not matter, `M` means milli, and mega is `MEG`.

## 2. Domain Model  {#C_MXC_02}

### 2.1. Key Entities  {#C_MXC_02_01}

| Foreign form | Becomes | Back |
|---|---|---|
| SPICE parameter set of a diode or transistor | a named diode or transistor model, when the built-in element knows all its parameters; otherwise a definition with equations | parameter set |
| SPICE subcircuit | a definition with a circuit behaviour | subcircuit |
| Source with an expression inside a subcircuit | equations | source with an expression, when the target dialect has the functions |
| Verilog-A module (subset) | a definition with equations | module |
| Clocked logic, scripts, interactive elements | — | not exported; the report says so |

**Supported core.** Resistors, capacitors, inductors, sources, controlled sources, diodes, transistors, and subcircuits with parameters. Dialects of SPICE agree on this core and differ outside it.

### 2.2. Data Flows  {#C_MXC_02_02}

```
foreign file ─► read ─► choose models ─► translate ─► report ─► pins to symbol ─► check ─► library
definition ─► translate ─► report ─► foreign file
```

## 3. Mechanisms  {#C_MXC_03}

### 3.1. Import  {#C_MXC_03_01}

1. **Read.** All models and subcircuits in the file are found and listed, and the user chooses.
2. **Translate.** Each statement is translated or put in the report. A subcircuit is imported only if all its parts were translated.
3. **Pins.** SPICE gives pins an order without names or places. The application proposes names and a box symbol, and the user corrects them in the definition editor. Known three-pin parts get the matching built-in symbol.
4. **Check and store** as any definition ([C_EDF_03_02](./element-definitions.concept.md#C_EDF_03_02)).

### 3.2. Export  {#C_MXC_03_02}

A definition with a circuit behaviour is written as a SPICE subcircuit, and one with equations as a Verilog-A module. A definition with a start-of-step section or a script is not exported, and the report says so. Limits of parameters, labels and the origin go into comments. The symbol is not exported.

### 3.3. Edge Cases  {#C_MXC_03_03}

- **A parameter the element does not know.** If it has an effect at its given value, it is named in the report, and the model is marked as simplified. The user decides whether to keep it.
- **Encrypted or binary models.** Refused with a message.
- **References to other files.** The user is asked for the file, and nothing is fetched automatically.
- **Dialects.** The reader accepts the common core. A construct known from one dialect only is reported with its line.
- **Terms of use.** When a definition with an origin is exported or saved in a circuit, its origin and licence text go with it. Exporting such a definition shows a reminder.

## 4. Integration Points  {#C_MXC_04}

### 4.1. Dependencies  {#C_MXC_04_01}

- **[C_EDF](./element-definitions.concept.md)** — the target of every import and the source of every export.
- **[C_EBL](./behaviour-language.concept.md)** — equations; its closeness to Verilog-A is what makes the second format cheap.
- **[C_DED](./definition-editor.concept.md)** — correction of pin names and places.
- **[C_SHM](./shared-models.concept.md)** — named diode and transistor models.

### 4.2. API Surface  {#C_MXC_04_02}

- **Inspect** a foreign file: the models in it.
- **Import** chosen models: definitions and a report.
- **Export** a definition to a named format: text and a report.

## 5. Design Decisions  {#C_MXC_DEC}

### DEC_01 — Which format comes first?  {#C_MXC_DEC_01}

> **Status:** resolved
> **Date:** 2026-12-24
> **Decision owner:** developer
> **Level:** concept

**Question:** Is SPICE or Verilog-A supported first?

**Options considered:**
| Option | Consequence |
|--------|-------------|
| A — SPICE first, then a subset of Verilog-A | Most published models at once; dialects have to be handled |
| B — Verilog-A first | Exact transfer of equations; far fewer published models for hobby and teaching use |

**Decision:** A
**Rationale:** Nearly every simulator and manufacturer uses SPICE models.
**Rejected because:** B helps few users before A exists.
