# Implementation Plan: Shared Element Models  {#PL_SHM}

> **Code:** PL_SHM
> **Status:** completed
> **Created:** 2026-04-19
> **Updated:** 2026-12-24
>
> **Concept:** [C_SHM](./shared-models.concept.md)
> **Specification:** [SP_SHM](./shared-models.sp.md)
> **Depends on plans:** [PL_ELB](./element-base.plan.md)
> **Used by plans:** — (will be filled by higher layers)
>
> Reverse-engineered plan for the 4 shared-model files at `client/` root.

## Goal

Provide a name-keyed catalog of parameter-only models that multiple element instances can share — enabling physics-parameter reuse (diodes, transistors), user-authored truth-tables (custom logic), and user-authored subcircuits (custom composites) to be edited once and propagated to all consumers.

## Technology Decisions

| Decision | Choice | Rationale |
|----------|--------|-----------|
| Catalog | static `ModelCatalogue<T>` per model: a session tier and the bound document's circuit tier | The ~90 call sites keep the static API; two bind points select the circuit ([C_SHM_DEC_01](./shared-models.concept.md#C_SHM_DEC_01)). |
| Rebind | `SimulationContextAware` + `simulator.updateModels()` | Decoupled: models don't hold element refs. |
| Dump tokens | Hard-coded (`"34 "`, `"32 "`, `"! "`, `". "`) | Legacy Falstad text-format compatibility. |
| Persistence (Composite) | Browser local-storage via `OptionsManager` | Independent of circuit file so user macros survive. |
| Diode separation | Three-way: Model / Solver / Elm | Solver reusable from `TransistorElm` (two PN junctions). |
| BJT separation | Two-way: Model / Elm (solver inlined in Elm) | Intentional — no reuse driver. |

## Progress

- [x] Phase 1 — DiodeModel + catalog + three-way split (Model/Diode/DiodeElm)
- [x] Phase 2 — TransistorModel (Gummel-Poon parameter set)
- [x] Phase 3 — CustomLogicModel + rule parser + escape/unescape helpers
- [x] Phase 4 — CustomCompositeModel + local-storage persistence + ExtListEntry
- [x] Phase 5 — Tiers and the loading rule
- [x] Phase 6 — Subcircuits carry their inner models; naming and replacing
- [x] Phase 7 — Agent API and live scenario

## Phases

### Phase 1 — DiodeModel (`client/DiodeModel.java`) [DONE]

