// The launcher of the core variant for tests (SP_DSH_02_11): a virtual display of its own, a session
// bus per start, a scratch home, the engine's WebDriver server, the program. It gives the handle of
// handle.mjs over WebDriver, the shell's operations and the scripted answers.
//
// A test start is kept apart from the user's own copy: on the desktop's session bus the
// single-program check would end a test start inside the copy the developer runs.

import { spawn, spawnSync } from 'node:child_process';
import fs from 'node:fs';
import path from 'node:path';
import os from 'node:os';
import net from 'node:net';
import { fileURLToPath } from 'node:url';
import { openSession, attachSession, driverUp } from './webdriver.mjs';
import { makeHandle, agentExpr, FILE_DIALOGS, localeTexts as textsOf } from './handle.mjs';

const HERE = path.dirname(fileURLToPath(import.meta.url));
export const PROJECT = path.resolve(HERE, '../..');
/** The program under test: the debug build until the packaged one exists (CORE_BIN names another). */
export const CORE_BIN = path.resolve(process.env.CORE_BIN || path.join(PROJECT, 'src-tauri/target/debug/circuitjs1-desktop'));
export const SITE_DIR = path.resolve(process.env.SITE_DIR || path.join(PROJECT, 'target/site'));
export const OUT_DIR = path.resolve(process.env.OUT_DIR || path.join(os.tmpdir(), 'circuitjs-shell-tests'));
const ANSWERS_VARIABLE = 'CIRCUITJS_SHELL_TEST_ANSWERS';
const NO_BUS = 'unix:path=/nonexistent/circuitjs-shell-tests-bus';

export const sleep = (ms) => new Promise((r) => setTimeout(r, ms));
export const within = (promise, ms) => Promise.race([promise, sleep(ms).then(() => null)]);

// ---------------------------------------------------------------- processes
const liveGroups = new Set();
let xvfb = null;
function signalGroup(pid, sig) { try { process.kill(-pid, sig); } catch (e) {} }
function groupAlive(pid) { try { process.kill(-pid, 0); return true; } catch (e) { return false; } }
async function stopGroup(pid) {
  signalGroup(pid, 'SIGTERM');
  for (let i = 0; i < 30 && groupAlive(pid); i++) await sleep(100);
  if (groupAlive(pid)) { signalGroup(pid, 'SIGKILL'); for (let i = 0; i < 50 && groupAlive(pid); i++) await sleep(100); }
  liveGroups.delete(pid);
}
/** Ends everything this launcher started and still runs. */
export async function stopAll() { for (const pid of [...liveGroups]) await stopGroup(pid); }
process.on('exit', () => {
  for (const pid of liveGroups) signalGroup(pid, 'SIGKILL');
  if (xvfb) signalGroup(xvfb.pid, 'SIGTERM'); // Xvfb removes its own lock file on SIGTERM
});
for (const sig of ['SIGINT', 'SIGTERM', 'SIGHUP']) process.on(sig, () => process.exit(130));

function which(cmd) {
  for (const d of (process.env.PATH || '').split(path.delimiter)) {
    const p = path.join(d, cmd);
    try { fs.accessSync(p, fs.constants.X_OK); return p; } catch (e) {}
  }
  return null;
}
/** The programs of the machine the layer needs and does not find. */
export function missingTools() {
  const miss = ['Xvfb', 'xdotool', 'dbus-run-session', 'WebKitWebDriver', 'python3'].filter((c) => !which(c));
  if (!fs.existsSync(CORE_BIN)) miss.push(`the program ${CORE_BIN} (build it: npx tauri build --debug --no-bundle --ci)`);
  return miss;
}
const freePort = () => new Promise((res, rej) => { const s = net.createServer(); s.unref(); s.on('error', rej); s.listen(0, '127.0.0.1', () => { const p = s.address().port; s.close(() => res(p)); }); });
export function rmrf(dir) {
  try { fs.rmSync(dir, { recursive: true, force: true }); } catch (e) { spawnSync('chmod', ['-R', 'u+rwx', dir]); fs.rmSync(dir, { recursive: true, force: true }); }
}

