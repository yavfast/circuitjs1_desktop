# Epic: Circuit Elements as Data  {#E_EAD}

> **Code:** E_EAD
> **Status:** approved
> **Created:** 2026-12-24
> **Updated:** 2026-12-24
> **Author:** main
>
> A circuit element, with its pins, parameters, symbol and logic, becomes a definition that can be read, written, imported and exported, instead of code compiled into the application. Users add their own elements, and the built-in ones move out of the code one type at a time. Read this epic to see how the four concepts fit together and in what order they are built. Origin: [element-definition-format.spike.md](./element-definition-format.spike.md).

## Stakeholders

| Role | Who | Interest |
|------|-----|----------|
| Requester / owner | project developer | Elements separated from the code; less duplicated drawing, saving and dialog code |
| Consumer | application user | Adds an element, or takes one from someone else, without a new release |
| Consumer | AI agents ([E_AGT](./agent-automation.epic.md)) | Read, create and check definitions through the Agent API |

## Concepts

| Order | Code | Name | Status | Description |
|-------|------|------|--------|-------------|
| 1 | [C_EDF](./element-definitions.concept.md) | Element Definitions | approved | What a definition holds, where definitions live, how files and circuits carry them, how built-in types move |
| 2 | [C_EBL](./behaviour-language.concept.md) | Element Behaviour Language | approved | How the logic of an element is written as equations, with an isolated script where needed, and how the simulator runs it |
| 3 | [C_DED](./definition-editor.concept.md) | Definition Editor | approved | Drawing the symbol and pins, a table of parameters, text for the behaviour, a trial circuit |
| 4 | [C_MXC](./model-exchange.concept.md) | Model Exchange | approved | Import and export in SPICE, then in a subset of Verilog-A |

## Concept Dependencies

    C_SHM (scope of models) ──→ C_EDF ──→ C_EBL ──→ C_DED ──→ C_MXC

## Implementation Order

1. **C_EDF** — the interface of every type becomes data, while the logic stays in the code. This part is useful alone: definitions can be exported, and one table replaces the separate dialog, saving and catalogue code.
2. **C_EBL** — defined elements get their own logic. Users can add new elements from files from here on. Equations come before scripts.
3. **C_DED** — edits what steps 1 and 2 define.
4. **C_MXC** — an imported model is a definition whose logic is a circuit or equations; its pins are placed in the editor.

Built-in types move from code to equations after step 2, one at a time, under the rule of [C_EDF_03_04](./element-definitions.concept.md#C_EDF_03_04).

## Decisions (2026-12-24)

| Question | Answer | Record |
|---|---|---|
| How far does the separation go? | User elements and the built-in ones | [C_EDF_DEC_01](./element-definitions.concept.md#C_EDF_DEC_01) |
| Do existing circuits use a moved type? | Yes, all | [C_EDF_DEC_02](./element-definitions.concept.md#C_EDF_DEC_02) |
| Do foreign definitions enter the library? | Only by a command | [C_EDF_DEC_03](./element-definitions.concept.md#C_EDF_DEC_03) |
| How are definitions edited? | Visual editor | [C_EDF_DEC_04](./element-definitions.concept.md#C_EDF_DEC_04) |
| Which syntax? | In the style of Verilog-A | [C_EBL_DEC_01](./behaviour-language.concept.md#C_EBL_DEC_01) |
| Are scripts allowed? | Yes, isolated, with a limited set of actions | [C_EBL_DEC_02](./behaviour-language.concept.md#C_EBL_DEC_02) |
| How do scripts run? | Translated into JavaScript that runs in the page | [C_EBL_DEC_04](./behaviour-language.concept.md#C_EBL_DEC_04) |
| Where does the definition editor open? | In a tab of its own | [C_DED_DEC_01](./definition-editor.concept.md#C_DED_DEC_01) |
| Which exchange format first? | SPICE | [C_MXC_DEC_01](./model-exchange.concept.md#C_MXC_DEC_01) |

## Acceptance Criteria

- [ ] A user imports a definition file, places the element, simulates it, saves the circuit, and opens it on another computer with the same result.
- [ ] Every built-in type can be exported as a definition with its pins, parameters and symbol.
- [ ] All bundled example circuits load and give the same results as before the change, within the tolerances of the reference comparison.
- [ ] Two open circuits with different definitions of the same name do not affect each other.
- [ ] A user draws a new element in the editor, gives it equations, tries it and places it in a circuit without another program.
- [ ] A memory chip written as a script works, and a script that loops forever or asks for a file does no harm.
- [ ] A diode and a transistor from a published SPICE model file work after import.
- [ ] A faulty definition is reported with the place of the error and never stops or damages the circuit.

## Risks & Mitigations

| # | Risk | Impact | Probability | Mitigation |
|---|------|--------|-------------|------------|
| 1 | Equations slow down large circuits. In the spike translated equations were as fast as code for single devices; whole circuits were not measured | medium | low | Equations are translated, not interpreted ([C_EBL_DEC_04](./behaviour-language.concept.md#C_EBL_DEC_04)). A type whose equations are too slow stays in code ([C_EDF_03_04](./element-definitions.concept.md#C_EDF_03_04)) |
| 2 | A moved type changes the result of existing circuits | high | medium | The reference comparison decides, type by type; the code version stays until it passes |
| 3 | Symbols that change with the simulation, and pins that depend on a parameter, were not tried in the spike | medium | medium | A trial with one gate and one switch before the specification of the symbol is approved |
| 4 | Definitions depend on models being separate for each circuit, which is not so today | high | low | [C_SHM_03_03](./shared-models.concept.md#C_SHM_03_03) gives each circuit its own models; that change (task `models-overwritten`) comes first |
| 5 | A script from someone else's circuit reaches beyond its element, in a window that has access to files | high | low | Only the translation runs, and the translator knows only the allowed actions; the user's confirmation; no confirmation by agents ([C_EBL_03_04](./behaviour-language.concept.md#C_EBL_03_04)) |
| 6 | The visual editor takes more work than the format itself | medium | medium | It is built third; until then definitions are imported as files |

## Success Criteria

- All four concepts are `active` and have specifications and plans.
- All epic-level acceptance criteria are met.
