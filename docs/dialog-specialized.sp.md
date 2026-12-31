# Specialized Dialogs — Specification  {#SP_DSP}

> **Code:** SP_DSP
> **Status:** active
> **Created:** 2026-04-19
> **Updated:** 2026-12-31
>
> **Concept:** [C_DSP](./dialog-specialized.concept.md)
> **Depends on specs:** [SP_EIC](./edit-info-contract.sp.md), SP_SHM (shared-models), SP_ADJ (adjustable-sliders, pending), SP_SCP (scope-viz, pending)
> **Used by specs:** [SP_DED](./definition-editor.sp.md), [SP_MXC](./model-exchange.sp.md)
> **Plan:** [dialog-specialized.plan.md](./dialog-specialized.plan.md)
>
> Backing analysis: `.dev_flow/onboard/analysis/domain-core__dialog-specialized.md`.
>
> Defines the 10 bespoke dialogs with their integration pattern, data source/sink, key widgets, and commit semantics.

## 01. Data Structures  {#SP_DSP_01}

> Implements: [C_DSP_02](./dialog-specialized.concept.md#C_DSP_02)

### 01_01. Per-dialog catalog  {#SP_DSP_01_01}

| Dialog | Pattern | Data source (read) | Data sink (write) | Key widgets | File:lines |
|--------|---------|-------------------|-------------------|-------------|------------|
| `ControlsDialog` | 2 | `simulator.maxTimeStep`; `TIME_STEP_VALUES[22]` | `simulator.maxTimeStep/timeStep`; allocates `cirSim.{timeStepBar, speedBar, currentBar, powerBar}` | 4× `Scrollbar` + dynamic timestep `Label` | `ControlsDialog.java:33-75, 80-103, 108-119` |
| `EditCompositeModelDialog` | 2 | `simulator.getCircuitAsComposite()` → `CustomCompositeModel`; `model.extList/sizeX/Y/showLabel/saved` | `model.*`, `ExtListEntry.pos/side` live, `CustomCompositeElm.lastModelName`, `simulator.updateModels`, `dumpCircuit → model.modelCircuit` | HTML5 `Canvas` 400×400, `TextBox` name, 2× `Checkbox`, 4× `Button` w/h | `EditCompositeModelDialog.java:76-122, 134-237, 254-267, 271-284, 286-302, 306-369` |
| `EditDiodeModelDialog` | 1 | inherited `EditDialog` row polling on `DiodeModel` | model fields via `setEditValue`; `model.pickName` if unnamed; `DiodeElm.newModelCreated(model)` | inherited form; Apply removed | `EditDiodeModelDialog.java:12-25` |
| `EditTransistorModelDialog` | 1 | inherited row polling on `TransistorModel` | model fields; `TransistorElm.newModelCreated(model)`; `pickName()` **commented out** | inherited form; Apply removed | `EditTransistorModelDialog.java:12-25` |
| `ScopePropertiesDialog` | 2 | `Scope.visiblePlots/manScale/maxScale/trigger/history/...`; `ScopeCheckBox` menu cmds | `scope.set*/handleMenu`, `scope.setText`, `scope.saveAsDefault` | `Grid` of 3 columns that ends at its last item, `FlowPanel`, `Scrollbar`, 3× `RadioButton`, ~20 `CheckBox`/`ScopeCheckBox`, 3× `ListBox`, 7× `TextBox` | `ScopePropertiesDialog.java` (the constructor, `labelledGridManager`, `updateUi`) |
| `ScrollValuePopup` | 3 | `elm.getEditInfo(0)` single row; `e12[]` × decades | `ei.value` → `setEditValue(0, ei)`; `needAnalyze`; `pushUndo` on open | 5× `Label` rolling strip; mouse-wheel | `ScrollValuePopup.java:59-93, 95-139, 142-155, 157-181, 200-213, 217-225` |
| `SearchDialog` | 2 | `sim.menuManager.listCommands()` ([SP_MEN_02_06](./menus-actions.sp.md#SP_MEN_02_06)) | `MenuCommand.execute()` after the dialog has closed | `TextBox`, list of rows | `SearchDialog.java` |
| `SliderDialog` | 2 | `elm.getEditInfo(i)` (skip `!canCreateAdjustable`); `adjustableManager.findAdjustable(elm, i)` | `adjustableManager.adjustables`±; `adj.{min,max,sliderText,sharedSlider,createSlider,deleteSlider}` | hijacks `ei.{checkbox,choice,minBox,maxBox,labelBox}` | `SliderDialog.java:57-93, 95-163, 170-193, 195-248` |
| `SlidersDialog` | 2 | passive — fed by `AdjustableManager.addSlider(...)` | `Scrollbar` callbacks registered by caller | `VerticalPanel` rows (title, value, `Scrollbar`, 2× edit Button) | `SlidersDialog.java:17-24, 27-46, 53-97` |
| `ModelManagerDialog` | 2 | `ModelTiers.list(kind)` (the user's models of all kinds) | `ModelTiers.move`, `delete`; `DialogManager.editModel` | table, a list and two buttons per row, Close | `ModelManagerDialog.java` |

### 01_02. Integration patterns (legend)  {#SP_DSP_01_02}

| Pattern | Members |
|---------|---------|
| 1 — `EditDialog` subclass + post-apply hook | `EditDiodeModelDialog`, `EditTransistorModelDialog` |
| 2 — Hand-rolled `Dialog` subclass | `ControlsDialog`, `EditCompositeModelDialog`, `ScopePropertiesDialog`, `SearchDialog`, `SliderDialog`, `SlidersDialog`, `ModelManagerDialog` |
| 3 — `PopupPanel` escape hatch | `ScrollValuePopup` |

### 01_03. Persistence / side-effect matrix  {#SP_DSP_01_03}

| Dialog | Simulator touch | Undo push | LocalStorage touch |
|--------|-----------------|-----------|---------------------|
| `ControlsDialog` | `maxTimeStep`, `needAnalyze` | no | position/collapse via `getOptionPrefix="ControlsDialog"` |
| `EditCompositeModelDialog` | `updateModels`, `needAnalyze` | no | `model.setSaved` (subcircuit:\<name\>) |
| `EditDiodeModelDialog` | via inherited `EditDialog.apply → needAnalyze` | no | — |
| `EditTransistorModelDialog` | same | no | — |
| `SliderDialog` | none direct (via Adjustable) | no | — |
| `SlidersDialog` | none | no | position/collapse `"SlidersDialog"` |
| `ScrollValuePopup` | `needAnalyze` | **yes** (on open) | — |
| `ScopePropertiesDialog` | none (scope is display) | no | `scope.saveAsDefault` |
| `SearchDialog` | what the command does | what the command does | `recentCommands` |
| `ModelManagerDialog` | `ModelManagerDialog` | position, collapsed state | the models themselves: [SP_SHM_04_02](./shared-models.sp.md#SP_SHM_04_02) |

### 01_04. Constants (dialog-specific)  {#SP_DSP_01_04}

- `ControlsDialog.TIME_STEP_VALUES[22]` — 1pS → 10µS; 1/2/5 per decade.
- `ScrollValuePopup.e12[12]` — E12 preferred series.
- `ScrollValuePopup` decade ranges: R `1e-1..1e7`; C `1e-11..1e-3`; L `1e-6..1e0`.
- `EditCompositeModelDialog` chip anchor: `(50,50)-(200,50)`; canvas 400×400.
- `ScopePropertiesDialog` adaptive thresholds: `displayAll = height>600`, `displayScales = height>470`, where `height` is 4/5 of the window's height.
- `ScopePropertiesDialog` layout: the sections stand in a panel of the style `dialogScroll` that scrolls when the window is lower than the dialog; the row of buttons (OK, Save as Default) stands below that panel and stays inside the window, also after a section is opened or rows are shown (`Dialog.contentResized`, called at the end of `updateUi`).
- `SearchDialog`: at most 100 rows, the last 8 commands.

## 02. Contracts  {#SP_DSP_02}

### 02_01. Pattern 1 — Model-catalog post-apply  {#SP_DSP_02_01}

```
ctor: super(model); applyButton.removeFromParent()

apply() override (on OK):
    super.apply()                         # EditDialog row polling
    IF model.name is unnamed:
        model.pickName()                 # auto-name (diode and transistor)
    elm.newModelCreated(model)           # force getModelWithNameOrCopy rebind
    closeDialog()
```

### 02_02. Pattern 2 — EditCompositeModelDialog create/commit  {#SP_DSP_02_02}

```
createModel():
    model = new CustomCompositeModel(simulator.getCircuitAsComposite())
    sort extList by name
    validate: no pin-on-same-node, ≥1 ext pin (else throw)
    auto sizeX/Y from pin-counts per side

createDialog():
    IF model.name == null: add TextBox + Cancel
    ELSE: OK-only (name immutable)
    Canvas + showLabel/saveAcrossSessions checkboxes + 4× w/h buttons

mouseMove:
    overlapPin = hitTest(ptr)
    swap pos with dragging pin in extList
    rebuild chip from model

enterPressed (OK / Enter):
    model.setName(name); model.setSaved(saveCheck.getState())
    CustomCompositeElm.lastModelName = name
    simulator.updateModels(); needAnalyze()
```

### 02_03. Pattern 2 — ControlsDialog log-scale mapping  {#SP_DSP_02_03}

```
positionToTimeStep(p): return TIME_STEP_VALUES[p]   # O(1) array lookup

timeStepToPosition(ts):                              # O(22), log-space scan
    best = min_i | log10(TIME_STEP_VALUES[i]) - log10(ts) |
    return best

syncTimeStepBar():                                   # tab activation, scope exit; no bar command
    bar.setValueWithoutCommand(timeStepToPosition(simulator.maxTimeStep))
    updateLabel()                                    # programmatic updates never set the step (SP_AGA_06_01 item 18)
```

### 02_04. Pattern 2 — SliderDialog rebuild-on-change  {#SP_DSP_02_04}

```
buildDialog():
    FOR i = 0..; ei = elm.getEditInfo(i); break if null:
        IF !ei.canCreateAdjustable(): continue
        ei.checkbox = new Checkbox(...)       # HIJACK
        adj = adjustableManager.findAdjustable(elm, i)
        IF adj != null:
            ei.choice = Choice("New Slider", "Share: ...")   # HIJACK
            ei.{minBox, maxBox, labelBox} = TextBoxes         # HIJACK (populated from adj)

apply():
    FOR each hijacked ei:
        IF ei.checkbox.getState() AND adj == null: create Adjustable
        IF !ei.checkbox.getState() AND adj != null: remove Adjustable
        adj.min = parseUnits(ei.minBox); adj.max = parseUnits(ei.maxBox); adj.sliderText = ei.labelBox.getText()
    adjustableManager.reorderAdjustables()

itemStateChanged: apply + clearDialog + buildDialog    # same pattern as EditDialog
```

### 02_05. Pattern 3 — ScrollValuePopup  {#SP_DSP_02_05}

```
ctor(elm):
    circuitEditor.pushUndo()
    inf = elm.getEditInfo(0)
    values[] = sorted(e12 × decades, insert current value if absent)
    currentidx = indexOf(inf.value, values)
    render 5 Labels; center at currentidx

wheel(deltaY):
    currentidx += sign(deltaY) * wheelSensitivity
    clamp; setElmValue(currentidx)

setElmValue(i):
    ei.value = values[i]; elm.setEditValue(0, ei); sim.needAnalyze()

close(keep):
    IF !keep: setElmValue(originalIdx)  # revert (via setEditValue again)
    hide()
```

### 02_06. ScopePropertiesDialog apply  {#SP_DSP_02_06}

```
apply():
    FOR each ScopeCheckBox cb: scope.handleMenu(cb.menuCmd, cb.state)
    IF manualMode: scope.setManualScale(parseUnits(manualScaleBox.getText()))
    IF triggerEnabled: applyTriggerHistory(...)
    scope.setText(labelBox.getText())
closeDialog override:
    apply(); super.closeDialog()          # titlebar X auto-applies — inconsistent

refreshDraw (every sim step):
    update manual-scale UI only when NOT in manual mode (preserve user typing)
```

## 03. Validation Rules  {#SP_DSP_03}

### 03_01. Input Validation  {#SP_DSP_03_01}

- `EditCompositeModelDialog.createModel` validates: no two pins on same node; at least one external pin. Else throws.
- A name that another model has is taken only after a question; a built-in model's name never ([SP_SHM_02_08](./shared-models.sp.md#SP_SHM_02_08)). In `EditCompositeModelDialog` the answer "no" keeps the dialog open; the diode and transistor dialogs give the model a free `<name>-N`.
- `SliderDialog.einfos[10]` hard cap (inherited).
- `SliderDialog.apply` silent try/catch on parse (like `EditDialog.apply`).
- `ScrollValuePopup` assumes `getEditInfo(0)` is numeric; NPE otherwise.
- `ScrollValuePopup` pushes undo on open; `close(false)` revert does not push a second undo.
- `ScopePropertiesDialog.closeDialog` auto-applies (titlebar-X = Save, not Dismiss).
- `ModelManagerDialog`: contract in [SP_SHM_02_09](./shared-models.sp.md#SP_SHM_02_09). A model's editor opens above it; when that closes, the manager is the dialog in use again and shows the new values.
- `ControlsDialog` stashes widgets on `cirSim` (global state).

## 04. State Transitions  {#SP_DSP_04}

### 04_01. EditCompositeModelDialog lifecycle  {#SP_DSP_04_01}

```
idle ──menu──▶ createModel (validate) ──▶ createDialog (name empty path)
                                           │
                                           ▼
                              Canvas + name + checkboxes
                                           │
                                   user drags pin / types name
                                           │
                                           ▼
                               enterPressed / OK
                                           │
                          model.setName + setSaved; updateModels; needAnalyze
                                           │
                                           ▼
                                        closed
```

### 04_02. SliderDialog lifecycle  {#SP_DSP_04_02}

```
idle ──right-click elm──▶ buildDialog (hijacked EditInfo rows)
                             │
                             ▼
              user toggles checkbox / choice share target
                             │
                  itemStateChanged → apply + clearDialog + buildDialog
                             │
                             ▼
                           apply / OK / Cancel
```

## 05. Verification Criteria  {#SP_DSP_05}

### 05_01. Functional Expectations  {#SP_DSP_05_01}

| Contract | Scenario | Input | Expected |
|----------|----------|-------|----------|
| Diode model edit | unnamed model | click Create Simple Model | `pickName()` sets name; `newModelCreated` rebinds DiodeElm |
| Transistor model edit | unnamed model | same | bug: name stays null (pickName commented) |
| Composite create | current circuit w/ ≥1 ext pin | menu Create Subcircuit | dialog opens, canvas draws chip, save persists to local storage |
| ControlsDialog timestep | drag slider to 1µS | — | `simulator.maxTimeStep = 1e-6`; label updates |
| Slider sync | existing Adjustable | drag scope property | SlidersDialog row reflects live value |
| ScrollValuePopup wheel | right-click 10k resistor, wheel down | — | value traverses E12 series; element updates each tick |
| Search | type "resi" | — | the elements, commands and examples that match, the best name first |
| Scope property | click manual mode + type "500m" | — | `scope.setManualScale(0.5)` |

### 05_02. Invariant Checks  {#SP_DSP_05_02}

| Invariant | Verification |
|-----------|--------------|
| Exactly one `ControlsDialog` instance registered in `cirSim` bars | `cirSim.timeStepBar` reference-equal to dialog's scrollbar |
| SliderDialog hijacks only non-standard EditInfo fields | `minBox/maxBox/labelBox` only used here |
| ScrollValuePopup 5-slot label strip | always centred on `currentidx` |
| Composite pin validation runs before createDialog | no dialog shown for invalid circuit |
| EditDiodeModelDialog has no Apply button | `applyButton.getParent() == null` after ctor |

### 05_03. Integration Scenarios  {#SP_DSP_05_03}

| Scenario | Preconditions | Steps | Expected |
|----------|---------------|-------|----------|
| Create and save subcircuit | circuit with external pins | Create Subcircuit → name + save checkbox + OK | model persisted with the models its inner elements use; `CustomCompositeElm.lastModelName` set |
| Name in use | a subcircuit `amp` exists | Create Subcircuit → `amp` → OK | asked once; "no" keeps the dialog and the old model, "yes" replaces it |
| Delete a model | a subcircuit nothing uses | Models... → Delete in its row → confirm | model removed from the tier that holds it; the stored copy goes only with the session's model |
| Slider share | two elements + Adjustable on one | SliderDialog on the other → Share → existing slider | `adj.sharedSlider` set; redundant slider deleted |
| Scope transistor | attach scope to BJT | open ScopePropertiesDialog | checkbox set shows Ib/Ic/Ie/Vbe/Vbc/Vce rather than voltage/current |
| Search execute | — | type "new blank" → Enter | the dialog closes, then the command runs |

### 05_04. Edge Cases  {#SP_DSP_05_04}

| Case | Input | Expected |
|------|-------|----------|
| Unnamed transistor model edit | — | name stays null (bug) |
| >10 adjustable-eligible rows | synthetic | AIOOBE on `einfos[10]` |
| ScrollValuePopup on Choice row | — | NPE on `inf.value` |
| ScopePropertiesDialog titlebar X | open, change manual scale, click X | auto-applied (unexpected) |
| Composite dialog with unsaved `labelCheck` toggle | — | `showLabel` committed immediately, `saved` only on Enter |
| SearchDialog on a disabled command | Enter | the dialog stays open |
| ControlsDialog re-created | hypothetical | old Scrollbars orphaned in `cirSim` |

## 06. Constants  {#SP_DSP_06}

Grouped per-dialog in §01_04. Additional:
- `ControlsDialog.getOptionPrefix() = "ControlsDialog"`.
- `SlidersDialog.getOptionPrefix() = "SlidersDialog"`.
- `ModelManagerDialog` is modal (`setGlassEnabled(true)`).
- `EditCompositeModelDialog.closeOnEnter = true`.

## Changelog

| Date | Change |
|------|--------|
| 2026-12-31 | `ScopePropertiesDialog`: the table ends at its last item; the sections scroll above the buttons (task_20261231_123600_scope-dialog-height) |
| 2026-12-26 | `ModelManagerDialog` in place of `SubcircuitDialog` (task_20261226_030316_model-manager) |
| 2026-12-24 | §02_01, §03_01, §05_03: names in use ask (SP_SHM_02_08); unnamed transistor models get a name |
| 2026-12-25 | `ShortcutsDialog`: a field takes the key pressed in it ([SP_MEN_02_02](./menus-actions.sp.md#SP_MEN_02_02)) |
| 2026-04-19 | Initialized from existing codebase via onboard procedure. |
