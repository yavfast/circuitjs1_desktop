// Makes the three old stores of src-tauri/tests/fixtures/ (SP_DSH_05_01 `readOldProfile`):
// the NW.js application writes them on a scratch profile, and its page tells what it sees.
// Synthetic keys only: the profile is new, so no data of a user enters the repository.
//
//   NW_BIN=<the nw program> NW_SITE=<its application folder> env -u WAYLAND_DISPLAY xvfb-run -a \
//     node src-tauri/tests/fixtures/make-old-stores.mjs <scratch dir>
//
// needs an NW.js runtime and a folder of the application as NW.js ran it (a release of the
// project up to 1.3.2): the repository holds neither. It replaces
// old-store-log, old-store-rewritten and old-store-table with their .json files.
import { spawn } from 'node:child_process';
import fs from 'node:fs';
import path from 'node:path';
import { fileURLToPath } from 'node:url';

const HERE = path.dirname(fileURLToPath(import.meta.url));
const SITE = process.env.NW_SITE;
const scratch = process.argv[2];
if (!scratch) throw new Error('usage: make-old-stores.mjs <scratch dir>');
fs.rmSync(scratch, { recursive: true, force: true });
const home = path.join(scratch, 'home');
const profile = path.join(scratch, 'profile');
fs.mkdirSync(path.join(home, '.run'), { recursive: true, mode: 0o700 });
const NW = process.env.NW_BIN;
if (!NW || !SITE) throw new Error('NW_BIN and NW_SITE name the NW.js program and the folder of the old application');
const PORT = 9391;
const sleep = (ms) => new Promise((r) => setTimeout(r, ms));
// the engine commits the page's storage some seconds after a write
const COMMIT_MS = 9000;

const env = { ...process.env, HOME: home, XDG_CONFIG_HOME: path.join(home, '.config'), XDG_CACHE_HOME: path.join(home, '.cache'), XDG_DATA_HOME: path.join(home, '.local/share'), XDG_RUNTIME_DIR: path.join(home, '.run'), DBUS_SESSION_BUS_ADDRESS: 'disabled:' };
delete env.WAYLAND_DISPLAY;

function cdp(wsUrl) {
  const ws = new WebSocket(wsUrl);
  let id = 0;
  const wait = new Map();
  ws.onmessage = (m) => { const d = JSON.parse(m.data); if (d.id && wait.has(d.id)) { wait.get(d.id)(d); wait.delete(d.id); } };
  const open = new Promise((r, j) => { ws.onopen = r; ws.onerror = j; });
  return { open, send: (method, params = {}) => new Promise((r) => { const n = ++id; wait.set(n, r); ws.send(JSON.stringify({ id: n, method, params })); }) };
}

const DUMP = '(() => { const o = {}; for (let i = 0; i < localStorage.length; i++) { const k = localStorage.key(i); o[k] = localStorage.getItem(k); } return JSON.stringify({ origin: location.origin, items: o }); })()';

/** One run of the application on the profile: each step is evaluated in the page, then committed. */
async function run(steps) {
  const nw = spawn(NW, [`--remote-debugging-port=${PORT}`, `--user-data-dir=${profile}`, SITE], { env, stdio: 'ignore' });
  const exited = new Promise((r) => nw.on('exit', r));
  try {
    let target;
    for (let i = 0; i < 80 && !target; i++) {
      try {
        const list = await (await fetch(`http://127.0.0.1:${PORT}/json`)).json();
        target = list.find((x) => x.type === 'page' && /circuitjs\.html/.test(x.url));
      } catch (e) { /* not up yet */ }
      if (!target) await sleep(500);
    }
    if (!target) throw new Error('no page of the application');
    const page = cdp(target.webSocketDebuggerUrl);
    await page.open;
    const evaluate = async (expression) => {
      const r = await page.send('Runtime.evaluate', { expression, returnByValue: true, awaitPromise: true });
      if (r.result.exceptionDetails) throw new Error(JSON.stringify(r.result.exceptionDetails).slice(0, 400));
      return r.result.result.value;
    };
    await sleep(4000); // the page writes what it writes at its start
    for (const step of steps) {
      await evaluate(`(() => { ${step}; return 'ok'; })()`);
      await sleep(COMMIT_MS);
    }
    const seen = await evaluate(DUMP);
    const browser = cdp((await (await fetch(`http://127.0.0.1:${PORT}/json/version`)).json()).webSocketDebuggerUrl);
    await browser.open;
    browser.send('Browser.close');
    await Promise.race([exited, sleep(15000)]);
    return seen;
  } finally {
    nw.kill('SIGKILL');
  }
}

