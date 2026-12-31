// M3 benchmark: WASM kernels against JS (plain arrays as GWT emits, typed arrays), runs in jsc and node.
// Classic script; expects globalThis.DATA (bundle.js). Prints one JSON line at the end.
(function () {
  'use strict';
  const D = globalThis.DATA;
  const now = (typeof performance !== 'undefined' && performance.now) ? () => performance.now() : () => preciseTime() * 1000;
  const out = (s) => (typeof console !== 'undefined' ? console.log(s) : print(s));
  const engine = (typeof process !== 'undefined' && process.versions && process.versions.v8) ? 'node-v8' : 'jsc';
  const fresh = (f) => new Function('return (' + f.toString() + ')')(); // an own copy: no shared type feedback
  const QUICK = globalThis.QUICK ? 0.3 : 1;

  // fn(iters) runs `iters` operations; returns ns per operation (best of 5 after a warm-up)
  function bench(fn, approxNs) {
    let iters = Math.max(1, Math.round(2e6 / (approxNs || 1000)));
    let t0 = now(); let n = 0;
    while (now() - t0 < 300 * QUICK) { fn(iters); n += iters; }
    const per = (now() - t0) * 1e6 / n;
    iters = Math.max(1, Math.round(60e6 * QUICK / per));
    let best = Infinity;
    for (let r = 0; r < 5; r++) { const t = now(); fn(iters); const d = (now() - t) * 1e6 / iters; if (d < best) best = d; }
    return +best.toPrecision(4);
  }

  // ---------------------------------------------------------------- wasm
  const mod = new WebAssembly.Module(new Uint8Array(D.wasm));
  const inst = new WebAssembly.Instance(mod, { env: { js_exp: Math.exp, js_log: Math.log } });
  const X = inst.exports;
  const mem = X.memory;
  let brk = (X.__heap_base.value + 15) & ~15;
  const F64 = new Float64Array(mem.buffer), I32 = new Int32Array(mem.buffer);
  const alloc = (bytes) => { const p = brk; brk = (brk + bytes + 15) & ~15; if (brk > mem.buffer.byteLength) throw new Error('wasm heap'); return p; };
  const putF = (arr) => { const p = alloc(arr.length * 8); F64.set(arr, p >> 3); return p; };
  const putI = (arr) => { const p = alloc(arr.length * 4 + 4); I32.set(arr, p >> 2); return p; };
  const same = (a, b, n) => { let d = 0; for (let i = 0; i < n; i++) if (!(a[i] === b[i] || (a[i] !== a[i] && b[i] !== b[i]))) d++; return d; };
  const maxRel = (a, b, n) => { let m = 0; for (let i = 0; i < n; i++) { const e = Math.abs(a[i] - b[i]) / (Math.abs(a[i]) + 1e-300); if (e > m) m = e; } return m; };
  const R = { engine, crossing: {}, handover: [], dense: [], sparse: [], diode: [], exp: {} };

  // ---------------------------------------------------------------- a. crossing
  {
    const nop = X.nop, add2 = X.add2;
    const jsNop = fresh(function () { }), jsAdd = fresh(function (a, b) { return a + b; });
    R.crossing.loopOnly = bench((n) => { let s = 0; for (let i = 0; i < n; i++) s += i; return s; }, 2);
    R.crossing.wasmNop = bench((n) => { for (let i = 0; i < n; i++) nop(); }, 5);
    R.crossing.wasmAdd2 = bench((n) => { let s = 0; for (let i = 0; i < n; i++) s = add2(s, i); return s; }, 5);
    R.crossing.jsNop = bench((n) => { for (let i = 0; i < n; i++) jsNop(); }, 2);
    R.crossing.jsAdd2 = bench((n) => { let s = 0; for (let i = 0; i < n; i++) s = jsAdd(s, i); return s; }, 2);
    // wasm -> JS import call: own_exp vs imported exp, one call each from JS
    const ownExp = X.own_exp;
    R.crossing.wasmOwnExpCall = bench((n) => { let s = 0; for (let i = 0; i < n; i++) s += ownExp(i * 1e-9); return s; }, 10);
    R.crossing.jsMathExp = bench((n) => { let s = 0; for (let i = 0; i < n; i++) s += Math.exp(i * 1e-9); return s; }, 10);
    for (const m of [8, 64, 512]) {
      const p = alloc(m * 8), off = p >> 3;
      const plain = []; for (let i = 0; i < m; i++) plain.push(i * 0.5 + 0.25);
      const typed = Float64Array.from(plain);
      const sum = X.sum;
      const row = { m };
      row.setFromTyped = bench((n) => { for (let i = 0; i < n; i++) F64.set(typed, off); }, m);
      row.setFromPlain = bench((n) => { for (let i = 0; i < n; i++) F64.set(plain, off); }, m * 3);
      row.loopFromPlain = bench((n) => { for (let i = 0; i < n; i++) for (let k = 0; k < m; k++) F64[off + k] = plain[k]; }, m);
      row.writeThroughView = bench((n) => { for (let i = 0; i < n; i++) for (let k = 0; k < m; k++) F64[off + k] = k * 0.5 + i; }, m);
      row.writePlainArray = bench((n) => { for (let i = 0; i < n; i++) for (let k = 0; k < m; k++) plain[k] = k * 0.5 + i; }, m);
      row.copyPlusCallSum = bench((n) => { let s = 0; for (let i = 0; i < n; i++) { F64.set(typed, off); s += sum(p, m); } return s; }, m * 2);
      row.callSumOnly = bench((n) => { let s = 0; for (let i = 0; i < n; i++) s += sum(p, m); return s; }, m);
      R.handover.push(row);
    }
  }

  // ---------------------------------------------------------------- b. dense LU
  const luFactorSrc = function (a, n, ipvt) {
    if (n < 0) return false; if (n === 0) return true;
    if (n === 1) { ipvt[0] = 0; return a[0][0] !== 0; }
    for (let j = 0; j < n; j++) {
      for (let i = 0; i < n; i++) {
        let sum = a[i][j]; const k_max = i < j ? i : j;
        if (k_max > 0) { const row_i = a[i]; for (let k = 0; k < k_max; k++) sum -= row_i[k] * a[k][j]; a[i][j] = sum; }
      }
      let largest = 0, largestRow = j;
      for (let i = j; i < n; i++) { let abs = a[i][j]; if (abs < 0) abs = -abs; if (abs > largest) { largest = abs; largestRow = i; } }
      if (largest < 1e-14) return false;
      if (largestRow !== j) { const t = a[j]; a[j] = a[largestRow]; a[largestRow] = t; }
      ipvt[j] = largestRow;
      if (j < n - 1) { const pivot = a[j][j]; if (Math.abs(pivot) < 1e-14) return false; const pinv = 1 / pivot; for (let i = j + 1; i < n; i++) a[i][j] *= pinv; }
    }
    return true;
  };
  const luSolveSrc = function (a, n, ipvt, b) {
    if (n <= 0) return;
    for (let i = 0; i < n; i++) { const row = ipvt[i]; if (row !== i) { const s = b[row]; b[row] = b[i]; b[i] = s; } let sum = b[i]; for (let j = 0; j < i; j++) sum -= a[i][j] * b[j]; b[i] = sum; }
    for (let i = n - 1; i >= 0; i--) { let sum = b[i]; for (let j = i + 1; j < n; j++) sum -= a[i][j] * b[j]; b[i] = sum / a[i][i]; }
  };
  // flat typed storage with a row-offset table (the layout the WASM kernel uses)
  const luFactorFlat = function (a, rp, n, ipvt) {
    if (n === 1) { ipvt[0] = 0; return a[rp[0]] !== 0; }
    for (let j = 0; j < n; j++) {
      for (let i = 0; i < n; i++) {
        const ri = rp[i]; let sum = a[ri + j]; const k_max = i < j ? i : j;
        if (k_max > 0) { for (let k = 0; k < k_max; k++) sum -= a[ri + k] * a[rp[k] + j]; a[ri + j] = sum; }
      }
      let largest = 0, largestRow = j;
      for (let i = j; i < n; i++) { let abs = a[rp[i] + j]; if (abs < 0) abs = -abs; if (abs > largest) { largest = abs; largestRow = i; } }
      if (largest < 1e-14) return false;
      if (largestRow !== j) { const t = rp[j]; rp[j] = rp[largestRow]; rp[largestRow] = t; }
      ipvt[j] = largestRow;
      if (j < n - 1) { const pivot = a[rp[j] + j]; if (Math.abs(pivot) < 1e-14) return false; const pinv = 1 / pivot; for (let i = j + 1; i < n; i++) a[rp[i] + j] *= pinv; }
    }
    return true;
  };
  const luSolveFlat = function (a, rp, n, ipvt, b) {
    for (let i = 0; i < n; i++) { const row = ipvt[i]; if (row !== i) { const s = b[row]; b[row] = b[i]; b[i] = s; } const ri = rp[i]; let sum = b[i]; for (let j = 0; j < i; j++) sum -= a[ri + j] * b[j]; b[i] = sum; }
    for (let i = n - 1; i >= 0; i--) { const ri = rp[i]; let sum = b[i]; for (let j = i + 1; j < n; j++) sum -= a[ri + j] * b[j]; b[i] = sum / a[ri + i]; }
  };
  for (const c of D.dense) {
    const n = c.n, approx = n * n * n * 2 + 200;
    const row = { name: c.name, m: n, nnz: c.nnz };
    // plain arrays of arrays (GWT double[][]); restore row by row with an element loop
    const plain = (() => {
      const f = fresh(luFactorSrc), s = fresh(luSolveSrc);
      const a = [], a0 = [], b = new Array(n).fill(0), b0 = c.b.slice(), ip = new Array(n).fill(0);
      for (let i = 0; i < n; i++) { a0.push(c.a.slice(i * n, i * n + n)); a.push(new Array(n).fill(0)); }
      const op = () => { for (let i = 0; i < n; i++) { const d = a[i], s0 = a0[i]; for (let j = 0; j < n; j++) d[j] = s0[j]; } for (let i = 0; i < n; i++) b[i] = b0[i]; const ok = f(a, n, ip); if (ok) s(a, n, ip, b); return ok; };
      return { op, b };
    })();
    const typedRows = (() => {
      const f = fresh(luFactorSrc), s = fresh(luSolveSrc);
      const a = [], a0 = [], b = new Float64Array(n), b0 = Float64Array.from(c.b), ip = new Int32Array(n);
      for (let i = 0; i < n; i++) { a0.push(Float64Array.from(c.a.slice(i * n, i * n + n))); a.push(new Float64Array(n)); }
      const op = () => { for (let i = 0; i < n; i++) a[i].set(a0[i]); b.set(b0); const ok = f(a, n, ip); if (ok) s(a, n, ip, b); return ok; };
      return { op, b };
    })();
    const typedFlat = (() => {
      const f = fresh(luFactorFlat), s = fresh(luSolveFlat);
      const a = new Float64Array(n * n), a0 = Float64Array.from(c.a), b = new Float64Array(n), b0 = Float64Array.from(c.b), ip = new Int32Array(n), rp = new Int32Array(n);
      for (let i = 0; i < n; i++) rp[i] = i * n;
      const op = () => { for (let i = 0; i < n; i++) a.set(a0.subarray(i * n, i * n + n), rp[i]); b.set(b0); const ok = f(a, rp, n, ip); if (ok) s(a, rp, n, ip, b); return ok; };
      return { op, b };
    })();
    const wasm = (() => {
      const pa = alloc(n * n * 8), pa0 = putF(c.a), pb = alloc(n * 8), pb0 = putF(c.b), pip = alloc(n * 4), prow = alloc(n * 4);
      for (let i = 0; i < n; i++) I32[(prow >> 2) + i] = pa + i * n * 8;
      const dop = X.dense_op;
      const op = () => dop(n, prow, pa0, pb, pb0, pip);
      return { op, b: F64.subarray(pb >> 3, (pb >> 3) + n) };
    })();
    // twice: the second run starts from the permuted rows the first left, as the engine does
    for (const k of [plain, typedRows, typedFlat, wasm]) { k.ok = k.op(); k.ok = k.op() && k.ok; }
    row.ok = [plain.ok, typedRows.ok, typedFlat.ok, !!wasm.ok];
    row.diffTypedRows = same(plain.b, typedRows.b, n); row.diffTypedFlat = same(plain.b, typedFlat.b, n); row.diffWasm = same(plain.b, wasm.b, n);
    row.plain = bench((it) => { for (let i = 0; i < it; i++) plain.op(); }, approx);
    row.typedRows = bench((it) => { for (let i = 0; i < it; i++) typedRows.op(); }, approx);
    row.typedFlat = bench((it) => { for (let i = 0; i < it; i++) typedFlat.op(); }, approx);
    row.wasm = bench((it) => { for (let i = 0; i < it; i++) wasm.op(); }, approx);
    R.dense.push(row);
  }

  // ---------------------------------------------------------------- c. sparse refactor + solve
  const refactorSrc = function (n, ap, ai, ax, stepCol, prow, lp, li, lx, up, ui, ux, x) {
    for (let k = 0; k < n; k++) {
      const col = stepCol[k];
      for (let p = ap[col]; p < ap[col + 1]; p++) x[ai[p]] = ax[p];
      const ue = up[k + 1] - 1;
      for (let p = up[k]; p < ue; p++) {
        const jj = ui[p], xj = x[prow[jj]]; ux[p] = xj;
        if (xj === 0) continue;
        for (let pp = lp[jj] + 1; pp < lp[jj + 1]; pp++) x[li[pp]] -= lx[pp] * xj;
      }
      const r = prow[k], pivot = x[r], pabs = Math.abs(pivot); let candMax = pabs;
      for (let pp = lp[k] + 1; pp < lp[k + 1]; pp++) { const t = Math.abs(x[li[pp]]); if (t > candMax) candMax = t; }
      const ok = pabs >= 1e-14 && pabs >= 1e-3 * candMax;
      for (let p = up[k]; p < ue; p++) x[prow[ui[p]]] = 0;
      x[r] = 0;
      if (!ok) { for (let pp = lp[k] + 1; pp < lp[k + 1]; pp++) x[li[pp]] = 0; return false; }
      ux[ue] = pivot;
      for (let pp = lp[k] + 1; pp < lp[k + 1]; pp++) { const i = li[pp]; lx[pp] = x[i] / pivot; x[i] = 0; }
    }
    return true;
  };
  const solveSrc = function (n, stepCol, prow, lp, li, lx, up, ui, ux, z, b) {
    for (let k = 0; k < n; k++) { const zk = b[prow[k]]; z[k] = zk; if (zk !== 0) for (let p = lp[k] + 1; p < lp[k + 1]; p++) b[li[p]] -= lx[p] * zk; }
    for (let k = n - 1; k >= 0; k--) { const ue = up[k + 1] - 1; const zk = z[k] / ux[ue]; z[k] = zk; if (zk !== 0) for (let p = up[k]; p < ue; p++) z[ui[p]] -= ux[p] * zk; }
    for (let k = 0; k < n; k++) b[stepCol[k]] = z[k];
  };
  for (const c of D.sparse) {
    const n = c.n, approx = (c.lnz + c.unz) * 12 + 500;
    const row = { name: c.name, m: n, nnz: c.nnz, lnz: c.lnz, unz: c.unz };
    const mk = (I, F, copy) => {
      const rf = fresh(refactorSrc), sv = fresh(solveSrc);
      const ap = I(c.ap), ai = I(c.ai), ax = F(c.ax), ax0 = F(c.ax), stepCol = I(c.stepCol), prow = I(c.prow), lp = I(c.lp), li = I(c.li), lx = F(c.lx), up = I(c.up), ui = I(c.ui), ux = F(c.ux);
      const x = F(new Array(n).fill(0)), z = F(new Array(n).fill(0)), b = F(c.b), b0 = F(c.b);
      const op = () => { copy(ax0, ax); copy(b0, b); const ok = rf(n, ap, ai, ax, stepCol, prow, lp, li, lx, up, ui, ux, x); if (ok) sv(n, stepCol, prow, lp, li, lx, up, ui, ux, z, b); return ok; };
      const solveOnly = () => { copy(b0, b); sv(n, stepCol, prow, lp, li, lx, up, ui, ux, z, b); };
      return { op, solveOnly, b };
    };
    const plain = mk((a) => a.slice(), (a) => a.slice(), fresh(function (s, d) { for (let i = 0, e = s.length; i < e; i++) d[i] = s[i]; }));
    const typed = mk((a) => Int32Array.from(a), (a) => Float64Array.from(a), (s, d) => d.set(s));
    const wasm = (() => {
      const P = { ap: putI(c.ap), ai: putI(c.ai), ax: putF(c.ax), ax0: putF(c.ax), stepCol: putI(c.stepCol), prow: putI(c.prow), lp: putI(c.lp), li: putI(c.li), lx: putF(c.lx), up: putI(c.up), ui: putI(c.ui), ux: putF(c.ux), x: putF(new Array(n).fill(0)), z: putF(new Array(n).fill(0)), b: putF(c.b), b0: putF(c.b) };
      const sp = alloc(18 * 4); const w = sp >> 2;
      [n, c.nnz, P.ap, P.ai, P.ax, P.ax0, P.stepCol, P.prow, P.lp, P.li, P.lx, P.up, P.ui, P.ux, P.x, P.z, P.b, P.b0].forEach((v, i) => { I32[w + i] = v; });
      const sop = X.sparse_op, sso = X.sparse_solve_only;
      return { op: () => sop(sp), solveOnly: () => sso(sp), b: F64.subarray(P.b >> 3, (P.b >> 3) + n) };
    })();
    for (const k of [plain, typed, wasm]) { k.ok = k.op(); k.ok = k.op() && k.ok; }
    row.ok = [plain.ok, typed.ok, !!wasm.ok];
    row.diffTyped = same(plain.b, typed.b, n); row.diffWasm = same(plain.b, wasm.b, n);
    row.plain = bench((it) => { for (let i = 0; i < it; i++) plain.op(); }, approx * 2);
    row.typed = bench((it) => { for (let i = 0; i < it; i++) typed.op(); }, approx);
    row.wasm = bench((it) => { for (let i = 0; i < it; i++) wasm.op(); }, approx);
    row.solvePlain = bench((it) => { for (let i = 0; i < it; i++) plain.solveOnly(); }, approx);
    row.solveTyped = bench((it) => { for (let i = 0; i < it; i++) typed.solveOnly(); }, approx / 2);
    row.solveWasm = bench((it) => { for (let i = 0; i < it; i++) wasm.solveOnly(); }, approx / 2);
    R.sparse.push(row);
  }

  // ---------------------------------------------------------------- d. batch of diodes
  const diodesSrc = function (n, v, last, geq, nc, vscale, vdcoef, leakage, vcrit) {
    let conv = true; const gmin = leakage * 0.01, maxd = 2 * vscale;
    for (let i = 0; i < n; i++) {
      let vnew = v[i]; const vold = last[i];
      if (Math.abs(vnew - vold) > .01) conv = false;
      if (vnew > vcrit && Math.abs(vnew - vold) > maxd) {
        if (vold > 0) { const arg = 1 + (vnew - vold) / vscale; if (arg > 0) vnew = vold + vscale * Math.log(arg); else vnew = vcrit; }
        else vnew = vscale * Math.log(vnew / vscale);
        conv = false;
      }
      last[i] = vnew;
      let a = vnew * vdcoef; if (a < -700) a = -700; if (a > 700) a = 700;
      const ev = Math.exp(a);
      const g = vdcoef * leakage * ev + gmin;
      geq[i] = g; nc[i] = (ev - 1) * leakage - g * vnew;
    }
    return conv;
  };
  // the project's shape: one object per diode, fields, a method call per device (what GWT runs today)
  const mkDiodeObjs = fresh(function (n, vscale, vdcoef, leakage, vcrit) {
    function Dd() { this.last = 0; this.geq = 0; this.nc = 0; this.vscale = vscale; this.vdcoef = vdcoef; this.leakage = leakage; this.vcrit = vcrit; }
    Dd.prototype.doStep = function (vnew, st) {
      const vold = this.last, vscale = this.vscale;
      if (Math.abs(vnew - vold) > .01) st.conv = false;
      if (vnew > this.vcrit && Math.abs(vnew - vold) > 2 * vscale) {
        if (vold > 0) { const arg = 1 + (vnew - vold) / vscale; if (arg > 0) vnew = vold + vscale * Math.log(arg); else vnew = this.vcrit; }
        else vnew = vscale * Math.log(vnew / vscale);
        st.conv = false;
      }
      this.last = vnew;
      let a = vnew * this.vdcoef; if (a < -700) a = -700; if (a > 700) a = 700;
      const ev = Math.exp(a);
      const g = this.vdcoef * this.leakage * ev + this.leakage * 0.01;
      this.geq = g; this.nc = (ev - 1) * this.leakage - g * vnew;
    };
    const arr = []; for (let i = 0; i < n; i++) arr.push(new Dd());
    return arr;
  });
  {
    const vt = 0.025865, vscale = 2 * vt, vdcoef = 1 / vscale, leakage = 1.7143528192808883e-7;
    const vcrit = vscale * Math.log(vscale / (Math.sqrt(2) * leakage));
    // exp accuracy: own (fdlibm) against Math.exp over the argument range a diode uses
    { let diff = 0, maxUlp = 0, N = 200000; const f = new Float64Array(2), u = new BigInt64Array(f.buffer);
      for (let i = 0; i < N; i++) { const a = -40 + 60 * (i / N) + 1e-7 * i; f[0] = Math.exp(a); f[1] = X.own_exp(a); if (f[0] !== f[1]) { diff++; let d = u[0] - u[1]; if (d < 0n) d = -d; if (Number(d) > maxUlp) maxUlp = Number(d); } }
      R.exp = { samples: N, differ: diff, maxUlp }; }
    for (const N of [30, 1000]) {
      const vs = []; for (let i = 0; i < N; i++) vs.push(-1 + 1.72 * ((i * 7919) % N) / N); // -1 .. 0.72 V
      const row = { N };
      const mk = (F) => { const f = fresh(diodesSrc); const v = F(vs), last = F(new Array(N).fill(0)), geq = F(new Array(N).fill(0)), nc = F(new Array(N).fill(0)); return { v, last, geq, nc, op: () => f(N, v, last, geq, nc, vscale, vdcoef, leakage, vcrit) }; };
      const plain = mk((a) => a.slice()), typed = mk((a) => Float64Array.from(a));
      const mkW = (fn) => { const pv = putF(vs), pl = putF(new Array(N).fill(0)), pg = alloc(N * 8), pn = alloc(N * 8); const v = (p) => F64.subarray(p >> 3, (p >> 3) + N); return { last: v(pl), geq: v(pg), nc: v(pn), op: () => fn(N, pv, pl, pg, pn, vscale, vdcoef, leakage, vcrit) }; };
      const wOwn = mkW(X.diodes_own), wImp = mkW(X.diodes_imp);
      const objs = mkDiodeObjs(N, vscale, vdcoef, leakage, vcrit); const st = { conv: true };
      const objOp = () => { st.conv = true; for (let i = 0; i < N; i++) objs[i].doStep(vs[i], st); return st.conv; };
      // first call from last = 0: the limiting path runs; three calls reach the settled state
      const c1 = [plain.op(), typed.op(), wOwn.op(), wImp.op(), objOp()];
      row.firstConv = c1.map((x) => !!x);
      row.limDiffImp = same(plain.last, wImp.last, N) + same(plain.geq, wImp.geq, N) + same(plain.nc, wImp.nc, N);
      row.limDiffOwn = same(plain.last, wOwn.last, N) + same(plain.geq, wOwn.geq, N) + same(plain.nc, wOwn.nc, N);
      for (let r = 0; r < 3; r++) { plain.op(); typed.op(); wOwn.op(); wImp.op(); objOp(); }
      row.diffTyped = same(plain.geq, typed.geq, N) + same(plain.nc, typed.nc, N);
      row.diffImp = same(plain.geq, wImp.geq, N) + same(plain.nc, wImp.nc, N);
      row.diffOwn = same(plain.geq, wOwn.geq, N) + same(plain.nc, wOwn.nc, N);
      row.relOwn = maxRel(plain.nc, wOwn.nc, N);
      let dObj = 0; for (let i = 0; i < N; i++) if (objs[i].geq !== plain.geq[i] || objs[i].nc !== plain.nc[i]) dObj++;
      row.diffObj = dObj;
      const per = (ns) => +(ns / N).toPrecision(4);
      row.objects = per(bench((it) => { for (let i = 0; i < it; i++) objOp(); }, N * 20));
      row.plain = per(bench((it) => { for (let i = 0; i < it; i++) plain.op(); }, N * 20));
      row.typed = per(bench((it) => { for (let i = 0; i < it; i++) typed.op(); }, N * 20));
      row.wasmOwnExp = per(bench((it) => { for (let i = 0; i < it; i++) wOwn.op(); }, N * 20));
      row.wasmImportedExp = per(bench((it) => { for (let i = 0; i < it; i++) wImp.op(); }, N * 20));
      R.diode.push(row);
    }
  }
  out(JSON.stringify(R));
})();
