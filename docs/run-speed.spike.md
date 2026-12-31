# Spike: Speed of a full-speed run, and what of the engine may move to Rust

> **Status:** concluded
> **Created:** 2026-12-31
> **Updated:** 2026-12-31
> **Author:** main
> **Time-box:** 1 session; at most 40 minutes of machine time for measurement runs, one extra GWT compile, at most 10 external sources
> **Scope:** codebase + external + prototype (throwaway kernels and benchmark scripts in a scratch area; one optimized GWT build in a detached worktree; no project code is changed)
> **Mode:** single
>
> **Target concept:** to be created, or a revision of [C_SIM](./simulator-engine.concept.md) and [C_SLV](./linear-solver.concept.md) — the spike's verdict decides which
> **Serves:** —
> **Question(s):**
> 1. Where does the wall time of a full-speed run go — the elements' `doStep`, the linear system (snapshot restore, factorization, solve), the distribution of node voltages, the scopes and the step observer, the slice overhead — on a small, a medium and a large circuit, and which changes inside the present Java/GWT engine give the largest gain (an optimized GWT compile instead of the draft one, the dense-to-sparse threshold, typed arrays, the run loop)?
> 2. Which parts of the engine can run as Rust — as WASM inside the page, or natively in the Tauri core — at what cost per crossing, and with what measured gain over the GWT JavaScript in the engine the desktop shell uses (JavaScriptCore of WebKitGTK)?
> 3. What does each option cost in structure: what must be split from GWT, what must be ported, what happens to the bit-identical dense path and to the web variant?
> 4. Which form of the engine can run several simulations at once on the cores of the machine — a population of circuit variants for an optimization (a genetic algorithm) or a fit of parameters — in the desktop shell's WebKitGTK and in a browser: Web Workers with one engine instance each, WASM threads over a shared memory, or native threads of the Tauri core; what does each need from the page (cross-origin isolation, response headers) and from the build?

## Context

