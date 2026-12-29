// Phase 1: what happens when the engine does learn that its window is hidden (X display, window unmapped).
import { spawn, execFileSync } from 'node:child_process';
import fs from 'node:fs'; import path from 'node:path';
const [bin, dir] = process.argv.slice(2);
const PORT = 7344, base = `http://127.0.0.1:${PORT}`;
const sleep = ms => new Promise(r => setTimeout(r, ms));
const home = path.join(dir, 'home3'); fs.rmSync(home, { recursive: true, force: true });
const env = { ...process.env, PROTO_PORT: String(PORT), XDG_DATA_HOME: path.join(home, 'data'), XDG_CACHE_HOME: path.join(home, 'cache') };
fs.mkdirSync(env.XDG_DATA_HOME, { recursive: true }); fs.mkdirSync(env.XDG_CACHE_HOME, { recursive: true });
const app = spawn(bin, [], { env, stdio: 'ignore' });
async function ev(code) {
  const r = await fetch(base + '/api/page', { method: 'POST', headers: { 'content-type': 'application/json' }, body: JSON.stringify({ window: 'main', method: '__eval', args: [code] }) });
  if (!r.ok) throw new Error('relay ' + r.status + ' ' + await r.text());
  const j = await r.json(); if (j.error) throw new Error(j.error); return j.ok;
}
const RUN = span => `new Promise(function (res) { CircuitJS1Agent.callAsync('run', JSON.stringify({ span: '${span}', reset: true, maxPoints: 0 }), function (r) { var o = JSON.parse(r); res({ ok: o.ok, wallMs: o.data && o.data.wallMs, hidden: document.hidden }); }); })`;
const TICKS = "new Promise(function (r) { var n = 0, t0 = performance.now(); var id = setInterval(function () { n++; }, 16); setTimeout(function () { clearInterval(id); r({ ticks: n, ms: Math.round(performance.now() - t0), hidden: document.hidden }); }, 3000); })";
const out = {};
try {
  for (let i = 0; ; i++) { try { if (await ev("typeof CircuitJS1Agent === 'object' && !!window.CircuitJS1") === true) break; } catch (e) {} if (i > 80) throw new Error('page not ready'); await sleep(500); }
  await sleep(1500);
  await ev(`fetch('circuitjs1/circuits/lrc.txt').then(function (r) { return r.text(); }).then(function (t) { CircuitJS1.importCircuit(t, false); return 1; })`); await sleep(1000);
  const one = async () => { const t0 = Date.now(); const r = await ev(RUN('100 ms')); r.httpMs = Date.now() - t0; return r; };
  out.visible = [await one(), await one(), await one()]; out.visibleTicks = await ev(TICKS);
  const id = execFileSync('xdotool', ['search', '--name', 'Tauri prototype']).toString().trim().split('\n');
  out.xids = id;
  for (const w of id) execFileSync('xdotool', ['windowunmap', w]);
  await sleep(8000);
  out.unmappedTicks = await ev(TICKS);
  out.unmapped = [await one(), await one()];
  await sleep(20000);
  out.unmappedLaterTicks = await ev(TICKS);
  out.unmappedLater = [await one()];
  for (const w of id) execFileSync('xdotool', ['windowmap', w]);
  await sleep(2000); out.mappedAgain = [await one()];
} catch (e) { out.error = String(e && e.stack || e); }
finally { app.kill(); fs.writeFileSync(path.join(dir, 'xhid.json'), JSON.stringify(out, null, 1)); }
console.log(JSON.stringify(out));
process.exit(0);
