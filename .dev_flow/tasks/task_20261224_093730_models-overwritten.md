# Task: Models are replaced or lost without a word

> **Task ID:** `task_20261224_093730_models-overwritten`
> **Created:** 2026-12-24 09:37
> **Last updated:** 2026-12-24 10:28
> **Status:** `done`
> **Contributors:** `main`
> **Autonomy:** `full — "Продовжуй в автономному режимі та самостійно приймай рішення"`
> **Decision zone:** `concept` — always the developer's

## Current Work Item

| Field | Value |
|-------|-------|
| **Document** | `code` — [PL_SHM](../../docs/shared-models.plan.md) phases 5–7: session models and each circuit's own |
| **Pipeline phase** | `review` → commit |
| **Role style** | `n/a` |
| **Stage** | `working` — packaged releases exist, one developer (inferred) |
| **Traceable ID** | `C_SHM` / `SP_SHM`; touches `SP_AGA_03_11`, `SP_AGA_03_12`, `SP_AGA_DEC_07` |
| **Ticket** | n/a |

## Intent

- **Goal (why):** opening, pasting or creating something in one circuit must not change another circuit or destroy a saved model (inferred from «Продовжуй згідно плану» after the proposal to start here)
- **Target state:** two open circuits that use one model name for different models both keep their own
- **Expected result:** the scenarios of the table below give the same values before and after opening the other file, a restart, and Undo

## Description

