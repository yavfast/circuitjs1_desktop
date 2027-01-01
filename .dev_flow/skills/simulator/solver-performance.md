---
skill: solver-performance
domain: simulator
topics: [solver, performance, lu, sparse, profiling, large-circuit, webgpu, wasm, benchmark]
source: research (docs/sparse-solver.spike.md, docs/run-speed.spike.md)
updated: 2026-12-31
---

# Solver performance (dense and sparse paths, accelerators)

## Context

Measured in the 2026-10-05 spike [docs/sparse-solver.spike.md](../../../docs/sparse-solver.spike.md). Use this skill before you profile the simulator, change `client/solver/` (`LinearSystem.reduce`/`factor`/`solve`, `SparseLu`), `CircuitMath.lu_factor`/`lu_solve` or `stampCircuit`, or propose GPU, WASM or server acceleration. The benchmark kit is in [.dev_flow/cache/sparse-spike/](../../cache/sparse-spike/README.md).

## Delivered (PL_SLV, 2026-10-05)

- **Two paths behind one class.** `client/solver/LinearSystem` holds the MNA system of a document: a slot store behind the stamping primitives (open addressing on the (row, col) int pair), the row reduction (the former `simplifyMatrix`, same decisions and summation order), the reduced system with its snapshot, and the dense or sparse path. Dense = the former `CircuitMath.lu_factor`/`lu_solve` computation, bit for bit (`solver_corpus` fixture). Sparse = `SparseLu` (transversal → minimum degree → left-looking Gilbert–Peierls with threshold pivoting 1e-3, paired row preferred; refactorization with a per-step pivot check; absolute 1e-14 singular test).
- **Mode.** `AUTO` = dense up to `DENSE_MAX_SIZE = 64` reduced unknowns, sparse above; session default in Other Options (preference `solverMode`); per-document override via `simControl {action: "solver", mode}` (not saved). Diagnostics `solver` shows `path`, `size`, `nonZeros`, `factorNonZeros`, counters.
- **Measured on the delivered build** (spike kit, background document, median of 3; `.dev_flow/cache/sparse-spike/out/results_delivered_*.json`): 45² grid analysis 0.21 s (21.7 s before); RC ladder m ≈ 2002 analysis 0.22 s, step 5.7 ms (21 s / 28 ms); diode ladder m ≈ 1002 analysis 0.1 s, step 6.6 ms (5.9 s per step); diode grid m = 197 step 4.3 ms (3.6 s); a 4900-node grid holds 6 MB of solver data (≈ 400 MB of dense tables before).
- **What the analysis of a large circuit now costs** is the node analysis, not the solver: a 2000-section RC ladder spent 1.7 s in `calcWireInfo` (each Ground element scanned every link of the ground node) before PL_SLV P6 indexed it.

## Key facts (measured before PL_SLV, spike)

- **Dense LU cost.** The factor grows as m^3.1–3.2, about 8 ns per flop with the column-strided loop. That is 3 ms at m ≈ 100, 245 ms at m ≈ 500, 2.5 s at m ≈ 1000 and 22 s at m ≈ 2000. The solve is O(m²): 4 ms at m ≈ 1000. Analysis is about 99 % `lu_factor`. Of the rest, `simplifyMatrix` (O(m²) row scans with restarts) takes 156 ms at m ≈ 2000.
- **Nonlinear circuits** factor once per Newton iteration, and each iteration also copies `origMatrix` back into `circuitMatrix` at O(m²). A 1000-node diode ladder takes 5.9 s per step.
- **Linear stepping** after a sparse solve is limited by per-element work (about 3 µs per element per step: `setNodeVoltages`, `doStep`).
- **The example corpus is tiny.** Over all 342 examples, m after simplify has a median of 7, a 90th percentile of 21 and a maximum of 87 (`grid2.txt`). Solver speed matters only for large circuits built by users or agents.
- **A sparse prototype** (Gilbert–Peierls + minimum degree + transversal + refactor, JS) factors m ≈ 2000 in 0.4–5.5 ms against 27 s dense, refactors in 0.1–2 ms and solves in 0.04–0.15 ms, with residuals equal to dense. It wins from m ≈ 30–40 for a full factor and m ≈ 15–25 for a refactor. On plain JS arrays (what GWT emits) it runs 1.5–2× slower than on typed arrays.
- **A row-oriented dense LU that skips zero multipliers** is 100–500× faster than the current loop on circuit matrices. It is a cheap step that needs no sparse data structures.

## Where a run spends its time (run-speed spike, 2026-12-31)

Measured on the draft build in headless Chromium 159, agent `run` on a background document, i5-6300U; full tables in [docs/run-speed.spike.md](../../../docs/run-speed.spike.md).

