// The engine and shell layers of the tests (SP_DSH_02_11): the core variant on a virtual display,
// with a scratch home and a session bus per start. `npm run test:shell [scenario ...]`.
//
//   engine    the page loads with no script error, a circuit is drawn, a simulation advances; the
//             software-drawing notice of a fresh profile
//   window    title, refusals of the seam, the navigation guard, the page's own alert, a second
//             window, a help window, refused new windows
//   hidden    SP_DSH_05_01 "a hidden window — the engine knows the window is hidden"
//   close     close requests: help window, unmodified window, the page's prompt, the size remembered
//   question  a page that does not answer a close request: scripted answers, then the native question
//   starts    second starts with a link, a file, other arguments; the link limit; a first start with a link
//   program   an engine below the floor; no session bus; two starts at once
//
// Each scenario runs against the debug build (CORE_BIN names another program). Results:
// <OUT_DIR>/results.json; the exit code is 1 when a check fails, 2 when the layer cannot run.

import fs from 'node:fs';
import path from 'node:path';
import os from 'node:os';
import { launchCore, startCore, privateBus, ensureDisplay, stopAll, missingTools, frames, closeFrame, hideFrame, showFrame, resizeFrame, keyToFrame,
  corePids, coreLog, placesOf, localeTexts, rmrf, sleep, within, OUT_DIR, CORE_BIN } from './launch.mjs';

const log = (s) => process.stdout.write(s + '\n');
const clip = (v, n = 400) => { const s = typeof v === 'string' ? v : JSON.stringify(v === undefined ? null : v); return s.length > n ? s.slice(0, n) + '...' : s; };
const median = (a) => a.slice().sort((p, q) => p - q)[Math.floor(a.length / 2)];
async function until(fn, ms, step = 200) {
  const t0 = Date.now();
  for (;;) { const v = await fn(); if (v) return v; if (Date.now() - t0 > ms) return v; await sleep(step); }
}

// ---------------------------------------------------------------- results
const RESULTS = {};
function tester(scenario) {
  const checks = RESULTS[scenario] = { checks: {}, notes: {} };
  return {
    ck(id, ok, info) { checks.checks[id] = { ok: !!ok, info: info === undefined ? undefined : clip(info, 1200) }; log(`  ${ok ? 'ok  ' : 'FAIL'} ${scenario}.${id}${ok ? '' : ' — ' + clip(info)}`); },
    note(id, v) { checks.notes[id] = v; },
  };
}

// ---------------------------------------------------------------- helpers of the scenarios
const HELP_LINKS = `(function () { [['shHelp', 'opampreal.html'], ['shExt', 'https://example.com/'], ['shApp', 'circuitjs.html']].forEach(function (p, i) {
  var a = document.createElement('a'); a.id = p[0]; a.href = p[1]; a.target = '_blank'; a.textContent = p[0];
  a.style.cssText = 'position:fixed;left:' + (10 + 120 * i) + 'px;top:300px;z-index:99999;background:#fff;padding:8px'; document.body.appendChild(a); }); return 1; })()`;
