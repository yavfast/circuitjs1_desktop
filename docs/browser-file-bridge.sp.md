# Browser File Bridge — Specification  {#SP_FBR}

> **Code:** SP_FBR
> **Status:** active
> **Created:** 2026-04-19
> **Updated:** 2026-12-30
>
> **Concept:** [C_FBR](./browser-file-bridge.concept.md)
> **Depends on specs:** [SP_IOF](./io-framework.sp.md), [SP_PLT](./platform-bridge.sp.md), [SP_DOC](./document-model.sp.md), [SP_IEU](./import-export-ui.sp.md)
> **Used by specs:** [SP_MEN](./menus-actions.sp.md), [SP_EDI](./canvas-editor.sp.md), [SP_DSH](./desktop-shell.sp.md)
> **Plan:** [browser-file-bridge.plan.md](./browser-file-bridge.plan.md)

## 01. Data Structures  {#SP_FBR_01}

### 01_01. LoadFile  {#SP_FBR_01_01}

| Field | Type | Description |
|-------|------|-------------|
| sLoadFile | static LoadFile | JSNI-accessible singleton (last-constructed wins). |
| sim | final BaseCirSim | parent simulator. |
| DOM id | "LoadFileElement" | offscreen; located by JSNI and Electron bridge. |

Constants: size cap 2000000 bytes for a circuit file (XML of newer Falstad versions is long), 128000 for a memory file (hard-coded).

### 01_02. SRAMLoadFile  {#SP_FBR_01_02}

| Field | Type | Description |
|-------|------|-------------|
| cirSim | final BaseCirSim | needed for `dialogManager.resetEditDialog()`. |
| DOM id | "EditDialogLoadFileElement" | inherited from `EditDialogLoadFile`. |

Size cap: 128000 bytes.

Produced payload grammar: `"0: <b0> <b1> … <bN-1>"` — single line, decimal values: one byte each, or two (the high one first) for more than 8 data bits, space-delimited.

## 02. Contracts  {#SP_FBR_02}

### 02_01. LoadFile.doLoad (JSNI)  {#SP_FBR_02_01}

    FUNCTION LoadFile.doLoad():
        f = this.files[0]
        IF f.size >= 2000000: alert("File too large!"); RETURN
        reader = new FileReader()
        reader.onload = function(e) { @doLoadCallback(e.target.result, f.name) }
        reader.readAsText(f)

### 02_02. LoadFile.doLoad (Java instance)  {#SP_FBR_02_02}

    FUNCTION doLoad(s, t):
        doc = documentManager.documentForNewCircuit()   -- the active blank one, else a new tab (SP_DOC_02_09)
        doc.circuitLoader.readCircuit(s)
        doc.undoManager.resetAndSeedFromCurrentCircuit()
        sim.enableUndoRedo()
        renderer.getCanvas().setFocus(true)
        sim.createNewLoadFile()                     -- DOM rebuild for ChangeEvent quirk
        setCircuitTitle(t); setLastFileName(t); setUnsavedChanges(false)

### 02_03. SRAMLoadFile.handle (JSNI)  {#SP_FBR_02_03}

    FUNCTION SRAMLoadFile.handle():
        f = this.files[0]
        IF f.size >= 128000:
            @EditDialogLoadFile.doErrorCallback("Cannot load: That file is too large!")
            RETURN
        reader = new FileReader()
        reader.onload = function(e) {
            arr = new Uint8Array(e.target.result)
            str = "0:"
            FOR i in 0..arr.length-1: str += " " + arr[i]
            @handleLoad(str)
        }
        reader.readAsArrayBuffer(f)

### 02_04. SRAMLoadFile.handleLoad  {#SP_FBR_02_04}

    FUNCTION handleLoad(data):
        SRAMElm.contentsOverride = data
        cirSim.dialogManager.resetEditDialog()
        SRAMElm.contentsOverride = null

### 02_05. Save and Save As  {#SP_FBR_02_05}

> **Criticality:** critical