// ---------------------------------------------------------------- display
let DISPLAY = null;
/** Uses a display that runs already (the wrapper mode: the display of the suite that started it). */
export function useDisplay(display) { DISPLAY = display; }
/** Starts the virtual display of the run (once): the scenarios hide, resize and close frames on it. */
export async function ensureDisplay() {
  if (DISPLAY) return DISPLAY;
  // -displayfd: Xvfb picks a free display number and writes it once it accepts connections
  const p = spawn('Xvfb', ['-displayfd', '3', '-screen', '0', '1400x900x24', '-nolisten', 'tcp'], { stdio: ['ignore', 'ignore', 'pipe', 'pipe'], detached: true });
  let err = '';
  p.stderr.on('data', (d) => { err += d; });
  const n = await new Promise((resolve, reject) => {
    let buf = '';
    const to = setTimeout(() => { signalGroup(p.pid, 'SIGTERM'); reject(new Error('Xvfb did not start: ' + err.slice(-300))); }, 15000);
    p.stdio[3].on('data', (d) => { buf += d; const m = /(\d+)\s/.exec(buf); if (m) { clearTimeout(to); resolve(m[1]); } });
    p.on('exit', (c) => { clearTimeout(to); reject(new Error(`Xvfb exited (${c}): ` + err.slice(-300))); });
  });
  p.stdio[3].destroy();
  p.stderr.destroy();
  p.unref();
  xvfb = p;
  DISPLAY = ':' + n;
  return DISPLAY;
}
function x(cmd, args) {
  const r = spawnSync(cmd, args, { encoding: 'utf8', env: { ...process.env, DISPLAY } });
  return (r.stdout || '').trim();
}
/**
 * The frames of the display: [{id, title, width, height}]. Without `small` only the frames of
 * windows (200 pixels and more each way); with it also the native messages and questions.
 */
export function frames(small = false) {
  const ids = x('xdotool', ['search', '--onlyvisible', '--name', '']).split('\n').filter(Boolean);
  return ids.map((id) => {
    const g = x('xdotool', ['getwindowgeometry', '--shell', id]);
    return { id, title: x('xdotool', ['getwindowname', id]), width: +(/WIDTH=(\d+)/.exec(g) || [])[1], height: +(/HEIGHT=(\d+)/.exec(g) || [])[1] };
  }).filter((f) => f.title && (small ? f.width > 1 && !(f.width === 1400 && f.height === 900) : f.width >= 200 && f.height >= 200));
}
/** What the close button of a frame does: there is no window manager on the virtual display. */
export function closeFrame(id) { spawnSync('python3', [path.join(HERE, 'wmdel.py'), String(id)], { env: { ...process.env, DISPLAY } }); }
/** Hides a frame so that the engine knows its page is hidden; showFrame brings it back. */
export function hideFrame(id) { x('xdotool', ['windowunmap', String(id)]); }
export function showFrame(id) { x('xdotool', ['windowmap', String(id)]); }
export function resizeFrame(id, width, height) { x('xdotool', ['windowsize', String(id), String(width), String(height)]); }
export function focusFrame(id) { x('xdotool', ['windowfocus', String(id)]); }
export function keyToFrame(id, key) { focusFrame(id); x('xdotool', ['key', key]); }

// ---------------------------------------------------------------- environment of a start
/**
 * The places of a scratch home; `.config`, `.cache` and `.local/share` lie as in the NW.js launcher's,
 * so a prepared home serves both. `tmp` and `run` are this launcher's own.
 */
