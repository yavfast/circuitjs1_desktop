# Todo details: upstream functionality to port

> Details of the rows «Upstream: new functionality» of the [register](_index.md). Status lives in the register.
> **Created:** 2026-12-24 · **Source:** pfalstad/circuitjs1 ([adoption note](../../docs/ext_adoption/pfalstad-circuitjs1.md))

## Common to all records

- **Feasibility:** feasible for every record; none exists here (searched in the code). The full analysis is made at pickup.
- **Source.** «Java» — adapt from `origin/dev`, `src/com/lushprojects/circuitjs1/client/`. «TS» — rewrite from `ts/`. `origin/dev-ts` — not released upstream yet.
- **Size:** S — one or two classes; M — several, with saving and UI; L — base contracts or dozens of elements.
- **Every new element or parameter** needs the text format, JSON in both directions, `EditInfo`, the menu, and a check of the Agent API catalogue.
- **Dump type.** RULE_STRUCT_001 and RULE_NAMING_009 require a unique one. Upstream numbers free here: 431 XNOR, 432 analog multiplexer, 433 bus splitter, 436 ROM — keep them. Battery, gyrator, Norton amplifier and the new wattmeter have none upstream: give them numbers of our own above that range.
- **Old circuits** open and simulate as before: a new parameter defaults to the present behaviour.

## Not filed