- **No part of a step dominates.** Restore + factor + solve is 8 % of a 7-element `lrc`, 26 % of a 2-BJT multivibrator, 31 % of a 20-BJT op-amp (m = 25, dense), 14 % of a 300-section diode ladder (sparse), 1 % of `alu74181`. `doStep` is 14–23 % of nonlinear circuits. The distribution of node voltages (`applySolvedRightSide` + `setNodeVoltages` + the elements' `setNodeVoltage`) is 51 % of the digital circuit and 28 % of the ladder.
- **A fifth of the wall time of every run is slice overhead**, not simulation: 10–11 % idle plus 11–12 % outside JavaScript frames, the same in all circuits (`Slices` works 15 ms of 20 ms and yields by a zero timer; the document scope updates menu items and status texts on each slice). That was the state until PL_APC Phase 10 (2026-12-31): the next slice is now a page task (`util/PageTask`), idle is about 1.4 %, and an equal menu markup is not written again.
- **`System.arraycopy` on `double[]` is slow in GWT in both compiles.** The dense snapshot restore is 13–15 % of a small nonlinear circuit and nearly all of it is that helper (`ArrayHelper.copy`, the type-marker test); the copy into `preFactor` at m ≤ 12 is a third of the factor time of a small circuit. Since PL_SLV Phase 7 (2026-12-31) the copies of every iteration and step — the snapshot restore, `preFactor`, `lastNodeVoltages` — are plain loops: 1.36× on the multivibrator, 1.15–1.16× on `lrc` and the op-amp, 1.03–1.04× on the ALU and the ladder, results bit-identical. `System.arraycopy` stays only where it runs once per analysis or when a buffer grows; a new copy inside the step loop is written as a loop.
- **An optimized GWT compile** (`-Dgwt.draftCompile=false -Dgwt.style=PRETTY`, 92 s, script 4.4 MB against 17 MB) gives 1.57× on `lrc`, 1.96× on the multivibrator, 1.43× on the op-amp, 1.08× on the ALU, 1.16× on the ladder; the shares barely move, `arraycopy` and the slice overhead stay. Since task one-run-speed (2026-12-31) all three are in the product — the optimized compile with style `DETAILED`, slices as page tasks, loops for the per-step copies; steps per second in headless Chromium, draft build before the task → now: `lrc` 83 100 → 166 700 (2.0×), multivibrator 14 800 → 34 800 (2.4×), op-amp 2 370 → 4 160 (1.75×), ALU 4 170 → 5 940 (1.4×), ladder 566 → 806 (1.4×).
- **WASM kernels against the JavaScript GWT emits** (C through LLVM, stands for Rust; JavaScriptCore of WebKitGTK 2.54.5 and V8 of Node 26): a call into WASM costs 4–5 ns in JavaScriptCore; the dense restore + factor + solve is about 2× faster at every m from 8 to 100 (1.8–2.2× in JavaScriptCore, 1.7–2.3× in V8); the sparse refactorization + solves 1.8–2.0× in JavaScriptCore, 2.3–4.5× in V8; a batch of diodes gains nothing (per diode 21–26 ns against 13–33 ns in JavaScriptCore, 27–31 against 25–36 in V8). On a whole run that is about 1.2× for the op-amp, 1.07× for the ladder, nothing for linear and digital circuits.
- **Bit identity.** WASM linear algebra gives the same bits as the JavaScript form when the order of operations is kept and the kernel is built with `-ffp-contract=off`. A compiled fdlibm `exp` equals V8's `Math.exp` (200 000 of 200 000 samples) and differs from JavaScriptCore's in 9.8 % by one unit in the last place; an imported `Math.exp` keeps identity. The web and the desktop variant therefore already differ from each other in device mathematics.

## Usage in this project

- **Profiling.**
  - Drive `target/site` headless over CDP.
  - Wrap the GWT-emitted functions on the draft script (`npm run buildgwt:draft`, `target/site-draft/`): it keeps every function under a readable name such as `lu_factor`; the optimized script of `target/site/` keeps long names too, but inlines and removes functions.
  - Run the circuit on a **background document**: `CircuitJS1Agent.call('createDocument')`, then `importCircuit` into it. On the visible tab, the canvas draw dominates every step and hides the solver.
  - `browser_bench.mjs` in the kit does all of this.
- **Choosing an approach.** CPU sparse LU in the engine's own Java is the lever (delivered). The dense path below the threshold keeps small circuits bit-identical, because a different pivot order changes round-off and chaotic circuits show it.
- **Instrumenting the delivered build.** GWT splits its namespace (`clcc`, `clccs`, …): the solver classes are in `clccs`; look a name up in every `clcc*` object. Instance fields are fully qualified properties (`this.com_lushprojects_circuitjs1_client_solver_LinearSystem_rightSide`). A method with no Java caller is pruned from the build (a test-only accessor, or a setter before its UI exists) — read fields instead. `tests/live` `solver_paths` shows the wrappers.

## Pitfalls

0. **Delivered-solver pitfalls (PL_SLV):**
   - **Bit identity needs the old summation order.** A slot sums its stamps in stamp order starting from +0; the reduction subtracts constant columns in ascending column order. Skipping absent positions of constant columns is safe only because a sum that starts at +0 never becomes −0.
   - **`arr[growingCall()] += x`** evaluates `arr` before the call: if the call grows (replaces) the array, the write lands in the old one (`LinearSystem.addEntry`, caught by JUnit).
   - **A refactorization must use the factored pattern** (`SparseLu.refactor(a, patternVersion)`); after a value change the stored pivots may fail the check once (an analog switch reopening) — it falls back to a full factorization, as designed.
   - **Agreement between paths is limited by conditioning**: examples with pivot ratio ρ ≈ 5e-8 (`relayand.txt`) differ by 1.4e-9 with backward errors of 5e-17 on both paths; compare within max(1e-9, 1e-15/ρ).
   - **Mode changes re-stamp only** (no analysis); a document in an agent run keeps its path until the run ends.

1. **The diagonal is not paired after simplify.** `simplifyMatrix` assigns `mapRow` and `mapCol` independently, so the matrix "diagonal" can be shifted. A sparse LU needs a maximum transversal with lookahead first. Without it, fill doubles and the residual reaches 1e-4.
2. **Voltage-source rows have zero diagonals**, so static pivoting is not possible. Use threshold partial pivoting (tol about 1e-3, diagonal preferred).
3. **The non-zero pattern changes between Newton iterations.** `AnalogSwitchElm.doStep` stamps a resistor only in some states, and VCCS/CCCS skip derivative stamps when |dv| < 1e-6. Build the pattern from stamp calls, not from values. Keep the union, and redo the symbolic step when a stamp falls outside it.
4. **A refactor with the old pivot order can blow up** (residual 1e11 after large value changes). Check pivot growth and fall back to a full factor.
5. **Keep the singularity semantics.** The absolute 1e-14 pivot test, gmin, the 1e-12 stabilizers and the 1e8 Ω repair resistors all make small pivots legitimate. Both paths report a `SingularityReport` (column, row, pivot, the unknown through `mapCol`) and dump the assembled values (delivered by PL_SLV).
6. **Memory.** Before PL_SLV `stampCircuit` allocated two dense m × m arrays: 400 MB at m = 5000, 1.6 GB at m = 10 000. A sparse factor alone did not fix that: the store and the reduction became sparse as well (delivered); dense tables now exist only on the dense path (m ≤ 64 in Auto, or forced).
7. **Accelerators are dead ends for the per-step solve:**
   - **WebGPU.** Not checked in the system WebKitGTK the desktop shell runs in since 2026-12-30 (the runtime of the spike, NW.js 0.64.1 = Chromium 101, had none). The limits that do not depend on the engine stay: WGSL has no f64, and an async `mapAsync` readback takes 5–15 ms.
   - **Server RPC.** A localhost round trip is 130–334 µs per call, and every Newton iteration would need one.
   - **Workers.** They help only across independent runs.
   - **WASM-KLU** (LGPL-2.1+, about 1.5–3× over JS sparse, an estimate) is the only conditional option.
8. **The engine cannot run outside the page without a split.** 150 of 413 `client/` files import `com.google.gwt.*` (counted 2026-12-31) (canvas, GWT JSON, widgets, `Window`). `CircuitSimulator` has 1 such import and `CircuitMath` has 0.

9. **Reading a profile of the built page.** Group samples by the leaf-most frame of the stack that belongs to a part of the step, not by self time per function: in the draft build 20–25 % of the samples sit in GWT helpers (`arraycopy`, cast checks) and would stay unattributed. With style `PRETTY` the optimized build keeps short names (`lu_factor`, `$restoreSnapshot`); the `doStep` of the classes differ by a number only (`doStep_37`).
10. **The counters of diagnostics `solver` restart on a run with `reset: true`.** Factorizations per step = the counter of one run / the steps of that run; a difference across runs comes out 0 and looks like an answer.
11. **The driver of the older kit is stale**: `.dev_flow/cache/sparse-spike/browser_bench.mjs` wraps function names from before PL_SLV. Drive the delivered build with `.dev_flow/cache/run-speed-spike/m1/run_bench.mjs`.
12. **A native kernel or a WASM call per stamp does not pay**: a crossing to the Tauri core costs 0.15–1.3 ms (see `gwt/desktop-shell`), and a `doStep` of a transistor makes about 20 stamps. WASM pays per Newton iteration only; a module reads only its own memory, so stamps must be written through a typed view of it.

## References

- [docs/sparse-solver.spike.md](../../../docs/sparse-solver.spike.md) — numbers, alternatives, sources.
- [docs/run-speed.spike.md](../../../docs/run-speed.spike.md) — the shares of a run, the optimized compile, WASM kernels, Workers; kit in `.dev_flow/cache/run-speed-spike/`.
- Sibling skills: `mna-stamping.md` (Pitfall 7, the cubic stamp), `newton-raphson-loop.md`.
- Libraries: KLU (SuiteSparse, LGPL-2.1+), [JKLU](https://github.com/rwl/JKLU) and [CSparseJ](https://github.com/rwl/CSparseJ) (Java, LGPL-2.1+, 2012). The project licence is GPL v2-or-later.