export function placesOf(home) {
  return { home, config: path.join(home, '.config'), cache: path.join(home, '.cache'), data: path.join(home, '.local/share'), tmp: path.join(home, '.tmp'), run: path.join(home, '.run') };
}
function envOf(home, extra) {
  const p = placesOf(home);
  for (const d of [p.config, p.cache, p.data, p.tmp]) fs.mkdirSync(d, { recursive: true });
  fs.mkdirSync(p.run, { recursive: true, mode: 0o700 });
  const env = { ...process.env };
  // the developer's own session is kept out of the program and of the services its bus starts: the
  // program's switches, the session bus, the display, the name of the desktop, and the runtime
  // directory, where the services of a bus keep their sockets and mount points
  for (const k of Object.keys(env)) if (k.startsWith('CIRCUITJS_') || k === 'WAYLAND_DISPLAY' || k === 'DBUS_SESSION_BUS_ADDRESS' || k === 'XDG_CURRENT_DESKTOP') delete env[k];
  return { ...env, HOME: home, XDG_CONFIG_HOME: p.config, XDG_CACHE_HOME: p.cache, XDG_DATA_HOME: p.data, XDG_RUNTIME_DIR: p.run, TMPDIR: p.tmp, DISPLAY, GDK_BACKEND: 'x11', ...(extra || {}) };
}
/** The core's own log of a scratch home (SP_DSH_02_03). */
export function coreLog(home) {
  try { return fs.readFileSync(path.join(placesOf(home).tmp, 'circuit/logs/shell-core.log'), 'utf8'); } catch (e) { return ''; }
}
/** The processes of the program under test that run on a scratch home. */
export function corePids(home) {
  const pids = [];
  let exe = CORE_BIN;
  try { exe = fs.realpathSync(CORE_BIN); } catch (e) {}
  for (const d of fs.readdirSync('/proc')) {
    if (!/^\d+$/.test(d)) continue;
    try {
      if (fs.readlinkSync(`/proc/${d}/exe`) !== exe) continue;
      if (('\0' + fs.readFileSync(`/proc/${d}/environ`, 'utf8')).includes(`\0HOME=${home}\0`)) pids.push(+d);
    } catch (e) {}
  }
  return pids;
}
async function gone(home, ms) {
  const t0 = Date.now();
  while (corePids(home).length) { if (Date.now() - t0 > ms) return false; await sleep(100); }
  return true;
}

// ---------------------------------------------------------------- a plain start
/**
 * Starts the program with no driver: {exit: Promise<{code, signal, err}>, stop()}; `err` is the start of
 * what the program and the daemons of its bus wrote to the error output.
 * `bus`: 'own' (default) — a session bus of its own; 'none' — no bus can be reached; a path — the
 * file that holds the address of a bus to join (a handle's `own.busFile`, or privateBus().file).
 */
export function startCore({ home, args = [], env = {}, bus = 'own' }) {
  const childEnv = envOf(home, env);
  let cmd = CORE_BIN; let argv = args;
  if (bus === 'own') { cmd = 'dbus-run-session'; argv = ['--', CORE_BIN, ...args]; }
  else childEnv.DBUS_SESSION_BUS_ADDRESS = bus === 'none' ? NO_BUS : fs.readFileSync(bus, 'utf8').trim();
  const c = spawn(cmd, argv, { env: childEnv, stdio: ['ignore', 'ignore', 'pipe'], detached: true });
  liveGroups.add(c.pid);
  let err = '';
  c.stderr.on('data', (d) => { err += d; });
  const exit = new Promise((resolve) => c.on('exit', (code, signal) => { if (!groupAlive(c.pid)) liveGroups.delete(c.pid); resolve({ code, signal, err: err.slice(0, 20000) }); }));
  return { exit, stop: () => stopGroup(c.pid) };
}
/** A session bus that several plain starts share: {file, stop()}. */
export async function privateBus(dir) {
  const file = path.join(dir, 'bus');
  const c = spawn('dbus-run-session', ['--', 'sh', '-c', 'printf %s "$DBUS_SESSION_BUS_ADDRESS" > "$1"; exec sleep 100000', 'sh', file], { env: envOf(path.join(dir, 'bus-home')), stdio: 'ignore', detached: true });
  liveGroups.add(c.pid);
  for (let i = 0; i < 50 && !(fs.existsSync(file) && fs.readFileSync(file, 'utf8').trim()); i++) await sleep(100);
  if (!fs.existsSync(file)) throw new Error('the session bus of the test did not start');
  return { file, stop: () => stopGroup(c.pid) };
}