/** A page that is busy for `ms`: it cannot answer the core meanwhile. */
const block = (h, ms) => h.ev(`(function () { setTimeout(function () { var t = Date.now(); while (Date.now() - t < ${ms}) {} }, 100); return 1; })()`);
/** A raw call of the core's one command, as a page's script could make it; the refusal's code, or 'answered'. */
async function refusal(h, op, args) {
  try { await h.ev(`window.__TAURI__.core.invoke('shell', ${JSON.stringify({ op, args })})`); return 'answered'; } catch (e) { return e.code || 'error: ' + e.message; }
}
const circuitOf = (ohms) => `$ 1 0.000005 10 50 5 50 5e-11\nR 96 96 48 96 0 0 40 5 0 0 0.5\nr 96 96 208 96 0 ${ohms}\ng 208 96 208 128 0 0\n`;
/** What the first window shows: the number of tabs and the resistance of the active circuit's resistor. */
async function look(h) {
  const docs = (await h.A('listDocuments')).data.documents;
  const m = /^r \S+ \S+ \S+ \S+ \S+ (\S+)/m.exec(await h.ev('CircuitJS1.exportCircuit()'));
  return { tabs: docs.length, ohms: m ? +m[1] : null };
}
/** Waits up to `ms` for an alert of the page to open; false when none did. */
const alertOpens = (h, ms = 5000) => until(async () => (await h.own.session.alertText()) !== null, ms);
/** Reads and accepts the page's open alerts, one after another. */
async function alerts(h) {
  const seen = [];
  for (let i = 0; i < 4; i++) { const t = await h.own.session.alertText(); if (t === null) break; seen.push(t); await h.own.session.acceptAlert(); await sleep(400); }
  return seen;
}
const logLines = (home) => coreLog(home).split('\n').filter(Boolean).map((l) => l.replace(/^\S+ /, ''));
const activeDoc = async (h) => (await h.A('listDocuments')).data.documents.find((d) => d.active);
const PROMPT = 'There are unsaved changes. Close the window and lose them?';
const NOTICE = 'Drawing is not accelerated on this system; the simulator will work, but slowly';
const hasText = (dialogs, key) => dialogs.some((d) => localeTexts(key).some((t) => d.includes(t)));

// ---------------------------------------------------------------- scenarios
async function scenEngine(T) {
  let h = await launchCore('engine', { keepNotice: true });
  try {
    const p = await h.ev('[CircuitShell.provider, CircuitShell.available, location.href]');
    T.ck('providerCore', p[0] === 'core' && p[1] === true && p[2] === 'tauri://localhost/circuitjs.html', p);
    const info = h.own.info;
    const [major, minor] = String(info.engine.version).split('.').map(Number);
    T.ck('appInfo', info.provider === 'core' && info.windowLabel === 'w1' && info.engine.name === 'WebKitGTK' && (major > 2 || (major === 2 && minor >= 54))
      && info.logDirectory.startsWith(placesOf(h.home).tmp) && info.profileMove && info.profileMove.state === 'none-found', info);
    T.note('runtime', h.runtime);
    const logs = await h.ev('CircuitJS1.getLogs()');
    const dialogs = await h.own.dialogs();
    const strange = dialogs.filter((d) => !/^(Controls|Adjustable)/.test(d) && !hasText([d], NOTICE));
    T.ck('noScriptError', !logs.some((l) => /\[ERROR\]/.test(l)) && strange.length === 0, { errors: logs.filter((l) => /\[ERROR\]/.test(l)), strange });
    // drawn: the circuit's canvas holds more than a background
    const colours = await h.ev(`(function () { var c = Array.from(document.querySelectorAll('canvas')).sort(function (a, b) { return b.width * b.height - a.width * a.height; })[0];
      var d = c.getContext('2d').getImageData(0, 0, c.width, c.height).data, seen = {}, n = 0;
      for (var i = 0; i < d.length; i += 4 * 97) { var k = d[i] + ',' + d[i + 1] + ',' + d[i + 2]; if (!seen[k]) { seen[k] = 1; n++; } } return { colours: n, width: c.width, height: c.height }; })()`);
    T.ck('circuitDrawn', colours.colours >= 3 && colours.width >= 600, colours);
    await h.ev('CircuitJS1.setSimRunning(true)');
    const t0 = await h.ev('CircuitJS1.getTime()');
    await sleep(1500);
    const t1 = await h.ev('CircuitJS1.getTime()');
    T.ck('simulationAdvances', t1 > t0 && (await h.ev('CircuitJS1.isRunning()')) === true, [t0, t1]);
    // SP_DSH_02_09: drawing without a GPU — a warning at every start, one message per profile
    const software = h.runtime.softwareRenderer;
    T.note('softwareRenderer', software);
    if (software) {
      const warned = (list) => list.filter((l) => l.includes('Drawing is not accelerated')).length;
      T.ck('noticeShownOnce', hasText(dialogs, NOTICE) && warned(logs) === 1 && (await h.ev("localStorage.getItem('shellSoftwareDrawNoticeShown')")) === 'true', dialogs);
      await h.own.pressDialog(['OK']);
      await sleep(300);
      T.ck('noticeCloses', !hasText(await h.own.dialogs(), NOTICE));
      await sleep(1500); // the page store is written a moment after the change
      const ended = await h.quit();
      const again = await launchCore('engine_again', { again: h, keepNotice: true });
      h = again;
      await sleep(800);
      T.ck('noNoticeAtTheSecondStart', ended && !hasText(await h.own.dialogs(), NOTICE) && warned(await h.ev('CircuitJS1.getLogs()')) === 1, await h.own.dialogs());
    }
    T.ck('quitEnds', await h.quit());
  } finally { await h.kill(); }
}

