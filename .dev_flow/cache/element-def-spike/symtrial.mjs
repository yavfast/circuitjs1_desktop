// Trial of the symbol notation: axis layout, three frames, expressions, repeated pins, state conditions.
import fs from 'node:fs';
const CELL = 16;
const ev = (e, scope) => typeof e === 'number' ? e : Function(...Object.keys(scope), 'floor', `return (${e});`)(...Object.values(scope), Math.floor);
const defs = {
  and: {
    parameters: { inputs: 2 },
    layout: { kind: 'axis', bodyLength: 3.5 },
    pins: [
      { name: 'in', repeat: 'inputs', at: 'start', y: '-( i - 1 - floor(inputs/2) + (inputs % 2 == 0 && i - 1 >= inputs/2 ? 1 : 0) )' },
      { name: 'out', at: 'end' },
    ],
    let: { h: '0.875*(floor(inputs/2)+1)' },
    symbol: [
      { shape: 'lead', pin: 'in', to: ['-1.75', 'pin.y'] },
      { shape: 'lead', pin: 'out', to: [1.75, 0] },
      { shape: 'line', points: [[0, '-h'], [-1.75, '-h'], [-1.75, 'h'], [0, 'h']] },
      { shape: 'arc', centre: [0, 0], rx: 1.75, ry: 'h', from: -90, to: 90 },
    ],
  },
  contact: {
    parameters: {}, state: { closed: 0 },
    layout: { kind: 'axis', bodyLength: 1.5 },
    pins: [{ name: 'a', at: 'start' }, { name: 'b', at: 'end' }],
    let: {},
    symbol: [
      { shape: 'lead', pin: 'a', to: [-0.75, 0] }, { shape: 'lead', pin: 'b', to: [0.75, 0] },
      { shape: 'circle', centre: [-0.75, 0], r: 0.12 }, { shape: 'circle', centre: [0.75, 0], r: 0.12 },
      { shape: 'line', points: [[-0.75, 0], [0.75, 0]], when: 'closed' },
      { shape: 'line', points: [[-0.75, 0], [0.6, -0.6]], when: '!closed' },
      { shape: 'text', at: [0, 0.9], text: 'closed={closed}' },
    ],
  },
};
function layout(def, p1, p2, values) {
  const scope = { ...def.parameters, ...(def.state || {}), ...values };
  for (const [k, e] of Object.entries(def.let || {})) scope[k] = ev(e, scope);
  const d = Math.hypot(p2[0] - p1[0], p2[1] - p1[1]) || 1, u = [(p2[0] - p1[0]) / d, (p2[1] - p1[1]) / d], v = [-u[1], u[0]];
  const org = { start: p1, end: p2, body: [(p1[0] + p2[0]) / 2, (p1[1] + p2[1]) / 2] };
  const at = (frame, x, y) => [org[frame][0] + CELL * (x * u[0] + y * v[0]), org[frame][1] + CELL * (x * u[1] + y * v[1])];
  const posts = [];
  for (const pin of def.pins) {
    const n = pin.repeat ? ev(pin.repeat, scope) : 1;
    for (let i = 1; i <= n; i++) {
      const s = { ...scope, i }, x = ev(pin.x ?? 0, s), y = ev(pin.y ?? 0, s);
      posts.push({ name: pin.repeat ? pin.name + i : pin.name, base: pin.name, i, x, y, px: at(pin.at, x, y).map(Math.round) });
    }
  }
  return { scope, at, posts };
}
function svg(def, p1, p2, values) {
  const { scope, at, posts } = layout(def, p1, p2, values), out = [];
  const P = (pt, s) => at('body', ev(pt[0], s), ev(pt[1], s)).map(n => n.toFixed(1)).join(',');
  for (const sh of def.symbol) {
    if (sh.when && !ev(sh.when, scope)) continue;
    if (sh.shape === 'lead') for (const post of posts.filter(q => q.base === sh.pin))
      out.push(`<line x1="${post.px[0]}" y1="${post.px[1]}" x2="${P(sh.to, { ...scope, i: post.i, pin: post }).replace(',', '" y2="')}" stroke="#3a6"/>`);
    else if (sh.shape === 'line') out.push(`<polyline points="${sh.points.map(p => P(p, scope)).join(' ')}" fill="none" stroke="#222"/>`);
    else if (sh.shape === 'circle') { const c = P(sh.centre, scope).split(','); out.push(`<circle cx="${c[0]}" cy="${c[1]}" r="${ev(sh.r, scope) * CELL}" fill="none" stroke="#222"/>`); }
    else if (sh.shape === 'arc') { const pts = []; const rx = ev(sh.rx, scope), ry = ev(sh.ry, scope);
      for (let a = sh.from; a <= sh.to; a += 10) pts.push(P([sh.centre[0] + rx * Math.cos(a * Math.PI / 180), sh.centre[1] + ry * Math.sin(a * Math.PI / 180)], scope));
      out.push(`<polyline points="${pts.join(' ')}" fill="none" stroke="#222"/>`); }
    else if (sh.shape === 'text') { const c = P(sh.at, scope).split(','); out.push(`<text x="${c[0]}" y="${c[1]}" font-size="9" text-anchor="middle">${sh.text.replace(/\{(\w+)\}/g, (_, k) => scope[k])}</text>`); }
  }
  for (const q of posts) out.push(`<circle cx="${q.px[0]}" cy="${q.px[1]}" r="2.5" fill="#c33"/><text x="${q.px[0] + 4}" y="${q.px[1] - 4}" font-size="8" fill="#c33">${q.name}</text>`);
  return { out: out.join('\n'), posts };
}
// native posts of GateElm: i0 = -n/2 .. skipping 0 for even n; interpPoint(point1, point2, 0, hs*i0) => screen y = y1 - hs*i0
const native = n => { const r = []; let i0 = -Math.floor(n / 2); for (let i = 0; i < n; i++, i0++) { if (i0 === 0 && n % 2 === 0) i0++; r.push(-i0); } return r; };
let body = '', ok = true;
const cases = [['and', [32, 64], [96, 64], { inputs: 2 }], ['and', [160, 64], [224, 64], { inputs: 3 }], ['and', [288, 80], [352, 80], { inputs: 5 }], ['and', [432, 32], [432, 112], { inputs: 4 }],
  ['contact', [32, 176], [96, 176], { closed: 0 }], ['contact', [160, 176], [224, 176], { closed: 1 }], ['contact', [304, 144], [304, 208], { closed: 0 }]];
for (const [name, p1, p2, values] of cases) {
  const r = svg(defs[name], p1, p2, values); body += r.out + '\n';
  if (name === 'and') { const got = r.posts.filter(q => q.base === 'in').map(q => q.y), want = native(values.inputs); const same = JSON.stringify(got) === JSON.stringify(want); ok &&= same; console.log(`and inputs=${values.inputs}: pin y ${JSON.stringify(got)} native ${JSON.stringify(want)} ${same ? 'equal' : 'DIFFERENT'}`); }
}
fs.writeFileSync('trial.svg', `<svg xmlns="http://www.w3.org/2000/svg" width="480" height="232" font-family="sans-serif"><rect width="480" height="232" fill="#fff"/>\n${body}</svg>`);
console.log(ok ? 'gate posts: all equal to native' : 'gate posts: MISMATCH');
