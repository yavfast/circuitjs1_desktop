(async () => {
  const call = (op, a) => JSON.parse(CircuitJS1Agent.call(op, JSON.stringify(a || {})));
  const run = (a) => new Promise((ok) => CircuitJS1Agent.callAsync('run', JSON.stringify(a), (r) => ok(JSON.parse(r))));
  const d = call('createDocument', {}).data, h = d.doc || d.handle || d.id; const out = {};
  for (const kind of ['native', 'expr']) for (const N of [30]) {
    const els = [{ type: 'VoltageSourceAC', start: { x: 0, y: -10 }, end: { x: 4, y: -10 }, properties: { max_voltage: 2, frequency: 1000 } }, { type: 'Ground', start: { x: 0, y: -10 }, end: { x: 0, y: -9 } }, { type: 'LabeledNode', start: { x: 4, y: -10 }, end: { x: 6, y: -10 }, properties: { label: 'in' } }];
    const lab = (x, y, n, dx) => els.push(n === 'gnd' ? { type: 'Ground', start: { x, y }, end: { x, y: y + 1 } } : { type: 'LabeledNode', start: { x, y }, end: { x: x + dx, y }, properties: { label: n } });
    for (let i = 0; i < N; i++) { const y = i * 8; els.push({ type: 'Resistor', start: { x: 0, y }, end: { x: 4, y }, properties: { resistance: 1000 + i } }); lab(0, y, 'in', -2); lab(4, y, 'n' + i, 2);
      if (kind === 'native') { els.push({ type: 'Diode', start: { x: 20, y }, end: { x: 24, y } }); lab(20, y, 'n' + i, -2); lab(24, y, 'gnd', 2); }
      else { els.push({ type: 'VCCS', start: { x: 20, y }, end: { x: 24, y }, properties: { expression: '1.7143528192808883e-7*(exp(min((a-b)/.05173,40))-1)' } }); lab(20, y, 'n' + i, -2); lab(20, y + 2, 'gnd', 2); lab(26, y, 'n' + i, 2); lab(26, y + 2, 'gnd', 2); } }
    const im = call('importCircuit', { doc: h, circuit: { elements: els } }); if (!im.ok) { out[kind] = im.issues.slice(0, 3); continue; }
    call('simControl', { doc: h, action: 'configure', settings: { maxTimeStep: 5e-6, autoTimeStep: false } });
    await run({ doc: h, span: 0.002, reset: true, budgetMs: 8000 }); const rs = []; let s;
    for (let k = 0; k < 3; k++) { const r = await run({ doc: h, span: 0.005, reset: true, budgetMs: 8000, probes: [{ net: 'n0' }], maxPoints: 10 }); rs.push([r.data.reason, r.data.steps, r.data.wallMs, (r.issues || []).map((i) => i.code).join()]); s = r.data.probes[0].stats; }
    out[kind + N] = { rs, max: s.max, min: s.min, mean: s.mean };
  }
  return JSON.stringify(out);
})()
