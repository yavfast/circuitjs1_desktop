// M5 (+M4): facts about threads/WASM in the page, and scaling of K independent Workers.
// Usage: node par.mjs <projectRoot> <m3 bundle.js> <outDir> [targets]   targets: chromium,webkit,shell (comma list)
// The project's own test launcher gives the virtual display and the shell (OUT_DIR must point into the workspace).
import fs from 'node:fs';
import path from 'node:path';
import net from 'node:net';
import http from 'node:http';
import vm from 'node:vm';
import { spawn } from 'node:child_process';
const [PROJECT, BUNDLE, OUT, TARGETS = 'chromium,webkit,shell'] = process.argv.slice(2);
if (!process.env.OUT_DIR || !process.env.OUT_DIR.startsWith(OUT)) throw new Error('set OUT_DIR under the out dir');
fs.mkdirSync(OUT, { recursive: true });
const sleep = (ms) => new Promise((r) => setTimeout(r, ms));
const freePort = () => new Promise((res) => { const s = net.createServer(); s.listen(0, '127.0.0.1', () => { const p = s.address().port; s.close(() => res(p)); }); });
const started = []; // [what, pid]
const kill = (pid) => { try { process.kill(-pid, 'SIGTERM'); } catch { } };
const kill9 = (pid) => { try { process.kill(-pid, 'SIGKILL'); } catch { } };
process.on('exit', () => { for (const [, pid] of started) kill9(pid); });

