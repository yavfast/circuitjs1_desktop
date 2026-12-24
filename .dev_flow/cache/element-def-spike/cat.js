(async () => {
  const call = (op, a) => JSON.parse(CircuitJS1Agent.call(op, JSON.stringify(a || {})));
  const types = call('listTypes').data.types;
  const out = [];
  for (const t of types) { const d = call('describeType', { type: t.type }); out.push(d.data); }
  return JSON.stringify(out);
})()
