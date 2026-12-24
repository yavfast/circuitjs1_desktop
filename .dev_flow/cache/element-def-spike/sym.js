(async () => {
  const call = (op, a) => JSON.parse(CircuitJS1Agent.call(op, JSON.stringify(a || {})));
  const as = (op, a) => new Promise((ok) => CircuitJS1Agent.callAsync(op, JSON.stringify(a), (r) => ok(JSON.parse(r))));
  const d = call('createDocument', {}).data, h = d.doc || d.handle || d.id; const out = {}; let ok = 0, bad = [], el = {};
  for (const t of call('listTypes').data.types) { const im = call('importCircuit', { doc: h, circuit: { elements: [{ type: t.type, start: { x: 0, y: 0 } }] } }); if (!im.ok) { bad.push(t.type + ':' + im.issues[0].code); continue; }
    const r = await as('render', { doc: h, format: 'svg' }); const s = r.ok && (r.data.svg || r.data.content || r.data.image || ''); if (!s) { bad.push(t.type + ':' + JSON.stringify(r).slice(0, 120)); continue; }
    ok++; for (const m of s.matchAll(/<(path|line|text|polygon|circle|rect|image|ellipse|polyline)\b/g)) el[m[1]] = (el[m[1]] || 0) + 1; if (t.type === 'TransistorNPN') out.npn = s.length + ' ' + s.slice(0, 1500); }
  return JSON.stringify({ ok, bad: bad.slice(0, 12), el, ...out });
})()