Purpose: write the active document to disk (`ActionManager.doSave`, `doSaveAs`; File menu, toolbar, Ctrl+S).

    FUNCTION doSave():
        IF no desktop shell: download the text dump; mark saved; RETURN       // a browser; the shell seam answers at once whether a shell is available (SP_DSH_02_01)
        IF doc.filePath is null, not absolute, or a browser "fakepath": doSaveAs(); RETURN
        IF the file exists and its text differs from doc.fileStamp: confirm; declined → RETURN, nothing changes
        saveTo(doc, doc.filePath)

    FUNCTION doSaveAs():
        IF no desktop shell: download the text dump; mark saved; RETURN
        ask for a path with the shell operation files.chooseSave, suggesting the last file name
        ON path chosen: IF doc is still open: saveTo(doc, path)       // doc: the one Save As was called on
        ON cancel: nothing changes

    FUNCTION saveTo(doc, path):
        seal an open agent transaction
        content ← the document in JSON when path ends in ".json" (any case), else in the text format
        changes ← the document's count of changes
        write content with the shell operation files.write (whole file or nothing); the answer comes later
        IF written and doc is still open: file path, name, last file name ← path; Save item enabled;
                                          modified ← false unless the count of changes differs from changes
        ELSE: alert "The file was not saved:" + the system reason; the document stays modified

