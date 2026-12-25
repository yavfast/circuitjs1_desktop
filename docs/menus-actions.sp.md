# Menus & Actions — Specification  {#SP_MEN}

> **Code:** SP_MEN
> **Status:** active
> **Created:** 2026-04-19
> **Updated:** 2026-12-25
>
> **Concept:** [C_MEN](./menus-actions.concept.md)
> **Depends on specs:** SP_UTL, SP_DRT, SP_IOF, SP_DOC, [SP_EDI](./canvas-editor.sp.md)
> **Used by specs:** [SP_EDI](./canvas-editor.sp.md), [SP_CLP](./clipboard.sp.md), [SP_SCP](./scope-visualization.sp.md)
> **Plan:** [menus-actions.plan.md](./menus-actions.plan.md)

## 01. Data Structures  {#SP_MEN_01}

### 01_01. MyCommand  {#SP_MEN_01_01}

| Field | Type | Required | Description |
|-------|------|----------|-------------|
| menuName | String | yes | Funnel key — `file`/`edit`/`main`/`options`/`scopes`/`scopepop`/`elm`/`key`/`circuits`/`view`/`zoom`. |
| itemName | String | yes | Slug within `menuName`. Mutable via `setItemName`. |

### 01_02. MenuManager public fields  {#SP_MEN_01_02}

`MenuBar`s: `menuBar, mainMenuBar, fileMenuBar, editMenuBar, drawMenuBar, circuitsMenuBar, optionsMenuBar, elmMenuBar, selectScopeMenuBar`, plus `subcircuitMenuBar[]`.

`CheckboxMenuItem`s (all public): `dotsCheckItem, voltsCheckItem, powerCheckItem, smallGridCheckItem, crossHairCheckItem, showValuesCheckItem, conductanceCheckItem, euroResistorCheckItem, euroGatesCheckItem, printableCheckItem, conventionCheckItem, noEditCheckItem, mouseWheelEditCheckItem, toolbarCheckItem, mouseModeCheckItem`.

Arrays / maps: `TreeMap<Integer, String> shortcuts` (class name by the code of the key, `KeyNames`), `HashMap<String,String> classToLabelMap`, `Vector<CheckboxMenuItem> mainMenuItems`, parallel `Vector<String> mainMenuItemNames`.

### 01_03. Toolbar state  {#SP_MEN_01_03}

| Field | Type | Description |
|-------|------|-------------|
| highlightableButtons | Map<String, ToolbarButton> | Keyed by `MyCommand.itemName` (only for `menu == "main"`). |
| runStopButton | ToolbarButton | Flips CSS via `updateRunStopButton` from `cirSim.simIsRunning()`. |
| euroResistors | boolean | Swaps resistor icon via `setEuroResistors`. |

## 02. Contracts  {#SP_MEN_02}

### 02_01. menuPerformed(menu, item)  {#SP_MEN_02_01}

Purpose: Dispatch a user command to the owning subsystem.

Input:
| Parameter | Type | Required | Constraints |
|-----------|------|----------|-------------|
| menu | String | yes | interned literal (`file`, `edit`, `main`, …). |
| item | String | yes | interned literal slug. |

Processing logic:
    FUNCTION menuPerformed(menu, item):
        IF menu == "key" AND mouseElm != null: menu = "elm"
        SWITCH menu:
            "file"    -> newtab|open|save|import*|export*|createsubcircuit|print|recover
            "edit"    -> undo|redo|cut|copy|paste|duplicate|flip*|split|selectAll|search|delete|sliders|centrecircuit
            "main"    -> circuitEditor.setMouseMode(item); updateToolbar
            "options" -> dialogManager.show*Dialog | setOptionInStorage toggles
            "scopes"  -> scopeManager.stackAll|unstackAll|combineAll|separateAll
            "scopepop"-> scope.handleMenu(item, state)
            "elm"     -> contextual on mouseElm (viewInScope, addToScopeN, …)
            "zoom"    -> renderer.zoomCircuit(+/-/0)
            "circuits"-> load preset file + new tab
        cirSim.repaint()

**print** (`CirSim.doPrint`): draws the circuit in the printable look to a PNG, puts it into a hidden iframe and calls the frame's `print()` from its `load` event, when the picture is decoded. A call before that prints an empty page on current Chromium. The frame is removed on `afterprint`.

### 02_02. onPreviewNativeEvent  {#SP_MEN_02_02}

    FUNCTION onPreviewNativeEvent(e):
        ON KEYUP: circuitEditor.releaseSwitchKey(code)       # [SP_ESW_02_04]
        IF dialogManager.dialogIsShowing():
            route Enter/Escape to ScrollValuePopup or active Dialog
            RETURN
        ON KEYDOWN without Ctrl/Alt/Meta: IF circuitEditor.pressSwitchKey(..): cancel, RETURN
        ON KEYPRESS of a key that no element has, or of any with editing disabled: dispatch + - 0 /
        IF noEditCheckItem.getState(): RETURN
        ON KEYDOWN:
            cls = menuManager.shortcuts[KeyNames.codeOf(code, modifiers)]
            IF cls != null: circuitEditor.setMouseMode(cls), cancel, RETURN
            dispatch Delete/Backspace/Escape
            dispatch Ctrl/Meta + C/X/V/Z/Y/D/A/P/N/T/S/O
        ON KEYPRESS:
            cls = menuManager.shortcuts[KeyNames.latin(cc, code)]
            IF cls != null: circuitEditor.setMouseMode(cls)
            ELSE IF space: Select

