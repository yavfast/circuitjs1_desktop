// M1/M2 driver: the built page in headless Chromium over CDP, agent `run` on a background document.
// Usage: node run_bench.mjs <siteDir> <circuitsDir> <kitDir> <outDir> <tag>   Env: PROFILE=1, REPS=3, CASES=a,b
// Throughput: `reps` runs of the same span after one warm-up run; PROFILE=1 adds one profiled run per case.
import fs from 'node:fs';
import path from 'node:path';
import net from 'node:net';
import { spawn } from 'node:child_process';
const [SITE, CIRC, KIT, OUT, TAG] = process.argv.slice(2);
const C = await import(path.join(KIT, 'circuits.mjs'));
fs.mkdirSync(OUT, { recursive: true });
const sleep = (ms) => new Promise((r) => setTimeout(r, ms));
const freePort = () => new Promise((res) => { const s = net.createServer(); s.listen(0, '127.0.0.1', () => { const p = s.address().port; s.close(() => res(p)); }); });
const kids = [];
const killAll = () => { for (const c of kids) try { process.kill(-c.pid, 'SIGKILL'); } catch { } };
process.on('exit', killAll);
const start = (cmd, args) => { const c = spawn(cmd, args, { detached: true, stdio: 'ignore' }); kids.push(c); return c; };
async function waitFor(fn, ms, what) { const t0 = Date.now(); while (Date.now() - t0 < ms) { try { const v = await fn(); if (v) return v; } catch { } await sleep(200); } throw new Error('timeout ' + what); }
class CDP {
  constructor(u) { this.ws = new WebSocket(u); this.id = 0; this.p = new Map(); this.ws.onmessage = (e) => { const m = JSON.parse(e.data); if (m.id && this.p.has(m.id)) { const { res, rej } = this.p.get(m.id); this.p.delete(m.id); m.error ? rej(new Error(m.error.message)) : res(m.result); } }; }
  open() { return new Promise((r, j) => { this.ws.onopen = r; this.ws.onerror = j; }); }
  send(method, params = {}) { const id = ++this.id; return new Promise((res, rej) => { this.p.set(id, { res, rej }); this.ws.send(JSON.stringify({ id, method, params })); }); }
}
const ex = (f) => fs.readFileSync(path.join(CIRC, f), 'utf8');
// name, text, span (s) for the throughput runs; the step comes from the file
const ALL = {
  lrc: { text: () => ex('lrc.txt'), span: 0.4 },
  multivib: { text: () => ex('multivib-a.txt'), span: 0.2 },
  opint: { text: () => ex('opint-invert-amp.txt'), span: 0.02 },
  alu: { text: () => ex('alu74181.txt'), span: 0.02 },
  dladder300: { text: () => C.ladder(300, 'd', { dt: 5e-6 }), span: 0.002 },
};
const names = (process.env.CASES || Object.keys(ALL).join(',')).split(',');
const REPS = +(process.env.REPS || 3);
const callAsync = (op, args) => `new Promise((res) => CircuitJS1Agent.callAsync(${JSON.stringify(op)}, ${JSON.stringify(JSON.stringify(args))}, (r) => res(JSON.parse(r))))`;
const call = (op, args) => `JSON.parse(CircuitJS1Agent.call(${JSON.stringify(op)}, ${JSON.stringify(JSON.stringify(args))}))`;

