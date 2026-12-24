// Throwaway prototype: behaviour text -> AST -> straight-line IR with derivatives -> back ends.
const TOK = /\s*(?:(\d+\.?\d*(?:[eE][-+]?\d+)?|\.\d+(?:[eE][-+]?\d+)?)|([A-Za-z_$][\w$]*)|(<\+|<=|>=|==|!=|&&|\|\||[-+*\/^<>!?:(){},;=]))/y;
export function parse(src) {
  const t = []; TOK.lastIndex = 0; src = src.replace(/#.*$/gm, '');
  while (TOK.lastIndex < src.trimEnd().length) { const at = TOK.lastIndex, m = TOK.exec(src); if (!m) throw new Error('syntax at ' + at + ': ' + src.slice(at, at + 20)); t.push(m[1] !== undefined ? { n: +m[1] } : m[2] ? { id: m[2] } : { p: m[3] }); }
  let i = 0; const pk = (p) => t[i] && t[i].p === p, eat = (p) => { if (!pk(p)) throw new Error('expected ' + p + ' at token ' + i + ' ' + JSON.stringify(t[i])); i++; }, id = () => { const x = t[i++]; if (!x || !x.id) throw new Error('name expected'); return x.id; };
  const BIN = [['||'], ['&&'], ['==', '!='], ['<', '>', '<=', '>='], ['+', '-'], ['*', '/']];
  const expr = () => { const c = bin(0); if (pk('?')) { i++; const a = expr(); eat(':'); const b = expr(); return ['sel', c, a, b]; } return c; };
  const bin = (l) => { if (l === BIN.length) return un(); let a = bin(l + 1); while (t[i] && BIN[l].includes(t[i].p)) { const op = t[i++].p; a = [op, a, bin(l + 1)]; } return a; };
  const un = () => { if (pk('-')) { i++; return ['neg', un()]; } if (pk('!')) { i++; return ['!', un()]; } const a = at(); if (pk('^')) { i++; return ['call', 'pow', [a, un()]]; } return a; };
  const args = () => { eat('('); const a = []; while (!pk(')')) { a.push(expr()); if (pk(',')) i++; } i++; return a; };
  const at = () => { const x = t[i]; if (x.n !== undefined) { i++; return ['num', x.n]; } if (pk('(')) { i++; const e = expr(); eat(')'); return e; }
    const name = id(); if (name === 'V' || name === 'I') { eat('('); const a = id(); let b = '0'; if (pk(',')) { i++; b = id(); } eat(')'); return [name, a, b]; } return pk('(') ? ['call', name, args()] : ['var', name]; };
  const stmt = () => { if (pk('{')) { i++; const b = []; while (!pk('}')) b.push(stmt()); i++; return ['block', b]; }
    if (t[i].id === 'if') { i++; eat('('); const c = expr(); eat(')'); const a = stmt(); let b = null; if (t[i] && t[i].id === 'else') { i++; b = stmt(); } return ['if', c, a, b]; }
    const l = at(); if (pk('<+')) { i++; const e = expr(); eat(';'); return ['contrib', l, e]; } eat('='); const e = expr(); eat(';'); return ['set', l[1], e]; };
  const out = []; while (i < t.length) out.push(stmt()); return out;
}

// ---- IR: nodes [op, a, b, c]; hash-consed, constant folded; a value is {v: node, d: Map(seed -> node)}
export const OPS = ['num', 'in', '+', '-', '*', '/', 'neg', 'sel', '<', '>', '<=', '>=', '==', '!=', '&&', '||', '!', 'exp', 'log', 'sqrt', 'abs', 'min', 'max', 'pow', 'sin', 'cos', 'tanh', 'floor', 'limpn', 'limdv', 'limrg'];
const F1 = { exp: Math.exp, log: Math.log, sqrt: Math.sqrt, abs: Math.abs, sin: Math.sin, cos: Math.cos, tanh: Math.tanh, floor: Math.floor };
class IR {
  constructor() { this.n = []; this.h = new Map(); }
  num(x) { return this.add('num', x); }
  isn(a, x) { return this.n[a][0] === 'num' && this.n[a][1] === x; }
  add(op, a, b, c) {
    if (op !== 'num' && op !== 'in' && !op.startsWith('lim')) {
      const A = this.n[a], B = b === undefined ? null : this.n[b], k = (x) => x && x[0] === 'num';
      if (op === '+') { if (this.isn(a, 0)) return b; if (this.isn(b, 0)) return a; }
      if (op === '-') { if (this.isn(b, 0)) return a; if (this.isn(a, 0)) return this.add('neg', b); }
      if (op === '*') { if (this.isn(a, 0) || this.isn(b, 0)) return this.num(0); if (this.isn(a, 1)) return b; if (this.isn(b, 1)) return a; }
      if (op === '/') { if (this.isn(a, 0)) return a; if (this.isn(b, 1)) return a; }
      if (op === 'sel') { if (k(A)) return A[1] ? b : c; if (b === c) return b; }
      if (k(A) && (b === undefined || k(B)) && op !== 'sel') return this.num(ev(op, A[1], B && B[1]));
    }
    const key = op.startsWith('lim') ? Symbol() : op + '|' + a + '|' + b + '|' + c; if (this.h.has(key)) return this.h.get(key);
    this.n.push([op, a, b, c]); this.h.set(key, this.n.length - 1); return this.n.length - 1;
  }
}
export function ev(op, a, b) {
  switch (op) { case '+': return a + b; case '-': return a - b; case '*': return a * b; case '/': return a / b; case 'neg': return -a; case '<': return a < b ? 1 : 0; case '>': return a > b ? 1 : 0; case '<=': return a <= b ? 1 : 0; case '>=': return a >= b ? 1 : 0; case '==': return a === b ? 1 : 0; case '!=': return a !== b ? 1 : 0; case '&&': return a && b ? 1 : 0; case '||': return a || b ? 1 : 0; case '!': return a ? 0 : 1; case 'min': return Math.min(a, b); case 'max': return Math.max(a, b); case 'pow': return Math.pow(a, b); default: return F1[op](a); }
}
const LIM = -1; // pseudo seed: correction term of the limiters

export function compile(def, params) {
  const g = new IR(), inputs = [], inp = (name) => { let i = inputs.indexOf(name); if (i < 0) i = inputs.push(name) - 1; return g.add('in', i); };
  const C = (x) => ({ v: g.num(x), d: new Map() });
  const seeds = []; // ['V',a,b] | ['I',a,b]
  const state = Object.keys(def.state || {}), init = state.map((s) => def.state[s]), P = {};
  for (const [k, p] of Object.entries(def.params || {})) P[k] = params[k] ?? p.default;
  const hidden = (ic) => { state.push('$' + state.length); init.push(ic); return state.length - 1; };
  const add = (x, y, s) => { const d = new Map(x.d); for (const [k, n] of y.d) d.set(k, d.has(k) ? g.add(s > 0 ? '+' : '-', d.get(k), n) : s > 0 ? n : g.add('neg', n)); return { v: g.add(s > 0 ? '+' : '-', x.v, y.v), d }; };
  const scale = (d, n) => { const r = new Map(); for (const [k, x] of d) { const y = g.add('*', x, n); if (!g.isn(y, 0)) r.set(k, y); } return r; };
  const merge = (a, b) => { const r = new Map(a); for (const [k, x] of b) r.set(k, r.has(k) ? g.add('+', r.get(k), x) : x); return r; };
  const sel = (c, a, b) => { const d = new Map(); for (const k of new Set([...a.d.keys(), ...b.d.keys()])) d.set(k, g.add('sel', c.v, a.d.get(k) ?? g.num(0), b.d.get(k) ?? g.num(0))); return { v: g.add('sel', c.v, a.v, b.v), d }; };
  const accept = [];
  const section = (src, analog) => {
    let env = new Map(); const contrib = [], sets = new Map();
    const E = (e) => {
      switch (e[0]) {
        case 'num': return C(e[1]);
        case 'V': case 'I': { const v = inp(e[0] + ':' + e[1] + ',' + e[2]); if (!analog) return { v, d: new Map() }; let s = seeds.findIndex((q) => q[0] === e[0] && q[1] === e[1] && q[2] === e[2]); if (s < 0) s = seeds.push([e[0], e[1], e[2]]) - 1; return { v, d: new Map([[s, g.num(1)]]) }; }
        case 'var': { const n = e[1]; if (env.has(n)) return env.get(n); if (n in P) return C(P[n]); if (state.includes(n)) return { v: inp('S:' + state.indexOf(n)), d: new Map() }; if (n === '$t' || n === '$dt') return { v: inp(n), d: new Map() }; if (n === 'pi') return C(Math.PI); throw new Error(def.name + ': unknown name ' + n); }
        case '+': return add(E(e[1]), E(e[2]), 1); case '-': return add(E(e[1]), E(e[2]), -1);
        case 'neg': return add(C(0), E(e[1]), -1);
        case '*': { const a = E(e[1]), b = E(e[2]); return { v: g.add('*', a.v, b.v), d: merge(scale(a.d, b.v), scale(b.d, a.v)) }; }
        case '/': { const a = E(e[1]), b = E(e[2]), v = g.add('/', a.v, b.v), ib = g.add('/', g.num(1), b.v); return { v, d: merge(scale(a.d, ib), scale(b.d, g.add('neg', g.add('*', v, ib)))) }; }
        case 'sel': return sel(E(e[1]), E(e[2]), E(e[3]));
        case '!': return { v: g.add('!', E(e[1]).v), d: new Map() };
        case 'call': return call(e[1], e[2]);
        default: return { v: g.add(e[0], E(e[1]).v, E(e[2]).v), d: new Map() };
      }
    };
    const call = (f, as) => {
      const a = E(as[0]), b = as[1] && E(as[1]);
      const ch = (v, k) => ({ v, d: scale(a.d, k) });
      switch (f) {
        case 'exp': { const v = g.add('exp', g.add('min', a.v, g.num(700))); return ch(v, v); }
        case 'ln': return ch(g.add('log', a.v), g.add('/', g.num(1), a.v));
        case 'sqrt': { const v = g.add('sqrt', a.v); return ch(v, g.add('/', g.num(0.5), v)); }
        case 'abs': return sel({ v: g.add('<', a.v, g.num(0)) }, add(C(0), a, -1), a);
        case 'min': return sel({ v: g.add('<', a.v, b.v) }, a, b); case 'max': return sel({ v: g.add('>', a.v, b.v) }, a, b);
        case 'pow': { const v = g.add('pow', a.v, b.v); return ch(v, g.add('*', b.v, g.add('pow', a.v, g.add('-', b.v, g.num(1))))); }
        case 'sin': return ch(g.add('sin', a.v), g.add('cos', a.v)); case 'cos': return ch(g.add('cos', a.v), g.add('neg', g.add('sin', a.v)));
        case 'tanh': { const v = g.add('tanh', a.v); return ch(v, g.add('-', g.num(1), g.add('*', v, v))); }
        case 'floor': return { v: g.add('floor', a.v), d: new Map() };
        case 'mod': { const q = g.add('floor', g.add('/', a.v, b.v)); return { v: g.add('-', a.v, g.add('*', q, b.v)), d: a.d }; }
        // limiters: value moves less per iteration; LIM carries (argument - limited value) through the chain rule
        case 'rglim': case 'pnlim': case 'dvlim': { const s = hidden(0), v = f === 'rglim' ? g.add('limrg', a.v, s, [b.v, E(as[2]).v, E(as[3]).v]) : f === 'pnlim' ? g.add('limpn', a.v, s, [b.v, E(as[2]).v]) : g.add('limdv', a.v, s, [b.v]); const d = new Map(a.d); d.set(LIM, g.add('-', a.v, v)); return { v, d }; }
        case 'ddt': { const ic = b ? g.n[b.v][1] : 0, q = hidden(ic), i = hidden(0), k = g.add('/', g.num(2), inp('$dt')); const v = g.add('-', g.add('*', k, g.add('-', a.v, inp('S:' + q))), inp('S:' + i)); accept.push([q, a.v], [i, v]); return { v, d: scale(a.d, k) }; }
        case 'idt': { const ic = b ? g.n[b.v][1] : 0, s = hidden(ic), x = hidden(0), k = g.add('*', g.num(0.5), inp('$dt')); const v = g.add('+', inp('S:' + s), g.add('*', k, g.add('+', a.v, inp('S:' + x)))); accept.push([s, v], [x, a.v]); return { v, d: scale(a.d, k) }; }
        default: throw new Error(def.name + ': unknown function ' + f);
      }
    };
    const run = (st, guard) => {
      if (st[0] === 'block') st[1].forEach((s) => run(s, guard));
      else if (st[0] === 'if') { const c = E(st[1]); const e0 = env; env = new Map(e0); run(st[2], guard ? { v: g.add('*', guard.v, c.v) } : c); const e1 = env; env = new Map(e0); if (st[3]) { const nc = { v: g.add('!', c.v) }; run(st[3], guard ? { v: g.add('*', guard.v, nc.v) } : nc); } const e2 = env; env = new Map(e0);
        for (const k of new Set([...e1.keys(), ...e2.keys()])) { const base = () => state.includes(k) ? { v: inp('S:' + state.indexOf(k)), d: new Map() } : C(0); env.set(k, sel(c, e1.get(k) ?? base(), e2.get(k) ?? base())); } }
      else if (st[0] === 'set') { env.set(st[1], E(st[2])); }
      else { let v = E(st[2]); if (guard) v = sel(guard, v, C(0)); contrib.push([st[1], v]); }
    };
    parse(src || '').forEach((s) => run(s, null));
    for (const [k, v] of env) if (state.includes(k)) sets.set(state.indexOf(k), v.v);
    return { contrib, sets: [...sets] };
  };
  const start = section(def.start, false), analog = section(def.analog, true), finish = section(def.finish, false);
  const outA = []; const con = analog.contrib.map(([l, v]) => { const o = { kind: l[0], a: l[1], b: l[2], v: outA.push(v.v) - 1, lim: v.d.has(LIM) ? outA.push(v.d.get(LIM)) - 1 : -1, d: [] }; for (const [s, n] of v.d) if (s !== LIM) o.d.push([s, outA.push(n) - 1]); return o; });
  const prog = (outs) => { const used = new Set(); const mark = (n) => { if (used.has(n)) return; used.add(n); const [op, a, b, c] = g.n[n]; if (op === 'num' || op === 'in') return; mark(a); if (op.startsWith('lim')) c.forEach(mark); else { if (b !== undefined) mark(b); if (c !== undefined) mark(c); } }; outs.forEach(mark);
    const order = [...used].sort((x, y) => x - y), pos = new Map(order.map((n, i) => [n, i])); return { code: order.map((n) => { const [op, a, b, c] = g.n[n]; return op === 'num' || op === 'in' ? [op, a] : op.startsWith('lim') ? [op, pos.get(a), b, c.map((x) => pos.get(x))] : [op, pos.get(a), b === undefined ? 0 : pos.get(b), c === undefined ? 0 : pos.get(c)]; }), out: outs.map((n) => pos.get(n)) }; };
  return { inputs, seeds, state, init, con, analog: prog(outA), start: { p: prog(start.sets.map((x) => x[1])), s: start.sets.map((x) => x[0]) }, accept: { p: prog(accept.map((x) => x[1])), s: accept.map((x) => x[0]) }, finish: { p: prog(finish.sets.map((x) => x[1])), s: finish.sets.map((x) => x[0]) } };
}

// ---- back ends: f(In, S, Out, ctx)
export function limpn(v, S, s, vt, vcrit, ctx) { const old = S[s]; let r = v; if (v > vcrit && Math.abs(v - old) > 2 * vt) { if (old > 0) { const arg = 1 + (v - old) / vt; r = arg > 0 ? old + vt * Math.log(arg) : vcrit; } else r = vt * Math.log(v / vt); ctx.conv = false; } S[s] = r; return r; }
export function limdv(v, S, s, m, ctx) { const old = S[s]; let r = v; if (v > old + m) { r = old + m; ctx.conv = false; } else if (v < old - m) { r = old - m; ctx.conv = false; } S[s] = r; return r; }
// clamp to the range outside which the function is flat, then move at most `m` per iteration
export function limrg(v, S, s, lo, hi, m, ctx) { const old = S[s]; let r = v < lo ? lo : v > hi ? hi : v; if (r > old + m) { r = old + m; ctx.conv = false; } else if (r < old - m) { r = old - m; ctx.conv = false; } S[s] = r; return r; }
export function tape({ code, out }) {
  const n = code.length, op = new Int32Array(n), a = new Int32Array(n), b = new Int32Array(n), c = new Int32Array(n), r = new Float64Array(n), ex = [];
  code.forEach((k, i) => { op[i] = OPS.indexOf(k[0]); if (k[0] === 'num') r[i] = k[1]; else { a[i] = k[1]; if (k[0].startsWith('lim')) { b[i] = k[2]; c[i] = ex.push(k[3]) - 1; } else { b[i] = k[2] || 0; c[i] = k[3] || 0; } } });
  return (In, S, Out, ctx) => {
    for (let i = 0; i < n; i++) { const x = r[a[i]], y = r[b[i]];
      switch (op[i]) { case 0: break; case 1: r[i] = In[a[i]]; break; case 2: r[i] = x + y; break; case 3: r[i] = x - y; break; case 4: r[i] = x * y; break; case 5: r[i] = x / y; break; case 6: r[i] = -x; break; case 7: r[i] = x !== 0 ? y : r[c[i]]; break; case 8: r[i] = x < y ? 1 : 0; break; case 9: r[i] = x > y ? 1 : 0; break; case 10: r[i] = x <= y ? 1 : 0; break; case 11: r[i] = x >= y ? 1 : 0; break; case 12: r[i] = x === y ? 1 : 0; break; case 13: r[i] = x !== y ? 1 : 0; break; case 14: r[i] = x !== 0 && y !== 0 ? 1 : 0; break; case 15: r[i] = x !== 0 || y !== 0 ? 1 : 0; break; case 16: r[i] = x !== 0 ? 0 : 1; break; case 17: r[i] = Math.exp(x); break; case 18: r[i] = Math.log(x); break; case 19: r[i] = Math.sqrt(x); break; case 20: r[i] = Math.abs(x); break; case 21: r[i] = Math.min(x, y); break; case 22: r[i] = Math.max(x, y); break; case 23: r[i] = Math.pow(x, y); break; case 24: r[i] = Math.sin(x); break; case 25: r[i] = Math.cos(x); break; case 26: r[i] = Math.tanh(x); break; case 27: r[i] = Math.floor(x); break;
        case 28: { const e = ex[c[i]]; r[i] = limpn(x, S, b[i], r[e[0]], r[e[1]], ctx); break; } case 29: r[i] = limdv(x, S, b[i], r[ex[c[i]][0]], ctx); break; case 30: { const e = ex[c[i]]; r[i] = limrg(x, S, b[i], r[e[0]], r[e[1]], r[e[2]], ctx); break; } } }
    for (let i = 0; i < out.length; i++) Out[i] = r[out[i]];
  };
}
export function jsgen({ code, out }) {
  const T = (k, i) => { const [op, a, b, c] = k, x = 'r' + a, y = 'r' + b; switch (op) { case 'num': return '' + a; case 'in': return `In[${a}]`; case '+': case '-': case '*': case '/': return `${x}${op}${y}`; case 'neg': return '-' + x; case 'sel': return `${x}!==0?${y}:r${c}`; case '!': return `${x}!==0?0:1`; case '&&': case '||': return `(${x}!==0${op}${y}!==0)?1:0`; case '==': case '!=': return `${x}${op}=${y}?1:0`; case '<': case '>': case '<=': case '>=': return `${x}${op}${y}?1:0`; case 'limpn': return `limpn(${x},S,${b},r${c[0]},r${c[1]},ctx)`; case 'limrg': return `limrg(${x},S,${b},r${c[0]},r${c[1]},r${c[2]},ctx)`; case 'limdv': return `limdv(${x},S,${b},r${c[0]},ctx)`; case 'min': case 'max': case 'pow': return `Math.${op}(${x},${y})`; default: return `Math.${op}(${x})`; } };
  const body = code.map((k, i) => `const r${i}=${T(k, i)};`).join('\n') + '\n' + out.map((n, i) => `Out[${i}]=r${n};`).join('\n');
  return new Function('limpn', 'limdv', 'limrg', `return (In,S,Out,ctx)=>{\n${body}\n}`)(limpn, limdv, limrg);
}
