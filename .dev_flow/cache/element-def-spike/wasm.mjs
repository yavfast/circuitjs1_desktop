import { limpn, limdv, limrg } from './lang.mjs';
const u = (n) => { const o = []; do { let b = n & 127; n >>>= 7; if (n) b |= 128; o.push(b); } while (n); return o; }, sg = (n) => { const o = []; for (;;) { const b = n & 127; n >>= 7; if ((n === 0 && !(b & 64)) || (n === -1 && b & 64)) { o.push(b); return o; } o.push(b | 128); } };
const vec = (a) => [...u(a.length), ...a.flat()], sec = (i, b) => [i, ...u(b.length), ...b], str = (s) => [...u(s.length), ...Buffer.from(s)], f64 = (x) => [0x44, ...new Uint8Array(new Float64Array([x]).buffer)];
const F = 0x7c, I = 0x7f, IMP = [['exp', 0], ['log', 0], ['sin', 0], ['cos', 0], ['tanh', 0], ['pow', 1], ['limpn', 2], ['limdv', 3], ['limrg', 4]];
const types = [[[F], [F]], [[F, F], [F]], [[F, I, F, F], [F]], [[F, I, F], [F]], [[F, I, F, F, F], [F]], [[I], []]];
export function wasmgen({ code, out }, nin) {
  const g = (i) => [0x20, ...u(i + 1)], call = (n) => [0x10, ...u(IMP.findIndex((x) => x[0] === n))], b2f = [0xb7], nz = (i) => [...g(i), ...f64(0), 0x62];
  const body = []; code.forEach(([op, a, b, c], i) => { const A = () => g(a), B = () => g(b); let e;
    const bin = { '+': 0xa0, '-': 0xa1, '*': 0xa2, '/': 0xa3, min: 0xa4, max: 0xa5 }, cmp = { '<': 0x63, '>': 0x64, '<=': 0x65, '>=': 0x66, '==': 0x61, '!=': 0x62 };
    if (op === 'num') e = f64(a); else if (op === 'in') e = [0x20, 0, 0x2b, 3, ...u(a * 8)]; else if (bin[op]) e = [...A(), ...B(), bin[op]]; else if (cmp[op]) e = [...A(), ...B(), cmp[op], ...b2f];
    else if (op === 'neg') e = [...A(), 0x9a]; else if (op === 'abs') e = [...A(), 0x99]; else if (op === 'sqrt') e = [...A(), 0x9f]; else if (op === 'floor') e = [...A(), 0x9c]; else if (op === 'sel') e = [...B(), ...g(c), ...nz(a), 0x1b]; else if (op === '!') e = [...A(), ...f64(0), 0x61, ...b2f];
    else if (op === '&&') e = [...nz(a), ...nz(b), 0x71, ...b2f]; else if (op === '||') e = [...nz(a), ...nz(b), 0x72, ...b2f]; else if (op.startsWith('lim')) e = [...A(), 0x41, ...sg(b), ...c.flatMap(g), ...call(op)]; else e = op === 'pow' ? [...A(), ...B(), ...call(op)] : [...A(), ...call(op)];
    body.push(...e, 0x21, ...u(i + 1)); });
  out.forEach((n, i) => body.push(0x20, 0, ...g(n), 0x39, 3, ...u((nin + i) * 8)));
  const fn = [1, ...u(code.length), F, ...body, 0x0b];
  const bytes = new Uint8Array([0, 0x61, 0x73, 0x6d, 1, 0, 0, 0, ...sec(1, vec(types.map(([p, r]) => [0x60, ...vec(p.map((x) => [x])), ...vec(r.map((x) => [x]))]))), ...sec(2, vec([...IMP.map(([n, t]) => [...str('m'), ...str(n), 0, ...u(t)]), [...str('m'), ...str('mem'), 2, 0, 1]])), ...sec(3, vec([[5]])), ...sec(7, vec([[...str('f'), 0, ...u(IMP.length)]])), ...sec(10, vec([[...u(fn.length), ...fn]]))]);
  const mem = new WebAssembly.Memory({ initial: 1 }), M = new Float64Array(mem.buffer); let S, ctx;
  const inst = new WebAssembly.Instance(new WebAssembly.Module(bytes), { m: { exp: Math.exp, log: Math.log, sin: Math.sin, cos: Math.cos, tanh: Math.tanh, pow: Math.pow, mem, limpn: (v, s, a, b) => limpn(v, S, s, a, b, ctx), limdv: (v, s, a) => limdv(v, S, s, a, ctx), limrg: (v, s, a, b, c) => limrg(v, S, s, a, b, c, ctx) } });
  const f = inst.exports.f; const r = (In, S_, Out, c) => { S = S_; ctx = c; for (let i = 0; i < nin; i++) M[i] = In[i]; f(0); for (let i = 0; i < out.length; i++) Out[i] = M[nin + i]; }; r.size = bytes.length; return r;
}
