import fs from 'node:fs';
const dir = process.argv[2];
const load = (e) => [1, 2].map((r) => JSON.parse(fs.readFileSync(`${dir}/${e}_${r}.json`, 'utf8')));
const mn = (a, b) => (typeof a === 'number' ? Math.min(a, b) : a);
const merge = (a, b) => { if (Array.isArray(a)) return a.map((x, i) => merge(x, b[i])); if (a && typeof a === 'object') { const o = {}; for (const k of Object.keys(a)) o[k] = /^(diff|lim|m$|nnz|lnz|unz|N$|rel|samples|differ|maxUlp)/.test(k) ? a[k] : merge(a[k], b[k]); return o; } return mn(a, b); };
const out = {};
for (const e of ['node', 'jsc']) { const [a, b] = load(e); out[e] = merge(a, b); }
fs.writeFileSync(`${dir}/merged.json`, JSON.stringify(out, null, 1));
const f = (x) => x >= 1e6 ? (x / 1e6).toFixed(2) + 'ms' : x >= 1e3 ? (x / 1e3).toFixed(1) + 'us' : x.toFixed(1) + 'ns';
for (const e of ['node', 'jsc']) {
  const r = out[e]; console.log('==', e);
  console.log('crossing', Object.entries(r.crossing).map(([k, v]) => `${k}=${v}`).join(' '));
  for (const h of r.handover) console.log('handover', Object.entries(h).map(([k, v]) => `${k}=${v}`).join(' '));
  for (const d of r.dense) console.log('dense', d.name, 'plain', f(d.plain), 'typedRows', f(d.typedRows), 'typedFlat', f(d.typedFlat), 'wasm', f(d.wasm), 'plain/wasm', (d.plain / d.wasm).toFixed(2), 'flat/wasm', (d.typedFlat / d.wasm).toFixed(2), 'diff', d.diffTypedRows, d.diffTypedFlat, d.diffWasm);
  for (const d of r.sparse) console.log('sparse', d.name, 'm', d.m, 'plain', f(d.plain), 'typed', f(d.typed), 'wasm', f(d.wasm), 'plain/wasm', (d.plain / d.wasm).toFixed(2), 'typed/wasm', (d.typed / d.wasm).toFixed(2), '| solve', f(d.solvePlain), f(d.solveTyped), f(d.solveWasm), 'diff', d.diffTyped, d.diffWasm);
  for (const d of r.diode) console.log('diode N', d.N, 'objects', d.objects, 'plain', d.plain, 'typed', d.typed, 'wasmOwn', d.wasmOwnExp, 'wasmImp', d.wasmImportedExp, 'diff typed/imp/own/obj', d.diffTyped, d.diffImp, d.diffOwn, d.diffObj, 'lim imp/own', d.limDiffImp, d.limDiffOwn, 'relOwn', d.relOwn);
  console.log('exp', JSON.stringify(r.exp));
}
