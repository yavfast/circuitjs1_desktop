// The throughput part of run_bench.mjs in WebKitGTK: the built page served over http, opened in
// MiniBrowser (webkit2gtk-4.1, the engine of the shell's window) on a virtual display, driven by WebKitWebDriver.
// Usage: node run_bench_webkit.mjs <projectRoot> <siteDir> <outDir> <tag>   Env: REPS=3, CASES=a,b
// Absolute paths. Starts and ends its own display, driver and server; prints the process ids it started.
import fs from 'node:fs';
import path from 'node:path';
import net from 'node:net';
import { spawn } from 'node:child_process';
const [PROJECT, SITE, OUT, TAG] = process.argv.slice(2);
const C = await import(path.join(PROJECT, '.dev_flow/cache/sparse-spike/circuits.mjs'));
const L = await import(path.join(PROJECT, 'tests/shell/launch.mjs'));
const W = await import(path.join(PROJECT, 'tests/shell/webdriver.mjs'));
const CIRC = path.join(PROJECT, 'src/main/java/com/lushprojects/circuitjs1/public/circuits');
fs.mkdirSync(OUT, { recursive: true });
const sleep = (ms) => new Promise((r) => setTimeout(r, ms));
const freePort = () => new Promise((res) => { const s = net.createServer(); s.listen(0, '127.0.0.1', () => { const p = s.address().port; s.close(() => res(p)); }); });
const ex = (f) => fs.readFileSync(path.join(CIRC, f), 'utf8');
const ALL = {
  lrc: { text: () => ex('lrc.txt'), span: 0.4 },
  multivib: { text: () => ex('multivib-a.txt'), span: 0.2 },
  opint: { text: () => ex('opint-invert-amp.txt'), span: 0.02 },
  alu: { text: () => ex('alu74181.txt'), span: 0.02 },
  dladder300: { text: () => C.ladder(300, 'd', { dt: 5e-6 }), span: 0.002 },
};
const names = (process.env.CASES || Object.keys(ALL).join(',')).split(',');
const REPS = +(process.env.REPS || 3);
const started = [];
const kill9 = (pid) => { try { process.kill(-pid, 'SIGKILL'); } catch { } };
const results = [];
let code = 0;
try {
  const httpPort = await freePort();
  const srv = spawn('python3', ['-m', 'http.server', String(httpPort), '--directory', SITE, '--bind', '127.0.0.1'], { detached: true, stdio: 'ignore' });
  started.push(['http server', srv.pid]);
  const DISPLAY = await L.ensureDisplay();
  const home = path.join(OUT, 'tmp', 'wk-home'); const P = L.placesOf(home);
  for (const d of [P.config, P.cache, P.data, P.tmp]) fs.mkdirSync(d, { recursive: true }); fs.mkdirSync(P.run, { recursive: true, mode: 0o700 });
  const env = { ...process.env }; for (const k of ['WAYLAND_DISPLAY', 'DBUS_SESSION_BUS_ADDRESS', 'XDG_CURRENT_DESKTOP']) delete env[k];
  Object.assign(env, { HOME: home, XDG_CONFIG_HOME: P.config, XDG_CACHE_HOME: P.cache, XDG_DATA_HOME: P.data, XDG_RUNTIME_DIR: P.run, TMPDIR: P.tmp, DISPLAY, GDK_BACKEND: 'x11' });
  const port = await freePort();
  const drv = spawn('dbus-run-session', ['--', 'WebKitWebDriver', `--port=${port}`], { env, detached: true, stdio: 'ignore', cwd: home });
  started.push(['webkit driver group', drv.pid]);
  const base = 'http://127.0.0.1:' + port; await W.driverUp(base);
  const s = await W.openSession(base, { browserName: 'MiniBrowser', 'webkitgtk:browserOptions': { binary: '/usr/lib/webkit2gtk-4.1/MiniBrowser', args: ['--automation'] } }, { scriptTimeoutMs: 180000 });
  await (await fetch(`${base}/session/${s.id}/url`, { method: 'POST', headers: { 'content-type': 'application/json' }, body: JSON.stringify({ url: `http://127.0.0.1:${httpPort}/circuitjs.html` }) })).json();
  const t0 = Date.now();
  for (;;) { if (await s.ev(`typeof CircuitJS1Agent !== 'undefined' && typeof CircuitJS1 !== 'undefined'`, 10000).catch(() => false)) break; if (Date.now() - t0 > 90000) throw new Error('timeout app'); await sleep(300); }
  await sleep(2000);
  const DOC = await s.ev(`(function () { CircuitJS1.setSimRunning(false); return JSON.parse(CircuitJS1Agent.call('createDocument', JSON.stringify({ title: 'bench' }))).data.doc; })()`, 20000);
  for (const name of names) {
    const c = ALL[name];
    const rec = await s.ev(`(async function () {
      const DOC = ${JSON.stringify(DOC)}, span = ${c.span}, reps = ${REPS};
      const imp = JSON.parse(CircuitJS1Agent.call('importCircuit', JSON.stringify({ doc: DOC, circuit: ${JSON.stringify(c.text())} })));
      const run = () => new Promise((res) => CircuitJS1Agent.callAsync('run', JSON.stringify({ doc: DOC, span, reset: true, budgetMs: 60000, maxPoints: 0 }), (r) => res(JSON.parse(r))));
      const w = await run(); const runs = [];
      for (let i = 0; i < reps; i++) { const x = await run(); runs.push({ steps: x.data.steps, wallMs: x.data.wallMs, reason: x.data.reason, sps: Math.round(x.data.steps / (x.data.wallMs / 1000)) }); }
      return { importOk: imp.ok, warm: w.data && { steps: w.data.steps, wallMs: w.data.wallMs, reason: w.data.reason }, runs };
    })()`, 170000);
    Object.assign(rec, { name, tag: TAG, engine: 'webkit2gtk-4.1 MiniBrowser', span: c.span });
    const sps = rec.runs.map((r) => r.sps).sort((a, b) => a - b); rec.spsMedian = sps[sps.length >> 1];
    results.push(rec); console.log(JSON.stringify(rec));
    fs.writeFileSync(path.join(OUT, `results_${TAG}.json`), JSON.stringify(results, null, 1));
  }
  try { await fetch(`${base}/session/${s.id}`, { method: 'DELETE' }); } catch { }
} catch (e) { console.error('FAILED', e); code = 1; }
for (const [, pid] of started) { try { process.kill(-pid, 'SIGTERM'); } catch { } }
await sleep(1500);
for (const [, pid] of started) kill9(pid);
await L.stopAll();
fs.rmSync(path.join(OUT, 'tmp'), { recursive: true, force: true });
console.log('started', JSON.stringify(started));
process.exit(code);
