# Element Behaviour Language — Specification  {#SP_EBL}

> **Code:** SP_EBL
> **Status:** draft
> **Created:** 2026-12-24
> **Updated:** 2026-12-24
>
> **Concept:** [C_EBL](./behaviour-language.concept.md)
> **Depends on:** [SP_EDF](./element-definitions.sp.md) (the definition that holds the text, its check, the records of a defined element), [SP_SIM](./simulator-engine.sp.md) (time step, iterations, recovery), [SP_ELB](./element-base.sp.md) (element contract), [SP_AGA](./agent-api.sp.md) (events and issue form)
> **Used by:** [SP_EDF](./element-definitions.sp.md) (its check calls `prepare`; each depends on the other), [SP_DED](./definition-editor.sp.md), [SP_MXC](./model-exchange.sp.md)
> **Plan:** to be created
>
> Defines the text of an `equations` behaviour: its words and grammar, what each section may do, how the application turns contributions into solver entries, how a time step runs, the limiters and the operators with memory, the script with its limits, the user's consent to scripts, the rules for the generated code, the saved state, and the reference comparison of a built-in type with its equations. Read it before changing how a defined element is simulated, or before writing a translator, an editor or an importer for the language.

## Contents

- [01. Data Structures](#SP_EBL_01) — the text and its grammar, names, expressions, statements, the result of preparation, the run state of an element, saved state, the consent record
- [02. Contracts](#SP_EBL_02) — prepare, structure, solver entries, one time step, operators with memory, limiters, agreement, script, consent, translation, readings, reference comparison, changes to other specifications
- [03. Validation Rules](#SP_EBL_03) — rules of the check, limits, run-time events
- [04. State Transitions](#SP_EBL_04) — a step attempt, the script of an element, the consent to a definition
- [05. Verification Criteria](#SP_EBL_05) — expected outcomes, invariants, integration scenarios, edge cases
- [06. Reversibility](#SP_EBL_06) — how the feature is withdrawn
- [07. Design Decisions](#SP_EBL_DEC) — seven forks resolved at specification level

## 01. Data Structures  {#SP_EBL_01}

> Implements: [C_EBL_02](./behaviour-language.concept.md#C_EBL_02)

### 01_01. The text  {#SP_EBL_01_01}

The `text` of a Behaviour of the kind `equations` ([SP_EDF_01_09](./element-definitions.sp.md#SP_EDF_01_09)). Pins, parameters and readings are declared by the definition document, not by the text.

| Part | Form |
|------|------|
| Characters | UTF-8; outside comments only printable ASCII, tab and line ends |
| Comments | `//` to the end of the line; `/* … */`, not nested |
| Numbers | decimal, with an optional fraction and exponent (`1.5e-3`), optionally followed at once by one scale letter: `T G M K k m u n p f a` (10^12 … 10^-18; `K` and `k` both 10^3) |
| Names | the Identifier of [SP_EDF_01_02](./element-definitions.sp.md#SP_EDF_01_02), case-sensitive |
| System names | `$abstime`, `$dt`, `$vt`, `$step_at` |
| Keywords | `electrical real start analog accepted script function begin end if else for while V I` |
| Marks | `<+ = ; , ( ) [ ] :` and the operators of [§01_04](#SP_EBL_01_04) |

A line and a column of the text are counted from 1; a tab is one column.

### 01_02. Grammar  {#SP_EBL_01_02}

    text      = { item }
    item      = "electrical" NAME { "," NAME } ";"
              | "real" variable { "," variable } ";"
              | ( "start" | "analog" | "accepted" | "script" ) statement
              | "function" NAME "(" [ NAME { "," NAME } ] ")" statement
    variable  = NAME [ "[" expr ":" expr "]" ] [ "=" expr ]
    statement = "begin" { statement } "end"
              | "if" "(" expr ")" statement [ "else" statement ]
              | "for" "(" NAME "=" expr ";" expr ";" NAME "=" expr ")" statement
              | "while" "(" expr ")" statement
              | NAME [ "[" expr "]" ] "=" expr ";"
              | access "<+" expr ";"
              | "$step_at" "(" expr ")" ";"
    access    = ( "V" | "I" ) "(" point [ "," point ] ")"
    point     = NAME [ "[" expr "]" ]
    expr      = an expression of §01_04

| Item | Meaning |
|------|---------|
| `electrical m, n;` | **Internal nodes**: points with a voltage inside the element |
| `real q = 0;` | A **state variable**: one number kept between time steps. The initial value is a structural expression ([§01_03](#SP_EBL_01_03)), zero when absent |
| `real mem[0:255] = 0;` | A **state array** (the memory block of the concept): numbers `mem[0]` … `mem[255]`. The bounds are structural expressions with whole values, lower ≤ upper; every element starts with the one initial value |
| `start` | The section that runs once at the start of a step |
| `analog` | The section of equations, evaluated in every iteration |
| `accepted` | The section that runs once after the step is accepted |
| `script` | The script; it runs at the start of a step, after `start` |
| `function f(a, b)` | A function of the script. Its result is the last value assigned to its own name, zero when none |

- Each section stands at most once. Items stand in any order, but a name is used only after the item that declares it, and a function calls only functions defined before it. A function therefore never calls itself.
- A text without an `analog` section is valid: the element then connects nothing.

### 01_03. Names  {#SP_EBL_01_03}

One namespace holds everything the text can name.

| Kind | Declared by | Read in | Written in |
|------|-------------|---------|------------|
| Pin | the definition (its `id`); instance *k* of a repeated pin is `id[k]`, *k* from 1 | `V`, `I` | contributions |
| Internal node | `electrical` | `V`, `I` | contributions |
| Parameter | the definition; a `text` parameter cannot be named | everywhere | never |
| Reading | the definition | after its assignment, in the same section | `analog` or `accepted`, exactly one of them |
| State variable, state array | `real` | everywhere | `start`, `accepted`, `script`, functions |
| Function | `function` | `script` and later functions | — |
| Repetition variable | a `for` outside the script | its statement | never by the statement |
| Local | its first assignment in a section or a function | later statements of the same run | the same section or function |

- **Clashes.** A name declared by the text must differ from every pin identifier, parameter, reading and `let` name of the definition, from the keywords, from `pi`, `true`, `false` and from the function names of [§01_04](#SP_EBL_01_04).
- **Locals.** A local lives for one run of its section or one call of its function. Reading a name that no earlier statement of the section assigns is an error. A local assigned only under a condition is zero when the condition did not hold.
- **Structural expression.** An expression of literals, parameters, repetition variables and the operators and functions of an interface expression ([SP_EDF_01_05](./element-definitions.sp.md#SP_EDF_01_05)). Its value is known when the parameter values are known. A **structural parameter** is one that a structural expression of the text, or the `repeat` or `when` of a pin, names.

### 01_04. Expressions  {#SP_EBL_01_04}

Every value is a number. Zero is false and anything else is true; comparisons and logic give 1 or 0. An interface expression means the same here.

| Part | Allowed | Slope |
|------|---------|-------|
| Literals, `pi`, `true`, `false`, parameters, state, `$abstime`, `$dt`, `$vt`, `noise()` | — | zero |
| `V(p)`, `V(p,q)` | The voltage of `p` against the ground of the circuit, or against `q` | 1 for that voltage |
| `I(p)`, `I(p,q)` | The current through the element from `p` to `q` (to ground). Only for a pair that holds a voltage contribution | 1 for that current |
| `+ - * /`, unary `-` | — | the usual rules |
| `%` | `a − b·trunc(a/b)` | that of `a` |
| `< <= > >= == !=`, `&&`, `\|\|`, `!` | — | zero |
| `c ? a : b` | — | that of the chosen operand; the other operand has no effect, also when it is not finite |
| `floor ceil round` | `round` goes away from zero at one half | zero |
| `abs min max` | — | that of the chosen operand, the first at a tie |
| `sqrt pow exp ln sin cos tan atan tanh` | `exp(x)` is taken at 700 for a larger `x`; `pow(a,b)` has the slope `ln(a)·pow(a,b)` for `b` when `a` > 0, else zero | the usual rules |
| `name[k]` | An element of a state array | zero |
| `f(…)` | A function of the text; script only | — |
| `ddt idt` | [§02_05](#SP_EBL_02_05) | there |
| `pnjlim steplim rangelim` | [§02_06](#SP_EBL_02_06) | 1 for the argument |

- **Precedence**, from the weakest: `?:`, `\|\|`, `&&`, `== !=`, `< <= > >=`, `+ -`, `* / %`, unary `- !`. Parentheses group.
- **Order of evaluation.** In the script and in functions `&&`, `\|\|` and `?:` evaluate only the operand they need.
- **System values.** `$abstime` is the simulator's time: in `start`, `script` and `analog` the moment the step starts from, in `accepted` the moment it ended at. `$dt` is the length of the present step attempt. `$vt` is 0.025865, the thermal voltage the application uses.
- **Noise.** Each place where `noise()` stands (after repetition) holds one value per step attempt, uniformly spread over −1 … 1 and drawn before `start` runs. All evaluations of the attempt see that value. `noise()` is not allowed in `accepted`.
- **What a voltage is, by section.** `start`, `script` and functions read the last accepted voltages and currents; `analog` reads those of the present iteration; `accepted` reads the accepted ones.
- **Places of operators.** `ddt`, `idt` and the limiters stand only in `analog`, and never inside an operand of `?:`, `&&` or `\|\|` or inside an `if` whose condition is not structural.

### 01_05. Statements by section  {#SP_EBL_01_05}

| Statement | `start` | `analog` | `accepted` | `script`, functions |
|-----------|---------|----------|------------|---------------------|
| `name = expr;` | local, state variable | local, reading | local, state variable, reading | local, state variable, the function's own name |
| `name[k] = expr;` | `k` structural | — | `k` structural | any `k` |
| Reading `name[k]` | `k` structural | `k` structural | `k` structural | any `k` |
| Naming `pin[k]` | `k` structural | `k` structural | `k` structural | any `k` |
| `V(a,b) <+ expr;`, `I(a,b) <+ expr;` | — | yes | — | — |
| `begin … end`, `if`, `else` | yes | yes | yes | yes |
| `for` | repetition | repetition | repetition | loop |
| `while` | — | — | — | yes |
| `$step_at(t);` | — | — | — | `script` only |

- **Repetition.** Outside the script a `for` is unrolled when the element is built: its three expressions are structural, its variable takes each value in turn, and its statement is repeated for each. Nothing loops while the circuit runs.
- **Structural `if`.** An `if` whose condition is structural is decided when the element is built, and the statement not taken is left out. It may name pins that are absent.
- **Contributions.** `I(a,b) <+ e` adds the current `e` from `a` to `b` through the element. `V(a,b) <+ e` holds `a` at `e` volts above `b`. With one point the other is the ground of the circuit. Current contributions to one pair add up. A current contribution under a condition that is not structural contributes zero while the condition does not hold. A voltage contribution stands only outside such conditions.
- **Script.** A text **holds a script** when it has a `script` section. Loops, functions, free indices and `$step_at` exist only there.

### 01_06. PrepareResult and BehaviourFacts  {#SP_EBL_01_06}

PrepareResult, the outcome of [§02_01](#SP_EBL_02_01):

| Field | Type | Description |
|-------|------|-------------|
| ok | bool | No issue of severity `error` |
| issues | `{rule, severity, message, line, column}[]` | `rule` is a row of [§03_01](#SP_EBL_03_01) |
| stateNames | Identifier[] | State variables, in the order of the text |
| arrayNames | Identifier[] | State arrays, in the order of the text |
| hasScript | bool | The text holds a script |
| usedPins | Identifier[] | Pins the text names |
| drivenPins | Identifier[] | Pins that a contribution of the text names, whatever the structural values; a used pin outside this list is reported as `pin_open` ([SP_EDF_03_01](./element-definitions.sp.md#SP_EDF_03_01)) |
| structuralParameters | Identifier[] | [§01_03](#SP_EBL_01_03) |

BehaviourFacts, what the simulator learns about one structured behaviour ([§02_02](#SP_EBL_02_02)):

| Field | Type | Description |
|-------|------|-------------|
| internalNodes | int | Number of `electrical` names |
| voltageSources | int | Number of pairs with a voltage contribution; each adds one current unknown |
| nonlinear | bool | A limiter is used, or a slope depends on anything other than parameters, literals and `$dt` |
| hasMemory | bool | `ddt` or `idt` is used; the entries depend on the length of the step |
| connections | pairs of points | Two points are connected when a chain of contributions joins them. A voltage or a current that an expression only reads connects nothing |
| groundConnections | points | Points joined to a contribution with one point |
| entries | (row, column) pairs | Every place of the system the element can write, fixed for the life of the structure |

### 01_07. Run state of an element  {#SP_EBL_01_07}

| Part | Content | Initial value | Saved |
|------|---------|---------------|-------|
| State variables | one number each | the initial expression at the parameter values of that moment | yes |
| State arrays | numbers by index | the one initial value | yes, [§01_08](#SP_EBL_01_08) |
| Operator memory | two numbers for every `ddt` and `idt`, in the order of the unrolled text | [§02_05](#SP_EBL_02_05) | yes |
| Limiter memory | the last limited value of every limiter | 0 | no |
| Noise values | one per place | drawn | no |
| Script status | `on` or `off` with a reason | `on` | no |
| Open step | whether a step attempt is unfinished, its start time, and the copy of the parts above taken before it | none | no |

- **Reset** sets every part to its initial value.
- **A parameter change** keeps the state. When it changes the structure, state variables are kept by name, an array keeps the elements whose index is still in range, and operator and limiter memory are kept when the number and order of operators are unchanged, else set to their initial values.
- State lives in the element and belongs to its circuit. Nothing of it is shared between elements.

### 01_08. Saved state  {#SP_EBL_01_08}

Completes the records of [SP_EDF_01_12](./element-definitions.sp.md#SP_EDF_01_12).

| Part | JSON `state` | Token of the text record |
|------|--------------|--------------------------|
| State variable `q` | `"q": 1` | `$q=1` |
| State array `mem` | `"mem": {"16": [1, 2, 3], "40": [7]}` | `$mem@16=1,2,3` and `$mem@40=7` |
| Memory of operator *k* (from 0) | `"#0": [0.001, 0]` | `$#0=0.001,0` |

- **Arrays** are written as runs: each run names its first index and lists consecutive elements. Only elements that differ from the initial value are written, and two runs are joined when fewer than four initial values lie between them.
- **Numbers** are written losslessly, as other state is.
- **Reading.** An entry that names an index outside the array, has the wrong number of values or holds a value that is not finite is dropped, the part keeps its initial value, and the load reports `import_setting_invalid`. Unknown names follow the rule of [SP_EDF_01_12](./element-definitions.sp.md#SP_EDF_01_12).
- A defined element with a behaviour of the kind `circuit` or `builtin` has no state of this form.

### 01_09. ConsentRecord  {#SP_EBL_01_09}

| Field | Type | Description |
|-------|------|-------------|
| digest | string | SHA-256 of the canonical text of the whole definition ([SP_EDF_01_01](./element-definitions.sp.md#SP_EDF_01_01)) in UTF-8, as 64 hexadecimal digits |
| name | DefinitionName | For the list the user sees |
| allowedAt | date and time | When the user allowed it |

The records form the **consent store**, at most 5000 records; one more removes the record with the oldest `allowedAt`. It belongs to the application session, is kept in the application's persistent storage next to the user library ([SP_EDF_01_15](./element-definitions.sp.md#SP_EDF_01_15)), and is never written to a circuit or a definition file.

## 02. Contracts  {#SP_EBL_02}

> Implements: [C_EBL_03](./behaviour-language.concept.md#C_EBL_03), [C_EBL_04](./behaviour-language.concept.md#C_EBL_04)

### 02_01. prepare  {#SP_EBL_02_01}

> **Criticality:** critical

Purpose: decide whether a text can be used, and report what it declares. Called by `checkDefinition` ([SP_EDF_02_01](./element-definitions.sp.md#SP_EDF_02_01)).

Input:
| Parameter | Type | Required | Constraints |
|-----------|------|----------|-------------|
| text | string | yes | at most 64 KiB |
| pins | `{id, repeated: bool, names: Identifier[], count: integer}[]` | yes | pins without an identifier are left out; `names` are the parameters that the pin's `repeat` and `when` name, through `let` names too — they join `structuralParameters`; `count` is the number of instances present at the default values, 0..256 |
| parameters | `{name, kind, default}[]` | yes | — |
| readings | Identifier[] | yes | — |
| otherNames | Identifier[] | yes | the `let` names of the definition |

Output: PrepareResult. The call changes nothing and runs nothing of the text.

Errors: none are raised; every failure is an issue.

Processing logic:

    FUNCTION prepare(text, pins, parameters, readings, otherNames):
        read the text by the grammar                         # first failure → syntax; stop
        collect declarations; check names against §01_03      # name_clash, unknown_name
        check every statement against its section (§01_05)    # wrong_section
        check which expressions must be structural            # not_structural
        check accesses, contributions and readings            # bad_access, contribution_clash, reading_unset, reading_twice
        check operators and calls: places, argument counts    # bad_arguments
        structure the text at the default values, pin counts from the input (§02_02)   # its issues join the result
        RETURN result

A text that passes at the default values may still fail to structure at other values; that case is handled when the value is set ([§02_02](#SP_EBL_02_02)).

`renameInText(text, old, new) → text` replaces every identifier token equal to `old` by `new`, outside comments and never inside a number or a system name. It needs only the token rules of [§01_01](#SP_EBL_01_01), so it also works on a text that does not parse. Names share one namespace ([§01_03](#SP_EBL_01_03)), so no other entity is touched. The definition editor uses it ([SP_DED_02_08](./definition-editor.sp.md#SP_DED_02_08)).

### 02_02. Structure  {#SP_EBL_02_02}

Purpose: build what one element runs, for given values of the structural parameters.

`structure(prepared text, structural values, pin counts) → {facts: BehaviourFacts, behaviour} | issues`

`pin counts` gives, for each pin identifier, the number of its instances present at these values: 0 for an absent pin, 1 for a present pin that is not repeated, the repeat count otherwise. The caller computes it from the pin's `repeat` and `when` ([SP_EDF_01_03](./element-definitions.sp.md#SP_EDF_01_03)).

    FUNCTION structure(text, values, counts):
        evaluate array bounds; decide structural ifs; unroll repetitions      # too_large when a limit of §03_02 is passed
        resolve every pin[k] and name[k] with a structural k, pins by counts   # absent_pin, bad_index
        check contributions again on the unrolled form                         # contribution_clash
        derive the slope of every contribution for every voltage and current it reads
        derive BehaviourFacts
        translate each section (§02_10)                                        # not_supported when the page refuses generated code
        RETURN facts and the translated behaviour

- **Sharing.** Elements of one definition with equal structural values share one structured behaviour. Other parameters are inputs of it, so changing one of them builds nothing.
- **Parameter-only parts.** An expression of parameters only is evaluated when a parameter changes, not in every iteration.
- **Refused value.** When a new value of a structural parameter makes `structure` fail, the value is refused by the rule of [SP_EDF_02_07](./element-definitions.sp.md#SP_EDF_02_07) "Refused values", and the caller gets `invalid_value` with the first issue.
- **Failure at the default values** is a `behaviour_error` of the check, so such a definition is never used.

### 02_03. Solver entries  {#SP_EBL_02_03}

> **Criticality:** critical

Purpose: turn one evaluation of `analog` into entries of the system of equations.

An evaluation happens at a point: the present values *u\*ₖ* of every unknown the section reads, where an unknown is a voltage between two points or the current of a voltage contribution. For each contribution it gives the value *f*, the slopes *gₖ* and the limiter correction *c* ([§02_06](#SP_EBL_02_06)). The contribution is then taken as the line

    e(u) = s + Σ gₖ·uₖ        with    s = f + c − Σ gₖ·u*ₖ

| Contribution | Entries |
|--------------|---------|
| `I(a,b) <+ e` | The current *e(u)* leaves the equation of `a` and enters that of `b`: each *gₖ* at the rows of `a` and `b` and the columns of its unknown, *s* on the right side of both rows |
| `V(a,b) <+ e` | One more unknown *j*, the current from `a` to `b` through the element, and one more row: *v(a) − v(b) − Σ gₖ·uₖ = s*; *j* leaves the equation of `a` and enters that of `b` |

- A row or a column of the ground does not exist.
- **Linear element** (`nonlinear` false): the slopes are written when the simulator stamps the circuit, the right sides in every iteration, from one evaluation per step attempt.
- **Nonlinear element:** slopes and right sides are written in every iteration.
- Every value passes the simulator's check of stamped values ([SP_SIM_03](./simulator-engine.sp.md#SP_SIM_03)).
- The set of written places never leaves `entries`.

### 02_04. One time step  {#SP_EBL_02_04}

> **Criticality:** critical

Purpose: map the element contract ([SP_ELB_02_01](./element-base.sp.md#SP_ELB_02_01)) to the sections. `t` is the simulator's time and `h` its present step.

    ON stamp:                                   # also whenever the step length changes
        write the slopes of a linear element (§02_03)

    ON start of step (t, h):
        IF a step is open:
            IF t = its start time: restore the copy          # the simulator repeats the step
            ELSE: run "accept" with the voltages the simulator kept   # the step was forced through
        take the copy; open the step at t
        draw the noise values
        run start
        IF script status = on: run the script (§02_08)

    ON iteration:
        evaluate analog at the present voltages and currents
        write entries (§02_03)
        IF not agreed (§02_07): tell the simulator that the step has not converged

    ON step accepted:
        run "accept" with the accepted voltages

    "accept":
        evaluate analog values only: no slopes; every limiter gives its argument and keeps its memory
        take from it: the current of every current contribution, the readings, the new operator memory
        run accepted
        close the step; drop the copy

    ON reset: set the run state to its initial values (§01_07)

- **What the copy holds:** state variables, state arrays, operator memory, limiter memory. The simulator itself restores only node voltages ([SP_SIM_02_03](./simulator-engine.sp.md#SP_SIM_02_03)).
- **Forced step.** The simulator does not tell elements about a step it forces through. The element learns it at the next start of step, because the time has moved while its step is still open.
- **Bad state value.** When `start` or `accepted` assigns a value that is not finite to a state variable or an array element, the target keeps its previous value and the element raises `definition_value` ([§03_03](#SP_EBL_03_03)).
- No part of a step raises an error to the simulator. A fault becomes a value rule of [§02_07](#SP_EBL_02_07) or an event.

### 02_05. Operators with memory  {#SP_EBL_02_05}

`ddt(x, x0?, euler?)` is the rate of change of `x`; `idt(x, y0?, euler?)` is its integral over time. `x0`, `y0` and `euler` are structural expressions. Each operator keeps two numbers.

| Operator | Memory | Value in a step of length *h* | Slope for `x` | After acceptance |
|----------|--------|-------------------------------|---------------|------------------|
| `ddt`, trapezoidal | *q* (last `x`), *d* (last value) | *(2/h)·(x − q) − d* | *2/h* | *q ← x*, *d ←* value |
| `ddt`, `euler` not zero | *q* | *(x − q)/h* | *1/h* | *q ← x* |
| `idt`, trapezoidal | *s* (last value), *p* (last `x`) | *s + (h/2)·(x + p)* | *h/2* | *s ←* value, *p ← x* |
| `idt`, `euler` not zero | *s* | *s + h·x* | *h* | *s ←* value |

- **Initial memory.** *q* = `x0`; without `x0`, the value of `x` at the voltages the first step starts from. *s* = `y0`, or zero. *d* = 0. *p* = the value of `x` at the voltages the first step starts from.
- At the DC operating point ([SP_SIM_02_07](./simulator-engine.sp.md#SP_SIM_02_07)) the time stands still: `ddt` is zero and `idt` keeps its last value.
- The method is the trapezoidal rule unless the third argument is given and not zero.

### 02_06. Limiters  {#SP_EBL_02_06}

A limiter gives its argument, moved less far from its value in the previous iteration. *old* is its memory; after each evaluation *old* becomes the result.

| Limiter | Result | Acted |
|---------|--------|-------|
| `pnjlim(x, vt, vcrit)` — a semiconductor junction | When `x` > `vcrit` and \|`x` − *old*\| > 2·`vt`: if *old* > 0, with *a* = 1 + (`x` − *old*)/`vt`, the result is *old* + `vt`·ln(*a*) for *a* > 0, else `vcrit`; if *old* ≤ 0 the result is `vt`·ln(`x`/`vt`). Otherwise `x` | when the result is not `x` |
| `steplim(x, d)` — a largest change per iteration | `x` held inside *old* ± `d` | when the result is not `x` |
| `rangelim(x, lo, hi, d)` — a range outside which the function is flat | `x` held inside `lo` … `hi`, then inside *old* ± `d` | only when the second step changed the value |

- **Correction.** The equations are evaluated at the limited value *r*. For every contribution the correction is *c* = Σ over the limiters it depends on of (slope of the contribution for *r*)·(`x` − *r*). The line of [§02_03](#SP_EBL_02_03) therefore passes through the unlimited point, whatever the form of the author's expression.
- **Recovery mode.** While the simulator's panic level is above zero ([SP_SIM_01_01](./simulator-engine.sp.md#SP_SIM_01_01)), `d` of `steplim` and `rangelim` is ten times larger, and every current contribution of a nonlinear element gets one more conductance across its own pair, equal to the simulator's extra conductance for junctions.

### 02_07. Agreement and bad values  {#SP_EBL_02_07}

| Rule | Content |
|------|---------|
| Agreement | A linear element always agrees. A nonlinear element agrees in an iteration when no limiter acted, every value is finite, and every unknown the section reads differs from its value at the previous evaluation by at most 10⁻⁶ + 10⁻⁴·(the larger of the two magnitudes) |
| Value not finite | A contribution whose value, slope or correction is not finite is written as zero in that iteration, and the element does not agree |
| Repeated failure | Nothing is counted by the element. A step that cannot converge is handled by the simulator, which names the first element that did not agree ([SP_AGA_03_06](./agent-api.sp.md#SP_AGA_03_06)) |

The tolerance is the one the spike used when eight of nine circuits agreed with the built-in elements within 0.02 % of the signal swing.

### 02_08. The script  {#SP_EBL_02_08}

> **Criticality:** critical

Purpose: run the `script` section once per step attempt, isolated and bounded.

| A script may | By |
|--------------|-----|
| read the last accepted voltages and currents, parameters, time and step | `V`, `I`, names, `$abstime`, `$dt` |
| read and write state variables and state arrays | assignments |
| change what the symbol shows | the same state: shapes read state variables and arrays ([SP_EDF_01_07](./element-definitions.sp.md#SP_EDF_01_07)) |
| ask that a step end at a moment | `$step_at(t)` |

Nothing else can be written in the language, so nothing else can be done.

- **Budget.** Every loop iteration and every function call costs one unit. A run has 100 000 units. The count does not depend on the computer.
- **Faults of a run:**

  | Reason | Condition |
  |--------|-----------|
  | `limit` | the budget is used up |
  | `index` | an index is not a whole number, or names no element of the array or no present instance of the pin |
  | `value` | a value that is not finite is assigned to a state variable or an array element, or given to `$step_at` |

- **After a fault** the writes of that run are undone, the script status becomes `off` with the reason, and the element raises `script_stopped`. `start`, `analog` and `accepted` keep running, and the state keeps its last values. A reset sets the status to `on`.
- **`$step_at(t)`** asks the simulator not to step across the moment `t`. It acts on the step after the present one and is forgotten after that step, so a script that waits asks in every step. A moment that is not after the end of the present step is ignored. The step is never made shorter than the simulator's smallest step.
- **Display.** While the status is `off`, the information panel of the element shows the reason after the summary.

### 02_09. Consent  {#SP_EBL_02_09}

> **Criticality:** critical

Purpose: a script from someone else runs only after the user allowed exactly that definition.

| Operation | Effect |
|-----------|--------|
| `isAllowed(definition) → bool` | True when the definition holds no script, belongs to the built-in set, or its digest is in the consent store; inside an editor document also for its trial definition while the trial allowance holds ([SP_DED_02_09](./definition-editor.sp.md#SP_DED_02_09)) |
| `allow(definition)` | Adds a ConsentRecord; then re-resolution ([SP_EDF_02_07](./element-definitions.sp.md#SP_EDF_02_07)) |
| `forget(digest)`, `forgetAll()` | Removes records; then re-resolution |
| `listAllowed() → ConsentRecord[]` | For the list the user sees |

- **Who may call `allow`.** Only two user actions: the answer to the question below, and saving a definition in the definition editor ([SP_DED_02_10](./definition-editor.sp.md#SP_DED_02_10)). The save gives consent without a question only for a script the user wrote there or has allowed for the trial; for any other script it raises the question below first, and the answer "Allow" given there is written only when the save has stored the definition. No call of the Agent API, no load, no paste and no Undo gives consent.
- **The question.** When a command of the user (open, paste, import into the library) leaves a definition with the status `not_allowed` ([SP_EDF_02_03](./element-definitions.sp.md#SP_EDF_02_03)), the application asks once for that command. The question lists each such definition with its name, its `origin` fields or the words "no origin given", and where it came from, and offers to show the behaviour text as plain text. A definition with a `circuit` behaviour is listed with every scripted definition it uses that is not allowed, and it becomes allowed when they all are ([SP_EDF_02_03](./element-definitions.sp.md#SP_EDF_02_03)). The answers are "Allow" for the ticked definitions and "Not now". "Not now" stores nothing.
- **Later.** The dialog of a placeholder with the reason `not_allowed` has a button that raises the same question for its definition.
- **Agents.** A load started by an agent raises no question. Its elements stay `not_allowed` until the user allows them.
- **Changed content.** A definition whose canonical text differs has another digest and is not allowed.
- **Storage fails.** The answer holds until the application closes, and the user is told with `storage_failed`.

### 02_10. Translation  {#SP_EBL_02_10}

> **Criticality:** critical

Purpose: the form in which sections run in the page ([C_EBL_DEC_04](./behaviour-language.concept.md#C_EBL_DEC_04)). The rules below make the generated code unable to do anything the language does not have.

| Rule | Content |
|------|---------|
| Source | Code is generated only from a text that passed `prepare`, by the translator alone |
| No copied text | No name, comment or other character run of the author's text enters the generated code. Names become generated names or slot numbers; numbers are written again from their parsed values |
| Closed vocabulary | Generated code consists of number literals, arithmetic and comparison, structured branches and loops, locals with generated names, reads and writes of numbered slots in the arrays it is given, and calls of a fixed list of mathematical functions and of the helpers of this specification (limiters, budget, checked index, `$step_at`) |
| No ambient access | Generated code receives everything as arguments and names nothing else of the page |
| Checked writes | In the script every array index and every stored value passes the checks of [§02_08](#SP_EBL_02_08) before the write |
| Budget | The translator puts the budget count into every loop and every function |
| One gate | One place of the application turns generated text into code that can run. Nothing else does |

- The sections of the equations and the script go the same way; there is no second executor.
- When the page does not permit generated code, `structure` fails with the rule `not_supported`: the definition's status is `refused` with the issue `behaviour_error` carrying that rule ([SP_EDF_02_03](./element-definitions.sp.md#SP_EDF_02_03)), and its elements are placeholders that show it.

### 02_11. Readings and currents  {#SP_EBL_02_11}

| Quantity | Value |
|----------|-------|
| Reading assigned in `analog` | from the values-only evaluation at the accepted voltages |
| Reading assigned in `accepted` | from that section |
| Current of a current contribution | its value in the same values-only evaluation |
| Current of a voltage contribution | the solved unknown |
| Current into a pin | the sum over the contributions at that pin, with their signs |
| `voltage`, `current`, `power` of the element | by [SP_EDF_01_08](./element-definitions.sp.md#SP_EDF_01_08) from the pin values above |

Between two accepted steps these values do not change. After a forced step they are those of the kept voltages.

### 02_12. Reference comparison  {#SP_EBL_02_12}

Purpose: the measurement behind [C_EDF_03_04](./element-definitions.concept.md#C_EDF_03_04), which decides whether a built-in type may take its behaviour from equations.

`compareWithReference(type, candidate) → {circuits: CircuitResult[], agrees: bool, fastEnough: bool}`

| Step | Rule |
|------|------|
| Input | `type`: a built-in type whose definition has a `builtin` behaviour. `candidate`: the same definition with an `equations` behaviour |
| Circuits | Every example circuit that holds an element of the type, the first 20 in the order of their file names, and one circuit for every case of the candidate's `check` |
| Two runs | Run A is the circuit as it is. Run B is the same circuit with every element of the type replaced by an element of the candidate at the same points, with the same parameter values by name. Both start from reset with the circuit's own settings |
| Length | The span of the case; for an example circuit 2000 ticks of its largest step |
| Samples | At every tick: the voltage at every post, and the current of every element |
| Agreement of one quantity | With *w* = its largest minus its smallest value in run A: at every tick the runs differ by at most 0.001·*w* + floor, where the floor is 1 mV or 1 µA |
| Periodic quantity | When that fails and both runs cross their own mean at least eight times: the mean periods differ by at most 0.1 %, and the largest and the smallest values by at most 0.001·*w* + floor |
| Speed | The time of run B is at most 1.5 times that of run A, each taken as the shorter of two runs. A circuit whose run A takes less than 50 ms is not judged |

- CircuitResult names the circuit, the worst quantity with its deviation, and the speed ratio.
- `agrees` holds when every quantity of every circuit agrees; `fastEnough` when no judged circuit is slower than the limit.
- The comparison runs in the test harness over the compiled application. The application does not run it. What follows from a difference is decided by people, by the table of [C_EDF_03_04](./element-definitions.concept.md#C_EDF_03_04).

### 02_13. Changes to other specifications  {#SP_EBL_02_13}

The plan applies each change to its document before any code.

| Document | Change |
|----------|--------|
| [SP_SIM_01_01](./simulator-engine.sp.md#SP_SIM_01_01), [SP_SIM_02_03](./simulator-engine.sp.md#SP_SIM_02_03) | A new field, the moment asked for by elements during the present step, empty at the start of every step. Before the next step starts, when that step would end after the moment, its length becomes the distance to the moment, not below the smallest step, and the circuit is stamped again. The usual growth of the step applies from the step after |
| [SP_AGA_03_06](./agent-api.sp.md#SP_AGA_03_06) | Two warning keys and codes: `script_stopped` and `definition_value` ([§03_03](#SP_EBL_03_03)) |
| [SP_EDF](./element-definitions.sp.md) | Applied with this specification: state arrays in the report and in draw-time names, the shape `grid`, a value that the behaviour cannot be structured with is a refused value, the links from the concept to this document |
| Window policy (audit ITEM-15) | The content security policy of the window must permit generated code |

## 03. Validation Rules  {#SP_EBL_03}

### 03_01. Rules of the check  {#SP_EBL_03_01}

Each issue of `prepare` and `structure` carries one rule. `checkDefinition` reports it as `behaviour_error` with the rule, the line and the column. All are errors unless marked.

| Rule | Condition |
|------|-----------|
| syntax | The text does not follow the grammar; the message names what was expected |
| unknown_name | A name that nothing declares, a local read before any assignment, a function used before its definition |
| name_clash | A declared name equals another name of the namespace ([§01_03](#SP_EBL_01_03)) |
| wrong_section | A statement, a write or a function call in a section that does not allow it ([§01_05](#SP_EBL_01_05)); a section given twice |
| not_structural | An expression that must be structural is not |
| bad_access | `V` or `I` of something that is not a point, of a point against itself, or `I` read for a pair without a voltage contribution |
| contribution_clash | Two voltage contributions on one pair, a voltage and a current contribution on one pair, or a voltage contribution under a condition that is not structural |
| reading_unset | A reading of the definition that the text never assigns |
| reading_twice | A reading assigned in both `analog` and `accepted` |
| bad_arguments | A wrong number of arguments; an operator with memory or a limiter in a place [§01_04](#SP_EBL_01_04) does not allow; `noise()` in `accepted` |
| absent_pin | At the given parameter values the text names a pin that is not present |
| bad_index | A structural index that is not whole or lies outside its array or pin |
| too_large | A limit of [§03_02](#SP_EBL_03_02) is passed |
| not_supported | The page does not permit generated code |
| unused (warning) | A local that is assigned and never read |

### 03_02. Limits  {#SP_EBL_03_02}

| Item | Limit |
|------|-------|
| Text | 64 KiB |
| Nesting of statements and of expressions | 64 |
| Internal nodes; state variables; state arrays; functions | 64; 256; 32; 64 |
| Arguments of a function | 8 |
| Elements of all state arrays of one element | 1 048 576 |
| Repetitions unrolled in one section | 10 000 |
| Contributions after unrolling; of them voltage contributions | 2 000; 256 |
| Operations of one section after unrolling | 100 000 |
| Budget of one script run | 100 000 units |

A limit that depends on parameter values is checked by `structure`.

### 03_03. Run-time events  {#SP_EBL_03_03}

Both are warnings of the simulator's event list ([SP_AGA_03_06](./agent-api.sp.md#SP_AGA_03_06)) and name the element.

| Code | Raised | How often |
|------|--------|-----------|
| `script_stopped` | A run of the script ends with a fault; the message holds the reason | once, when the status becomes `off` |
| `definition_value` | `start` or `accepted` assigns a value that is not finite | once for an element until its next reset |

Neither stops the simulation.

## 04. State Transitions  {#SP_EBL_04}

### 04_01. A step attempt  {#SP_EBL_04_01}

    [closed] --start of step--> [open] --accepted--> [closed]
    [open] --start of step, same time--> [open]      (copy restored)
    [open] --start of step, later time--> [open]     (accept with the kept voltages, then a new copy)
    [any] --reset--> [closed]

| From | To | Condition | Side effects |
|------|----|-----------|--------------|
| closed | open | the simulator starts a step | copy taken; noise drawn; `start`, then the script |
| open | closed | the simulator accepts the step | values-only evaluation; operator memory stored; `accepted`; copy dropped |
| open | open | a step starts at the same time | copy restored; noise drawn again; `start` and the script run again |
| open | open | a step starts at a later time | the forced step is accepted first |

### 04_02. The script of an element  {#SP_EBL_04_02}

    [on] --fault--> [off] --reset--> [on]

A structure change or a load also gives `on`. Nothing but a fault gives `off`.

### 04_03. Consent to a definition  {#SP_EBL_04_03}

    [not allowed] --answer "Allow" | saved in the editor--> [allowed] --forget | content changes--> [not allowed]

| From | To | Condition | Side effects |
|------|----|-----------|--------------|
| not allowed | allowed | `allow` from a user action | record stored; elements of that definition become resolved |
| allowed | not allowed | `forget`, `forgetAll` | record removed; those elements become placeholders and keep their records |
| allowed | not allowed | the definition is replaced by one with another canonical text | no record matches the new digest |

## 05. Verification Criteria  {#SP_EBL_05}

### 05_01. Functional Expectations  {#SP_EBL_05_01}

| Contract | Scenario | Input | Expected outcome | Test |
|----------|----------|-------|------------------|------|
| prepare | Valid texts | the twelve behaviours of the spike, written in this grammar | `ok`; state names, arrays and `hasScript` as written | keep |
| prepare | Each rule | one faulty text per rule of [§03_01](#SP_EBL_03_01) | that rule, with line and column | keep |
| structure | Repeated pins | an AND gate over `in[k]`, inputs 2, 3 and 8 | one structure per count; elements with equal counts share it | keep |
| Solver entries | Linear element | a resistor and a capacitor against the built-in ones | equal voltages and currents within the tolerance of [§02_12](#SP_EBL_02_12) | keep |
| Solver entries | Nonlinear element | diode, transistor, op-amp circuits of the spike | the same | keep |
| One time step | Repeated step | a circuit that makes the simulator halve its step, with a flip-flop in it | the state after the step equals that of a run with the smaller step from the start | keep |
| One time step | Forced step | a circuit the simulator forces through | time moves on; the element has run `accepted` once for that step | keep |
| Operators | Both methods | a capacitor with `euler` 0 and 1 against the built-in one with and without its option | equal | keep |
| Limiters | Junction | 30 diodes in series | converges as the built-in diodes do | — |
| Script | A memory | write and read back 256 words through address pins | the words read are the words written; state saved and loaded | keep |
| Script | Each fault | an endless loop; an index of 300 in an array of 256; a division by zero stored | status `off` with `limit`, `index`, `value`; the rest of the circuit keeps running | keep |
| Script | `$step_at` | a delay of 1.25 steps | a step ends at the moment asked for | — |
| Consent | Foreign scripted definition | open a file with one | one question; elements are placeholders until "Allow"; the answer survives a restart | keep |
| Consent | Changed content | the same name with one character of the script changed | asked again | keep |
| Saved state | Round trip | a running circuit with state, arrays and a capacitor: text → JSON → text | equal text; the run continues with equal values | keep |
| Reference comparison | A type that agrees, one that differs | resistor; the triode of the spike | `agrees` true; false with the worst quantity named | — |

### 05_02. Invariant Checks  {#SP_EBL_05_02}

| Invariant | Verification method | Test |
|-----------|---------------------|------|
| State changes only at the start of a step or after acceptance | a text that assigns state in `analog` is refused by `prepare` | keep |
| The same circuit, parameters and step give the same result without `noise()` | run twice, compare every sample | keep |
| A definition cannot stop the simulation | texts that divide by zero, take the root of a negative number, loop without end: the simulation keeps running and names the element | keep |
| A script never writes solver entries | the grammar has no contribution in `script`; `prepare` refuses one | — |
| Generated code holds no text of the author | generate code for a text whose names and comments are marker strings; search the code for them | keep |
| Generated code names nothing of the page | the generated text of every test definition is read by a checker that allows only the vocabulary of [§02_10](#SP_EBL_02_10) | keep |
| Consent comes only from the user | call every Agent API operation with a scripted definition; the consent store is unchanged | keep |
| `prepare` runs nothing and changes nothing | compare stores and documents before and after | — |
| `entries` never changes while a structure lives | record the written places over a run; all are in `entries` | — |

### 05_03. Integration Scenarios  {#SP_EBL_05_03}

| Scenario | Preconditions | Steps | Expected result | Test |
|----------|--------------|-------|-----------------|------|
| A defined diode in a rectifier | the diode definition of the spike | build the circuit, run, plot the reading | the plot equals that of the built-in diode | keep |
| A slider on a structural parameter | a gate with an `inputs` parameter | move the slider from 2 to 4 while running | the element gets two more posts, its state is kept, the run continues | — |
| Undo with script state | a memory element with written words | edit the circuit; Undo | the words are those before the edit | keep |
| A scripted definition from an agent | — | an agent defines it and adds an element | the element is `not_allowed`; the user allows it from its dialog; it runs | — |
| The page refuses generated code | a window policy without that permission | open a circuit with defined elements | placeholders with the status `refused` and the rule `not_supported`; other elements run | — |

### 05_04. Edge Cases and Boundaries  {#SP_EBL_05_04}

| Case | Input | Expected behavior | Test |
|------|-------|-------------------|------|
| No `analog` section | a text with `start` only | valid; the element connects nothing; pins are reported unused | — |
| Voltage loop | `V(a,b)`, `V(b,c)` and `V(a,c)` contributions | structured; the simulator reports its usual loop message | — |
| Two voltages on one pair | `V(a,b)` twice, also as `V(b,a)` | `contribution_clash` | — |
| Absent pin outside a structural `if` | a pin with `when: has_reset`, named unguarded | `absent_pin` when `has_reset` is 0: at the check if that is the default, else the value is refused | keep |
| Budget boundary | a loop of 100 000 iterations; of 100 001 | runs; `limit` | — |
| Array at the limit | 1 048 576 elements; one more | structured; `too_large` | — |
| Value not finite in one iteration | `ln` of a voltage that passes zero | that iteration does not agree; the step converges when the voltage is positive again | — |
| `$step_at` too near | a moment inside the present step | ignored; the script sees the moment as passed at the next step | — |
| Saved state that does not fit | an array run past the upper bound | dropped with `import_setting_invalid`; the array keeps its initial value | — |
| Clock faster than the step | two edges inside one step | not seen, as with built-in logic | — |

## 06. Reversibility  {#SP_EBL_06}

### 06_01. Rollback Strategy  {#SP_EBL_06_01}

| Aspect | Rollback approach |
|--------|-------------------|
| Data/state changes | State of defined elements lives in their records ([SP_EDF_01_12](./element-definitions.sp.md#SP_EDF_01_12)); a build without the language keeps those records as placeholders and writes them back |
| Artifacts | The consent store stays in the persistent storage under its own key and is ignored by a build without the feature |
| Dependent modules | Definitions of the kind `equations` become unusable and are refused with one message; `circuit` and `builtin` behaviours are not affected. [C_DED](./definition-editor.concept.md) loses its behaviour page and [C_MXC](./model-exchange.concept.md) its Verilog-A side |
| External contracts | The two event codes and the simulator's step request are removed; the request is used by nothing else |
| Built-in types | A type that took its behaviour from equations goes back to its code while the code exists ([SP_EDF_04_03](./element-definitions.sp.md#SP_EDF_04_03)) |

The minimum safe state is a build that still reads the records and shows placeholders.

## 07. Design Decisions  {#SP_EBL_DEC}

### DEC_01 — Which statement forms?  {#SP_EBL_DEC_01}

> **Status:** resolved (agent)
> **Date:** 2026-12-24
> **Decision owner:** agent (SpecAuthor)
> **Level:** specification

**Question:** [C_EBL_DEC_01](./behaviour-language.concept.md#C_EBL_DEC_01) chose the style of Verilog-A. How close are the statements?

**Options considered:**
| Option | Consequence |
|--------|-------------|
| A — The forms of Verilog-A: `begin … end`, `<+`, `electrical`, `real`, `ddt`, `idt`, `$abstime`, `$vt` | The body of a simple Verilog-A module reads here almost unchanged, which makes import and export a small step |
| B — Curly braces, as the spike wrote them | Shorter; a private syntax that only looks similar |

**Decision:** A
**Rationale:** The developer chose the style for its known meaning. Where a form means the same, it is written the same.
**Rejected because:** B gives up the one benefit of the choice.

Differences from Verilog-A, all deliberate:

| Here | Verilog-A | Why |
|------|-----------|-----|
| Pins and parameters come from the definition | module header | one source for the interface |
| `start`, `accepted`, `script` sections | events | state must not change between iterations |
| Locals need no declaration | `real` declarations | shorter; an exporter adds them |
| `pnjlim(x, vt, vcrit)`, `steplim`, `rangelim` | `$limit(x, "pnjlim", …)` | no text strings in the language |
| Second and third argument of `ddt` and `idt` | a tolerance | initial value and method |
| `$dt`, `$step_at`, `noise()` | — | the step is visible to an element |

### DEC_02 — How does the text reach repeated pins?  {#SP_EBL_DEC_02}

> **Status:** resolved (agent)
> **Date:** 2026-12-24
> **Decision owner:** agent (SpecAuthor)
> **Level:** specification
> **Concept question:** whether equations may have a repetition at all is the developer's, recorded as [C_EBL_DEC_05](./behaviour-language.concept.md#C_EBL_DEC_05) (`proposed`); this record decides only its form

**Question:** A definition may repeat a pin by a parameter ([SP_EDF_01_03](./element-definitions.sp.md#SP_EDF_01_03)). The concept gives equations no loops. How does a gate sum its inputs?

**Options considered:**
| Option | Consequence |
|--------|-------------|
| A — A `for` with bounds from parameters, unrolled when the element is built; `pin[k]` and state arrays with a structural index | Nothing loops while the circuit runs, so the time of one evaluation is still known; one structure for each set of structural values |
| B — Loops in the equations | Simple to write; evaluation time is no longer bounded by the text |
| C — Repeated pins only for scripts | Every gate would need the user's consent |

**Decision:** A
**Rationale:** It keeps the reason for the rule of the concept and matches the generate loops of Verilog-A. State arrays with a structural index come with it, which lets counters and shift registers of a parameter length be written without a script.
**Rejected because:** B breaks the bound; C makes ordinary logic a matter of trust.

### DEC_03 — What is the script?  {#SP_EBL_DEC_03}

> **Status:** resolved (agent)
> **Date:** 2026-12-24
> **Decision owner:** agent (SpecAuthor)
> **Level:** specification

**Question:** Where do loops, functions and free indices stand, and what makes a definition need consent?

**Options considered:**
| Option | Consequence |
|--------|-------------|
| A — A section of its own, `script`, with functions beside it | Consent depends on one visible fact; the other sections stay bounded |
| B — Script statements anywhere in `start` | One section less; whether a text is a script depends on details of its statements |

**Decision:** A
**Rationale:** The user is asked about something that can be pointed at. Functions never call themselves, so the call depth is bounded by the text and only loops need the budget.
**Rejected because:** B makes the question to the user hard to explain.

### DEC_04 — What does consent cover?  {#SP_EBL_DEC_04}

> **Status:** resolved (agent)
> **Date:** 2026-12-24
> **Decision owner:** agent (SpecAuthor)
> **Level:** specification

**Question:** The concept remembers the answer "for exactly that content". Which content?

**Options considered:**
| Option | Consequence |
|--------|-------------|
| A — The canonical text of the whole definition | Any change asks again; the same rule as equality of definitions |
| B — The behaviour text only | A changed symbol or default does not ask again; the same script under other pins is allowed silently |

**Decision:** A
**Rationale:** A script means something only with its pins and parameters. An edit by the user in the editor gives consent anyway, so A costs the user nothing.
**Rejected because:** B allows a definition the user never saw.

### DEC_05 — Which step does `$step_at` change?  {#SP_EBL_DEC_05}

> **Status:** resolved (agent)
> **Date:** 2026-12-24
> **Decision owner:** agent (SpecAuthor)
> **Level:** specification

**Question:** A script runs at the start of a step whose length is already known to every element. Does its request shorten that step or the next?

**Options considered:**
| Option | Consequence |
|--------|-------------|
| A — The next step | Every element sees one length for the whole step; a moment nearer than one step is met one step late |
| B — The present step | Exact for near moments; elements that already used `$dt` in `start` would have used a wrong length, or all would run twice |

**Decision:** A
**Rationale:** One length per step is an assumption of every element with memory. The request holds for one step, so the simulator keeps no list.
**Rejected because:** B needs a second pass over all elements at every request.

### DEC_06 — Where do readings and currents come from?  {#SP_EBL_DEC_06}

> **Status:** resolved (agent)
> **Date:** 2026-12-24
> **Decision owner:** agent (SpecAuthor)
> **Level:** specification

**Question:** The last evaluation of `analog` in a step was made before the last solution. Which values does the user see?

**Options considered:**
| Option | Consequence |
|--------|-------------|
| A — One more evaluation at the accepted voltages, values only | Exact values, also for a linear element that is evaluated once per step; the same pass stores the operator memory |
| B — The values of the last iteration | Free; a linear element would show the values of the step before |

**Decision:** A
**Rationale:** A resistor must show the current of the present step. The pass is cheaper than an iteration, and the spike already had it for the operator memory.
**Rejected because:** B shows values one step old for the most common elements.

### DEC_07 — Initial value and method of `ddt` and `idt`  {#SP_EBL_DEC_07}

> **Status:** resolved (agent)
> **Date:** 2026-12-24
> **Decision owner:** agent (SpecAuthor)
> **Level:** specification

**Question:** Built-in capacitors and inductors have an initial value and a choice between two integration methods. How does a text state them?

**Options considered:**
| Option | Consequence |
|--------|-------------|
| A — Optional second and third arguments | The built-in types can be written; the second argument differs from Verilog-A, where it is a tolerance |
| B — Trapezoidal only, no initial value | Pure Verilog-A; capacitors and inductors could never leave the code |

**Decision:** A
**Rationale:** Full separation of the built-in types is the goal of the epic. An importer drops a Verilog-A tolerance and reports it.
**Rejected because:** B keeps the most used elements in the code.

## Changelog

| Date | Change |
|------|--------|
| 2026-12-24 | Initial version |
| 2026-12-24 | Pre-commit review: `prepare` gets the parameters of each pin's `repeat` and `when`, `structure` gets the pin counts; `drivenPins`; the consent store has a size; a save asks before it allows a script the user neither wrote nor allowed; `not_supported` is a rule of a refused definition |
| 2026-12-24 | With [SP_DED](./definition-editor.sp.md): `renameInText`; the trial allowance in `isAllowed` |