**Codes of shortcuts** (`KeyNames`). A character (space to `~`) is its own code. F1–F12, Home, End, Page Up, Page Down and Insert, alone or with modifiers, and the letters, digits and signs with Ctrl, Alt or Meta have the code `300 + key code + modifiers << 8` (Shift 1, Ctrl 2, Alt 4, Meta 8), as in Falstad's program. The storage key `shortcuts` holds `1;code=Class;…`: records of older versions are read as they are.

**Layouts.** A letter of another alphabet counts as the Latin letter of its key in the same case, so shortcuts work with a Cyrillic layout too. An accented Latin letter (Polish AltGr+C) is no shortcut.

**Reserved.** The combinations of the program itself (Ctrl or Cmd with C/X/V/Z/Y/D/A/P/N/T/S/O, Ctrl+Shift+T) cannot be given to an element: the dialog marks them red as it does a key given twice, and OK waits. A combination with a further modifier (Ctrl+Shift+C) can be given, and the element comes first. Escape, Enter, Tab, Delete and Backspace are no shortcuts; the last two clear a field of the dialog.

### 02_03. dumpOptions  {#SP_MEN_02_03}

Emits the `$` header line: `dots`, `smallGrid`, `!volts`, `power`, `!showValues`, `autoTimeStep` flags, plus `maxTimeStep`, `iterCount`, `current`, `voltageRange`, `power`, `minTimeStep`. Uses `CircuitElm.dumpValues`.

### 02_04. Context menus  {#SP_MEN_02_04}

`doPopupMenu` opens the menu of a docked scope, an element, a scope element or the empty canvas at the mouse, one at a time (`showContextPanel`). It is measured first and moved left and up so that all of it is in the window; the menu of the empty canvas also leaves room for its submenus (400 × 450 px).

### 02_05. Circuits menu  {#SP_MEN_02_05}

`CircuitLoader.processSetupList` builds the menu from `public/setuplist.txt`: `+title` opens a submenu, `-` closes it, `#` is a comment, `file title` is an example of `public/circuits/` (`>` before the file: the circuit loaded at the start). Titles are translated by `Locale.LS`.

Rules for an example:
- Saved in the text format of this program, not in another program's: agents and the MCP resource `circuitjs://examples/{path}` serve the file as it is.
- Loads without a warning, needs no element or option this program lacks, and runs without a stop.
- Has a line in `setuplist.txt` and a Ukrainian title in `locale_uk.txt`.
- An example that Falstad's program changes later follows the change only where it simulates or shows better here; ours keeps its saved state otherwise.
- A changed example renews its values in `tests/live/fixtures/solver_corpus.json` and its texts in `LAYOUT_CALIBRATION` of the live harness.

## 03. Validation Rules  {#SP_MEN_03}

- Menu + item values must be interned string literals (enforced by convention; breaks silently otherwise).
- A shortcut is one char, a character or a code of `KeyNames`; it is shown by `KeyNames.displayText`.
- Toolbar variant-button `MyCommand.setItemName` must match a `mainMenuItems` class name.

## 04. State Transitions  {#SP_MEN_04}

| From | To | Trigger | Side effect |
|------|----|---------|-------------|
| idle | Dispatching | menu click / shortcut | `menuPerformed(menu,item)` invoked |
| Dispatching | idle | handler returns | `cirSim.repaint()` |

## 05. Verification Criteria  {#SP_MEN_05}

### 05_01. Functional  {#SP_MEN_05_01}

| Contract | Scenario | Input | Expected |
|----------|----------|-------|----------|
| menuPerformed | "edit","cut" | selection present | `clipboardManager.doCut`; selection deleted |
| menuPerformed | "main","Resistor" | — | `setMouseMode("Resistor")`; cursor=cross |
| onPreviewNativeEvent | Ctrl+Z | no dialog | `doUndo` |
| onPreviewNativeEvent | r key | no dialog, shortcuts[r]="Resistor" | enters ADD_ELM Resistor |
| onPreviewNativeEvent | the same key, Ukrainian layout («к») | as above | enters ADD_ELM Resistor |
| onPreviewNativeEvent | F3, Ctrl+Alt+K, Space, 0 given to an element | no dialog | enters ADD_ELM; 0 does not zoom |

### 05_02. Invariants  {#SP_MEN_05_02}

| Invariant | Verification |
|-----------|--------------|
| One funnel | every non-runStop button creates MyCommand |
| Locale-wrapped labels | `Locale.LS` on every `menuItemWithShortcut` call |

### 05_03. Edge Cases  {#SP_MEN_05_03}

| Case | Input | Expected |
|------|-------|----------|
| dynamic string | `String.valueOf("save")` | silently misses branch (known smell) |
| Ctrl+Shift+T duplicate | — | second branch unreachable |
| other alphabet | é, ß on a key that is no Latin letter | ignored |
| run/stop button | click | bypasses funnel, direct handler |

## Changelog

| Date | Change |
|------|--------|
| 2026-04-19 | Initialized from existing codebase via onboard procedure. |
| 2026-12-23 | §02_01: printing waits for the picture. |
| 2026-12-24 | §02_04: a context menu is moved into the window. |
| 2026-12-25 | §02_05: the Circuits menu and what an example must meet; 53 examples of Falstad's program added |
| 2026-12-25 | §02_02: F1–F12, Home and combinations with Ctrl, Alt or Meta as shortcuts; other alphabets; keys of switches |
| 2026-12-25 | §02_05: when an example follows Falstad's program and what is renewed with it; 24 examples updated |
