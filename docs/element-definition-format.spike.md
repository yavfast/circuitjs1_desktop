# Spike: Circuit elements and their logic in a code-independent, importable format

> **Status:** concluded
> **Created:** 2026-12-24
> **Updated:** 2026-12-24
> **Author:** main
> **Time-box:** 1 session; ≤ 15 external sources relied on; one throwaway prototype in the scratch area against the existing `target/site` build (no GWT rebuild, no source edits)
> **Scope:** codebase + external + prototype
> **Mode:** single (split by sub-question, not by lens)
>
> **Target concept:** [C_EDF](./element-definitions.concept.md), [C_EBL](./behaviour-language.concept.md), [C_MXC](./model-exchange.concept.md) (epic [E_EAD](./elements-as-data.epic.md))
> **Serves:** —
> **Question(s):**
> 1. **What is in the code.** What does an element class hold besides its physics, how many of the element types could be described by data, in which forms of behaviour, and which mechanisms for user-defined elements already exist?
> 2. **Prior art.** Which formats describe a component together with its behaviour independently of one simulator, which part of a component does each cover, and which could this project import or export?
> 3. **Fit.** Which format and which run-time host (interpreter, generated JavaScript, WASM, subcircuits only) reproduce the native elements closely enough, at what speed, under the project's constraints (GWT, content security policy, untrusted circuit files, layering rules)?

## Context

The developer wants circuit elements and their logic described in an independent format, so that they are separated from the code and can be imported and exported. Today every element type is a Java class compiled into the application: symbol, pins, parameters, edit rows, two file formats and the equations live in the same class. A new element needs a new release. Users can already define some elements themselves (subcircuits, custom logic, diode and transistor models, expression sources), and those definitions travel with a circuit, but each has its own encoding.

The framework map already names two missing abstractions in this area: a single table of element types (**ElementRegistry**, BL-A07) and a parameter descriptor that drives saving, loading and the edit dialog (**ParamSpec**, BL-A08) — see [_framework.md](./_framework.md).

## Ambitious target

Stated before any source was read: every element is one data file that holds its symbol, pins, parameters, behaviour, state, help and its own test. The application ships its built-in elements as the same files. Java keeps the solver, one generic element and the loader. A circuit carries the definitions it uses, and a definition can come from, or go to, another simulator.

What stands in the way, as expected at the start: speed of the behaviour evaluated from data, convergence tricks written by hand in the nonlinear models, drawings that react to the simulation, elements bound to the browser (audio, files, mouse), and the danger of running logic from a file someone else wrote.

## Exploration Log

### Entry 0 — 2026-12-24 — Own ideas, before reading any source

Each is a hypothesis with the check that would confirm it.

| # | Idea | Check |
|---|---|---|
| H1 | One equation language with contributions (`I(a,b) <+ …`, `ddt`, `idt`); the matrix entries are derived from the equations automatically, so an author never writes a stamp | Describe a diode, a transistor and a capacitor that way and compare with the native elements |
| H2 | *Removes the problem:* do not describe logic at all. Every element beyond a small kernel is a circuit of kernel elements plus a symbol and parameters | Count the element types that decompose into existing ones |
| H3 | *Transferred from game engines (shader files):* one declarative block of properties gives the edit dialog, the defaults, the sliders and the saved form; a small program next to it holds the behaviour | Derive the edit rows and both file formats of several elements from one table |
| H4 | Work backwards: the running application already knows the pins, parameters and defaults of each type, so the first library can be exported from it instead of written by hand | See what the Agent API catalogue returns for each type |
| H5 | Each definition carries its own test circuit with expected values, and an import runs it | Run such a test on the prototype |

### Entry 1 — 2026-12-24 — Q1: what is in the element classes

**What was tried / researched:** every class of `client/element/` split into methods by a script and counted per concern; the step code of about 20 elements read; the element catalogue of the running build exported through the Agent API (`listTypes`, `describeType`, `render`) in headless Chromium.

**Findings:**
- **Physics is the small part.** `client/element/` holds 154 files with 29,806 lines of code. Without the shared base classes:

  | Concern | Share |
  |---|---|
  | Drawing and geometry | 24 % |
  | Text and JSON saving | 18 % |
  | Simulation | 17 % |
  | Edit dialog | 10 % |
  | Fields | 9 % |
  | Constructors | 8 % |
  | Information panel | 3 % |
  | Not assigned by the script | 10 % |

  So the interface of an element (pins, parameters, dialog, saving, symbol) is the larger thing to move into data, and it needs no behaviour language.