// ---------------------------------------------------------------- texts of the page
/** An English text of the page with its translations in the built locale files. */
export const localeTexts = (key, siteDir = SITE_DIR) => textsOf(siteDir, key);
const NOTICE = 'Drawing is not accelerated on this system; the simulator will work, but slowly';
const VISIBLE_DIALOGS = "Array.from(document.querySelectorAll('.gwt-DialogBox')).filter(function (d) { return d.offsetWidth > 0; })";

// ---------------------------------------------------------------- a start under the driver
/**
 * Starts the program under the engine's WebDriver server and resolves with its handle once the
 * page answers. Options: `home` (a prepared home), `again` (an earlier handle: its home),
 * `waitServer` (default true: waits until the page's endpoint left its start state), `args` (start
 * arguments), `env`, `answers` (default true: native dialogs take scripted answers; false: they are
 * shown), `keepNotice` (default false: the software-drawing notice of a fresh profile is closed),
 * `runDir` (the run directory, default `<OUT_DIR>/run/<name>`), `ownGroup` (default true: the driver,
 * the bus and the program form a process group of their own, ended by the handle's `kill`; false:
 * they stay in the group of this process, for the wrapper mode, where the starter ends the group).
 */
export async function launchCore(name, { home, again, waitServer = true, args = [], env = {}, answers = true, keepNotice = false, runDir, ownGroup = true } = {}) {
  await ensureDisplay();
  const dir = runDir || path.join(OUT_DIR, 'run', name);
  rmrf(dir);
  fs.mkdirSync(dir, { recursive: true });
  home = again ? again.home : (home || path.join(dir, 'home'));
  const profileExisted = fs.existsSync(path.join(placesOf(home).data, 'org.circuitjs1.desktop'));
  fs.mkdirSync(home, { recursive: true });
  const answersFile = path.join(dir, 'answers');
  const busFile = path.join(dir, 'bus');
  fs.writeFileSync(answersFile, '');
  const port = await freePort();
  const before = new Set(frames().map((f) => f.id));
  // the child that dbus-run-session starts is the only one told the address of its bus: it writes it down
  const outputs = [fs.openSync(path.join(dir, 'driver.log'), 'w'), fs.openSync(path.join(dir, 'driver.err'), 'w')];
  const group = spawn('dbus-run-session', ['--', 'sh', '-c', 'printf %s "$DBUS_SESSION_BUS_ADDRESS" > "$1"; exec WebKitWebDriver --port="$2"', 'sh', busFile, String(port)],
    { env: envOf(home, { TAURI_WEBVIEW_AUTOMATION: 'true', ...(answers ? { [ANSWERS_VARIABLE]: answersFile } : {}), ...env }),
      stdio: ['ignore', ...outputs], detached: ownGroup, cwd: dir });
  outputs.forEach((fd) => fs.closeSync(fd)); // the child has its own copies
  if (ownGroup) liveGroups.add(group.pid);
  const waitExit = (ms) => gone(home, ms);
  let session = null;
  const kill = async () => {
    if (ownGroup) await stopGroup(group.pid); else group.kill('SIGTERM');
    // a program of this home that left the group would outlive it unseen
    for (const pid of corePids(home)) { try { process.kill(pid, 'SIGKILL'); } catch (e) {} }
    await gone(home, 3000);
  };
  const ev = (expr, t) => session.ev(expr, t);
  const status = async () => ev("CircuitShell.call('agent.status')");
  let info; let frame;
  try {
    const base = 'http://127.0.0.1:' + port;
    await driverUp(base);
    session = await openSession(base, { 'webkitgtk:browserOptions': { binary: CORE_BIN, args }, unhandledPromptBehavior: 'ignore' });
    let ready = false;
    for (let i = 0; i < 120 && !ready; i++) {
      try { ready = await ev("typeof CircuitJS1 === 'object' && typeof CircuitJS1Agent === 'object' && !!window.CircuitShell && JSON.parse(CircuitJS1Agent.call('listDocuments', '{}')).ok"); } catch (e) {}
      if (!ready) await sleep(500);
    }
    if (!ready) throw new Error(`the page of the core did not answer (${name}); see ${dir}/driver.err`);
    info = await ev("CircuitShell.call('app.hello', {})");
    frame = (frames().find((f) => !before.has(f.id)) || {}).id;
    if (!frame) throw new Error(`the first window has no frame on the display (${name})`);
    if (!keepNotice && info.engine && info.engine.softwareRenderer) await closeNotice(ev, !!again || profileExisted);
    if (waitServer) {
      for (let i = 0; i < 60; i++) { const s = await status(); if (s.state !== 'starting' && s.state !== 'stopped') break; await sleep(250); }
    }
  } catch (e) { await kill(); throw e; }
  return coreHandle({ name, dir, home, session, info, frame, answersFile, busFile, kill, waitExit });
}