// ---- data for the page: the wasm bytes and the dense m=51 case of M3
const ctx = { globalThis: {} }; vm.runInNewContext(fs.readFileSync(BUNDLE, 'utf8'), ctx);
const D = ctx.globalThis.DATA; const dense = D.dense.find((d) => d.m === 51 || d.n === 51);
const PAGE = `(function () {
  const WASM = new Uint8Array(${JSON.stringify(D.wasm)});
  const DN = ${JSON.stringify({ n: dense.n, a: dense.a, b: dense.b })};
  const workerSrc = ${JSON.stringify(`
    let op = null, probe = null;
    const luF = function (a, n, ipvt) { for (let j = 0; j < n; j++) { for (let i = 0; i < n; i++) { let sum = a[i][j]; const k_max = i < j ? i : j; if (k_max > 0) { const row_i = a[i]; for (let k = 0; k < k_max; k++) sum -= row_i[k] * a[k][j]; a[i][j] = sum; } } let largest = 0, largestRow = j; for (let i = j; i < n; i++) { let abs = a[i][j]; if (abs < 0) abs = -abs; if (abs > largest) { largest = abs; largestRow = i; } } if (largest < 1e-14) return false; if (largestRow !== j) { const t = a[j]; a[j] = a[largestRow]; a[largestRow] = t; } ipvt[j] = largestRow; if (j < n - 1) { const pinv = 1 / a[j][j]; for (let i = j + 1; i < n; i++) a[i][j] *= pinv; } } return true; };
    const luS = function (a, n, ipvt, b) { for (let i = 0; i < n; i++) { const row = ipvt[i]; if (row !== i) { const s = b[row]; b[row] = b[i]; b[i] = s; } let sum = b[i]; for (let j = 0; j < i; j++) sum -= a[i][j] * b[j]; b[i] = sum; } for (let i = n - 1; i >= 0; i--) { let sum = b[i]; for (let j = i + 1; j < n; j++) sum -= a[i][j] * b[j]; b[i] = sum / a[i][i]; } };
    onmessage = (e) => { const d = e.data;
      try {
        if (d.t === 'init') {
          const n = d.dn.n;
          if (d.kind === 'wasm') {
            const inst = new WebAssembly.Instance(new WebAssembly.Module(d.bytes), { env: { js_exp: Math.exp, js_log: Math.log } });
            const X = inst.exports, F64 = new Float64Array(X.memory.buffer), I32 = new Int32Array(X.memory.buffer);
            let brk = (X.__heap_base.value + 15) & ~15; const alloc = (b) => { const p = brk; brk = (brk + b + 15) & ~15; return p; };
            const pa = alloc(n * n * 8), pa0 = alloc(n * n * 8), pb = alloc(n * 8), pb0 = alloc(n * 8), pip = alloc(n * 4), prow = alloc(n * 4);
            F64.set(d.dn.a, pa0 >> 3); F64.set(d.dn.b, pb0 >> 3); for (let i = 0; i < n; i++) I32[(prow >> 2) + i] = pa + i * n * 8;
            op = () => X.dense_op(n, prow, pa0, pb, pb0, pip); probe = () => F64[pb >> 3];
          } else {
            const a = [], a0 = [], b = new Array(n).fill(0), b0 = d.dn.b.slice(), ip = new Array(n).fill(0);
            for (let i = 0; i < n; i++) { a0.push(d.dn.a.slice(i * n, i * n + n)); a.push(new Array(n).fill(0)); }
            op = () => { for (let i = 0; i < n; i++) { const dd = a[i], s0 = a0[i]; for (let j = 0; j < n; j++) dd[j] = s0[j]; } for (let i = 0; i < n; i++) b[i] = b0[i]; const ok = luF(a, n, ip); if (ok) luS(a, n, ip, b); return ok ? 1 : 0; };
            probe = () => b[0];
          }
          for (let i = 0; i < 4000; i++) op();
          postMessage({ t: 'ready' });
        } else if (d.t === 'go') {
          const t0 = performance.now(), w0 = Date.now(); let ok = 0; for (let i = 0; i < d.N; i++) ok += op();
          postMessage({ t: 'done', ms: performance.now() - t0, dateMs: Date.now() - w0, ok, x0: probe() });
        } else if (d.t === 'shared') {
          const r = { t: 'shared', isMemory: d.mem instanceof WebAssembly.Memory, sab: typeof SharedArrayBuffer !== 'undefined' && d.mem.buffer instanceof SharedArrayBuffer };
          const v = new Int32Array(d.mem.buffer); r.atomicsAdd = Atomics.add(v, 0, 5); r.after = Atomics.load(v, 0);
          postMessage(r);
        } else if (d.t === 'facts') {
          postMessage({ t: 'facts', sab: typeof SharedArrayBuffer, coi: self.crossOriginIsolated, hc: navigator.hardwareConcurrency, wasm: typeof WebAssembly, nestedWorker: typeof Worker, atomicsWait: typeof Atomics !== 'undefined' && typeof Atomics.wait });
        }
      } catch (err) { postMessage({ t: 'err', m: String(err && err.message || err) }); }
    };`)};
  const mkWorker = () => new Worker(URL.createObjectURL(new Blob([workerSrc], { type: 'text/javascript' })));
  const ask = (w, msg, want, ms) => new Promise((res) => { const to = setTimeout(() => res({ t: 'timeout' }), ms || 20000); w.onmessage = (e) => { if (e.data.t === want || e.data.t === 'err') { clearTimeout(to); res(e.data); } }; w.onerror = (e) => { clearTimeout(to); res({ t: 'err', m: 'worker error: ' + (e.message || e.type) }); }; w.postMessage(msg); });
  window.__m5 = {
    async facts() {
      const f = { origin: location.origin, ua: navigator.userAgent, SharedArrayBuffer: typeof SharedArrayBuffer, crossOriginIsolated: self.crossOriginIsolated, Worker: typeof Worker, hardwareConcurrency: navigator.hardwareConcurrency, WebAssembly: typeof WebAssembly, AtomicsWaitAsync: typeof Atomics !== 'undefined' && typeof Atomics.waitAsync };
      try { const m = new WebAssembly.Memory({ initial: 1, maximum: 4, shared: true }); f.sharedMemoryCreate = 'ok'; f.sharedMemoryBuffer = Object.prototype.toString.call(m.buffer); f._mem = m; } catch (e) { f.sharedMemoryCreate = 'throws: ' + e.message; }
      try { new WebAssembly.Module(WASM); f.wasmCompileOnMain = 'ok'; } catch (e) { f.wasmCompileOnMain = 'throws: ' + e.message; }
      let w; try { w = mkWorker(); f.blobWorker = 'created'; } catch (e) { f.blobWorker = 'throws: ' + e.message; return f; }
      f.workerFacts = await ask(w, { t: 'facts' }, 'facts', 8000);
      f.workerWasmFromBytes = await ask(w, { t: 'init', kind: 'wasm', bytes: WASM, dn: DN }, 'ready', 20000);
      if (f._mem) { try { new Int32Array(f._mem.buffer)[0] = 37; f.sharedMemoryPost = await ask(w, { t: 'shared', mem: f._mem }, 'shared', 8000); f.sharedSeenByMain = new Int32Array(f._mem.buffer)[0]; } catch (e) { f.sharedMemoryPost = 'throws: ' + e.message; } }
      delete f._mem; w.terminate();
      // timer resolution of the page
      { let a = performance.now(), b = a, n = 0; const deltas = []; while (deltas.length < 5 && n < 5e7) { b = performance.now(); if (b !== a) { deltas.push(+(b - a).toFixed(4)); a = b; } n++; } f.perfNowSteps = deltas; }
      return f;
    },
    async scale(kind, K, N) {
      const ws = []; for (let i = 0; i < K; i++) ws.push(mkWorker());
      const ready = await Promise.all(ws.map((w) => ask(w, { t: 'init', kind, bytes: WASM, dn: DN }, 'ready', 60000)));
      if (ready.some((r) => r.t !== 'ready')) { ws.forEach((w) => w.terminate()); return { kind, K, error: JSON.stringify(ready) }; }
      const t0 = performance.now(), d0 = Date.now();
      const done = await Promise.all(ws.map((w) => ask(w, { t: 'go', N }, 'done', 120000)));
      const wall = performance.now() - t0, wallDate = Date.now() - d0;
      ws.forEach((w) => w.terminate());
      return { kind, K, N, wallMs: Math.round(wall), wallDateMs: wallDate, workerMs: done.map((d) => Math.round(d.ms)), opsPerSec: Math.round(K * N / (wall / 1000)), x0: done.map((d) => d.x0), ok: done.every((d) => d.ok === N) };
    },
  };
  return 'installed';
})()`;

