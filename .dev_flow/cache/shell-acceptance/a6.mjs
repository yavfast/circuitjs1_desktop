// Acceptance A6 (SP_DSH_05_03): a first start of the packaged core beside a profile the packaged
// NW.js application wrote; then the NW.js application again, on its unchanged profile.
//   CORE_BIN=<packaged core> node a6.mjs <project> <folder of the packaged NW.js application> <work dir>
// The NW.js application is the "normal" flavour: it is driven through its own MCP endpoint.
import { spawn, spawnSync } from 'node:child_process';
import crypto from 'node:crypto';
import fs from 'node:fs';
import path from 'node:path';

const [project, nwApp, work] = process.argv.slice(2);
const L = await import(path.join(project, 'tests/shell/launch.mjs'));
const { sleep } = L;
const home = path.join(work, 'home');
// the work directory is deleted whole: only one this script made, or a new one
const marker = path.join(work || '', '.a6-work');
if (!work || (fs.existsSync(work) && !fs.existsSync(marker))) { console.error('a6: the work directory must be new or one this script made: ' + work); process.exit(2); }
L.rmrf(work);
fs.mkdirSync(work, { recursive: true });
fs.writeFileSync(marker, '');
fs.mkdirSync(path.join(home, '.run'), { recursive: true, mode: 0o700 });
const out = { checks: {}, notes: {} };
const ck = (name, ok, detail) => { out.checks[name] = !!ok; if (!ok) out.notes[name] = detail === undefined ? null : detail; console.log((ok ? 'ok   ' : 'FAIL ') + name + (ok || detail === undefined ? '' : ' ' + JSON.stringify(detail).slice(0, 600))); };
const save = () => fs.writeFileSync(path.join(work, 'a6-result.json'), JSON.stringify(out, null, 1));

const display = await L.ensureDisplay();
const profile = path.join(home, '.config', 'CircuitSimulator');
const store = path.join(profile, 'Default', 'Local Storage', 'leveldb');
const instances = path.join(home, '.circuitjs1', 'instances');

/** Every file under a directory with the digest of its content (links by their target). */
function digest(dir) {
  const rows = [];
  (function walk(d) {
    for (const e of fs.readdirSync(d, { withFileTypes: true }).sort((a, b) => (a.name < b.name ? -1 : 1))) {
      const p = path.join(d, e.name);
      if (e.isDirectory()) { rows.push('d ' + path.relative(dir, p)); walk(p); }
      else if (e.isSymbolicLink()) rows.push('l ' + path.relative(dir, p) + ' ' + fs.readlinkSync(p));
      else if (e.isFile()) rows.push('f ' + path.relative(dir, p) + ' ' + crypto.createHash('sha256').update(fs.readFileSync(p)).digest('hex'));
      else rows.push('o ' + path.relative(dir, p));
    }
  })(dir);
  return rows;
}
const differing = (a, b) => { const sa = new Set(a), sb = new Set(b); return [...a.filter((r) => !sb.has(r)).map((r) => '- ' + r), ...b.filter((r) => !sa.has(r)).map((r) => '+ ' + r)]; };

const nwPids = () => fs.readdirSync('/proc').filter((p) => /^\d+$/.test(p)).filter((p) => { try { return fs.readlinkSync(`/proc/${p}/exe`).startsWith(nwApp) && fs.readFileSync(`/proc/${p}/environ`, 'utf8').includes('HOME=' + home + '\0'); } catch (e) { return false; } }).map(Number);

