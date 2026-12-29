// Phase 1, measurement 1: the pace of an agent run with the window visible,
// minimised, covered and on another virtual desktop.
import { spawn, execFileSync } from 'node:child_process';
import fs from 'node:fs'; import path from 'node:path';
const [bin, dir, outName = 'hidden.json', extraEnv = ''] = process.argv.slice(2);
const PORT = 7342, base = `http://127.0.0.1:${PORT}`;
const sleep = ms => new Promise(r => setTimeout(r, ms));
const env = { ...process.env, PROTO_PORT: String(PORT), PROTO_OUT: dir,
  XDG_DATA_HOME: path.join(dir, 'home/data'), XDG_CACHE_HOME: path.join(dir, 'home/cache') };
for (const kv of extraEnv.split(',').filter(Boolean)) { const i = kv.indexOf('='); env[kv.slice(0, i)] = kv.slice(i + 1); }
fs.mkdirSync(env.XDG_DATA_HOME, { recursive: true }); fs.mkdirSync(env.XDG_CACHE_HOME, { recursive: true });
const app = spawn(bin, [], { env, stdio: ['ignore', fs.openSync(path.join(dir, 'app.log'), 'a'), fs.openSync(path.join(dir, 'app.log'), 'a')] });
const STATE = " var m = workspace.windowList().find(function (x) { return x.caption.indexOf('Tauri prototype (main)') >= 0; }); print('P1STATE ' + NAME + ' ' + (m ? 'min=' + m.minimized + ' desk=' + m.desktops.map(function (d) { return d.name; }).join('+') + ' cur=' + workspace.currentDesktop.name + ' active=' + (workspace.activeWindow ? workspace.activeWindow.caption : '-') + ' geo=' + JSON.stringify(m.frameGeometry) + ' top=' + workspace.stackingOrder[workspace.stackingOrder.length - 1].caption : 'no window'));";
const kwin = (name, body) => { execFileSync(path.join(dir, 'kwin.sh'), [name, 'var NAME = "' + name + '"; ' + body + STATE], { stdio: 'pipe' });
  const j = execFileSync('sh', ['-c', "sleep 0.7; journalctl --user --since '-15s' --no-pager | grep -a 'P1STATE " + name + " ' | tail -1 | sed 's/.*P1STATE //'"]).toString().trim();
  (out.kwin = out.kwin || []).push(j); console.log('KWIN', j); };
const FIND = "var w = workspace.windowList().find(function (x) { return x.caption.indexOf('Tauri prototype (main)') >= 0; });";
async function ev(code) {
  const r = await fetch(base + '/api/page', { method: 'POST', headers: { 'content-type': 'application/json' },
    body: JSON.stringify({ window: 'main', method: '__eval', args: [code] }) });
  if (!r.ok) throw new Error('relay ' + r.status + ' ' + await r.text());
  const j = await r.json(); if (j.error) throw new Error(j.error); return j.ok;
}
const RUN = span => `new Promise(function (res) { var t0 = performance.now();
  CircuitJS1Agent.callAsync('run', JSON.stringify({ span: '${span}', reset: true, maxPoints: 0 }), function (r) {
    var o = JSON.parse(r); res({ ok: o.ok, wallMs: o.data && o.data.wallMs, reason: o.data && o.data.reason, pageMs: Math.round(performance.now() - t0),
      hidden: document.hidden, vis: document.visibilityState, err: o.ok ? null : JSON.stringify(o).slice(0, 300) }); }); })`;