Carries out [TD_20261224_093025_models-overwritten](../todos/upstream-fixes.md#td_20261224_093025_models-overwritten--models-are-replaced-or-lost-without-a-word), rows 1 and 2. Rows 4–7 were done with it; row 3 is TD_20261224_101500_missing-subcircuit-model.

## Subtasks

### Subtask: analysis and reproduction
> Author: `main` — Created: 09:37 — Last updated: 09:46 — Status: `done`

**Goal:** reproduce the loss in the app, prepare the options.

**Progress:**
- [x] Code read; every caller of circuit loading listed
- [x] Reproduced in headless Chromium on the build of 2026-12-24 09:00 (= `96bd6fa`), files opened through the app's file input
- [x] Options prepared (below)
- [x] Option B chosen by main under `Autonomy: full` ([C_SHM_DEC_01](../../docs/shared-models.concept.md#C_SHM_DEC_01)); option C's renaming is used for a paste only

#### Root cause

Each catalogue is one static map per session, keyed by name. `undumpModel` writes a loaded definition into the entry of that name in place. Undo, session restore, reopening a closed tab, file open and paste all load through it, so the last loaded definition wins for every open circuit, and each circuit is saved with the definition the map holds at that moment, not with its own. `CustomCompositeModel` has one exception: an entry with a stored model circuit is kept, and then the file's own definition is the one that is lost.

#### Reproduced

Two files, `a.txt` and `b.txt`: 10 V → subcircuit `amp` → 1 kΩ to ground, and 10 V → 1 kΩ → diode `mydiode`. The names are the same, the definitions differ: `amp` is 1 kΩ in A and 100 kΩ in B; `mydiode` has IS 1e-9, N 2 in A and IS 1e-20, N 3 in B. Correct values: A 5 V and 0.829 V, B 0.099 V and 3.186 V.

| Action | Result |
|---|---|
| Open A, then B; do nothing in A; restart | A's diode voltage is 3.186 V instead of 0.829 V; the stored session and a saved A both hold B's definitions |
| Same, but A's `amp` is two 500 Ω resistors | after the restart A gives 6.667 V instead of 5 V |
| Same, opened in the other order | after the restart B has lost the subcircuit element (9 elements of 10, output 0 V) |
| Create Subcircuit named `amp` in another tab, then delete and Undo in A | no question; A gives 6.667 V instead of 5 V, without a restart |
| Copy all of B, paste into A | no question; A's own diode and `amp` definition are replaced; after saving and reopening the diode voltage is 3.186 V |
| `amp` stored («Save Across Sessions»), then Create Subcircuit `amp` with the box unticked | no question; the stored copy is deleted |
| `amp` stored, then open B, which has its own `amp` | B is exported with the stored definition, its own is lost |
| Open a file that redefines the built-in diode `1N4148` | every circuit opened later in the session uses it (3.186 V instead of 0.724 V), and the definition is not written on export |

Transistor and custom logic models use the same code path (read, not run). No console message, alert or exception appeared in any case.

#### Options

| | A. Ask «keep or replace» | B. Models belong to the circuit | C. Rename the incoming model |
|---|---|---|---|
| Idea | a question on open, paste and Create Subcircuit | a loaded definition goes to the catalogue of its own document; lookup is document first, then session (user-made, stored, built-in) | a different definition under a used name is loaded as `amp 2`, its elements follow |
| Both circuits stay right | no: either answer spoils one of them | yes | yes |
| Undo, restart | not covered: no question can be asked there | covered | covered once the names differ |
| Built-in redefined by a file | asked | stays inside that file and is exported | becomes `1N4148 2` |
| Size | 3–4 classes | four model classes, `CircuitDocument`, the two bind points (`bindDocument`, `swapDocumentSilently`), both importers and the exporter, agent `listModels` / `defineModel` | both importers, plus names inside nested subcircuits |
| Contracts | `SP_DSP`, `SP_IOF` | `C_SHM`, `SP_SHM`, `SP_DOC`, `SP_IOF`; `SP_AGA_03_11` says catalogues are session-wide | `SP_IOF`, `SP_AGA_03_12` |
| Cost | leaves the defect in place | largest change | Save changes names in the user's file |

**Recommendation: B, without the manager dialog and without moving models between levels** (these stay in TD_20261224_093025_model-scopes). Upstream took the same way: local and global maps for subcircuits first (`ab380214`, 66 lines), a registry for all types later (`51a90c15`), and the question only where one circuit receives two definitions (`75ecc9d4`, `d034adb9`).

Rules proposed for B, to be settled in the concept: a definition identical to the visible one is not copied; a model made in a dialog is visible in all tabs, as today; Create Subcircuit asks before it replaces a model; a paste with a different definition is the one case left where a choice is needed.

Feasible with a small reach: elements look a model up only while their document is bound (`DocumentScope` binds background documents too), so the static methods can read the bound document's map and their about 90 call sites can stay. To verify in the design: elements created before the first bind, and dialogs left open across a tab switch.

### Subtask: models belong to the circuit
> Author: `main` — Created: 09:50 — Last updated: 10:28 — Status: `done`

**Goal:** option B: concept, specification, code, tests, review, commit.

**Progress:**
- [x] C_SHM §3.3, SP_SHM §01_05, §02_06–02_08, PL_SHM phases 5–7; SP_AGA, SP_IOF, SP_DSP, SP_DOC, rules RULE_STRUCT_005 and RULE_ARCH_006 follow
- [x] Code: `ModelCatalogue` (two tiers), `CircuitModels` (a circuit's own models), `ModelTransfer`, `ModelNaming`; files, clipboard and JSON unchanged
- [x] Tests: JUnit `ModelCatalogueTest` 15; live `model_tiers` 39; affected live scenarios as before the change (`roundtrip`, `textfid` and `synth` fail as they did on the build of `96bd6fa`)
- [x] Review round 1 (clean context): three defects that lost or swapped a definition, four smaller ones; all fixed but a documented limit (paste beside a redefined built-in model)
- [x] Review rounds 2 and 3: Undo after an import that redefined a built-in model, renaming a shared model beside another tab's own one, Undo of a renaming; all fixed and covered by checks
- [x] Commit; not pushed

**Decisions of main (delegated):**
- A paste asks nothing: a different definition gets a free name (`amp-2`). A question would change some elements with either answer.
- A file's own subcircuit wins over a stored one inside that file's circuit; before, the stored one won and the file's own was lost on Save.
- A circuit's own models are part of its Undo snapshot, with names and values.
- Not verified: NW.js itself (all runs in headless Chromium), Windows and macOS.
- Models that came with one tab's file are not offered in other tabs; copying an element brings its model along.

**Built apart:** the GWT build ran in a copy, because another session used `target/site`; `target/site` of the project is still the build of `96bd6fa`.

## Notes for the implementation

- The scenarios above become one live scenario in `tests/live/harness.mjs`; key presses in a new probe need `Browser.grantPermissions` for the clipboard, otherwise paste silently does nothing.