async function startNw() {
  const env = { ...process.env, HOME: home, XDG_CONFIG_HOME: path.join(home, '.config'), XDG_DATA_HOME: path.join(home, '.local/share'), XDG_CACHE_HOME: path.join(home, '.cache'), XDG_RUNTIME_DIR: path.join(home, '.run'), DBUS_SESSION_BUS_ADDRESS: 'disabled:', DISPLAY: display };
  delete env.WAYLAND_DISPLAY;
  const seen = new Set(fs.existsSync(instances) ? fs.readdirSync(instances) : []);
  const proc = spawn(path.join(nwApp, 'CircuitSimulator'), [], { env, stdio: 'ignore', detached: true });
  let url = null;
  for (let i = 0; i < 120 && !url; i++) {
    await sleep(500);
    const files = fs.existsSync(instances) ? fs.readdirSync(instances).filter((f) => f.endsWith('.json') && !seen.has(f)) : [];
    for (const f of files) { try { url = JSON.parse(fs.readFileSync(path.join(instances, f), 'utf8')).urls[0]; } catch (e) { /* half written */ } }
  }
  if (!url) throw new Error('the NW.js application gave no instance record');
  return {
    url,
    async stop() {
      try { process.kill(-proc.pid, 'SIGTERM'); } catch (e) { /* gone */ }
      for (let i = 0; i < 40 && nwPids().length; i++) await sleep(250);
      for (const pid of nwPids()) { try { process.kill(pid, 'SIGKILL'); } catch (e) { /* gone */ } }
      await sleep(500);
    }
  };
}

let rpc = 0;
async function tool(url, name, args) {
  const r = await fetch(url, { method: 'POST', headers: { 'Content-Type': 'application/json', Accept: 'application/json, text/event-stream' }, body: JSON.stringify({ jsonrpc: '2.0', id: ++rpc, method: 'tools/call', params: { name, arguments: args } }) });
  const j = await r.json();
  if (j.error) throw new Error(name + ': ' + JSON.stringify(j.error));
  return j.result.structuredContent;
}
/** What tells one open circuit from another, without what a run changes. */
const docsOf = async (url) => {
  const list = await tool(url, 'circuit_documents', { action: 'list' });
  const docs = (list.data && list.data.documents) || list.documents || [];
  const rows = [];
  for (const d of docs) {
    const exported = await tool(url, 'circuit_file', { action: 'export', doc: d.doc, format: 'text' });
    const text = (exported.data && (exported.data.content || exported.data.text)) || '';
    rows.push({ title: d.title, elements: d.elements, text: crypto.createHash('sha256').update(text).digest('hex').slice(0, 16), chars: text.length });
  }
  return { raw: list, rows };
};

