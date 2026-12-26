# Shared Element Models — Specification  {#SP_SHM}

> **Code:** SP_SHM
> **Status:** active
> **Created:** 2026-04-19
> **Updated:** 2026-12-25
>
> **Concept:** [C_SHM](./shared-models.concept.md)
> **Depends on specs:** [SP_ELB](./element-base.sp.md), [SP_UTL](./util-locale-log.sp.md), [SP_EIC](./edit-info-contract.sp.md)
> **Used by specs:** [SP_EDF](./element-definitions.sp.md), [SP_DED](./definition-editor.sp.md), [SP_MXC](./model-exchange.sp.md)
> **Plan:** [shared-models.plan.md](./shared-models.plan.md)
>
> Backing analysis: `.dev_flow/onboard/analysis/domain-core__shared-models.md`.
>
> Defines the 4 shared-model classes at `client/` root: `DiodeModel`, `TransistorModel`, `CustomLogicModel`, `CustomCompositeModel`.

## 01. Data Structures  {#SP_SHM_01}

> Implements: [C_SHM_02](./shared-models.concept.md#C_SHM_02)

### 01_01. DiodeModel  {#SP_SHM_01_01}

File: `client/DiodeModel.java`. Implements: `Editable`, `Comparable<DiodeModel>`, `SimulationContextAware`.

| Field | Type | Default | Description |
|-------|------|---------|-------------|
| `saturationCurrent` | `double` | built-in per entry | IS (amps) |
| `seriesResistance` | `double` | 0 | Rs (ohms) |
| `emissionCoefficient` | `double` | built-in | N |
| `breakdownVoltage` | `double` | 0 | Zener Vbr (>0 enables Zener branch); abs-coerced |
| `forwardVoltage` | `double` | — | UI-only hint |
| `forwardCurrent` | `double` | — | UI-only hint |
| `vscale`, `vdcoef`, `fwdrop` | `double` | derived | Populated by `updateModel()` |
| `flags` | `int` | 0 | `FLAGS_SIMPLE = 1` |
| `readOnly`, `builtIn`, `oldStyle`, `internal`, `dumped` | `boolean` | — | Metadata |
| `name` | `String` | — | Map key |

Constants: `vt = 0.025865` (SPICE thermal voltage at 27 °C).

Built-in catalog (seeded in `createModelMap`): `spice-default`, `default`, `default-zener`, `old-default-led`, `default-led`, `1N5711`, `1N5712`, `BAT85`, `1N34`, `1N4004`, `1N4148`, `x2n2646-emitter`, plus internal diodes for TL431/LM317 macros.

Dump token: `"34 "`.

### 01_02. TransistorModel  {#SP_SHM_01_02}

File: `client/TransistorModel.java`. Implements: `Editable`, `Comparable<TransistorModel>`, `SimulationContextAware`.

Gummel-Poon parameters:

| Field | Type | SPICE name |
|-------|------|------------|
| `satCur` | `double` | IS |
| `invRollOffF` | `double` | 1/IKF |
| `BEleakCur` | `double` | ISE |
| `leakBEemissionCoeff` | `double` | NE |
| `invRollOffR` | `double` | 1/IKR |
| `BCleakCur` | `double` | ISC |
| `leakBCemissionCoeff` | `double` | NC |
| `emissionCoeffF` | `double` | NF |
| `emissionCoeffR` | `double` | NR |
| `invEarlyVoltF` | `double` | 1/VAF |
| `invEarlyVoltR` | `double` | 1/VAR |
| `betaR` | `double` | BR |
| `junctionCapBE`, `junctionCapBC` | `double`, ≥ 0 | CJE, CJC (0) |
| `junctionPotBE`, `junctionPotBC` | `double`, > 0 | VJE, VJC (0.75) |
| `junctionGradBE`, `junctionGradBC` | `double`, 0 to below 1 | MJE, MJC (0.33) |
| `transitTimeF`, `transitTimeR` | `double`, ≥ 0 | TF, TR (0) |

The last eight are the stored charge ([SP_ETR_02_06](./elements-transistors.sp.md#SP_ETR_02_06)). They stand at the end of the
model line, in the order CJE VJE MJE CJC VJC MJC TF TR, and in the JSON record (`junction_capacitance_be` … `transit_time_reverse`)
only when one of them differs from the default in brackets.

Note: forward beta is **not** on the model — it lives on each `TransistorElm` instance.

Built-in catalog: `default`, `spice-default`, plus internal macro-support entries (`~lm324v2-*`, `~tl431ed-*`, `~lm317-*`).

Dump token: `"32 "`. `updateModel()` is empty (coefficients computed per-step in `TransistorElm.doStep`).

### 01_03. CustomLogicModel  {#SP_SHM_01_03}

File: `client/CustomLogicModel.java`. Implements: `Editable`, `SimulationContextAware` (not `Comparable`).

| Field | Type | Description |
|-------|------|-------------|
| `inputs` | `String[]` | Comma-separated input pin names |
| `outputs` | `String[]` | Comma-separated output pin names |
| `infoText` | `String` | Free-form description |
| `rules` | `String` | User-authored truth-table source |
| `rulesLeft`, `rulesRight` | `Vector<String>` | Parsed rule vectors |
| `triState` | `boolean` | True if any rule emits `_` |
| `flags` | `int` | `FLAG_SCHMITT = 1` (dialog case disabled) |

Rule grammar (parsed by `parseRules`):
- Left side ≥ `inputs.length` chars, ≤ `inputs.length + outputs.length`.
- Left-side chars: `0`/`1` fixed, `?` don't-care, `+`/`-` rising/falling edge, `a–z` capture var, `A–Z` compare saved var.
- Right side exactly `outputs.length` chars: `0`/`1` literal, `a–z` pattern var, `_` tri-state.

Dump token: `"! "`. Validation only on edit (`Window.alert` on error); `undump` trusts stored rules.

Helpers: `escape(String)` / `unescape(String)` — project-wide dump-value escape routines reused by all four models (treat `null`/empty as `\0`).

### 01_04. CustomCompositeModel  {#SP_SHM_01_04}

File: `client/CustomCompositeModel.java`. Implements: `Comparable<CustomCompositeModel>` only.

| Field | Type | Description |
|-------|------|-------------|
| `flags` | `int` | `FLAG_SHOW_LABEL = 1` |
| `sizeX`, `sizeY` | `int` | Chip bounding rect (grid units) |
| `name` | `String` | Map key |
| `nodeList` | `String` | Space-separated pin-to-node mapping |
| `extList` | `Vector<ExtListEntry>` | External pins (`name`, `node`, `pos`, `side`) |
| `elmDump` | `String` | Raw text dump of every element inside the subcircuit |
| `modelCircuit` | `String` | Full circuit text used when opening subcircuit for editing |
| `sequenceNumber` | `int` | Process-wide counter; bumped on mutation (consumers detect stale bindings) |
| `dumped`, `builtIn`, `internal` | `boolean` | Metadata |

`ExtListEntry` fields (`ExtListEntry.java:5-21`): `name`, `node`, `pos`, `side` (uses `ChipElm.SIDE_W`/`SIDE_E`/`SIDE_N`/`SIDE_S`).

Built-in macros `~LM317-v2`, `~TL431` (injected via `loadInternalModels()`).

Dump token: `". "`.

Invariants:
- `modelMap` keyed by name; rename leaves old key reachable (intentional).
- `sequenceNumber` monotonically increases on every change of the visible subcircuit list, a tab switch included.
- Local-storage key pattern: `subcircuit:<name>`; content in [§04_02](#SP_SHM_04_02).

### 01_05. Catalogue tiers  {#SP_SHM_01_05}

> Implements: [C_SHM_03_03](./shared-models.concept.md#C_SHM_03_03)

- **`CatalogueModel`** (`client/CatalogueModel.java`) — what a catalogue needs from a model: `modelLine()` (the line `dump()` writes, no side effect), `undump(StringTokenizer)` (the fields after the name), `getCatalogueName()`, `setCatalogueName(String)`. The four model classes implement it.
- **`ModelCatalogue<T extends CatalogueModel>`** (`client/ModelCatalogue.java`) — one per kind, the static `modelMap` of its model class. Holds the session tier and the number of the running export pass. No GWT dependency (unit-tested on the JVM).
- **`CircuitModels`** (`client/CircuitModels.java`) — the circuit tier of one document, all four kinds: `kind → name → model`. Owned by `CircuitDocument` (`getModels()`), created and dropped with it. Kinds are `ModelSpecCodec.KINDS`.
- **Bound circuit** — `CircuitModels.bound()`: the tier lookups read. `BaseCirSim.bindDocument` and `swapDocumentSilently` set it with the document; a load, an agent call, `CircuitSimulator.updateModels()` and the edit and subcircuit dialogs (for the document they were opened in) set their own document's for their duration and put the previous one back. Null (before the first bind, or an agent call without a document) means session tier only.

Invariants:
- A load never adds, removes or changes a session entry, with one exception: an agent's create-only `importCircuit` adds new names ([SP_AGA_03_11](./agent-api.sp.md#SP_AGA_03_11)).
- Every model object an element of a document uses is an entry of that document's circuit tier or of the session tier, or was deleted by the user while in use.
- "Exported already" is per export pass (`exportedIn == pass`), so a model object that has left the catalogue is still written by the next export.

## 02. Contracts  {#SP_SHM_02}

> Implements: [C_SHM_03](./shared-models.concept.md#C_SHM_03)

### 02_01. Catalog API  {#SP_SHM_02_01}

| Method | Signature | Purpose |
|--------|-----------|---------|
| `getModelWithName` | `static T getModelWithName(String)` | Return existing or lazy-create |
| `getModelWithNameOrCopy` | `static T getModelWithNameOrCopy(String, T template)` | Return existing or clone template under new name |
| `getModelList` | `static Vector<T> getModelList(...)` | Sorted list for dialog choice; hides `internal` |
| `clearDumpedFlags` | `static void clearDumpedFlags()` | Reset export state |
| `getModelWithParameters` | (DiodeModel only) `static DiodeModel getModelWithParameters(double fwdrop, double zvoltage)` | Legacy pre-model bridge |

Note: `CustomCompositeModel.getModelWithName` does **not** auto-create (returns null if missing).

All lookups and lists are of the **visible** entries: circuit tier first, then the session entries whose names it does not hide. An entry created on demand (`getModelWithName`, `getModelWithNameOrCopy`, `getModelWithParameters`) goes to the session tier, or to the tier of the running load.

### 02_02. Serialization  {#SP_SHM_02_02}

Dump format: `<token> <fields...>` single-line.

| Model | Token | Dump site | Import site |
|-------|-------|-----------|-------------|
| CustomLogicModel | `"! "` | `CustomLogicModel.java:239` | `TextCircuitImporter.java:242` |
| TransistorModel | `"32 "` | `TransistorModel.java:256` | `TextCircuitImporter.java:267` |
| DiodeModel | `"34 "` | `DiodeModel.java:327` | `TextCircuitImporter.java:263` |
| CustomCompositeModel | `". "` | `CustomCompositeModel.java:197` | `TextCircuitImporter.java:275` |

The last field of a subcircuit's line is its sheet, absent when it has none ([SP_ELB_02_08](./element-base.sp.md#SP_ELB_02_08)).

The exporter calls `clearDumpedFlags()` on all four before each dump run so only models actually referenced by the circuit (and not yet emitted) are written.

### 02_03. Editable contract  {#SP_SHM_02_03}

`DiodeModel`, `TransistorModel`, `CustomLogicModel` implement `Editable` and expose fields via `getEditInfo(int n)` / `setEditValue(int n, EditInfo)`. `CustomCompositeModel` is edited by `EditCompositeModelDialog` through direct field access on `extList`.

### 02_04. SimulationContextAware  {#SP_SHM_02_04}

`DiodeModel`, `TransistorModel`, `CustomLogicModel` hold a nullable `circuitDocument` set via `setSimulationContext(CircuitDocument)`. After edit, `setEditValue` triggers `circuitDocument.simulator.updateModels()` so every referencing element re-reads parameters.

`CustomCompositeModel` has no such hook — consumers detect changes via `sequenceNumber`.

### 02_05. Copy semantics  {#SP_SHM_02_05}

`getModelWithNameOrCopy` performs a shallow copy-constructor of primitive/String fields. For `CustomLogicModel`, Vectors `rulesLeft`/`rulesRight` are **aliased** (not deep-copied) — safe only because `parseRules` always reassigns on the next edit.

### 02_06. Loading a definition  {#SP_SHM_02_06}

`CircuitModels.beginLoad(flags, report)` opens a load of its document; `Load.end()` closes it (always, also after an exception). Both importers call them around the whole import. Loads nest.

| Load | Mode | Effect at the start |
|---|---|---|
| content replacement: file open, session restore, reopened tab, import dialog, `openFile` | `CIRCUIT` | the circuit tier is emptied; with a report, a restorer that puts it back is recorded first |
| Undo/Redo, rollback of an agent mutation | `CIRCUIT` | the snapshot's own models are put back before the load, with their names and values |
| "Import subcircuits only" (`RC_SUBCIRCUITS`) | `CIRCUIT` | — |
| paste, duplicate (`RC_RETAIN`) | `PASTE` | — |
| agent `importCircuit` (create-only report) | `SESSION` | — |

`undumpModel` of each class parses the line into a detached model first (a line that does not parse changes nothing) and passes it to `ModelCatalogue.load(name, loaded, linkable)`:

1. A visible entry with an equal `modelLine()` that is not a fallback of this load (an entry an element made because nothing had defined the name yet), and `linkable` → that entry; nothing is written. A subcircuit is linkable only while the circuit tier hides none of the models its inner elements use, directly or through other subcircuits.
2. `PASTE`, and a visible entry that is not a fallback, also when an earlier line of the same paste defined it → the first free name of `<name>-2`, `<name>-3`, …, or the first of them whose entry has an equal definition. The model is added to the circuit tier under that name; elements and later subcircuit definitions of this load that say `<name>` get the new name.
3. The tier of the load (`SESSION`, or no load: session; otherwise circuit) holds the name → its entry takes the values in place, so elements keep their model object.
4. Otherwise the model is added to that tier.

A definition that hides a session model after an element of the same content had already taken that model is *late*: at the end of a text load all elements of the circuit look their models up again.

Equal means the same line, with one exception: a subcircuit without a sheet equals the same one with a sheet (`CatalogueModel.isSameAs`), and the entry that lacks it takes it (`completeFrom`). So a file saved by an older version is linked to the user's own subcircuit as before.

Errors: a missing or malformed field throws; the importer skips the line and reports it as before.

### 02_07. Moving a subcircuit between tiers  {#SP_SHM_02_07}

`ModelTransfer.inner(model, source, target)` makes the inner references of a subcircuit mean in `target` what they mean in `source`. For each model the element dumps reference, nested subcircuits first: equal definition in the target → the name stays; name free → a copy is added; name taken → a copy is added under the first free or equal `<name>-N`, and the reference in the dumps is rewritten (also inside the saved state of nested subcircuits). Internal models (`~…`) never move. Legacy dumps without `FLAG_ESCAPE` are left as they are.

| Caller | Source → target |
|---|---|
| Create Subcircuit; storing a circuit's own subcircuit | visible entries → session tier |
| agent subcircuit from a `source` document | visible entries of the source document → session tier plus the definitions of the call |
| a Subcircuit element of a session model in a circuit whose own models hide some of its parts | session tier → circuit tier; the subcircuit itself is copied there too |
| start-up: stored subcircuits | the lines stored with it → session tier |

### 02_08. Naming and replacing  {#SP_SHM_02_08}

- **Create Subcircuit** (`EditCompositeModelDialog`): a name of a built-in model is refused with a message. A name in use (circuit or session tier) asks "A subcircuit named X already exists. Replace it?"; when a stored copy would go, the question says so. "No" leaves the dialog open. "Yes" puts the new model in the session tier and drops the circuit's own entry of that name.
- **Diode and transistor dialogs**: a changed name that is in use asks the same question; "No", or a built-in name, gives the model the first free `<name>-N`. An empty name leaves a model the name it has; a new one gets a generated one (both kinds). When the replaced session model has a stored copy, the question says that the copy goes.
- **A renamed model** stays reachable under the old name in its tier, and the references to it inside subcircuits get the new name: in the circuit's own subcircuits for its own model; in the session's and in those of every circuit that sees it for a session model. Another open circuit that uses the model and has a model of its own under the new name keeps a copy under the old name, and its elements look their models up again.
- **Before a session entry is replaced**, every other open document whose circuit uses it gets the old model, and the session subcircuits it uses that depend on it, as its own entries (`CircuitModels.keepInOtherCircuits`).
- **Save Across Sessions** is ticked only for the session's own entry. Ticking it for a circuit's own subcircuit moves it to the session tier (asks when that replaces another). Unticking removes the stored copy only of the session's own entry.
- **Placing an element** with the last used model name that the current circuit does not see uses `default`.

### 02_09. Model manager  {#SP_SHM_02_09}

`ModelManagerDialog` (menu Options → Models...) over `ModelTiers`, for the circuit it was opened in. It lists the visible models of the four kinds without the built-in and internal ones, by kind, then by name; a renamed model once; the logic model `default` only while an element uses it.

| Column | Content |
|---|---|
| Used | how many elements of the circuit use the model, directly or inside a subcircuit |
| Available In | **This circuit only** (circuit tier) · **All open circuits** (session tier) · **All circuits, kept after closing** (session tier and browser storage, [§04_02](#SP_SHM_04_02)) |
| Edit... | the dialog of the model above the manager; off for a model that an old `fwdrop` line made |
| Delete | off while an element of the circuit, a visible subcircuit or a subcircuit of the session that the circuit hides uses the model; asks |

- **From the circuit to the session**: a built-in name is refused with a message; another session model of the name with other values asks as [§02_08](#SP_SHM_02_08) does, the other open circuits that use it keep it, and its stored copy goes. A stored copy with the same values, for a subcircuit also those of the models inside, stays, and the model with it. Stored subcircuits that use the replaced model inside get the new one. A subcircuit takes its inner models along ([§02_07](#SP_SHM_02_07)).
- **From the session to the circuit**, and deleting a session model: the stored copy goes; every other open circuit whose elements use the model gets a copy of its own, so a later edit in one does not reach the other. A model that a subcircuit of the session uses inside cannot leave: a message names the subcircuit.
- The former names of a renamed model ([§02_08](#SP_SHM_02_08)) move with it, except one that another session model has.
- These moves are no history steps: the elements stay the same. An Undo of an earlier step brings back the circuit's own models of that step.

## 03. Validation Rules  {#SP_SHM_03}

### 03_01. Input validation  {#SP_SHM_03_01}

- **DiodeModel**: `breakdownVoltage` → `Math.abs(...)`. No other range checks (negative IS/N allowed; NaN risk).
- **TransistorModel**: the values of the stored charge outside their range are refused by the dialog (the old one stays) and by the agent, and in a file replaced by the default. The others have no validation. UI passes `1 / ei.value` for VAF/VAR/IKF/IKR without zero-guard.
- **CustomLogicModel**: `parseRules` validates grammar line-by-line; errors via `Window.alert`; parsing aborts on first invalid line; not run on `undump`.
- **CustomCompositeModel**: no validation on `nodeList`/`elmDump`. Malformed model surfaces only when `CustomCompositeElm` tries to instantiate.

## 04. State Transitions  {#SP_SHM_04}

### 04_01. Catalog lifecycle  {#SP_SHM_04_01}

```
  [not in map] --getModelWithName--> [in map, dumped=false]
                 |                         │
                 └--undumpModel------------┘
                                            │
                                  model.dump() → [dumped=true]
                                            │
                                  clearDumpedFlags() → [dumped=false]

  edit dialog:  setEditValue → updateModel() → simulator.updateModels()
                                                  (consumers re-read next step)
```

### 04_02. Models in the browser storage  {#SP_SHM_04_02}

**Diode, transistor and logic models** (`StoredModels`): key `model:<kind>:<name>`, value the model line. They are read into the session tier once, when the program starts, before the first circuit; an entry that does not parse, or has the name of a built-in model, is left out. A change of a stored model in its dialog changes the stored line, a new name moves the key; a stored subcircuit that uses the changed model inside is stored again.

**Subcircuits** (`CustomCompositeModel.setSaved`):

```
  [session tier, unsaved]  --setSaved(true)-->  [localStorage "subcircuit:<name>"]
                           <--setSaved(false)-- (removed from storage)
```

Stored text: the model line; then one line per model its inner elements use, dependencies first (non-built-in ones); then the model circuit (text format, starts with `$`; absent for a subcircuit that came with a file). At start-up each entry is read on its own: one that does not parse is logged and skipped. An entry stored before 2026-12-24 has no lines for inner models; they are taken from the model lines of its model circuit.

### 04_03. Consumer rebind  {#SP_SHM_04_03}

Element's `modelName` changes → element calls `Model.getModelWithNameOrCopy(modelName, currentModel)` (DiodeElm, TransistorElm, CustomLogicElm) or `getModelWithName` without copy (CustomCompositeElm).

## 05. Verification Criteria  {#SP_SHM_05}

### 05_01. Functional Expectations  {#SP_SHM_05_01}

| Contract | Scenario | Input | Expected |
|----------|----------|-------|----------|
| `getModelWithName` | existing | `"default"` | returns existing entry |
| `getModelWithName` | unknown | new name | creates minimal default entry |
| `getModelWithNameOrCopy` | clone | (newName, template) | new entry with template field values |
| `dump/undump` | round-trip | any model | equal field values after parse |
| `clearDumpedFlags` | post-export | — | all models' `dumped = false` |
| `DiodeModel.breakdownVoltage` | negative input | −5 | stored as `5` |

### 05_02. Invariant Checks  {#SP_SHM_05_02}

| Invariant | Verification |
|-----------|--------------|
| `modelMap` keyed by name | key equality check |
| `CustomCompositeModel.sequenceNumber` increases on mutation | counter assertion |
| `CustomLogicModel` rule vectors reassigned by `parseRules` | identity check after edit |

### 05_03. Integration Scenarios  {#SP_SHM_05_03}

| Scenario | Preconditions | Steps | Expected |
|----------|---------------|-------|----------|
| Model edit propagation | 3 diodes share `"1N4148"` | user edits saturationCurrent | all 3 reflect new value next step |
| Rename leaves old key | model renamed A→B | lookup A and B | both resolve to same model |
| Stored subcircuit and a file's own | stored `amp`, a file with another `amp` | open the file, export it | the file's circuit uses and exports its own `amp`; the stored one is unchanged |
| Two files, one name | A and B define `amp` and a diode `mydiode` differently | open A, open B, go back to A; export A; restart | A computes and exports its own definitions before and after; so does B, in either order |
| Undo keeps out of other tabs | as above | delete all and Undo in A | A as before; B's models unchanged |
| Paste a different definition | as above | copy all of B, paste into A | A's elements and models unchanged; pasted elements use `amp-2`, `mydiode-2`; a second paste adds no further models; Undo removes the elements and the added models |
| Paste of two definitions | the clipboard holds `amp` and another `amp-2` | paste into A | three subcircuit definitions, each element with its own |
| Undo of an import | a circuit with the built-in `1N4148` | import text with its own `1N4148` in its place; Undo | the built-in diode again |
| Rename a shared model | tab B uses the session's `mydiode` and has its own `foo` | rename `mydiode` to `foo` in tab A | B computes as before and exports both under their names |
| Library without elements | "Import subcircuits only" | delete all, Undo | the imported subcircuits are still listed |
| Rename a circuit's own model | file with `mydiode`, also inside its subcircuit `dd` | Edit Model → `foo`; delete all, Undo | `dd` uses `foo`; parameters as before |
| Definition after its element | hand-made file, `34 1N4148 …` below the diode | open | the diode has the file's parameters |
| Paste an equal definition | copy and paste within A | — | no new model |
| Create Subcircuit over a name in use | A uses the session's `amp` in another tab | create `amp`, answer yes; Undo in A | one question; A keeps the old `amp`; "No" changes nothing |
| Subcircuit with a circuit's own diode | file with its own `mydiode` | Create Subcircuit `s1`; place `s1` in a new tab | its diode has the file's parameters |
| Stored subcircuit after a restart | `s1` stored | restart, place `s1` | same parameters |
| Built-in redefined by a file | a file with its own `1N4148` | open it, export it, open another circuit | only that file's circuit uses it, and exports it |
| Rejected `openFile` | a document with its own models | `openFile` of a broken file into it | content and models as before |
| Kept model | `mydiode` of a file, "All circuits, kept after closing" | edit it, restart the program | an empty circuit offers it with the edited values; a file with its own `mydiode` computes with its own |
| Back to one circuit | two open circuits use the session's `mine` | "This circuit only" in one of them; edit it there | the other keeps the old values |
| BJT model not used by MOSFET | MosfetElm in circuit | inspect imports | no `TransistorModel` reference |

### 05_04. Edge Cases  {#SP_SHM_05_04}

| Case | Input | Expected |
|------|-------|----------|
| Token collision | future element dump type `32` | silent importer mis-dispatch |
| Shallow rule-Vector copy | edit copy's rules before `parseRules` | original's Vectors corrupted |
| Malformed rules on import | bad grammar in stored model | `Window.alert` per line on next edit (not on import) |
| TransistorModel div-by-zero | VAF = 0 in UI | stored as infinity; downstream NaN risk |

## 06. Rollback Strategy  {#SP_SHM_06}

The change adds no file format: files, clipboard text and JSON keep their form, and names such as `amp-2` are ordinary names. Reverting the code restores the shared catalogue. Only the stored subcircuits gain lines; the previous version reads them as the beginning of the model circuit, whose importer accepts model lines anywhere, so stored entries survive a downgrade.

## Changelog

| Date | Change |
|------|--------|
| 2026-12-26 | §02_02, §02_06: the sheet of a subcircuit (task_20261226_092659_subcircuit-view) |
| 2026-12-26 | §02_09: the model manager; §04_02: diode, transistor and logic models in the browser storage (task_20261226_030316_model-manager) |
| 2026-12-26 | §01_02, §03: the stored charge of a transistor model (task_20261226_023808_transistor-charge) |
| 2026-12-24 | §01_05, §02_06–§02_08: session and circuit tiers, loading rule, moving subcircuits with their inner models, naming and replacing; §04_02 stored inner models; §06 |
| 2026-12-25 | §01_01: built-in diode `BAT85`, a built-in of Falstad's program that its circuits name |
| 2026-04-19 | Initialized from existing codebase via onboard procedure. |
