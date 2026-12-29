# Import/Export UI — Specification  {#SP_IEU}

> **Code:** SP_IEU
> **Status:** active
> **Created:** 2026-04-19
> **Updated:** 2026-12-28
>
> **Concept:** [C_IEU](./import-export-ui.concept.md)
> **Depends on specs:** [SP_EIC](./edit-info-contract.sp.md), [SP_IOF](./io-framework.sp.md), [SP_UTL](./util-locale-log.sp.md)
> **Used by specs:** — (will be filled by higher layers)
> **Plan:** [import-export-ui.plan.md](./import-export-ui.plan.md)
>
> Backing analyses: `.dev_flow/onboard/analysis/domain-core__dialog-export.md` + `domain-core__dialog-import.md`.
>
> Defines the 7 import/export dialog classes (+ 1 root JSNI helper), their payload sinks/sources, JSNI bridges, and the undo/title/filename protocol every importer must follow.

## 01. Data Structures  {#SP_IEU_01}

> Implements: [C_IEU_02](./import-export-ui.concept.md#C_IEU_02)

### 01_01. Export-dialog catalog  {#SP_IEU_01_01}

| Dialog | Format / payload | Presentation sink | Exporter (upstream) | JSNI bridges | File:lines |
|--------|------------------|-------------------|---------------------|--------------|------------|
| `ExportAsTextDialog` | Legacy Falstad text | TextArea 400×300 + OK + Copy + Re-Import | `TextCircuitExporter` via `ActionManager.dumpCircuit()` | `copyToClipboard()` | `ExportAsTextDialog.java:38-89` |
| `ExportAsJsonDialog` | JSON | TextArea 500×400 + OK + Copy + Re-Import | `JsonCircuitExporter` via `ActionManager.dumpCircuit("json")` | `copyToClipboard()` | `ExportAsJsonDialog.java:42-94` |
| `ExportAsUrlDialog` | `circuitjs1://open?ctz=<LZ>` or `<own page>?ctz=<LZ>` | TextArea 400×300 + OK + Copy | `ActionManager.dumpCircuit()` + `LZString.compressToEncodedURIComponent` | `copyToClipboard()`, `compress(String)` | `ExportAsUrlDialog.java:91-150` |
| `ExportAsImageDialog` | PNG (`CAC_IMAGE`) or SVG (`CAC_SVG`) | Anchor Download="circuit-yyyyMMdd-HHmm.{png,svg}" | `CircuitRenderer.getCircuitAsCanvas(type)` (PNG) / `getCircuitAsSVG()` (SVG) | `b64encode(String)` (Unicode-safe btoa) | `ExportAsImageDialog.java:44-75` |
| `ExportAsSpiceDialog` | SPICE netlist ([SP_IOF_02_09](./io-framework.sp.md#SP_IOF_02_09)) | what is left out and simplified (12 names each, then `...`) + read-only TextArea 500×400 + Save File + Copy to Clipboard + Close | `ActionManager.getSpiceNetlist(document)` | `copySelection()` | `ExportAsSpiceDialog.java` |

The data and the picture of one scope are saved from its own menu, without a dialog: [SP_SCP_02_10](./scope-visualization.sp.md#SP_SCP_02_10).

### 01_02. Import-dialog catalog  {#SP_IEU_01_02}

| Dialog | Acquisition channel | Data sink | JSNI bridges | File:lines |
|--------|---------------------|-----------|--------------|------------|
| `ImportFromTextDialog` | TextArea paste + `Load Subcircuits Only` checkbox | `ActionManager.importCircuitFromText(s, subOnly)` → `circuitLoader.readCircuit(s, flags)` | — (pure GWT) | `ImportFromTextDialog.java:33-78` |
| `ImportFromDropboxDialog` | Dropbox Chooser SDK OR pasted-link rewritten to `dl.dropboxusercontent.com` | `circuitLoader.readCircuit(s)` via static `doLoadCallback` | `doDropboxImport(String)` (sync XHR) | `ImportFromDropboxDialog.java:16-121` |
| `ImportFromDropbox` (root) | `$wnd.Dropbox.choose` chooser | `readCircuit` via static `doLoadCallback` | `doDropboxImport()` (Dropbox SDK call), `isSupported()` (Firefox/Dropbox UA check) | `ImportFromDropbox.java:15-81` |

### 01_03. JSNI bridges (full list)  {#SP_IEU_01_03}

| JSNI native | File:line | Implementation |
|-------------|-----------|----------------|
| `b64encode(a)` | `ExportAsImageDialog.java:39-42` | `window.btoa(unescape(encodeURIComponent(a)))` — Unicode-safe |
| `copyToClipboard()` ×3 | Json/Text/Url | `$doc.execCommand('copy')` (deprecated) |
| `compress(dump)` | `ExportAsUrlDialog.java:87-89` | `$wnd.LZString.compressToEncodedURIComponent(dump)` |
| `doDropboxImport(link)` | `ImportFromDropboxDialog.java:41-56` | synchronous `XMLHttpRequest`; on load → `doLoadCallback(text)` |
| `doDropboxImport()` (root) | `ImportFromDropbox.java:36-81` | `$wnd.Dropbox.choose({linkType:'direct', multiselect:false, success:...})` |
| `isSupported()` | `ImportFromDropbox.java:15-28` | !Firefox UA + `$wnd.Dropbox.isBrowserSupported()` |

### 01_04. Protocol constants  {#SP_IEU_01_04}

- `ActionManager.importCircuitFromText` flag bits (`CircuitConst`): `RC_RETAIN = 1`, `RC_SUBCIRCUITS = 4`. Combined = 5 (merge subcircuits only into live document; a definition that cannot be built is left out, [SP_ELB_02_06](./element-base.sp.md#SP_ELB_02_06)).
- Image filename prefix: `"circuit-"`; timestamp `yyyyMMdd-HHmm`.
- Local-file prefix: `"circuitjs-"`; timestamp `yyyyMMdd-HHmmss`.
- Link: `circuitjs1://open?ctz=<compressed>` in the desktop application ([SP_PLT_02_08](./platform-bridge.sp.md#SP_PLT_02_08)), the address of the page with `?ctz=<compressed>` in the web version.
- Dropbox chooser size gate: `files[0].bytes < 100000` (~100 KB).

## 02. Contracts  {#SP_IEU_02}

### 02_01. Export (text/json/url) — shared skeleton  {#SP_IEU_02_01}

Purpose: wrap a pre-produced string in a TextArea with OK + Copy and optional Re-Import.

Input: `dump: String` (produced by `ActionManager.dumpCircuit[formatId]`).

Processing:
```
super(Dialog)  # closeOnEnter = false
vp = VerticalPanel; setWidget(vp); setText(Locale.LS(title))
ta = TextArea(size); ta.setText(dump); vp.add(ta)
hp = HorizontalPanel(topSpace); vp.add(hp)
hp.add(OK → closeDialog)
hp.add(Copy → focus+selectAll+copyToClipboard+clearSelection)
IF text|json: hp.add(Re-Import → pushUndo+closeDialog+readCircuit(ta.getText())+allowSave(false))
center()
```

**Link target.** One link, for the program that made it: the desktop application gives `circuitjs1://open?ctz=…`, the web version the address of its own page with `?ctz=…`. A link to falstad.com is not offered: its circuit format and ours have diverged, and a circuit could show other values there without a word. The warning about the length: over 2000 characters in the web version, over 30000 in the application.

### 02_02. Export (image)  {#SP_IEU_02_02}

Input: `type ∈ {CAC_IMAGE, CAC_SVG}`, `canvas` from renderer.

Processing:
```
IF type == CAC_IMAGE:
    dataUrl = canvas.toDataUrl()   # GWT Canvas wrapper
    ext = "png"
ELSE:
    svg = renderer.getCircuitAsSVG()
    dataUrl = "data:text/plain;base64," + b64encode(svg)
    ext = "svg"
fname = "circuit-" + yyyyMMdd_HHmm + "." + ext
anchor = new Anchor(fname, dataUrl); anchor.setAttribute("Download", fname)
vp.add(anchor)   # user clicks to download
```

### 02_03. Export (local file)  {#SP_IEU_02_03}

```
blobUrl = getBlobUrl(dump)                                 # JSNI
fname = filenameField.getText() or "circuitjs-" + ts + ".txt"
hiddenAnchor.setHref(blobUrl); setAttribute("Download", fname)
vp.add(hiddenAnchor)                                       # offscreen
click(hiddenAnchor.getElement())                           # JSNI synthetic click
IF fname starts with "circuitjs-": skip setLastFileName    # don't memoise defaults
```

### 02_04. Import (text paste)  {#SP_IEU_02_04}

```
ta = TextArea(300,200); subCheck = Checkbox("Load Subcircuits Only")
hp = {OK, Cancel}
OK: pushUndo; closeDialog; s = ta.getText(); actionManager.importCircuitFromText(s, subCheck.getState())
  → flags = subOnly ? (RC_SUBCIRCUITS|RC_RETAIN) : 0
  → circuitLoader.readCircuit(s, flags)    # io-framework auto-detect
  → allowSave(false); circuitInfo.filePath=null; fileName=null; changeWindowTitle(false)
```

### 02_05. Import (Dropbox)  {#SP_IEU_02_05}

Branch on `ImportFromDropbox.isSupported()`:

```
IF supported:
    add "Open Dropbox Chooser" Button
    click: closeDialog; importFromDropbox = new ImportFromDropbox(sim)
           → JSNI $wnd.Dropbox.choose(options)
           → on success (size gate): XHR GET files[0].link
           → onload: ImportFromDropbox.doLoadCallback(responseText)
           → doLoadCallback: pushUndo + readCircuit(s)   # NOTE: no allowSave(false)
ELSE:
    add Label("chooser unavailable") + TextArea + "Import From Dropbox Link" Button
    click: doImportDropboxLink(ta.getText(), true)
           → validate startsWith "https://www.dropbox.com/" (English-only alert)
           → rewrite to dl.dropboxusercontent.com
           → doDropboxImport(link) JSNI sync XHR
           → onload: ImportFromDropboxDialog.doLoadCallback(responseText)
             → pushUndo + readCircuit(s) + allowSave(false)
```

### 02_06. Re-Import contract (Text + JSON)  {#SP_IEU_02_06}

Input: text in the dialog's TextArea.

Processing (byte-identical in the two dialogs):
```
s1 = ta.getText()
IF s1 == null: return   # silent no-op
sim.getActiveDocument().circuitEditor.pushUndo()
closeDialog()
sim.getActiveDocument().circuitLoader.readCircuit(s1)   # single-arg auto-detect
sim.allowSave(false)
```

### 02_07. What an image shows  {#SP_IEU_02_07}

Purpose: an exported or copied image, a print and the centred window hold everything the circuit draws.

- **Picture area** (`CircuitRenderer.getPictureArea`): the ends of all elements with 70 px on the left and right and 50 px above and below. A side moves outwards where something drawn would be closer to it than one grid cell (16 px): the box of an element, a pin, or a text. The elements are drawn into a scratch canvas first, so this holds before the first frame too, and a label counts with its real width.
- **Users:** Export as Image (PNG, SVG), Copy Circuit Image to Clipboard, Print, `CircuitJS1.getCircuitAsSVG()`, and the centring of a circuit. The lower zoom limit takes the boxes of the last frame, without drawing. The Agent API `render` has an area of its own ([SP_AGA_02_08](./agent-api.sp.md#SP_AGA_02_08)).
- **An element that fails to draw** counts with its ends and its box; the image shows the red line of [SP_EDI_02_04](./canvas-editor.sp.md#SP_EDI_02_04).
- **Box of an element.** What `draw()` paints is inside its box, its pins and its texts. An element that paints further out enlarges its box (`adjustBbox`).
- **Size.** SVG: the picture area at scale 1. PNG, copy and print: twice the area less one margin (140, 100). Above 32767 px a side or 100 megapixels, the image gets the largest scale that keeps both limits. Both are below the limits of Chromium (65535 px a side, 268 megapixels), over which a canvas gives an empty image without an error.
- **Print.** The image is at most as wide and as high as the page, so a print is one page. A smaller image is not enlarged.

## 03. Validation Rules  {#SP_IEU_03}

### 03_01. Input Validation  {#SP_IEU_03_01}

- Dropbox link must start with `https://www.dropbox.com/` (hard-coded English `Window.alert`).
- Dropbox chooser size gate ≤100 KB (silent discard; chooser bug — xhr.open runs anyway and throws, caught silently).
- Re-Import silently skips null `s1`.
- Parse errors inside `readCircuit` are logged to console, not surfaced.
- Short-URL HTTP error text overwrites the user's TextArea (destructive; no retry).
- Filename TextBox edits are not validated; memoisation guard `setLastFileName` only skips `"circuitjs-"`-prefixed names (not `"circuit-"`).
- Dropbox synchronous XHR — may be hard-disabled in modern browsers.

## 04. State Transitions  {#SP_IEU_04}

### 04_01. Import lifecycle  {#SP_IEU_04_01}

```
idle ──menu action──▶ dialog open ──user paste/chooser──▶ payload captured
                                │                             │
                                │                             ▼
                                │                    pushUndo; closeDialog
                                │                             │
                                │                             ▼
                                │                    readCircuit (auto-detect)
                                │                             │
                                │                 ┌─ text path (via ActionManager)
                                │                 │    └─ allowSave(false); filePath=null; title reset
                                │                 │
                                │                 └─ Dropbox path
                                │                      ├─ dialog callback: allowSave(false) ONLY
                                │                      └─ root callback:   neither (divergence)
                                ▼
                          Cancel → closeDialog (no undo push; dialog discarded)
```

### 04_02. Export lifecycle  {#SP_IEU_04_02}

```
idle ──menu action──▶ dumpCircuit(formatId) ──▶ dialog open with payload
                                                 │
                                                 ├─ text/json/url: TextArea + Copy + [Re-Import]
                                                 ├─ image: Anchor with Download (user clicks)
                                                 └─ localfile: programmatic click → browser download
                                                 │
                                                 ▼
                                              OK/Close → closeDialog
```

## 05. Verification Criteria  {#SP_IEU_05}

### 05_01. Functional Expectations  {#SP_IEU_05_01}

| Contract | Scenario | Input | Expected |
|----------|----------|-------|----------|
| Text round-trip | Export text → Re-Import | current circuit | identical circuit after re-import |
| JSON round-trip | Export JSON → Re-Import | current circuit | identical circuit (auto-detect → JSON importer) |
| URL export | typical circuit | — | `?ctz=` URL with < 2000 chars; compression lossless |
| URL export | desktop application; web version | — | `circuitjs1://open?ctz=`; the page's own address with `?ctz=`; each opens the same circuit |
| PNG export | any | CAC_IMAGE | `data:image/png;base64,...` anchor with Download attribute |
| Images hold all | chip, labels, texts, very large circuit; print of a tall one | — | nothing at the edge, no empty image, one page (live scenario `export_bounds`) |
| SVG export | any | CAC_SVG (canvas2svg loaded) | base64 SVG anchor; filename `circuit-yyyyMMdd-HHmm.svg` |
| LocalFile export | text payload | — | browser triggers .txt download; Blob URL revokes previous |
| SPICE export | circuit with a chip | — | the chip is named above the text; the file is the text; the circuit stays (live scenario `spice_export`) |
| Import from Text | pasted legacy dump, subOnly=false | — | replaces current circuit; `allowSave(false)` |
| Import from Text, subOnly=true | pasted `.` lines | — | merges subcircuit definitions; existing elements retained |
| Dropbox unsupported | Firefox | isSupported()==false | chooser button absent; link form shown |

### 05_02. Invariant Checks  {#SP_IEU_05_02}

| Invariant | Verification |
|-----------|--------------|
| Importers push exactly one undo entry | test: paste multi-element circuit; undo once → empty |
| `closeOnEnter` set false on TextArea dialogs | Text/JSON/URL/Import From Text |
| Single active DialogManager slot | 4 export + 1 import routed through factories; LocalFile bypass documented |
| Re-Import handler identical in Text + JSON | diff `ExportAsJsonDialog.java:72-84` vs `ExportAsTextDialog.java:68-79` |
| Copy handler identical in Text/JSON/URL | diff confirms five-line duplication |

### 05_03. Integration Scenarios  {#SP_IEU_05_03}

| Scenario | Preconditions | Steps | Expected |
|----------|---------------|-------|----------|
| SVG export | canvas2svg not loaded | click SVG menu → `CirSim.doExportAsSVG` | lazy-loads canvas2svg.js, then opens dialog |
| Import JSON via Text dialog | paste JSON blob starting `{` | OK | `CircuitFormatRegistry.detectFormatOrDefault` returns JSON; parsed as JSON |
| LocalFile re-download | open twice | second open | `URL.revokeObjectURL` cleans previous Blob |

### 05_04. Edge Cases  {#SP_IEU_05_04}

| Case | Input | Expected |
|------|-------|----------|
| Dropbox >100 KB | large file via chooser | silent failure (size-gate scope bug) |
| Enter in LocalFile filename TextBox | typed filename | dialog closes prematurely (closeOnEnter not disabled — bug) |
| Two loadFile rows same dialog | hypothetical | `document.getElementById("EditDialogLoadFileElement")` returns first; second inert |
| Dropbox dialog opened | from commented bootstrap only | menu dead — unreachable in stock build |

## 06. Constants  {#SP_IEU_06}

- `CircuitConst.RC_RETAIN = 1`, `CircuitConst.RC_SUBCIRCUITS = 4` (single definition; `io/CircuitImporter` aliases it).
- `CirSim.CAC_IMAGE`, `CirSim.CAC_SVG` (image dialog mode).
- `SliderDialog.TEXTAREA_JSON = 500×400`, `TEXT = 400×300`, `URL = 400×300`, `IMPORT_FROM_TEXT = 300×200`, `DROPBOX = 300×200` (per-dialog pixel dims).
- EditDialogLoadFile DOM id: `"EditDialogLoadFileElement"` (inherited from C_EIC).
- Dropbox size gate: 100000 bytes.

## Changelog

| Date | Change |
|------|--------|
| 2026-04-19 | Initialized from existing codebase via onboard procedure. |
| 2026-10-01 | `ExportAsLocalFileDialog` rows removed (class deleted, BL-C08). |
| 2026-12-24 | §02_07 added: what an image, a print and the centred window show. |
| 2026-12-26 | §01_01: `ExportAsSpiceDialog` (task_20261226_033709_spice-export) |
| 2026-12-28 | §02_01: the link leads to this program (`circuitjs1://` or the own page); falstad.com and the short URL are gone. |