async function scenWindow(T) {
  const h = await launchCore('window');
  try {
    const frame = h.own.frame;
    const titleOf = (id) => (frames().find((f) => f.id === id) || {}).title;
    const pageTitle = await h.ev('document.title');
    T.ck('frameCarriesThePageTitle', await until(() => titleOf(frame) === pageTitle, 3000), [titleOf(frame), pageTitle]);
    await h.ev("CircuitShell.call('window.setTitle', { title: 'Перевірка — shell' })");
    T.ck('setTitle', await until(() => titleOf(frame) === 'Перевірка — shell', 3000), titleOf(frame));
    // SP_DSH_03: what the seam refuses
    const r = { unknown: await refusal(h, 'nope.op', {}), longTitle: await refusal(h, 'window.setTitle', { title: 'x'.repeat(301) }), noRequest: await refusal(h, 'window.closeReply', { decision: 'keep' }) };
    // a command other than the seam's one: the three refusals above show that the page can call the core at all
    let other = 'answered';
    try { await h.ev("window.__TAURI__.core.invoke('plugin:dialog|message', { message: 'x' })"); } catch (e) { other = 'refused: ' + e.message; }
    T.ck('refusals', r.unknown === 'unavailable' && r.longTitle === 'invalid' && r.noRequest === 'not_allowed' && other.startsWith('refused: '), { ...r, other });
    // the page's own alert is the engine's: shown, read and answered, and the script goes on
    await h.ev("(function () { setTimeout(function () { window.__r = 'before'; alert('shell layer alert'); window.__r = 'after'; }, 100); return 1; })()");
    const text = await until(() => h.own.session.alertText(), 4000);
    await h.own.session.acceptAlert();
    await sleep(300);
    T.ck('pageAlert', text === 'shell layer alert' && (await h.ev('window.__r')) === 'after', text);
    // the navigation guard
    await h.ev("(function () { setTimeout(function () { location.href = 'https://example.com/'; }, 50); return 1; })()");
    await sleep(1500);
    const href = await h.ev('location.href');
    T.ck('navigationCancelled', href === 'tauri://localhost/circuitjs.html' && logLines(h.home).some((l) => /a navigation to https:\/\/example\.com.* was cancelled/.test(l)), href);
    // a second application window
    const w2 = await h.openWindow();
    T.ck('secondWindow', w2.windowLabel === 'w2' && frames().length === 2 && (await until(() => titleOf(w2.frame) === pageTitle, 8000)), { w2, titles: frames().map((f) => f.title) });
    // links that ask for a new window
    await h.ev(HELP_LINKS);
    await h.own.session.clickElement('#shHelp');
    const help = await until(() => frames().find((f) => f.id !== frame && f.id !== w2.frame), 6000);
    T.ck('helpWindow', help && help.width === 900 && help.height === 700, frames());
    await h.own.session.clickElement('#shExt');
    await sleep(1200);
    await h.own.session.clickElement('#shApp');
    await sleep(1200);
    const opened = await h.ev("(function () { var w = window.open('about.html', '_blank'); return w ? 'opened' : 'null'; })()");
    await sleep(1000);
    const refused = logLines(h.home).filter((l) => /a new window at .* was refused/.test(l));
    T.ck('otherNewWindowsRefused', frames().length === 3 && refused.length >= 2 && opened === 'null', { frames: frames().length, refused, opened });
    const pages = await h.pages();
    T.ck('helpWindowIsNoPage', pages.length === 2 && pages.filter((p) => p.first).length === 1 && pages.some((p) => p.id === w2.frame), pages);
  } finally { await h.kill(); }
}

