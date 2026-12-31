// Builds bundle.js (data + wasm bytes) for bench.js. Usage: node prep.mjs <kitDir> <matricesDir> <kern.wasm> <out bundle.js>
import fs from 'node:fs';
import path from 'node:path';
const [kit, matDir, wasmPath, out] = process.argv.slice(2);
const S = await import(path.join(kit, 'sparse.mjs'));
const G = await import(path.join(kit, 'matgen.mjs'));

const rhs = (n) => { const r = G.rng(77 + n); const b = []; for (let i = 0; i < n; i++) b.push(r() * 10 - 5); return b; };
const denseOf = (t, name) => {
  const { n, I, J, V } = t; const a = new Array(n * n).fill(0);
  for (let k = 0; k < V.length; k++) a[I[k] * n + J[k]] += V[k];
  let nz = 0; for (const v of a) if (v !== 0) nz++;
  return { name, n, nnz: nz, a, b: t.b && Array.from(t.b).some((v) => v !== 0) ? Array.from(t.b) : rhs(n) };
};
const cap = (f) => JSON.parse(fs.readFileSync(path.join(matDir, f + '.json'), 'utf8'));

// dense cases: generated MNA nets at the wanted sizes, captured circuit matrices at m ~ 100
const dense = [];
for (const want of [8, 20, 50, 64, 100]) {
  let best = null;
  for (let k = want; k > Math.max(2, want - 30); k--) { const t = G.randNet(k, 3); if (t.n === want) { best = t; break; } if (!best || Math.abs(t.n - want) < Math.abs(best.n - want)) best = t; }
  dense.push(denseOf(best, `randNet m=${best.n}`));
}
for (const f of ['dladder_100', 'grid_10', 'dgrid_10']) dense.push(denseOf(cap(f), `captured ${f}`));

// sparse cases: captured matrices -> transversal -> min degree -> full factor (JS, kit) = the fixed pattern
const sparse = [];
for (const f of ['dladder_200', 'dgrid_14', 'dladder_1000', 'cladder_2000', 'grid_45']) {
  const c = cap(f);
  let A = S.tripletsToCSC(c.n, c.I, c.J, c.V);
  const rowOf = S.maxTransversal(A);
  A = S.permuteRows(A, rowOf);
  const q = S.minDegreeOrder(A);
  const F = S.luFactor(A, q, 1e-3);
  if (!F.ok) { console.error('factor failed', f); continue; }
  const L = (x, n) => Array.from(x.subarray ? x.subarray(0, n) : x.slice(0, n));
  sparse.push({ name: `captured ${f}`, n: A.n, nnz: A.Ap[A.n], lnz: F.lnz, unz: F.unz,
    ap: L(A.Ap, A.n + 1), ai: L(A.Ai, A.Ap[A.n]), ax: L(A.Ax, A.Ap[A.n]),
    stepCol: L(q, A.n), prow: L(F.prow, A.n), lp: L(F.Lp, A.n + 1), li: L(F.Li, F.lnz), lx: L(F.Lx, F.lnz),
    up: L(F.Up, A.n + 1), ui: L(F.Ui, F.unz), ux: L(F.Ux, F.unz), b: rhs(A.n) });
}
const wasm = Array.from(fs.readFileSync(wasmPath));
fs.writeFileSync(out, 'globalThis.DATA = ' + JSON.stringify({ dense, sparse, wasm }) + ';\n');
console.log('dense', dense.map((d) => `${d.name}:${d.n}/${d.nnz}`).join(' '));
console.log('sparse', sparse.map((d) => `${d.name}:${d.n} nnz ${d.nnz} L ${d.lnz} U ${d.unz}`).join(' '));
