# IO Framework — Specification  {#SP_IOF}

> **Code:** SP_IOF
> **Status:** active
> **Created:** 2026-04-19
> **Updated:** 2026-12-26
>
> **Concept:** [C_IOF](./io-framework.concept.md)
> **Depends on specs:** [SP_ELB](./element-base.sp.md), [SP_UTL](./util-locale-log.sp.md), [SP_MDS](./math-dsp.sp.md)
> **Used by specs:** simulator-persistence, dialog-export, dialog-import, [SP_EDF](./element-definitions.sp.md)
> **Plan:** [io-framework.plan.md](./io-framework.plan.md)
>
> Defines the contract for circuit serialisation: the `CircuitFormat` plugin interface, the static registry, the two concrete dialects (Falstad text, JSON v2.0), the element-creation factory, and the SI-aware `UnitParser`. Cross-references [EXPORT_OLD.md](./EXPORT_OLD.md) (text grammar) and [EXPORT_CJS.md](./EXPORT_CJS.md) (JSON v2.0 schema).

> Backing analysis: [io-framework.md](../.dev_flow/onboard/analysis/io-framework.md)

## 01. Data Structures  {#SP_IOF_01}

> Implements: [C_IOF_02](./io-framework.concept.md#C_IOF_02)

### 01_01. CircuitFormat  {#SP_IOF_01_01}

Descriptor for a serialisation dialect. Pure value — no instance state.

Fields (abstract-method return values):
| Field | Type | Required | Default | Constraints | Description |
|-------|------|----------|---------|-------------|-------------|
| id | String | yes | — | unique within registry | Registry key |
| name | String | yes | — | human-readable | Display name |
| fileExtensions | String[] | yes | — | non-null; each starts with `.` | Associated extensions |
| mimeType | String | yes | — | RFC-compliant | MIME type |
| version | String | yes | — | informational (text) / enforced prefix `"2."` (JSON) | Format version |
| defaultExtension | String | derived | first of `fileExtensions` | — | Convenience |

Invariants:
- `id` is unique within `CircuitFormatRegistry`.
- `supportsExtension(x)` tolerates presence/absence of the leading dot.
- `createExporter()` and `createImporter()` return fresh instances each call (exporter/importer carry per-call state).

### 01_02. CircuitFormatRegistry entry  {#SP_IOF_01_02}

Internal registry shape: `{ id -> CircuitFormat }` backed by `LinkedHashMap` so iteration order equals registration order.

Fields:
| Field | Type | Required | Default | Constraints | Description |
|-------|------|----------|---------|-------------|-------------|
| formats | static Map<String, CircuitFormat> | yes | `{}` (populated by static block) | LinkedHashMap | Id -> format |
| DEFAULT_FORMAT_ID | static String | yes | `"text"` | must match a registered id or `getDefault()` returns null | Fallback format id |

Invariants:
- Static initialiser registers `TextCircuitFormat` first, `JsonCircuitFormat` second, `XmlCircuitFormat` third.
- A format whose `isReadOnly()` is true has no exporter (`createExporter()` returns null); every caller that writes uses `text` or `json`.
- All API is static; no instance exists.
- `getByExtension(filename)` preserves compound extensions like `.circuit.json` within a 10-char window (`prevDot` scan).

### 01_03. Import flags (bitmask)  {#SP_IOF_01_03}

| Name | Value | Meaning |
|------|------:|---------|
| RC_RETAIN | 1 | Keep current elements/state (paste / merge) |
| RC_NO_CENTER | 2 | Do not recentre viewport after load |
| RC_SUBCIRCUITS | 4 | Parse only composite-model definitions: text `.` lines; JSON the `subcircuit` entries of `models` and the entries they depend on ([SP_AGA_03_12](./agent-api.sp.md#SP_AGA_03_12)) |
| RC_KEEP_TITLE | 8 | Preserve document title |

Single source of truth: `CircuitConst.RC_*`; `CircuitImporter.RC_*` are aliases of it. (Until 2026-09-30 `CircuitImporter` declared its own values with `RC_SUBCIRCUITS`/`RC_NO_CENTER` swapped, so undo/redo loaded an empty circuit and paste added nothing — audit PL_AUDIT_20260930_173830 ITEM-01.)

### 01_04. JSON document schema (v2.x)  {#SP_IOF_01_04}

Root object shape (written by `JsonCircuitExporter`, accepted by `JsonCircuitImporter`):

| Key | Required | Description |
|-----|----------|-------------|
| schema | yes | `{ format: "circuitjs", version: "2.2" }` (2.2 written since 2026-10-04, 2.1 from 2026-10-03; `2.0` and `2.1` files still read, any `2.x` accepted) — gate checked by `validateSchema` |
| simulation | yes | time steps (SI strings), display booleans, voltage range string, `current_speed`, `power_brightness`, `auto_time_step` (always written since 2026-10-02; the importer keeps the target document's setting when an older file lacks it) |
| elements | yes | `{ "<element-id>": ElementEntry, ... }` — key = the element's registry ID `CircuitElm.getElementId()` ([SP_AGA_03_02](./agent-api.sp.md#SP_AGA_03_02)) |
| nodes | optional | `{ "N1": { connections: ["<id>.<pin>", ...] }, ... }` for `(x,y)` where >=3 pins coincide |
| scopes | optional | list of `{ display-flags, plot_mode, trigger?, history?, scales, manual_scale?, plots[] }` |
| adjustables | optional | list of `{ element, edit_item, label, min_value, max_value, logarithmic?, step?, current_value, shared_slider? }` |
| models | optional (2.2) | list of ModelSpec / ModelText entries ([SP_AGA_01_13](./agent-api.sp.md#SP_AGA_01_13)): the models the circuit uses ([SP_AGA_03_11](./agent-api.sp.md#SP_AGA_03_11) "Dependencies"), dependencies first, written only when non-empty, no cap; `from` and `source` are invalid in a file ([SP_AGA_03_12](./agent-api.sp.md#SP_AGA_03_12)) |
| state | conditional | emitted only when `includeState=true` |

Element entry (`ElementEntry`):
| Key | Required | Description |
|-----|----------|-------------|
| type | yes | JSON type name (factory key: `Resistor`, `Capacitor`, `PolarCapacitor`, `DCVoltage`, `ACVoltage`, `MosfetN`/`NMosfet`, ...) |
| description | optional | free-text description |
| bounds | optional | AABB or variant from EXPORT_CJS.md; single-terminal elements require it for the second endpoint; `right`/`bottom` are one past the last pixel of the box (`left + width`, `top + height`), and a load restores the same box, so a second export writes the same values |
| properties | optional | key -> SI-string or scalar; lists as JSON arrays; the `Scope` element (text `403`) has the object `scope`, shaped as a `scopes` entry with element IDs (2.2, `JsonScopeCodec`), applied after all elements exist |
| pins | optional | `{ "p1": {x,y,connected_to?}, ... }`; pseudo-pins `_startpoint` / `_endpoint` prioritised |
| _flags | optional | integer bitmask passed to `applyJsonFlags` |
| parts | optional | a composite element only: settings of the elements inside that its model does not have ([§02_08](#SP_IOF_02_08)) |
| state | optional | runtime state snapshot (includeState only) |

Element keys: the exporter writes each element's registry ID (`<prefix><n>`, counted per prefix within the document, e.g. `R1, R2, C1, W1`); it does not generate IDs itself. A repeated ID (a defect) is written as `<id>_2`, `<id>_3`, … with a `[WARN] JSON export: repeated element ID` console line, so no element is dropped. Prefixes come from `CircuitElm.getIdPrefix()`:

| Element class | Prefix |
|---------------|--------|
| ResistorElm | R |
| CapacitorElm | C |
| InductorElm | L |
| DiodeElm / ZenerElm | D / Z |
| LEDElm | LED |
| WireElm | W |
| GroundElm | GND |
| VoltageElm (and subclasses) | V |
| CurrentElm | I |
| OpAmpElm | U |
| MosfetElm / JfetElm | M |
| SwitchElm | SW |
| RelayElm | K |
| TransformerElm | T |
| other (incl. transistors → `TRA`) | first three letters of the JSON type name, digits dropped, upper-cased (`E` if none) |

### 01_05. Text format line grammar  {#SP_IOF_01_05}

Per [EXPORT_OLD.md](./EXPORT_OLD.md) and [EXPORT_CJS.md](./EXPORT_CJS.md).

Document layout:
1. Options header: `$ flags maxTimeStep iterCount currentBar voltageRange powerBar minTimeStep`.
2. Zero or more element records: `DumpType x y x2 y2 flags [extra tokens] [# description]`.
3. Zero or more scope lines (`o ...`).
4. Zero or more adjustable lines (`38 ...`).
5. Zero or more model definitions (`!`, `34`, `32`, `.`).
6. Optional hint line (`h hintType hintItem1 hintItem2`).

Line dispatch (`TextCircuitImporter.processCircuitLine`):
| Token | Handler |
|-------|---------|
| `o` | `Scope.undump` |
| `h` | `readHint` |
| `$` | `readOptions` |
| `!` | `CustomLogicModel.undumpModel` |
| `%`, `?`, `B` | ignored (afilter legacy) |
| `34` | `DiodeModel.undumpModel` |
| `32` | `TransistorModel.undumpModel` |
| `38` | `AdjustableManager.addAdjustable` |
| `.` | `CustomCompositeModel.undumpModel` |
| other | `CircuitElmCreator.createCe` |

An `o` line with per-plot flags gives for each trace: the flags (hex), element and value (not for the first trace, whose are at the start of the line), the scale when the unit is neither V nor A, the manual scale and position. A scale that is not above zero is replaced when the scope is drawn.

`$` max step: a value that does not parse to a positive finite number (garbled, ≤ 0, NaN, infinite) falls back to 5 µs with a console line. The time-step bar is moved to the nearest position with `setValueWithoutCommand`, so the file's max step is kept exactly (no re-quantisation to the bar table, [SP_AGA_06_01](./agent-api.sp.md#SP_AGA_06_01) item 18). Lines are split on single line breaks (`\r\n|\n|\r`, blank lines skipped), so reported line numbers match the source text.

### 01_06. UnitParser grammar  {#SP_IOF_01_06}

Informal EBNF:
```
value     := [ws] number [ws] [unit]
number    := [ sign ] digit+ [ '.' digit+ ] [ ('e'|'E') [sign] digit+ ]
sign      := '+' | '-'
unit      := prefix? unit-name? | prefix
prefix    := 'f' | 'p' | 'n' | 'u' | 'μ' | 'm' | '' | 'k' | 'K' | 'M' | 'G' | 'T'
unit-name := 'Ohm'|'Ω'|'ohm'|'ohms'|'F'|'f'|'farad'|'farads'
           | 'H'|'henry'|'henries'
           | 'V'|'v'|'volt'|'volts'
           | 'A'|'a'|'amp'|'amps'|'ampere'|'amperes'
           | 'W'|'w'|'watt'|'watts'
           | 'Hz'|'hz'|'hertz'
           | 's'|'sec'|'second'|'seconds'
```

SI prefix multipliers: `f=1e-15, p=1e-12, n=1e-9, u=μ=1e-6, m=1e-3, (none)=1, k=K=1e3, M=1e6, G=1e9, T=1e12`.

Invariant: `parse(String)` returns `double` and defaults to `0.0` on parse failure (silent). Use `parseValue(value, defaultValue)` when 0 must be distinguished from failure — it flips to default when result is 0 and input is not literally zero.

### 01_07. CircuitElementFactory registry entry  {#SP_IOF_01_07}

Shape: `JSON_TYPE_TO_CONSTRUCTOR: Map<String, ElementConstructor>` where `ElementConstructor = (CircuitDocument, int x, int y) -> CircuitElm`.

Invariants:
- `init()` is idempotent (guarded by `initialized` boolean); first call triggered by `createFromJson` (lazy; not from a static block).
- Every registered element class exposes a `(CircuitDocument, int x, int y)` constructor. Waveform voltage sources use lambdas that call `VoltageElm.createWithWaveform(doc, x, y, WF_*)`.
- Multiple aliases may map to the same constructor (historical rename compat).
- Factory registry is code-driven (manual `register(...)` call in `init()`); adding an element requires editing `io/json/CircuitElementFactory.java`.
- `XNORGate` is `XnorGateElm` (since 2026-12-26; before there was no such element, and the entry was reported as an unknown type).
- `createDefault(jsonType, doc, x, y)` creates a default element with its placement constructor (both endpoints at `(x, y)`, no JSON properties), as the editor does before dragging; it is not added to any list; null for an unknown type or a failing constructor.

### 01_08. Falstad XML document  {#SP_IOF_01_08}

Root `<cir>`: attributes `f ts ic cb pb vr mts` are the options of the `$` line; missing ones take the values of a blank circuit. Children:

| Tag | Meaning | Text line |
|-----|---------|-----------|
| any with `x="x1 y1 x2 y2"` (not a reserved tag) | element, `f` = flags | element line, by the row of `XmlElementTable` |
| `rw` | routed wire, points `x,y;x,y;…` as contents | one `w` line per segment |
| `o` | scope: `en` element, `sp` speed, `f` flags (decimal or `0x`), `p` position, `md` divisions, `x` label, trigger, `xy2x`/`xy2y` traces of the axes of a 2-D plot (default 0 and 1); children `p`: `v` value, `e` element, `sc` scale, `f` plot flags (hex), `ms`/`mp` manual scale and position | `o` line with per-plot flags and, when manual, per-plot scale |
| `adj` | slider: `e`, `en` parameter name, `ei`, `mn`, `mx`, `st`, `ss` shared slider, `log` logarithmic, `stp` step | `38` line |
| `h` | hint `t i1 i2` | `h` line |
| `dm` `tm` `clm` | diode, transistor, logic model | `34`, `32`, `!` lines |
| `mm` `rlm` | MOSFET/JFET and relay models | no line: their values go into the elements that name them |
| `ccm` | subcircuit: `nm f sx sy`; children `ext` (pin: `nm nd ps sd`), element tags with `nn` (node numbers, 0 = ground), nested models | `.` line |
| `test` `switchevent` `scopedata` | the upstream test recorder | ignored |

Attribute values are unescaped once more after the XML parser (`&quot; &apos; &lt; &gt; &amp;`): the writer escapes them twice.

`XmlElementTable` row: `tag, class, dumpType, fields`. A field is an attribute with its default (`r=1000`), a text attribute (`$te=`), a literal (`#0`) or a chip header (`@bits`, state pins). Rows also hold: flag bits to set and clear; `skip` bits and attributes (another pin layout: the element is left out); `warn` bits and attributes with their neutral value. An attribute that is in no list is named in a warning, unless it is cosmetic.

## 02. Contracts  {#SP_IOF_02}

### 02_01. registerFormat  {#SP_IOF_02_01}

Purpose: insert or replace a `CircuitFormat` entry in the registry. Invoked by the static initialiser and available at runtime for third-party formats.

Input:
| Parameter | Type | Required | Constraints |
|-----------|------|----------|-------------|
| format | CircuitFormat | yes | non-null; `format.getId()` non-empty |

Output: void (idempotent — existing entry with same id is overwritten).

Errors: none raised; caller errors (null, empty id) go unchecked — flagged.

Processing logic:
    FUNCTION register(format):
        formats.put(format.getId(), format)

### 02_02. detectFormat  {#SP_IOF_02_02}

Purpose: choose a format by sniffing the payload content.

Input:
| Parameter | Type | Required | Constraints |
|-----------|------|----------|-------------|
| data | String | yes | may be empty |

Output:
| Field | Type | Description |
|-------|------|-------------|
| format | CircuitFormat | first format whose `canImport(data)` returns true; `null` if none |

Errors: exceptions thrown by individual `canImport` calls are caught and treated as `false` (silent).

Processing logic:
    FUNCTION detectFormat(data):
        FOR EACH format IN formats.values():      // insertion order: text, json, xml
            TRY:
                importer = format.createImporter()
                IF importer.canImport(data): RETURN format
            CATCH any: CONTINUE
        RETURN null

### 02_03. export  {#SP_IOF_02_03}

Purpose: serialise a `CircuitDocument` to a string using a chosen format.

Input:
| Parameter | Type | Required | Constraints |
|-----------|------|----------|-------------|
| doc | CircuitDocument | yes | non-null |
| includeState | boolean | no (default false) | only JSON exporter honours it |

Output:
| Field | Type | Description |
|-------|------|-------------|
| data | String | format-specific payload |

Errors:
| Code | Condition | Guidance |
|------|-----------|----------|
| EXPORT_FAIL | upstream element `dumpElm` throws | text exporter does not catch; log bubbles to caller |

Processing logic (text): reset `clearDumpedFlags` on model registries; emit options line; for each element emit `dumpModel` (if any) then `dumpElm`; emit scopes; emit `AdjustableManager.dump`; emit hint if active.

Processing logic (JSON): reset `elementIds` and `usedIds`; key each element by `elm.getElementId()`, suffixing a repeated ID `_2`, `_3`, … with a console warning; build `pinsByLocation`; the keys of `pins`, of `state.pins` and of the references in `connected_to` are the pin names, a repeated name with the 1-based number of its pin (`Q`, `Q_3`; `CircuitElm.jsonPinKeys`); emit `schema`, `simulation` (`auto_time_step` always written, `true` or `false`), `elements`, `nodes` (coincidence >=3), `scopes` (one writer for docked scopes and the `Scope` element's `scope` property: `JsonScopeCodec`), `adjustables`, `models` (when non-empty: `ModelDependencies.circuitModels` over the elements in ID order, each encoded by `ModelSpecCodec.encode`; `exportSelection` writes the selection's models too); optionally emit `state`; pretty-print via `formatJson` / `isSimpleBlock`. `exportSimulation(doc)` returns the `simulation` object alone.

### 02_04. importCircuit  {#SP_IOF_02_04}

Purpose: mutate a `CircuitDocument` from a string payload.

Input:
| Parameter | Type | Required | Constraints |
|-----------|------|----------|-------------|
| data | String | yes | — |
| doc | CircuitDocument | yes | non-null |
| flags | int | no (default 0) | OR of RC_* |
| report | ImportReport | no (null) | overload `importCircuit(data, doc, flags, report)`; null = do not collect |

Output: void; errors and warnings are logged to `CirSim.console` and, when a report is passed, added to it as `{code, severity, message, line | key}` ([SP_AGA_03_04](./agent-api.sp.md#SP_AGA_03_04)). The interface default ignores the report; the text and JSON importers override it. User loads pass none.

Errors:
| Code | Condition | Report code (severity) | Guidance |
|------|-----------|------------------------|----------|
| SCHEMA_REJECT (JSON) | empty data, root not an object, `schema.format != "circuitjs"` or `version` not `"2.*"` | `import_schema_invalid` (ERROR) | abort import; document untouched beyond any reset already performed |
| JSON_PARSE_FAIL | `JSONParser.parseStrict` throws | `import_schema_invalid` (ERROR) | abort import |
| UNKNOWN_ELEMENT | factory returns null for `type`; JSON entry not an object or without `type`; text line of unknown type | `import_element_skipped` (ERROR) | log + skip element |
| ELEMENT_FAIL | an exception while loading one JSON element, or later in the JSON import | `import_element_skipped` (ERROR) | log + skip element / abort |
| TEXT_LINE_FAIL | any exception inside `processCircuitLine` | `import_element_skipped` (ERROR, at the line) | log `"Exception while parsing: " + line`; continue |
| WIRE_TARGET_MISSING (JSON) | `connected_to` names no element or no pin | `import_wire_skipped` (WARNING) | skip that auto-wire |
| SCOPE_LIMIT | more scopes than `getMaxScopes()` | `scope_limit` (WARNING) | ignore the rest |
| SETTING_INVALID (JSON) | `time_step`, `min_time_step` or `voltage_range` not positive or with another unit (`"20 V"` for a time); a `simulation` that is no object; a key of `simulation`, `display` or `hint` that is no setting; a value of the wrong kind (`"true"` for a flag) | `import_setting_invalid` (WARNING), the hint names the valid keys or the kind | log; keep the default. As with every loss, a file that had one is not overwritten by Save without a new name |
| GEOMETRY_ADJUSTED (JSON) | single-post element without `_endpoint` takes its end point from `bounds`; `p1`/`p2` override the pin geometry | `import_geometry_adjusted` (WARNING) | apply and continue |
| IDS_REGENERATED | invalid or repeated element ID replaced, or undo-restore count mismatch (`settleElementIds`) | `ids_regenerated` (WARNING) | generated ID used |
| SILENT_UNIT_FAIL | `UnitParser.parse` cannot resolve | — | returns `0.0` — caller must use default-aware `parseValue` to detect |

A text import with a report also records one model-catalogue restorer before each `!`, `34`, `32`, `.` line; a caller that rejects the import (`report.hasErrors()`) runs `report.restoreModels()` (newest change first) so the catalogues and the document's own models are as before ([SP_AGA_06_01](./agent-api.sp.md#SP_AGA_06_01) item 15).

Both importers open a model load before they read anything (`ImportLifecycle.beginModels`: mode by flags and report) and close it in a `finally` (`endModels`, which logs the pasted models that got a new name); `resetCircuitState(document, report)` empties the document's own models with the content ([SP_SHM_02_06](./shared-models.sp.md#SP_SHM_02_06)).

`defineModels` (JSON, [SP_AGA_03_12](./agent-api.sp.md#SP_AGA_03_12)): each `models` entry, in file order, is checked (`ModelSpecCodec.fileEntryProblem`: no `from`, no `source`) and decoded (`ModelSpecCodec.decode`, no context). On a create-only report (agent `importCircuit`) an existing name is accepted when its model line is identical and is `name_taken` (ERROR) otherwise; a new subcircuit passes `ModelSpecCodec.innerProblem` (inner references, pins); a new entry is registered with `ModelSpecCodec.define` and its restorer recorded. Otherwise (user loads, paste, subcircuits-only import, `openFile`) the entry's model line is loaded as a text model line is (`ModelSpecCodec.loadLine` → the kind's `undumpModel`, the loading rule of [SP_SHM_02_06](./shared-models.sp.md#SP_SHM_02_06)), a restorer recorded first when a report is collected. An invalid entry is skipped with a console line and `report.addModelEntryProblem` (`invalid_value` ERROR on a create-only report, else `value_adjusted` WARNING); never an alert. A logic entry whose rules do not parse loads the rules before the bad line; as for a text `!` line, a user load (no report, not agent origin) alerts the parser's message (`ImportLifecycle.alertRuleErrorOnUserLoad`, shared by both importers), otherwise it is reported as above.

Processing logic (text):
    FUNCTION importCircuit(data, doc, flags):
        IF NOT (flags & RC_RETAIN): resetCircuitState()     // ImportLifecycle, see SP_IOF_04_01
        parseCircuitLines(data, flags)                      // split on single line breaks; line numbers for the report
        finalizeCircuitLoading(flags, report)               // settleElementIds first

Processing logic (JSON):
    FUNCTION importCircuit(data, doc, flags):
        root = JSONParser.parseStrict(data)
        IF NOT validateSchema(root): RETURN
        IF NOT (flags & RC_RETAIN): resetCircuitState()     // shared ImportLifecycle reset
        IF flags & RC_SUBCIRCUITS:                          // [SP_AGA_03_12] subcircuit entries + their dependencies
            defineModels(root.models, subcircuitsOnly); finalizeCircuitLoading(flags, report); RETURN
        defineModels(root.models)                           // before the elements, see below
        IF NOT (flags & RC_RETAIN): parseSimulation(root.simulation)   // invalid values, unknown keys -> import_setting_invalid
        parseElements(root.elements)                        // via CircuitElementFactory; keys become IDs only without RC_RETAIN
        createAutoWires(root.elements)                      // synthesise WireElm by connected_to
        applyPendingJsonScope(Scope elements)               // their `scope` property names other elements
        parseScopes(root.scopes)
        parseAdjustables(root.adjustables)                  // current_value NOT applied (flagged)
        adjustableManager.createSliders()
        simulator.needAnalyze()
        reapplyBounds(root.elements)                        // idempotency pass after analysis

### 02_05. canImport  {#SP_IOF_02_05}

Purpose: cheap content sniff used by `detectFormat`.

Input: `data: String`.

Output: `boolean`.

Processing logic (text): `trim(data)` starts with `$` OR a letter OR a digit.

Processing logic (JSON): `trim(data)` starts with `{`, strict-parses, passes `validateSchema`.

Processing logic (XML): after an optional `<?xml … ?>` and comments the text starts with the tag `<cir`.

### 02_06. CircuitElementFactory.createFromJson  {#SP_IOF_02_06}

Purpose: construct a concrete `CircuitElm` from a JSON element entry.

Input:
| Parameter | Type | Required | Constraints |
|-----------|------|----------|-------------|
| jsonType | String | yes | must be a registered key |
| elementJson | JSONObject | yes | shape per SP_IOF_01_04 |
| document | CircuitDocument | yes | target doc |

Output: `CircuitElm` (or `null` if type unknown).

Processing logic:
    FUNCTION createFromJson(jsonType, elementJson, document):
        ensureInitialized()
        ctor = JSON_TYPE_TO_CONSTRUCTOR.get(jsonType)
        IF ctor == null: log "Unknown type"; RETURN null
        (x1,y1,x2,y2) = derivePinsFromJson(elementJson)   // _startpoint/_endpoint preferred
        elm = ctor.create(document, x1, y1)
        elm.setEndpoints(x1, y1, x2, y2)
        IF bounds present AND single-terminal: patch (x2,y2) from bounds.oppositeCorner
        applyJsonFlags(elm, elementJson._flags)
        applyJsonPinPositions(elm, elementJson.pins)       // multi-terminal only
        applyJsonProperties(elm, elementJson.properties)
        IF names of the first two pins changed:              // SP_ELB_02_05
            elm.setEndpoints(x1, y1, x2, y2); applyJsonPinPositions(elm, elementJson.pins)
        IF elementJson.parts AND elm is a composite: applyJsonParts(elementJson.parts)   // 02_08
        IF elementJson.state: applyJsonState(elm, elementJson.state)
        elm.setDescription(elementJson.description)
        elm.finalizeJsonImport()
        IF bounds present: re-apply bounds + setBbox        // idempotency
        RETURN elm

### 02_07. XML translation  {#SP_IOF_02_07}

Purpose: load a circuit saved by Falstad 4.0 or later.

    FUNCTION importCircuit(data, doc, flags, report):            // XmlCircuitImporter
        root = parse(data); not well-formed or root is not <cir>: report import_schema_invalid (ERROR); RETURN, doc untouched
        t = XmlTextTranslator.translate(root, flags & RC_RETAIN)     // RC_SUBCIRCUITS: translateModels, nothing about elements is said
        TextCircuitImporter.importCircuit(t.lines, doc, flags, report)   // its messages name the XML element, not a line
        each t.problem: console, report
        user load: one alert with these and with every loss the text importer reported

Rules:
- Models first (subcircuits after the models and subcircuits they use), then elements in their order, scopes, sliders, hint.
- Left out, `import_element_skipped` (ERROR): unknown tag; an option of the row's `skip` list; a bus (`bo="2"`); an element without four whole coordinates; a subcircuit that holds one of these or a bus pin, and every element that uses it.
- Ignored, `value_adjusted` (WARNING): an unknown or `warn` attribute that is not at its neutral value; a scope plot, slider or hint of a left-out element; a slider whose parameter this program does not have.
- Element numbers of `en`, `e`, `i1`, `i2` count the element children of `<cir>` from 0; each is mapped to the number of its (first) text line. With `RC_RETAIN` scopes, sliders and hints are dropped, as a paste of text has none.
- A 2-D plot draws the first trace along X and the second along Y here: the traces of `xy2x` and `xy2y` are written first, and the two scale fields of the line are the scales of those traces, whatever their units. When the trace of an axis is left out, the other traces are shown over time. Its brightness and colour channels (`xy2br`, `xy2r`, `xy2g`, `xy2b`) are ignored and named.
- A slider that shares another one takes that one's step, as the values of one bar have one step there.
- Potentiometers of one group (`li` of `pt`, not 0) become one shared slider, owned by the first of them; a paste, which takes no sliders, reports the link as ignored.
- A slider's parameter is the edit field whose name equals `en`, first exactly, then without the part in brackets; the elements exist when the `38` line is read, so the index is looked up then.
- A value stays one field: `+` is removed from exponents, line breaks and tabs in texts become spaces, a field takes one number, only the contents of a shift register or a sequence generator (`dt`) are a list. Limits against damaged files: 64 bits of a chip, 100 coils, 2,000,000 characters of a subcircuit's inner elements.
- Names in expressions inside a subcircuit come with node numbers (`rn`, two per name). A voltage name that no voltmeter of the subcircuit has on these nodes becomes a label element of the model on the first node ([SP_ELB_02_06](./element-base.sp.md#SP_ELB_02_06)).
- Saved state is read: pin voltages of chips, `vG vS vD` of a MOSFET or JFET, `vd` of an op-amp.
- An element line the text importer does not take shifts the numbers after it: the scopes, scope elements, sliders and the hint are then left out and this is told.
- The inner state of a subcircuit (`ix` children) is not read: it starts from its model's state.
- User load (no report, or `userLoad()`; not agent origin): one alert lists what was left out or ignored, at most 12 entries and a count of the rest. Agent loads only report.
- `LoadFile` and `openFile` treat the circuit as one that Save must not write back ([SP_FBR_02_05](./browser-file-bridge.sp.md#SP_FBR_02_05)): no path is kept, and Save As proposes `.txt` for a name that ends in `.xml`. The content test ([SP_AGA_03_09](./agent-api.sp.md#SP_AGA_03_09)) reports kind `xml`.

### 02_08. Settings of the elements inside a composite (JSON)  {#SP_IOF_02_08}

Purpose: an instance of a subcircuit, or of an element built from others (comparator, crystal, Darlington, OTA, …), may have settings inside that differ from its model: an open switch, another resistance, no pull-down. The text format writes every part whole. JSON names the model, so it writes the differences.

`parts` is a list with one entry per part, in the order of the model. `{}` means: as the model defines it. Any other entry:

| Key | Required | Description |
|-----|----------|-------------|
| type | yes | JSON type of the part |
| model_type | optional | its type in the model, when it differs: the waveform of a source and the polarity of a transistor are in the type alone |
| _flags | optional | the flags, when they differ |
| properties | optional | only the keys that differ; `null`: the key is absent |
| parts | optional | the same list for a part that is a composite itself |

Export: the element is built as an import would build it from `type`, `_flags` and `properties` alone (a subcircuit from its own model object), and the parts are compared with it. The key is absent when no part differs.

Import, after `properties` and before `state`:

    FUNCTION applyJsonParts(entries):
        IF entries.size != parts.size: RETURN                      // of another model
        FOR each non-empty entry whose model_type (else type) is the type of its part:
            IF entry.model_type: part = new element of entry.type; not of the same text type and pins: CONTINUE
            merged = part.getJsonProperties() changed by entry.properties
            applyJsonFlags(part, entry._flags); applyJsonProperties(part, merged)
            IF the number of its pins changed: the part stays as it was; CONTINUE   // the model says what is on each pin
            IF entry.parts: applyJsonParts of the part
        IF any applied: build the nodes and voltage sources of the composite again   // a setting may change their number

Rules:
- Settings only. Voltages, charges and other runtime state are in `state.subElements`, written with `includeState`. The contents of an SRAM are a setting here, as they are for an SRAM of the circuit.
- The properties of the element itself stay in force: editing `inductance` of a crystal in the file works, because `parts` holds only what those properties do not say.
- An optocoupler has no `parts`: its inner elements are always those of the model, in the text format too.
- The models that the parts of a composite element use are in the `models` section, also when the definition of a subcircuit does not use them.
- An agent's import checks the model names in `parts` as those of elements.

### 02_09. SPICE netlist  {#SP_IOF_02_09}

Purpose: the circuit as text for another simulator. Write only; the dialect is ngspice (LTspice reads the same lines apart from conditions `a ? b : c` in expressions). It is no `CircuitFormat`: the text does not come back as a circuit.

`SpiceNetlist(document, title)` gives `getText()`, `getLeftOut()`, `getNotes()`, `getFileName()` (`<file of the circuit>.cir`). Used by the menu (File → Export As SPICE Netlist..., [SP_IEU_01_01](./import-export-ui.sp.md#SP_IEU_01_01)), `CircuitJS1.exportAsSpice()` and the agent ([SP_AGA_02_14](./agent-api.sp.md#SP_AGA_02_14)).

    FUNCTION netlist(document):
        the posts at one point are one net; wires, closed contacts, ground symbols and labels of one text join nets
        no ground symbol and no rail: the minus pin of the first voltage source, else of the first battery, is net 0
        FOR each element that is no wire:
            IF element.writeSpice(sheet): its lines stay
            ELSE: a comment with its nets; its name goes to leftOut
        a net without a way to ground gets 100 MOhm to it, as in the simulator
        text = title; leftOut and notes as comments; .model and .subckt lines; the elements; .tran ... uic; .end

An element writes itself by `CircuitElm.writeSpice(SpiceSheet)`; `false` means that SPICE has no equivalent. `SpiceSheet` gives it its nets and names.

- **Names.** A device has the ID of its element, with the letter of its SPICE type in front when the ID begins with another one (`M_...`). A net has the text of its label, else a number (`n1`). Everything but letters, digits and `_` becomes `_`; names that differ only in capitals get a number, since SPICE does not tell capitals apart. `0` and `gnd` are ground alone: a label or a subcircuit with such a name gets a `_` in front.
- **Once.** Equal models and equal subcircuits are written once. A subcircuit whose parts have settings of their own ([§02_08](#SP_IOF_02_08)) is a definition of its own.
- **Composite elements** (subcircuits, real op-amp, comparator, crystal, Darlington, optocoupler, OTA, UJT) become a `.subckt` of their parts. One part without an equivalent leaves out the whole element. Pins that the parts join, with each other or with the ground, are one net outside too.
- **Sources** start at the level and in the phase the simulator starts with: a square wave with a phase is a `PULSE` that begins in the middle of a period, a triangle with a phase is a `B` source over `time`.
- **Expressions** of controlled sources go to `B` sources. One that reads the past (`dadt`, `integrate`, `last...`) has no equivalent. A power with a whole exponent keeps the sign of its base, which SPICE drops.
- **Currents** are read through a voltage source: an ammeter and the current pins are sources of 0 V, a `B` source has one behind it. None is written with both ends on one net; one in parallel with others gets 1 uOhm and a note, since the others take its current. A controlled source beside a voltage source without an equivalent is left out with it.
- **An op-amp** with a gain below 20000 is a straight line cut at its limits, above it a `tanh`, which SPICE settles better.
- **Logic** (gates, inverters, Schmitt triggers, tri-state and delay buffers) is a behavioural `.subckt` with levels of its own logic voltage. Its output follows a quarter of a time step later (1 kOhm and a capacitor), because a loop of gates has nothing to settle with otherwise; a delay of the element is a matched line.
- **Switches** are as they stand: a closed one is a wire, an open one nothing.
- **Left out**: chips, the 555 timer, relays, motors, thyristors, tubes, sweep, noise and modulated sources, sources that read a file, and other types without an equivalent. The list stands in the first lines, in the dialog and in the result of the agent, because the rest is another circuit without them.
- **Simplified**, named in the same places with what is simpler: a battery (constant voltage), a lamp, a fuse and a memristor (their resistance now), a saturating core (its inductance without saturation), a current source with a maximum voltage, a power whose exponent changes (the magnitude of its base).
- **Run.** `.tran step stop 0 step uic`: the step is the time step of the circuit, the length 1000 steps or five periods of the slowest source, at most 200000 steps. The initial values of capacitors and coils are those a reset gives.

Rules:
- The export reads the circuit as it is and changes nothing: no step, no history entry, no modified flag.
- A number has up to eight places after the point and a scale letter of SPICE (`m` milli, `meg` mega); below `1e-15` and from `1e15` on it has an exponent instead.
- A new element type without `writeSpice` is left out and named; it needs no entry anywhere else.

## 03. Validation Rules  {#SP_IOF_03}

### 03_01. Input Validation  {#SP_IOF_03_01}

- Text `canImport`: trimmed data starts with `$` / letter / digit. Structural validity is NOT verified — misclassification possible for arbitrary text.
- JSON `canImport`: trimmed starts with `{`, `JSONParser.parseStrict` succeeds, `schema.format == "circuitjs"`, `schema.version` starts with `"2."`.
- No semver comparator; `3.x` is rejected outright.
- `UnitParser.parse` treats unparseable input as `0.0` (silent). Callers that care must use `parseValue(obj, defaultValue)`.
- Text importer wraps each line in try/catch; per-line parse failures are logged but do not abort the document.
- JSON importer logs and continues on: malformed root, missing element `type`, unknown element type, bounds / pin / property application errors.
- JSON `schema.version` check does not support ranges — future `3.x` bump requires code change.
- **Pin-name aliases (2.1, [SP_AGA_DEC_06](./agent-api.sp.md#SP_AGA_DEC_06)).** Polar pins were renamed to their real polarity (voltage sources `minus`/`plus`, current sources `in`/`out`, ohmmeter `com`/`probe`, transformer `p1`/`s1`/`p2`/`s2`). The importer keeps reading the old names with their old meaning: `positive`→post 0, `negative`→post 1 for voltage and current sources; `probe+`→post 0, `probe-`→post 1 for the ohmmeter; `pri1`, `pri2`, `sec1`, `sec2` → posts 0..3 for the transformer. Old builds read 2.1 files through the key-order fallback (unknown names place posts in key order). Exception: op-amps with `swap_inputs` had `in+`/`in-` crossed in 2.0; their geometry is unaffected (placed by start/end points), but saved `state.pins` input voltages of such 2.0 files are read crossed.
- **P-channel FET pin names (2026-10-04, [SP_AGA_DEC_08](./agent-api.sp.md#SP_AGA_DEC_08)).** `PMOS` and `PJFET` name post 1 `drain` and post 2 `source` (N-channel: `source`, `drain`), as the drawing and the body tie define them; before, P-channel devices used the N-channel order. No alias and no version change (JSON 2.x carries no compatibility promise between its versions): an older file's PMOS/PJFET keeps its geometry (start/end points) and its `connected_to` wiring (pin positions of the file), only its saved `state.pins` source/drain voltages are read crossed.

## 04. State Transitions  {#SP_IOF_04}

### 04_01. Lifecycle  {#SP_IOF_04_01}

Framework objects are stateless across calls; per-export/per-import objects carry transient state. The registry is static and initialised exactly once.

State diagram (registry):
    [unloaded] --class-init()--> [formats={text, json}]     // no further transitions expected

`resetCircuitState` (both formats, only without `RC_RETAIN`), in order: unless an undo/redo restore or agent origin is running, end the document's agent run and seal its open agent transaction ([SP_AGA_04_01](./agent-api.sp.md#SP_AGA_04_01)); clear errors and stop state; delete the elements; unless an undo/redo restore is running, set the time of the circuit to zero ([SP_UND_02_06](./commands-undo.sp.md#SP_UND_02_06)), reset the element ID counters (new content lifetime) and clear the open marks; reset adjustables, time steps, menu flags, bars, voltage range and scope count. `finalizeCircuitLoading` first calls `settleElementIds` (restored and supplied IDs raise their counters, invalid or repeated IDs are dropped, the rest are generated in element order; `ids_regenerated` warnings logged and reported), then sliders, `needAnalyze`, centring unless `RC_NO_CENTER`, models in subcircuit mode, cache clears.

State diagram (JSON import session):
    [idle] --parseStrict()--> [parsed]
          --validateSchema()--> [schema-ok]
          --resetCircuitState?()--> [empty-or-retained]
          --parseElements()--> [elements-created]
          --createAutoWires()--> [wired]
          --parseScopes/parseAdjustables()--> [ui-restored]
          --needAnalyze()--> [analysed]
          --reapplyBounds()--> [finalised]

Transition rules:
| From | To | Condition | Side effects |
|------|----|-----------|-------------|
| idle | parsed | strict parse succeeds | none |
| parsed | schema-ok | `schema.format == "circuitjs"` AND `version` prefix `2.` | none |
| schema-ok | empty-or-retained | `flags & RC_RETAIN` == 0 | delete elements, clear adjustables, reset scope count |
| * | aborted | parse or schema fails | log to `CirSim.console`; doc may be partially reset |

Text import session transitions mirror JSON except: no schema stage; both use the same `resetCircuitState` and `finalizeCircuitLoading` (above); the JSON importer defers centring until after its bounds pass.

## 05. Verification Criteria  {#SP_IOF_05}

### 05_01. Functional Expectations  {#SP_IOF_05_01}

| Contract | Scenario | Input | Expected outcome |
|----------|----------|-------|------------------|
| register | idempotent upsert | new format with existing id | replaces map entry; no exception |
| detectFormat | JSON payload | `{"schema":{"format":"circuitjs","version":"2.0"},...}` | returns `JsonCircuitFormat` |
| detectFormat | Falstad dump | `$ 1 0.000005 ...` | returns `TextCircuitFormat` |
| detectFormat | garbage | empty string | returns `null` |
| export | JSON happy path | doc with 1 resistor | schema-stamped document, `elements.R1.type == "Resistor"` |
| importCircuit | JSON round-trip | exporter output | doc geometry + element count preserved |
| importCircuit | JSON schema reject | `schema.version = "3.0"` | logs; doc unchanged past reset |
| importCircuit | Text unknown line | `"QQQ unrelated"` | logs exception; other lines succeed |
| UnitParser.parse | `"10 kOhm"` | — | `10000.0` |
| UnitParser.parse | `"1 mH"` | — | `0.001` |
| UnitParser.parse | garbage | `"abc"` | `0.0` |
| createFromJson | known type | `{"type":"Resistor",...}` | `ResistorElm` instance |
| createFromJson | unknown type | `{"type":"Flux"}` | `null`, log |
| SPICE netlist | one circuit of each family, menu, JS API, agent | — | live scenario `spice_export`; numbers and expressions in `SpiceValueTest`, `ExprParserTest` |

### 05_02. Invariant Checks  {#SP_IOF_05_02}

| Invariant | Verification method |
|-----------|---------------------|
| Registry iteration = insertion order | build map; assert `getAllFormats()` order |
| `DEFAULT_FORMAT_ID` resolves | assert `getDefault() == getById("text")` |
| JSON export -> import is idempotent on geometry | run export twice across an import; compare element bounds |
| `CircuitElementFactory.init()` runs at most once | spy on `initialized` flag; second call is no-op |
| Every registered JSON type has a `(doc,x,y)` constructor | compile-time (method references) |

### 05_03. Integration Scenarios  {#SP_IOF_05_03}

| Scenario | Preconditions | Steps | Expected result |
|----------|--------------|-------|-----------------|
| Save -> Load | non-empty doc | ActionManager.dumpCircuit -> CircuitLoader.readCircuit | semantic equivalence (modulo auto-wire synthesis) |
| Paste selection | doc with prior state | exportSelection -> importCircuit(flags=RC_RETAIN) | existing elements retained; pasted elements appended |
| Subcircuit model inline | subcircuit dump | importCircuit(flags=RC_SUBCIRCUITS) | only `.` lines parsed; other lines ignored |
| Subcircuit models from JSON | JSON 2.2 with `models` and elements | importCircuit(flags=RC_SUBCIRCUITS \| RC_RETAIN) | only the `subcircuit` entries and the entries they depend on are defined; no element added |
| JSON models round trip | doc using user models | export JSON -> import in a fresh session | every model defined with the same model line |
| Dropbox import | .json file | readCircuit with auto-detect | JSON importer selected |

### 05_04. Edge Cases and Boundaries  {#SP_IOF_05_04}

| Case | Input | Expected behavior |
|------|-------|-------------------|
| Extension with leading dot | `.json` | registered format matches |
| Compound extension | `file.circuit.json` | `getByExtension` matches `.circuit.json` within 10-char window |
| Adjustable `current_value` | present in JSON | read but NOT applied — slider takes default (FLAGGED) |
| `connected_to` without coincident pins | two pins refer by name | `createAutoWires` synthesises `WireElm` (non-idempotent at export) |
| `"10 Hz"` UnitParser | — | strips `"H"` first, remainder `"z"` no prefix, multiplier 1.0 (positional) |
| Future `schema.version = "3.0"` | JSON | rejected (no semver) |
| Text options line missing tail | pre-modern dump | try/catch on `minTimeStep`/`powerBar` tolerates |

## Changelog

| Date | Change |
|------|--------|
| 2026-12-24 | Model loads: `beginModels`/`endModels`, `resetCircuitState` with the report; a load defines the document's own models (SP_SHM_02_06) |
| 2026-04-19 | Initial version derived from .dev_flow/onboard/analysis/io-framework.md |
| 2026-10-02 | PL_AGA Phase 10 propagate: JSON element keys = registry IDs (per-prefix, duplicates suffixed) and `getIdPrefix` table; `auto_time_step` always written, `exportSimulation`; `importCircuit` report overload with report-code column; JSON keys as IDs only without `RC_RETAIN`; 5 µs max-step fallback, time-step bar without its command, single-line-break split; `XNORGate` unregistered, `createDefault`; shared `resetCircuitState` steps (seal, ID reset, open marks) and `settleElementIds` in finalize; model-catalogue restore. |
| 2026-10-04 | PL_AGA Phase 14: JSON 2.2 — `models` section (export through `ModelDependencies` + `ModelSpecCodec.encode`; import `defineModels` create-only on agent content, editor overwrite otherwise; `RC_SUBCIRCUITS` imports subcircuit entries and their dependencies), the `Scope` element's `scope` property (`JsonScopeCodec`, shared with `scopes`). |
| 2026-12-24 | createFromJson: the pin positions are applied again when the properties changed the names of the first two pins (SP_ELB_02_05) |
| 2026-12-24 | Falstad XML, read only: 01_08 document, 02_07 translation; `isReadOnly` formats. |
| 2026-12-25 | 01_08, 02_07: axes of a 2-D plot; its brightness and colour are named as ignored (task_20261225_074600_examples-and-curves) |
| 2026-12-25 | 02_07: names in expressions of a subcircuit (task_20261225_084800_two-terminal-sources) |
| 2026-12-25 | 01_04, 02_06, 02_08: settings of the elements inside a composite (`parts`) (task_20261225_092700_json-parts) |
| 2026-12-26 | §02_09: the circuit as a SPICE netlist (task_20261226_033709_spice-export) |
| 2026-12-27 | §02_04: SETTING_INVALID also for unknown keys and values of the wrong kind, which were left out in silence |
| 2027-01-01 | 01_04: `bounds` `right`/`bottom` are one past the last pixel; a load no longer grows the box by one pixel (task_20270101_081500_live-failures) |