// SP_DSH_05_01 "a hidden window — the engine knows the window is hidden": an agent run in a window
// the display does not show takes at most 1.5 times a run in the shown window. Medians of three runs,
// after one run that is not counted (the first run of a page is the slow one).
async function scenHidden(T) {
  const h = await launchCore('hidden');
  try {
    const run = async () => { const r = await h.A('run', { span: '100 ms', reset: true, maxPoints: 0 }); if (!r.ok) throw new Error('run failed: ' + clip(r)); return r.data.wallMs; };
    const ticks = () => h.ev('new Promise(function (r) { var n = 0, t = setInterval(function () { n++; }, 16); setTimeout(function () { clearInterval(t); r(n); }, 2000); })');
    await run();
    const visible = [await run(), await run(), await run()];
    const visibleTicks = await ticks();
    hideFrame(h.own.frame);
    await sleep(1500);
    const hiddenFlag = await h.ev('document.hidden');
    const hidden = [await run(), await run(), await run()];
    const hiddenTicks = await ticks();
    showFrame(h.own.frame);
    await sleep(500);
    T.note('runsMs', { visible, hidden, visibleTicks, hiddenTicks });
    T.ck('engineKnowsTheWindowIsHidden', hiddenFlag === true && (await h.ev('document.hidden')) === false, hiddenFlag);
    T.ck('hiddenRunWithinOneAndAHalf', median(hidden) <= 1.5 * median(visible), { visible, hidden });
  } finally { await h.kill(); }
}

async function scenClose(T) {
  let h = await launchCore('close');
  try {
    const frame = h.own.frame;
    const w2 = await h.openWindow();
    await h.ev(HELP_LINKS);
    const openHelp = async () => { const had = new Set(frames().map((f) => f.id)); await h.own.session.clickElement('#shHelp'); return until(() => frames().find((f) => !had.has(f.id)), 6000); };
    const help = await openHelp();
    const there = (id) => frames().some((f) => f.id === id);
    await h.closeWindow(help, false);
    T.ck('helpWindowClosesAtOnce', help && await until(() => !there(help.id), 3000));
    await h.closeWindow({ id: w2.frame }, false);
    T.ck('unmodifiedWindowCloses', await until(() => !there(w2.frame), 4000) && there(frame), frames().map((f) => f.title));
    // a modified document: the page asks
    const n = await h.ev('CircuitJS1.getElementCount()');
    await h.pressKey('a', { ctrl: true });
    await h.pressKey('d', { ctrl: true });
    await sleep(300);
    T.ck('modified', (await h.ev('CircuitJS1.getElementCount()')) > n && (await activeDoc(h)).modified === true);
    await h.closeWindow(null, false);
    T.ck('pagePrompt', await until(async () => hasText(await h.own.dialogs(), PROMPT), 4000), await h.own.dialogs());
    await h.own.pressDialog(localeTexts('Cancel'));
    await sleep(600);
    T.ck('cancelKeepsTheWindow', there(frame) && !hasText(await h.own.dialogs(), PROMPT) && (await refusal(h, 'window.closeReply', { decision: 'keep' })) === 'not_allowed');
    // Discard ends the program, its help windows included; the size of the first window is remembered
    const help2 = await openHelp();
    resizeFrame(frame, 1000, 700);
    await sleep(800);
    await h.closeWindow(null, false);
    await until(async () => hasText(await h.own.dialogs(), PROMPT), 4000);
    await h.own.pressDialog(localeTexts('Discard Changes')).catch(() => {});
    const ended = await h.waitExit(8000);
    T.ck('discardEndsTheProgram', ended && help2 && frames().length === 0, { ended, frames: frames().map((f) => f.title) });
    await h.kill();
    h = await launchCore('close_again', { again: h });
    const f = frames().find((x) => x.id === h.own.frame);
    T.ck('sizeRemembered', f && f.width === 1000 && f.height === 700, f);
  } finally { await h.kill(); }
}

