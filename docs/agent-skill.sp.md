# Circuit Authoring Skill — Specification  {#SP_AGS}

> **Code:** SP_AGS
> **Status:** draft
> **Created:** 2026-10-01
> **Updated:** 2026-10-04
>
> **Concept:** [C_AGS](./agent-skill.concept.md)
> **Depends on:** [SP_AGA](./agent-api.sp.md), [SP_MCP](./mcp-server.sp.md), [SP_MCB](./mcp-bridge.sp.md)
> **Used by:** —
> **Plan:** [agent-skill.plan.md](./agent-skill.plan.md)
>
> This specification defines the content contract of the `circuitjs-circuits` agent skill: directory layout, entry-file frontmatter and sections, required content of each reference file, the eval format and pass rule, and installation. Read it to write the skill, to review a skill change, or to keep it in step with a tool change.

## Contents

- [01. Data Structures](#SP_AGS_01) — directory layout, frontmatter, eval scenario format
- [02. Contracts](#SP_AGS_02) — required content of the entry file and each reference
- [03. Validation Rules](#SP_AGS_03) — size, naming, accuracy and consistency rules
- [04. State Transitions](#SP_AGS_04) — skill versioning against tool versions
- [05. Verification Criteria](#SP_AGS_05) — eval set, pass rule, consistency checks
- [06. Reversibility](#SP_AGS_06) — uninstall

## 01. Data Structures  {#SP_AGS_01}

> Implements: [C_AGS_02](./agent-skill.concept.md#C_AGS_02)

### 01_01. Directory layout  {#SP_AGS_01_01}

    circuitjs-circuits/
    ├── SKILL.md                     # entry (§02_01)
    ├── reference/
    │   ├── geometry.md              # §02_02
    │   ├── elements.md              # §02_03
    │   ├── diagnostics.md           # §02_04
    │   ├── patterns.md              # §02_05
    │   └── simulation.md            # §02_06
    ├── hosts/
    │   ├── claude-code.md           # connection snippets (§02_07)
    │   └── claude-desktop.json
    └── evals/
        ├── evals.json               # scenario list (§01_03)
        ├── fixtures/                # circuits used as starting points (JSON v2 or text)
        └── check.mjs                # checker runner using the bridge CLI

### 01_02. SKILL.md frontmatter  {#SP_AGS_01_02}

| Field | Type | Required | Constraints | Value |
|-------|------|----------|-------------|-------|
| name | string | yes | ≤ 64 chars, `[a-z0-9-]`, no vendor names | `circuitjs-circuits` |
| description | string | yes | ≤ 1024 chars, third person, states what and when | Builds, edits, simulates, measures and debugs circuits in the CircuitJS1 desktop simulator through its MCP tools (`circuit_*`). Load it before the first `circuit_*` call of any CircuitJS1 task — designing, drawing, simulating or measuring a circuit, and also changing component values of, retuning or repairing a circuit already open in a CircuitJS1 document, even a one-value change. Also use it for circuits in CircuitJS1 or Falstad format. |

### 01_03. Eval scenario  {#SP_AGS_01_03}

`evals.json` = `{version: string, scenarios: Scenario[]}`.

| Field | Type | Required | Description |
|-------|------|----------|-------------|
| id | string | yes | Kebab-case unique ID |
| kind | `"build"` \| `"tune"` \| `"debug"` | yes | Scenario class |
| prompt | string | yes | Task text given to the agent verbatim |
| fixture | string? | no | File under `fixtures/` loaded into a new document before the agent starts |
| checks | Check[] | yes | Evaluated after the agent finishes, through the bridge CLI |

Check (discriminated by `type`):
| type | Fields | Passes when |
|------|--------|-------------|
| connectivity_clean | — | `circuit_connectivity` of the agent's document has 0 `error` issues |
| element_count | `elementType`, `min`, `max?` | Count of that type within bounds |
| measure | `probe: ProbeSpec`, `run: {span, recordFrom?, maxPoints?}` (the checker always runs with `reset: true`, so `recordFrom` counts from t = 0), `stat` (a ProbeStats field), `compare: "approx" \| "atLeast" \| "atMost"` (default `approx`), `target: number`, `tolerance: number` (relative, for `approx`) | `approx`: `|stat − target| ≤ tolerance × |target|`; `atLeast`: `stat ≥ target`; `atMost`: `stat ≤ target` |
| checkpoint_exists | `minCount` | At least `minCount` agent checkpoints in history |
| no_solver_stop | — | `circuit_diagnostics.stopped = false` after the measure runs |

Document selection: a scenario with a `fixture` loads it into a new document whose handle the runner appends to the prompt ("The circuit is open in document <doc>."), and its checks read that document. A scenario without a fixture is checked against the most recently created document. Because the fixture prompt names the document, the golden rule "work in a new document unless told otherwise" holds.

## 02. Contracts  {#SP_AGS_02}

### 02_01. SKILL.md sections  {#SP_AGS_02_01}

> **Criticality:** critical

In this order, total ≤ 250 lines:

1. **Purpose and scope.** One paragraph on what the skill covers. Excluded: PCB layout, frequency-domain analysis.
2. **Golden rules.** At most 10 bullets:
   - coordinates in grid cells, whole cells for new parts;
   - work in a new document unless told otherwise;
   - an explicit ground in every circuit;
   - label every net you will probe;
   - draw a readable schematic: wires and symbols meet only at posts (`symbol_overlap`), parts axis-aligned and spaced so value texts never touch or get crossed (`text_overlap`), supply on top, ground below, labels on short leads pointing away;
   - no simulation while the connectivity report has errors;
   - defaults are generic: define a model (`defineModel`, or `models` of an import) when a part's real behaviour matters — a coloured LED, a specific diode or BJT, a logic function the catalogue lacks, a reused block — with the model listing call and the create-only rule;
   - measure, never assume;
   - checkpoint with a comment after each logical change;
   - never fix the user's unrelated issues unasked.
3. **Workflow checklist.** A copyable checklist of the ten steps of [C_AGS_03_01](./agent-skill.concept.md#C_AGS_03_01), each naming the tool it uses; the placing step puts models first, and the look at the drawing of step 10 is a checklist step of its own before the report (11 steps): call `circuit_layout` before reporting, together with the render look (`circuit_render`); fix every `text_overlap` and what the image shows.
4. **Debug loop.** Read `circuit_connectivity` and `circuit_diagnostics`, look up the issue code in `reference/diagnostics.md`, fix, then re-check.
5. **Tool map.** A table of the 15 `circuit_*` tools (`circuit_layout`: the text layout check, before reporting a drawing) and 3 `bridge_*` tools, each with a one-line use. Tools are named as `circuitjs:<tool>` for host-qualified references. The `circuit_edit` row names every edit op (`defineModel` included), the `circuit_import` row the AgentCircuit keys (`models` included), the `circuit_types` row the model listing.
6. **References index.** One line per reference file saying when to read it.

### 02_02. reference/geometry.md  {#SP_AGS_02_02}

It must contain:
- **Units and axes.** The cell unit, the half-cell lattice, and the axis directions (x right, y down).
- **Defining points.**
  - `single` elements: one point.
  - `two_point` elements: `start`/`end` are the posts.
  - `derived` elements: posts are computed. Three worked examples, each with the resulting `posts` from an `applyEdits` reply: a horizontal NPN transistor, an op-amp, an 8-pin chip.
- **Grid-sized parts.** Catalogue sizes and derived pin offsets describe standard-grid documents. In a small-grid document some parts (potentiometer, SCR, triac, tapped transformer, transmission line, wattmeter, real op-amp rails) place their posts differently. Always take post positions from the `posts` of the `circuit_edit`/`circuit_get` reply before wiring ([SP_AGA_03_01](./agent-api.sp.md#SP_AGA_03_01)).
- **Connection rule.** Only coincident posts connect. A post on a wire body does not connect. Split the wire at the junction instead.
- **Labels.** A same-named label joins nets. Label names become net names.
- **Layout style.**
  - Signal flows left to right.
  - The supply rail sits at the top and ground at the bottom.
  - Parts are 3–4 cells long, with 2-cell spacing between parallel branches.
- **Where texts sit** ([SP_AGA_03_13](./agent-api.sp.md#SP_AGA_03_13)). A value text sits beside the middle of its part: above a horizontal part, right of a vertical part, left of a vertical voltage source. A label's text sits beyond the end of its stem. A chip's pin names sit inside the chip. Keep wires and other parts at least one cell from these texts; `circuit_layout` reports a text that is crossed or touched (`text_overlap`).
- **Worked example.** One complete AgentCircuit (an RC low-pass), with every coordinate shown.

### 02_03. reference/elements.md  {#SP_AGS_02_03}

- **Table.** The most-used types (the required list below, 26 types), one row each: type, pins, geometry kind, default size, key properties with units, and one typical value.
- **Required types.** The table must include the canonical catalogue names (aliases noted) of: resistor, capacitor, inductor, wire, ground, DC and AC voltage sources (`VoltageSourceDC`, `VoltageSourceAC`), current source, diode, LED, Zener (`ZenerDiode`, alias `Zener`), NPN/PNP transistors (`TransistorNPN`, `TransistorPNP`), N/P MOSFETs (`NMOS`, `PMOS`, aliases `MosfetN`, `MosfetP`), `OpAmp`, `Switch`, `Potentiometer`, `LabeledNode`, a rail, `LogicInput`, `LogicOutput`, AND/OR gates (`ANDGate`, `ORGate`, aliases `AndGate`, `OrGate`), `Inverter`, `Timer555`. `element_count` checks use canonical names only. Every name is checked against `circuitjs://catalogue` ([§05_03](#SP_AGS_05_03)), and the canonical name is the one `describeType` returns.
- **Models.** A section on [SP_AGA_01_13](./agent-api.sp.md#SP_AGA_01_13) models for the four kinds (`diode`, `transistor`, `logic`, `subcircuit`) and the element keys that name them (`model`, `model_name`):
  - when to define a model instead of using a built-in one, and that an element `model` the session lacks is rejected, never replaced silently;
  - how to define: the `defineModel` edit before the `add`/`set` that uses it in one batch, or the AgentCircuit `models` list; the listing calls (`circuit_types` `models`, `model`);
  - per kind, the ModelSpec fields and parameter keys with their value kinds: diode simple form (`forward_voltage` at `forward_current`) and SPICE keys; transistor keys with `"inf"`; logic inputs, outputs, rule syntax, pin markup and limits; subcircuit `source` document, labels as pins (order, sides), `showLabel`, source errors, inner models first;
  - typical LED forward voltages by colour at 20 mA (red ≈ 1.8–2.0 V, yellow ≈ 2.0–2.1 V, green ≈ 2.1 V GaP / 3.0 V InGaN, blue and white ≈ 3.0–3.2 V);
  - models and files: create-only names (identical re-definition = `existing`, a new name to change, then `set`), a subcircuit's identity includes its elements' saved state, JSON 2.2 carries the models, `circuit_import` of content with a differing model is `name_taken`, `circuit_file open` loads models as the editor does.
- **Pointer.** A closing line points to `circuitjs://catalogue` for every other type and for exact property lists.

### 02_04. reference/diagnostics.md  {#SP_AGS_02_04}

- **One row per code.** Every issue code in [SP_AGA_03_05](./agent-api.sp.md#SP_AGA_03_05), [SP_AGA_03_06](./agent-api.sp.md#SP_AGA_03_06) and [SP_AGA_03_13](./agent-api.sp.md#SP_AGA_03_13) gets a row with:
  - code;
  - severity;
  - typical cause in this simulator;
  - fix steps;
  - the tool call that confirms the fix.

  The text layout codes of `circuit_layout`: `text_overlap` (move or flip the part, keep one cell clear of the text, shorten a label; confirm with `circuit_layout`), and `text_not_covered` (those elements' texts are not checked: look at the render for them).
- **Model definitions.** A section with one row per model error an agent can meet, each with the field the message names, the typical cause (message text), the fix and the confirming call: `name_taken` (a different definition, an internal name, a subcircuit source after a run, a model line of imported content — with the `circuit_file open` hint), `unknown_model` (`from`), `invalid_value` on `name`, `parameters.<key>`, fields of another kind, `rules[<i>]`, `inputs[<i>]`/`outputs[<i>]`, `source` (each source reason, plus `unknown_document`/`busy`), `modelText` (inner model unknown, bad line, no pins) and an element's `model`/`model_name`; `unknown_property` on `parameters.<key>`; the `value_adjusted` warning of `circuit_file open`.
- **Symptoms section.** Covers symptoms that carry no issue code:
  - flat 0 V trace;
  - an oscillator that never starts;
  - a result that changes with the time step;
  - a slow run.

### 02_05. reference/patterns.md  {#SP_AGS_02_05}

- **Patterns.** At least 11: divider, RC low-pass, RLC resonance, half-wave rectifier with filter, transistor common-emitter stage, op-amp inverting and non-inverting stages, 555 astable, logic gate with LED, LED with a defined model, a custom-logic block, a subcircuit block.
- **Contents of each pattern:**
  - an AgentCircuit in cells;
  - the expected measurements, with formulas;
  - the probes to set.
- **Patterns with models.** A pattern that uses a model carries its definition in the AgentCircuit `models` list, so the block imports alone into a fresh session (a subcircuit as the `modelText` that `circuit_get` returns). The subcircuit pattern also shows the source document and the `defineModel` batch with the pins it yields.

### 02_06. reference/simulation.md  {#SP_AGS_02_06}

- **Time step.** The maximum time step should be at most 1/50 of the smallest RC or L/R constant and at most 1/(50·f) of the highest frequency of interest.
- **Run spans.** Run at least 5 τ before measuring settled values. Use `recordFrom` to skip start-up transients.
- **Operating point.** Use `mode: "settle"` to find it.
- **Measurements from probe stats.** How to derive:
  - frequency and duty from `frequency`/`dutyCycle`;
  - gain from the ratio of peak-to-peak values;
  - ripple from the peak-to-peak value at the output;
  - rise time from `riseTime`.
- **Budgets.** How to choose `budgetMs`, and what to do after `budget_exhausted` and `settle_timeout`.

### 02_07. hosts/  {#SP_AGS_02_07}

- **`claude-code.md`.** Covers:
  - the direct HTTP command (`claude mcp add --transport http circuitjs http://127.0.0.1:7311/mcp`);
  - the bridge alternative (`claude mcp add circuitjs -- circuitjs-mcp --launch`);
  - installing the skill directory into the skills location.
- **`claude-desktop.json`.** An `mcpServers` entry `{"circuitjs": {"command": "circuitjs-mcp", "args": ["--launch"], "env": {"CIRCUITJS_APP": "<absolute path of the app executable>"}}}` — Claude Desktop does not inherit shell environment variables.

## 03. Validation Rules  {#SP_AGS_03}

### 03_01. Size and form  {#SP_AGS_03_01}

- `SKILL.md` ≤ 250 lines; each reference ≤ 400 lines; a reference over 100 lines starts with a table of contents.
- References are linked only from `SKILL.md` (one level deep).
- Every coordinate in examples is on the half-cell lattice, and every example circuit uses whole cells only.

### 03_02. Accuracy  {#SP_AGS_03_02}

> **Criticality:** critical

- Every type, pin and property key named in the skill exists in `circuitjs://catalogue` of the matching app version.
- Every AgentCircuit in the skill imports with `ok = true` and `connectivity.errorCount = 0`.
- Every issue code named exists in SP_AGA or among the server issue codes of SP_MCP (`result_too_large`), and every SP_AGA issue code appears in `diagnostics.md`.
- Every tool and argument named exists in the SP_MCP tool catalogue.
- Every ModelSpec and ModelText in the skill has the fields of its kind, a valid name, and the parameter keys of the [SP_AGA_01_13](./agent-api.sp.md#SP_AGA_01_13) value table; every model an example circuit names is built in or defined in that circuit's `models`.

## 04. State Transitions  {#SP_AGS_04}

### 04_01. Skill version  {#SP_AGS_04_01}

The skill carries a version `MAJOR.MINOR` in `evals/evals.json` and a compatibility line in `SKILL.md` ("works with toolsVersion x.y", [SP_MCP_06_01](./mcp-server.sp.md#SP_MCP_06_01)).

| Event | Effect |
|-------|--------|
| Tool or argument renamed/removed (server breaking change) | Skill MAJOR+1; compatibility line updated; all evals re-run |
| New tool, new issue code, new property | Skill MINOR+1; references updated; consistency checks re-run |
| Wording change only | No version change; consistency checks re-run |

## 05. Verification Criteria  {#SP_AGS_05}

### 05_01. Eval set  {#SP_AGS_05_01}

| id | kind | Prompt (summary) | Checks |
|----|------|------------------|--------|
| rc-lowpass-1k | build | Build an RC low-pass filter with a 1 kHz cut-off, driven by a 1 V-amplitude sine at 1 kHz, output net labelled `out` | connectivity_clean; element_count Resistor ≥ 1, Capacitor ≥ 1; measure net `out` peakToPeak approx 1.414 V (tolerance 0.1, recordFrom 5 ms, span 10 ms); checkpoint_exists ≥ 1 |
| led-driver-10ma | build | Drive a red LED from 5 V with 10 mA | connectivity_clean; measure the LED's current final approx 0.010 A (tolerance 0.15, span 10 ms); no_solver_stop |
| fix-broken-amp | debug | Fixture: common-emitter amplifier (input 0.1 V peak-to-peak at 1 kHz, output net `out`) with a dangling base resistor and no ground; make it amplify | connectivity_clean; measure net `out` peakToPeak atLeast 0.5 V (recordFrom 10 ms, span 20 ms); no_solver_stop |
| tune-divider | tune | Fixture: divider giving 3.0 V from 9 V at net `out`; change it to give 3.3 V within 2 % | measure net `out` final approx 3.3 V (tolerance 0.02, span 1 ms); checkpoint_exists ≥ 1 |
| green-led-model | build | Drive a green LED (datasheet: 2.1 V at 20 mA) from 5 V at 20 mA | connectivity_clean; measure the LED's current final approx 0.020 A (tolerance 0.1, span 10 ms); measure the LED's voltage final approx 2.1 V (tolerance 0.03, span 10 ms) — the built-in red LED reads 1.85 V there, so only a defined model passes; no_solver_stop |

### 05_02. Pass rule  {#SP_AGS_05_02}

- **Pass.** A scenario passes when all its checks pass.
- **Releasable.** A skill change is releasable when every scenario passes in at least 2 of 3 runs, on each of at least two model sizes.
- **Recording.** Results are recorded per skill version in `evals/results.md`.

### 05_03. Consistency checks  {#SP_AGS_05_03}

| Check | Method |
|-------|--------|
| Catalogue names | Script extracts type/pin/property names from the references and verifies them against `circuitjs-mcp read circuitjs://catalogue/<type>` |
| Example circuits | Script imports every AgentCircuit block through `circuitjs-mcp call circuit_import` into a scratch document and asserts `ok` and zero errors |
| Issue code coverage | Script diffs codes in `diagnostics.md` against the SP_AGA code list |
| Tool coverage | Script diffs tool names in `SKILL.md` against `circuitjs-mcp tools` |
| Model specs | Script checks every ModelSpec/ModelText of the skill (AgentCircuit `models`, `defineModel` edits, inline `{"kind": …}` snippets) against the [SP_AGA_01_13](./agent-api.sp.md#SP_AGA_01_13) fields of its kind, the ModelName and pin-name patterns, rule-line limits and rule shape (`left=right` with the widths of the rule parser), and the value-table keys, and requires an example of each kind; live, every `model`/`model_name` of an example circuit must be built in (`circuitjs-mcp call circuit_types {"models": "all"}`) or defined in that circuit's `models` |

### 05_04. Edge Cases and Boundaries  {#SP_AGS_05_04}

| Case | Expected behavior |
|------|-------------------|
| App older than the compatibility line | The skill tells the agent to compare the server's `toolsVersion` (in the server instructions and instance record) with its compatibility line, and to report a mismatch instead of guessing tool names |
| App at toolsVersion 1.6 (the skill's line is 1.7; no `cycles`) | Partial compatibility: the skill tells the agent to record many cycles for a mean power |
| App at toolsVersion 1.5 (the skill's line is 1.7; subcircuit pins `pin1`…`pinN`, no `example`, no `part` of a probe, no `detail`, no `no_dc_path`) | Partial compatibility: as for 1.6, and the skill names the older forms and tells the agent to check biases and the time step itself |
| App at toolsVersion 1.4 (the skill's line is 1.7; no `wire` edit, no `rewire`) | Partial compatibility: as for 1.5, and the skill tells the agent to add `Wire` elements with their corners |
| App at toolsVersion 1.3 (the skill's line is 1.7; no `sweep`, `sampleAt`, `dcOnReset`, `not_solved`) | Partial compatibility: as for 1.4, and the skill tells the agent to set each value and run again, and to find the operating point by a settle run |
| App at toolsVersion 1.2 (the skill's line is 1.7; no `circuit_sim` `solver`) | Partial compatibility: as for 1.3, and the skill tells the agent not to compare solve paths (no `solver` action or block) |
| App at toolsVersion 1.1 (the skill's line is 1.7; no `circuit_layout`) | Partial compatibility: as for 1.2, and the skill tells the agent to do the render look only (`circuit_render`), without the text layout check |
| App at toolsVersion 1.0 (the skill's line is 1.7) | Partial compatibility: as for 1.1, and the skill tells the agent to work without model definitions (`defineModel`, `circuit_types` `models`), which a 1.0 app may lack, and to ask the user to update the app when the task needs a model |
| Host without the bridge and without HTTP support | The skill tells the user how to connect (hosts/ files) and stops |

### 05_05. Integration Scenarios  {#SP_AGS_05_05}

| Scenario | Preconditions | Steps | Expected result |
|----------|--------------|-------|-----------------|
| Claude Code over HTTP | App running; skill installed; server added with `claude mcp add --transport http` | Ask for the RC low-pass of `rc-lowpass-1k` | The skill triggers; the agent works in a new document; checks of `rc-lowpass-1k` pass |
| Claude Desktop over the bridge | Desktop config from `hosts/claude-desktop.json`; app not running; `CIRCUITJS_APP` set | Ask for the LED driver | The bridge launches the app; checks of `led-driver-10ma` pass |
| Eval runner | App running; bridge on PATH | `node evals/check.mjs` after an agent session | Per-scenario pass/fail JSON; exit 0 only when all pass |

## 06. Reversibility  {#SP_AGS_06}

### 06_01. Rollback Strategy  {#SP_AGS_06_01}

| Aspect | Rollback approach |
|--------|-------------------|
| Data/state changes | None |
| Artifacts | The skill directory in the host's skills location; removing it uninstalls the skill |
| Dependent modules | None |
| External contracts | The skill name `circuitjs-circuits` is how hosts trigger it; renaming is a MAJOR change |

## Changelog

| Date | Change |
|------|--------|
| 2026-10-01 | Initial version |
| 2026-10-03 | PL_AGS Phase 4: description widened to open-circuit edits and "load before the first `circuit_*` call" (eval round 1–2: agents skipped the skill on one-value changes and missed the checkpoint) |
| 2026-10-02 | PL_AGS Phase 1: the elements table covers the required list (26 types) instead of "the 25 most-used" |
| 2026-10-01 | Review round 2: canonical names, checker reset, desktop env snippet |
| 2026-10-01 | Review round 1: fixture document selection, canonical type names, toolsVersion compatibility, integration scenarios |
| 2026-10-04 | Skill content for agent model definitions (diode/transistor: SKILL.md rule "Defaults are generic", elements.md Models section, patterns.md pattern 10) pulled forward into PL_AGA Phase 11; the SP_AGS spec rows follow in PL_AGA Phase 15 |
| 2026-10-04 | PL_AGA Phase 15: model content of the skill specified — §02_01 golden rules (10, with the readable-schematic and model rules), checklist (11 steps, render look), tool-map rows; §02_03 Models; §02_04 Model definitions; §02_05 11 patterns (custom logic, subcircuit) self-contained with `models`; §03_02 model accuracy; §05_01 `green-led-model`; §05_03 Model specs check; skill version 1.1, compatibility line toolsVersion 1.1 with a §05_04 row for a 1.0 app (no model definitions used) |
| 2026-10-04 | PL_AGA Phase 16a: text layout check in the skill — §02_01 golden rule names `text_overlap`, checklist step 10 calls `circuit_layout` before reporting together with the render look, tool map of 15 tools; §02_02 where texts sit; §02_04 rows for the §03_13 codes (`text_not_covered`: look at the render); §05_04 row for a toolsVersion 1.1 app (render look only); skill version 1.2, compatibility line toolsVersion 1.2 |
| 2026-10-05 | PL_SLV Phase 5: toolsVersion 1.3 (`circuit_sim` action `solver`, the `solver` block); skill version 1.3, compatibility line toolsVersion 1.3 with a §05_04 row for a 1.2 app; the simulation reference notes large circuits and the solve paths |
| 2026-12-26 | toolsVersion 1.4: sweep, values at given times, DC operating point, `not_solved` in the skill; §05_04 row for a 1.3 app (task_20261226_130000_agent-friction) |
| 2026-12-26 | toolsVersion 1.5: `wire` and `rewire` in the skill; §05_04 row for a 1.4 app (task_20261226_180000_routed-wires) |
| 2026-12-26 | toolsVersion 1.6: subcircuit pins by labels, parts inside, examples by name; §05_04 row for a 1.5 app (task_20261226_190000_agent-friction-rest) |
| 2026-12-27 | toolsVersion 1.7: `cycles`; §05_04 row for a 1.6 app (task_20261227_085000_led-converter) |
