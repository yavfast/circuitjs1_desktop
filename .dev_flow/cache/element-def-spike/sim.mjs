import { compile, tape, jsgen } from './lang.mjs';
import { D } from './defs.mjs';
export function simulate(net, { dt, span, probes, back = 'js' }) {
  const mk = back === 'js' ? jsgen : tape, nodes = new Map([['gnd', 0]]), nid = (n) => { if (!nodes.has(n)) nodes.set(n, nodes.size); return nodes.get(n); };
  const els = net.map(([k, pins, params], idx) => { const def = D[k], c = compile(def, params || {}), m = { 0: 0 }; def.pins.forEach((p, i) => { m[p] = nid(pins[i]); }); (def.nodes || []).forEach((p) => { m[p] = nid('$' + idx + p); }); return { k, c, m, S: Float64Array.from(c.init), In: new Float64Array(c.inputs.length), Out: new Float64Array(Math.max(8, c.analog.out.length, c.accept.s.length, c.start.s.length, c.finish.s.length)), fa: mk(c.analog), fs: mk(c.start.p), fx: mk(c.accept.p), ff: mk(c.finish.p) }; });
  let N = nodes.size; for (const e of els) { e.vb = new Map(); for (const q of e.c.con) if (q.kind === 'V') e.vb.set(q.a + ',' + q.b, N++); }
  let x = new Float64Array(N), t = 0, iters = 0, steps = 0, evalNs = 0n, bad = 0; const ctx = { conv: true }, A = Array.from({ length: N }, () => new Float64Array(N)), B = new Float64Array(N);
  const rd = (e, c) => { const { inputs } = e.c; for (let i = 0; i < inputs.length; i++) { const n = inputs[i]; if (n[0] === 'V') { const [a, b] = n.slice(2).split(','); e.In[i] = x[e.m[a]] - x[e.m[b]]; } else if (n[0] === 'I') e.In[i] = x[e.vb.get(n.slice(2))]; else if (n[0] === 'S') e.In[i] = e.S[+n.slice(2)]; else e.In[i] = n === '$t' ? t : dt; } };
  const rec = probes.map((p) => ({ p, n: nid(p), min: Infinity, max: -Infinity, sum: 0, sq: 0, cnt: 0, s: [] }));
  const total = Math.round(span / dt);
  for (let st = 0; st < total; st++) {
    for (const e of els) if (e.c.start.s.length) { rd(e); e.fs(e.In, e.S, e.Out, ctx); e.c.start.s.forEach((s, i) => { e.S[s] = e.Out[i]; }); }
    let it = 0; for (; it < 500; it++) {
      for (const r of A) r.fill(0); B.fill(0); ctx.conv = true;
      for (const e of els) { rd(e); e.fa(e.In, e.S, e.Out, ctx);
        for (const q of e.c.con) { let rhs = e.Out[q.v] + (q.lim >= 0 ? e.Out[q.lim] : 0); const a = e.m[q.a], b = e.m[q.b];
          const J = (col, gg) => { if (q.kind === 'I') { A[a][col] += gg; A[b][col] -= gg; } else A[e.vb.get(q.a + ',' + q.b)][col] -= gg; };
          for (const [s, o] of q.d) { const sd = e.c.seeds[s], gg = e.Out[o]; if (sd[0] === 'V') { const ca = e.m[sd[1]], cb = e.m[sd[2]]; J(ca, gg); J(cb, -gg); rhs -= gg * (x[ca] - x[cb]); } else { const c0 = e.vb.get(sd[1] + ',' + sd[2]); J(c0, gg); rhs -= gg * x[c0]; } }
          if (q.kind === 'I') { B[a] -= rhs; B[b] += rhs; } else { const r = e.vb.get(q.a + ',' + q.b); A[r][a] += 1; A[r][b] -= 1; A[a][r] += 1; A[b][r] -= 1; B[r] += rhs; } } }
      for (let i = 0; i < N; i++) { A[0][i] = 0; A[i][0] = 0; } A[0][0] = 1; B[0] = 0; for (let i = 1; i < nodes.size; i++) A[i][i] += 1e-12;
      const y = lu(A, B, N); iters++; let ok = ctx.conv && it > 0; for (let i = 0; i < N; i++) if (Math.abs(y[i] - x[i]) > 1e-6 + 1e-4 * Math.abs(y[i])) ok = false; x = y; if (ok) break;
    }
    if (it >= 500) bad++;
    for (const e of els) { if (e.c.accept.s.length || e.c.finish.s.length) { rd(e); if (e.c.accept.s.length) { e.fx(e.In, e.S, e.Out, ctx); const o = Array.from(e.Out); if (e.c.finish.s.length) { e.ff(e.In, e.S, e.Out, ctx); e.c.finish.s.forEach((s, i) => { e.S[s] = e.Out[i]; }); } e.c.accept.s.forEach((s, i) => { e.S[s] = o[i]; }); } else { e.ff(e.In, e.S, e.Out, ctx); e.c.finish.s.forEach((s, i) => { e.S[s] = e.Out[i]; }); } } }
    t += dt; steps++; for (const r of rec) { const v = x[r.n]; r.min = Math.min(r.min, v); r.max = Math.max(r.max, v); r.sum += v; r.sq += v * v; r.cnt++; r.s.push(v); }
  }
  return { iters, steps, bad, probes: Object.fromEntries(rec.map((r) => { const mean = r.sum / r.cnt, h = 0.05 * (r.max - r.min); let up = false, f = 0, l = 0, c = 0; r.s.forEach((v, i) => { if (!up && v > mean + h) { up = true; if (c++ === 0) f = i; l = i; } else if (up && v < mean - h) up = false; }); return [r.p, { min: r.min, max: r.max, mean, rms: Math.sqrt(r.sq / r.cnt), final: r.s.at(-1), frequency: c > 1 ? (c - 1) / ((l - f) * dt) : undefined }]; })) };
}
function lu(A, B, n) { const a = A.map((r) => Float64Array.from(r)), b = Float64Array.from(B); for (let k = 0; k < n; k++) { let p = k; for (let i = k + 1; i < n; i++) if (Math.abs(a[i][k]) > Math.abs(a[p][k])) p = i; if (p !== k) { [a[p], a[k]] = [a[k], a[p]]; [b[p], b[k]] = [b[k], b[p]]; } const d = a[k][k]; if (d === 0) throw new Error('singular'); for (let i = k + 1; i < n; i++) { const f = a[i][k] / d; if (f === 0) continue; for (let j = k; j < n; j++) a[i][j] -= f * a[k][j]; b[i] -= f * b[k]; } } for (let k = n - 1; k >= 0; k--) { let s = b[k]; for (let j = k + 1; j < n; j++) s -= a[k][j] * b[j]; b[k] = s / a[k][k]; } return b; }