async function main() {
  const httpPort = await freePort(), cdpPort = await freePort();
  const prof = path.join(OUT, 'tmp', 'chrome-profile');
  fs.rmSync(prof, { recursive: true, force: true }); fs.mkdirSync(prof, { recursive: true });
  start('python3', ['-m', 'http.server', String(httpPort), '--directory', SITE, '--bind', '127.0.0.1']);
  start('/usr/bin/chromium', ['--headless=new', `--remote-debugging-port=${cdpPort}`, '--remote-debugging-address=127.0.0.1', `--user-data-dir=${prof}`, `--disk-cache-dir=${path.join(OUT, 'tmp', 'cache')}`, '--no-first-run', '--disable-gpu', '--disable-extensions', '--window-size=1400,900', 'about:blank']);
  const base = `http://127.0.0.1:${httpPort}`;
  await waitFor(async () => (await fetch(base + '/circuitjs.html')).ok, 15000, 'http');
  await waitFor(async () => (await fetch(`http://127.0.0.1:${cdpPort}/json/version`)).ok, 20000, 'cdp');
  const page = (await (await fetch(`http://127.0.0.1:${cdpPort}/json/list`)).json()).find((t) => t.type === 'page');
  const cdp = new CDP(page.webSocketDebuggerUrl); await cdp.open();
  await cdp.send('Runtime.enable'); await cdp.send('Page.enable');
  const ev = async (expr) => { const r = await cdp.send('Runtime.evaluate', { expression: expr, awaitPromise: true, returnByValue: true }); if (r.exceptionDetails) throw new Error(JSON.stringify(r.exceptionDetails).slice(0, 600)); return r.result.value; };
  await cdp.send('Page.navigate', { url: base + '/circuitjs.html' });
  await waitFor(() => ev(`typeof CircuitJS1Agent !== 'undefined' && typeof CircuitJS1 !== 'undefined' && CircuitJS1.getElementCount() >= 0`), 90000, 'app');
  await sleep(2000);
  await ev(`CircuitJS1.setSimRunning(false); true`);
  const DOC = await ev(`${call('createDocument', { title: 'bench' })}.data.doc`);
  const results = [];
  for (const name of names) {
    const c = ALL[name]; const text = c.text();
    await ev(`window.__text = ${JSON.stringify(text)}; true`);
    const imp = await ev(`(() => { const r = JSON.parse(CircuitJS1Agent.call('importCircuit', JSON.stringify({ doc: ${JSON.stringify(DOC)}, circuit: window.__text }))); return { ok: r.ok, issues: (r.issues || []).slice(0, 3).map((i) => i.code + ':' + String(i.message).slice(0, 80)) }; })()`);
    const diag = async () => { const d = await ev(call('getDiagnostics', { doc: DOC })); return d.data || d; };
    const run = (span, reset) => ev(callAsync('run', { doc: DOC, span, reset, budgetMs: 60000, maxPoints: 0 }));
    const rec = { name, tag: TAG, importOk: imp.ok, issues: imp.issues, span: c.span, runs: [] };
    const w = await run(c.span, true); // warm-up (JIT), also the analysis
    const d0 = await diag();
    rec.solver = d0.solver; rec.keys = Object.keys(d0).slice(0, 12);
    rec.warm = { steps: w.data && w.data.steps, wallMs: w.data && w.data.wallMs, reason: w.data && w.data.reason, err: w.ok === false ? JSON.stringify(w).slice(0, 300) : undefined };
    for (let r = 0; r < REPS; r++) {
      const t0 = await ev('performance.now()');
      const x = await run(c.span, true);
      const t1 = await ev('performance.now()');
      rec.runs.push({ steps: x.data.steps, wallMs: x.data.wallMs, outerMs: Math.round(t1 - t0), reason: x.data.reason, sps: Math.round(x.data.steps / (x.data.wallMs / 1000)) });
    }
    const d1 = await diag();
    const f = (d) => (d.solver ? d.solver.fullFactorCount + d.solver.refactorCount : 0);
    rec.factorsPerStep = +((f(d1) - f(d0)) / rec.runs.reduce((a, b) => a + b.steps, 0)).toFixed(3);
    const sps = rec.runs.map((r) => r.sps).sort((a, b) => a - b); rec.spsMedian = sps[sps.length >> 1];
    rec.elements = await ev(`(() => { const r = ${call('getCircuit', { doc: DOC })}; const d = r.data || {}; return (d.elements || []).length || d.elementCount || null; })()`).catch(() => null);
    if (process.env.PROFILE) {
      await cdp.send('Profiler.enable'); await cdp.send('Profiler.setSamplingInterval', { interval: 100 });
      await cdp.send('Profiler.start');
      const x = await run(c.span, true);
      const { profile } = await cdp.send('Profiler.stop'); await cdp.send('Profiler.disable');
      fs.writeFileSync(path.join(OUT, `${TAG}_${name}.cpuprofile`), JSON.stringify(profile));
      rec.profiled = { steps: x.data.steps, wallMs: x.data.wallMs };
    }
    results.push(rec);
    console.log(JSON.stringify(rec));
    fs.writeFileSync(path.join(OUT, `results_${TAG}.json`), JSON.stringify(results, null, 1));
  }
  killAll();
  await sleep(500);
  fs.rmSync(path.join(OUT, 'tmp'), { recursive: true, force: true });
  console.log('pids', kids.map((k) => k.pid).join(' '));
  process.exit(0);
}
main().catch((e) => { console.error(e); killAll(); process.exit(2); });
