# Commands & Undo — Specification  {#SP_UND}

> **Code:** SP_UND
> **Status:** active
> **Created:** 2026-04-19
> **Updated:** 2026-12-24
>
> **Concept:** [C_UND](./commands-undo.concept.md)
> **Depends on specs:** SP_IOF, SP_DOC
> **Used by specs:** [SP_EDI](./canvas-editor.sp.md), [SP_MEN](./menus-actions.sp.md), [SP_CLP](./clipboard.sp.md), [SP_FBR](./browser-file-bridge.sp.md), [SP_EDF](./element-definitions.sp.md), [SP_DED](./definition-editor.sp.md)
> **Plan:** [commands-undo.plan.md](./commands-undo.plan.md)

## 01. Data Structures  {#SP_UND_01}

> Implements: [C_UND_02](./commands-undo.concept.md#C_UND_02)

### 01_01. UndoItem  {#SP_UND_01_01}

| Field | Type | Required | Constraints | Description |
|-------|------|----------|-------------|-------------|
| dump | String | yes | non-empty | Full circuit dump of the manager's own document from the default (text) exporter. |
| viewTransform | double[3] | yes | scale ≥ 0 | `{scale, tx, ty}` of the document's own view (renderer `transform[0/4/5]` while bound, `document.transform` otherwise); scale 0 = no view, not restored. Restored by some steps only (§02_05). |
| viewStep | bool | yes | default false | The step changed only the view (a pan, Center Circuit). A label: moves with comment and checkpointId to the entry of the other stack. |
| contentLifetime | int | yes | — | Number of the content lifetime of the circuit; `CircuitDocument.resetElementIds()` starts a new one (a load, a clear), a restore brings back the entry's. |
| elementIds | String[] | yes | — | IDs of the dumped elements in dump order (`getDumpedElementIds`), [SP_AGA_01_10](./agent-api.sp.md#SP_AGA_01_10). |
| openMarks | String[] | yes | — | Open marks of the snapshot ([SP_AGA_01_12](./agent-api.sp.md#SP_AGA_01_12)). |
| endpoints | int[][] | yes | aligned with `elementIds` | `{x1, y1, x2, y2}` per dumped element; re-applied where the text reload rewrote them. |
| time | double | yes | s | The time of the circuit when the entry was taken (§02_06). |
| unsavedStates | double[][] | yes | aligned with `elementIds` | `CircuitElm.getUnsavedState()` per dumped element, null for most (§02_06). |
| models | CircuitModels.Snapshot | yes | — | The models the circuit held as its own, with names and values; put back before the dump is loaded, compared by `sameContent` ([SP_SHM_02_06](./shared-models.sp.md#SP_SHM_02_06)). |
| comment | String | no | — | Checkpoint comment; null for user edits ([SP_AGA_01_10](./agent-api.sp.md#SP_AGA_01_10)). |
| checkpointId | String | no | `cp<n>`, never reused | Present on sealed agent entries. |
| auto | boolean | no | — | True when sealed automatically (`"agent edits (auto)"`). |

Invariants: the content fields (`dump` … `models`) are final after construction. The label fields (`comment`, `checkpointId`, `auto`) are set when an agent transaction is sealed; the entry an undo/redo pushes onto the other stack copies them from the popped entry. `sameContent(other)` = equal `dump`, `elementIds`, `openMarks` and `models`; `time` and `unsavedStates` do not count.

### 01_02. UndoManager state  {#SP_UND_01_02}

| Field | Type | Default | Description |
|-------|------|---------|-------------|
| undoStack | Vector<UndoItem> | empty | LIFO of pre-edit snapshots; at most `MAX_UNDO_DEPTH` = 150, oldest dropped first. |
| redoStack | Vector<UndoItem> | empty | LIFO of post-edit snapshots after an undo; same cap. |
| transactionOpen, pendingEdits, lastAgentMutationAt, checkpointCounter, idleTimer | — | closed, 0 | The document's agent transaction ([SP_AGA_01_10](./agent-api.sp.md#SP_AGA_01_10)); its entry is always `undoStack.last()`. |
| tentative | UndoItem | null | Pre-gesture state of a mouse press, held back until the gesture is known to have changed something. |
| gestureChanged | boolean | false | The gesture changed something since `tentative` was captured (`noteGestureChange`). Set by the editor: the text of a running circuit changes without an edit (capacitor voltages, scope scales), so comparing texts does not tell. |
| gesturePushed | boolean | false | An entry of the current gesture was pushed. |
| gestureInterrupted | boolean | false | An undo, a redo or another push came while the button is held; `resumeGesture` starts a new `tentative`. |
| gestureActive | boolean | false | True from the mouse press (`pushUndoForGesture`) to its mouse-up (`endGesture`). |

## 02. Contracts  {#SP_UND_02}

### 02_01. pushUndo  {#SP_UND_02_01}

Purpose: Record current state before a mutation.

    FUNCTION pushUndo():
        IF document.isAgentOrigin(): RETURN    -- editor path reused inside an agent mutation
        document.cancelAgentRun()              -- SP_AGA_04_02
        resolveTentativePush()
        item = new UndoItem()                  -- captured from the manager's own document
        sealTransaction()
        IF undoStack not empty AND undoStack.last().checkpointId != null AND undoStack.last().sameContent(item):
            undoStack.pop()                    -- sealed agent entry without net change
        redoStack.clear()
        IF undoStack not empty AND item.sameContent(undoStack.last()):
            §02_05: RETURN, or undoStack.pop(), or go on   -- dedup
        undoStack.push(item); trimToMaxDepth(undoStack)

    FUNCTION pushUndoForGesture():             -- CircuitEditor.onMouseDown
        IF agent origin: RETURN
        cancelAgentRun(); armGesture()

    FUNCTION armGesture():                     -- also a press on a switch, which cancels no agent run
        resolveTentativePush(); gestureActive = true; gesturePushed = gestureInterrupted = false
        tentative = new UndoItem()

    FUNCTION resumeGesture():                  -- CircuitEditor, first thing in a drag step and in onMouseUp
        IF gestureActive AND gestureInterrupted: tentative = new UndoItem(); gestureChanged = gestureInterrupted = false

    FUNCTION noteGestureChange(viewOnly):      -- CircuitEditor: a drag moved something, an element was placed, a wire split
        IF NOT viewOnly: cancelAgentRun()
        IF NOT viewOnly OR NOT transactionOpen: gestureChanged = true    -- a pan never seals a transaction

    FUNCTION endGesture():                     -- CircuitEditor.onMouseUp
        resolveTentativePush(); gestureActive = false

    FUNCTION resolveTentativePush():
        t = tentative; changed = gestureChanged; tentative = null; gestureChanged = false
        IF t == null OR NOT changed: RETURN    -- no history step, redo kept, transaction stays open
        push t as above (seal, no-net drop, clear redo, dedup, push, trim); gesturePushed = true

`pushUndo`, `doUndo` and `doRedo` set `gestureInterrupted` while `gestureActive`, so what the gesture changes afterwards is a step of its own.

`splitGesture(op)` runs an agent operation of the document: while `gestureActive` it resolves the tentative push before `op` and afterwards (also when `op` throws) re-arms `tentative` with the post-operation state, unless no transaction is open, the state is unchanged and the gesture's own entry is on top.

### 02_02. doUndo / doRedo  {#SP_UND_02_02}

    FUNCTION doUndo():                         -- doRedo symmetric with redo(1)
        document.cancelAgentRun(); resolveTentativePush(); sealTransaction()
        IF undoStack.size < 1: RETURN false    -- the editor then leaves the modified mark alone
        undo(1); RETURN true

    FUNCTION undo(steps) / redo(steps):        -- move(from, to, steps)
        current = new UndoItem(); save copies of both stacks
        leaving = current
        REPEAT steps: target = from.pop(); to.push(copy of leaving's content with target's labels); leaving = target
        IF redo: trimToMaxDepth(to)
        TRY: RETURN loadUndoItem(target, view, target.contentLifetime == current.contentLifetime)       -- ids_regenerated warning or null
        CATCH e: restore both stacks; loadUndoItem(current, current.viewTransform, false) (a failure is logged, attached as suppressed); RETHROW e

    FUNCTION loadUndoItem(item, view, keepDisplay):   -- view: §02_05, keepDisplay: §02_08; always the manager's own document
        document.beginElementIdRestore(item.elementIds)
        document.simulator.t = item.time     -- §02_06
        TRY: circuitLoader.readCircuit(item.dump, RC_NO_CENTER)
        FINALLY: document.endElementIdRestore()
        document.setOpenMarks(item.openMarks)
        re-apply item.endpoints that differ and item.unsavedStates (only when count and IDs match one to one)
        document.contentLifetime = item.contentLifetime
        IF keepDisplay: put back the display settings from before the load
        IF view != null AND view.scale != 0:
            t = renderer.transform IF document is bound ELSE document.transform
            t[0] = t[3] = scale; t[4] = tx; t[5] = ty
        RETURN document.takeIdRestoreWarning()

During the restore the import keeps the ID counters and gives element i `elementIds[i]`; a count mismatch regenerates the IDs in order with an `ids_regenerated` warning ([SP_AGA_03_02](./agent-api.sp.md#SP_AGA_03_02)). `captureState()` returns an unpushed `UndoItem`; `restoreState(item)` is `loadUndoItem(item, item.viewTransform, false)` without touching the stacks ([SP_AGA_03_04](./agent-api.sp.md#SP_AGA_03_04)). The menu shows `Undo: <comment>` / `Redo: <comment>` when `getUndoComment()` / `getRedoComment()` is non-null.

### 02_03. Recovery slot (removed)  {#SP_UND_02_03}

Removed 2026-10-01 (PL_AUDIT_20260930_173830 BL-C01): no `recovery` field, no `writeRecoveryToStorage` / `readRecovery` / `doRecover`, no "Recover Auto-Save" menu item. At startup `CirSim` calls `OptionsManager.removeOptionFromStorage("circuitRecovery")` once to free the dump older builds left behind. The ID stays reserved.

### 02_04. clearStacks / resetAndSeedFromCurrentCircuit  {#SP_UND_02_04}

    FUNCTION clearStacks(): undoStack.clear(); redoStack.clear()
    FUNCTION resetAndSeedFromCurrentCircuit(): sealTransaction(); tentative = null; clearStacks; pushUndo()

### 02_05. The view in the history  {#SP_UND_02_05}

Purpose: undo reverts the circuit, not the place the user looks at.

- The view of `move(from, to, steps)`: when the target has another `contentLifetime` than the document, `target.viewTransform` (the undo or redo of a load: another circuit, with a view of its own). Otherwise the `viewTransform` of the last popped entry with `viewStep`. Otherwise the present view stays.
- `pushViewUndo()` (Center Circuit) and a gesture that only panned push an entry with `viewStep`. The wheel and the zoom commands are no steps.
- `pushViewUndo()` is also the push of a paste into an empty circuit, which centres it. Right after a pan of the empty circuit both are one step.
- An entry equal to the newest one takes its place: that one led to no change, and the later one has the present view. Exceptions: the newest has a comment (nothing is added); both are view steps (the first stays: undo leads back to the view before the first pan); the newest is a view step and the new one is not (added, the pan stays a step of its own: many commands push before they know whether they change anything). The same holds for the first agent mutation.
- Undo of a pan also takes back a zoom made after it.
- The rules hold for the agent's `undo`, `redo` and `restoreCheckpoint`. `restoreState` and the rollback of a failed load put back the whole state, the view included.

Decision (2026-12-24): before, every undo restored the view saved with its entry, so Ctrl+Z after a zoom changed the zoom (sharpie7/circuitjs1#1053). Not restoring any view (upstream `b19860b3`, where a pan is no step) would leave the entries of a pan and of Center Circuit without an effect.

### 02_06. The time in the history  {#SP_UND_02_06}

Purpose: an undo or a redo goes on from the moment of its entry. The dump has the voltages and currents of that moment; without its time every source with a waveform would jump to its phase at zero.

- `loadUndoItem` sets the time of the circuit before the load, and the load leaves it. Every other load starts at zero.
- `getUnsavedState()` / `setUnsavedState(values)` of an element carry what goes with that time and has no place in its text line:

  | Element | Values |
  |---|---|
  | VoltageElm and rails | noise value of the next step; time origin of the waveform (moved by a change of the frequency, [SP_WFM_03_04](./waveforms.sp.md#SP_WFM_03_04)) |
  | AMElm | time origins of the carrier and of the signal |
  | FMElm | time origin of the signal, time of the last step, phase of the carrier |
  | AntennaElm | phase of the FM station |
  | AudioInputElm, DataInputElm | position in the file |
  | ExtVoltageElm | the voltage a script has set |
  | CompositeElm | the lists of its parts, each after its length |

- The speed shown beside the time is measured anew.
- A sound recording (`AudioOutputElm`) and the curves of the scopes start anew.
- `restoreState` (the rollback of an agent mutation) follows the same rules.

Decision (2026-12-25): a file and the clipboard do not get the time. A file opens as a circuit at zero, as in the original program; its sources start at their phase at zero, and a circuit saved in the middle of a period settles again. The step of an undo is different: the person sees the same circuit go on.

### 02_07. Steps beside a gesture  {#SP_UND_02_07}

Purpose: every edit is a history step and sets the modified mark; an action that changes nothing does neither.

    FUNCTION edit(step, action):               -- CircuitEditor.edit adds the modified mark when it returns true
        IF agent origin OR inside another edit(): action(); RETURN false
        cancelAgentRun(); resolveTentativePush()
        before = new UndoItem(); action()      -- also when action throws, then the rest:
        changed = NOT before.sameContent(new UndoItem())
        IF changed AND NOT isNewest(step): push before as in §02_01; step.entry = undoStack.last()
        RETURN changed

- The two states are taken right before and right after the action. A running simulation changes the text of the circuit as well, but not in between.
- `isNewest(step)`: its entry is on top of the undo stack, there is nothing to redo and no agent transaction is open. Later actions of the same `EditStep` then belong to it.

| Edit | One step is |
|------|-------------|
| Properties, Sliders, Other Options, Scope Properties, Edit Subcircuit Pin Layout | everything done in the dialog until it closes. Cancel, or OK without a change: none |
| Bar of a slider, bar of the time step (`BarStep`) | a drag; clicks and wheel notches less than a second apart |
| Values offered by the wheel over a resistor, capacitor or inductor | what is chosen until the list closes; a right click takes it back, and the step goes |
| Stack All, Unstack All, Combine All, Separate All | the command |
| File of an audio or data input | the choice of the file (it is read later: `CircuitEditor.pushLateEdit`) |

No step and no modified mark:

- A click on a switch: it operates the circuit, as the running simulation does. The next Undo of an edit takes it back too. It does set the modified mark, since a save writes it.
- The view: zoom, the time per division of a scope by the wheel, the display items of the Options menu, the bars of simulation speed, current speed and power brightness. Looking at a circuit must not ask to save it.

Decision (2026-12-25): the dialogs pushed the state when they opened, so a cancelled one left an empty step; sliders, the time step and Scope Properties pushed nothing, so Undo took their change back together with the edit before.

### 02_08. Display settings in the history  {#SP_UND_02_08}

Purpose: undo reverts the circuit, not the way the user looks at it. The options line of a dump has the display settings, so an entry carries them too.

- The display settings: the items Show Current, Show Voltage, Show Power and Show Values of the Options menu, the bars of simulation speed, current speed and power brightness.
- `move` leaves the present ones when the target has the content lifetime of the document. The undo or redo of a load brings those of the other circuit, as its view (§02_05). `restoreState` and the rollback of a failed load put back those of the entry.
- `sameContent` does not count them within one content lifetime: a switch of the dots between two commands makes no step that changes nothing.
- The time step and the voltage range are not among them: they are changed as steps of their own (§02_07, the agent's `configure`), and an undo takes them back.
- Small Grid is not among them: some elements follow the grid of the circuit ([SP_EDI_02_08](./canvas-editor.sp.md#SP_EDI_02_08)), so an entry goes back with the grid of its elements.

Decision (2026-12-25): before, an undo after switching the current dots off switched them on again.

## 03. Validation Rules  {#SP_UND_03}

- `pushUndo` never pushes on an empty circuit during boot before `resetAndSeedFromCurrentCircuit`.
- `loadUndoItem` runs only when not inside a modal dialog (editor gating).

## 04. State Transitions  {#SP_UND_04}

| From | To | Trigger | Side effects |
|------|----|---------|--------------|
| (u_n, r_m) | (u_n+1, r_0) | pushUndo (new dump) | redo cleared |
| (u_n+1, r_m) | (u_n, r_m+1) | doUndo | loadUndoItem top of undo |
| (u_n, r_m+1) | (u_n+1, r_m) | doRedo | loadUndoItem top of redo |
| (u_n, r_m) | (0, 0) | clearStacks | stacks emptied |
| (u_n, r_m) | (u_n+1 or u_n, r_0) | first agent mutation (`noteAgentMutation`) | transaction opens; pre-mutation entry pushed unless the newest entry equals it and has no comment; redo cleared |
| (u_n, r_m), open | (u_n, r_m), open | further agent mutation | `pendingEdits += 1` |
| open | closed | seal (user push, user undo/redo, save, user content replacement, idle 300 s, `checkpoint`) | newest entry gets comment, `cp<n>`, `auto` |
| open | closed, (u_n−1, r_m) | `checkpoint` with no net change (`dropTransactionEntry`) | transaction entry removed |
| sealed agent entry on top | (u_n, r_0) | user push whose state equals that entry | entry dropped, user entry pushed |
| press | tentative held | `pushUndoForGesture` | resolved at `endGesture`: pushed (redo cleared, open transaction sealed) if the gesture changed something, else dropped |

The agent-transaction state machine is defined in [SP_AGA_04_01](./agent-api.sp.md#SP_AGA_04_01); the rows above are its effect on the stacks. Closing the document discards an open transaction (`discardTransaction`).

## 05. Verification Criteria  {#SP_UND_05}

### 05_01. Functional  {#SP_UND_05_01}

| Contract | Scenario | Input | Expected |
|----------|----------|-------|----------|
| pushUndo | repeated no-op | identical dump, IDs and open marks | single stack entry (dedup) |
| doUndo/doRedo | round-trip | edit then undo then redo | dump identical to post-edit |

### 05_02. Invariants  {#SP_UND_05_02}

| Invariant | Verification |
|-----------|--------------|
| redo always empty after pushUndo | inspect redoStack after edit |
| consecutive entries with the same content (`sameContent`) collapse, except an edit after a view step (§02_05) | inspect undoStack size |

### 05_03. Edge Cases  {#SP_UND_05_03}

| Case | Input | Expected |
|------|-------|----------|
| Gesture that places or moves an element | mouseDown … mouseUp, circuit running | one entry (the state before the press); one Undo reverts it |
| Press that changes nothing | select click, rubber band | no entry; redo kept; an open transaction stays open |
| Pan | drag of the view | one entry with `viewStep` (several pans in a row share the first one); none while a transaction is open |
| Undo after a zoom | edit, wheel, Ctrl+Z | the edit is reverted, the zoom stays |
| Switch click | toggle, or press and release of a momentary switch | no entry; a drag that starts on the switch is one entry |
| Key while the button is held | Ctrl+Z or Delete while drawing an element | the element placed at mouse-up has its own entry |
| doUndo / doRedo with an empty stack | Ctrl+Z | nothing changes, the modified mark included |
| Dialog cancelled or closed without a change | circuit running | no entry, redo kept, not modified |
| Checkbox in a dialog, then Cancel | the row acted at once | one entry, modified |
| Undo of a non-visible document | agent undo via `DocumentScope` | restores the manager's own document, never the visible tab |
| Undo while a source with a waveform runs | edit, run, Ctrl+Z | time and voltages of the entry; the circuit goes on as it would have without the edit |
| Transformer endpoints | undo after editing an axis-aligned transformer | endpoints the text reload rewrote are re-applied |
| ID count mismatch | restored element count ≠ `elementIds.length` | IDs regenerated in order; `ids_regenerated` warning |
| Load throws | `debugFailNextUndoLoad` | both stacks and document state restored; exception rethrown |
| Very large circuit | large elmList | snapshot still completes; latency O(dump size) |

## Changelog

| Date | Change |
|------|--------|
| 2026-12-24 | UndoItem field `models`: the circuit's own models are restored with the snapshot (SP_SHM_02_06) |
| 2026-04-19 | Initialized from existing codebase via onboard procedure. |
| 2026-10-01 | SP_UND_02_03 recovery slot removed (BL-C01). |
| 2026-10-02 | PL_AGA Phase 10 propagate: UndoItem fields (viewTransform, elementIds, openMarks, endpoints, labels) and invariants; manager state (transaction, tentative, gestureActive, 150 cap); pushUndo / gesture / doUndo / undo(n) / loadUndoItem pseudo-code; seed seals first; agent-transaction transitions (ref SP_AGA_04_01); edge cases (conditional two entries, own document, transformer endpoints, ids_regenerated, load rollback). |
| 2026-12-24 | §01_02, §02_01, §04, §05_03: a gesture gives one entry, and only when it changed something (`noteGestureChange`); the push at mouse-up removed; `doUndo`/`doRedo` report whether they did anything. |
| 2026-12-24 | §02_05 added: which steps restore the view; §01 `viewStep`, `contentLifetime`; §02_02, §05_03 follow. |
| 2026-12-25 | §02_07 added: dialogs, sliders, the time step and scope properties are steps when they change something; §05_03 follows. |
| 2026-12-25 | §02_06 added: an entry keeps the time of the circuit and the phases of its sources; §01_01, §02_02, §05_03 follow. |
