// Ground truth for the DEC_08 trial: what the page of the NW.js application sees in localStorage.
// Usage: node gt.mjs <nw binary> <site dir> <user data dir (a COPY of the profile)> <out dir> [fill]
// With "fill" it also writes trial keys (several megabytes) so that the store gets table files.
import { spawn } from 'node:child_process';
import fs from 'node:fs';
import path from 'node:path';

const [nwBin, siteDir, udd, outDir, fill] = process.argv.slice(2);
const port = 9377;
const home = path.join(outDir, 'home');
fs.mkdirSync(home, { recursive: true });
const env = { ...process.env, HOME: home, XDG_CONFIG_HOME: path.join(home, '.config'), XDG_CACHE_HOME: path.join(home, '.cache'), XDG_DATA_HOME: path.join(home, '.local/share') };
delete env.WAYLAND_DISPLAY;
const nw = spawn(nwBin, [`--remote-debugging-port=${port}`, `--user-data-dir=${udd}`, siteDir], { env, stdio: 'ignore' });
const exited = new Promise((r) => nw.on('exit', r));
const sleep = (ms) => new Promise((r) => setTimeout(r, ms));

async function pageTarget() {
  for (let i = 0; i < 60; i++) {
    try {
      const list = await (await fetch(`http://127.0.0.1:${port}/json`)).json();
      const t = list.find((x) => x.type === 'page' && /circuitjs\.html/.test(x.url));
      if (t) return t;
    } catch (e) { /* not up yet */ }
    await sleep(500);
  }
  throw new Error('no page target');
}

function cdp(wsUrl) {
  const ws = new WebSocket(wsUrl);
  let id = 0;
  const wait = new Map();
  ws.onmessage = (m) => { const d = JSON.parse(m.data); if (d.id && wait.has(d.id)) { wait.get(d.id)(d); wait.delete(d.id); } };
  const open = new Promise((r, j) => { ws.onopen = r; ws.onerror = j; });
  return { open, send: (method, params = {}) => new Promise((r) => { const n = ++id; wait.set(n, r); ws.send(JSON.stringify({ id: n, method, params })); }), close: () => ws.close() };
}

const evaluate = async (c, expression) => {
  const r = await c.send('Runtime.evaluate', { expression, returnByValue: true, awaitPromise: true });
  if (r.result.exceptionDetails) throw new Error(JSON.stringify(r.result.exceptionDetails).slice(0, 400));
  return r.result.result.value;
};
const DUMP = '(() => { const o = {}; for (let i = 0; i < localStorage.length; i++) { const k = localStorage.key(i); o[k] = localStorage.getItem(k); } return JSON.stringify({ origin: location.origin, items: o }); })()';

try {
  const t = await pageTarget();
  const c = cdp(t.webSocketDebuggerUrl);
  await c.open;
  await sleep(4000); // let the page start and write what it writes at start
  fs.writeFileSync(path.join(outDir, 'gt_before.json'), await evaluate(c, DUMP));
  if (fill === 'fill2') {
    await evaluate(c, `(() => { let seed = 777; const rnd = () => (seed = (seed * 1103515245 + 12345) & 0x7fffffff); for (let n = 0; n < 10; n++) { let s = ''; while (s.length < 150000) s += rnd().toString(36); localStorage.setItem('trial.more.' + n, s); } localStorage.removeItem('trial.big.3'); localStorage.setItem('trial.latin', 'rewritten'); return 'ok'; })()`);
    await sleep(9000);
  } else if (fill) {
    await evaluate(c, `(() => {
      localStorage.setItem('trial.latin', 'plain ascii value');
      localStorage.setItem('trial.cyr', 'Коливальний контур — ґ є ї');
      localStorage.setItem('trial.astral', 'bolt \\u26A1 plug \\uD83D\\uDD0C');
      localStorage.setItem('trial.empty', '');
      localStorage.setItem('ключ з пробілами', 'значення');
      localStorage.setItem('trial.latin1', 'caf\\u00E9 \\u00B5F \\u00B1 5%');
      localStorage.setItem('trial.removed', 'gone'); localStorage.removeItem('trial.removed');
      let seed = 12345; const rnd = () => (seed = (seed * 1103515245 + 12345) & 0x7fffffff);
      for (let n = 0; n < 18; n++) { let s = ''; while (s.length < 150000) s += rnd().toString(36); localStorage.setItem('trial.big.' + n, s); }
      localStorage.setItem('trial.repeat', 'R 100 200 300 200 0 1000\\n'.repeat(8000));
      localStorage.setItem('trial.big.cyr', 'опір '.repeat(40000));
      return 'ok';
    })()`);
    await sleep(9000); // the engine commits local storage some seconds after a write
  }
  fs.writeFileSync(path.join(outDir, 'gt_after.json'), await evaluate(c, DUMP));
  const b = cdp((await (await fetch(`http://127.0.0.1:${port}/json/version`)).json()).webSocketDebuggerUrl);
  await b.open;
  b.send('Browser.close');
  await Promise.race([exited, sleep(15000)]);
  console.log('ground truth written');
} catch (e) {
  console.error('FAILED', e.message);
  process.exitCode = 1;
} finally {
  if (nw.exitCode === null) { nw.kill('SIGTERM'); await Promise.race([exited, sleep(5000)]); }
}
