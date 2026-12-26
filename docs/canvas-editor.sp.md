# Canvas Editor — Specification  {#SP_EDI}

> **Code:** SP_EDI
> **Status:** active
> **Created:** 2026-04-19
> **Updated:** 2026-12-26
>
> **Concept:** [C_EDI](./canvas-editor.concept.md)
> **Depends on specs:** [SP_ELB](./element-base.sp.md), SP_RND, SP_GEO, SP_UTL, SP_SIM, SP_DOC
> **Used by specs:** [SP_DED](./definition-editor.sp.md)
> **Plan:** [canvas-editor.plan.md](./canvas-editor.plan.md)
>
> Specification of the interactive editor shell: data structures, operation contracts, mode state-machine rules, verification scenarios.

## 01. Data Structures  {#SP_EDI_01}

> Implements: [C_EDI_02](./canvas-editor.concept.md#C_EDI_02)

### 01_01. MouseMode  {#SP_EDI_01_01}

Enum discriminator used by `CircuitEditor` and `CircuitRenderer` for cursor style, drag branch, and toolbar highlighting.

| Value | Meaning |
|-------|---------|
| `ADD_ELM` | Creating a new element (mouseModeStr names the class). |
| `DRAG_ALL` | Pan the viewport. |
| `DRAG_ROW` | Move the handles that are in the row of the press ([§02_05](#SP_EDI_02_05)). |
| `DRAG_COLUMN` | The same for a column. |
| `DRAG_SELECTED` | Move selected elements; refused onto the exact place of an element that is not selected (`allowMove`). |
| `DRAG_POST` | Drag a single post of the hovered element; with Shift during the drag, the whole joint: every element whose start or drawn end (`getDrawnEnd()`, SP_ELB_01_05) is there. The joint is looked up once, at the first step of the gesture. |
| `SELECT` | Default; hit-test + rubber-band. |
| `SELECT_POSTS` | Choose pins by an area and drag them ([§02_11](#SP_EDI_02_11)). |
| `DRAG_SPLITTER` | Drag the scope/circuit area splitter. |

Invariants:
- `tempMouseMode` is reset to `mouseMode` when the gesture ends.
- In `ADD_ELM`, `mouseModeStr` is non-null and matches a registered element class name.

### 01_02. CircuitEditor state  {#SP_EDI_01_02}

Fields:
| Field | Type | Default | Constraints | Description |
|-------|------|---------|-------------|-------------|
| mouseMode | MouseMode | SELECT | non-null | Sticky mode. |
| tempMouseMode | MouseMode | SELECT | non-null | Per-gesture mode. |
| mouseModeStr | String | "Select" | non-null | Label for renderer/toolbar. |
| dragging | boolean | false | — | True between mouseDown and the end of the gesture. |
| pressedButton | int | 0 | — | The button that started the gesture; only its release ends it. |
| draggedLine | List | null | — | The handles a row or column drag moves, looked up at the press. |
| mouseDownTime | long | 0 | ms | Used for 150 ms drag-upgrade timer. |
| dragGridX/Y, initDragGridX/Y | int | — | grid-snapped | Snapped drag state. |
| mouseElm | CircuitElm | null | — | Hovered element. |
| menuElm | CircuitElm | null | — | Right-click target. |
| dragElm | CircuitElm | null | — | Mid-creation element. |
| heldSwitchElm | SwitchElm | null | — | Momentary-switch tracking. |
| selectedArea | Rectangle | null | — | Rubber-band rectangle. |
| gridSize / gridMask / gridRound | int | 16/-16/7; small 8/-8/3 | pow2 | Grid snap; placed elements: §02_08. |
| wheelSensitivity | double | 1.0 | > 0 | Wheel zoom gain. |

Constants: `POST_GRAB_SQ = 25`, `MIN_POST_GRAB_SIZE = 256`, `DRAG_DELAY = 150`.

### 01_03. CircuitRenderer state  {#SP_EDI_01_03}

| Field | Type | Default | Description |
|-------|------|---------|-------------|
| transform | double[6] | identity | 2×3 affine for Context2d.setTransform. |
| canvasWidth/Height | int | — | Logical (CSS) pixels. |
| circuitArea | Rectangle | — | Usable area excluding scope strip. |
| scopeHeightFraction | double | 0.2 | Vertical share reserved for docked scopes. |
| currentMult / powerMult | double | — | Per-frame animation multipliers. |
| framesPerSecond / stepsPerSecond | double | 0 | EMA statistics. |
| needsAnalysis / needsRepaint | boolean | false | Coalescing flags. |
| perfmon | PerfMonitor | — | Developer-overlay collector. |

## 02. Contracts  {#SP_EDI_02}

### 02_01. setMouseMode  {#SP_EDI_02_01}

Purpose: Change the sticky mode and cursor.

Input: `String modeName` *or* `MouseMode mode`.

Processing logic:
    FUNCTION setMouseMode(name):
        mouseMode      = mapStringToEnum(name) or SELECT
        tempMouseMode  = mouseMode
        mouseModeStr   = name
        setCursorStyle(mouseMode)
        menuManager.doMainMenuChecks()
        toolbar.highlightButton(name)

### 02_02. pushUndo  {#SP_EDI_02_02}

Forwards to `undoManager.pushUndo()`. Every mutating edit path must call this *before* mutating `simulator().elmList`. See [SP_UND_02_01](./commands-undo.sp.md#SP_UND_02_01). A mouse gesture uses `pushUndoForGesture` and `noteGestureChange` instead, a dialog or a bar `edit(step, action)` ([SP_UND_02_07](./commands-undo.sp.md#SP_UND_02_07)). Every such path also sets the modified mark (`setUnsavedChanges(true)`), the flips, the wire split and the scope commands included.

### 02_03. doPaste(text)  {#SP_EDI_02_03}

Purpose: Deserialize a clipboard payload and insert at the cursor.

Processing logic:
    FUNCTION doPaste(text):
        pushUndo
        clearSelection
        circuitLoader.readCircuit(text, RC_RETAIN | RC_NO_CENTER)
        selectNewItems
        IF canMoveNewItems THEN moveNewItems(deltaFromOldBBoxOrCursor)
        needAnalyze; setUnsavedChanges(true)

### 02_04. Render pipeline  {#SP_EDI_02_04}

    FUNCTION render():
        perfmon.startContext("render()")
        checkCanvasSize                          -- DPR resync
        scopeManager.setupScopes()
        g = new Graphics(canvasContext)
        setupFrame(g)                            -- bg colour
        updateSimulationTimers()                 -- currentMult/powerMult/fps
        perfmon.startContext("graphics")
        drawCircuit(g):
            setTransform(dpr * user scale/translate)
            drawElements
            drawHandles
            drawBadConnections
            drawSelectionAndCursor
            setTransform back to screen space
            drawBottomArea
        perfmon.stopContext("graphics")
        IF developerMode  THEN drawDeveloperInfo
        IF showMouseMode  THEN drawMouseMode
        cirSim.callUpdateHook()

**Failures.** One part of the frame that throws does not stop the picture:

- `repaint()` accepts the next request whatever the outcome of `render()`.
- An element that throws in `draw` is shown as a red line between its ends; the elements after it are drawn with the graphics state they would have had without the failure. The same holds for the scope layout, each docked scope, the posts, the handles, the element being placed and the info box: a failing part is missing, the rest is there.
- The first failure of an element (by its ID) or a part writes one log entry (`Exception while drawing …`) and goes to the global exception handler, which shows its dialog. Later frames are silent, after undo and redo too, until the content of the document is replaced.
- The image export of the menu draws its elements by the same rule. The agent's `render` does not: it reports the failure ([SP_AGA_02_08](./agent-api.sp.md#SP_AGA_02_08)).

**Order.** Elements are drawn in list order, except the element that stopped the simulation: it comes last, in red, so nothing hides it.

**Speed beside the time.** `t = … (N x)` shows the measured speed: simulated time per real time, over the last second at most, updated five times a second, with two digits. A change of the speed bar or of the longest time step starts the measurement again. It is shown from 0.1 on, and not while the simulation is stopped or a run (agent or user) steps the document.

**Info box.** An element's lines are at most as wide as the box (160 px) for a built-in transistor, MOSFET and JFET; the lines move closer (down to 11 px) when the window is too low for all of them.

### 02_05. What a gesture takes and when it ends  {#SP_EDI_02_05}

Purpose: a mouse gesture changes only what was under the press, and is over when its button is up.

**What it takes**
- A row or a column (`findLine`, `dragLine`): the handles in the line of the press, looked up once, so the line passes other elements without taking them along. Every handle counts (both ends of an element with one post, the four corners of a transformer), and an end drawn in the line but stored off it, unless the start of the element is in the line too. Each step moves a handle to the present place of the line, so an element that refuses a step (its ends would meet) catches up at the next one. An element placed only along its axis (`noDiagonal`: gates, relays, MOSFETs) does not move across it. The circuit is analysed again after each step.
- A move (`allowMove`): no element is put exactly on another one, with the same ends in the same or the reversed order. Selected elements are not in each other's way: they move together.
- A press in a docked scope takes nothing in the circuit: `mouseElm` is then the plotted element, not one under the mouse. Moves do nothing, no wire is split, no switch is toggled.
- A new element (`dragElm`): the element under the press loses its highlight at the first move.

**A click with Shift** takes the element under the cursor into the selection, or out of it, and leaves the rest of the selection. It works at an end of the element and on the lever of a switch, which is not toggled then. A click on an empty place, and a click without Shift, clear the selection. A drag with Shift is what it was: an area that adds to the selection, a move of the element, or, from an end, a move of the whole joint.

**When it ends** (`endGesture`)
- With the release of the button that started it, over the canvas or anywhere else: `CirSim` passes a release outside the canvas on (`onMouseUpOutside`). A release of another button is ignored; on Windows the right button is released before the context menu opens, and the selection must still be there.
- At the first move with no button down (`buttons` of the browser event; the touch handler sets it in the events it makes), when no release came (a tab switch, a window of the system).
- Leaving the canvas does not end it: it goes on when the mouse comes back with the button down. `mouseElm` is kept meanwhile.
- What was done so far stays, as one history step: a new element is placed as last drawn, a push button is let go. A release outside the canvas is no click: it clears no selection and does no Ctrl-click split.

### 02_06. Mirroring and turning  {#SP_EDI_02_06}

Purpose: Flip X (left to right) and Flip Y (top to bottom) turn elements into their mirror image, Rotate Left and Rotate Right turn them by 90°, so a mirrored or turned circuit works as before. The items are in the Edit menu and in the menu of an element; they take the selected elements, all of them when none is selected.

- Every pin lands on the mirror image of its place and keeps its name and its node, whichever way the element was drawn. For a switch the places count: the throws are numbered from the other side, and the position changes with them, so the contacts that were closed stay closed ([SP_ESW_02_01](./elements-switches.sp.md#SP_ESW_02_01)).
- An element that looks different on its two sides stores the side in a flag, or its drawing would follow the direction of its ends. A flip along the element (Flip X of a horizontal one) needs no change of the flag, the other two do.
- An element flipped alone stays at its place: Flip X and Flip Y twice give the element as it was, also a circuit with texts, whose ends do not count. Several elements are mirrored about a point of the grid or the middle of a cell, so their pins stay on the grid beside a text or a box that is not.
- **A turn is two mirrorings** (`flipY` and `flipXY`, the diagonal one), so an element has no code of its own for it. It goes about the point of the grid, or the middle of a cell, nearest to the middle of the posts; an element with less than two posts counts with its ends, a chip never does, a text with its start only: its end follows the drawing. A text stays horizontal, its start turns. Of two equally near points the one of the grid is taken, so the turned elements give the same point again: a turn back, or four turns, bring everything to its place, whatever the size.
- A middle pin that an odd length puts between two cells is rounded along the element; the flags of that rounding change places in a diagonal mirroring (`AnalogSwitchElm`, `AnalogSwitch2Elm`, `TriStateElm`).
- An element that cannot be mirrored refuses (`canFlipX`, `canFlipY`, `canFlipXY`; `canRotate` is the last two). While one is among the elements to flip, the action does nothing; the menu items are disabled at the next change of the circuit or the selection.
- **Decision (2026-12-25): two turns instead of Flip XY**, as in the original program since 2026. A diagonal mirroring is a turn and a flip. The names Flip X and Flip Y stay, with their translations.
- **Files stay as they look.** A new side flag is one that older files cannot have set; where older versions drew a flag wrong, another flag is used. Old files keep their pins on their wires.

| Element | Side flag | Older files |
|---|---|---|
| JfetElm | 128 | flag 8 (that of a MOSFET), set by a flip before 2026-12-24, had no effect and has none |
| TriodeElm | 1; 2 = the plate is on the same side in both directions | without flag 2 the plate changes sides with the direction |
| DarlingtonElm | 2 | the flip was refused in part or swapped collector and emitter |
| OpAmpRealElm | 4 (inputs and supplies) | 2 swaps the inputs only |
| Switch2Elm, MBBSwitchElm | 8 | §02_01 of the switches |
| TransLineElm | a negative width: the second conductor is above or to the left | the flip across the line was refused |
| CustomTransformerElm | 1 | [SP_EMG_03_01](./elements-magnetics-transmission.sp.md#SP_EMG_03_01) |

### 02_07. Wheel and zoom  {#SP_EDI_02_07}

Purpose: the wheel acts on what is under the cursor, and a zoom moves nothing it should not.

- **Amount.** `CirSim.wheelUnits(event)`: 3 for one notch of a mouse, fractions for a touchpad, positive towards the user. Never `getDeltaY()` of a GWT wheel event: it tells the direction only. One notch moves a slider by one step; two notches step the value of a resistor, capacitor or inductor, and the time per division of a scope (at `wheelSensitivity` 1).
- **Target**, the first that applies:

| Under the cursor | Condition | Effect |
|---|---|---|
| a docked scope | none | its time per division; never the plotted element |
| PotElm, VarRailElm, LDRElm, ThermistorNTCElm | editing by the wheel is on | the built-in slider |
| ResistorElm, CapacitorElm, InductorElm | editing by the wheel is on | the value pop-up opens and takes the next events; no zoom |
| anything else | no dialog is open | zoom |

  Editing by the wheel is on when "Edit Values With Mouse Wheel" is checked, "Disable Editing" is not, and the last zoom was over a second ago.
- **Zoom step.** `scale *= exp(units * wheelSensitivity / 100)`, `units` at most 50; the menu uses ±20. A ratio, so steps back lead back to the same view.
- **Fixed point.** The point of the circuit under the cursor (from the menu: in the middle of the circuit area) stays, computed without rounding.
- **Centring** (Center Circuit, a load, a tab without a view): the picture area of [SP_IEU_02_07](./import-export-ui.sp.md#SP_IEU_02_07) fills the circuit area, at a scale of at most 1.5.
- **Limits.** 0.2 to 2.5. For a circuit so large that half of its fitting scale is below 0.2, that half is the lower limit. At a limit nothing changes, the position included. A scale already beyond a limit is not pushed back to it.

### 02_08. The grid and the pins of placed elements  {#SP_EDI_02_08}

Purpose: Small Grid (cells of 8 px in place of 16 px) is for what is drawn next. It does not move what stands in the circuit.

The grid decides where a pin stands in eight elements (`CircuitElm.hasGridPins`): potentiometer, SCR, triac, real op-amp (supply pins), tapped transformer (tap), both analog switches, tri-state buffer.

- **Follows the circuit.** Such an element is laid out with the grid of its circuit while its flags have no grid of its own. A new element has none, nor has one from an older file.
- **Change of the grid** (`CircuitEditor.changeGrid`, the menu item). Each such element without a grid of its own gets the one before the change: `FLAG_GRID_SMALL` (bit 28) or `FLAG_GRID_LARGE` (bit 29). It keeps this grid, also when the circuit goes back. A file whose grid was never changed gets no new flags.
- **Rounding.** An element with a grid of its own rounds a pin from its own post, not from the zero of the sheet: a move by one small cell keeps its shape.
- **Paste** (`takePastedGrid`; the content names its grid in the options line or in `simulation.display.small_grid`). Content with the small grid turns Small Grid on, and the elements of the circuit keep the large one. Content with the large grid leaves the circuit's grid, and the pasted elements keep the large one. Content that names no grid takes that of the circuit.
- The change is no history step and does not set the modified mark, as the item itself.
- **Too short.** An SCR or a triac that keeps the large grid and is made shorter than it allows (48 px) is laid out with the small one, down to 32 px; one that follows the circuit collapses, as before.

Limit: an element with a post off the large grid in a circuit with the large grid is rounded to the sheet until the grid is changed, then from its post; its pin may move by 8 px. No example has one.

Decision (2026-12-25): the pins stay, instead of a rebuild at the click, which would take them off their wires at once. The original program ignores the two bits.

### 02_09. The net under the cursor  {#SP_EDI_02_09}

Purpose: while Shift is held, everything joined with the wire or the pin under the cursor is shown over the circuit: the wires of the net as thick lines and the pins on it as discs, both in the selection colour (`NetHighlight`).

- **What is joined.** Posts at one place, the ends of a wire and of a closed switch (`isRemovableWire`), labels of the same text, all grounds. These are the posts that share a node in the simulator. A two-way switch joins nothing: the simulator gives its posts different nodes.
- **Where it starts** (`CircuitEditor.getShownNet`): the pin under the cursor, else what joins posts by itself (a wire, a closed switch, a label, a ground). The body of another element shows nothing.
- **Found from the drawing**, not from the node numbers: in a stopped circuit those are out of date after an edit, until the next step.
- **The key.** Pressing or releasing Shift is enough, the mouse may rest; a move of the mouse takes the state of the key from its event. Nothing is shown during a gesture; a press of Shift in an open dialog does nothing. The state of the key belongs to the session, not to a tab, and a window that loses the focus takes the key as released.
- It works with "Disable Editing" too. It is part of the frame on the screen only: no picture for a file has it, the circuit and the history do not change.

### 02_10. A drag from the toolbar  {#SP_EDI_02_10}

Purpose: an element is placed by dragging its icon from the toolbar, or from the palette of an icon, onto the circuit. A click on the icon chooses the mode, as before.

- **Start.** The left button goes down on the icon of an element and the mouse goes 6 px away. Before that it is a click. Not while a dialog is open or editing is disabled.
- **While it lasts** the element stands under the cursor: held by its middle, an element with one post by the post. Its size is fixed (`getDropSize`): 64 px, a gate or an op-amp 96 px, all from left to right; a ground hangs down 16 px, a rail stands up 48 px. Shift, also pressed or released with the mouse at rest, turns it by 90° to the left. Outside the circuit area (the toolbar, the scopes) and over a panel or a window above it there is no element.
- **The end** is that of every gesture ([§02_05](#SP_EDI_02_05)): the release places the element, as one history step; let go outside the circuit area, nothing is placed and there is no step. Escape gives the drag up. Presses of other keys and of other mouse buttons do nothing meanwhile; the release of a key counts, so a switch held by its key goes back.
- The mode stays what it was, also when the icon is let go over itself after a drag, so the next press on the circuit does what it did before.
- `CirSim.onPreviewNativeEvent` asks `CircuitEditor.dragFromToolbar` first: the drag runs over the whole page, not only over the canvas.
- By mouse only; a touch on an icon is a click.

### 02_11. Choosing and dragging pins  {#SP_EDI_02_11}

Purpose: a part of a circuit is moved away or closer and stays connected. The mode `SELECT_POSTS`, menu Draw → Drag → "Select/Drag Pins", class `PostSelection`.

- **Choice.** A drag from a free place draws an area and chooses the pins in it, its border included; a text, a box or another element without pins when its middle is inside. Shift adds to the choice. A click on a free place without Shift clears it, and so does another mode. The mode shows every pin; those that would move are larger and in the colour of the selection.
- **What moves** follows from the choice, for each element with a chosen pin:

| Element | Does |
|---|---|
| all its pins are chosen | moves |
| a plain line between two pins (wire, resistor, …), one end chosen | stretches, at any angle |
| another one with two handles (op-amp, gate, transistor), the chosen pins belong to one end | stretches along its axis; the other pins of this end are chosen too |
| any other (chip, ground, transformer, pins of both ends) | moves; all its pins are chosen too |

  A pin chosen this way brings in the elements joined to it, until nothing is added. Which pins belong to an end is found by moving each end outwards for a moment.
- **The drag** starts at a chosen pin, or at the body of an element that moves as a whole (not of a wire), a switch included. As long as an element stretches along its axis only, everything moves along this axis; elements stretching along both axes let nothing move.
- **A step is refused as a whole** when it would leave a pin away from its joint or give an element no length. The next step catches up.
- The drag is one history step. The choice stays with the pins for the next drag; a delete takes out of it what is no longer there, and an undo or a new content clears it.

### 02_12. Several copies of the selection  {#SP_EDI_02_12}

Edit → "Duplicate Multiple…" (`DuplicateDialog`, `CircuitEditor.duplicateMultiple`), enabled with a selection.

- It asks for the number of copies and the step from one copy to the next, right and down, in cells of the grid. The step down starts with the height of the selection and one cell more.
- With "Count up the numbers in labels" the last number in the text of a label is greater by one in each copy and keeps its leading zeros: `D09` becomes `D10`, `D11`. A label without a number stays, so the copies are joined by it.
- The copies are made as by Duplicate ([§02_03](#SP_EDI_02_03)), are selected afterwards, and are one history step.
- Refused with a message, the dialog stays: no whole number, less than one copy, no step at all, more than 500 copies or 5000 new elements, a copy more than 100 000 cells away.

### 02_13. What a gesture lays onto each other is joined  {#SP_EDI_02_13}

Purpose: two pins are joined only when they are at one place; a pin in the middle of a wire has no contact. At the end of a mouse gesture `WireJoiner` splits the wire there, so the drawing is what it looks like.

- **When.** At the end of every gesture that placed or moved something: a new element (also one from the toolbar), an end, a joint, a selection, chosen pins. Only for what the gesture brought together: a pin that lay on a wire before, or moved together with it, stays as it was. A drag of a row, a column or of everything makes room in the drawing and joins nothing.
- **A pin put onto a wire** splits it, at any angle of the wire.
- **A wire laid over a pin** that stood still is split there when the pin is free or a dot is drawn at it; it passes the joint of exactly two pins without a contact, as it passes another wire.
- **A pin put onto a lead** of an element that stood still: the end of the element moves there and a wire takes the rest of the lead. Not when another pin of the element would not stay, and not on its body. A lead that ends at the side of an element (the base of a transistor, the gate of a MOSFET, the wiper of a potentiometer) joins nothing. What touched the lead before without a contact stays so beside the wire that takes its place.
- **A part between two points of the wire comes into the line:** the piece of the wire between the pins of an element with two pins is left out. So a resistor put onto a wire is in series with it, and a wire drawn over a resistor goes up to its pins. The same over the joint of two wires in one line, when nothing else is joined there; with a branch between the pins, or wires that lie there twice, they stay, and the part is shorted. A voltmeter breaks no line. The piece stays when neither the wire nor the element was part of the gesture, and when a wire would vanish altogether.
- No piece is laid beside another wire with the same ends; a wire that lay beside another one before goes on beside it.
- The first piece keeps the element, with its ID and options; the others are plain wires.
- It belongs to the step of the gesture in the history: one undo takes both back.
- Other ways to edit join nothing: paste, `applyEdits` of the agent (it reports `post_on_wire_body`), a load. "Split Wire" and Ctrl-click stay.

Decision (2026-12-26): the original program shorts a part put onto a wire, and leaves the piece out only for a new wire over a part. Here both give the series connection.

### 02_14. The inside of a subcircuit  {#SP_EDI_02_14}

Purpose: to see what goes on in one instance of a subcircuit. Its parts are shown in place of the circuit, in the same tab, with their voltages and currents, while the simulation goes on (`SubcircuitView`, one of a document).

- **Ways in.** "Look Inside" in the context menu of a subcircuit and in its edit dialog, both only when the definition has a sheet ([SP_ELB_02_08](./element-base.sp.md#SP_ELB_02_08)). With "Disable Editing" on, and inside, a double click does it. A subcircuit inside opens the same way; there is no limit to the depth.
- **Ways out.** The button of the bar above the canvas (`SubcircuitBar`) or Esc, one level at a time. The bar shows the names from the circuit to the shown subcircuit. The view of the circuit is as it was before.
- **What is shown.** The parts themselves, so a value under the cursor, a net with Shift ([§02_09](#SP_EDI_02_09)) and the info lines work. The solver knows no wires, labels and grounds of a subcircuit: `SheetWiring` finds their voltage from the pins of the parts on their net and their current by Kirchhoff's law. In a ring of wires one wire carries nothing. When several labels or grounds stand on wires that hang together, the first takes the current that leaves there.
- **Scopes.** The context menu of a shown element has "Look Inside" (of a subcircuit), "View in New Scope" and "Add to Existing Scope"; what is plotted: [SP_SCP_02_12](./scope-visualization.sp.md#SP_SCP_02_12). Docked scopes keep their menu and their settings button, without "Undock Scope". These are steps of the history. With "Disable Editing" on there is no menu, as in the circuit.
- **Read only** (`isEditingOff()`). A drag moves the view, the wheel zooms; keys that edit do nothing, commands of the menus that edit answer with a message. Centring and zoom act on what is shown. The switches inside are not operated.
- **Not in the history.** No undo step comes from looking itself; the steps of others keep the view of the circuit, not that of the inside.
- **What changes meanwhile.** The subcircuit is deleted, the circuit replaced, or an undo builds its elements anew: the view closes. The parts are others after a change of the model: the view shows the new ones. This is found before each frame.
- Each tab has its own. A picture for a file, a print and `render` of the agent show the circuit, not the inside.

Decision (2026-12-26): a view of the running parts in the same tab, as the original program has it. A tab of its own would need a copy of the state of every element class, or a document whose elements belong to another one. Left out: editing the source circuit from here (it is loaded by "Load Model Circuit").

### 02_15. Wires around the elements  {#SP_EDI_02_15}

Purpose: a wire finds its way by itself, and a moved element stays connected. A way is a chain of plain wires, so files, the simulator, the agent and older versions know nothing new.

- **The way** (`WireRouter`, `RoutePlanner`) is upright, on the lattice of half cells. It is the cheapest by length, turns (one is worth eight half cells), crossings and places better left free (beside a symbol, over a text or a scope). It never goes over a symbol, the case of a chip or a foreign pin, nor along another wire or lead, and does not turn on one: so it makes no contact on its way. Whole cells are tried first; half cells when the ends need them or nothing else gets through. The symbols are those of the layout check ([SP_AGA_03_05](./agent-api.sp.md#SP_AGA_03_05), `SymbolBody`); a chip is closed over its whole case (`getCase()`), another part with several pins over the box around them, but for its two ends.
- **No way** (a pin closed in, an end where two wires cross without a joint, an end off the lattice of half cells, or a region of more than 2^20 places: the box around the two ends, 15 cells wider to each side, four places in a cell): the editor lays one straight wire, at any angle; the agent's edit is refused with `no_route`.
- **The tool** "Add Routed Wire" (menu Draw, key `W`) shows the way during the drag (`RouteDraft`, never part of a circuit). The release puts the wires in, one history step; the ends join what they lie on ([§02_13](#SP_EDI_02_13)).
- **A moved element** (option "Keep Wires Connected When Moving", off at first, kept in the browser storage): during a drag of an element or a selection `WireFollower` lays the wires at its pins anew with every step.
  - The line of wires from a pin over joints of just two wires, up to the next joint, pin or free end, is laid anew; its wires are used again, the first keeps its ID and options.
  - A pin that lay on a joint of several, or on the pin of another part, leaves them there and gets a new wire to that place.
  - Between two moved pins the wires move along in their form; where the release leaves them on a pin, they join it like moved wires ([§02_13](#SP_EDI_02_13)). Wires laid anew join nothing on their way.
  - Back at the start of the gesture the wires lie as before, and a scope on a wire that was not needed in between is still there. The release removes what is not needed; a dragged end, a row, a column and chosen pins ([§02_11](#SP_EDI_02_11)) work as before.

Decision (2026-12-26): the original program has an element of its own for such a wire, which keeps its points and is laid anew whenever an end moves. Here it would be unknown to older versions, to the split of wires, to the agent and to the export; so a way becomes plain wires at once, and following is an option of the editor for all wires.

## 03. Validation Rules  {#SP_EDI_03}

- `mouseMode`/`tempMouseMode`/`mouseModeStr` must agree after any `setMouseMode(String)` call; drift possible via `setMouseMode(MouseMode)` which does not update `mouseModeStr` (see Backlog #5).
- `dragElm != null` implies `mouseMode == ADD_ELM` AND `dragging == true`.
- `noEditCheckItem.getState()` locks `tempMouseMode` to `SELECT` regardless of input; the inside of a subcircuit locks it to `DRAG_ALL` ([§02_14](#SP_EDI_02_14)).
- `transform[0] == transform[3]` (uniform scale; no skew/rotation).

## 04. State Transitions  {#SP_EDI_04}

### 04_01. Gesture lifecycle  {#SP_EDI_04_01}

| From | To | Trigger | Side effects |
|------|----|---------|--------------|
| idle | dragging(SELECT) | mouseDown on empty area | record mouseDownTime |
| dragging(SELECT) | dragging(DRAG_SELECTED) | elapsed ≥ 150 ms, hovering an element | none |
| idle | dragging(ADD_ELM) | mouseDown in ADD_ELM | constructElement; `pushUndoForGesture` (as for every press on the canvas that is not a switch, a scope setting or the splitter) |
| idle | dragging(DRAG_SPLITTER) | mouseDown over splitter | none |
| dragging(*) | idle | release of the pressed button anywhere, or a move with no button down ([§02_05](#SP_EDI_02_05)) | if dragElm → commit or creationFailed→delete; if changed → needAnalyze + setUnsavedChanges; `endGesture` keeps the history step only if the gesture changed something ([SP_UND_02_01](./commands-undo.sp.md#SP_UND_02_01)); reset tempMouseMode = mouseMode |

## 05. Verification Criteria  {#SP_EDI_05}

### 05_01. Functional Expectations  {#SP_EDI_05_01}

| Contract | Scenario | Input | Expected outcome |
|----------|----------|-------|------------------|
| setMouseMode | String → enum | "Resistor" | mouseMode=ADD_ELM, mouseModeStr="Resistor", cursor=cross |
| pushUndo | normal edit | valid circuit | undoStack grows; redoStack cleared |
| doPaste | circuit text | valid dump | new elements selected; layout offset applied |
| render | first frame after repaint() | canvas resized | DPR re-applied once; draws complete |
| render | an element throws in `draw` | paused or running | later frames come; the other elements, scopes and the info box are drawn; one dialog, one log entry (live scenario `draw_failures`) |
| click | SELECT mode, <150 ms hold | on element | hover only; no move |
| click+drag | SELECT mode, ≥150 ms hold | on element | promotes to DRAG_SELECTED |
| mirroring | every direction, flips one by one and through the menu, old files, linked switches | live scenario `mirrored_parts` | §02_06 |
| turning | one element of every type, whole circuits, four turns each way, both menus, Undo | live scenario `rotate_parts` | §02_06 |
| drag from the toolbar | elements with one, two and more posts, Shift, a palette, let go outside, Escape, a lost release | live scenario `toolbar_drag` | §02_10 |
| selection | Shift-click, pins of an area, stretching, eight examples, several copies | live scenario `selection_tools` | §02_05, §02_11, §02_12 |
| joins | ends, parts and new wires laid onto wires, leads and pins; what lay so before; six examples moved | live scenario `wire_joins` | §02_13 |
| ways | the tool, dragged parts, joints, five examples, a large circuit, the agent's edits | live scenario `routed_wires`, unit tests `WireRouterTest` | §02_15 |
| gestures | releases outside, other buttons, rows, columns, scopes | live scenario `mouse_gestures` | §02_05 |

### 05_02. Invariant Checks  {#SP_EDI_05_02}

| Invariant | Verification |
|-----------|--------------|
| Single canvas handler registration | `CircuitEditorEventHandler` registered exactly once on the shared Canvas. |
| No lost dragElm | after the end of a gesture, `dragElm == null`. |
| No undo without dump | `undoStack.last()` is never null. |

### 05_03. Edge Cases  {#SP_EDI_05_03}

| Case | Input | Expected |
|------|-------|----------|
| Zero-length create | mouseDown + immediate mouseUp in ADD_ELM | creationFailed → dragElm deleted. |
| Tab switch mid-drag | active-document change between mouseMove and mouseUp | events route to the new editor, which ignores the release; the gesture of the old one ends at the first move over it with no button down. |
| Export during background timer | timer fires while `printable` flipped | renders in wrong colour (known wart). |
| Non-ASCII shortcut | shortcut code > 127 | silently unreachable (`shortcuts[]` is 127-wide). |

## Changelog

| Date | Change |
|------|--------|
| 2026-04-19 | Initialized from existing codebase via onboard procedure. |
| 2026-12-24 | §02_02, §04_01: gesture pushes, modified mark of every edit path. |
| 2026-12-24 | §01_01 `DRAG_POST`: a joint is found by the drawn ends, once in a gesture. |
| 2026-12-24 | §02_04: failures while drawing, the stopped element last, the measured speed, info lines. |
| 2026-12-24 | §02_05 added: what a gesture takes and when it ends; §01_01, §01_02, §04_01, §05_03 follow. |
| 2026-12-24 | §02_06 added: mirroring. |
| 2026-12-24 | §02_07 added: wheel and zoom. |
| 2026-12-24 | §02_07: centring takes chips and labels into account. |
| 2026-12-25 | §02_06: turns by 90° in place of Flip XY; a transmission line can be mirrored; an action refuses by itself. |
| 2026-12-25 | §02_08 added: a change of the grid leaves the pins of placed elements. |
| 2026-12-25 | §02_09 added: Shift shows the net under the cursor. |
| 2026-12-25 | §02_10: elements are dragged from the toolbar (task_20261225_232416_toolbar-drag) |
| 2026-12-26 | §02_05: a click with Shift; §02_11, §02_12 added: pins, several copies (task_20261226_000019_selection-tools). |
| 2026-12-26 | §02_13 added: a gesture joins pins and wires (task_20261226_003506_wire-auto-split). |
| 2026-12-26 | §02_14 added: the inside of a subcircuit (task_20261226_092659_subcircuit-view). |
| 2026-12-26 | §02_14: a context menu inside, scopes on what is shown (task_20261226_110000_subcircuit-scopes) |
| 2026-12-26 | §02_15 added: wires around the elements (task_20261226_180000_routed-wires). |