/** Copies the store's own files (not its lock and its text logs) and what the page saw. */
function keep(name, seen) {
  const from = path.join(profile, 'Default/Local Storage/leveldb');
  const to = path.join(HERE, name);
  fs.rmSync(to, { recursive: true, force: true });
  fs.mkdirSync(to);
  let size = 0;
  for (const file of fs.readdirSync(from)) {
    if (!/^(CURRENT|MANIFEST-\d+|\d+\.(log|ldb))$/.test(file)) continue;
    fs.copyFileSync(path.join(from, file), path.join(to, file));
    size += fs.statSync(path.join(to, file)).size;
  }
  fs.writeFileSync(path.join(HERE, `${name}.json`), JSON.stringify(JSON.parse(seen), null, 1) + '\n');
  const json = fs.statSync(path.join(HERE, `${name}.json`)).size;
  console.log(`${name}: ${fs.readdirSync(to).join(' ')} — ${size} bytes, page view ${json} bytes, ${Object.keys(JSON.parse(seen).items).length} keys`);
  return size + json;
}

const RANDOM = "let seed = 12345; const rnd = () => (seed = (seed * 1103515245 + 12345) & 0x7fffffff); const text = (n) => { let s = ''; while (s.length < n) s += rnd().toString(36); return s.slice(0, n); }";
let total = 0;

// 1. a log only: strings of each stored form
total += keep('old-store-log', await run([`
  localStorage.setItem('trial.latin', 'plain ascii value');
  localStorage.setItem('trial.cyr', 'Коливальний контур — ґ є ї');
  localStorage.setItem('trial.astral', 'bolt \\u26A1 plug \\uD83D\\uDD0C');
  localStorage.setItem('trial.empty', '');
  localStorage.setItem('ключ з пробілами', 'значення');
  localStorage.setItem('trial.latin1', 'caf\\u00E9 \\u00B5F \\u00B1 5%');
  localStorage.setItem('trial.lines', 'R 100 200 300 200 0 1000\\nw 300 200 400 200 0\\n');
`]));

// 2. a larger log of a second run, with a rewritten and a removed key
total += keep('old-store-rewritten', await run([`
  ${RANDOM};
  for (let n = 0; n < 6; n++) localStorage.setItem('trial.random.' + n, text(9000));
  localStorage.setItem('trial.random.cyr', 'опір '.repeat(1500));
  localStorage.setItem('trial.latin', 'rewritten in the second run');
  localStorage.removeItem('trial.cyr');
`]));

// 3. a table file: more than the store's write buffer of text that packs well, so that the
//    next write moves it from the log into a table; then the filler is removed, one key
//    that lies in the table is rewritten and one is removed
total += keep('old-store-table', await run([`
  localStorage.setItem('table.kept', 'a value that lies in the table file only');
  localStorage.setItem('table.rewritten', 'the first value');
  localStorage.setItem('table.removed', 'gone after the table was written');
  localStorage.setItem('table.cyr', 'значення у таблиці');
  for (let n = 0; n < 4; n++) localStorage.setItem('table.filler.' + n, 'R 100 200 300 200 0 1000\\n'.repeat(46000));
`, `
  for (let n = 0; n < 4; n++) localStorage.removeItem('table.filler.' + n);
  localStorage.setItem('table.rewritten', 'the second value');
  localStorage.removeItem('table.removed');
  localStorage.setItem('table.after', 'written after the table');
`]));

console.log(`total ${total} bytes (the budget is 500 000)`);
if (!fs.readdirSync(path.join(HERE, 'old-store-table')).some((f) => f.endsWith('.ldb'))) {
  console.error('FAILED: the third store has no table file');
  process.exitCode = 1;
}
if (total > 500000) {
  console.error('FAILED: the stores pass the budget');
  process.exitCode = 1;
}
