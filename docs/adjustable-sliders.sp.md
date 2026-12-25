# Adjustable Sliders — Specification  {#SP_ADJ}

> **Code:** SP_ADJ
> **Status:** active
> **Created:** 2026-04-19
> **Updated:** 2026-12-25
>
> **Concept:** [C_ADJ](./adjustable-sliders.concept.md)
> **Depends on specs:** SP_LUW, [SP_ELB](./element-base.sp.md), SP_EIC, SP_IOF
> **Used by specs:** [SP_EDI](./canvas-editor.sp.md), [SP_MEN](./menus-actions.sp.md), [SP_EDF](./element-definitions.sp.md)
> **Plan:** [adjustable-sliders.plan.md](./adjustable-sliders.plan.md)

## 01. Data Structures  {#SP_ADJ_01}

### 01_01. Adjustable  {#SP_ADJ_01_01}

| Field | Type | Required | Default | Constraints |
|-------|------|----------|---------|-------------|
| elm | CircuitElm | yes | — | must be in `simulator().elmList` |
| editItem | int | yes | — | `0 <= editItem < getEditInfoCount(elm)` |
| minValue | double | yes | from `EditInfo.minVal` | `minValue != maxValue` |
| maxValue | double | yes | from `EditInfo.maxVal` | — |
| sliderText | String | yes | `EditInfo.name` minus trailing parens | non-empty |
| sharedSlider | Adjustable | no | null | if set, this adjustable owns no Scrollbar |
| logarithmic | boolean | yes | false | in force only when both limits are above zero, else the scale is linear |
| step | double | yes | 0 | 0 = any value; else the size of a step from `minValue` |
| flags | int | yes | 0 | as read from a `38` line: bit 0 = FLAG_SHARED, bit 1 = FLAG_LOG; not kept up to date |
| slider | Scrollbar | no (if shared) | — | HORIZONTAL, range 0..100, unit 1 |
| settingValue | boolean | yes | false | re-entrancy guard |

### 01_02. AdjustableManager  {#SP_ADJ_01_02}

| Field | Type | Default |
|-------|------|---------|
| adjustables | ArrayList<Adjustable> | empty |

Uniqueness key: `(elmIndex, editItem, sharedIndex)`.

### 01_03. Record `38` format  {#SP_ADJ_01_03}

    38 <elmIndex> F<flags> <editItem> <minValue> <maxValue> <sharedIndex> <escapedSliderText> [<step>]