async function measure(ev, label, { scale = true } = {}) {
  const rec = { label };
  rec.install = await ev(PAGE);
  rec.facts = await ev('window.__m5.facts()', 60000);
  console.log(label, 'facts', JSON.stringify(rec.facts));
  if (scale) {
    rec.scale = [];
    for (const [kind, N] of [['wasm', 30000], ['js', 14000]]) for (const K of [1, 2, 3, 4]) {
      const r = await ev(`window.__m5.scale(${JSON.stringify(kind)}, ${K}, ${N})`, 120000);
      rec.scale.push(r); console.log(label, JSON.stringify(r));
    }
  }
  return rec;
}

const results = [];
const save = () => fs.writeFileSync(path.join(OUT, 'results_m5.json'), JSON.stringify(results, null, 1));

// ---- two static servers: plain, and with the cross-origin isolation headers
const serve = async (isolated) => {
  const port = await freePort();
  const srv = http.createServer((q, s) => {
    const h = { 'content-type': 'text/html; charset=utf-8', 'cache-control': 'no-store' };
    if (isolated) { h['Cross-Origin-Opener-Policy'] = 'same-origin'; h['Cross-Origin-Embedder-Policy'] = 'require-corp'; }
    s.writeHead(200, h); s.end('<!doctype html><title>m5</title><body>m5</body>');
  });
  await new Promise((r) => srv.listen(port, '127.0.0.1', r));
  return { url: `http://127.0.0.1:${port}/`, srv };
};
const plain = await serve(false), iso = await serve(true);

