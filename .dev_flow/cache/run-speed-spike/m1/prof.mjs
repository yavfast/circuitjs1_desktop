// Self time of a .cpuprofile grouped by function name. node prof.mjs <file> [topN]
import fs from 'node:fs';
const p = JSON.parse(fs.readFileSync(process.argv[2], 'utf8')); const top = +(process.argv[3] || 40);
const byId = new Map(p.nodes.map((n) => [n.id, n])); const self = new Map(); let total = 0;
for (let i = 0; i < p.samples.length; i++) { const dt = (p.timeDeltas[i + 1] || 0) / 1000; const n = byId.get(p.samples[i]); const k = n.callFrame.functionName || '(anon)'; self.set(k, (self.get(k) || 0) + dt); total += dt; }
const rows = [...self.entries()].sort((a, b) => b[1] - a[1]);
console.log('total ms', Math.round(total), 'functions', rows.length);
for (const [k, v] of rows.slice(0, top)) console.log((100 * v / total).toFixed(1).padStart(5), k.replace(/com_lushprojects_circuitjs1_client_/g, '~').slice(0, 150));