async function scenQuestion(T) {
  // scripted answers (SP_DSH_02_11): the page does not reply within CLOSE_REPLY_LIMIT
  let h = await launchCore('question');
  try {
    await h.answerDialogs(['wait', 'close']);
    await block(h, 6000);
    await sleep(400);
    await h.closeWindow(null, false);
    const first = await until(() => h.own.dialogRecord().length >= 1, 9000);
    await h.ev('1'); // answers once the page is free again: its late reply to the close request leaves then
    await sleep(1000);
    T.ck('waitKeepsTheWindow', first && h.own.dialogRecord()[0].dialog === 'closeQuestion' && h.own.dialogRecord()[0].answer === 'wait'
      && frames().length === 1 && corePids(h.home).length > 0, h.own.dialogRecord());
    await block(h, 6000);
    await sleep(400);
    await h.closeWindow(null, false);
    const ended = await h.waitExit(12000);
    const rec = h.own.dialogRecord();
    T.ck('closeEndsTheProgram', ended && rec.length === 2 && rec[1].dialog === 'closeQuestion' && rec[1].answer === 'close', rec);
  } finally { await h.kill(); }
  // the native question itself, with no scripted answers
  h = await launchCore('question_native', { answers: false });
  try {
    const frame = h.own.frame;
    const question = () => until(() => frames(true).find((f) => f.id !== frame), 8000);
    await block(h, 6000);
    await sleep(400);
    await h.closeWindow(null, false);
    let q = await question();
    T.ck('nativeQuestionShown', !!q, frames(true));
    if (q) closeFrame(q.id);
    const questionGone = !!q && await until(() => !frames(true).some((f) => f.id === q.id), 4000);
    await h.ev('1'); // the page is free again
    await sleep(1000);
    T.ck('closingTheQuestionIsWait', questionGone && frames().some((f) => f.id === frame) && corePids(h.home).length > 0, { questionGone, frames: frames(true) });
    await block(h, 6000);
    await sleep(400);
    await h.closeWindow(null, false);
    q = await question();
    if (q) keyToFrame(q.id, 'Return');
    T.ck('firstButtonCloses', !!q && await h.waitExit(8000));
  } finally { await h.kill(); }
}