- Separate matrices for independent parts: already in the [PL_SLV backlog](../../docs/linear-solver.plan.md#backlog) («Block-triangular form») with its own trigger.
- The digital engine, the mobile interface, the TypeScript and C++ versions, the link element: not recommended, reasons in the adoption note.

## Records

### TD_20261224_093025_import-xml — Read circuits saved by Falstad 4.0 and later

- **Idea:** Open the XML circuits, `?ctz=` links and clipboard contents of falstad.com 4.0+; today only text and JSON are read.
- **Source:** `92f43c46`, `7885e6de` · Java: `XMLDeserializer`, `undumpXml` of about 100 elements
- **Scope / suggested phase:** Architectural, size L — concept addendum → spec → implement
- **Relevant docs:** [C_IOF](../../docs/io-framework.concept.md) · [C_IEU](../../docs/import-export-ui.concept.md)
- **For pickup:**
  - A third `CircuitFormat`, registered in the static block of the registry (RULE_ARCH_004). Reading only; writing XML can follow.
  - Unknown elements are skipped with a warning, as the error-handling rule for importers says. A routed wire becomes plain wires.
  - `TextCircuitImporter.canImport` does not claim text that starts with `<`, so detection is simple.
- **Return trigger:** developer picks it, or the next planning; first of the features: others depend on it.
- **Status note:** done on 2026-12-24 in [task_20261224_210500_import-xml](../tasks/task_20261224_210500_import-xml.md) ([SP_IOF_02_07](../../docs/io-framework.sp.md#SP_IOF_02_07)).

### TD_20261224_093025_xml-examples — New examples and a regression corpus

- **Idea:** Add the 87 new examples of upstream (82 are XML) and run its 466 recorded circuits as solver regression tests.
- **Source:** `ts/public/circuits` in `origin/dev-ts`; `auto-tests/gen` in `origin/master`
- **Scope / suggested phase:** Standard, size M — plan → implement
- **Relevant docs:** [C_IOF](../../docs/io-framework.concept.md) · [C_SIM](../../docs/simulator-engine.concept.md)
- **For pickup:**
  - Some examples need buses or elements that are not here: take the ones that load without warnings.
  - The recorded curves come from another solver build: agree on a tolerance before treating a difference as a defect.
- **Return trigger:** after TD_20261224_093025_import-xml.
- **Status note:** done on 2026-12-25 in [task_20261225_074600_examples-and-curves](../tasks/task_20261225_074600_examples-and-curves.md): 53 examples and 41 recorded circuits. Left: 34 examples, each with the elements it needs (list in the task file); add them with those elements.

### TD_20261225_081500_upstream-example-updates — Examples that upstream has changed

- **Idea:** 38 examples of both programs were changed upstream; take over the changes that make them better.
- **Source:** `2cc39cb5` relays with realistic models (9 circuits), `b2bf3175` audio filters without aliasing (6), `b96f6306` Zener curve without kiloamperes, `a8533190` OTA and UJT speeds and scopes, `55b2a7ed` triode amplifier, `77237451` delta-sigma · `origin/dev-ts`, `ts/public/circuits`
- **Scope / suggested phase:** Standard, size S — implement
- **Relevant docs:** [SP_MEN_02_05](../../docs/menus-actions.sp.md#SP_MEN_02_05)
- **For pickup:**
  - Some live scenarios use these circuits by name: run them after a change.
  - The logarithmic sliders of seven examples came with TD_20261224_093025_slider-options.
- **Return trigger:** developer picks it, or the next planning.
- **Status note:** done on 2026-12-25 in [task_20261225_093000_example-updates](../tasks/task_20261225_093000_example-updates.md): 24 examples updated, 14 left as they are. `cmosinvertercap` waits for TD_20261224_093025_device-models; `alu74181` for a bus splitter and an instruction display.

### TD_20261224_093025_device-models — MOSFET and BJT models

- **Idea:** Named MOSFET models with channel-length modulation and gate capacitances; junction capacitances and transit time for BJTs.
- **Source:** `d2530c56`, `404154af` (`MosfetModel`) · `2b6af2fe`, `b3cd8877` (`TransistorModel`) · Java. `dcba6cac` stores the charge as SPICE does · `origin/dev-ts`
- **Scope / suggested phase:** Architectural, size M — spec → plan → implement
- **Relevant docs:** [C_SHM](../../docs/shared-models.concept.md) · [C_ETR](../../docs/elements-transistors.concept.md)
- **For pickup:**
  - Existing circuits must simulate as before: the new values default to 0.
  - Upstream had to use backward Euler for the MOSFET capacitances (oscillation).
  - RULE_STRUCT_005 (model catalogue) applies.
- **Return trigger:** developer picks it, or the next planning.

### TD_20261224_093025_core-saturation — Saturable cores and inductor resistance

- **Idea:** Saturation current for inductors and transformers; series resistance for inductors.
- **Source:** `1f2bf901`, `f14e009c` · Java
- **Scope / suggested phase:** Standard, size M — spec → implement
- **Relevant docs:** [C_EMG](../../docs/elements-magnetics-transmission.concept.md) · [C_EPS](../../docs/elements-passives.concept.md)
- **For pickup:**
  - Upstream later fixed a saturable transformer that ran away (`origin/dev-ts`): read the later commits of `TransformerElm` too.
- **Return trigger:** developer picks it, or the next planning.

### TD_20261224_093025_source-params — More parameters of sources

- **Idea:** Internal resistance, rise and fall time, high / low time, compliance voltage of current sources.
- **Source:** `9cd9bba5`, `3a6bda65`, `334fc1b7`, `f7156f2f` · Java. Optional: noise slope `f6c2ddb1` · `origin/dev-ts`
- **Scope / suggested phase:** Standard, size M — spec → implement
- **Relevant docs:** [C_ESRC](../../docs/elements-sources.concept.md) · [C_WFM](../../docs/waveforms.concept.md)
- **For pickup:**
  - Do TD_20261224_093025_source-frequency first: it changes the same classes.
  - A shorted source with internal resistance no longer stops the simulation: check the validation messages.
- **Return trigger:** developer picks it, or the next planning.

### TD_20261224_093025_relay-models — Relay models and latching relays

- **Idea:** Named relay models, latching coils (Set / Reset), optional pulldown of open contacts.
- **Source:** `4dbbbab3` (`RelayModel`), `8805404b`, `4bbcbc9d` · Java
- **Scope / suggested phase:** Standard, size M — spec → implement
- **Relevant docs:** [C_EEM](../../docs/elements-electromechanical.concept.md) · [C_SHM](../../docs/shared-models.concept.md)
- **Return trigger:** developer picks it, or the next planning.

### TD_20261224_093025_scr-triac-v2 — SCR and triac that converge

- **Idea:** A model with a smooth transition: an SCR with a load on its cathode does not converge today, and a triac may flip every step.
- **Source:** `453dbc24`, `8004cca0` (`ThyristorSwitch`) · `origin/dev-ts`
- **Scope / suggested phase:** Standard, size M — spec → implement
- **Relevant docs:** [C_EDS](../../docs/elements-diodes-semis.concept.md)
- **For pickup:**
  - Existing circuits keep the old model; the new one is the default for new elements.
  - Evidence here: `SCRElm` (287) switches the resistance between .0105 and 10e5. Medium certainty.
- **Return trigger:** upstream releases it, or the first circuit that fails for this reason.

### TD_20261224_093025_battery — Battery element

- **Idea:** A battery that discharges: Li-ion, lead-acid, NiMH, NiCd, alkaline or an own voltage table.
- **Source:** `2f48efdf` (`BatteryElm`, 425 lines) · Java
- **Scope / suggested phase:** Standard, size M — spec → implement
- **Relevant docs:** [C_ESRC](../../docs/elements-sources.concept.md)
- **Return trigger:** developer picks it, or the next planning.

### TD_20261224_093025_power-meter — Four-terminal wattmeter

- **Idea:** Separate current and voltage terminals; average power over whole cycles.
- **Source:** `453ea411` (`WattmeterTrueElm`), `e0900d53` · Java
- **Scope / suggested phase:** Standard, size S — spec → implement
- **Relevant docs:** [C_EIO](../../docs/elements-io-probes-meters.concept.md)
- **For pickup:**
  - Upstream keeps the old one as "Wattmeter (old)" so that circuits open unchanged.
- **Return trigger:** developer picks it, or the next planning.

### TD_20261224_093025_logic-options — Options of logic elements

- **Idea:** XNOR gate, propagation delay, latch Set / Reset / Enable, 14- and 16-segment decoders, 74139-style outputs, De Morgan symbols, inverted one-shot trigger.
- **Source:** `37f11ade`, `6e953c0e`, `2b4d6e4e`, `0aa56cbb`, `247cf967`, `1ef6c868`, `959e08b9` · Java. `7e419143` · TS
- **Scope / suggested phase:** Standard, size M — spec → implement
- **Relevant docs:** [C_ELC](../../docs/elements-logic-combinational.concept.md) · [C_ELS](../../docs/elements-logic-sequential.concept.md) · [C_ECH](../../docs/elements-chips.concept.md)
- **For pickup:**
  - Do TD_20261224_093025_chip-input-sampling and TD_20261224_093025_state-after-load first.
  - With a propagation delay upstream turns the oscillation detection of gates off.
  - Independent options: split at pickup if needed.
- **Return trigger:** developer picks it, or the next planning.

### TD_20261224_093025_analog-elements — Analog multiplexer, gyrator, Norton amplifier

- **Idea:** Three new analog elements.
- **Source:** `955decc6` (`AnalogMuxElm`), `413763e2` (`GyratorElm`), `651d73f4` (`NortonAmpElm`) · Java
- **Scope / suggested phase:** Standard, size M — spec → implement
- **Relevant docs:** [C_EOA](../../docs/elements-opamps-analog.concept.md)
- **For pickup:**
  - The multiplexer is the most useful one; the other two on request.
- **Return trigger:** developer picks it, or the next planning.

### TD_20261224_093025_two-terminal-sources — Two-terminal controlled sources

- **Idea:** Controlled voltage and current sources with two terminals; expressions read `v(label)`, `i(ammeter)`, `dvdt()`, `didt()`.
- **Source:** `f41771c7`, `db92592c`, `22f4587c`, `873894ad` · TS (`ControlledSourceElm`, `ExprEngine`)
- **Scope / suggested phase:** Architectural, size M — concept addendum → spec → implement
- **Relevant docs:** [C_ESRC](../../docs/elements-sources.concept.md) · [C_EXP](../../docs/expression-engine.concept.md)
- **For pickup:**
  - Names resolve inside the subcircuit they stand in.
  - Do TD_20261224_093025_newton-convergence first.
- **Return trigger:** developer picks it, or the next planning.
- **Status note:** done on 2026-12-25 in [task_20261225_084800_two-terminal-sources](../tasks/task_20261225_084800_two-terminal-sources.md). The operators `&`, `|`, `>>` of upstream expressions are not taken: no circuit uses them.

### TD_20261224_093025_digital-chips — More digital chips

- **Idea:** ROM, counters 74177 and 74192/74193, quad multiplexer 74157/74158.
- **Source:** `81428bd2` (`ROMElm`) · Java. `752723b6` · TS
- **Scope / suggested phase:** Standard, size M — spec → implement
- **Relevant docs:** [C_ECH](../../docs/elements-chips.concept.md) · [C_ELS](../../docs/elements-logic-sequential.concept.md)
- **Return trigger:** a circuit that needs one of them, or an imported XML circuit.

### TD_20261224_093025_scope-export — Export scope data and picture

- **Idea:** Save scope data as CSV and the scope picture as PNG or SVG.
- **Source:** `8053d779`, `cf181a40` · Java
- **Scope / suggested phase:** Standard, size S — spec → implement
- **Relevant docs:** [C_SCP](../../docs/scope-visualization.concept.md) · [C_IEU](../../docs/import-export-ui.concept.md)
- **For pickup:**
  - The desktop build can write to disk directly ([C_FBR](../../docs/browser-file-bridge.concept.md)).
- **Return trigger:** developer picks it, or the next planning.

### TD_20261224_093025_scope-measure — Measuring in the scope

- **Idea:** Drag to read the time and value difference; peak-to-peak; spectrum in dB; phase angle.
- **Source:** `1bb413c4`, `d1771dca`, `79a4fece`, `7d0ffc44` · Java. Optional: charge `8480e2aa`, X/Y with brightness and RGB `e7fd6305`
- **Scope / suggested phase:** Standard, size M — spec → implement
- **Relevant docs:** [C_SCP](../../docs/scope-visualization.concept.md)
- **For pickup:**
  - Do TD_20261224_093025_scope-measurements-fix first: it corrects the values shown.
- **Return trigger:** developer picks it, or the next planning.

### TD_20261224_093025_wire-auto-split — Wires split by themselves

- **Idea:** A wire splits when another wire or an element lead is connected to its middle.
- **Source:** `b8f13895`, `fc6c83b8`, `28b596d9` · Java. When a whole element is dropped: `3fe0a4c4` · TS
- **Scope / suggested phase:** Standard, size M — spec → implement
- **Relevant docs:** [C_EDI](../../docs/canvas-editor.concept.md) · [C_NET](../../docs/netlist-graph.concept.md)
- **For pickup:**
  - One edit must stay one undo step.
  - Agent edits: decide whether `applyEdits` splits wires too; the agent reports by element ID.
- **Return trigger:** developer picks it, or the next planning.

### TD_20261224_093025_net-highlight — Highlight a whole net

- **Idea:** Shift over a wire highlights everything on the same net.
- **Source:** `2b7e9928` · Java
- **Scope / suggested phase:** Standard, size S — spec → implement
- **Relevant docs:** [C_EDI](../../docs/canvas-editor.concept.md) · [C_NET](../../docs/netlist-graph.concept.md)
- **For pickup:**
  - `agent/Connectivity` already finds nets: reuse it if the layers allow.
- **Return trigger:** developer picks it, or the next planning.

### TD_20261224_093025_command-palette — Command palette

- **Idea:** One search over elements, menu commands and examples, instead of "Find Component".
- **Source:** `51b2157a` (`CommandPalette`, `CommandPaletteRegistry`, 750 lines) · Java. A search field in the menu bar: `421bf16e` · TS
- **Scope / suggested phase:** Standard, size M — spec → implement
- **Relevant docs:** [C_DSP](../../docs/dialog-specialized.concept.md) · [C_MEN](../../docs/menus-actions.concept.md)
- **For pickup:**
  - Replaces `SearchDialog` and closes its [PL_DSP backlog](../../docs/dialog-specialized.plan.md#backlog) item #11.
- **Return trigger:** developer picks it, or the next planning.

### TD_20261224_093025_rotate-mirror — Rotate and mirror

- **Idea:** Rotate by 90° in both directions and mirror, instead of Flip X / Y / XY.
- **Source:** `49fd1de1`, `0041d4dd` · Java
- **Scope / suggested phase:** Standard, size S — spec → implement
- **Relevant docs:** [C_EDI](../../docs/canvas-editor.concept.md) · [C_MEN](../../docs/menus-actions.concept.md)
- **For pickup:**
  - Do TD_20261224_093025_flip-geometry first.
- **Return trigger:** developer picks it, or the next planning.

### TD_20261224_093025_toolbar-drag — Drag elements from the toolbar

- **Idea:** Drag an icon from the toolbar onto the circuit.
- **Source:** `af4d52e0` · Java
- **Scope / suggested phase:** Standard, size S — spec → implement
- **Relevant docs:** [C_EDI](../../docs/canvas-editor.concept.md) · [C_LUW](../../docs/legacy-ui-wrappers.concept.md)
- **Return trigger:** developer picks it, or the next planning.

### TD_20261224_093025_shortcut-keys — More keys for shortcuts

- **Idea:** F1–F12, Ctrl, Alt, Home and others in the shortcut dialog; a key that toggles a switch in the circuit.
- **Source:** `c8b6cce3`, `0ec66348`, `c5989e1c` · Java
- **Scope / suggested phase:** Standard, size S — spec → implement
- **Relevant docs:** [C_MEN](../../docs/menus-actions.concept.md) · [C_DSP](../../docs/dialog-specialized.concept.md) · [C_ESW](../../docs/elements-switches.concept.md)
- **For pickup:**
  - `shortcuts[]` holds ASCII only, see the [PL_MEN backlog](../../docs/menus-actions.plan.md#backlog); saved shortcuts must keep working.
- **Return trigger:** developer picks it, or the next planning.

### TD_20261224_093025_slider-options — Logarithmic sliders, steps, linked pots

- **Idea:** Logarithmic scale and step of sliders; potentiometers that turn together.
- **Source:** `4a310daa`, `7a65d03f`, `6da2903c` · Java
- **Scope / suggested phase:** Standard, size M — spec → implement
- **Relevant docs:** [C_ADJ](../../docs/adjustable-sliders.concept.md) · [C_EPS](../../docs/elements-passives.concept.md)
- **For pickup:**
  - The slider record of the text format gets new fields: keep old files readable.
- **Return trigger:** developer picks it, or the next planning.

### TD_20261224_093025_auto-dc — DC operating point on Reset

- **Idea:** A per-circuit option that finds the DC operating point after every Reset.
- **Source:** `cae5a70f` · Java
- **Scope / suggested phase:** Standard, size S — spec → implement
- **Relevant docs:** [C_SIM](../../docs/simulator-engine.concept.md) · [C_DOC](../../docs/document-model.concept.md)
- **For pickup:**
  - The option belongs to the document, not to the session (RULE_ARCH_006).
  - Decide what an agent run with `reset: true` does.
- **Return trigger:** developer picks it, or the next planning.

### TD_20261224_093025_text-and-shapes — Text, value labels and shapes

- **Idea:** Multi-line text and its colour, size of value labels, the Ω sign; colour, line style, fill and arrows of boxes and lines.
- **Source:** `bbabf4b0`, `e6293994`, `c0d39b90`, `ceb43618` · Java. `bed5f27a` (`ShapeElm`) · TS
- **Scope / suggested phase:** Standard, size M — spec → implement
- **Relevant docs:** [C_EGR](../../docs/elements-graphic-overlay.concept.md)
- **For pickup:**
  - Text and value labels first, shapes as a second step.
- **Return trigger:** developer picks it, or the next planning.

### TD_20261224_093025_selection-tools — Selection tools

- **Idea:** Shift-click adds and removes one element; Duplicate Multiple; drag posts to stretch a part of the circuit.
- **Source:** `7426d3b9` · TS. `89b32f72`, `9597e300` · `origin/dev-ts`
- **Scope / suggested phase:** Standard, size M — spec → implement
- **Relevant docs:** [C_EDI](../../docs/canvas-editor.concept.md)
- **For pickup:**
  - Do TD_20261224_093025_drag-and-selection first.
- **Return trigger:** developer picks it, or the next planning.

### TD_20261224_093025_subcircuit-view — Look inside a running subcircuit

- **Idea:** Double-click opens a subcircuit with live voltages and currents; its source circuit is saved with the model and can be edited; own logic voltage per instance.
- **Source:** `f53fba87`, `d2f24634`, `ab380214`, `00f32d4d` · Java (`SubcircuitBar`)
- **Scope / suggested phase:** Architectural, size L — concept → spec → plan → implement
- **Relevant docs:** [C_ELB](../../docs/element-base.concept.md) · [C_SHM](../../docs/shared-models.concept.md) · [C_DOC](../../docs/document-model.concept.md)
- **For pickup:**
  - Fork: a view inside the same tab, as upstream does, or a tab of its own, which fits the documents of this project better.
  - Do TD_20261224_093025_models-overwritten and TD_20261224_093025_subcircuit-inner first.
- **Return trigger:** developer picks it, or the next planning.

### TD_20261226_095000_subcircuit-scopes — Scopes and the logic voltage of a subcircuit's inside

- **Idea:** A scope on a part seen with "Look Inside"; one row in the dialog of a subcircuit that sets the high logic voltage of all its gates and chips.
- **Source:** the logic voltage: `00f32d4d` · Java (`setHighVoltage`). The scopes: left out of task_20261226_092659_subcircuit-view.
- **Scope / suggested phase:** Standard, size M — spec → implement
- **Relevant docs:** [SP_EDI_02_14](../../docs/canvas-editor.sp.md#SP_EDI_02_14) · [SP_ELB_02_08](../../docs/element-base.sp.md#SP_ELB_02_08)
- **For pickup:**
  - The parts' settings are saved with the instance already, so the voltage needs no new field.
  - A saved scope names its element by its number in the circuit; a part has none.
- **Return trigger:** a request, or the next planning.

### TD_20261224_093025_model-scopes — Models of the circuit, the session, or kept

- **Idea:** A model belongs to one circuit, to the session, or is kept for good; an opened circuit cannot replace the user's own models. Then a manager for all model types.
- **Source:** `ab380214` · Java. Manager: `51a90c15` (`ModelRegistry`, `ModelManagerDialog`) · TS. Later: pin layouts `cc4d735f` · TS
- **Scope / suggested phase:** Architectural, size L — concept → spec → plan → implement
- **Relevant docs:** [C_SHM](../../docs/shared-models.concept.md) · [C_DOC](../../docs/document-model.concept.md)
- **For pickup:**
  - Done 2026-12-24 (task_20261224_093730_models-overwritten): a loaded model belongs to its circuit (`CircuitModels`), the session keeps built-in, stored and user-made ones; subcircuits are stored with the models they use. Left: the manager for all model types, moving a model between circuit and session, storing models other than subcircuits.
- **Return trigger:** developer picks it, or a user misses a model that came with another tab's file.

### TD_20261224_093025_spice-export — Export to SPICE

- **Idea:** Write a netlist for ngspice and LTspice.
- **Source:** `d49acb2e` (`SpiceExporter`, about 2300 lines) · TS
- **Scope / suggested phase:** Architectural, size L — concept → spec → plan → implement
- **Relevant docs:** [C_IOF](../../docs/io-framework.concept.md) · [C_IEU](../../docs/import-export-ui.concept.md) · [C_AGA](../../docs/agent-api.concept.md)
- **For pickup:**
  - Start with the basic set: R, C, L, sources, diodes, BJT, MOSFET, op-amp, subcircuits.
  - An agent operation that returns the netlist would let an agent check a result against ngspice.
  - TD_20261224_093025_device-models gives better `.model` cards but is not required.
- **Return trigger:** developer picks it, or the next planning.

### TD_20261224_093025_kicad-export — Export to KiCad

- **Idea:** Write a KiCad 9 schematic.
- **Source:** `100b0ecd` (`KicadExporter`, `KicadSymbols`, about 2800 lines) · TS
- **Scope / suggested phase:** Architectural, size L — concept → spec → plan → implement
- **Relevant docs:** [C_IOF](../../docs/io-framework.concept.md) · [C_IEU](../../docs/import-export-ui.concept.md)
- **Return trigger:** the developer asks for it. Put off on 2026-12-26: «Експорт можна поки відкласти».

### TD_20261224_093025_extra-locales — Finnish and Korean

- **Idea:** Two more interface languages.
- **Source:** `7d9e858d`, `79c3ec9f` · Java
- **Scope / suggested phase:** Trivial, size S — implement
- **Relevant docs:** [C_UTL](../../docs/util-locale-log.concept.md)
- **For pickup:**
  - The strings of this fork are missing there: they will show in English.
- **Return trigger:** a request for one of them.

### TD_20261224_093025_buses — Buses

- **Idea:** One wire that carries several bits, chips with bus pins, splitter, bus input, transceiver, instruction display.
- **Source:** `477f0081`, `97f68bbe`, `b02e45d4` · Java
- **Scope / suggested phase:** Architectural, size L — concept → spec → plan → implement
- **Relevant docs:** [C_NET](../../docs/netlist-graph.concept.md) · [C_ELB](../../docs/element-base.concept.md) · [C_ECH](../../docs/elements-chips.concept.md)
- **For pickup:**
  - Changes the base contract "one post is one node, found by its (x, y)": 96 files use posts here, 30 classes extend `ChipElm`.
  - Arguments: [adoption note](../../docs/ext_adoption/pfalstad-circuitjs1.md).
- **Return trigger:** a large digital circuit that needs them, or the TD4 examples.

### TD_20261224_093025_routed-wires — Routed wires

- **Idea:** Wires that go around elements and re-route when something moves.
- **Source:** `c7bca158` (`RoutedWireElm`, `WireRouter`, `WireConverter`, about 1500 lines) · Java; router fixes until 2026-11 · TS
- **Scope / suggested phase:** Architectural, size L — concept → spec → plan → implement
- **Relevant docs:** [C_EDI](../../docs/canvas-editor.concept.md) · [C_NET](../../docs/netlist-graph.concept.md) · [C_AGA](../../docs/agent-api.concept.md)
- **For pickup:**
  - A wire here is a segment between two points; the editor and the layout check of the Agent API rely on it.
- **Return trigger:** after TD_20261224_093025_wire-auto-split, or developer picks it.

### TD_20261224_093025_upstream-refresh — Look at upstream again

- **Idea:** Repeat the comparison when upstream releases what is only in its development branch: dark theme, IGBT, scope dragging, 74259 / 74194 / 7485.
- **Source:** `/dev-flow adopt` over `602b43ac..origin/master`; `e844ba0d`, `9a7f5b53`, `62920a26`, `b23e8279`, `4ee01cb2`, `e0f05554`
- **Scope / suggested phase:** Standard, size S — adopt
- **For pickup:**
  - The property panel that does not block the circuit (`50eeca27`) also belongs to that look: it changes the dialog routing.
- **Return trigger:** upstream merges `dev-ts` into `master`, or 2027-03-31.