// The page's file operations still on their way: file work of the page is asynchronous under the
// core, where under NW.js it ends inside the action that began it. Only `files.*` is counted — a
// line for the log or a title is no part of what a scenario reads next, and during a simulation
// run their answers come late. The counter is kept by a wrapper of the seam's `call`; a page
// loaded anew gets it at the next look.
const SEAM_PENDING = '(function () { var S = window.CircuitShell; if (!S) return 0; if (S.__pending === undefined) { S.__pending = 0; var call = S.call;'
  + " S.call = function (op) { var p = call.apply(S, arguments); if (String(op).indexOf('files.') === 0) { S.__pending++; var end = function () { S.__pending--; }; p.then(end, end); } return p; }; }"
  + ' return S.__pending; })()';
const SETTLE_LIMIT_MS = 5000;
/**
 * The scripts after which the page still had a file operation pending when the limit passed, as
 * `<handle name>: <start of the script>`. A run that ends with an entry here has failed: an
 * operation of the seam that never answers is the defect this wait would otherwise hide.
 */
export const settleLimits = [];
/**
 * A script of the page that gives the value of `expr` once the file operations the script began
 * have ended — in the one request that runs it: a page busy with a simulation answers a request
 * slowly, so a second request per script would change what a scenario sees in time. The script
 * answers `{v, late}`; `late` says the limit passed with an operation still pending. Only an
 * operation already begun when the script's value is known is waited for: one the page begins
 * later (after the answer of a dialog, in a deferred command) is the scenario's own to wait for.
 */
const settled = (expr) => '(function () { ' + SEAM_PENDING + '; return Promise.resolve((0, eval)(' + JSON.stringify(String(expr)) + ')).then(function (v) {'
  + ' return new Promise(function (done) { var t0 = Date.now(); (function look() { var S = window.CircuitShell;'
  + ' if (!S || !S.__pending) done({ v: v, late: false }); else if (Date.now() - t0 > ' + SETTLE_LIMIT_MS + ') done({ v: v, late: true }); else setTimeout(look, 10); })(); }); }); })()';

