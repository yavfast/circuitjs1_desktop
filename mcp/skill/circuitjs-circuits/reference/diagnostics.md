# Diagnostics: issue codes and symptoms

Every issue has `code`, `severity`, `message`, `hint` and, where known, the `elements`, `posts` and `at` involved. Read the hint first; this table adds the usual cause in CircuitJS1 and the call that confirms the fix.
- **Rejected calls.** `ok: false` (an `isError` tool result) means nothing changed.
- **Accepted calls with problems.** `ok: true` results can still carry error issues: connectivity errors left by an edit, solver errors met by a run. Those make the circuit, or that run's measurements, untrustworthy until fixed.

## Contents

- Connectivity issues (every mutation and `circuit_connectivity`)
- Text layout issues (`circuit_layout` only)
- Solver issues (runs, `circuit_diagnostics`)
- Run end reasons
- Operation errors and warnings: references and values; geometry and IDs; imports; documents, history and runs; files and output; model definitions
- Symptoms without an issue code

## Connectivity issues

| Code | Severity | Typical cause | Fix | Confirm with |
|---|---|---|---|---|
| `dangling_post` | error (warning on one-post elements) | A wire end or part post misses every other post by a cell or half a cell; a post placed on a wire body; a pin you did not wire (e.g. a 555 `ctl`) | Move the post onto the other post (read `posts` from `circuit_get`), add the missing wire, or `markOpen` a post that stays unconnected on purpose | `connectivity.cleared` of the edit; `circuit_connectivity` |
| `post_on_wire_body` | error | A T-junction drawn by ending a part on the middle of a wire | Split the wire into two wires that meet at the post, or end the wire there | `circuit_connectivity` |
| `isolated_group` | error | A part or subcircuit with no path to ground: missing ground wire, an input coupled only through a capacitor | Connect the group to ground or to the rest of the circuit (add a load or bias resistor); `markOpen` its posts if it is unused | `circuit_connectivity` (`implicitGround`, issues) |
| `source_or_wire_loop` | error | A voltage source shorted by a wire, two voltage sources in parallel, or a loop of sources and wires without resistance; runs go on but currents are meaningless (a shorted 5 V source reads 5e12 A) | Remove the short, or add a series `Resistor` | `circuit_connectivity`; a short `circuit_run` with `reset: true` without this issue |
| `overlapping_elements` | warning | The same part added twice on the same points (a repeated `add`), or collinear wires that overlap | Delete the duplicate; shorten the overlapping wire | `circuit_get` |
| `no_ground` | warning | No `Ground` element, and either a voltage source is present (the simulator then assumes ground at the first voltage source's post, so voltages may be referenced to a node you did not choose) or no element references ground internally. A circuit referenced only through rails, logic inputs, gates or chips needs no `Ground` and raises nothing | Add a `Ground` at the reference node; never add one you cannot connect | `circuit_connectivity` → `implicitGround: false` |
| `bad_connection` | warning | A post touches another element's body without meeting a post (usually with `post_on_wire_body`) | Move the post onto the other element's post, or away from its body | `circuit_connectivity` |
| `symbol_overlap` | warning | A wire drawn through a part's symbol (e.g. a `Ground` laid along a rail wire), two parts drawn over each other, or a junction post placed on a part's body or lead instead of at its post. `at` is the centre of the symbol that is crossed | Move one of them, or route the wire around the symbol: wires and symbols may meet only at posts; turn a `Ground` or label so it hangs off the wire end | `connectivity.cleared` of the `move` (moving the crossing wire or part keeps the key while it still overlaps); `circuit_connectivity` |
| `reserved_label` | warning | A label text `gnd`, starting with `$` or with `label:` | Rename the label | `circuit_connectivity` net names |
| `no_dc_path` | warning | A base, a gate or an input of an op-amp, of logic or of a 555 that only capacitors lead to: the coupling capacitor charges and the stage stays off or drifts | Add the bias: a resistor or divider from this net to a supply or to ground, or a feedback resistor from the output | `connectivity.cleared` of the edit |
| `current_source_no_path` | warning | A `CurrentSource` in series with another current source, or left open (e.g. on the unselected throw of a switch): the simulator puts 100 MΩ in its place, so it drives no current | Give it a resistive return path; of two current sources in series, replace one by a `Resistor` | `circuit_connectivity` |
| `single_label` | info | A label used by only one node: normal for a probe label | Nothing, unless you meant to join two places (check the spelling) | — |

## Text layout issues

Only `circuit_layout` reports these; no edit reply and no `circuit_connectivity` report lists them. Call it before reporting a drawing.

| Code | Severity | Typical cause | Fix | Confirm with |
|---|---|---|---|---|
| `text_overlap` | warning | A value, label or pin text of one part is crossed by a wire or lead of another part, lies over its symbol, or touches its text (two labels side by side, a long label over a neighbour, a wire run through a capacitor's value). `at` is the centre of the text; the message quotes it | Give the text clear space: keep wires and other parts at least one cell from the value (above a horizontal part, right of a vertical part, left of a vertical source) and from a label's text beyond its stem; move or flip the part, route the wire elsewhere, or shorten the label | `circuit_layout` (the issue is gone; its key stays the same while the other part still meets the same text) |
| `text_not_covered` | info | Parts whose texts the check does not lay out yet (one issue per class, listing their IDs): their texts are not checked | Look at the render (`circuit_render`) for those parts' texts and fix what it shows | `circuit_render` |

## Solver issues

They appear in run results, in `circuit_diagnostics` (`events`, `stop`, `warning`) and, for loops and paths found when the circuit is analysed (`source_or_wire_loop`, `ground_path_no_resistance`, `wire_loop`), in the connectivity report. The simulator recovers from most of them and keeps running, so a run can end with `span_reached` and still carry them: treat the run's numbers as invalid while any error below is present. The culprit element is in `elements`.

| Code | Severity | Typical cause | Fix | Confirm with |
|---|---|---|---|---|
| `singular_matrix` | error | A node whose voltage the circuit does not fix, or fixes twice: ideal parts in conflict, a subcircuit joined to the rest only through ideal sources | Clear the connectivity errors first; give every node a resistive DC path; add a small series resistance between ideal parts | `circuit_run` with `reset: true` and no solver issues |
| `source_or_wire_loop` | error | As in the connectivity table | As above | As above |
| `ground_path_no_resistance` | error | A `Rail` or `LogicInput` connected to ground through wires (or voltage sources) only | Remove the short, or add a series resistance | `circuit_connectivity` |
| `not_solved` | warning | `circuit_read` after an edit, an import or a reset, before any timestep: the values belong to the circuit before the change, or are 0 | Run first (a span of one step is enough), then read | `circuit_read` without the warning |
| `undersampled` | warning | A source with fewer than 8 time steps in a period: its wave is distorted, and frequency and amplitude read wrong | `circuit_sim {"action": "configure", "settings": {"maxTimeStep": …}}` with about 1/50 of the period | `circuit_run` without the warning |
| `no_cycle` | warning | A run with `cycles` whose probe did not rise through the level twice while recording; the probes have no samples | A `level` near the middle of the range the message names, or a longer `span` | `data.cycles.count` above 0 |
| `convergence_failed` | error | A nonlinear part (diode, transistor, MOSFET, gate) far outside sensible values, a time step too large for a fast edge, an unbounded positive-feedback loop | Check the named element's values and its bias; reduce the time step (`circuit_sim configure`); add series resistance at switching nodes | `circuit_diagnostics` (`recovering: false`, no event) after a reset run |
| `analysis_failed` | error | The circuit could not be analysed (an element threw while building the matrix) | Read the message and `circuit_diagnostics {"log": {"since": 0}}`; replace or delete the named element | `circuit_run` with `reset: true` |
| `matrix_error` | error | A degenerate matrix met while simplifying it: the same family of causes as `singular_matrix`, or extreme values (0 Ω, 0 F) | As for `singular_matrix`; use realistic, non-zero values | `circuit_run` with `reset: true` |
| `wire_loop` | warning | A loop made only of wires: the named wire is shown without current, everything else stays valid | Remove the redundant wire if its current matters | `circuit_connectivity` |
| `solver_stop` | error | Any other stop of the solver; also an exception during a run (with `internal_error`) | Read the message and the stop issue in `circuit_diagnostics`; fix, then run with `reset: true` (a stopped document does not run without it) | `circuit_diagnostics` → `stopped: false` |
| `solver_warning` | warning | Any other solver warning; also a probe sample that was not finite (dropped) | Read the message; check the named probe and element | The next run |

## Run end reasons

Every `reason` is `ok: true`. These four also add a warning issue with the same code.

| Code | Severity | Typical cause | Fix | Confirm with |
|---|---|---|---|---|
| `budget_exhausted` | warning | `span` / time step means more steps than fit in `budgetMs` (see the simulation reference for step rates) | Continue with another run without `reset` (it resumes at `tEnd`), raise `budgetMs` (≤ 120000), shorten the span, or raise the time step deliberately | `reason: "span_reached"` |
| `settle_timeout` | warning | The circuit oscillates or is driven by an AC source, or its slowest τ exceeds `settle.maxSpan`, or `tolerance` is too tight | Use a span run and read `stats.mean`; raise `maxSpan`; loosen `tolerance` | `reason: "settled"` |
| `stop_trigger` | warning | A `StopTrigger` element in the circuit fired; the run ended after that step | Intended: read the data up to `tEnd`. Otherwise change or delete the trigger | The run's `tEnd` |
| `cancelled` | warning | The user edited the document during the run; partial data is returned | Re-run with `reset: true` once the user is done; work in a background document | A complete run |

## Operation errors and warnings

All are errors (the call was rejected) unless marked otherwise.

### References and values

| Code | Severity | Typical cause | Fix | Confirm with |
|---|---|---|---|---|
| `not_ready` | error | The app is still starting | Wait a few seconds and retry | `circuit_documents {"action": "list"}` |
| `unknown_document` | error | The handle was closed or never existed | List documents; create one | `circuit_documents {"action": "list"}` |
| `unknown_type` | error | A misspelt type name; the hint lists the closest names | Use a name from the hint or the index | `circuit_types {"filter": "<word>"}` |
| `unknown_element` | error | An ID that does not exist (deleted, renamed, or from another document) | Re-read the IDs | `circuit_get` |
| `unknown_post` | error | A wrong pin name in a PostRef (`R1.pin3`, `Q1.b`) | Use the pin names of the type, or `<id>.#<index>` | `circuit_types {"type": "..."}` → `pins`; `circuit_get` → `posts` |
| `unknown_net` | error | A probe on a misspelt label, or on a `$k` name that changed after an edit | Probe a labelled net, or re-read the net names | `circuit_connectivity` → `nets` |
| `unknown_property` | error | A key the type does not have, or a key of `simulation` that is no setting (`maxTimeStep` in place of `simulation.time_step`); the hint lists the valid keys | Use a listed key | `circuit_types {"type": "..."}` → `properties` |
| `unknown_model` | error | A ModelSpec `from`, or a `circuit_types` `model`, that names no listed model of that kind | Use a name the kind's list shows, or omit `from` (the kind's `default`) | `circuit_types {"models": "diode"}` |
| `name_taken` | error | A model definition whose name exists with a different definition (or names an internal model); also a model line of `circuit_import` text that differs from the session's | Define it under a new name and `set` the elements' `model` to it; to load a file's own models as the editor does, open it with `circuit_file open` | `circuit_types {"models": "<kind>", "model": "<name>"}` |
| `unknown_checkpoint` | error | A `checkpointId` that is not in the undo stack (already undone or never made) | Pick one from the list | `circuit_history {"action": "list"}` |
| `invalid_value` | error | A unit string that does not parse (`"4.7 kOhms"`; units are case-sensitive), an argument out of range (`budgetMs`, `scale`, Σ `maxPoints` > 2000), two probes with the same name, a `set` of a read-only key, a run on an empty document, a diode or transistor `model` the app does not hold (the hint lists the available ones), an element probe on a type without `quantities` | Follow the message and hint: fix the value, name each probe, add elements first | The same call again |
| `value_adjusted` | warning | The element clamped or overrode the value (e.g. a `Transformer` `coupling` above 1 is clamped), or replaced the `end` you gave by its own (`CustomTransformer`, `Potentiometer`); the message carries the effective value | Use the effective value or end, or set the controlling key | `circuit_get {"ids": [...], "detail": "full"}` |

### Geometry and IDs

| Code | Severity | Typical cause | Fix | Confirm with |
|---|---|---|---|---|
| `off_lattice` | error | A coordinate in `add`/`move`/`by` that is not a multiple of 0.5 cell, or an imported one not a multiple of 1/16 | Use whole cells for new parts | The same edit again |
| `zero_length` | error | `end` equal to `start`, or an `end` that puts a multi-post part's posts on one point (a box with no width or height) | Omit `end` (default size) or give an end that spans the part (`defaultSize` of `circuit_types`) | The same edit again |
| `already_joined` | info | Both ends of a `wire` are on one net of wires; nothing was laid | Nothing to do | — |
| `no_route` | error | A `wire` or a `move` with `rewire` found no free way: a pin is closed in by parts or pins, two wires cross at the end without a joint, or the ends are hundreds of cells apart | Move the parts apart, end at a pin or on one wire, go in parts, or add `Wire` elements with their corners | The same edit again |
| `not_axis_aligned` | error | A diagonal `end` (neither on the row nor on the column of `start`) for a part the editor places only horizontally or vertically (transistor, gate, chip, op-amp, tapped transformer, ...) | Give `end` = `start` + `defaultSize` of `circuit_types`, or omit `end` | The same edit again |
| `id_invalid` | error | An ID that does not match `^[A-Za-z][A-Za-z0-9_]{0,31}$` (starts with a digit, has `-` or spaces) | Use letters, digits and `_` | The same edit again |
| `id_taken` | error | An `add` with an ID already in the document (often a repeated batch) | Choose another ID, or omit `id`; check whether the first batch was already applied | `circuit_get` |
| `ids_regenerated` | warning | Imported JSON keys that are not valid or unique IDs; an undo whose element count changed | Re-read the IDs before using them | `circuit_get` |
| `scope_removed` | info | A deleted element had scope views; they were removed | Nothing; re-add with `addScope` if needed | `circuit_get` → `scopes` |
| `scope_limit` | error (`addScope`); warning (import) | More than 20 scope views | Remove views with `removeScope` | `circuit_get` → `scopes` |

### Imports

| Code | Severity | Typical cause | Fix | Confirm with |
|---|---|---|---|---|
| `import_schema_invalid` | error | A JSON v2 text without `schema: {"format": "circuitjs", "version": "2.x"}` or failing the schema | Pass an AgentCircuit object instead, or fix the schema block | `circuit_import` again |
| `import_element_skipped` | error | An element the factory cannot create, or an unknown or unparseable line in a text circuit; the whole import is rejected | Fix or remove the named element or line | `circuit_import` again |
| `import_wire_skipped` | warning | A JSON auto-wire (`connected_to`) whose target is missing | Add the missing wire with an `add` edit | `circuit_connectivity` |
| `import_setting_invalid` | warning | A `simulation` setting that is not valid, or a key of a JSON text that is no setting; its default was kept | Fix the key or value (keys of the JSON v2 `simulation` object) | `circuit_get` → `simulation` |
| `import_geometry_adjusted` | warning | An element re-applied its geometry differently (bounds, swapped points) | Read the element's `posts` back and wire to those | `circuit_get` |

### Documents, history and runs

| Code | Severity | Typical cause | Fix | Confirm with |
|---|---|---|---|---|
| `busy` | error | Another run is going on in that document (yours or another client's) | Wait for it to end, or work in another document | `circuit_documents {"action": "list"}` → `busy` |
| `unsaved_changes` | error | Closing a modified document without `discardChanges` | Ask the user; save first or pass `discardChanges: true` | `circuit_documents {"action": "list"}` |
| `nothing_to_undo` | error | Fewer undo entries than `steps` | Lower `steps` | `circuit_history {"action": "list"}` |
| `nothing_to_redo` | error | Fewer redo entries than `steps` | Lower `steps` | `circuit_history {"action": "list"}` |
| `internal_error` | error | An unexpected exception; the change was rolled back | Report the message to the user; retry once; read the log | `circuit_diagnostics {"log": {"since": 0, "limit": 20}}` |

### Files and output

| Code | Severity | Typical cause | Fix | Confirm with |
|---|---|---|---|---|
| `file_unavailable` | error | A browser build of the app: there is no file system | Use `circuit_file {"action": "export"}` and hand the text to the user | — |
| `file_not_allowed` | error | A relative path, an extension other than `.txt`/`.json`, a file over 10 MB, content that is not a circuit, or overwriting a non-circuit file | Use an absolute `.txt`/`.json` path; never overwrite other files | `circuit_file` again |
| `file_not_found` | error | The file, or its parent directory, does not exist (open) | Check the path with the user | `circuit_file {"action": "open"}` again |
| `file_error` | error | A system failure: a missing parent directory on save (never created), no permission, the target changed during the save | Choose an existing directory; retry | `circuit_file {"action": "save"}` again |
| `no_path` | error | `save` without `path` on a document that was never saved | Give an absolute `path` | `circuit_file {"action": "save", "path": "..."}` |
| `render_failed` | error | The SVG exporter could not load, or the image could not be encoded | Retry with `format: "png"` | `circuit_render` |
| `result_too_large` | error (server) | An SVG render or an export over the 60 000-character tool-result limit | `png` or a lower `scale`; `save` to a file, or read with `circuit_get` pages | The same tool with the smaller form |

### Model definitions

Errors of `defineModel` edits, of `models` entries of `circuit_import` and of elements that name a model. The message names the field (`edits[0].model.parameters.forward_voltage`, `circuit.models[1].modelText`); the call changed nothing.

| Error and field | Typical cause (message) | Fix | Confirm with |
|---|---|---|---|
| `name_taken` on `model` | "exists in the session with a different definition": the name was defined before with other values; "reserved by an internal model" | Define a new name, then `set` the elements' `model` / `model_name` to it | `circuit_types {"models": "diode", "model": "<name>"}` |
| `name_taken` on a subcircuit | The same source, defined again after it ran: the model line holds its element state | Define a new name; or build the block once and reuse that model | As above |
| `name_taken` on a line of imported content | "Line 2: the diode model ... exists ... with a different definition": text or JSON content whose model differs from the session's | Rename the model in the content; to load a file's models as the editor does, `circuit_file {"action": "open"}` it | `circuit_import` again |
| `unknown_model` on `from` | A `from` that names no listed model of that kind | Pick a name from `circuit_types {"models": "transistor"}`, or omit `from` | The same edit again |
| `invalid_value` on `name` | "is not a valid model name": spaces or a leading `-` | 1–40 characters: a letter or digit, then letters, digits, `_ . + -` | The same edit again |
| `invalid_value` on `parameters.<key>` | A value out of range ("must be > 0"); `forward_voltage` without `forward_current` ("needs forward_current"); `forward_voltage` with `emission_coefficient` or `series_resistance` | Give `forward_voltage` and `forward_current` together (the simple form), or the SPICE keys without `forward_voltage` | The same edit again |
| `unknown_property` on `parameters.<key>` | A key the kind does not have (`vf`); the hint lists the keys | Use a listed key | The same edit again |
| `invalid_value` on a field | A field the kind does not take: `from` on a logic or subcircuit model, `rules` on a diode; a required field missing ("`rules` is required") | Give the fields of that kind (elements reference, Models) | The same edit again |
| `invalid_value` on `rules[<i>]` | "does not parse: Model must have 1 digits on right side": the left side needs one character per input (then optionally one per output), the right side one per output | Fix that line; the hint states the lengths for this model | The same edit again |
| `invalid_value` on `inputs[<i>]` / `outputs[<i>]` | "is not a valid pin name" (over 8 characters, a space); "is empty after its markup is removed" (`"CLK"`, `"/"`); "repeats the pin name" | 1–8 characters of `A-Z a-z 0-9 / # : _ + -`, unique across both sides; a clock input as `CLK:C` | The same edit again |
| `invalid_value` on `source` | "a subcircuit cannot be built from the document it is defined in"; "device has no external inputs/outputs" (no label); "node b can't be connected to ground"; "node c is not used" (a label on no element); "some nodes are unconnected": a part with no path to the block's ground (in a block without ground, a second floating part; the editor's Create Subcircuit decides the same); also the reasons of a built model's contents: "inner model x unknown", "unknown element class C in the node list", "a Subcircuit inside uses the model being defined" (recursion), "the node allocation of the source circuit failed" (a wire loop with recovery off), "the model does not load" | Build the block in its own document and name that one; one `LabeledNode` per external pin, none on ground, each on a used net; join or delete stray parts (a block without ground may still keep one unconnected part: delete it anyway); define inner models first, remove the nested block or the loop | `circuit_connectivity` of the source; the same edit again |
| `unknown_document` / `busy` on `source` | The source handle was closed; a run is going on in the source | List documents; wait for the run | `circuit_documents {"action": "list"}` |
| `invalid_value` on `modelText` | "inner model led-x unknown": a subcircuit line uses a model that is neither in the session nor earlier in the list; a line whose first token or name does not match; logic rules that do not parse; a subcircuit without pins | List the inner models first (dependencies first, as `circuit_get` returns them), or define them before; pass the line exactly as `circuit_get` returned it | The same import again |
| `invalid_value` on an element's `model` / `model_name` | "names no diode model of the session": the model is not defined (yet), or a part number such as "BAT54"; the hint lists the available names | Put the `defineModel` edit before the `add`/`set` in the same batch (or the entry in `models`), or use a listed name | `circuit_types {"type": "LED"}` → the key's `choices` |
| `value_adjusted` (warning) on `circuit_file open` | The file names a model the session lacks, or has a `models` entry the app cannot load: it was loaded as the editor loads it (an empty logic model, the entry skipped) | Check the named elements; define the missing model and `set` it | `circuit_get` → `models` |

## Symptoms without an issue code

**A flat 0 V trace.**
- **Floating node.** Floating nodes read 0 V instead of failing: look for `dangling_post` or `isolated_group` in `circuit_connectivity`.
- **Wrong net.** The probe names an unlabelled `$k` net that is not the node you meant: label the node and probe the label.
- **Source off.** The source is at 0: check `max_voltage`, a `LogicInput` at `position: 0`, a `Switch` at `"open"`.
- **Polarity.** A diode, LED or source drawn the other way round: compare with a pattern, or `circuit_read` both ends.
- **Window.** The probe records from `recordFrom`: check `stats.samples` and `tStart`/`tEnd`.
- **Current source idle.** A `current_source_no_path` warning: the source has no return path and drives 0 A.
- **Model not applied.** After a `defineModel`, a part keeps the model it names: an LED still drops 1.8 V until its `model` is `set` to the new name (`circuit_get` shows the `model` in use).

**An oscillator that never starts.**
- **Start state.** A run with `reset: true` starts from initial conditions, which can be a balanced state that never tips; a fresh import starts from the state saved in the circuit instead. Compare both, and break the symmetry (a slightly different value in one branch, an initial capacitor voltage).
- **Too short.** The run does not reach the first cycle: the first 555 cycle is longer than the rest, and a relaxation oscillator first charges from 0 V. Run longer, with `recordFrom` after the start.
- **Too coarse.** The time step is too large for the edges: reduce it.
- **Missing parts.** The 555 `rst` is not at the supply, or `ctl` is left open (`dangling_post`).

**A result that changes with the time step.**
- **Step too large.** With `autoTimeStep` the step halves only when Newton iteration fails; there is no error control. Halve `maxTimeStep` and re-run with `reset: true`; keep the step at which the measurement stops changing (within 1 %).
- **Rule of thumb.** The step should be at most 1/50 of the smallest RC or L/R constant and of the period of the highest frequency of interest.

**A slow run.**
- **Steps.** `steps = span / time step`. Small circuits run at roughly 10 000–60 000 steps per second, large transistor circuits at 1 000–2 000. A run of 100 000 steps takes seconds; a million is too many.
- **Fixes.** Raise the time step within the rule above, shorten the span, or chain runs without `reset`.
- **Convergence.** A circuit that keeps failing to converge drops to under 100 steps per second: look for `convergence_failed` and `recovering: true` in `circuit_diagnostics`.
- **Visible tab.** A free-running visible tab slows other runs: `circuit_sim {"action": "stop"}` on it if the user agrees.
