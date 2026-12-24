---
skill: element-definition-format
domain: elements
topics: [element-definition, behaviour-language, verilog-a, limiting, autodiff, spice-import, catalogue-export, svg-symbol, native-comparison]
source: research
updated: 2026-12-24
---

# Describing Elements as Data

## Context

**When to use:** designing or writing element definitions outside Java, importing component models, or checking an element's equations against the native class. Evidence and options: [element-definition-format.spike.md](../../../docs/element-definition-format.spike.md). The form of a definition is specified in [element-definitions.sp.md](../../../docs/element-definitions.sp.md) (SP_EDF). Nothing of this is built into the application yet.

## Key concepts

- **Two halves.** The interface (symbol, saving, dialogs, constructors) is about 60 % of the element code, the physics about 17 %. The interface can move to data without any behaviour language.
- **Derive the matrix entries.** Write currents and voltages of branches; get conductances by differentiating the equations. Hand-written derivatives are where native elements go wrong (`TriodeElm` swaps `gm` and `Gds`).
- **Limiters belong to the language.** A plain expression diode does not converge in this solver. Three were enough for twelve elements: junction (`pnlim`, as `Diode.limitStep`), maximum change per iteration (`dvlim`, as in `MosfetElm`), and range (`rglim`: clamp to where the function is not flat, then a maximum change) for high-gain outputs such as op-amps.
- **A limiter needs a correction term.** Linearize at the limited value, then add slope × (real argument − limited value). Carrying that difference through the chain rule like one more derivative does it for any expression.
- **State changes only between iterations' steps.** Decide switches, edges and thresholds in a start-of-step section from the last accepted voltages; update `ddt`/`idt` memory only on an accepted step.

## Usage in this project

- **Export what the application knows:** Agent API `listTypes` + `describeType` for pins and parameters, `render {format: "svg"}` on a one-element circuit for a draft symbol. `Optocoupler` is not in the catalogue.
- **Compare with a native element without drawing a circuit:** put each element 20 cells apart and a `LabeledNode` with the net name on every post (`Ground` for `gnd`); post offsets come from `derivedPostsAtDefault`. Then `simControl configure` with `autoTimeStep: false` and `run {reset: true}` with net probes. Kit: `.dev_flow/cache/element-def-spike/`.

- **Frames of a symbol.** The Agent API's cell frame has `y` down (`ANDGate` `in1` is at (0, 1)); `interpPoint(a, b, f, g)` with positive `g` goes up for an element pointing right. SP_EDF's `axis` frame follows the cell frame, so `y` = −`g`/16.
- **Pin names of built-in types are not identifiers** (`A+`, `C-`, `Q0`, `O_2`; 186 names in the catalogue), while all 196 property keys are lower-case identifiers. A definition therefore has a pin `name` and a separate `id` for expressions.
- **SPICE dialects disagree on powers** (read from the manuals, 2026-12): in ngspice B sources `x^y`, `x**y` and `pow(x,y)` are `pow(|x|, y)` and `pwr` keeps the sign; in LTspice `x^y` is a logic XOR, `x**y` is the power, `pwr` is `|x|^y` and `pwrs` keeps the sign. `log` is the natural logarithm in both. An importer must ask for the dialect instead of guessing ([SP_MXC_DEC_03](../../../docs/model-exchange.sp.md#SP_MXC_DEC_03)).
- **What the built-in models keep.** Diode: `IS`, `RS`, `N`, `BV`. Transistor: twelve Gummel–Poon values without capacitances and resistances; the gain `BF` is the element's `beta`, not a model value. MOSFET and JFET have no models: `ids = beta/2·(vgs − vt)²` in saturation, so SPICE `KP·W/L` = `beta` and JFET `BETA` = `beta`/2.

## Pitfalls

1. `Expr` has one output, fixed names, numerical derivatives and no limiting: do not build a device language on it.
2. Interpreting is 3–15 times slower per device than hand-written code. Evaluating both sides of conditions costs most.
3. Equations and scripts are translated into JavaScript by the application's own translator (developer's decision, C_EBL_DEC_04). Never pass the author's text to the page: only names and actions the translator knows may appear in the result. ITEM-15 must permit generated code.
4. Native elements stop iterating at loose tolerances (0.01 V or 1 %). A small difference is not proof that the definition is wrong; solve the equations exactly for one point.
5. SPICE dialects differ, `m`/`M` means milli there and mega in `UnitParser`; vendor models may forbid redistribution, so keep licence and origin with a definition.

## References

- `client/Diode.java`, `client/Expr.java`, `client/element/MosfetElm.java`, `client/agent/Catalogue.java`
- Verilog-AMS manual: https://www.accellera.org/images/downloads/standards/v-ams/VAMS-LRM-2023.pdf (`$limit`, `ddt`, events)
- Sibling skills: `element-authoring.md`, `../simulator/newton-raphson-loop.md`, `../io/json-format.md`