The developer asked to optimize the full-speed run of the simulation (the request's word is «форсування симуляції»; read here as the run that advances simulated time as fast as the machine allows — "Run for…" and the agent `run`, [SP_APC](./app-controller.sp.md) §02_08 — not as the steps forced through without convergence) and whether a part of the logic and of the mathematics can be implemented in Rust. Since 2026-12-30 the desktop application is a Tauri 2 shell with a Rust core ([C_DSH](./desktop-shell.concept.md)), so Rust is already in the build; the engine itself is Java compiled by GWT to JavaScript and runs in the page.

What the project already knows:

- **The solver is the only part with no element code in it.** The stepping loop (`CircuitSimulator.stepLoop`) calls `startIteration`, `doStep`, `stepFinished` and `setNodeVoltage` of the 178 element classes; between them stand `LinearSystem.restoreSnapshot`, `factor` and `solve`.
- **Accelerators for the solve of one step were examined on 2026-10-05** ([sparse-solver.spike.md](./sparse-solver.spike.md)): WebGPU, a server and a native helper were rejected (a crossing per Newton iteration costs more than the solve), WASM-KLU was left conditional with an estimated gain of 1.5–3× over a JavaScript sparse LU. The runtime was NW.js then.
- **A call into WASM per device is slower than hand-written JavaScript** ([element-definition-format.spike.md](./element-definition-format.spike.md), Entry on speed: a diode 102 ns against 48 ns, an NMOS 326 ns against 118 ns, in Node).
- **The build is a draft compile** (`gwt.draftCompile=true`, style `DETAILED`, [SP_PLT](./platform-bridge.sp.md) §02_07) for the released packages too; the audit's proposed decision on a release build profile is open (PL_AUDIT_20260930_173830_DEC_01).
- **Throughput before this spike** (skill `automation/agent-run-behaviour`, headless Chromium, draft build): 60 thousand steps per second on a 5-element RC circuit, 9.3 thousand on a buck converter, 1.5 thousand on a 20-transistor op-amp of 107 elements.
- **The engine cannot leave the page without a split:** 150 of 413 `client/` files import `com.google.gwt.*` (counted 2026-12-31; skill `simulator/solver-performance`, pitfall 8).

The developer added during the investigation (2026-12-31): WASM suits the project if it can use several threads — heavier tasks will need it, an optimization such as a genetic algorithm and a fit of parameters. The unit of parallel work is therefore a whole simulation run of one circuit variant, and question 4 was added.

## Exploration Log

The entries M1–M5 are the Researcher's measurements of 2026-12-31. The machine is an Intel i5-6300U: 2 physical cores with 2 threads each (the "4 cores" the system reports); the researcher ran one measurement at a time, the developer's own desktop session with a browser stayed open beside them. The scripts, the kernels and the result files are kept in `.dev_flow/cache/run-speed-spike/`. The entries E1 and E2 are the main agent's.

### M1 — where the time of a run goes (draft build)

**Tried.** The built `target/site` (draft compile, style `DETAILED`) in headless Chromium 159 over CDP, each circuit imported into a background document, one warm-up `run {reset: true, maxPoints: 0}`, three timed runs of the same span, then one run under the CPU profiler (sampling 100 µs). Every sample is attributed to the leaf-most frame of its stack that belongs to a part of the step, so a GWT helper (`System.arraycopy`, a cast check) counts for the part that called it. The shares are of the busy time, the idle time of the profile is given apart.

| Circuit | Elements | Reduced m, path | Steps/s (median of 3) | µs per step | Newton iterations per step |
|---|---|---|---|---|---|
| `lrc.txt` (linear) | 7 | 3, dense | 76 600 | 13 | 1 |
| `multivib-a.txt` (2 BJT, oscillator) | 26 | 5, dense | 11 100 | 90 | 2.2 |
| `opint-invert-amp.txt` (20-BJT op-amp) | 107 | 25, dense | 2 130 | 470 | 2.3 |
| `alu74181.txt` (digital) | about 410 | 81, sparse, linear | 3 490 | 286 | 1 |
| diode ladder, 300 sections (generated) | 603 | 302, sparse | 512 | 1 950 | 2.65 |

Iterations per step = factorizations per step + 1 for a nonlinear circuit (the counters of diagnostics `solver`); a linear circuit factors once per analysis.

Share of busy time, per cent:

| Part | lrc | multivib | op-amp | ALU | diode ladder |
|---|---|---|---|---|---|
| elements' `doStep` | 1.7 | 14.1 | 20.3 | 10.1 | 23.4 |
| stamping primitives under `doStep` (`stampMatrix`, `stampRightSide`, `addEntry`, `addRhs`) | 1.0 | 2.9 | 8.7 | 1.4 | 3.9 |
| `startIteration` + `stepFinished` | 13.5 | 2.1 | 2.0 | 1.7 | 2.5 |
| `LinearSystem.restoreSnapshot` | 6.0 | 14.7 | 13.2 | 0.5 | 1.7 |
| `factor` | 0 | 10.1 | 16.3 | 0 | 10.6 |
| `solve` | 2.1 | 0.8 | 1.3 | 0.7 | 2.0 |
| `applySolvedRightSide` + `setNodeVoltages` + elements' `setNodeVoltage` | 21.4 | 10.5 | 11.9 | 51.2 | 27.9 |
| scopes, the step observer and what a slice does on entry | 25.1 | 13.7 | 6.0 | 6.2 | 6.4 |
| `stepLoop` / `runSteps` themselves | 16.2 | 17.8 | 5.5 | 15.5 | 8.2 |
| garbage collector | 0.9 | 1.0 | 1.8 | 0.1 | 0.6 |
| `(program)` — time outside JavaScript frames | 11.3 | 11.8 | 12.1 | 11.3 | 10.8 |
| unattributed | 0.8 | 0.5 | 0.7 | 1.2 | 2.0 |
| idle, per cent of the wall time of the profile | 10.8 | 11.0 | 10.0 | 10.8 | 9.7 |

Top classes of `doStep`: `TransistorElm` (13.3 % of the multivibrator, 19.7 % of the op-amp), `Diode` + `DiodeElm` (15.0 + 7.6 % of the ladder), `GateElm` (8.0 % of the ALU), `CapacitorElm` and `Inductor` (under 1 % each of `lrc`).

**Findings.**

- **No part dominates.** The linear system (restore + factor + solve) is 8 % of a small linear circuit, 26 % of the multivibrator, 31 % of the op-amp, 14 % of the diode ladder and 1 % of the digital circuit. The largest single part of a digital or a large circuit is the distribution of node voltages to the elements (51 % and 28 %).
- **A fifth of the wall time of every run is not simulation.** The idle time (10–11 % of the wall time) and `(program)` (11–12 % of the busy time) are the same in all five circuits. `Slices` works 15 ms of a 20 ms slice and yields with a zero timer, which the engine delays; on entry of a slice the document scope sets the menu check items and status texts (`CheckboxMenuItem.setState` is 1.7–2.0 % of every profile, `Element.setInnerHTML` up to 2 %).
- **The snapshot restore costs as much as the factorization on the dense path.** It is 13–15 % of a small nonlinear circuit, and almost all of it is the GWT emulation of `System.arraycopy` on `double[][]` rows (`ArrayHelper.copy`, `getClass`, the type-marker test): 11.7 of the 13.2 points on the op-amp. The same helper is 3.4 of the 10.1 factor points of the multivibrator (the copy into `preFactor`, kept for the singular-matrix dump when m ≤ 12) and 3.7 points of `stepLoop` on `lrc` (`lastNodeVoltages`).
- **The dense factor of the op-amp works on a matrix of 43 non-zeros in 625 cells** (m = 25): it is a dense Crout loop over a matrix that is 93 % zeros.
- **Throughput against the earlier measurement** (skill `automation/agent-run-behaviour`, Chromium 153, runs with probes): the op-amp gives 2.1 thousand steps per second here against 1.5 thousand, a 7-element `lrc` 77 thousand against 60 thousand of the 5-element RC.

**Open questions.** Which share of `(program)` is the timer wait and which is work of the browser between tasks — a run with a longer slice would show. Whether the distribution of voltages can be replaced by elements reading the node array (a pull instead of a push) without touching 178 classes.

### M2 — an optimized GWT compile against the draft one

**Tried.** `mvn -q prepare-package -DskipTests -Dgwt.draftCompile=false -Dgwt.style=PRETTY` in the detached worktree at HEAD (the plugin's default optimization level): 92 s of wall time against the usual draft compile, 1.9 GB of memory at the peak, a script of 4.4 MB against 17 MB. Then the measurement of M1 on that build, the same spans, the same session order.

| Circuit | Draft, steps/s | Optimized, steps/s | Ratio |
|---|---|---|---|
| `lrc.txt` | 76 600 | 120 700 | 1.57 |
| `multivib-a.txt` | 11 100 | 21 800 | 1.96 |
| `opint-invert-amp.txt` | 2 130 | 3 050 | 1.43 |
| `alu74181.txt` | 3 490 | 3 760 (runs 3 240–4 880) | 1.08 |
| diode ladder, 300 sections | 512 | 595 | 1.16 |

**Findings.**

- **The optimized compile is the cheapest gain: 1.4–2.0 times on small and medium analog circuits, 1.1–1.2 times on the large and the digital one**, with no change of source. The step results of the five circuits were the same on both builds (the same step counts, the same factorization counters).
- **The shares barely move** on the op-amp: `doStep` 18.7 %, stamping 7.0 %, restore 11.1 %, factor 22.4 %, solve 1.6 %, distribution 11.9 %, idle 11.3 % of the wall time. The compiler removes the accessor and cast overhead everywhere; it does not remove `arraycopy` (8.3 % of the samples of the op-amp profile), `canCast` (4.8 %) or the slice overhead.
- **The optimized build keeps short readable names with style `PRETTY`** (`lu_factor`, `doStep_37`, `$restoreSnapshot`), so a profile stays readable; methods are inlined, and the classes of `doStep` are told apart by a number only.

**Open questions.** The gain in WebKitGTK was not measured (the engine of the shell); the earlier comparison of solver steps per second found the two engines equal on this machine. The effect on the size of the packages and on the time of `npm run buildgwt` in everyday work speaks for a release profile beside the draft one, the open decision PL_AUDIT_20260930_173830_DEC_01.

### M3 — a WASM kernel against JavaScript

**Tried.** Throwaway kernels in C compiled with `clang --target=wasm32 -O3 -nostdlib -ffp-contract=off` and linked with the `rust-lld` of the Rust toolchain (the Rust wasm target is not installed; the code generator is the same LLVM, so the speed stands for Rust's). The JavaScript counterparts: plain arrays as GWT emits for `double[]`, and typed arrays. Each case ran after a 300 ms warm-up, best of 5 batches, two processes per engine, in `/usr/lib/webkit2gtk-4.1/jsc` (JavaScriptCore of WebKitGTK 2.54.5, the engine of the shell) and in Node 26 (V8). The dense and sparse kernels are ports of `CircuitMath.lu_factor`/`lu_solve` and of `SparseLu.refactor`/`solve`; the sparse pattern comes from the kit's JavaScript symbolic phase.

Crossing cost, ns per call from JavaScript:

| Case | JavaScriptCore | V8 |
|---|---|---|
| empty exported function | 4.3 | 0.5 |
| two numbers in, one out | 4.9 | 2.9 |
| `F64.set(typed array)` into the module's memory, m = 8 / 64 / 512 | 35 / 39 / 80 | 23 / 29 / 66 |
| element loop from a plain array into the memory, m = 8 / 64 / 512 | 13 / 100 / 807 | 9 / 78 / 593 |
| writing computed values through a `Float64Array` view of the memory, m = 8 / 64 / 512 | 9 / 117 / 879 | 10 / 101 / 795 |
| the same writes into a plain array | 10 / 111 / 880 | 8 / 60 / 463 |

One Newton iteration of the dense path (restore the matrix and the right side from the snapshot, factor, solve), µs:

| Matrix | JSC plain arrays | JSC typed, flat | JSC WASM | plain / WASM | V8 plain arrays | V8 WASM | plain / WASM |
|---|---|---|---|---|---|---|---|
| generated net, m = 8 | 1.0 | 1.6 | 0.56 | 1.8 | 0.98 | 0.56 | 1.7 |
| generated net, m = 20 | 9.2 | 8.7 | 4.7 | 2.0 | 10.0 | 4.5 | 2.2 |
| generated net, m = 51 | 125 | 98 | 58 | 2.2 | 122 | 54 | 2.3 |
| generated net, m = 64 | 237 | 192 | 112 | 2.1 | 233 | 105 | 2.2 |
| generated net, m = 100 | 869 | 684 | 422 | 2.1 | 860 | 392 | 2.2 |
| captured diode ladder, m = 102 | 894 | 703 | 434 | 2.1 | 942 | 414 | 2.3 |
| captured grid, m = 99 | 851 | 666 | 405 | 2.1 | 831 | 382 | 2.2 |

One Newton iteration of the sparse path (restore the values, refactorization on the fixed pattern, two triangular solves), µs:

| Matrix (captured) | m | JSC plain | JSC typed | JSC WASM | plain / WASM | V8 plain | V8 typed | V8 WASM | plain / WASM |
|---|---|---|---|---|---|---|---|---|---|
| diode ladder 200 | 202 | 10.3 | 43.7 | 11.0 | 0.9 | 18.7 | 27.5 | 7.5 | 2.5 |
| diode grid 14 × 14 | 197 | 70.5 | 60.7 | 35.3 | 2.0 | 133 | 217 | 29.5 | 4.5 |
| diode ladder 1000 | 1002 | 74.3 | 66.0 | 41.2 | 1.8 | 92.3 | 140 | 40.4 | 2.3 |
| RC ladder 2000 | 2002 | 154 | 124 | 82.6 | 1.9 | 185 | 286 | 75.4 | 2.5 |
| resistor grid 45 × 45 | 2024 | 2 410 | 1 790 | 1 310 | 1.8 | 4 470 | 7 880 | 1 200 | 3.7 |

A batch of junction diodes in one call (the port of `Diode.doStep` with its limiting step, no Zener branch), ns per diode in the settled state:

| Form | JSC, N = 30 | JSC, N = 1000 | V8, N = 30 | V8, N = 1000 |
|---|---|---|---|---|
| one object per diode with a method call (the project's shape) | 16.5 | 32.9 | 26.8 | 33.6 |
| loop over plain arrays | 12.9 | 22.5 | 31.0 | 34.8 |
| loop over typed arrays | 25.0 | 27.0 | 24.8 | 36.2 |
| WASM, `exp` compiled into the module (fdlibm) | 26.5 | 25.4 | 30.9 | 28.4 |
| WASM, imported `Math.exp` | 20.9 | 21.0 | 27.9 | 27.2 |

**Findings.**

- **A call into WASM costs 4–5 ns in the shell's engine**, so a crossing per Newton iteration is free against an iteration of 1–2000 µs; a crossing per stamp (a `doStep` of a transistor makes about 20) is not.
- **The dense LU is about twice as fast as WASM at every size from 8 to 100**: 1.8–2.2 times in JavaScriptCore, 1.7–2.3 times in V8. A flat typed array in JavaScript gives 1.2–1.3 times in JavaScriptCore from m = 51 up, nothing at m = 20, and is slower than plain arrays at m = 8; in V8 it gains nothing (from equal to plain arrays to 1.3 times slower; result file `m3_merged.json`, no column in the table).
- **The sparse refactorization and solves are 1.8–2.0 times faster in JavaScriptCore and 2.3–4.5 times in V8**; on the smallest ladder JavaScriptCore's plain arrays equal WASM. Typed arrays were slower than plain arrays in V8 in this harness (1.5–1.8 times), against the earlier spike's result in the other direction; the cause was not looked for.
- **Device mathematics gains nothing from WASM**: a diode costs 21–26 ns in WASM against 13–33 ns in JavaScript in JavaScriptCore, and 27–31 ns against 25–36 ns in V8; the exponential dominates and the engines' own `Math.exp` is as fast as a compiled one.
- **Bit identity holds for the linear algebra**: the WASM dense and sparse kernels gave the same bits as the JavaScript forms on every matrix, in both engines, with `-ffp-contract=off` (WASM has no fused multiply-add, the flag guards against the compiler forming one). What would break it: a changed order of operations (a row-oriented or blocked factorization, SIMD reductions), a relaxed-SIMD fused multiply-add.
- **Bit identity fails for a compiled `exp` in the shell's engine**: the fdlibm `exp` inside the module equals V8's `Math.exp` in all 200 000 samples, and differs from JavaScriptCore's (the C library's) in 9.8 % of them by one unit in the last place; 80 of 2000 diode outputs differed. With an imported `Math.exp` the WASM diode batch is bit-identical to JavaScript in both engines. The same fact already holds between the web variant and the desktop variant today: the two engines' `Math.exp` differ.
- **What this gives a whole run** (with the shares of M1): moving restore + factor + solve of the op-amp to WASM removes about half of 31 % of its busy time, a gain of about 1.2 times; on the diode ladder about 1.07 times; on linear and digital circuits nothing.

**Open questions.** The kernels were not run inside a page of WebKitGTK next to the GWT script (only in the `jsc` shell of the same library); M5 ran the dense kernel in the page's Workers and found the same speed (17 thousand operations per second at m = 51, the 58 µs of the table).

### M5 — parallel runs: Workers and WASM in the page

**Tried.** One page script, run in headless Chromium 159 (a plain static server, and one sending `Cross-Origin-Opener-Policy: same-origin` + `Cross-Origin-Embedder-Policy: require-corp`), in WebKitGTK 2.54.5 `MiniBrowser` under `WebKitWebDriver` on Xvfb (the same two servers), and inside the page of the debug shell `src-tauri/target/debug/circuitjs1-desktop` started by the project's test launcher (origin `tauri://localhost`). Workers are made from a Blob URL. Scaling: K Workers, each with its own instance of the M3 dense kernel (restore + factor + solve, m = 51), 30 000 operations each for WASM and 14 000 for the JavaScript port, 1.4–4 s per batch.

Facts of the environment:

| Fact | Chromium, plain | Chromium, isolated | WebKitGTK, plain | WebKitGTK, isolated | Tauri shell page |
|---|---|---|---|---|---|
| `typeof Worker` | function | function | function | function | function |
| `navigator.hardwareConcurrency` | 4 | 4 | 4 | 4 | 4 |
| `crossOriginIsolated` | false | true | false | true | false |
| `typeof SharedArrayBuffer` | undefined | function | undefined | undefined | undefined |
| `new WebAssembly.Memory({shared: true})` | ok | ok | ok | ok | ok |
| posting that memory to a Worker | throws (needs isolation) | ok, shared | throws ("can not be cloned") | ok, shared | throws ("can not be cloned") |
| a Worker instantiates a module from posted bytes | ok | ok | ok | ok | ok |
| step of `performance.now()` | 0.1 ms | 5 µs | 1 ms | 20 µs | 1 ms |

Total operations per second against the number of Workers:

| K | Chromium WASM | Chromium JS | WebKitGTK WASM | WebKitGTK JS | Shell page WASM | Shell page JS |
|---|---|---|---|---|---|---|
| 1 | 17 900 | 9 800 | 14 200–17 100 | 7 600–7 800 | 17 100 | 9 900 |
| 2 | 35 500 | 18 500 | 28 100–32 300 | 14 600–15 700 | 31 200 | 17 000 |
| 3 | 34 400 | 19 000 | 31 700–33 900 | 13 000–15 500 | 33 200 | 16 800 |
| 4 | 36 600 | 18 400 | 32 800–34 100 | 13 600–15 000 | 35 500 | 17 400 |

**Findings.**

- **Independent runs in Workers work in the shell as it is today**, with no header and no flag: a Worker of the `tauri://localhost` page compiles and runs a WASM module from bytes posted to it. A population of circuit variants needs no shared memory — each Worker holds its own engine instance and exchanges parameters and results by messages.
- **The scaling follows the physical cores.** Two Workers give 1.7–2.0 times the throughput of one (in WebKitGTK, whose runs spread, 1.65–2.3); the third and fourth add 0–20 % to that, and no count of Workers passes 2.1 times one Worker outside that spread. The machine has 2 cores with 2 threads each, and this floating-point load gains nothing from the second thread of a core. On this machine the ceiling of a parallel optimization is about 2 times, whatever the language.
- **The parallel gain multiplies with the kernel gain**: in a Worker the WASM kernel is 1.7–2.6 times the JavaScript port at every count of Workers — the gain of M3 or more.
- **Threads proper (one shared memory) are closed in the shell today**: the page is not cross-origin isolated, and a shared `WebAssembly.Memory` cannot be posted to a Worker. WebKitGTK does allow it once the two headers are sent (measured on the static server). The module would also have to be built for it (`-matomics -mbulk-memory`, linked with `--shared-memory --import-memory`). Part c — a run on shared memory — was not done: the developer's target is independent runs, which do not need it.
- **The GWT script cannot load in a Worker as it is built.** Its first statements are `var $wnd = $wnd || window.parent;` and `var $doc = $wnd.document;` (the linker installs the script in a frame of the page); the script names `$wnd.` 1173 times and `$doc.` 45 times. An engine instance per Worker therefore needs either the engine split from the page code (question 3) or an engine that is not the GWT script — a WASM one.
- **Routes without a Worker, not measured**: several hidden frames of one page could each hold their own GWT module, but frames of one origin share the page's thread, so no gain is expected; several windows of the shell may be separate web processes, each with the whole page.

**Open questions.** How a Worker-held engine is fed: the circuit as text and the parameter vector in, probe statistics out — the size of those messages against a run of some milliseconds was not measured. Whether the Tauri custom protocol can send the two isolation headers — entry E1.

### M4 — the round trip of one Tauri `invoke`

**Tried.** In the page of the debug shell on Xvfb (software drawing, the debug build of the core), the command `shell` with the operation `app.hello`, awaited one after another after 50 warm-up calls.

| Case | µs per call |
|---|---|
| `app.hello`, 2000 calls in sequence | 1 260 |
| the same with an array of 1000 doubles in the arguments, 1000 calls | 2 430 |
| 2000 calls started together, time over all | 343 |
| an `await` of nothing, for scale | 0.1 |

**Findings.** One crossing to the Rust core costs about a millisecond in this build, 250 000 times a call into WASM and more than a whole time step of every circuit of M1 but the diode ladder. A native kernel in the Tauri core can serve only work measured in many milliseconds per call — a whole run or a whole population, never a step or an iteration. A release build of the core was not measured (no Rust build in this spike); the transport, not the handler, sets the order of magnitude.

### E1 — external reading: the crossing to the Rust core, and threads of WASM

**Tried.** The documentation of Tauri 2 (calling Rust, calling the frontend, HTTP headers) and measurements other projects published for Tauri 2 on WebKitGTK; the state of threads in Rust's WASM targets. The main agent's reading, beside the Researcher's M4 and M5.

**Findings.**

- **An `invoke` is a request of the page, not a function call.** Tauri 2 carries it over the custom protocol `ipc://`, a fetch per call, with a fallback to `postMessage`; arguments and results are JSON unless the command takes a raw body and returns `tauri::ipc::Response`. A Channel carries data from Rust to the page only. Another project measured about 0.15 ms of fixed cost per call on Linux (Tauri 2.12.1, WebKitGTK 2.52.6, a Ryzen 7 5800X, a release build) and about 350 MB/s for raw bytes ([quiro#35](https://github.com/Acero-AD/quiro/issues/35)); a bare WebKitGTK message round trip was measured at 0.20–0.25 ms ([vulpi#72](https://github.com/vulpi-apps/vulpi/pull/72)). M4 found 1.3 ms in the debug core on this machine. The time steps of the circuits of M1 take 13, 90, 470, 286 and 1 950 µs on the draft build. The 1.3 ms of the debug core stands above every one of them but the largest; the 0.15 ms of the release build on the faster machine stands above the steps of the two small circuits and equals the whole linear part of the op-amp's step (about 31 % of 0.47 ms), which is all a native kernel would speed up. The call is asynchronous while the stepping loop is not.
- **Threads over a shared memory need what the shell does not give.** `app.security.headers` of the Tauri configuration can send the two isolation headers ([Tauri: HTTP headers](https://github.com/tauri-apps/tauri-docs/blob/v2/src/content/docs/security/http-headers.mdx)), but a page of `tauri://localhost` was reported not to become isolated by them on WKWebView, and the way out there was a loopback HTTP origin ([pdfcraft#201](https://github.com/PDFCraftTool/pdfcraft/issues/201)); on Linux one project reached `crossOriginIsolated` on a loopback origin with WebKitGTK 2.54.2 and still had no `SharedArrayBuffer` ([journal#111](https://github.com/2002Bishwajeet/journal/pull/111)). M5 agrees for this machine: with the headers on a static server WebKitGTK 2.54.5 shares a `WebAssembly.Memory` while `SharedArrayBuffer` stays undefined; in the shell page neither works.
- **Rust has no stable threads on `wasm32-unknown-unknown`.** `std::thread::spawn` is an unsupported stub there; the working route is a nightly compiler that rebuilds the standard library with atomics, plus `wasm-bindgen-rayon` ([wasm-bindgen-rayon](https://github.com/RReverser/wasm-bindgen-rayon), [rust#77839](https://github.com/rust-lang/rust/issues/77839)). The single-threaded target is stable, and one module instance per Worker needs nothing more.
- **Native threads of the Tauri core have no such limit**, and one crossing per run or per generation of a population is affordable at either figure above.

**Open questions.** The cost of an `invoke` in a release core on this machine (between the 0.15 ms of the faster machine and the 1.3 ms of the debug core); it does not change a verdict.

### E2 — structure: what each form of the engine costs

**Tried.** A reading of the code for the seams: what the solver, the stepping loop and the elements depend on; which approved documents already move in the same direction.

**Findings.**

- **The solver is a ready seam.** `client/solver/` is 12 files and 1 952 lines with no import of `com.google.gwt.*`, tested on a plain JVM (`src/test/.../solver`). The stepping loop reaches it through a narrow contract of `LinearSystem`: `beginStamp`, `addEntry`, `addRhs`, `reduce`, `selectPath`, `restoreSnapshot`, `factor`, `solve`. A WASM kernel fits behind it, with one condition: GWT's `double[]` is a plain JavaScript array and a module reads only its own memory, so the stamps of `doStep` must be written through a typed view of that memory — a bridge class of the platform layer, not JSNI inside the solver.
- **The elements are not a seam.** There are 178 classes in `client/element/`; 65 override `doStep`, 38 are nonlinear, 49 override `stepFinished`. Only 33 import GWT themselves, but their base class `CircuitElm` (2 684 lines) imports the canvas, `CirSim`, the editor, the scopes and the dialogs, so no element loads without the page. `CircuitSimulator` imports one GWT class and eleven element classes.
- **The GWT script is bound to a page** (M5): the module has one entry point and the default linker, which installs the script in a frame and reads `window.parent`. An engine in a Worker made from the Java code needs a second GWT module whose entry point reaches no drawing, dialog or menu code, and a linker that emits a script for a Worker; the compiler removes what the entry point does not reach, so the split is of references (the element base, `CircuitDocument`, the reading of a circuit), not of files.
- **The behaviour of elements is already planned to leave the Java classes.** The approved epic [E_EAD](./elements-as-data.epic.md) defines an element as data with its behaviour written as equations ([C_EBL](./behaviour-language.concept.md)), which the application translates into code of the page; twelve prototype definitions matched the built-in elements in the earlier spike. A translator that emits for a second engine is the only way to a Rust engine that does not keep 65 device classes twice by hand.
- **Three kinds of bit identity, each with its own condition.** The linear algebra is bit-identical between JavaScript, WASM and native code when the order of operations is kept and no fused multiply-add is formed (M3). The device mathematics is identical only where the same `exp` is used: a WASM engine that imports `Math.exp` equals the Java engine in the same web engine; a native engine and a WASM engine with a compiled `exp` equal each other (one library on both targets) but not the Java engine. The web variant and the desktop variant already differ from each other today, because V8's and JavaScriptCore's `Math.exp` differ (M3).
- **The web variant decides between WASM and native.** A WASM engine serves both variants ([SP_DSH](./desktop-shell.sp.md) §02_10); an engine in the Tauri core serves the desktop one only and leaves the browser on the Java engine.
- **Nothing of the Rust WASM tool chain is in the build.** The rustup target `wasm32-unknown-unknown` is absent on this machine and `src-tauri/` has no numeric code; the web variant builds today with Maven and Node alone, and a WASM part would add Rust to it.

**Open questions.** How large the reference split of the element base is in changed lines — a trial compile of an engine-only entry point would list what it still reaches. Whether GWT 2.13 has a linker for Workers that fits, or one must be written (a small class; community ones exist).

## Alternatives Considered

| # | Approach | Pros | Cons | Verdict |
|---|----------|------|------|---------|
| 1 | Optimized GWT compile for releases (`draftCompile=false`), the draft one for development | 1.4–2.0 times on small and medium analog circuits, 1.1–1.2 times on large and digital ones (M2); no source change; the script shrinks from 17 MB to 4.4 MB | 92 s per compile on this machine; a second build profile to maintain; the names in the script change (wrappers of tests and of the kit that look functions up by their `DETAILED` names) | Measured — the first step |
| 2 | Remove the slice overhead of a run (yield without the timer delay, longer slices for a background document, no menu and status updates on slice entry) | Up to a fifth of the wall time of every run, in all five circuits alike (M1) | Not prototyped; the responsiveness of the page during a run bounds the slice length | Promising — to be measured |
| 3 | Flat typed snapshot of the dense matrix, restore by one `set`; no `preFactor` copy outside a dump | Removes most of 13–15 % of a small nonlinear circuit's time (M1); stays in Java | Changes `LinearSystem`'s storage; the bit-identical dense path must keep its operation order (it does: only the copy changes) | Promising — to be measured |
| 4 | Sparse path, or a zero-skipping dense factor, below the present threshold of 64 | The op-amp factors a matrix that is 93 % zeros (M1); the earlier spike measured a refactorization winning from m ≈ 15–25 | Changes round-off against the present dense path — the bit identity of small circuits is the reason the threshold exists | A decision of the concept, not of speed alone |
| 5 | Linear solver as a WASM module in the page (Rust), stamps written into its memory | 1.8–2.2 times on the dense iteration, 1.8–2.0 times on the sparse one in the shell's engine, bit for bit the same results (M3); a crossing costs 4–5 ns | About 1.2 times on a whole run of a medium analog circuit, 1.07 on a large one, nothing on linear and digital ones; a second language and tool chain in the web variant's build for that | Not worth it alone |
| 6 | Device evaluation (`doStep` mathematics) in WASM | — | No gain: 21–26 ns against 13–33 ns per diode in JavaScriptCore, 27–31 against 25–36 in V8 (M3); a compiled `exp` breaks bit identity in the shell's engine | Rejected by measurement |
| 7 | A native kernel in the Tauri core, called per step or per iteration | Native speed, threads without limits | A crossing costs about a millisecond (M4) | Rejected by measurement |
| 8 | A whole engine per Worker for independent runs (WASM engine, or the GWT engine split from the page) | Works in the shell today without headers; scales with the physical cores, about 2 times on this machine (1.7–2.1 measured, M5); multiplies with any single-run gain | The GWT script does not load in a Worker as built; the engine must be split from the page or written anew for a subset of elements | The route for question 4 — its cost is question 3 |
| 9 | Whole runs in the Tauri core on native threads (a Rust engine) | A crossing per run or per population is affordable (M4); native threads, no isolation headers | A second implementation of the engine and of every element it supports; absent in the web variant | Open — the cost is question 3 |
| 10 | Threads over one shared WASM memory in the page | Needed only when one run is split across threads | Closed in the shell today (no cross-origin isolation); a sparse LU of these sizes does not parallelize well | Not needed for the stated target |
| 11 | The Java engine as a second GWT module without the page, one instance per Worker | All 178 element classes at once; one code base; the same results as the page's engine bit for bit; multiplies with rows 1–3 | The element base and the document must lose their references to drawing, dialogs and the editor on the path the engine reaches; a linker for Workers; no kernel gain | The route to parallel runs with the least risk |
| 12 | A Rust engine crate written by hand for a subset of elements, built as WASM for Workers and natively for the Tauri core | One source for both targets; the kernel gain of row 5 on top of the parallel gain; native threads in the desktop variant | Every supported element exists twice and must be kept equal by a reference comparison; results differ from the Java engine in the last bits unless `Math.exp` is imported; Rust enters the web variant's build | Not before the element behaviour is data (row 13) |
| 13 | A Rust or WASM engine fed by the element definitions of [E_EAD](./elements-as-data.epic.md): the translator of [C_EBL](./behaviour-language.concept.md) gets a second target | One definition of a device for both engines; the engine itself (matrix, Newton loop, time step) is small against the elements | Reaches only the element types already moved to definitions; depends on the epic's phases | The condition under which a Rust engine pays |

## Conclusion

**Verdict:**

1. **Where the time goes, and what speeds up the present engine — answered.** No part of a step dominates; the linear system is 1–31 % of a run by circuit. Three changes inside the Java engine carry the gain: the optimized GWT compile (measured, 1.4–2.0 times on small and medium analog circuits, 1.1–1.2 times on large and digital ones), the overhead of slices (a fifth of the wall time of every run, not prototyped) and the copy that restores the matrix snapshot (13–15 % of a small nonlinear circuit, not prototyped).
2. **What can run as Rust — answered: the linear solver can, and it gains little for one run.** As WASM it is 1.8–2.2 times faster than the JavaScript of GWT in the shell's engine and gives the same bits, which is about 1.2 times on a whole run of a medium analog circuit, 1.07 on a large one and nothing on linear and digital ones. Device mathematics gains nothing from WASM. Native code in the Tauri core cannot be called per step or per iteration: one crossing costs 0.15–1.3 ms — at the low figure as much as the linear part of a step of a medium circuit, at the high one more than the whole step of every measured circuit but the largest.
3. **What each option costs — answered in structure, not in lines.** The solver is a ready seam; the elements are not, and the GWT script cannot leave the page as built. Every form that runs a whole engine elsewhere needs either the Java engine split from the page or a second engine.
4. **Several simulations at once — answered: Workers with one engine instance each.** They work in the shell page and in a browser today without headers or a nightly compiler, and scale with the physical cores (about 2 times on this machine of 2 cores; 1.7–2.1 measured). Threads over a shared memory are closed in the shell and are not needed for a population of independent runs. Native threads of the Tauri core work too, for the desktop variant only.

**Key constraints discovered:**

- A crossing into WASM costs 4–5 ns and one to the Rust core 0.15–1.3 ms; the first is free per Newton iteration, the second is affordable per run only.
- The released packages are draft compiles; the optimized compile takes 92 s and changes the function names tests and the benchmark kit look up.
- The slice of a run works 15 ms of 20 ms and yields by a zero timer; a background document still updates menu items and status texts on every slice.
- `System.arraycopy` on `double[]` is slow in GWT in both compiles; the dense snapshot restore and the `preFactor` copy pay for it.
- A page of `tauri://localhost` is not cross-origin isolated and has no `SharedArrayBuffer`; a Worker there does instantiate a WASM module from posted bytes.
- Rust has no stable threads on `wasm32-unknown-unknown`; the single-threaded target is stable.
- A compiled `exp` differs from JavaScriptCore's `Math.exp` in 9.8 % of values by one unit in the last place; an imported `Math.exp` keeps the results equal.
- The machine of the measurements has 2 physical cores: parallel floating-point work scales to 2 times here, whatever the language.

**Recommendations for the concept:**

- **First, speed of one run inside the Java engine** — a revision of [C_SIM](./simulator-engine.concept.md) and of the build part of [SP_PLT](./platform-bridge.sp.md) §02_07: a release profile with the optimized compile (it also settles PL_AUDIT_20260930_173830_DEC_01), a yield without the timer delay and no interface updates for a document that is not shown, a flat snapshot of the dense matrix. Each of the last two is a hypothesis with a cheap check: one change and a rerun of the kept benchmark.
- **Second, an engine without the page** — a new concept: the engine (document, simulator, elements, reading of a circuit) reachable from an entry point that touches no drawing, dialog or menu, compiled as a second GWT module and run one instance per Worker, with a controller in the page that hands out circuit variants and collects results. This serves the optimization and the parameter fitting in both variants with all element types and unchanged results, and it is the prerequisite of every other form.
- **Rust enters behind two seams the first two steps leave open, when its gain is needed:** the solver contract of `LinearSystem` (a WASM kernel, about 1.2 times on analog circuits) and the translator of [C_EBL](./behaviour-language.concept.md) (a second target, so that a Rust engine takes its devices from the same definitions). A hand-written Rust engine before that means two copies of every device.
- **Not to be built:** device evaluation in WASM, a native kernel called per step, threads over a shared memory.
- **To decide in the concept, not here:** whether small circuits may leave the bit-identical dense path for a faster factorization (row 4 of the alternatives), and whether the population controller lives in the page or in the Tauri core.

**Artifacts to keep:** the benchmark kit of this spike — the driver of an agent `run` with a CPU profile and its attribution by part, the C kernels with their JavaScript counterparts and the runner for `jsc` and Node, the page script for Worker scaling and thread facts, and the result files — in `.dev_flow/cache/run-speed-spike/`.

**Artifacts to discard:** the CPU profiles, the generated matrix bundle and the built module of the kernels (all regenerable from the kit); the optimized build in the detached worktree, on the developer's word.
