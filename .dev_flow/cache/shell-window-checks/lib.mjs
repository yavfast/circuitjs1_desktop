// Phase 4 window checks: a minimal W3C WebDriver client over WebKitWebDriver, and X helpers.
import { spawn, spawnSync } from 'node:child_process';
import fs from 'node:fs'; import path from 'node:path';
export const sleep = (ms) => new Promise((r) => setTimeout(r, ms));
export const BIN = process.env.CORE_BIN; // absolute path of src-tauri/target/debug/circuitjs1-desktop
if (!BIN) throw new Error('set CORE_BIN to the built core');
export const DIR = path.dirname(new URL(import.meta.url).pathname);
const children = new Set();
export function stopAll() { for (const c of children) { try { c.kill('SIGKILL'); } catch (e) {} } spawnSync('pkill', ['-KILL', '-f', 'target/debug/circuitjs1-desktop']); }
for (const sig of ['SIGINT', 'SIGTERM']) process.on(sig, () => { stopAll(); process.exit(130); });
export function sh(cmd, args) { const r = spawnSync(cmd, args, { encoding: 'utf8' }); return (r.stdout || '').trim(); }
export function xwins() {
  const ids = sh('xdotool', ['search', '--onlyvisible', '--name', '']).split('\n').filter(Boolean);
  return ids.map((id) => { const g = sh('xdotool', ['getwindowgeometry', '--shell', id]); const w = +(/WIDTH=(\d+)/.exec(g) || [])[1], h = +(/HEIGHT=(\d+)/.exec(g) || [])[1];
    return { id, name: sh('xdotool', ['getwindowname', id]), w, h }; }).filter((x) => x.w >= 200 && x.h >= 200 && x.name);
}
export function closeButton(id) { spawnSync('python3', [path.join(DIR, 'wmdel.py'), String(id)]); }
export function envOf(run, extra) {
  const home = path.join(run, 'home'); for (const d of ['data', 'config', 'cache']) fs.mkdirSync(path.join(home, d), { recursive: true });
  fs.mkdirSync(path.join(run, 'tmp'), { recursive: true });
  return { ...process.env, HOME: home, XDG_DATA_HOME: path.join(home, 'data'), XDG_CONFIG_HOME: path.join(home, 'config'), XDG_CACHE_HOME: path.join(home, 'cache'),
    TMPDIR: path.join(run, 'tmp'), TAURI_WEBVIEW_AUTOMATION: 'true', ...(extra || {}) };
}
export const coreLog = (run) => { try { return fs.readFileSync(path.join(run, 'tmp/circuit/logs/shell-core.log'), 'utf8'); } catch (e) { return ''; } };
export function start(run, args, extra) { // a plain start of the program (no WebDriver): {child, exit: Promise<{code, signal, err}>}
  const c = spawn(BIN, args || [], { env: envOf(run, extra), stdio: ['ignore', 'ignore', 'pipe'] }); children.add(c); let err = ''; c.stderr.on('data', (d) => { err += d; });
  return { child: c, exit: new Promise((resolve) => c.on('exit', (code, signal) => { children.delete(c); resolve({ code, signal, err: err.slice(-1200) }); })) };
}
export const within = (p, ms) => Promise.race([p, sleep(ms).then(() => 'still running after ' + ms + ' ms')]);
let nextPort = 4470;
export async function launch(run, extra, args) { // the program under WebDriver; the session is the page of its first window
  const port = nextPort++; const env = envOf(run, extra);
  const drv = spawn('WebKitWebDriver', ['--port=' + port], { env, stdio: 'ignore' }); children.add(drv);
  const base = 'http://127.0.0.1:' + port; let sid = null;
  const rq = async (method, p, body) => { const r = await fetch(base + p, { method, signal: AbortSignal.timeout(method === 'DELETE' ? 3000 : 70000), headers: { 'content-type': 'application/json' }, body: body === undefined ? undefined : JSON.stringify(body) });
    const j = await r.json(); if (j.value && j.value.error) { const e = new Error(j.value.error + ': ' + j.value.message); e.wd = j.value.error; throw e; } return j.value; };
  for (let i = 0; ; i++) { try { await fetch(base + '/status'); break; } catch (e) { if (i > 50) throw new Error('driver did not start'); await sleep(100); } }
  const v = await rq('POST', '/session', { capabilities: { alwaysMatch: { 'webkitgtk:browserOptions': { binary: BIN, args: args || [] }, unhandledPromptBehavior: 'ignore' } } });
  sid = v.sessionId; const S = '/session/' + sid;
  await rq('POST', S + '/timeouts', { script: 60000 });
  const h = { run, port,
    ev: (expr) => rq('POST', S + '/execute/sync', { script: 'return (' + expr + ');', args: [] }),
    evA: async (expr) => { const r = await rq('POST', S + '/execute/async', { script: 'var cb = arguments[arguments.length - 1]; try { Promise.resolve(' + expr + ').then(function (v) { cb({ ok: v === undefined ? null : v }); }, function (e) { cb({ err: { code: e && e.code, message: String(e && e.message || e) } }); }); } catch (e) { cb({ err: { message: "threw " + e } }); }', args: [] }); return r; },
    alertText: async () => { try { return await rq('GET', S + '/alert/text'); } catch (e) { return null; } },
    acceptAlert: async () => { try { await rq('POST', S + '/alert/accept', {}); return true; } catch (e) { return false; } },
    click: async (css) => { const el = await rq('POST', S + '/element', { using: 'css selector', value: css }); const id = Object.values(el)[0]; await rq('POST', S + '/element/' + id + '/click', {}); },
    ready: async () => { for (let i = 0; ; i++) { try { if (await h.ev("typeof CircuitJS1 === 'object' && typeof CircuitJS1.getElementCount === 'function' && typeof CircuitJS1Agent === 'object' && !!window.CircuitShell") === true) return; } catch (e) { if (i > 60) throw e; } if (i > 60) throw new Error('page not ready'); await sleep(500); } },
    key: (k) => rq('POST', S + '/actions', { actions: [{ type: 'key', id: 'k', actions: [{ type: 'keyDown', value: k }, { type: 'keyUp', value: k }] }] }),
    keys: (mod, key) => rq('POST', S + '/actions', { actions: [{ type: 'key', id: 'k', actions: [{ type: 'keyDown', value: mod }, { type: 'keyDown', value: key }, { type: 'keyUp', value: key }, { type: 'keyUp', value: mod }] }] }),
    docs: async () => JSON.parse(await h.ev("CircuitJS1Agent.call('listDocuments', '{}')")).data.documents,
    dialogs: () => h.ev("Array.from(document.querySelectorAll('.gwt-DialogBox')).filter(function (d) { return d.offsetWidth > 0; }).map(function (d) { return d.innerText.replace(/\\s+/g, ' ').slice(0, 160); })"),
    press: (text) => h.ev("(function () { var b = Array.from(document.querySelectorAll('.gwt-DialogBox button, .gwt-DialogBox .gwt-Button')).filter(function (x) { return " + JSON.stringify(text) + ".indexOf(x.innerText.trim()) >= 0; }); if (b.length) b[0].click(); return b.length; })()"),
    look: async () => { const docs = await h.docs(); const m = /^r \S+ \S+ \S+ \S+ \S+ (\S+)/m.exec(await h.ev('CircuitJS1.exportCircuit()')); return { tabs: docs.length, ohms: m && +m[1] }; },
    alive: () => sh('pgrep', ['-f', 'target/debug/circuitjs1-desktop']).split('\n').filter(Boolean).length,
    quit: async () => { try { await rq('DELETE', S); } catch (e) {} await sleep(300); try { drv.kill('SIGKILL'); } catch (e) {} children.delete(drv); spawnSync('pkill', ['-KILL', '-f', 'target/debug/circuitjs1-desktop']); await sleep(300); },
    log: () => coreLog(run) };
  return h;
}
export function saver(file) { const out = {}; return { out, put: (k, v) => { out[k] = v; fs.writeFileSync(file, JSON.stringify(out, null, 1)); console.log(k + ': ' + JSON.stringify(v).slice(0, 700)); } }; }
export const fresh = (name) => { const run = path.join(DIR, 'run-' + name); fs.rmSync(run, { recursive: true, force: true }); fs.mkdirSync(run, { recursive: true }); return run; };