async function scenStarts(T) {
  let h = await launchCore('starts');
  try {
    const packed = await h.ev(`LZString.compressToEncodedURIComponent(${JSON.stringify(circuitOf(1001))})`);
    const link = 'circuitjs1://open?ctz=' + packed;
    const before = await look(h);
    const second = async (args) => { const s = h.own.secondStart(args); const exit = await within(s.exit, 8000); if (!exit) await s.stop(); return exit ? exit.code : 'still running'; };
    const gave = (n) => logLines(h.home).filter((l) => l.includes('a second start gave arguments')).slice(-1)[0] || '';
    // a link
    let code = await second([link]);
    let now = await until(async () => { const l = await look(h); return l.tabs === before.tabs + 1 ? l : null; }, 5000);
    T.ck('secondStartLink', code === 0 && now && now.ohms === 1001, { code, now });
    // a file, and arguments of other kinds (the file itself opens once the core serves files — PL_DSH Phase 6)
    const file = path.join(h.dir, 'c1002.txt');
    fs.writeFileSync(file, circuitOf(1002));
    code = await second([file]);
    await alertOpens(h);
    T.note('fileStartAlerts', await alerts(h));
    T.ck('secondStartFileArrives', code === 0 && gave().includes(`[${file.length}]: 1 to open`), gave());
    code = await second(['file://' + file, '--flag', 'relative.txt']);
    await alertOpens(h);
    await alerts(h);
    T.ck('otherArgumentsLeftOut', code === 0 && /lengths \[\d+, 6, 12\]: 1 to open/.test(gave()), gave());
    // SP_DSH_05_04 the link limit: a link of LINK_MAX opens, longer ones arrive whole and the page refuses them
    const tooLong = localeTexts('This link is too long for the program. Save the circuit to a file and open the file.');
    for (const n of [30000, 30001, 120000]) {
      const head = link + '&pad=';
      const was = await look(h);
      code = await second([head + 'x'.repeat(n - head.length)]);
      // what is expected is waited for; then a short time for what must not follow
      if (n === 30000) await until(async () => { try { return (await look(h)).tabs === was.tabs + 1; } catch (e) { return false; } }, 5000);
      else await alertOpens(h);
      await sleep(500);
      const said = await alerts(h);
      now = await look(h);
      const arrived = gave().includes(`[${n}]`);
      if (n === 30000) T.ck('link30000Opens', code === 0 && arrived && now.tabs === was.tabs + 1 && said.length === 0, { code, now, said, gave: gave() });
      else T.ck(`link${n}ArrivesAndIsRefused`, code === 0 && arrived && now.tabs === was.tabs && said.length === 1 && tooLong.includes(said[0]), { code, now, said, gave: gave() });
    }
    await h.kill();
    // a first start with a link, on a fresh profile
    h = await launchCore('starts_first', { args: [link + '&running=true'] });
    now = await until(async () => { const l = await look(h); return l.ohms === 1001 ? l : null; }, 5000);
    T.ck('firstStartLink', now && now.ohms === 1001 && (await h.ev('CircuitJS1.isRunning()')) === true, now);
  } finally { await h.kill(); }
}

async function scenProgram(T) {
  const dir = path.join(OUT_DIR, 'run', 'program');
  rmrf(dir);
  fs.mkdirSync(dir, { recursive: true });
  const stops = [];
  try {
    // SP_DSH_02_09: an engine below the floor — a native message, no window, a non-zero exit
    let home = path.join(dir, 'old-engine');
    const m = startCore({ home, env: { CIRCUITJS_SHELL_TEST_ENGINE: '2.40.1' } });
    stops.push(m.stop);
    const shown = await until(() => (frames(true).length === 1 ? frames(true) : null), 8000);
    if (shown) closeFrame(shown[0].id);
    const exit = await within(m.exit, 6000);
    const made = fs.existsSync(path.join(placesOf(home).data, 'org.circuitjs1.desktop')) || coreLog(home) !== '';
    T.ck('oldEngineRefused', shown && exit && exit.code === 2 && /needs WebKitGTK 2\.54 or newer/.test(exit.err) && /2\.40\.1/.test(exit.err) && !made, { shown, exit, made });
    await m.stop();
    // SP_DSH_02_06: with no session bus every start is a first start
    home = path.join(dir, 'no-bus');
    const a = startCore({ home, bus: 'none' });
    stops.push(a.stop);
    await until(() => frames().length === 1, 12000);
    const b = startCore({ home, bus: 'none' });
    stops.push(b.stop);
    await until(() => frames().length === 2, 12000);
    T.ck('noBusTwoPrograms', frames().length === 2 && corePids(home).length === 2, { frames: frames().length, programs: corePids(home).length });
    await a.stop(); await b.stop();
    // SP_DSH_05_04: two starts at once — one program, the arguments of both reach it
    home = path.join(dir, 'at-once');
    const bus = await privateBus(dir);
    stops.push(bus.stop);
    const o1 = startCore({ home, args: [path.join(dir, 'a.txt')], bus: bus.file });
    const o2 = startCore({ home, args: [path.join(dir, 'b.txt')], bus: bus.file });
    stops.push(o1.stop, o2.stop);
    const one = await within(Promise.race([o1.exit, o2.exit]), 15000);
    await until(() => logLines(home).some((l) => l.includes('open request')), 8000);
    const lines = logLines(home);
    T.ck('twoStartsAtOnce', one && one.code === 0 && corePids(home).length === 1 && frames().length === 1
      && lines.some((l) => l.includes('a first start gave arguments')) && lines.some((l) => l.includes('a second start gave arguments')), { one, programs: corePids(home).length, lines: lines.slice(-6) });
  } finally { for (const stop of stops) await stop(); }
}