/** The handle of a running program over a session of its first window's page. */
async function coreHandle({ name, dir, home, session, info, frame, answersFile, busFile, kill, waitExit }) {
  await session.ev(SEAM_PENDING);
  // a script of a scenario returns once the file operations it began have ended: what the scenario
  // reads next is the state after the action, as under NW.js. An operation that waits for a person
  // (a native dialog with no scripted answer) is not waited for longer than the limit.
  const ev = async (expr, t) => {
    const r = await session.ev(settled(expr), t);
    if (r && r.late) settleLimits.push(`${name}: ${String(expr).slice(0, 80)}`);
    return r && r.v !== undefined ? r.v : null;
  };
  const settle = () => ev('0').catch(() => { /* the page is gone: nothing is pending */ });
  const status = async () => session.ev("CircuitShell.call('agent.status')");

  const recordLines = () => {
    let text = '';
    try { text = fs.readFileSync(answersFile + '.asked', 'utf8'); } catch (e) {}
    return text.split('\n').filter(Boolean).map((l) => { const i = l.indexOf(' '); return { dialog: i < 0 ? l : l.slice(0, i), answer: i < 0 ? '' : l.slice(i + 1) }; });
  };
  const answerDialogs = async (lines) => { fs.appendFileSync(answersFile, lines.map((l) => l + '\n').join('')); };
  const marks = {};
  const opened = new Set(); // the frames of the application windows this handle opened
  const members = {
    shell: 'core', name, dir, home,
    pid: corePids(home)[0] || null,
    runtime: { shell: 'core', engine: info.engine.name, engineVersion: info.engine.version, softwareRenderer: info.engine.softwareRenderer, version: info.version },
    ev,
    A: async (op, a) => JSON.parse(await ev(agentExpr(op, a), 240000)),
    status,
    pressKey: async (key, mods) => { focusFrame(frame); await session.pressKey(key, mods); await settle(); },
    click: async (px, py) => { focusFrame(frame); await session.click(px, py); await settle(); },
    openWindow: async () => {
      const had = new Set(frames().map((f) => f.id));
      const r = await ev("CircuitShell.call('window.open', {})");
      let made = null;
      for (let i = 0; i < 60 && !made; i++) { await sleep(250); made = frames().find((f) => !had.has(f.id)) || null; }
      if (!made) throw new Error('window.open made no frame');
      opened.add(made.id);
      return { windowLabel: r.windowLabel, frame: made.id };
    },
    // an entry is a frame of the display: the first window's and those openWindow made; a help
    // window is not an application window
    pages: async () => frames().filter((f) => f.id === frame || opened.has(f.id)).map((f) => ({ ...f, first: f.id === frame })),
    closeWindow: async (target, force) => {
      // a target is a frame ({id} of pages, {frame} of openWindow) or an instance record: the record
      // of the first window carries the instanceId its page has, any other is the window this
      // handle opened (the engine's automation reaches the first page only, so with several
      // opened windows a record cannot be told from another)
      let id = target ? target.id || target.frame : frame;
      if (target && target.instanceId) {
        const own = (await status()).instanceId;
        const live = frames().filter((f) => opened.has(f.id));
        if (target.instanceId === own) id = frame;
        else if (live.length === 1) id = live[0].id;
        else throw new Error(`handle: under the core the window of an instance record is found only while this handle has one opened window (${live.length} now)`);
      }
      if (!id) throw new Error('handle: closeWindow got a target that names no window');
      if (!force) { closeFrame(id); return 'ok'; }
      if (id !== frame) throw new Error('handle: under the core only the first window closes without its prompt (the automation reaches its page only)');
      await ev("(function () { setTimeout(function () { CircuitShell.call('window.close', {}); }, 50); return 'ok'; })()").catch(() => {});
      return 'ok';
    },
    chooseFile: async (kind, file, ask) => {
      const n = recordLines().length;
      await answerDialogs([file]);
      await ask();
      for (let i = 0; i < 50; i++) { if (recordLines().slice(n).some((l) => l.dialog === FILE_DIALOGS[kind])) return {}; await sleep(100); }
      return { error: 'no dialog was asked' };
    },
    watchFileDialog: async (kind) => { marks[kind] = recordLines().length; },
    fileDialogAsked: async (kind) => recordLines().slice(marks[kind] || 0).some((l) => l.dialog === FILE_DIALOGS[kind]),
    // the relay at the seam: a call comes as the core's `agent-call` event and goes back as `agent.answer`.
    // The page's own handler runs first and answers a synchronous contract at once, so the answer may be
    // seen before the call: the two are joined by the call's id.
    recordAgentCalls: async () => session.ev(`(() => { const S = window.CircuitShell; if (S.__rec) return 'already'; S.__rec = [];
      const asked = new Map(); const answered = new Map();
      const join = (id) => {
        if (!asked.has(id) || !answered.has(id)) return;
        S.__rec.push({ op: asked.get(id).op, args: asked.get(id).args, res: answered.get(id) });
        asked.delete(id); answered.delete(id);
      };
      S.on('agent-call', (c) => { asked.set(c.callId, { op: c.method, args: c.args }); join(c.callId); });
      const call = S.call;
      S.call = function (op, args) {
        if (op === 'agent.answer' && args) { answered.set(args.callId, args.result !== undefined ? args.result : { error: args.error }); join(args.callId); }
        return call.apply(S, arguments);
      };
      return 'ok'; })()`),
    agentCalls: async () => JSON.parse(await session.ev(`JSON.stringify(window.CircuitShell.__rec.splice(0))`)),
    answerDialogs,
    quit: async () => {
      // the user's way: the first window is closed; a program that other windows keep alive is ended
      await ev("(function () { setTimeout(function () { CircuitShell.call('window.close', {}); }, 50); return 'ok'; })()").catch(() => {});
      const ok = await waitExit(8000);
      await kill();
      return ok;
    },
    kill,
    waitExit,
  };
  return makeHandle(members, {
    info, frame, busFile, answersFile, session,
    /** The lines of the record of answered dialogs: [{dialog, answer}]. */
    dialogRecord: recordLines,
    log: () => coreLog(home),
    /** A second start of the program beside this one: on its bus and its home. */
    secondStart: (startArgs, startEnv) => startCore({ home, args: startArgs, env: startEnv, bus: busFile }),
    /** The texts of the page's visible dialogs. */
    dialogs: () => ev(VISIBLE_DIALOGS + ".map(function (d) { return d.innerText.replace(/\\s+/g, ' ').trim().slice(0, 200); })"),
    /** Presses the button of a visible dialog that carries one of the texts; the number of buttons found. */
    pressDialog: (texts) => ev('(function () { var b = [];' + VISIBLE_DIALOGS + ".forEach(function (d) { Array.from(d.querySelectorAll('button, .gwt-Button')).forEach(function (x) { if (" + JSON.stringify(texts) + '.indexOf(x.innerText.trim()) >= 0) b.push(x); }); }); if (b.length) b[0].click(); return b.length; })()'),
  });
}

