# Element Behaviour Language  {#C_EBL}

> **Code:** C_EBL
> **Status:** approved
> **Created:** 2026-12-24
> **Updated:** 2026-12-24
> **Author:** main
> **Owner:** project developer
> **Complexity:** high
> **Criticality:** core
>
> **Depends on:** [C_EDF](./element-definitions.concept.md) (the definition that holds the text), [C_ELB](./element-base.concept.md) (element contract), [C_SIM](./simulator-engine.concept.md) (time steps, iterations, recovery), [C_SLV](./linear-solver.concept.md) (system of equations), [C_NET](./netlist-graph.concept.md) (connections between nodes)
> **Used by:** [C_DED](./definition-editor.concept.md), [C_MXC](./model-exchange.concept.md)
> **Spike:** [element-definition-format.spike.md](./element-definition-format.spike.md)
> **Specification:** [SP_EBL](./behaviour-language.sp.md)
> **Plan:** to be created
>
> A small language in the style of Verilog-A for the logic of a circuit element. The author writes currents and voltages between pins; the application works out everything the solver needs. Logic that equations cannot express goes into an isolated script. This concept says what can be expressed, when each part runs, and how a definition stays safe and convergent. Read it before changing how defined elements are simulated.

## Contents

- [1. Philosophy](#C_EBL_01) — equations instead of solver entries, and the limits of the language
- [2. Domain Model](#C_EBL_02) — contributions, operators with memory, state, limiters, sections, script
- [3. Mechanisms](#C_EBL_03) — preparation, one time step, convergence, the isolated script, edge cases
- [4. Integration Points](#C_EBL_04) — what it needs from the simulator and what it offers
- [5. Design Decisions](#C_EBL_DEC) — syntax, scripts, clocked logic, how a script runs; three proposed records from the specification

## 1. Philosophy  {#C_EBL_01}

### 1.1. Core Principle  {#C_EBL_01_01}

The author states physics, not numerics. In the code today every element fills the solver's equations by hand, including the slopes of its currents. That is the hardest part of writing an element, and errors there are hard to see: one built-in element has two slopes swapped, converges slowly and gives a voltage 0.6 V off.

Here the author writes how much current flows between two pins, or what voltage is held between them. The application derives the slopes, connects the element to the solver and chooses the integration method.

A diode, complete:

    vs = n * 0.025865
    v  = junction limit of V(a,k)
    I(a,k) <+ is * (exp(v / vs) - 1)

The spike described twelve elements this way, among them transistors, a 555 timer, a flip-flop, a transformer and a lamp.

### 1.2. Design Constraints  {#C_EBL_01_02}

**Equations are:** expressions, named intermediate values, conditions, contributions, operators with memory, state variables and limiters. They have no loops and no recursion, so the time one evaluation takes is known from the size of the text. A statement may be repeated over the instances of a repeated pin; the repetition is written out when the element is built, and nothing loops while the circuit runs. Equations from someone else's circuit can do nothing except simulate badly, and they run without a question.

**A script is:** an optional part for logic with memory, such as a memory chip, a delay or a display. It decides values once per time step, and the equations turn them into currents and voltages. It runs in isolation, with a short list of allowed actions and a limit on work and memory.

**Neither can** reach files, the network, the clipboard, the application or other elements.

**Invariants:**
- State changes only at the start of a time step or after the step is accepted, never between iterations.
- The same circuit, parameters and time step give the same result, except where an element uses the noise operator. A script cannot read the clock of the computer.
- A definition cannot stop the simulation. A bad value makes the step fail to converge, and the simulator's usual recovery applies. A faulty script is switched off, not waited for.
- A script never touches the solver. Only equations make contributions, so convergence does not depend on a script.

**What exists and why it is not enough.** The expression engine ([C_EXP](./expression-engine.concept.md)) serves controlled sources. It gives one output, has a fixed set of names and no limiters. In the spike 30 diodes written with it did not converge, while 30 native ones ran normally. It stays as it is for those sources.

**Out of this concept:** links between separate elements and a number of windings set by a parameter. Three types need them (relay coil, relay contact, multi-winding transformer), and they stay in the code.

## 2. Domain Model  {#C_EBL_02}

### 2.1. Key Entities  {#C_EBL_02_01}

| Entity | Meaning |
|---|---|
| **Pin, internal node** | a point with a voltage; internal nodes are declared by the behaviour |
| **Contribution** | current added between two points, or a voltage held between them |
| **Operator with memory** | rate of change and integral over time; the application stores what they need |
| **Noise operator** | a random value supplied by the simulator once per step |
| **State variable** | a value kept between time steps: the output of a flip-flop, the temperature of a lamp |
| **Limiter** | a hint that a voltage may move only so far in one iteration |
| **Reading** | a named value shown in the scope and the information panel |
| **Script** | a program that computes state values; optional |
| **Memory block** | a declared array of values of a stated size; equations reach an element whose place is known when the element is built, a script reaches any |

**Three sections**, each with its own moment:

| Section | Runs | Can change |
|---|---|---|
| Start of step | once, from the last accepted voltages; the script, if any, runs here | state: thresholds, clock edges, switching; memory blocks |
| Equations | in every iteration | contributions only |
| Step accepted | once, after the solution is accepted | state: heating, wear, counters |

**Three limiters** covered all twelve elements of the spike: a semiconductor junction, a largest change per iteration, and a range outside which the function is flat (for high-gain outputs).

### 2.2. Data Flows  {#C_EBL_02_02}

```
behaviour text ──read──► checked form ──derive──► prepared behaviour (shared by all elements of the type)
parameter values ───────────────────────────────► per-element values and state
prepared behaviour + node voltages ──each iteration──► currents, slopes, "limited" flag ──► solver
```

## 3. Mechanisms  {#C_EBL_03}

### 3.1. Preparation  {#C_EBL_03_01}

Preparation runs once for each definition, and again when it changes.

1. **Read and check.** An error names its line and what was expected. Unknown names, contributions to undeclared points and state changed in the wrong section are errors.
2. **Derive.** For each contribution the application derives its slope with respect to every voltage and current it depends on.
3. **Classify.** From the derived form it follows whether the element is linear, whether it has memory, and which pins it connects. The simulator needs these facts, and the author does not state them.
4. **Translate.** The checked form, equations and script alike, is translated into code that the page runs. The text of the author itself is never run.

### 3.2. One time step  {#C_EBL_03_02}

> **Criticality:** critical

```
start of step   → decide state from the last accepted voltages; run the script
repeat until every element agrees:
    equations   → currents and slopes at the present voltages
    limiters    → if a voltage was held back, this iteration cannot be the last
    solver      → new voltages
accepted        → store the memory of rate and integral operators, then run "step accepted"
```

When the simulator repeats a step with a smaller time step, the element returns to its own state from before the step; the simulator itself restores only node voltages. A step that recovery forces through without agreement counts as accepted. Changes a script makes to its memory blocks count only when the step is accepted.

### 3.3. Convergence  {#C_EBL_03_03}

- **Limited value.** The equations are evaluated at the limited voltage and corrected by the slope for the part that was held back. Author expressions of any form get this correction automatically.
- **Agreement.** The element agrees when its input voltages stopped changing within the simulator's tolerance and no limiter acted.
- **Recovery.** In recovery mode the simulator relaxes the limiters and adds a small conductance across junctions, as it does for built-in elements.

### 3.4. Script in isolation  {#C_EBL_03_04}

> **Criticality:** critical

**Allowed actions**, and no others:

| A script may | Example |
|---|---|
| read the last accepted pin voltages, parameters, simulated time and time step | address lines of a memory chip |
| read and write its declared state values and memory blocks | contents of the memory |
| set values the symbol shows, including a grid of points | a display |
| ask for a time step to end at a given moment; the request acts from the next step | a delay |

**Isolation.** The script is written in the behaviour language, extended with loops, arrays and functions of its own. The translator knows only the allowed actions and the script's own names, so anything else is an error in preparation and never reaches the page.

**Limits.** Memory is limited by the declared blocks. The translator adds a counter to every loop and call, and the script stops when the count for one step is used up. The count does not depend on the speed of the computer.

**Nothing hidden.** What a script keeps between steps is only its declared state and memory blocks. They are saved with the circuit and restored by Undo.

**Confirmation.** When a circuit or a file brings a scripted definition, the application asks before the script runs for the first time. The question names the element and its origin. The answer is remembered for exactly that content and is asked again when the content changes. A definition the user wrote needs no question. An agent may write and load a scripted definition, but only the user can confirm it.

### 3.5. Edge Cases  {#C_EBL_03_05}

- **A script exceeds a limit or fails.** It is switched off until the next reset. Its state values keep their last accepted values, and the element is named in the diagnostics with the reason.
- **The user does not confirm.** The element is treated as one with a missing definition ([C_EDF_03_05](./element-definitions.concept.md#C_EDF_03_05)), and the rest of the circuit runs.
- **Not a number or infinite result.** The contribution is replaced by zero, and the step does not converge. After repeated failures the element is named in the diagnostics.
- **Start from rest.** After a reset every voltage is zero. A rate operator starts from the value its argument has there, or from a stated initial value; an integral operator starts from zero or from a stated value. The simulator has no separate search for an operating point.
- **A pin with no contribution.** It is reported by the check as an input that draws no current, which is normal for logic inputs.
- **Two voltages held on the same pair of points.** An error in preparation.
- **Too large a definition.** Size limits apply to the text and to the derived form; exceeding them is an error in preparation.
- **Clock faster than the time step.** Edges between two steps are not seen, as with built-in logic today.

## 4. Integration Points  {#C_EBL_04}

### 4.1. Dependencies  {#C_EBL_04_01}

- **[C_SIM](./simulator-engine.concept.md)** — the moments of a step, convergence agreement, recovery mode, notice of a repeated step. A request that a step end at a given moment is new there; it changes the step of the whole circuit.
- **[C_ELB](./element-base.concept.md)** — a defined element fulfils the contract of any other element.
- **[C_SLV](./linear-solver.concept.md)** — the places in the system an element can touch are known from preparation and do not change between iterations, as the sparse path needs.
- **[C_NET](./netlist-graph.concept.md)** — connections between pins, taken from the classification.
- **[C_EDF](./element-definitions.concept.md)** — pins, parameters and state names come from the definition.

### 4.2. API Surface  {#C_EBL_04_02}

- **Prepare:** text and interface in; prepared behaviour or a list of errors with places out.
- **Simulate:** the element contract of [C_ELB](./element-base.concept.md).
- **Readings:** current into each pin, voltage, power, and the named readings of the definition.

## 5. Design Decisions  {#C_EBL_DEC}

### DEC_01 — Which syntax?  {#C_EBL_DEC_01}

> **Status:** resolved
> **Date:** 2026-12-24
> **Decision owner:** developer
> **Level:** concept

**Question:** Does the language follow Verilog-A or the application's present expressions?

**Options considered:**
| Option | Consequence |
|--------|-------------|
| A — A subset in the style of Verilog-A | Known meaning; import and export are possible; new to users of the present expressions |
| B — An extension of the present expressions | Familiar; contributions, state and limiters would have to be invented |

**Decision:** A
**Rationale:** The twelve elements of the spike needed exactly the features Verilog-A has. Names of functions follow it where they mean the same.
**Rejected because:** B would be a private language nobody else reads.

### DEC_02 — May a definition contain a script?  {#C_EBL_DEC_02}

> **Status:** resolved
> **Date:** 2026-12-24
> **Decision owner:** developer
> **Level:** concept

**Question:** Is there a way to attach a general program to a definition for what equations cannot express?

**Options considered:**
| Option | Consequence |
|--------|-------------|
| A — No, equations only | Any circuit can be opened safely; memory chips and displays wait for an extension of the language |
| B — Yes, after the user confirms each definition | Any behaviour at once; a foreign circuit can run a program on the user's computer |

**Decision:** B with an amendment by the developer: scripts run only in isolation, with a limited set of actions («B. Але виконання скриптів лише у sandbox з обмеженим API»).
**Rationale:** Memory chips and displays become possible for users, and isolation removes the main danger of B.
**Rejected because:** A leaves such elements in the code.

### DEC_03 — Is clocked logic a separate language?  {#C_EBL_DEC_03}

> **Status:** resolved (agent)
> **Date:** 2026-12-24
> **Decision owner:** agent (concept author)
> **Level:** specification

**Question:** Do gates and flip-flops get their own kind of behaviour, as the spike proposed?

**Options considered:**
| Option | Consequence |
|--------|-------------|
| A — The same language: decisions at the start of a step, outputs as held voltages | One language to learn and check; the flip-flop and the 555 of the spike are written this way |
| B — A separate kind for logic | Shorter text for tables; a second language |

**Decision:** A
**Rationale:** The spike needed nothing more. Truth tables stay available as the existing logic model.
**Rejected because:** B adds a part without a case that needs it.

### DEC_04 — How does a script run?  {#C_EBL_DEC_04}

> **Status:** resolved
> **Date:** 2026-12-24
> **Decision owner:** developer
> **Level:** plan

**Question:** Which means runs a script inside a time step and keeps it isolated?

**Options considered:**
| Option | Consequence |
|--------|-------------|
| A — The application reads the script itself and translates it into JavaScript that runs in the page | Full speed; the script can do only what the translator knows; the window must be allowed to run generated code |
| B — A ready script engine inside a sandboxed module | A familiar language; slower, since values are copied both ways; a long built-in operation cannot be stopped |
| C — The application's own interpreter runs the script step by step | Nothing is generated; slower than A |

**Decision:** A («Потрібний інтерпретатор скрипта, який буде перетворюватися у JS, який буде виконуватися на стороні web-сторінки»)
**Rationale:** The spike on devices already showed generated code as fast as hand-written code. Equations take the same way, so there is one language and one translator.
**Rejected because:** B was tried and froze for 24 s on one line of a script; C costs speed without giving more.
**Consequence:** The planned content security policy of the window (audit ITEM-15) must permit generated code.

### DEC_05 — May a statement of the equations be repeated?  {#C_EBL_DEC_05}

> **Status:** proposed
> **Date:** 2026-12-24
> **Decision owner:** developer
> **Level:** concept
> **Proposed by:** agent (SpecAuthor), while the specification was written

**Question:** A definition may repeat a pin by a parameter, for example the inputs of a gate. [§1.2](#C_EBL_01_02) gave equations no loops. How do equations reach every instance of such a pin?

**Options considered:**
| Option | Consequence |
|--------|-------------|
| A — A statement may be repeated over the instances; the repetition is written out when the element is built | Nothing loops while the circuit runs, so the time of one evaluation is still known from the text; a gate with any number of inputs needs no script |
| B — No repetition; each instance is written by hand | The concept stays as approved; a definition with a variable number of pins cannot have equations |
| C — Repeated pins only in a script | Every such element needs the user's confirmation |

**Recommendation:** A. The text of [§1.2](#C_EBL_01_02) and the memory block row of [§2.1](#C_EBL_02_01) already read as A, and [SP_EBL_DEC_02](./behaviour-language.sp.md#SP_EBL_DEC_02) gives its form; with B or C both are taken back.

### DEC_06 — When does a script run or get consent without the question?  {#C_EBL_DEC_06}

> **Status:** proposed
> **Date:** 2026-12-24
> **Decision owner:** developer
> **Level:** concept
> **Proposed by:** agent (SpecAuthor), while the specification was written

**Question:** [DEC_02](#C_EBL_DEC_02) lets a script run only after the user confirms, and [§3.4](#C_EBL_03_04) exempts a definition the user wrote. A draft in the definition editor changes with every key, and saving it is the moment a script of the user's own gets its consent. Which cases need no question?

**Options considered:**
| Option | Consequence |
|--------|-------------|
| A — Two cases: the trial of an editor tab, for the author's own script and, after one answer in that tab, for a script that came from elsewhere; and Save, for a script the user wrote or has allowed for the trial. A script that came with a definition or a loaded file is always asked about first | The author can try a script while writing it; a foreign script never runs and never gets consent without an explicit answer |
| B — Every changed text is asked about again, and Save always asks | The rule has no exemption; the trial cannot be used while a script is being written |
| C — A script never runs in the trial | No exemption; a script cannot be tried before it is saved |

**Recommendation:** A, as written in [SP_DED_DEC_06](./definition-editor.sp.md#SP_DED_DEC_06), [SP_DED_02_10](./definition-editor.sp.md#SP_DED_02_10) and [SP_EBL_02_09](./behaviour-language.sp.md#SP_EBL_02_09).

### DEC_07 — Three statements changed with the specification  {#C_EBL_DEC_07}

> **Status:** proposed
> **Date:** 2026-12-24
> **Decision owner:** developer
> **Level:** concept
> **Proposed by:** agent (SpecAuthor), while the specification was written

**Question:** Three statements of this concept were changed while the specification was written. Are the changes accepted?

| Place | Was | Is | Why |
|-------|-----|----|-----|
| [§2.1](#C_EBL_02_01), memory block | owned by the script | equations reach an element whose place is known when the element is built; a script reaches any | a memory element with equations only, without the user's confirmation |
| [§3.4](#C_EBL_03_04), ending a time step at a given moment | no time stated | the request acts from the next step | the step that is running has its length already; changing it would repeat the step |
| [§3.5](#C_EBL_03_05), "Operating point at rest" | rate operators give zero, a capacitor is open | "Start from rest": every voltage is zero after a reset, operators start from the value there or a stated one | the simulator has no search for an operating point (read in the code of the step loop) |

**Options considered:**
| Option | Consequence |
|--------|-------------|
| A — Accept the three changes | The concept agrees with the specification and with what the simulator does |
| B — Take them back | The specification is changed to the earlier text; the third one then describes an analysis the simulator does not have |

**Recommendation:** A.