Rules:
- The format follows the extension, as the agent's `saveFile` does ([SP_AGA_02_14](./agent-api.sp.md#SP_AGA_02_14)).
- Save does not ask before overwriting the document's own file; Save As relies on the native dialog's question.
- A missing file at `filePath` is created again; a missing directory is a failure.
- `fileStamp` (length and hash of the file's text) is set on open and save and kept in the session. A missing stamp, a file over 10 MB or one that cannot be read counts as different.
- **The desktop side of a file operation** is the desktop shell: reading, comparing, writing and both native dialogs are the operations `files.stat`, `files.read`, `files.write`, `files.chooseOpen` and `files.chooseSave` of the shell seam ([SP_DSH_02_02](./desktop-shell.sp.md#SP_DSH_02_02)); the page holds no file access of its own.
- In a window of the desktop shell `LoadFile.open` asks the shell for a path and reads the file through it ([SP_DSH_02_02](./desktop-shell.sp.md#SP_DSH_02_02), "Open File of the page") — `LoadFile.openPath`, which also opens a file given to a start ([SP_PLT_02_08](./platform-bridge.sp.md#SP_PLT_02_08)); in a browser the file input (`LoadFile.click`) serves, and the document gets no path.
- `LoadFile.doLoad` links the document only when it holds all of the file: nothing was left out (an element, a wire, a scope, a setting, a model name), the text is UTF-8, and it is a circuit or blank. Otherwise it shows a message and leaves `filePath` null. An agent's `openFile` that left something out keeps the link without a stamp, so the user's Save asks. The path is taken before the asynchronous read.
- Import from Text, Re-Import in the export dialogs and the scripted import and clear end the link. After Re-Import the document is modified.
- The session keeps the modified state of every document. A restored linked document is also modified when its file differs from the stamp.
- **A Save that waits.** The file operations of a Save answer later ([SP_DSH_02_02](./desktop-shell.sp.md#SP_DSH_02_02)). While a Save of a document waits for them, another Save of that document is not started; the wait covers the file operations, not the dialog that asks for a path. When the document was closed meanwhile, the write that was asked still completes and its answer is dropped. A change made to the document while its Save waits is not in the file, so the document stays modified after the answer; every setting of the modified state counts as a change, a switch back to the document's tab included. When the document was linked to another file while its own was compared, the Save ends and writes nothing. A path chosen in Save As while a Save of the document still waits is not written, and the user is told. The wait binds the user's Save: an agent's `saveFile` neither sets nor obeys it.

## 03. Validation Rules  {#SP_FBR_03}

- A circuit file of 2000000 bytes or more and a memory file of 128000 or more are rejected.
- `LoadFile.doLoadCallback` is re-entered on the UI thread; must not block.
- `SRAMElm.contentsOverride` is non-null only during the window between `handleLoad` and dialog rebuild.
- `isSupported()` gates menu item visibility.

## 04. State Transitions  {#SP_FBR_04}

| From | To | Trigger | Side effect |
|------|----|---------|-------------|
| no picker | picker open | `LoadFile.click()` / SRAM "Load Contents" button | DOM click() |
| picker open | reading | user selects file | ChangeEvent fired |
| reading | loaded | FileReader onload | JSNI callback |
| loaded (LoadFile) | idle | doLoad returns | `createNewLoadFile()` rebuilds `<input>` |
| loaded (SRAM) | idle | handleLoad returns | dialog rebuild |

## 05. Verification Criteria  {#SP_FBR_05}

### 05_01. Functional  {#SP_FBR_05_01}

| Contract | Scenario | Input | Expected |
|----------|----------|-------|----------|
| LoadFile.doLoad | normal text | < 128 KB circuit | tab updated; undo reseeded; title set |
| LoadFile.doLoad | oversized | >= 128 KB | alert; no load |
| LoadFile.doLoad | empty active doc | — | reused (no new tab) |
| doSave | opened by the file picker, then edited | — | that file holds the edited circuit; not modified; no download |
| doSave | opened `.json` | — | the file is still a JSON circuit |
| doSave | the directory is read-only | — | alert with the reason; file unchanged; still modified |
| doSave | the file was changed by another program | — | question; declined: file unchanged, still modified; accepted: written |
| doSave | never saved | — | behaves as Save As |
| LoadFile.doLoad | not a circuit, or partly unreadable | — | message; not linked; Save asks for a path; file unchanged |
| restoreSession | edited, not saved, restarted | — | still linked and modified |
| doSaveAs | path chosen | — | file written; title shows its name; the next Save writes to it without a dialog |
| doSaveAs | dialog left without a choice | — | still modified; no file |
| doSave | browser build | — | download, as before |
| SRAMLoadFile.handle | 256-byte ROM | — | `"0: 0 0 … 255"`; edit dialog reopens populated |

### 05_02. Invariants  {#SP_FBR_05_02}

| Invariant | Verification |
|-----------|--------------|
| sLoadFile points at latest `LoadFile` | inspect after multiple `new LoadFile` |
| contentsOverride null after handleLoad | inspect post-handle |

### 05_03. Edge Cases  {#SP_FBR_05_03}

| Case | Input | Expected |
|------|-------|----------|
| same file re-selected | second pick of identical file | ChangeEvent fires (thanks to DOM rebuild) |
| Electron host | electronOpenFile | bypasses FileReader; calls doLoadCallback directly |
| no File API | ancient browser | isSupported()=false; menu item hidden |

## Changelog

| Date | Change |
|------|--------|
| 2026-04-19 | Initialized from existing codebase via onboard procedure. |
| 2026-12-23 | §02_05 Save and Save As write to the file; §05_01 rows. |
| 2026-12-24 | §02_05: the session keeps the modified state of a document without a file too. |
| 2026-12-24 | Size cap of a circuit file 2 MB; a file in a read-only format (Falstad XML) is opened without its path ([SP_IOF_02_07](./io-framework.sp.md#SP_IOF_02_07)). |
| 2026-12-28 | Links that open a circuit: §02_02 uses `documentForNewCircuit`. |
| 2026-12-29 | §02_05: Save writes through the shell seam of [SP_DSH](./desktop-shell.sp.md) and waits for its answer; the rules of a Save that waits — PL_DSH Phase 2 |
| 2026-12-29 | Open File under a shell that has the file dialog: `LoadFile.open` and `LoadFile.openPath` — PL_DSH Phase 6 |
| 2026-12-30 | PL_DSH Phase 12, the removal of NW.js: §02_05 — the desktop side of every file operation is the desktop shell ([SP_DSH_02_02](./desktop-shell.sp.md#SP_DSH_02_02)); the file input serves a browser only. |