// ---------------------------------------------------------------- the launcher as a program
const WRAPPER_FILE = /^wrapper-(\d+)\.json$/;
function pidAlive(pid) { try { process.kill(pid, 0); return true; } catch (e) { return e.code === 'EPERM'; } }

/**
 * The script a bridge scenario gives as "the application": it starts this file as a program, which
 * starts the core the way launchCore does — a session bus of its own, the scratch `home`, the
 * display of the suite — and lives as long as the program. The script registers its process group
 * in `<dir>/groups`, as the wrapper of the other shell does.
 */
export function coreWrapper(dir, home) {
  const file = path.join(dir, 'CircuitSimulator.sh');
  const q = (v) => `'${String(v).replace(/'/g, `'\\''`)}'`;
  fs.writeFileSync(file, ['#!/bin/sh',
    `echo $$ >>${q(path.join(dir, 'groups'))}`,
    `exec env CORE_BIN=${q(CORE_BIN)} SITE_DIR=${q(SITE_DIR)} OUT_DIR=${q(OUT_DIR)} ${q(process.execPath)} ${q(fileURLToPath(import.meta.url))} wrapper ${q(dir)} ${q(home)} ${q(DISPLAY)} "$@" >>${q(dir)}/wrapper-$$.log 2>&1`, ''].join('\n'), { mode: 0o755 });
  return file;
}

/**
 * The handle of the program a wrapper of `dir` started and still runs (the newest one), over the
 * WebDriver session that wrapper opened; null when none runs. Its `kill` ends the wrapper's group.
 */
export async function attachCore(dir) {
  const wrappers = () => fs.readdirSync(dir).map((n) => WRAPPER_FILE.exec(n)).filter((m) => m && pidAlive(+m[1])).map((m) => +m[1]);
  // a wrapper writes its file once the page of its program answers: a start still on its way is waited for
  const starting = () => fs.readdirSync(dir).some((n) => { const m = /^wrapper-(\d+)\.log$/.exec(n); return m && pidAlive(+m[1]) && !fs.existsSync(path.join(dir, `wrapper-${m[1]}.json`)); });
  for (let i = 0; i < 120 && starting(); i++) await sleep(250);
  // a pid of a file name may be another process by now: the wrapper is known by its command line
  const ofThisDir = (pid) => { try { return fs.readFileSync(`/proc/${pid}/cmdline`, 'utf8').split('\0').some((a) => a && path.resolve(a) === path.resolve(dir)); } catch (e) { return false; } };
  const age = (pid) => { try { return fs.statSync(path.join(dir, `wrapper-${pid}.json`)).mtimeMs; } catch (e) { return 0; } };
  for (const pid of wrappers().filter(ofThisDir).sort((a, b) => age(b) - age(a))) {
    let w = null;
    try { w = JSON.parse(fs.readFileSync(path.join(dir, `wrapper-${pid}.json`), 'utf8')); } catch (e) { continue; }
    if (!corePids(w.home).length) continue;
    let session = null, info = null;
    try { session = await attachSession(w.driver, w.session); info = await session.ev("CircuitShell.call('app.hello', {})"); } catch (e) { continue; }
    const kill = async () => { signalGroup(pid, 'SIGTERM'); if (!(await gone(w.home, 5000))) signalGroup(pid, 'SIGKILL'); await gone(w.home, 3000); };
    return coreHandle({ ...w, session, info, kill, waitExit: (ms) => gone(w.home, ms) });
  }
  return null;
}

function leadsItsGroup() {
  try { const st = fs.readFileSync('/proc/self/stat', 'utf8'); return parseInt(st.slice(st.lastIndexOf(')') + 2).split(' ')[2], 10) === process.pid; } catch (e) { return false; }
}

async function wrapperMain([dir, home, display, ...args]) {
  useDisplay(display);
  // started detached, this process leads a group the starter ends as one: the driver, the bus and
  // the program stay in it. Started any other way they get a group of their own, ended from here.
  const shared = leadsItsGroup();
  try { await runWrapped(dir, home, args, shared); } finally {
    await stopAll();
    if (shared) signalGroup(process.pid, 'SIGTERM'); // the driver and the services of the bus go with the program
  }
}

async function runWrapped(dir, home, args, shared) {
  const handle = await launchCore(path.basename(dir) + '-wrapper', { home, args, waitServer: false, runDir: path.join(dir, `wrapper-${process.pid}`), ownGroup: !shared });
  fs.writeFileSync(path.join(dir, `wrapper-${process.pid}.json`), JSON.stringify({
    pid: process.pid, driver: handle.own.session.base, session: handle.own.session.id, name: handle.name, dir: handle.dir, home,
    frame: handle.own.frame, answersFile: handle.own.answersFile, busFile: handle.own.busFile }));
  while (corePids(home).length) await sleep(250);
}

if (process.argv[1] && path.resolve(process.argv[1]) === fileURLToPath(import.meta.url) && process.argv[2] === 'wrapper') {
  wrapperMain(process.argv.slice(3)).then(() => process.exit(0), (e) => { console.error(String(e && e.stack || e)); process.exit(1); });
}

/** Closes the software-drawing notice of a fresh profile (SP_DSH_02_09): a dialog of the page with one button. */
async function closeNotice(ev, profileSeenBefore) {
  const texts = localeTexts(NOTICE);
  const press = '(function () { var d = ' + VISIBLE_DIALOGS + '.filter(function (d) { return ' + JSON.stringify(texts) + '.some(function (t) { return d.innerText.indexOf(t) >= 0; }); })[0];'
    + " if (!d) return false; var b = d.querySelector('button, .gwt-Button'); if (b) b.click(); return !!b; })()";
  for (let i = 0; i < 10; i++) {
    if (await ev(press)) return true;
    if (profileSeenBefore) return false; // the notice is shown once per profile
    await sleep(250);
  }
  return false;
}