**Implements:** [SP_SHM_01_01](./shared-models.sp.md#SP_SHM_01_01)

Delivered: IS/N/Rs/Vbr parameters, UI hints, derived cache (`vscale`, `vdcoef`, `fwdrop`), built-in catalog (11 entries + macro diodes), dump `"34 "`, legacy `getModelWithParameters(fwdrop, zvoltage)` bridge. Separate `Diode.java` solver + `DiodeElm.java` UI.

### Phase 2 — TransistorModel (`client/TransistorModel.java`) [DONE]

**Implements:** [SP_SHM_01_02](./shared-models.sp.md#SP_SHM_01_02)

Delivered: 12 Gummel-Poon parameters, `default`/`spice-default` + macro entries, dump `"32 "`, empty `updateModel()` (Gummel-Poon computed in `TransistorElm.doStep`).

### Phase 3 — CustomLogicModel (`client/CustomLogicModel.java`) [DONE]

**Implements:** [SP_SHM_01_03](./shared-models.sp.md#SP_SHM_01_03)

Delivered: inputs/outputs/rules/infoText, `parseRules` grammar (`0/1/?/+/-/a-z/A-Z` left, `0/1/a-z/_` right), `triState` detection, `FLAG_SCHMITT`, project-wide `escape`/`unescape` helpers (used by all 4 models and `CircuitElm`/`CompositeElm`).

### Phase 4 — CustomCompositeModel (`client/CustomCompositeModel.java`) [DONE]

**Implements:** [SP_SHM_01_04](./shared-models.sp.md#SP_SHM_01_04)

Delivered: sizeX/sizeY, `nodeList`, `extList` of `ExtListEntry`, `elmDump`, `modelCircuit`, `sequenceNumber`, local-storage seed via `OptionsManager` (`subcircuit:*` keys), built-in macros `~LM317-v2`/`~TL431`, dump `". "`, local-wins rule in `undumpModel`.

### Phase 5 — Tiers and the loading rule [DONE]

**Implements:** [SP_SHM_01_05](./shared-models.sp.md#SP_SHM_01_05), [SP_SHM_02_06](./shared-models.sp.md#SP_SHM_02_06)
**Depends on:** —

- `CatalogueModel`, `ModelCatalogue`, `CircuitModels`; the four model classes on them; export passes in place of the `dumped` flag.
- `CircuitDocument.getModels()`; binding in `BaseCirSim`, `DocumentScope`, `CircuitSimulator.updateModels()`; load modes in both importers.
- `CompositeModelScan.rename` for pasted subcircuit definitions; renamed names in the four element classes.

**Verify:** JUnit `ModelCatalogueTest` (loading rule per mode, restorers); live: two files, Undo, restart, paste, built-in ([SP_SHM_05_03](./shared-models.sp.md#SP_SHM_05_03)).

### Phase 6 — Subcircuits carry their inner models; naming and replacing [DONE]

**Implements:** [SP_SHM_02_07](./shared-models.sp.md#SP_SHM_02_07), [SP_SHM_02_08](./shared-models.sp.md#SP_SHM_02_08), [SP_SHM_04_02](./shared-models.sp.md#SP_SHM_04_02)
**Depends on:** Phase 5

- `ModelTransfer`; `EditCompositeModelDialog`, diode and transistor names, `SubcircuitDialog`; stored inner models, one damaged entry does not stop the others.

**Verify:** live: Create Subcircuit over a used name, a subcircuit with the circuit's own diode in a new tab and after a restart.

### Phase 7 — Agent API and live scenario [DONE]

**Implements:** [SP_AGA_02_15](./agent-api.sp.md#SP_AGA_02_15), [SP_AGA_03_11](./agent-api.sp.md#SP_AGA_03_11)
**Depends on:** Phase 5, 6

- Agent calls bind their document; `listModels` names the document of a circuit's own model; usage counted per entry; a subcircuit `source` brings its models.
- Live scenario `model_tiers`; the existing `agent_models*`, `json_models`, `undo`, `paste`, `roundtrip` scenarios.

**Verify:** the scenarios above; MCP unit tests when `mcp/server` text changes.

## Backlog

- **Paste beside a redefined built-in model.** A pasted element that uses a built-in model takes the circuit's own model of that name, because the clipboard does not name built-in models. Trigger: a user report.

Items deferred from current cycle (from `.dev_flow/onboard/analysis/domain-core__shared-models.md` §Issues):

- **MOSFET/JFET don't reference TransistorModel (#7).** `project_structure.md:93` overstates coupling. Only `TransistorElm`/`NTransistorElm` consume `TransistorModel`.
- **`CustomLogicModel` copy-constructor shallow aliases (#4).** `rulesLeft`/`rulesRight` Vectors are aliased; safe only because `parseRules` reassigns on next edit. Document or deep-copy.
- **Model rename leaves old key in `modelMap` (#2).** Rename propagation incomplete — old name still resolves. Intentional back-compat but easy to mistake for bug.
- **No import validation for CustomLogicModel (#3).** `Window.alert` pops on every bad rule line when opening a file. Prefer silent logging.
- **Dump-token collision risk (#6).** `"32 "`/`"34 "` etc. have no central registry; a future element type with numeric id 32 would clash silently. Consider a `DumpTokens` enum.
- **TransistorModel division-by-zero risk.** UI sends `1/VAF` etc. without guarding against zero-input.
- **`CustomCompositeModel.getModelWithName` does not auto-create.** Asymmetric with the other three — callers must null-check.

## Changelog

| Date | Change |
|------|--------|
| 2026-12-24 | Phases 5–7: session and circuit tiers; backlog items #1 and #5 resolved by them |
| 2026-04-19 | Initialized from existing codebase via onboard procedure. |