let cover = null; const out = { states: {} };
function rmDesk() { try { execFileSync(path.join(dir, 'kwin.sh'), ['deskrm', "var d = workspace.desktops.filter(function (x) { return x.name === 'p1-measure'; }); for (var i = 0; i < d.length; i++) workspace.removeDesktop(d[i]);"]); } catch (e) {} }
process.on('SIGTERM', () => { rmDesk(); if (cover) cover.kill(); app.kill(); fs.writeFileSync(path.join(dir, outName), JSON.stringify(out, null, 1)); process.exit(1); });
try {
  for (let i = 0; ; i++) { try { if (await ev("typeof CircuitJS1Agent === 'object' && !!window.CircuitJS1") === true) break; } catch (e) {} if (i > 80) throw new Error('page not ready'); await sleep(500); }
  await sleep(2000);
  await ev(`fetch('circuitjs1/circuits/lrc.txt').then(function (r) { return r.text(); }).then(function (t) { CircuitJS1.importCircuit(t, false); return t.length; })`);
  await sleep(1500);
  out.ua = await ev('navigator.userAgent');
  // calibration: a span that takes about 3 s of wall time with the window visible
  let span = 20; let c = await ev(RUN(span + ' ms')); out.calib = [{ span, ...c }];
  if (!c.ok) throw new Error('run failed: ' + c.err);
  span = Math.max(1, Math.round(span * 3 * 3000 / Math.max(c.wallMs, 20))); c = await ev(RUN(span + ' ms')); out.calib.push({ span, ...c });
  out.span = span + ' ms';
  async function measure(name, n) {
    const rows = [];
    for (let i = 0; i < n; i++) { const t0 = Date.now(); let r; try { r = await ev(RUN(out.span)); } catch (e) { r = { err: String(e) }; } r.httpMs = Date.now() - t0; rows.push(r); console.log(name, JSON.stringify(r)); }
    out.states[name] = rows;
    // the free-running simulation and the frame callbacks over 4 s
    await ev("CircuitJS1.setSimRunning(true); 1");
    const a = await ev("({ t: CircuitJS1.getTime(), now: performance.now() })");
    const frames = await ev("new Promise(function (r) { var n = 0, t0 = performance.now(), done = false; function f() { n++; if (performance.now() - t0 < 3000) requestAnimationFrame(f); else if (!done) { done = true; r(n); } } requestAnimationFrame(f); setTimeout(function () { if (!done) { done = true; r(n); } }, 3500); })");
    const b = await ev("({ t: CircuitJS1.getTime(), now: performance.now(), hidden: document.hidden })");
    await ev("CircuitJS1.setSimRunning(false); 1");
    (out.free = out.free || {})[name] = { simPerS: (b.t - a.t) / ((b.now - a.now) / 1000), framesIn3s: frames, wallS: (b.now - a.now) / 1000, hidden: b.hidden };
    fs.writeFileSync(path.join(dir, outName), JSON.stringify(out, null, 1));
    console.log('FREE', name, JSON.stringify(out.free[name]));
  }
  kwin('vis', FIND + ' if (w) workspace.activeWindow = w;'); await sleep(1500);
  await measure('visible', 3);
  kwin('min', FIND + ' if (w) w.minimized = true;'); await sleep(8000);
  await measure('minimised', 2);
  kwin('unmin', FIND + ' if (w) { w.minimized = false; workspace.activeWindow = w; }'); await sleep(2000);
  cover = spawn('python3', [path.join(dir, 'cover.py')], { stdio: 'ignore' }); await sleep(2500);
  kwin('cover', FIND + " var c = workspace.windowList().find(function (x) { return x.caption === 'p1-cover'; }); if (w && c) { c.frameGeometry = w.frameGeometry; c.keepAbove = true; workspace.activeWindow = c; }"); await sleep(8000);
  await measure('covered', 2);
  cover.kill(); cover = null; await sleep(1500);
  await measure('visible_again', 2);
  const before = execFileSync('qdbus6', ['org.kde.KWin', '/VirtualDesktopManager', 'org.kde.KWin.VirtualDesktopManager.count']).toString().trim();
  out.desktopsBefore = before;
  execFileSync('qdbus6', ['org.kde.KWin', '/VirtualDesktopManager', 'org.kde.KWin.VirtualDesktopManager.createDesktop', '1', 'p1-measure']); await sleep(1000);
  try {
    kwin('desk', FIND + ' if (w && workspace.desktops.length > 1) w.desktops = [workspace.desktops[1]];'); await sleep(8000);
    await measure('other_desktop', 2);
    kwin('deskback', FIND + ' if (w) w.desktops = [workspace.desktops[0]];'); await sleep(1000);
  } finally {
    kwin('deskrm', "var d = workspace.desktops.filter(function (x) { return x.name === 'p1-measure'; }); for (var i = 0; i < d.length; i++) workspace.removeDesktop(d[i]);");
    out.desktopsAfter = execFileSync('qdbus6', ['org.kde.KWin', '/VirtualDesktopManager', 'org.kde.KWin.VirtualDesktopManager.count']).toString().trim();
  }
} catch (e) { out.error = String(e && e.stack || e); console.log('ERROR', out.error); }
finally { if (cover) cover.kill(); app.kill(); fs.writeFileSync(path.join(dir, outName), JSON.stringify(out, null, 1)); }
const med = a => { const s = a.map(x => x.wallMs).filter(x => x > 0).sort((x, y) => x - y); return s.length ? s[Math.floor(s.length / 2)] : null; };
const v = out.states.visible && med(out.states.visible);
for (const k of Object.keys(out.states)) { const m = med(out.states[k]); console.log('MEDIAN', k, m, 'ratio', v && m ? (m / v).toFixed(2) : '-', 'hidden=', out.states[k].map(x => x.hidden).join(',')); }
process.exit(0);
