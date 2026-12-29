import { spawn } from 'node:child_process';
import fs from 'node:fs'; import path from 'node:path';
const [bin, dir] = process.argv.slice(2);
const PORT = 7343, base = `http://127.0.0.1:${PORT}`;
const sleep = ms => new Promise(r => setTimeout(r, ms));
const home = path.join(dir, 'home2');
fs.rmSync(home, { recursive: true, force: true });
const env = { ...process.env, PROTO_PORT: String(PORT), PROTO_OUT: dir, PROTO_INIT: path.join(dir, 'init.js'),
  XDG_DATA_HOME: path.join(home, 'data'), XDG_CACHE_HOME: path.join(home, 'cache') };
fs.mkdirSync(env.XDG_DATA_HOME, { recursive: true }); fs.mkdirSync(env.XDG_CACHE_HOME, { recursive: true });
let app;
const start = () => { app = spawn(bin, [], { env, stdio: 'ignore' }); };
async function ev(code) {
  const r = await fetch(base + '/api/page', { method: 'POST', headers: { 'content-type': 'application/json' }, body: JSON.stringify({ window: 'main', method: '__eval', args: [code] }) });
  if (!r.ok) throw new Error('relay ' + r.status + ' ' + await r.text());
  const j = await r.json(); if (j.error) throw new Error(j.error); return j.ok;
}
async function ready() { for (let i = 0; ; i++) { try { if (await ev("typeof CircuitJS1Agent === 'object' && !!window.CircuitJS1 && !!window.__p1") === true) return; } catch (e) {} if (i > 80) throw new Error('page not ready'); await sleep(500); } }
const out = {};
try {
  start(); await ready(); await sleep(1500);
  out.load1 = await ev('window.__p1');
  await ev("setTimeout(function () { location.reload(); }, 200); 1"); await sleep(1500); await ready(); await sleep(1000);
  out.reload = await ev('window.__p1');
  out.pageSees = await ev("({ start: localStorage.getItem('p1_start'), count: localStorage.getItem('p1_count'), keys: Object.keys(localStorage) })");
  out.raf = await ev("new Promise(function (r) { var n = 0, t0 = performance.now(), done = false; function f() { n++; if (performance.now() - t0 < 2000) requestAnimationFrame(f); else if (!done) { done = true; r(n); } } requestAnimationFrame(f); setTimeout(function () { if (!done) { done = true; r(n); } }, 2500); })");
  // measurement 3: the limit of the store
  out.limit = await ev(`(function () {
    var res = { single: [], total: null }; var keep = {}; for (var i = 0; i < localStorage.length; i++) { var k = localStorage.key(i); keep[k] = localStorage.getItem(k); }
    function tryOne(n) { try { localStorage.setItem('p1_big', new Array(n + 1).join('x')); var ok = localStorage.getItem('p1_big').length === n; localStorage.removeItem('p1_big'); return ok ? 'ok' : 'short'; } catch (e) { try { localStorage.removeItem('p1_big'); } catch (e2) {} return e.name + ': ' + e.message; } }
    [1e6, 2e6, 2.5e6, 3e6, 4e6, 5e6, 6e6, 8e6, 10e6].forEach(function (n) { res.single.push([n, tryOne(n)]); });
    // largest single item, to 10 000 characters
    var lo = 0, hi = 10e6; if (tryOne(hi) === 'ok') lo = hi; else while (hi - lo > 50000) { var mid = Math.floor((lo + hi) / 2); if (tryOne(mid) === 'ok') lo = mid; else hi = mid; }
    res.maxSingle = lo;
    // total over items of 250 000 characters, then of 10 000
    var chunk = new Array(250001).join('y'), small = new Array(10001).join('z'), n = 0, m = 0, err = null;
    try { for (; n < 60; n++) localStorage.setItem('p1_t' + n, chunk); } catch (e) { err = e.name + ': ' + e.message; }
    try { for (; m < 30; m++) localStorage.setItem('p1_s' + m, small); } catch (e) { err = err || (e.name + ': ' + e.message); }
    res.total = { chunks: n, smalls: m, chars: n * 250000 + m * 10000, error: err };
    for (var i = 0; i < n; i++) localStorage.removeItem('p1_t' + i); for (var j = 0; j < m; j++) localStorage.removeItem('p1_s' + j);
    res.keysLeft = Object.keys(localStorage); return res; })()`);
  // non-ASCII characters: does the limit count characters or bytes?
  out.limitWide = await ev(`(function () { function tryOne(n) { try { localStorage.setItem('p1_w', new Array(n + 1).join('\\u0416')); localStorage.removeItem('p1_w'); return true; } catch (e) { try { localStorage.removeItem('p1_w'); } catch (e2) {} return false; } }
    var lo = 0, hi = 10e6; if (tryOne(hi)) return hi; while (hi - lo > 50000) { var mid = Math.floor((lo + hi) / 2); if (tryOne(mid)) lo = mid; else hi = mid; } return lo; })()`);
  await sleep(2500); app.kill(); await sleep(1500);
  start(); await ready(); await sleep(1000);
  out.restart = await ev('window.__p1');
} catch (e) { out.error = String(e && e.stack || e); }
finally { if (app) app.kill(); fs.writeFileSync(path.join(dir, 'm23.json'), JSON.stringify(out, null, 1)); }
console.log(JSON.stringify(out, null, 1));
process.exit(0);