let nw = null, h = null;
try {
  // ---- 1. the packaged NW.js application writes its profile
  nw = await startNw();
  out.nwUrl = nw.url;
  for (const example of ['lrc.txt', '555square.txt']) {
    const r = await tool(nw.url, 'circuit_file', { action: 'open', example, activate: true });
    if (!r.ok) throw new Error('open ' + example + ': ' + JSON.stringify(r).slice(0, 300));
  }
  const made = await tool(nw.url, 'circuit_documents', { action: 'create', title: 'acceptance A6 — схема', activate: false });
  out.madeOk = made.ok;
  const before = await docsOf(nw.url);
  out.docsBefore = before.rows;
  ck('nwjs.fourCircuitsOpen', before.rows.length === 4 && before.rows.every((d) => d.chars > 0 || d.elements === 0), before.rows.length ? before.rows : before.raw);
  await sleep(14000); // the page saves its session after a delay; the engine commits storage seconds later
  await nw.stop(); nw = null;
  ck('nwjs.storeWritten', fs.existsSync(store) && fs.readdirSync(store).some((f) => f.endsWith('.log')), fs.existsSync(store) ? fs.readdirSync(store) : 'no store');
  // an independent reader of the old store (the trial's own, log files only)
  const reader = spawnSync('python3', ['-I', path.join(project, '.dev_flow/cache/old-profile-trial/read_ls.py'), store], { encoding: 'utf8', maxBuffer: 256 << 20 });
  const origins = JSON.parse(reader.stdout);
  out.readerNotes = reader.stderr.trim().slice(0, 500);
  out.origins = Object.keys(origins);
  const old = origins['chrome-extension://pgijdldanopkibmbacmkoonnhnemghoi'] || {};
  const keys = Object.keys(old);
  out.oldKeys = keys.map((k) => k + ' (' + old[k].length + ')');
  out.tableFiles = fs.readdirSync(store).filter((f) => f.endsWith('.ldb'));
  ck('nwjs.profileHoldsSettingsAndSession', keys.length >= 2 && keys.includes('circuitjs_tabs_session'), out.oldKeys);
  const d1 = digest(profile);
  out.profileFiles = d1.length;
  save();

  // ---- 2. the first start of the packaged core beside it
  h = await L.launchCore('a6', { home });
  const move = h.own.info.profileMove;
  out.move = move;
  ck('core.moveIsDone', move.state === 'done' && move.written === keys.length && move.leftOut.length === 0 && move.skipped.length === 0, move);
  const got = await h.ev(`(function () { var o = {}; for (var i = 0; i < localStorage.length; i++) { var k = localStorage.key(i); o[k] = localStorage.getItem(k); } return o; })()`);
  out.newKeys = Object.keys(got).map((k) => k + ' (' + got[k].length + ')');
  const missing = keys.filter((k) => !(k in got));
  const differs = keys.filter((k) => k in got && got[k] !== old[k]);
  out.differs = differs.map((k) => ({ key: k, old: old[k].slice(0, 160), now: got[k].slice(0, 160), oldLength: old[k].length, nowLength: got[k].length }));
  ck('core.everyOldKeyIsThere', missing.length === 0, missing);
  // the page of the new shell rewrites its own session key while it starts; the others must be equal
  ck('core.settingsAreEqual', differs.every((k) => k === 'circuitjs_tabs_session'), out.differs);
  const status = await h.status();
  out.coreUrl = status.urls && status.urls[0];
  const after = await docsOf(out.coreUrl);
  out.docsAfter = after.rows;
  ck('core.theOpenCircuitsAreThere', JSON.stringify(after.rows) === JSON.stringify(before.rows), after.rows.length ? after.rows : after.raw);
  out.moveLog = String(h.own.log()).split('\n').filter((l) => /old profile/.test(l)).map((l) => l.slice(0, 200));
  await sleep(2500);
  await h.quit(); h = null;
  const d2 = digest(profile);
  ck('core.theOldProfileIsUnchanged', d1.length === d2.length && differing(d1, d2).length === 0, differing(d1, d2).slice(0, 12));
  save();

  // ---- 3. a second start of the core does not look at the old profile
  h = await L.launchCore('a6b', { home });
  const reads = String(h.own.log()).split('\n').filter((l) => l.includes('the old profile was read')).length;
  ck('core.theMoveRunsOnce', h.own.info.profileMove.state === 'done' && h.own.info.profileMove.announce === false && reads === 1, { reads, move: h.own.info.profileMove });
  await sleep(1500);
  await h.quit(); h = null;
  const d3 = digest(profile);
  ck('core.theOldProfileIsUnchangedAfterTwoStarts', differing(d1, d3).length === 0, differing(d1, d3).slice(0, 12));

  // ---- 4. the NW.js application again, on its profile
  nw = await startNw();
  const again = await docsOf(nw.url);
  out.docsNwjsAgain = again.rows;
  ck('nwjs.opensItsCircuitsAgain', JSON.stringify(again.rows) === JSON.stringify(before.rows), again.rows.length ? again.rows : again.raw);
  await nw.stop(); nw = null;
} catch (e) {
  out.error = String(e && e.stack || e).slice(0, 1500);
  console.log('ERROR ' + out.error);
} finally {
  try { if (h) await h.kill(); } catch (e) { /* gone */ }
  try { if (nw) await nw.stop(); } catch (e) { /* gone */ }
  await L.stopAll();
  out.left = nwPids().length + L.corePids(home).length;
  save();
}
const failed = Object.values(out.checks).filter((v) => !v).length;
console.log(`A6: ${Object.keys(out.checks).length - failed} pass, ${failed} fail${out.error ? ', ERROR' : ''}; processes left ${out.left}`);
process.exit(failed || out.error ? 1 : 0);
