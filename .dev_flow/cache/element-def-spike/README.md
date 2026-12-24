# Element-definition spike kit (2026-12-24)

Throwaway prototype of [docs/element-definition-format.spike.md](../../../docs/element-definition-format.spike.md), kept as the baseline for a concept. Not production code.

- `lang.mjs` — behaviour text → tree → straight-line program with derivatives; interpreter and JavaScript generator; the limiters `pnlim`, `dvlim`, `rglim`. `wasm.mjs` — WASM generator.
- `defs.mjs` — twelve element definitions. `circuits.mjs` — nine netlists, each naming both the definition and the native type.
- `sim.mjs` — small solver (dense LU, trapezoidal, fixed step). `node run.mjs` writes `def_results.json`.
- `node native.mjs <repo root> <output folder>` runs the same netlists in `target/site` through `tests/live/harness.mjs eval` (every net is a label, so no layout is needed); writes `native_results.json`. `node cmp.mjs` compares.
- `node bench.mjs` — speed of one device evaluation. `triode.mjs` — the swapped derivatives of `TriodeElm`.
- Page scripts for `EVAL="$(cat <file>)" node tests/live/harness.mjs eval`: `cat.js` (catalogue of all types), `sym.js` (SVG of every symbol), `expr.js` (VCCS expression diodes against native diodes).
- `catalogue.json` — the exported catalogue: 140 types, 510 parameters.
- `node symtrial.mjs` — trial of the symbol notation of SP_EDF (`axis` layout, pins repeated by a parameter, shapes drawn by state): writes `trial.svg` and compares gate post places with `GateElm`.
- `methods.py <element dir> <out.json>`, `classify.py <element dir> <CircuitElementFactory.java>` — code lines per concern, behaviour features per class.

Run the scripts from this folder; `run.mjs` and `native.mjs` write their results here (delete them afterwards).