const SCENARIOS = { engine: scenEngine, window: scenWindow, hidden: scenHidden, close: scenClose, question: scenQuestion, starts: scenStarts, program: scenProgram };

// ---------------------------------------------------------------- the user's own things stay untouched
/**
 * The state of what the layer must never write — the user's profile of the program, registry and
 * handler file: a line per path, so a difference names its path. (A copy of the program the user
 * runs meanwhile changes them too.)
 */
function userState() {
  const home = os.userInfo().homedir;
  const places = ['.config/org.circuitjs1.desktop', '.local/share/org.circuitjs1.desktop', '.cache/org.circuitjs1.desktop', '.circuitjs1/instances',
    '.local/share/applications/circuitjs1-desktop.desktop', '.config/mimeapps.list'].map((p) => path.join(home, p));
  const state = new Map();
  const walk = (p) => {
    let st;
    try { st = fs.lstatSync(p); } catch (e) { state.set(p, 'absent'); return; }
    state.set(p, `${st.size} ${st.mtimeMs}`);
    if (st.isDirectory()) for (const n of fs.readdirSync(p).sort()) walk(path.join(p, n));
  };
  places.forEach(walk);
  return state;
}
/** The paths whose state differs between two readings. */
const changedPaths = (a, b) => [...new Set([...a.keys(), ...b.keys()])].filter((p) => a.get(p) !== b.get(p));

// ---------------------------------------------------------------- main
async function main() {
  const names = process.argv.slice(2);
  const unknown = names.filter((n) => !SCENARIOS[n]);
  if (unknown.length) { log(`HARNESS ERROR: unknown scenario ${unknown.join(', ')}; scenarios: ${Object.keys(SCENARIOS).join(' ')}`); return 2; }
  const miss = missingTools();
  if (miss.length) { log('HARNESS ERROR: the shell layer needs ' + miss.join(', ')); return 2; }
  fs.mkdirSync(OUT_DIR, { recursive: true });
  const userBefore = userState();
  await ensureDisplay();
  log(`shell layer: ${CORE_BIN}`);
  for (const name of names.length ? names : Object.keys(SCENARIOS)) {
    log(name);
    const T = tester(name);
    const t0 = Date.now();
    try { await SCENARIOS[name](T); T.ck('completed', true); } catch (e) { T.ck('completed', false, String(e && e.stack || e)); }
    T.note('ms', Date.now() - t0);
    await stopAll();
  }
  const changed = changedPaths(userBefore, userState());
  RESULTS.user = { checks: { untouched: { ok: changed.length === 0, info: changed.length ? clip(changed, 1200) : undefined } }, notes: {} };
  log(`  ${changed.length ? 'FAIL' : 'ok  '} user.untouched${changed.length ? ' — changed: ' + clip(changed) : ''}`);
  fs.writeFileSync(path.join(OUT_DIR, 'results.json'), JSON.stringify(RESULTS, null, 1));
  const all = Object.entries(RESULTS).flatMap(([s, r]) => Object.entries(r.checks).map(([c, v]) => [s + '.' + c, v.ok]));
  const failed = all.filter(([, ok]) => !ok).map(([n]) => n);
  log(`${all.length - failed.length} pass, ${failed.length} fail${failed.length ? ': ' + failed.join(', ') : ''}; results: ${path.join(OUT_DIR, 'results.json')}`);
  return failed.length ? 1 : 0;
}
let code = 2;
try { code = await main(); } catch (e) { log('HARNESS ERROR: ' + (e && e.stack || e)); }
await stopAll();
process.exit(code);