- **The application can already describe its elements.** The catalogue returned all 140 types with their pins, aliases and 510 parameters (234 with a unit, 252 with a label, 104 with a slider range). `render` returned an SVG for all 140 types, made only of paths, texts and one background rectangle. H4 holds: a first library can be exported from the running application. Limits: labels are matched to parameters by equal values, so half are missing, and an SVG shows one state and one size of a symbol.
- **What the 140 types need.** The grouping comes from reading the code, not from writing each definition:

  | Group | Types | Examples |
  |---|---|---|
  | Equations without memory | 41 | resistor, diode, transistors, op-amp, sources |
  | Equations with memory or per-step state | 32 | capacitor, transformer, lamp, 555, relay, motors |
  | Clocked or combinational logic | 23 | gates, flip-flops, counters, ADC |
  | Already built from other elements in the code | 7 | Darlington pairs, comparator, crystal |
  | Need arrays, variable structure or a link between two elements | 5 | SRAM, transmission line, relay coil and contact |
  | Simple physics with their own mouse handling or picture | 11 | switches, logic input, LED array |
  | Part of the application | 21 | wire, ground, label, meters, audio, scope, text |

  103 types (74 %) fit equations, logic or a subcircuit. 16 more need an extension of the format. 21 stay in code. H2 is rejected as the only mechanism: just 7 types are built from others today, and a subcircuit cannot express a new nonlinear device.
- **Five separate mechanisms already hold user-defined logic:** subcircuits (`CustomCompositeModel`), truth tables (`CustomLogicModel`), diode and transistor parameter sets, and expression sources (`Expr`). Each has its own encoding. The JSON format has carried all four model kinds in a `models` section since 2.2.
- **`Expr` cannot become the behaviour language.** It gives one output, its names are fixed, derivatives are numerical, and it has no limiting between iterations. Measured in the application: 30 diodes written as VCCS expressions did not converge (20 steps in 8 s, `convergence_failed`), while 30 native diodes ran 1001 steps in 0.6 s.

---

### Entry 2 — 2026-12-24 — Q2: prior art