- `elmIndex`: `simulator().locateElm(adj.elm)` or `-1` sentinel to abort.
- `F<flags>`: bit 0 (the field `sharedIndex` follows) is always written; bit 1 = logarithmic. A linear slider is `F1`, a logarithmic one `F3`.
- `sharedIndex`: `adjustables.indexOf(sharedSlider)` or `-1`.
- Label: `CustomLogicModel.escape(sliderText)`.
- `step`: written only when it is above 0; a missing, unreadable, infinite or not positive one means any value. A program that does not know the bit or the field reads the rest of the line as before.
- JSON has the same two as `logarithmic: true` and `step`, each written only when set ([SP_IOF_01_04](./io-framework.sp.md#SP_IOF_01_04)).

## 02. Contracts  {#SP_ADJ_02}

### 02_01. executeSlider  {#SP_ADJ_02_01}

    FUNCTION executeSlider():
        ei = elm.getEditInfo(editItem)
        changed = ei.value != getSliderValue()
        ei.value = getSliderValue()
        ei.fromSlider = true                   -- the element must not ask the user anything
        renderer().needsAnalysis()
        elm.setEditValue(editItem, ei)
        updateValueLabel()
        IF changed: setUnsavedChanges(true)    -- a history step: SP_UND_02_07
        cirSim.repaint()

### 02_02. execute (fan-out)  {#SP_ADJ_02_02}

    FUNCTION execute():
        IF settingValue: RETURN
        FOR each a in adjustableManager.adjustables:
            IF a.sharedSlider == this: a.executeSlider()
        executeSlider()

### 02_03. getSliderValue / setSliderValue  {#SP_ADJ_02_03}

    FUNCTION getSliderValue():
        s = sharedSlider != null ? sharedSlider.slider : slider
        RETURN valueAt(s.getValue())

    FUNCTION valueAt(p):                       -- p = 0..100
        IF logarithmic AND minValue > 0 AND maxValue > 0:
            v = minValue * (maxValue / minValue) ^ (p / 100)
        ELSE:
            v = minValue + (maxValue - minValue) * p / 100
        IF step > 0:
            n = min(round(|v - minValue| / step), floor(|maxValue - minValue| / step))
            v = minValue ± n * step            -- towards maxValue
        RETURN v

    FUNCTION setSliderValue(v):
        settingValue = true
        intV = the position of v by the scale above, rounded, within 0..100
        target = sharedSlider != null ? sharedSlider : this
        target.slider.setValue(intV)
        settingValue = false

- Limits, scale and step belong to the value, not to the scroll bar: values that share one bar each follow it between their own limits, on their own scale and by their own steps.
- An arrow of the bar and a notch of the wheel move the thumb to the next position at which a value of the bar changes, so a step wider than one position is reached with one click; when there is none, the thumb stays. When all values of the bar go by steps and one, set elsewhere, lies between two of them, the next step is counted from that value, and the thumb may stay in its place.
- A step that fits more than 10⁹ times between the limits is ignored.
- The bar has 101 positions: of more than 100 steps it reaches some.

### 02_04. createSliders  {#SP_ADJ_02_04}

    FUNCTION createSliders():
        dedupeAdjustables
        addMissingBuiltInAdjustables        -- one per HasBuiltInSlider element, range from its EditInfo
        dedupeAdjustables
        FOR each adj in adjustables:
            IF NOT adj.createSlider():
                adjustables.remove(adj)
        reorderAdjustables                  -- the added built-in ones before those that share
        createControlRows                   -- one row per HasControlWidget element; old rows removed first

Called after every load, including paste (`RC_RETAIN`). `ensureBuiltInSlider(elm, refresh)` adds a missing built-in adjustable and refreshes its label; `deleteSliders(elm)` also removes the element's control row. Mouse wheel over a `HasBuiltInSlider` element is forwarded to its adjustable (`onBuiltInSliderWheel`).

### 02_05. reorderAdjustables  {#SP_ADJ_02_05}

Stable-partition: all `sharedSlider == null` first (owners), then sharers. Preserves intra-group order.

### 02_06. The dialog of a slider  {#SP_ADJ_02_06}

`SliderDialog` has for each ticked value its limits, "Step (0 = any value)", the check box "Logarithmic Scale" and, for the owner of a bar, the label. Apply and OK take the limits, the step and the scale of a value together or none of them: a number that cannot be read, a step below zero or larger than the distance of the limits, or a logarithmic scale with a limit that is not above zero is told in the dialog, which stays open; the other values are still taken.

## 03. Validation Rules  {#SP_ADJ_03}

- `minValue != maxValue` (else degenerate scaling).
- `sliderText` non-empty (else `createSlider` returns false).
- `sharedSlider` must refer to an adjustable already present in `adjustables` at undump time.
- Dedup by `(elmIndex, editItem, sharedIndex)`; null elm or absent elm drops entry.

## 04. State Transitions  {#SP_ADJ_04}

| From | To | Trigger | Side effect |
|------|----|---------|-------------|
| unbound | owned | checkbox toggle in SliderDialog | `adjustables.add(adj)`; `adj.createSlider(ei.value)` |
| owned | shared | Choice change to "Share Slider: X" | `sharedSlider = X`; `deleteSlider()` |
| shared | owned | Choice change to "New Slider" | `sharedSlider = null`; `createSlider` |
| any | removed | checkbox unchecked / element deleted | `deleteSlider()`; `adjustables.remove(adj)` |

## 05. Verification Criteria  {#SP_ADJ_05}

### 05_01. Functional  {#SP_ADJ_05_01}

| Contract | Scenario | Input | Expected |
|----------|----------|-------|----------|
| executeSlider | drag to midpoint | slider=50 | ei.value = (min+max)/2; elm updated |
| execute (shared) | owner drag | 2 followers | all 3 elements updated |
| valueAt | logarithmic, 1..1000000 | position 50 | 1000 |
| valueAt | 100..1000, step 250 | position 100 | 850, the last step that fits |
| execute (shared) | owner linear 0..100, follower logarithmic 1..10000 | position 50 | 50 and 100 |
| dump/undump roundtrip | share topology | 3 adj, 2 share owner 0 | owners-first order preserved; followers resolved |

### 05_02. Invariants  {#SP_ADJ_05_02}

| Invariant | Verification |
|-----------|--------------|
| re-entrancy guard | `settingValue` true inside `setSliderValue`; `execute` no-op |
| unique per key | no two adjustables share `(elmIndex, editItem, sharedIndex)` |
| built-in auto-bound | every `HasBuiltInSlider` element has an adjustable for `getBuiltInSliderItem()` after `createSliders` (pot item 3, LDR 1, NTC 5, VarRail 3) |
| control rows | exactly one Sliders-dialog row per `HasControlWidget` element of the active document |

### 05_03. Edge Cases  {#SP_ADJ_05_03}

| Case | Input | Expected |
|------|-------|----------|
| element deleted mid-session | `deleteSliders(elm)` | all bindings removed reverse-iter |
| >10 edit items | element with 12 items | AIOOB in SliderDialog (known bug) |
| value above what the element accepts | a source frequency above its limit ([SP_WFM_03_04](./waveforms.sp.md#SP_WFM_03_04)) | the element keeps the limit, the value label shows it, the thumb stays where the user put it |
| logarithmic with a limit of zero or below, from a file | `F3`, min 0 | linear; the bit is kept |
| label empty | sliderText="" | createSlider returns false; dropped |
| malformed `38` line | bad tokenizer | partial Adjustable; dropped if elm=null |

## Changelog

| Date | Change |
|------|--------|
| 2026-04-19 | Initialized from existing codebase via onboard procedure. |
| 2026-09-30 | `HasBuiltInSlider` / `HasControlWidget`; createSliders on paste; rounding slider position. |
| 2026-12-24 | §02_01: a changed value sets the modified mark; so does Apply in the slider definition dialog. |
| 2026-12-24 | §02_01: `fromSlider`; §05_03: a value the element limits. |
| 2026-12-25 | §01_03, §02_03, §02_06: logarithmic scale and step; a value that shares a bar is shown by its own limits. |
