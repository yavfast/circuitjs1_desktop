(async () => {
  const circuits = __CIRCUITS__;
  const call = (op, a) => JSON.parse(CircuitJS1Agent.call(op, JSON.stringify(a || {})));
  const run = (a) => new Promise((ok) => CircuitJS1Agent.callAsync('run', JSON.stringify(a), (r) => ok(JSON.parse(r))));
  const res = {};
  const doc = call('createDocument', {}).data; const h = doc.doc || doc.handle || (doc.document && (doc.document.doc || doc.document.handle)) || doc.id;
  const T = {}; const ti = (t) => T[t] || (T[t] = call('describeType', { type: t }).data);
  for (const [name, c] of Object.entries(circuits)) {
    const els = []; let y = 0, k = 0; const seen = new Set();
    for (const [, nets, , type, props] of c.net) {
      const t = ti(type), at = { x: 0, y }; els.push({ id: 'E' + (++k), type, start: at, end: { x: at.x + t.defaultSize.dx, y: at.y + t.defaultSize.dy }, properties: props });
      const pos = t.geometry === 'two_point' ? [at, { x: at.x + t.defaultSize.dx, y: at.y + t.defaultSize.dy }] : t.pins.map((p) => ({ x: at.x + t.derivedPostsAtDefault[p].x, y: at.y + t.derivedPostsAtDefault[p].y }));
      pos.forEach((p, i) => { const e = { x: p.x + (p.x > 2 ? 2 : -2), y: p.y }; if (nets[i] === 'gnd') els.push({ type: 'Ground', start: p, end: { x: p.x, y: p.y + 1 } }); else els.push({ type: 'LabeledNode', start: p, end: e, properties: { label: nets[i] } }); });
      y += 20;
    }
    const im = call('importCircuit', { doc: h, circuit: { elements: els } }); if (!im.ok) { res[name] = { error: im.issues.slice(0, 4) }; continue; }
    const cf = call('simControl', { doc: h, action: 'configure', settings: { maxTimeStep: 5e-6, autoTimeStep: false } });
    const r = await run({ doc: h, span: c.span, reset: true, budgetMs: 60000, maxPoints: 10, probes: c.probes.map((n) => ({ net: n })) });
    res[name] = r.ok ? { reason: r.data.reason, steps: r.data.steps, wallMs: r.data.wallMs, issues: (r.issues || []).map((i) => i.code), conn: im.connectivity && im.connectivity.errorCount, probes: Object.fromEntries(r.data.probes.map((p) => [p.name, p.stats])) } : { error: r.issues.slice(0, 4), cf: cf.issues };
  }
  return JSON.stringify(res);
})()