class CDP {
  constructor(u) { this.ws = new WebSocket(u); this.id = 0; this.p = new Map(); this.ws.onmessage = (e) => { const m = JSON.parse(e.data); if (m.id && this.p.has(m.id)) { const { res, rej } = this.p.get(m.id); this.p.delete(m.id); m.error ? rej(new Error(m.error.message)) : res(m.result); } }; }
  open() { return new Promise((r, j) => { this.ws.onopen = r; this.ws.onerror = j; }); }
  send(method, params = {}) { const id = ++this.id; return new Promise((res, rej) => { this.p.set(id, { res, rej }); this.ws.send(JSON.stringify({ id, method, params })); }); }
}
async function waitFor(fn, ms, what) { const t0 = Date.now(); while (Date.now() - t0 < ms) { try { const v = await fn(); if (v) return v; } catch { } await sleep(200); } throw new Error('timeout ' + what); }

try {
  if (TARGETS.includes('chromium')) {
    const cdpPort = await freePort(); const prof = path.join(OUT, 'tmp', 'chrome-profile'); fs.mkdirSync(prof, { recursive: true });
    const c = spawn('/usr/bin/chromium', ['--headless=new', `--remote-debugging-port=${cdpPort}`, '--remote-debugging-address=127.0.0.1', `--user-data-dir=${prof}`, `--disk-cache-dir=${path.join(OUT, 'tmp', 'cache')}`, '--no-first-run', '--disable-gpu', '--disable-extensions', 'about:blank'], { detached: true, stdio: 'ignore' });
    started.push(['chromium', c.pid]);
    await waitFor(async () => (await fetch(`http://127.0.0.1:${cdpPort}/json/version`)).ok, 20000, 'cdp');
    const page = (await (await fetch(`http://127.0.0.1:${cdpPort}/json/list`)).json()).find((t) => t.type === 'page');
    const cdp = new CDP(page.webSocketDebuggerUrl); await cdp.open(); await cdp.send('Runtime.enable'); await cdp.send('Page.enable');
    const ev = async (expr) => { const r = await cdp.send('Runtime.evaluate', { expression: expr, awaitPromise: true, returnByValue: true }); if (r.exceptionDetails) throw new Error(JSON.stringify(r.exceptionDetails).slice(0, 500)); return r.result.value; };
    for (const [label, url, scale] of [['chromium plain', plain.url, true], ['chromium isolated', iso.url, false]]) {
      await cdp.send('Page.navigate', { url }); await sleep(800);
      results.push(await measure(ev, label, { scale })); save();
    }
    kill(c.pid); await sleep(1500); kill9(c.pid);
  }
  if (TARGETS.includes('webkit') || TARGETS.includes('shell')) {
    const L = await import(path.join(PROJECT, 'tests/shell/launch.mjs'));
    const W = await import(path.join(PROJECT, 'tests/shell/webdriver.mjs'));
    const DISPLAY = await L.ensureDisplay();
    console.log('display', DISPLAY);
    if (TARGETS.includes('webkit')) {
      const home = path.join(OUT, 'tmp', 'wk-home'); const P = L.placesOf(home);
      for (const d of [P.config, P.cache, P.data, P.tmp]) fs.mkdirSync(d, { recursive: true }); fs.mkdirSync(P.run, { recursive: true, mode: 0o700 });
      const env = { ...process.env }; for (const k of ['WAYLAND_DISPLAY', 'DBUS_SESSION_BUS_ADDRESS', 'XDG_CURRENT_DESKTOP']) delete env[k];
      Object.assign(env, { HOME: home, XDG_CONFIG_HOME: P.config, XDG_CACHE_HOME: P.cache, XDG_DATA_HOME: P.data, XDG_RUNTIME_DIR: P.run, TMPDIR: P.tmp, DISPLAY, GDK_BACKEND: 'x11' });
      const port = await freePort();
      const drv = spawn('dbus-run-session', ['--', 'WebKitWebDriver', `--port=${port}`], { env, detached: true, stdio: 'ignore', cwd: home });
      started.push(['webkit driver group', drv.pid]);
      const base = 'http://127.0.0.1:' + port; await W.driverUp(base);
      const s = await W.openSession(base, { browserName: 'MiniBrowser', 'webkitgtk:browserOptions': { binary: '/usr/lib/webkit2gtk-4.1/MiniBrowser', args: ['--automation'] } }, { scriptTimeoutMs: 120000 });
      const nav = async (url) => { const r = await fetch(`${base}/session/${s.id}/url`, { method: 'POST', headers: { 'content-type': 'application/json' }, body: JSON.stringify({ url }) }); await r.json(); };
      for (const [label, url, scale] of [['webkit MiniBrowser plain', plain.url, true], ['webkit MiniBrowser isolated', iso.url, true]]) {
        await nav(url); await sleep(800);
        try { results.push(await measure((e, t) => s.ev(e, t), label, { scale })); } catch (e) { results.push({ label, error: String(e.message) }); console.log(label, 'ERROR', e.message); }
        save();
      }
      try { await fetch(`${base}/session/${s.id}`, { method: 'DELETE' }); } catch { }
      kill(drv.pid); await sleep(1500); kill9(drv.pid);
    }
    if (TARGETS.includes('shell')) {
      const h = await L.launchCore('m5-shell');
      started.push(['shell handle', h.pid || 0]);
      try {
        const rec = await measure((e, t) => h.ev(e, t), 'tauri shell (tauri://localhost)', { scale: true });
        // M4: the round trip of one invoke, awaited one after another
        rec.invoke = await h.ev(`(async function () {
          const inv = window.__TAURI__.core.invoke; const out = {};
          const big = []; for (let i = 0; i < 1000; i++) big.push(i * 1.000001 + 0.5);
          const time = async (name, args, n) => { let okN = 0, errN = 0, last = null; for (let i = 0; i < 50; i++) { try { await inv('shell', args); } catch (e) { } }
            const t0 = performance.now(); for (let i = 0; i < n; i++) { try { last = await inv('shell', args); okN++; } catch (e) { errN++; last = String(e && e.message || e); } }
            out[name] = { n, usPerCall: +((performance.now() - t0) * 1000 / n).toFixed(1), okN, errN, last: JSON.stringify(last).slice(0, 160) }; };
          await time('hello', { op: 'app.hello', args: {} }, 2000);
          await time('hello_1000_doubles_in', { op: 'app.hello', args: { x: big } }, 1000);
          { const t0 = performance.now(); const n = 2000; await Promise.all(Array.from({ length: n }, () => inv('shell', { op: 'app.hello', args: {} }).catch(() => null))); out.hello_parallel = { n, usPerCall: +((performance.now() - t0) * 1000 / n).toFixed(1) }; }
          { const t0 = performance.now(); const n = 20000; for (let i = 0; i < n; i++) await null; out.awaitOnly = { n, usPerCall: +((performance.now() - t0) * 1000 / n).toFixed(2) }; }
          return out; })()`, 120000);
        console.log('invoke', JSON.stringify(rec.invoke));
        results.push(rec); save();
      } finally { await h.kill(); }
    }
    await L.stopAll();
  }
} catch (e) { console.error('FAILED', e); results.push({ error: String(e && e.stack || e) }); save(); }
plain.srv.close(); iso.srv.close();
for (const [, pid] of started) kill9(pid);
await sleep(500);
fs.rmSync(path.join(OUT, 'tmp'), { recursive: true, force: true });
fs.rmSync(path.join(OUT, 'run'), { recursive: true, force: true });
console.log('started', JSON.stringify(started));
process.exit(0);