**What was tried / researched:** about 13 primary sources read by a researcher, slightly over the 15-source box together with search snippets. The claims this conclusion rests on (OpenVAF to WASM, Eleclyra's script isolation, `.bspart` versioning) were checked again in the source repositories.

**Findings:**
- **No widely used format holds symbol, parameters and analog behaviour in one portable file.** Mature formats pair a declared interface with a separate behaviour.

  | Format | What it declares | Behaviour | Use for this project |
  |---|---|---|---|
  | Verilog-A | pins, parameters with ranges and units | equations with `<+`, `ddt`, `idt`, `$limit`, events | take the semantics; import and export a subset |
  | SPICE `.model` / `.subckt` | ordered pins, default values | netlist and expressions, in dialects | first import and export |
  | XSPICE code model | tables of ports, parameters, state variables | C function | model for the interface table |
  | SimulIDE component | pins, properties | AngelScript with events | idea for events |
  | Wokwi chip | pin names, live controls | WASM | idea for controls |
  | KiCad, LTspice symbols | symbol, map of pins to a model | SPICE text elsewhere | later: symbol import |
  | Eleclyra `ic.v1` | SVG symbol, pins, parameters | one of: subcircuit, script, Verilog, SPICE | closest structure; no licence declared, so take no code |
  | BetterSPICE `.bspart` | symbol, pins, parameters with source and conditions | names a built-in device or embeds SPICE | idea for units, provenance, versioning |
  | FMI | typed variables | native binary or C | none: causal inputs and outputs, no conductances for the solver (inference) |

- **What a behaviour language needs beyond expressions** ([Verilog-AMS manual](https://www.accellera.org/images/downloads/standards/v-ams/VAMS-LRM-2023.pdf)): contributions to branches, internal nodes, `ddt`/`idt` as operators, limiting that remembers the previous iteration, events, and state that changes only on an accepted step.
- **Verilog-A already compiles to WASM.** [OpenVAF-Reloaded](https://github.com/OpenVAF/OpenVAF-Reloaded) has a `wasm32-unknown-emscripten` target (GPL-3.0). It is an offline compiler, not something to run inside this application.
- **Vendor models may not be redistributed freely.** A circuit that embeds an imported definition redistributes it, so a definition needs licence and origin fields. Current vendor terms were not checked.
- **Running scripts from other people is a weak boundary.** Eleclyra isolates scripts in a worker and still states limits ([SECURITY.md](https://github.com/ahsan4684/eleclyra/blob/HEAD/SECURITY.md)).

---

### Entry 3 — 2026-12-24 — Q3: a prototype against the native elements

**What was tried / researched** (own investigation: checks H1 and H5, and closes the gap "speed and fidelity of interpreted equations")**:** a small behaviour language in the style of Verilog-A, about 200 lines of JavaScript outside the application. It parses the text, derives all matrix entries itself, and runs on a small solver of its own. Twelve definitions were written: resistor, capacitor, source, diode, NPN, NMOS with body diode, 555, D flip-flop, op-amp, transformer, triode, lamp. Nine circuits ran twice from one netlist: with the definitions, and with native elements in the existing build. Both used a fixed 5 µs step.

A definition looks like this:

```
"D": { "pins": ["a", "k"],
       "params": { "is": { "default": 1.7e-7, "unit": "A" }, "n": { "default": 2 } },
       "analog": "vs = n*0.025865;
                  v = pnlim(V(a,k), vs, vs*ln(vs/(sqrt(2)*is)));
                  I(a,k) <+ is*(exp(v/vs)-1) + 0.01*is*v;" }
```

**Fidelity:**

| Circuit | Largest difference of min, max, mean and RMS from native, % of the signal swing |
|---|---|
| Diode rectifier with a capacitor | 0.002 |
| NPN amplifier | 0.006 |
| NMOS switch | 0.010 |
| 555 oscillator | 0.005 (frequency 0.005 %) |
| D flip-flop divider | 0.013 |
| Op-amp with clipping | 0.006 |
| Transformer | 0.001 |
| Lamp with warm-up | 0.001 |
| Triode amplifier | 0.545 |

- **On the triode the definition is right and the native element is wrong.** The exact solution of the same equations is 128.381 V and 243.651 V. The definition gives both. The native element gives 129.005 V and 243.429 V and needs 5.6 s where the similar-length NMOS run needs 0.3 s. Cause: `TriodeElm` swaps its two hand-written derivatives (already filed as TD_20261224_093025_newton-convergence). Derived matrix entries exclude this class of error.
- **Limiting must be part of the language.** The op-amp did not converge (2017 of 4000 steps) until a range limiter was added. After that it needed 2 iterations per step and no random numbers, which the native op-amp uses. Three limiters covered all twelve definitions: junction, maximum change, range.
- **Not compared:** the frequency figure of the amplifier and the transformer. The prototype and the application count crossings differently during start-up.

**Speed of one device evaluation** (Node; the benchmark ran twice and agreed within about 40 %, so read the ratios, not the absolute times):

| Device | Hand-written | Interpreted | Generated JavaScript | Generated WASM |
|---|---|---|---|---|
| Diode | 48 ns | 125 ns | 45 ns | 102 ns |
| NPN | 90 ns | 552 ns | 73 ns | 172 ns |
| NMOS | 118 ns | 1820 ns | 132 ns | 326 ns |

- All three ways give the same numbers. Generating the code took 1–6 ms per definition.
- The interpreter is 3–15 times slower than hand-written code. The NMOS is the worst case because both sides of every condition are computed.
- **An estimate for the whole step.** The application spends about 0.6 ms on a step of the 30-diode circuit. Interpreting adds roughly 0.01 ms there, and would add roughly 0.15 ms for 30 NMOS transistors. Not measured in the application.
- **Generated JavaScript needs `eval`-like rights,** which conflicts with the planned content security policy (audit ITEM-15). WASM needs a narrower permission.

**Open questions:** see the Conclusion.

---

### Entry 4 — 2026-12-24 — Verdict on the own ideas

| # | Result |
|---|---|
| H1 equations with derived matrix entries | **Confirmed** on 12 definitions |
| H2 everything as a subcircuit | **Rejected** as the only mechanism; kept as one kind of behaviour |
| H3 one property block for dialog, defaults and saving | **Plausible, not built.** It is the ParamSpec candidate (BL-A08); the missing labels in the catalogue show what the duplicated tables cost |
| H4 export the first library from the application | **Confirmed** for pins, parameters and a draft symbol |
| H5 a definition carries its own test | **Confirmed in method:** one netlist drove both sides and exposed the triode defect |

## Alternatives Considered

| # | Approach | Pros | Cons | Verdict |
|---|----------|------|------|---------|
| 1 | **Layered definition:** a JSON file with pins, parameters, symbol, and one of four kinds of behaviour — `equations` (Verilog-A-like text), `logic`, `circuit`, `builtin` (a native class) | One format for all 140 types from the first day through `builtin`; types move one by one; data only, so safe to load from a circuit | A new language to specify, document and keep stable; a new solver path | chosen candidate |
| 2 | Verilog-A files as the format itself | A real standard; existing models | No symbol, dialog or interaction; a large language; still needs a container | subset as import and export |
| 3 | SPICE subcircuits only | Widest exchange | No clocked logic, no symbol; dialects | import and export, not the core |
| 4 | Extend today's subcircuits and expressions with symbols and parameters | Smallest work | No new nonlinear devices; the expression engine did not converge on diodes | fallback |
| 5 | JavaScript or WASM plug-ins | Any behaviour, full speed | Runs other people's code from a circuit file in a window with Node access; nobody else can read it | rejected as the exchange form |
| 6 | Move only the interface to data, keep behaviour in Java | Removes most duplicated code; low risk | New elements still need a release | first step of 1 |

## Conclusion

**Verdict:** feasible. Elements can be separated from the code with approach 1, and it can be done in steps. The interface goes first because it is the larger part and already exportable. The behaviour follows as equations from which the application derives the matrix entries itself.

**Key constraints discovered:**
- About 21 types stay in code, and 16 need more than equations: arrays, pins that depend on a parameter, links between elements, mouse handling, live pictures.
- State may change only at the start of a step or on an accepted step, never inside an iteration.
- The legacy text format identifies an element by a number, and undo snapshots use that format. Defined elements need one shared number plus a definition name, as subcircuits have.
- Models are global to the session today, so one circuit can change another's (task [models-overwritten](../.dev_flow/tasks/task_20261224_093730_models-overwritten.md), in progress). Definitions depend on that scoping and must never replace a built-in by name.
- Replacing a native element changes results slightly even when the definition is better. Old circuits need the native class until a comparison passes.

**Recommendations for the concept:**
1. **Interface as data.** One table per type: names, pins, parameters with units and ranges, category. It generates the dialog, defaults and both file formats, and absorbs BL-A07 and BL-A08. All behaviours are `builtin`. Export and import work from here.
2. **A generic defined element.** The behaviour language with `<+`, `ddt`, `idt`, three limiters, a start-of-step section and derived matrix entries, run by an interpreter in Java. Definitions travel in the `models` section of a circuit.
3. **Exchange.** Import SPICE `.model` and `.subckt`, then export; a Verilog-A subset after that.
4. **Move native types** one at a time, each behind the automatic comparison used here.
5. **Leave out:** scripts in definitions, generated JavaScript, FMI. Generate WASM only if a measurement in the application shows the interpreter is too slow.
6. **Fields to have from the start:** format version, licence, origin, and the definition's own test circuit.

**Decided otherwise by the developer (2026-12-24):** scripts are allowed ([C_EBL_DEC_02](./behaviour-language.concept.md#C_EBL_DEC_02)), and equations and scripts are translated into JavaScript instead of being interpreted ([C_EBL_DEC_04](./behaviour-language.concept.md#C_EBL_DEC_04)). Clocked logic is part of the equations, not a kind of its own ([C_EBL_DEC_03](./behaviour-language.concept.md#C_EBL_DEC_03)). Points 2 and 5 above are superseded there.

**What the safe option gives up:** approach 4 would be quicker, but users still could not add a new device, and the drawing, dialog and saving code would stay duplicated.

**Decisions left to the developer:**
- **Goal:** let users add elements, or also move the built-in ones out of Java.
- **Behaviour text:** Verilog-A-like, or a syntax closer to today's expressions.
- **First exchange format:** SPICE or Verilog-A.

**Not verified:**
- Nothing was built into the application, so the speed of a whole circuit, adaptive steps, the recovery mode and the sparse solver are untested with definitions.
- Symbols that react to the simulation and pins that depend on a parameter were not tried.
- How much published Verilog-A a small subset covers is unknown.

**Artifacts to keep:**
- `.dev_flow/cache/element-def-spike/` — the prototype, the netlists, the comparison and benchmark scripts, the exported catalogue

**Artifacts to discard:**
- the session scratch copies of the same files
