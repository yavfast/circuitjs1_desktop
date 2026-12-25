<!-- Instantiated from the dev-flow todo_index template; relative links below resolve from this directory. -->

# Todos Register

This directory holds **deferred work captured by `/dev-flow todo`**: ideas the project might do later, each filed with the documentation it touches, a feasibility verdict, and a return trigger. A todo lives here only when **no owning plan exists** for the area. When a plan exists, the item goes in that plan's `## Backlog` section instead.

A todo is *deferred*, not committed work. Execution happens later via `/dev-flow do <description>`, which **re-runs a full analysis** (the entry below is a head-start, not a trusted final verdict, because context drifts) and marks the entry `promoted`. The `audit` phase grooms this register.

## Conventions

- **ID:** `TD_<YYYYMMDD_HHMMSS>_<slug>`. Immutable once assigned.
- **Status:** `candidate` → `promoted` / `dropped`; `queued` / `contested` → `promoted` / `dropped` only explicitly, with a reason.
- **Return trigger:** every entry names a date, event, task completion, file-change, or revisit cadence. No triggerless "later".
- **Heavy notes** go to a sibling `<ID>.md`; keep the index entry compact.

## Register

| ID | Description | Scope | Phase | Trigger | Status |
|----|-------------|-------|-------|---------|--------|
| [TD_20261005_145712_forced-run](#td_20261005_145712_forced-run--run-for-a-set-time) | User command: run the simulation as fast as possible for a set span (e.g. 100 ms) to skip start-up transients | Standard | concept addendum → spec → implement | `task_E_AGT` closed 2026-12-23 — due; or on developer request | promoted — task_20261223_140900_run-for (was candidate) |
| [TD_20261005_155200_cappar-retry-limit](#td_20261005_155200_cappar-retry-limit--cappartxt-warns-at-analysis) | **Verify first:** example `cappar.txt` warns "Failed to analyze circuit (retry limit)" and needs > 1.5 s wall clock for 1 ms | Trivial–Standard | fix | next validation / FindPathInfo change, or the next example-corpus sweep | promoted — [task_20261224_194100_validation-messages](../tasks/task_20261224_194100_validation-messages.md) (done) |
| [TD_20261005_220500_run-rng-determinism](#td_20261005_220500_run-rng-determinism--latches-settle-at-random-in-reset-runs) | Reset runs of latch examples (edgedff, jkff, cc2imp, delta-pwm, …) differ between runs: oscillating gates/op-amps draw from the unseeded `RandomUtils`; SP_AGA states runs deterministic "noise sources excepted" | Standard | spec decision → fix | the next change to `RandomUtils`/`GateElm`/`OpAmpElm`, or a sweep/Monte Carlo concept | candidate |
| [TD_20261223_140124_agent-manual-checks](#td_20261223_140124_agent-manual-checks--owed-manual-checks-of-the-agent-api-and-mcp-work) | Run the manual checks of the agent API / MCP work that nobody has observed (devmode UI, relays and controlled sources, packaged app, LAN agent, Claude Desktop), then fix what they find | Standard | verify → fix | before the next packaged release or before the stepping code changes ("Run for…"), or on developer request | candidate |
| [TD_20261223_153334_nwjs-update](#td_20261223_153334_nwjs-update--update-nwjs) | Update NW.js from 0.64.1-mod1 (Chromium 101, 2022) to the current official build | Standard | spec → implement | the developer's decision on the spike, or before the next packaged release | promoted — task_20261223_225300_nwjs-update (was candidate) |
| [TD_20261223_153334_save-to-open-file](#td_20261223_153334_save-to-open-file--save-writes-to-the-open-file) | **Data loss:** Save of an opened file does not write to it: it starts a download and marks the document saved at once | Standard | fix | next; independent of the runtime update | promoted — task_20261223_160427_save-to-open-file (was candidate) |
| [TD_20261223_160427_agent-json-old-led](#td_20261223_160427_agent-json-old-led--agent-import-rejects-exported-old-leds) | The agent's `importCircuit` rejects the app's own JSON export of circuits with the model `old-default-led` | Trivial–Standard | fix | the next change to agent import or model names | promoted — [task_20261225_100000_dialog-tab-and-old-led](../tasks/task_20261225_100000_dialog-tab-and-old-led.md) (done) |
| [TD_20261224_084500_history-gaps](#td_20261224_084500_history-gaps--edits-without-a-history-step) | A slider, a switch and scope properties change the circuit without a history step; a cancelled dialog leaves an empty one; scope properties do not set the modified mark | Trivial–Standard | improve | a user report, or the next change to the editor history | candidate |
| [TD_20261224_145600_history-marks-order](#td_20261224_145600_history-marks-order--a-live-scenario-depends-on-the-ones-before-it) | The live scenario `history_marks` fails its check `emptyUndoNotModified` in a full run and passes alone: it undoes 20 steps at most, earlier scenarios leave more | Trivial | fix | the next change to `tests/live/harness.mjs` near the history scenarios | candidate |
| [TD_20261223_225629_mcp-sdk-advisories](#td_20261223_225629_mcp-sdk-advisories--update-the-mcp-sdk) | `npm audit` reports advisories for `@modelcontextprotocol/sdk` 1.31.0 and `zod` 4.6.5, both bundled into the in-app MCP server | Trivial–Standard | fix | the next change to `mcp/`, or before the next packaged release | promoted — task_20261224_083700_history-and-modified (was candidate) |
| [TD_20261223_231700_edit-history-and-modified](#td_20261223_231700_edit-history-and-modified--undo-and-the-modified-mark) | After drawing an element the first Undo changes nothing; a value changed by a slider does not mark the circuit as modified; an unsaved circuit without a file is restored as unmodified | Trivial–Standard | fix | next; before the next packaged release | promoted — task_20261224_083700_history-and-modified (was candidate) |
| [TD_20261223_193746_panel-positions](#td_20261223_193746_panel-positions--panels-open-over-the-menu) | After a restart the "Adjustable Sliders" panel covers the menu, the toolbar and the tabs; "Run for..." opens there too; the window title loses the circuit name; the progress line can be cut off | Trivial–Standard | fix | next; before the next packaged release | promoted — task_20261223_195200_print-and-panels (was candidate) |

### Upstream: fixes

Defects that pfalstad/circuitjs1 fixed after our base version and two regressions of this fork. Found by reading code, not reproduced. Details: [upstream-fixes.md](upstream-fixes.md). All: Standard, phase `fix`. They are kept here and not in the plan backlogs because most records cross several plans.

| ID | Description | Wave | Trigger | Status |
|----|-------------|------|---------|--------|
| [TD_20261224_093025_models-overwritten](upstream-fixes.md#td_20261224_093025_models-overwritten--models-are-replaced-or-lost-without-a-word) | **Data loss:** pasting, opening or creating a model with an existing name silently replaces the one in use; a missing or damaged subcircuit model is dropped | 1 | next; before the next packaged release | promoted — [task_20261224_093730_models-overwritten](../tasks/task_20261224_093730_models-overwritten.md) |
| TD_20261224_101500_missing-subcircuit-model | A circuit whose subcircuit definition is missing loses that element on opening; keep it as a placeholder with its name and state, as upstream `10df8473` does. Since SP_FBR_02_05 Save asks before it overwrites such a file, so nothing is lost unasked. `CustomCompositeElm.updateModels` returns with no model and `setPoints` fails | Standard · M | fix | the next change to `CustomCompositeElm`, or a user report | promoted — [task_20261225_101200_missing-subcircuit](../tasks/task_20261225_101200_missing-subcircuit.md) (done) |
| TD_20261225_104000_inner-pin-count | A subcircuit whose inner subcircuit has fewer pins than the outer definition connects stops the simulation with an exception, for example after the inner one was replaced by another definition of its name. Reproduced in the review of task_20261225_101200_missing-subcircuit, older than it. Start at `CompositeElm.connectParts`: a link to a pin the part does not have | Trivial–Standard · S | fix | a user report, or the next change to `CompositeElm` | promoted — [task_20261225_104500_inner-pin-count](../tasks/task_20261225_104500_inner-pin-count.md) (done) |
| TD_20261225_110500_instance-settings-reset | **Loses settings:** OK in any model dialog (diode, transistor, custom logic, subcircuit) and "Import subcircuits only" return every subcircuit instance to the settings of its definition: 2000 Ohm and a closed switch of the instance became 1000 Ohm and open after a change of an unrelated diode model, without a message. Reproduced in the review of task_20261225_104500_inner-pin-count, older than it. `CustomCompositeElm.updateModels()` builds the parts from the definition; keep the instance's own settings while its parts are the same | Standard · S | fix | next; before the next packaged release | candidate |
| TD_20261224_160500_dialog-other-tab | OK in an element dialog while another tab is active changes the right element but marks the other tab as changed and analyses that one; `EditDialog.applyRows` calls `setUnsavedChanges`, `needAnalyze` and looks for the slider in the active document, not in its own `document`. The dialog is modal, so only the agent API can switch tabs then. Found in review of task_20261224_153357 | Trivial · S | fix | the next change to `EditDialog` or to `BaseCirSim.needAnalyze` | promoted — [task_20261225_100000_dialog-tab-and-old-led](../tasks/task_20261225_100000_dialog-tab-and-old-led.md) (done) |
| [TD_20261224_093025_chip-input-sampling](upstream-fixes.md#td_20261224_093025_chip-input-sampling--chips-read-their-inputs-on-every-newton-iteration) | A counter or flip-flop can catch an intermediate value in a circuit with nonlinear elements and count twice or latch wrong data | 1 | next; before the next packaged release | promoted — [task_20261224_104626_chip-input-sampling](../tasks/task_20261224_104626_chip-input-sampling.md) (done) |
| [TD_20261224_093025_newton-convergence](upstream-fixes.md#td_20261224_093025_newton-convergence--wrong-convergence-of-controlled-sources-triodes-and-transistors) | CCVS and CCCS accept a solution too early and give a wrong output; a triode iterates with swapped slopes; one slow part disturbs unrelated transistors | 1 | next; before the next packaged release | promoted — [task_20261224_111329_newton-convergence](../tasks/task_20261224_111329_newton-convergence.md) (done) |
| [TD_20261224_093025_state-after-load](upstream-fixes.md#td_20261224_093025_state-after-load--saved-state-is-lost-or-misread-after-load-and-undo) | Latches and shift registers clock in wrong data right after a load; MOSFET memory cells, gates and transistors lose their saved state. Undo is affected too | 1 | next; before the next packaged release | promoted — [task_20261224_121000_state-after-load](../tasks/task_20261224_121000_state-after-load.md) (done) |
| TD_20261224_123500_json-small-parts | **Loses connections:** a small gate or op-amp comes back from JSON with the large pin spacing, so its inputs move by a grid step off their wires (`dram.txt`: gate inputs 280,80 / 280,64 → 280,88 / 280,56). Reproduced. `FLAG_SMALL` is restored, but `GateElm.applyJsonProperties` and `OpAmpElm.applyJsonProperties` do not call `setSize`, as `ChipElm` does. Part of the `roundtrip` failures (`geomChanged`: 16) | Trivial–Standard · S | fix | next; before the next packaged release | promoted — [task_20261224_133457_json-small-parts](../tasks/task_20261224_133457_json-small-parts.md) (done) |
| TD_20261225_093000_json-subcircuit-state | **Loses state:** JSON does not keep the state of the parts of a subcircuit instance: an inner switch open in the instance and closed in the model comes back closed (`sw 0\s1\sfalse` → `sw 0\s0\sfalse` after text → JSON → text). Seen by the review of task_20261225_084800_two-terminal-sources, older than it; the text format keeps it. Start at `CompositeElm.getJsonState` and `SwitchElm` | Trivial–Standard | fix | the next change to JSON of elements | promoted — [task_20261225_092700_json-parts](../tasks/task_20261225_092700_json-parts.md) (done) |
| TD_20261224_123500_unsaved-state | State no format keeps: the position of a sequence generator (text and Undo start it from the first bit), the output of inverters and of chips without state (a false level for one step after a text load can overwrite a memory cell of discrete transistors), which outputs of a tri-state custom logic chip were off. Read and partly reproduced in task_20261224_121000_state-after-load | Standard · S–M | fix | a user report, or the next change of the text format | candidate |
| [TD_20261224_093025_source-frequency](upstream-fixes.md#td_20261224_093025_source-frequency--changing-the-frequency-makes-the-waveform-jump) | **Regression of this fork:** a frequency change used to keep the waveform continuous and to limit the frequency by the time step; both were lost in the waveform refactoring | 1 | next; before the next packaged release | promoted — [task_20261224_132307_source-frequency](../tasks/task_20261224_132307_source-frequency.md) (done) |
| [TD_20261224_093025_render-freeze](upstream-fixes.md#td_20261224_093025_render-freeze--one-failing-element-freezes-the-canvas) | If an element throws while drawing, later repaints never run, even after the cause is gone | 1 | next; before the next packaged release | promoted — [task_20261224_141900_render-freeze](../tasks/task_20261224_141900_render-freeze.md) (done) |
| [TD_20261224_093025_subcircuit-inner](upstream-fixes.md#td_20261224_093025_subcircuit-inner--subcircuits-with-some-elements-fail) | A subcircuit with a DPDT or cross switch, or a gate with Schmitt inputs, ends in an exception; two pins on one inner node are refused | 2 | after the first wave of fixes, or the next change to `CompositeElm` | promoted — [task_20261224_144800_subcircuit-inner](../tasks/task_20261224_144800_subcircuit-inner.md) (done) |
| [TD_20261224_093025_drag-and-selection](upstream-fixes.md#td_20261224_093025_drag-and-selection--dragging-and-selecting-picks-the-wrong-elements) | Right-click drops a multi-selection on Windows; a drag stays active outside the canvas; Drag Row picks up elements on its way | 2 | after the first wave of fixes, or the next change to `CircuitEditor` | promoted — [task_20261224_151300_drag-and-selection](../tasks/task_20261224_151300_drag-and-selection.md) (done) |
| [TD_20261224_093025_edit-dialog-input](upstream-fixes.md#td_20261224_093025_edit-dialog-input--dialogs-drop-what-the-user-typed) | `4.416e-8` and out-of-range values are ignored without a message; "rms" is wrong for square and triangle waves; one MOSFET checkbox changes another | 2 | after the first wave of fixes, or the next change to `EditDialog` | promoted — [task_20261224_153357_edit-dialog-input](../tasks/task_20261224_153357_edit-dialog-input.md) (done) |
| [TD_20261224_093025_element-defects](upstream-fixes.md#td_20261224_093025_element-defects--small-defects-of-single-elements) | Eleven independent defects: SRAM level, DPDT poles, motor currents, optocoupler model, LED array, displays, data input | 2 | after the first wave of fixes, or the next change to one of the elements | promoted — [task_20261224_161000_element-defects](../tasks/task_20261224_161000_element-defects.md) (done) |
| [TD_20261224_093025_meters-time](upstream-fixes.md#td_20261224_093025_meters-time--meters-measure-by-the-clock-of-the-computer) | Voltmeter and test point take frequency and pulse width from wall-clock time, so the readings depend on the simulation speed | 2 | after the first wave of fixes, or the next change to `ProbeElm` / `TestPointElm` | promoted — [task_20261224_163000_meters-time](../tasks/task_20261224_163000_meters-time.md) (done) |
| [TD_20261224_093025_scope-measurements-fix](upstream-fixes.md#td_20261224_093025_scope-measurements-fix--scope-readings-are-wrong) | Combined scopes label the wrong plot and miscompute RMS and duty cycle; the frequency flickers; the spectrum shows false components; SCR and relay current reads 0 | 2 | after the first wave of fixes, or the next change to `Scope` | promoted — [task_20261224_165700_scope-measurements](../tasks/task_20261224_165700_scope-measurements.md) (done) |
| [TD_20261224_093025_stop-trigger](upstream-fixes.md#td_20261224_093025_stop-trigger--the-stop-trigger-fires-at-once) | It stops the simulation on the first step after a load, a Reset or a restart when its condition already holds | 2 | after the first wave of fixes, or a user report | promoted — [task_20261224_174300_stop-trigger](../tasks/task_20261224_174300_stop-trigger.md) (done) |
| [TD_20261224_093025_flip-geometry](upstream-fixes.md#td_20261224_093025_flip-geometry--flipping-and-dragging-draw-some-elements-wrong) | A flipped JFET keeps its old terminals; linked SPDT switches go out of step after a flip; a triode dragged to the left is upside down | 3 | the next change to these elements, or a user report | promoted — [task_20261224_175200_flip-geometry](../tasks/task_20261224_175200_flip-geometry.md) (done) |
| [TD_20261224_093025_scope-display-fix](upstream-fixes.md#td_20261224_093025_scope-display-fix--the-scope-picture-is-wrong-or-lost) | X/Y scopes keep the old height and lose their scale on reload; "Show Scale" and "Save as Default" do not do what they say | 3 | the next change to `Scope`, or a user report | promoted — [task_20261224_183200_scope-display](../tasks/task_20261224_183200_scope-display.md) (done) |
| [TD_20261224_093025_wheel-and-zoom](upstream-fixes.md#td_20261224_093025_wheel-and-zoom--the-mouse-wheel-acts-on-the-wrong-thing) | The wheel over a scope zooms the circuit or changes a component value; the view jitters at the zoom limits | 3 | the next change to the wheel or zoom code, or a user report | promoted — [task_20261224_185500_wheel-and-zoom](../tasks/task_20261224_185500_wheel-and-zoom.md) (done) |
| [TD_20261224_093025_export-and-bounds](upstream-fixes.md#td_20261224_093025_export-and-bounds--images-and-prints-cut-the-circuit) | Chips and subcircuits are cut off in PNG, SVG and print; a very large circuit gives an empty image; a tall one prints on several pages | 3 | the next change to image export or print, or a user report | promoted — [task_20261224_192000_export-and-bounds](../tasks/task_20261224_192000_export-and-bounds.md) (done) |
| [TD_20261224_093025_validation-messages](upstream-fixes.md#td_20261224_093025_validation-messages--wiring-errors-do-not-name-the-cause) | An output wired to ground, a switch in a loop or two joined logic inputs give "Singular matrix!" or nothing; wire loops show arbitrary currents | 3 | the next change to validation / `FindPathInfo` | promoted — [task_20261224_194100_validation-messages](../tasks/task_20261224_194100_validation-messages.md) (done) |

### Upstream: new functionality

Functions of pfalstad/circuitjs1 that are missing here. Details, sources and dependencies: [upstream-features.md](upstream-features.md).

| ID | Description | Scope · size | Phase | Trigger | Status |
|----|-------------|--------------|-------|---------|--------|
| [TD_20261224_093025_import-xml](upstream-features.md#td_20261224_093025_import-xml--read-circuits-saved-by-falstad-40-and-later) | Open the XML circuits, `?ctz=` links and clipboard contents of falstad.com 4.0+; today only text and JSON are read | Architectural · L | concept addendum → spec → implement | developer picks it, or the next planning; first of the features: others depend on it | promoted — [task_20261224_210500_import-xml](../tasks/task_20261224_210500_import-xml.md) (done) |
| [TD_20261224_093025_xml-examples](upstream-features.md#td_20261224_093025_xml-examples--new-examples-and-a-regression-corpus) | Add the 87 new examples of upstream (82 are XML) and run its 466 recorded circuits as solver regression tests | Standard · M | plan → implement | after TD_20261224_093025_import-xml | promoted — [task_20261225_074600_examples-and-curves](../tasks/task_20261225_074600_examples-and-curves.md) (done) |
| [TD_20261225_081500_upstream-example-updates](upstream-features.md#td_20261225_081500_upstream-example-updates--examples-that-upstream-has-changed) | Take over the upstream changes of 38 examples both programs have (relays, audio filters, Zener curve) | Standard · S | implement | developer picks it, or the next planning | promoted — [task_20261225_093000_example-updates](../tasks/task_20261225_093000_example-updates.md) (done) |
| [TD_20261224_093025_device-models](upstream-features.md#td_20261224_093025_device-models--mosfet-and-bjt-models) | Named MOSFET models with channel-length modulation and gate capacitances; junction capacitances and transit time for BJTs | Architectural · M | spec → plan → implement | developer picks it, or the next planning | candidate |
| [TD_20261224_093025_core-saturation](upstream-features.md#td_20261224_093025_core-saturation--saturable-cores-and-inductor-resistance) | Saturation current for inductors and transformers; series resistance for inductors | Standard · M | spec → implement | developer picks it, or the next planning | candidate |
| [TD_20261224_093025_source-params](upstream-features.md#td_20261224_093025_source-params--more-parameters-of-sources) | Internal resistance, rise and fall time, high / low time, compliance voltage of current sources | Standard · M | spec → implement | developer picks it, or the next planning | candidate |
| [TD_20261224_093025_relay-models](upstream-features.md#td_20261224_093025_relay-models--relay-models-and-latching-relays) | Named relay models, latching coils (Set / Reset), optional pulldown of open contacts | Standard · M | spec → implement | developer picks it, or the next planning | candidate |
| [TD_20261224_093025_scr-triac-v2](upstream-features.md#td_20261224_093025_scr-triac-v2--scr-and-triac-that-converge) | A model with a smooth transition: an SCR with a load on its cathode does not converge today, and a triac may flip every step | Standard · M | spec → implement | upstream releases it, or the first circuit that fails for this reason | candidate |
| [TD_20261224_093025_battery](upstream-features.md#td_20261224_093025_battery--battery-element) | A battery that discharges: Li-ion, lead-acid, NiMH, NiCd, alkaline or an own voltage table | Standard · M | spec → implement | developer picks it, or the next planning | candidate |
| [TD_20261224_093025_power-meter](upstream-features.md#td_20261224_093025_power-meter--four-terminal-wattmeter) | Separate current and voltage terminals; average power over whole cycles | Standard · S | spec → implement | developer picks it, or the next planning | candidate |
| [TD_20261224_093025_logic-options](upstream-features.md#td_20261224_093025_logic-options--options-of-logic-elements) | XNOR gate, propagation delay, latch Set / Reset / Enable, 14- and 16-segment decoders, 74139-style outputs, De Morgan symbols, inverted one-shot trigger | Standard · M | spec → implement | developer picks it, or the next planning | candidate |
| [TD_20261224_093025_analog-elements](upstream-features.md#td_20261224_093025_analog-elements--analog-multiplexer-gyrator-norton-amplifier) | Three new analog elements | Standard · M | spec → implement | developer picks it, or the next planning | candidate |
| [TD_20261224_093025_two-terminal-sources](upstream-features.md#td_20261224_093025_two-terminal-sources--two-terminal-controlled-sources) | Controlled voltage and current sources with two terminals; expressions read `v(label)`, `i(ammeter)`, `dvdt()`, `didt()` | Architectural · M | concept addendum → spec → implement | developer picks it, or the next planning | promoted — [task_20261225_084800_two-terminal-sources](../tasks/task_20261225_084800_two-terminal-sources.md) (done) |
| [TD_20261224_093025_digital-chips](upstream-features.md#td_20261224_093025_digital-chips--more-digital-chips) | ROM, counters 74177 and 74192/74193, quad multiplexer 74157/74158 | Standard · M | spec → implement | a circuit that needs one of them, or an imported XML circuit | candidate |
| [TD_20261224_093025_scope-export](upstream-features.md#td_20261224_093025_scope-export--export-scope-data-and-picture) | Save scope data as CSV and the scope picture as PNG or SVG | Standard · S | spec → implement | developer picks it, or the next planning | candidate |
| [TD_20261224_093025_scope-measure](upstream-features.md#td_20261224_093025_scope-measure--measuring-in-the-scope) | Drag to read the time and value difference; peak-to-peak; spectrum in dB; phase angle | Standard · M | spec → implement | developer picks it, or the next planning | candidate |
| [TD_20261224_093025_wire-auto-split](upstream-features.md#td_20261224_093025_wire-auto-split--wires-split-by-themselves) | A wire splits when another wire or an element lead is connected to its middle | Standard · M | spec → implement | developer picks it, or the next planning | candidate |
| [TD_20261224_093025_net-highlight](upstream-features.md#td_20261224_093025_net-highlight--highlight-a-whole-net) | Shift over a wire highlights everything on the same net | Standard · S | spec → implement | developer picks it, or the next planning | candidate |
| [TD_20261224_093025_command-palette](upstream-features.md#td_20261224_093025_command-palette--command-palette) | One search over elements, menu commands and examples, instead of "Find Component" | Standard · M | spec → implement | developer picks it, or the next planning | candidate |
| [TD_20261224_093025_rotate-mirror](upstream-features.md#td_20261224_093025_rotate-mirror--rotate-and-mirror) | Rotate by 90° in both directions and mirror, instead of Flip X / Y / XY | Standard · S | spec → implement | developer picks it, or the next planning | candidate |
| [TD_20261224_093025_toolbar-drag](upstream-features.md#td_20261224_093025_toolbar-drag--drag-elements-from-the-toolbar) | Drag an icon from the toolbar onto the circuit | Standard · S | spec → implement | developer picks it, or the next planning | candidate |
| [TD_20261224_093025_shortcut-keys](upstream-features.md#td_20261224_093025_shortcut-keys--more-keys-for-shortcuts) | F1–F12, Ctrl, Alt, Home and others in the shortcut dialog; a key that toggles a switch in the circuit | Standard · S | spec → implement | developer picks it, or the next planning | candidate |
| [TD_20261224_093025_slider-options](upstream-features.md#td_20261224_093025_slider-options--logarithmic-sliders-steps-linked-pots) | Logarithmic scale and step of sliders; potentiometers that turn together | Standard · M | spec → implement | developer picks it, or the next planning | candidate |
| [TD_20261224_093025_auto-dc](upstream-features.md#td_20261224_093025_auto-dc--dc-operating-point-on-reset) | A per-circuit option that finds the DC operating point after every Reset | Standard · S | spec → implement | developer picks it, or the next planning | candidate |
| [TD_20261224_093025_text-and-shapes](upstream-features.md#td_20261224_093025_text-and-shapes--text-value-labels-and-shapes) | Multi-line text and its colour, size of value labels, the Ω sign; colour, line style, fill and arrows of boxes and lines | Standard · M | spec → implement | developer picks it, or the next planning | candidate |
| [TD_20261224_093025_selection-tools](upstream-features.md#td_20261224_093025_selection-tools--selection-tools) | Shift-click adds and removes one element; Duplicate Multiple; drag posts to stretch a part of the circuit | Standard · M | spec → implement | developer picks it, or the next planning | candidate |
| [TD_20261224_093025_subcircuit-view](upstream-features.md#td_20261224_093025_subcircuit-view--look-inside-a-running-subcircuit) | Double-click opens a subcircuit with live voltages and currents; its source circuit is saved with the model and can be edited; own logic voltage per instance | Architectural · L | concept → spec → plan → implement | developer picks it, or the next planning | candidate |
| [TD_20261224_093025_model-scopes](upstream-features.md#td_20261224_093025_model-scopes--models-of-the-circuit-the-session-or-kept) | Rest of the model tiers: a manager for all model types, moving a model between circuit and session, keeping any model for good (the tiers themselves are done) | Architectural · M | concept → spec → plan → implement | developer picks it | candidate |
| [TD_20261224_093025_spice-export](upstream-features.md#td_20261224_093025_spice-export--export-to-spice) | Write a netlist for ngspice and LTspice | Architectural · L | concept → spec → plan → implement | developer picks it, or the next planning | candidate |
| [TD_20261224_093025_kicad-export](upstream-features.md#td_20261224_093025_kicad-export--export-to-kicad) | Write a KiCad 9 schematic | Architectural · L | concept → spec → plan → implement | after TD_20261224_093025_spice-export, or developer picks it | candidate |
| [TD_20261224_093025_extra-locales](upstream-features.md#td_20261224_093025_extra-locales--finnish-and-korean) | Two more interface languages | Trivial · S | implement | a request for one of them | candidate |
| [TD_20261224_093025_buses](upstream-features.md#td_20261224_093025_buses--buses) | One wire that carries several bits, chips with bus pins, splitter, bus input, transceiver, instruction display | Architectural · L | concept → spec → plan → implement | a large digital circuit that needs them, or the TD4 examples | candidate |
| [TD_20261224_093025_routed-wires](upstream-features.md#td_20261224_093025_routed-wires--routed-wires) | Wires that go around elements and re-route when something moves | Architectural · L | concept → spec → plan → implement | after TD_20261224_093025_wire-auto-split, or developer picks it | candidate |
| [TD_20261224_093025_upstream-refresh](upstream-features.md#td_20261224_093025_upstream-refresh--look-at-upstream-again) | Repeat the comparison when upstream releases what is only in its development branch: dark theme, IGBT, scope dragging, 74259 / 74194 / 7485 | Standard · S | adopt | upstream merges `dev-ts` into `master`, or 2027-03-31 | candidate |
| [TD_20261224_130735_gwt-update](#td_20261224_130735_gwt-update--update-gwt) | Update GWT from 2.12.2 to the current release (2.13.1 on 2026-12-24) | Standard · S | plan → implement → verify | after the state-after-load fix is committed; before the next packaged release | promoted — task_20261224_140547_build-settings (was candidate) |

Related, filed elsewhere: **TD_20261005_145712_sparse-solver** (sparse LU for large circuits) sits in the [PL_SIM backlog](../../docs/simulator-engine.plan.md#backlog), because the simulator plan owns the solver.

## Entries

### TD_20261005_145712_forced-run — Run for a set time

> **Status:** promoted — [task_20261223_140900_run-for](../tasks/task_20261223_140900_run-for.md) (was candidate) — **Created:** 2026-10-05

- **Idea:** A user-facing "Run for…" command. The user enters a span (e.g. `100 ms`), and the simulator advances that much simulated time as fast as it can, without wall-clock frame pacing or a repaint every frame. Then it stops or goes back to normal free-running, so the user can study the circuit in its settled state instead of watching start-up transients.
- **Relevant docs:** [C_AGA §3.4 Run](../../docs/agent-api.concept.md) (bounded run, run-until-settled), [SP_AGA_02_10 `run`](../../docs/agent-api.sp.md) and [JS_API `run`](../../docs/JS_API.md), [C_APC App Controller](../../docs/app-controller.concept.md) (menus, Run/Stop), [C_SIM](../../docs/simulator-engine.concept.md), [time-step-control skill](../skills/simulator/time-step-control.md).
- **Feasibility (at capture):** feasible. The engine work already exists: `agent/RunController` runs a bounded span in 20 ms slices that yield to the UI, can be cancelled, and has a budget and a settle mode. It uses the timestep loop that free-running frames also use (`CircuitSimulator.java` ~2006). Free-running is paced by wall-clock time (`runCircuit` / `FramePacing`, speed bar `160 × iterCount`). Today the user can only reach a bounded run through the agent API (`CircuitJS1Agent.callAsync("run", …)`). No menu, toolbar or `$wnd.CircuitJS1` command does it. The work is mostly a UI front-end over `RunController`'s span mode, plus deciding how it interacts with the document busy state.
- **Scope / suggested phase:** Standard. It is a new user-visible command that reuses existing contracts. Route: a short concept addendum (C_APC, citing C_AGA §3.4) → spec → implement → RULE_TEST_002 devmode check (analog, digital, subcircuit example) + a `tests/live` check.
- **Forks for pickup:** (1) where it lives: Simulate menu item + dialog, a Controls-dialog field, a hotkey, and/or a `$wnd.CircuitJS1.runFor(span)` script command; (2) "advance by Δt" vs "run to t = T"; also offer "run until settled" (it exists in the agent API); (3) what happens at the end: pause, or resume free-running at the speed-bar rate; (4) what is drawn during the run: a progress readout (t / target, Stop to cancel) and a repaint per slice or only at the end; scopes record every step anyway, so they show the last window when the run ends; (5) whether user edits during the run cancel it, as they do for agent runs (`BusyOwner`).
- **Context snapshot:** the developer's use case is skipping roughly 100 ms of start-up transients to study steady-state behaviour. Key files: `client/agent/RunController.java`, `client/CircuitSimulator.java` (`runCircuit`, `FramePacing`, shared step loop), `client/CirSim.java` (`stepSimulation`, JS bridge), the menu wiring in `MenuManager`.
- **Return trigger:** passed: `task_E_AGT` closed 2026-12-23. Its manual free-run checks were not run and are now TD_20261223_140124_agent-manual-checks: run its simulation rows before changing the stepping code, or a defect found later cannot be attributed.

### TD_20261005_155200_cappar-retry-limit — cappar.txt warns at analysis

> **Status:** candidate — **Created:** 2026-10-05 — found by the corpus sweep of task_20261005_153627_spike-solver-defects (agent-initiated)

- **Observation:** a `reset: true` run of the bundled example `cappar.txt` reports `Solver warning: Failed to analyze circuit (retry limit)` (`CircuitSimulator.preStampCircuit`, the validation retry loop, `i == 10` → `singularStabilizersActive` under recovery) and spends its 1.5 s budget before 1 ms of simulated time. Not caused by the fix (the warning comes from validation, which the fix does not touch); not compared against an older build.
- **Relevant docs:** [C_SIM](../../docs/simulator-engine.concept.md), [SP_SIM_02](../../docs/simulator-engine.sp.md) Errors (WIRE_LOOP / validation).
- **Feasibility (at capture):** unknown — first decide whether a parallel-capacitor example should hit the retry limit (likely a capacitor/voltage-source loop judged by FindPathInfo) or whether validation is too strict.
- **Scope / suggested phase:** Trivial–Standard — `fix` (verify first: open `cappar.txt` in devmode, read the log).
- **Context snapshot:** sweep script `/tmp` only (not kept); reproduce with `CircuitJS1Agent.callAsync('run', '{"span":"1 ms","reset":true,"budgetMs":1500}', console.log)` after loading the example.
- **Return trigger:** the next change to validation / FindPathInfo, or the next example-corpus sweep.

### TD_20261005_220500_run-rng-determinism — Latches settle at random in reset runs

> **Status:** candidate — **Created:** 2026-10-05 — found by the `solver_corpus` baseline of task_C_SLV (agent-initiated)

- **Observation:** on one build, two `run {reset: true, span: 200 × maxTimeStep}` of the same import gave different net voltages for `cc2imp.txt`, `cc2impn.txt`, `delta-pwm.txt`, `edgedff.txt` (a latch output 0 V vs 5 V), `jkff.txt`, `peak-detect.txt`, `ujtosc.txt` — not every time. `GateElm.doStep` (~L271) keeps or flips an oscillating output by `RandomUtils.getRand(10)`, and `OpAmpElm` draws from the same unseeded static `java.util.Random`. The skill `automation/agent-run-behaviour.md` says "no effect on results was observed", and SP_AGA §02_10 / C_AGA_03_04 promise determinism "from reset; noise sources excepted".
- **Relevant docs:** [SP_AGA §02_10](../../docs/agent-api.sp.md), [C_AGA](../../docs/agent-api.concept.md), skill `automation/agent-run-behaviour.md`.
- **Feasibility (at capture):** feasible — e.g. a per-document seeded generator reset by `resetAction`, or document the exception in SP_AGA and the skill. Needs a decision (which elements, seed scope).
- **Scope / suggested phase:** Standard — a spec decision, then `fix`; `solver_corpus` (PL_SLV) then needs no re-runs for latches.
- **Context snapshot:** the `solver_corpus` fixture excludes these examples as `nondeterministic`; compare mode re-runs a differing example up to twice.
- **Return trigger:** the next change to `RandomUtils`, `GateElm` or `OpAmpElm`, or a concept that needs repeatable sweeps/Monte Carlo over logic circuits.

### TD_20261223_140124_agent-manual-checks — Owed manual checks of the agent API and MCP work

> **Status:** candidate — **Created:** 2026-12-23 14:01 — moved from [task_E_AGT](../tasks/task_E_AGT.md), closed by the developer with these checks `unobserved`

- **Idea:** run the checks below, record the results, fix the defects they show.
- **In devmode, simulation:** relays and controlled sources free-running; `lrc`, `counter`, `alu74181`, `delta-pwm` (labels), the `onanalyze` hook; an analog, a digital and a subcircuit example after the run-stepping changes (RULE_TEST_002).
- **In devmode, UI:** tab close and hint flow (RULE_TEST_005); editor undo and element IDs; undo menu labels; catalogue under Small Grid; MCP info dialog in EN and UK; the active tab during background operations; transformer drawing (Custom/flip), TappedTransformer handle resize (secondary ≥ 128 px), `ringmod.txt`, `converter.txt`.
- **"Run for..." (PL_APC Phase 9):** the button, dialog, progress and Stop on an analog, a digital and a subcircuit example; a genuine solver stop and a stop trigger during a run; the speed bar at its limits; exported text and undo unchanged by a run. Observed 2026-12-23 on two analog examples (NW.js 0.123.0, Xvfb): button, dialog, wrong text, progress, Stop, a run started from free running, an edit during a run; digital and subcircuit examples remain. (`test:mcp` after the run-engine extraction passed on NW.js 0.123.0 on 2026-12-23, not on 0.64.1.)
- **Save (SP_FBR_02_05):** Save on Windows and macOS. (The native KDE dialog with cancel and replace was observed on 0.123.0 on 2026-12-23.)
- **Packaged build:** the instance record is removed on window-manager close. (On File → Exit: observed on 0.123.0, 2026-12-23.)
- **MCP rows:** SP_MCP_05_01 hidden window and SP_MCP_05_03 private-network agent ([tests/mcp/README.md](../../tests/mcp/README.md#manual-rows)); SP_MCB_05_01 Claude Desktop over the bridge ([mcp/bridge/README.md](../../mcp/bridge/README.md#manual-rows)), which also keeps [PL_AGS Phase 4](../../docs/agent-skill.plan.md#PL_AGS_P4) and an acceptance criterion of the [epic](../../docs/agent-automation.epic.md) open.
- **Relevant docs:** steps in the Result blocks of [agent-api.plan.md](../../docs/agent-api.plan.md) and [mcp-server.plan.md](../../docs/mcp-server.plan.md).
- **Partly covered:** on 2026-12-23 relay, controlled-source, `counter`, `alu74181` and `delta-pwm` examples free-ran headless with no stop and no exception (PL_APC Phase 7). On 2026-10-06 a scripted run in the real NW.js app free-ran `lrc`, `counter` and `alu74181` with no exceptions ([nw_check.mjs](../cache/sparse-spike/nw_check.mjs)); nobody looked at the drawing. Its `ROOT` path is hard-coded and must be set to the checkout.
- **Feasibility (at capture):** feasible; many devmode rows can be scripted in NW.js under Xvfb first, which leaves the drawing, the window manager, the LAN and Claude Desktop to a person. Needs Maven, `npm install` and `npm run buildgwt`.
- **Return trigger:** before the next packaged release, before a change to the stepping code (TD_20261005_145712_forced-run), or on developer request.

### TD_20261223_153334_nwjs-update — Update NW.js

> **Status:** promoted — [task_20261223_225300_nwjs-update](../tasks/task_20261223_225300_nwjs-update.md) (was candidate) — **Created:** 2026-12-23 15:33 — follow-up of [desktop-runtime.spike.md](../../docs/desktop-runtime.spike.md)

- **Trial done 2026-12-23** on 0.123.0: MCP end-to-end 59 rows pass, the 0.64.1 profile is kept, simulation and "Run for" work ([Entry 3](../../docs/desktop-runtime.spike.md)).
- **Idea:** change the version, download source and `nw-builder` in `scripts/dev_n_build.js` and `package.json`.
- **Checked 2026-12-23** by mouse and keyboard under Xvfb with the KDE file dialogs: native Save As (cancel, new file, replace declined and accepted), Ctrl+S, Open, "Run for...", drawing, zoom, undo, picture export and clipboard, the unsaved-changes prompt on exit work. Audio plays to its end without an error and the recorded tone is right (159 Hz); nobody listened to it.
- **Printing** gave an empty page on 0.123.0 (0.64.1 printed the circuit); fixed the same day, checked on both versions ([task](../tasks/task_20261223_195200_print-and-panels.md)). No known obstacle is left.
- **To check:** packaging with `nw-builder`; whether a profile used by the new version still opens in the old one; a real display with a GPU; Windows and macOS; the archive grows from 68 MB to about 197 MB.
- **Relevant docs:** [C_PLT](../../docs/platform-bridge.concept.md), [mcp-server.sp.md](../../docs/mcp-server.sp.md), skill `gwt/build-pipeline.md`.
- **Return trigger:** the developer's decision on the spike, or before the next packaged release.

### TD_20261223_153334_save-to-open-file — Save writes to the open file

> **Status:** promoted — [task_20261223_160427_save-to-open-file](../tasks/task_20261223_160427_save-to-open-file.md) (was candidate) — **Created:** 2026-12-23 15:33 — agent-initiated; confirmed the same day on NW.js 0.123.0

- **Observation:** `CirSim.nodeSave` ignores the directory of `filePath` and starts a download with the file's base name; `ActionManager` then clears the modified flag without knowing whether the download was completed. `PathFileAdapter.write` can already write to a path.
- **Confirmed:** a file opened by path, changed, then Save: the file was unchanged two seconds later, a temporary download file appeared, and the document was already marked as saved. Closing the save dialog without a choice would therefore lose the change unnoticed. Files opened through the file picker were not tried.
- **Return trigger:** next; it does not depend on the runtime update.

### TD_20261223_160427_agent-json-old-led — Agent import rejects exported old LEDs

> **Status:** promoted — [task_20261225_100000_dialog-tab-and-old-led](../tasks/task_20261225_100000_dialog-tab-and-old-led.md) (was candidate) — **Created:** 2026-12-23 16:04 — agent-initiated, observed

- **Observation:** `exportCircuit` (JSON) and then `importCircuit` of the bundled examples `ledflasher`, `relayctr`, `joule-thief` and `traffic` fails with `invalid_value`: "names no diode model of the session: 'old-default-led'". The export writes an internal model name that `ImportOps` (model name check) does not accept. The other 331 examples pass. A user's open of such a file finds the model.
- **Relevant docs:** [SP_AGA](../../docs/agent-api.sp.md) §01_13 "Internal", §03_03 "Model names".
- **Return trigger:** the next change to agent import or model names.

### TD_20261223_193746_panel-positions — Panels open over the menu

> **Status:** promoted — [task_20261223_195200_print-and-panels](../tasks/task_20261223_195200_print-and-panels.md) (was candidate) — **Created:** 2026-12-23 19:37 — agent-initiated, observed on NW.js 0.64.1 and 0.123.0

- **Sliders panel:** start with a circuit that has sliders (the default `lrc`), quit, start again: the panel opens at the top left corner, over the menu, the buttons and the tabs, until it is dragged away. `SlidersDialog.pos` is stored as `0,0` at start-up: `Dialog.hide()` stores the position of a dialog that was never placed, and the next start restores it.
- **"Run for..." dialog:** opens at the same corner the first time and every time after: `PopupPanel.show()` calls the overridden `setPopupPosition`, which sets `positionExplicitlySet`, so `ensureInitialPosition` never centred. The same holds for `McpServerDialog` and `ShowLogDialog`; the other dialogs call `center()`.
- **Window title:** after a session restore it is "CircuitJS1 Desktop Mod 1.3.2" without the circuit name until the title next changes.
- **Progress line:** "Run for: 13%, 262.305 ms of 2 s" runs past the right edge of the window when the info box is narrow (circuit with three scopes, 1300 px).
- **Fix must also** ignore a stored `0,0`, because existing profiles already hold it.
- **Relevant docs:** [SP_APC §02_09](../../docs/app-controller.sp.md).
- **Return trigger:** next; before the next packaged release.

### TD_20261224_084500_history-gaps — Edits without a history step

> **Status:** candidate — **Created:** 2026-12-24 08:45 — agent-initiated, from the code while fixing [task_20261224_083700_history-and-modified](../tasks/task_20261224_083700_history-and-modified.md); not tried in the app

- **No step of its own:** a slider change and a switch toggle. The next Undo takes them back together with the edit before them; Redo brings both back.
- **An empty step:** the properties, sliders and "Other Options" dialogs push the state when they open, so after Cancel one Undo changes nothing visible.
- **Modified mark:** changes made in the scope properties dialog and view settings stored in the file (current dots, speed bars) do not set it.
- **Relevant docs:** [SP_UND §02_01](../../docs/commands-undo.sp.md#SP_UND_02_01), [SP_EDI §02_02](../../docs/canvas-editor.sp.md#SP_EDI_02_02).
- **Return trigger:** a user report, or the next change to the editor history.

### TD_20261224_145600_history-marks-order — A live scenario depends on the ones before it

> **Status:** candidate — **Created:** 2026-12-24 14:56 — agent-initiated, from the full live run of [task_20261224_140547_build-settings](../tasks/task_20261224_140547_build-settings.md)

- **Observation:** in the full run of `npm run test:live` the scenario `history_marks` fails `emptyUndoNotModified` with an undo depth of 65 left by the scenarios before it; run alone, or after a few scenarios, it passes (20 checks). The same on the GWT 2.12 and 2.13.1 builds.
- **Cause (read, not fixed):** the loop before the check undoes 20 steps at most (`tests/live/harness.mjs`, "Undo with nothing left does not mark the circuit modified").
- **Scope:** empty the history without a fixed limit, or start the scenario from a new document.
- **Return trigger:** the next change to `tests/live/harness.mjs` near the history scenarios.

### TD_20261223_225629_mcp-sdk-advisories — Update the MCP SDK

> **Status:** promoted — [task_20261224_083700_history-and-modified](../tasks/task_20261224_083700_history-and-modified.md) (was candidate) — **Created:** 2026-12-23 22:56 — agent-initiated, from `npm audit`

- **Observation:** advisories against `@modelcontextprotocol/sdk` ≤ 1.31.0 (memory exhaustion by one request, task sessions, bearer tokens, client redirects) and `zod` < 4.6.6 (memory exhaustion). Fixed versions: 1.32.3 and 4.6.7. Which of them reach this server was not checked; it uses the core `Server` with its own HTTP transport and has no OAuth.
- **Scope:** raise both versions, rebuild the bundle, `npm run test:mcp-unit` and `npm run test:mcp`. The bridge in `mcp/bridge` has its own dependency list.
- **Return trigger:** the next change to `mcp/`, or before the next packaged release.

### TD_20261223_231700_edit-history-and-modified — Undo and the modified mark

> **Status:** promoted — [task_20261224_083700_history-and-modified](../tasks/task_20261224_083700_history-and-modified.md) (was candidate) — **Created:** 2026-12-23 23:17 — agent-initiated, observed on NW.js 0.123.0; the causes are in the application code

- **Undo needs two presses after drawing.** `CircuitEditor.onMouseUp` calls `pushUndo()` after the element is added, so the newest entry equals the present state and the first Undo restores the same circuit. The state before the gesture was already pushed at the mouse press. A fix must keep the agent transaction rules (SP_AGA §04_01) and the held switch.
- **Slider.** Moving an "Adjustable Sliders" slider changes the value but not the modified mark, so nothing warns before the change is lost.
- **Restored session.** `DocumentManager.saveSession` stores `modified` only for a document with a file path. A changed circuit that was never saved comes back unmodified, and closing its tab would then not ask (not tried).
- **Relevant docs:** [SP_DOC §02_04](../../docs/document-model.sp.md#SP_DOC_02_04), [SP_FBR](../../docs/browser-file-bridge.sp.md).
- **Return trigger:** next; before the next packaged release.

### TD_20261224_130735_gwt-update — Update GWT

> **Status:** promoted — task_20261224_140547_build-settings (was candidate) — **Created:** 2026-12-24 13:07 — developer request, after a check of the framework's state

- **What.** `pom.xml` imports the `org.gwtproject:gwt` BOM at 2.12.2 (2025-03-03). The current release is 2.13.1 (2026-06-19); 2.13.0 came out on 2026-02-11. If 2.14 is out at pickup, take it instead and read its notes.
- **Why.** Compiler fixes and more JRE emulation; the project stays one step from the supported line. GWT lives in 2.x only, about one minor release a year.
- **What 2.13 changes for this project (from the release notes, not tried):**
  - DevMode ships with its Jetty servlet support off by default and will lose it. `npm run devmode` runs `mvn gwt:devmode` with `startupUrl` `circuitjs.html` — check that the page is still served, or move to `gwt:codeserver` with a static server.
  - Old polyfills and IE workarounds are removed — look at the compiled output in NW.js (Chromium) and in the headless Chromium of the live harness.
  - Known CodeServer issue in 2.13: [gwtproject/gwt#10272](https://github.com/gwtproject/gwt/issues/10272).
  - Java 11 will stop being a supported runtime for the compiler after 2.13; the project builds on JDK 17, so nothing to do.
  - `gwt-maven-plugin` (`net.ltgt.gwt.maven`) is at 1.2.0 — check for a newer one in the same change.
- **Feasibility (at capture):** feasible; a version change in `pom.xml` plus the devmode check.
- **Checks at pickup:** `npm run buildgwt && npm run test:live`, `npm run test:unit`, `npm run devmode` by hand, the packaged app. A compile is minutes on this machine — one build.
- **Documents to update:** `CLAUDE.md` ("GWT 2.12"), [build-pipeline skill](../skills/gwt/build-pipeline.md), the "GWT 2.12" rows of the technology tables in `docs/*.plan.md`, [element-base.plan.md](../../docs/element-base.plan.md) (the `getDumpType()` workaround is to be revisited when the GWT version changes).
- **Not in scope:** a move to J2CL — no widgets, no JSNI, no maintained Maven plugin; 134 of 350 Java files import `com.google.gwt.*`.
- **Return trigger:** after [task_20261224_121000_state-after-load](../tasks/task_20261224_121000_state-after-load.md) is committed (its diff and the compiler change must not mix in one test run); before the next packaged release.

---

*Created and groomed by `/dev-flow todo` and `/dev-flow audit`.*
