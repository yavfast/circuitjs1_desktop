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
//   starts    second starts with a link, a file (it opens), other arguments; the link limit; a first start with a link
//   program   an engine below the floor; no session bus; two starts at once
//   files     the core's file and log operations: read, write, refusals; Open File, Save and Save As
//             of the page through the two dialogs (scripted answers); the log directory and its fallback
//   links     an address opened with the system's tool, the handler of the application's links
//             (the tools are stood in for)
//
// Each scenario runs against the debug build (CORE_BIN names another program). Results:
// <OUT_DIR>/results.json; the exit code is 1 when a check fails, 2 when the layer cannot run.

import fs from 'node:fs';
import path from 'node:path';
import os from 'node:os';
import crypto from 'node:crypto';
import { spawnSync } from 'node:child_process';
import { launchCore, startCore, privateBus, ensureDisplay, stopAll, missingTools, frames, closeFrame, hideFrame, showFrame, resizeFrame, keyToFrame,
  corePids, coreLog, placesOf, localeTexts, rmrf, sleep, within, OUT_DIR, CORE_BIN, PROJECT, settleLimits } from './launch.mjs';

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
/** The file the active document is linked to, or null. */
const filePath = async (h) => JSON.parse(await h.ev(`CircuitJS1Agent.debugDocState(${JSON.stringify((await activeDoc(h)).doc)})`)).ui.filePath;
/** A click on a toolbar button of the page, by the class of its icon. */
const button = (h, cls, n = 0) => h.ev(`document.querySelectorAll('.cirjsicon-${cls}')[${n}].dispatchEvent(new MouseEvent('click', { bubbles: true })), true`);
/** An operation of the seam, as the page asks it: the result, or {refused: code, message}. */
async function seam(h, op, args) {
  try { return await h.ev(`CircuitShell.call(${JSON.stringify(op)}, ${JSON.stringify(args || {})})`); } catch (e) { return { refused: e.code || 'error', message: e.message }; }
}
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
    // a file: read through the core and opened as a document linked to it; arguments of other kinds are left out
    const file = path.join(h.dir, 'c1002.txt');
    fs.writeFileSync(file, circuitOf(1002));
    let was = await look(h);
    code = await second([file]);
    now = await until(async () => { const l = await look(h); return l.tabs === was.tabs + 1 ? l : null; }, 5000);
    T.ck('secondStartFileOpens', code === 0 && now && now.ohms === 1002 && (await filePath(h)) === file && gave().includes(`[${file.length}]: 1 to open`), { code, now, gave: gave(), said: await alerts(h) });
    const file2 = path.join(h.dir, 'c1004.txt');
    fs.writeFileSync(file2, circuitOf(1004));
    was = await look(h);
    code = await second(['file://' + file2, '--flag', 'relative.txt']);
    now = await until(async () => { const l = await look(h); return l.tabs === was.tabs + 1 ? l : null; }, 5000);
    T.ck('otherArgumentsLeftOut', code === 0 && now && now.ohms === 1004 && /lengths \[\d+, 6, 12\]: 1 to open/.test(gave()), { code, now, gave: gave(), said: await alerts(h) });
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

// SP_DSH_02_02, 02_03: the core's file and log operations, through the page
async function scenFiles(T) {
  let h = await launchCore('files');
  try {
    const FIX = path.join(h.dir, 'fixtures');
    fs.mkdirSync(FIX, { recursive: true });
    const P = (n) => path.join(FIX, n);
    const read = (n) => fs.readFileSync(P(n), 'utf8');
    const resistors = (t) => t.split('\n').filter((l) => /^r /.test(l)).length;
    const key = async (k, mods) => { await h.pressKey(k, mods); await sleep(200); };

    // the operations as the seam gives them
    const wrote = await seam(h, 'files.write', { path: P('new.txt'), text: 'перший', expectedRealPath: null });
    const got = await seam(h, 'files.read', { path: P('sub/../new.txt'), maxBytes: 2000000 });
    const info = await seam(h, 'files.stat', { path: P('new.txt') });
    T.ck('writeReadStat', wrote.size === 12 && wrote.realPath === P('new.txt') && got.text === 'перший' && got.path === P('new.txt') && got.size === 12 && info.size === 12
      && (fs.statSync(P('new.txt')).mode & 0o777) === 0o600, { wrote, got, info, mode: (fs.statSync(P('new.txt')).mode & 0o777).toString(8) });
    const r = {
      missing: (await seam(h, 'files.read', { path: P('none.txt'), maxBytes: 10 })).refused,
      folder: (await seam(h, 'files.read', { path: FIX, maxBytes: 10 })).refused,
      large: (await seam(h, 'files.read', { path: P('new.txt'), maxBytes: 5 })).refused,
      relative: (await seam(h, 'files.stat', { path: 'new.txt' })).refused,
      limit: (await seam(h, 'files.read', { path: P('new.txt'), maxBytes: 10485761 })).refused,
      changed: (await seam(h, 'files.write', { path: P('new.txt'), text: 'x', expectedRealPath: null })).refused,
      noDir: await seam(h, 'files.write', { path: P('no-dir/x.txt'), text: 'x', expectedRealPath: null }),
    };
    T.ck('refusals', r.missing === 'not_found' && r.folder === 'not_regular' && r.large === 'too_large' && r.relative === 'invalid' && r.limit === 'invalid'
      && r.changed === 'changed' && r.noDir.refused === 'io_error' && /^ENOENT: /.test(r.noDir.message) && read('new.txt') === 'перший' && fs.readdirSync(FIX).join() === 'new.txt', { ...r, dir: fs.readdirSync(FIX) });

    // Open File of the page: the native dialog gives the path (a scripted answer here), the core reads the file
    fs.writeFileSync(P('a.txt'), circuitOf(1003));
    let was = await look(h);
    const asked = await h.chooseFile('open', P('a.txt'), () => button(h, 'folder'));
    let now = await until(async () => { const l = await look(h); return l.tabs === was.tabs + 1 ? l : null; }, 5000);
    T.ck('openByTheDialog', !asked.error && now && now.ohms === 1003 && (await filePath(h)) === P('a.txt') && (await activeDoc(h)).modified === false, { asked, now, record: h.own.dialogRecord() });
    // an edit, then Save of the user: the linked file is replaced through the core
    const before = await h.ev('CircuitJS1.getElementCount()');
    await key('a', { ctrl: true }); await key('d', { ctrl: true });
    const edited = (await h.ev('CircuitJS1.getElementCount()')) > before && (await activeDoc(h)).modified === true;
    await h.watchFileDialog('save');
    await key('s', { ctrl: true });
    const saved = await until(() => resistors(read('a.txt')) === 2, 5000);
    T.ck('saveWritesTheLinkedFile', edited && saved && (await until(async () => (await activeDoc(h)).modified === false, 3000)) && !(await h.fileDialogAsked('save'))
      && fs.readdirSync(FIX).sort().join() === 'a.txt,new.txt', { edited, text: read('a.txt'), dir: fs.readdirSync(FIX), said: await alerts(h) });
    // Save As: the save dialog gives another path
    const as = await h.chooseFile('save', P('b.txt'), () => button(h, 'floppy', 1));
    const savedAs = await until(() => fs.existsSync(P('b.txt')) && resistors(read('b.txt')) === 2, 5000);
    T.ck('saveAsWritesTheChosenFile', !as.error && savedAs && (await filePath(h)) === P('b.txt'), { as, dir: fs.readdirSync(FIX), path: await filePath(h), said: await alerts(h) });
    // a cancelled save dialog changes nothing (with no scripted line left the answer is cancel)
    await key('a', { ctrl: true }); await key('d', { ctrl: true });
    await h.watchFileDialog('save');
    await button(h, 'floppy', 1);
    const cancelled = await until(() => h.fileDialogAsked('save'), 5000);
    await sleep(500);
    T.ck('cancelledSaveChangesNothing', cancelled && (await filePath(h)) === P('b.txt') && (await activeDoc(h)).modified === true && resistors(read('b.txt')) === 2
      && fs.readdirSync(FIX).sort().join() === 'a.txt,b.txt,new.txt' && h.own.dialogRecord().slice(-1)[0].answer === 'cancel', { cancelled, dir: fs.readdirSync(FIX), record: h.own.dialogRecord(), said: await alerts(h) });
    // a file that cannot be opened is told to the user
    await h.chooseFile('open', P('gone.txt'), () => button(h, 'folder'));
    const told = (await alertOpens(h)) ? await alerts(h) : [];
    T.ck('missingFileIsTold', told.length === 1 && localeTexts("Can't open the file:").some((t) => told[0].startsWith(t)) && told[0].endsWith(P('gone.txt')), told);

    // the log directory: the page's own log file is there, written through log.append
    const logs = h.own.info.logDirectory;
    const pageLog = await until(() => fs.readdirSync(logs).find((n) => n !== 'shell-core.log' && fs.statSync(path.join(logs, n)).size > 0), 8000);
    T.ck('pageLogIsWritten', logs === path.join(placesOf(h.home).tmp, 'circuit/logs') + '/' && !!pageLog, { logs, files: fs.readdirSync(logs) });
    const l = {
      one: await seam(h, 'log.append', { fileName: 'shell-layer.log', text: 'one\n' }),
      two: await seam(h, 'log.append', { fileName: 'shell-layer.log', text: 'два\n' }),
      bad: (await seam(h, 'log.append', { fileName: '../x.log', text: 't' })).refused,
      own: (await seam(h, 'log.write', { fileName: 'shell-core.log', text: 't' })).refused,
      long: (await h.ev("CircuitShell.call('log.append', { fileName: 'shell-layer.log', text: new Array(1048578).join('x') }).then(function () { return 'answered'; }, function (e) { return e.code; })")),
    };
    const appended = fs.readFileSync(path.join(logs, 'shell-layer.log'), 'utf8');
    const whole = await seam(h, 'log.write', { fileName: 'shell-layer.log', text: 'whole' });
    T.ck('logOperations', appended === 'one\nдва\n' && l.bad === 'invalid' && l.own === 'invalid' && l.long === 'too_large' && whole.path === logs + 'shell-layer.log'
      && fs.readFileSync(whole.path, 'utf8') === 'whole' && !fs.existsSync(path.join(logs, '../x.log')), { ...l, appended, whole });
    await h.kill();

    // SP_DSH_05_04 the log directory cannot be made: the fallback serves and the program starts
    // a prepared home, outside the directory a launch clears
    const home = path.join(OUT_DIR, 'run', 'files_nolog_home');
    rmrf(home);
    fs.mkdirSync(placesOf(home).tmp, { recursive: true });
    fs.writeFileSync(path.join(placesOf(home).tmp, 'circuit'), 'not a directory');
    h = await launchCore('files_nolog', { home });
    const fallback = h.own.info.logDirectory;
    const there = await seam(h, 'log.append', { fileName: 'shell-layer.log', text: 'kept\n' });
    T.ck('logDirectoryFallback', fallback === path.join(placesOf(home).data, 'org.circuitjs1.desktop', 'logs') + '/' && !there.refused
      && fs.readFileSync(path.join(fallback, 'shell-layer.log'), 'utf8') === 'kept\n' && fs.existsSync(path.join(fallback, 'shell-core.log')) && (await look(h)).tabs >= 1, { fallback, there });
    await h.kill();

    // the native dialogs themselves: shown as a window of their own, one per window of the program
    h = await launchCore('files_native', { answers: false });
    const frame = h.own.frame;
    const others = () => frames(true).filter((f) => f.id !== frame);
    const ask = (op, args) => h.ev(`(function () { window.__choice = null; CircuitShell.call(${JSON.stringify(op)}, ${JSON.stringify(args)}).then(function (r) { window.__choice = r; }, function (e) { window.__choice = { refused: e.code }; }); return 1; })()`);
    const choice = () => until(() => h.ev('window.__choice'), 5000);
    await ask('files.chooseOpen', {});
    const open = await until(() => others()[0], 8000);
    const second = await seam(h, 'files.chooseSave', { suggestedName: 'x.txt' });
    if (open) closeFrame(open.id);
    const closed = await choice();
    T.ck('nativeOpenDialog', !!open && second.refused === 'busy' && closed && closed.path === null && !closed.refused, { open, second, closed, frames: frames(true) });
    await until(() => others().length === 0, 4000);
    await ask('files.chooseSave', { suggestedName: 'circuit.txt' });
    const save = await until(() => others()[0], 8000);
    if (save) keyToFrame(save.id, 'Escape');
    const escaped = await choice();
    T.ck('nativeSaveDialog', !!save && escaped && escaped.path === null && !escaped.refused, { save, escaped, frames: frames(true) });
  } finally { await h.kill(); }
}

// SP_DSH_02_05: an address opened with the system's tool; the handler of the application's links
async function scenLinks(T) {
  // the system's tools are stood in for: no browser is started and no handler is registered
  const tools = path.join(OUT_DIR, 'run', 'links-tools');
  rmrf(tools);
  fs.mkdirSync(tools, { recursive: true });
  const opened = path.join(tools, 'opened'), registered = path.join(tools, 'registered'), fail = path.join(tools, 'fail');
  fs.writeFileSync(path.join(tools, 'xdg-open'), `#!/bin/sh\nprintf '%s\\n' "$@" >> ${JSON.stringify(opened)}\n`, { mode: 0o755 });
  fs.writeFileSync(path.join(tools, 'xdg-mime'), `#!/bin/sh\nprintf '%s\\n' "$*" >> ${JSON.stringify(registered)}\nif [ -e ${JSON.stringify(fail)} ]; then echo 'no desktop database here' >&2; exit 3; fi\n`, { mode: 0o755 });
  const lines = (f) => { try { return fs.readFileSync(f, 'utf8').split('\n').filter(Boolean); } catch (e) { return []; } };
  const h = await launchCore('links', { env: { PATH: tools + path.delimiter + process.env.PATH } });
  try {
    const address = 'https://example.com/a?b=c&d=%20e#f';
    const ok = await seam(h, 'links.openExternal', { url: address });
    const arrived = await until(() => lines(opened).length > 0, 4000);
    const r = {
      file: (await seam(h, 'links.openExternal', { url: 'file:///etc/passwd' })).refused,
      own: (await seam(h, 'links.openExternal', { url: 'circuitjs1://open?ctz=x' })).refused,
      bare: (await seam(h, 'links.openExternal', { url: 'example.com' })).refused,
      long: (await seam(h, 'links.openExternal', { url: 'https://example.com/' + 'a'.repeat(1981) })).refused,
      none: (await seam(h, 'links.openExternal', {})).refused,
      control: (await seam(h, 'links.openExternal', { url: 'https://example.com/\nx' })).refused,
    };
    // a second allowed address after the refused ones: when it has arrived, a refused one
    // that was opened all the same would stand before it in the list
    const second = 'mailto:someone@example.com';
    const ok2 = await seam(h, 'links.openExternal', { url: second });
    const arrived2 = await until(() => lines(opened).length > 1, 4000);
    T.ck('openExternal', !ok.refused && arrived && !ok2.refused && arrived2 && lines(opened).join('|') === address + '|' + second && r.control === 'invalid' && r.file === 'not_allowed' && r.own === 'not_allowed' && r.bare === 'invalid' && r.long === 'invalid' && r.none === 'invalid',
      { ok, opened: lines(opened), ...r });

    const entry = path.join(placesOf(h.home).data, 'applications', 'circuitjs1-desktop.desktop');
    const state = () => seam(h, 'links.handlerState');
    const s0 = await state();
    const on = await seam(h, 'links.setHandler', { on: true });
    const text = fs.existsSync(entry) ? fs.readFileSync(entry, 'utf8') : '';
    const s1 = await state();
    T.ck('handlerOn', s0.supported === true && s0.on === false && on.on === true && text.includes(`\nExec=${CORE_BIN} %u\n`) && text.includes('\nMimeType=x-scheme-handler/circuitjs1;\n') && s1.on === true
      && lines(registered).join('|') === 'default circuitjs1-desktop.desktop x-scheme-handler/circuitjs1', { s0, on, text, s1, registered: lines(registered) });
    const off = await seam(h, 'links.setHandler', { on: false });
    const s2 = await state();
    T.ck('handlerOff', off.on === false && !fs.existsSync(entry) && s2.on === false && (await seam(h, 'links.setHandler', { on: 'yes' })).refused === 'invalid', { off, s2 });
    fs.writeFileSync(fail, '');
    const failed = await seam(h, 'links.setHandler', { on: true });
    T.ck('failedRegistrationRemovesTheFile', failed.refused === 'io_error' && /xdg-mime ended with/.test(failed.message) && failed.message.includes('no desktop database here') && !fs.existsSync(entry) && (await state()).on === false, failed);
  } finally { await h.kill(); }
}

// ---------------------------------------------------------------- the move of the old profile
const OLD_STORE = ['.config', 'CircuitSimulator', 'Default', 'Local Storage', 'leveldb'];
const FIXTURES = path.join(PROJECT, 'src-tauri', 'tests', 'fixtures');
const MOVE_MARK = 'shell.profileMoved';
const MOVE_ROOM = 262144;
/** The names and contents of a store's files: the old profile must come out of a start unchanged. */
const storeDigest = (dir) => fs.readdirSync(dir).sort().map((f) => f + ' ' + crypto.createHash('sha256').update(fs.readFileSync(path.join(dir, f))).digest('hex')).join('\n');
/** The record of the move in the state file of the core, or null. */
function moveState(home) {
  try { return JSON.parse(fs.readFileSync(path.join(placesOf(home).data, 'org.circuitjs1.desktop', 'shell-state.json'), 'utf8')).profileMove; } catch (e) { return null; }
}
const storedItems = (h, keys) => h.ev(`(function () { var o = {}; ${JSON.stringify(keys)}.forEach(function (k) { o[k] = localStorage.getItem(k); }); return o; })()`);
/** A new scratch home with an old store: a copy of a fixture, or what `make` puts at the store's path. */
function homeWithOldStore(name, fixture, make) {
  const home = path.join(OUT_DIR, 'homes', name);
  rmrf(home);
  const store = path.join(home, ...OLD_STORE);
  fs.mkdirSync(path.dirname(store), { recursive: true });
  if (fixture) fs.cpSync(path.join(FIXTURES, fixture), store, { recursive: true }); else make(store);
  return { home, store };
}
/** Ends a run so that the engine has stored the page's storage. */
async function endRun(h) { await sleep(2000); await h.quit(); }

async function scenProfile(T) {
  // 1. a first start moves the old profile: every item the old page saw is in the new store
  const page = JSON.parse(fs.readFileSync(path.join(FIXTURES, 'old-store-table.json'), 'utf8')).items;
  const keys = Object.keys(page);
  const trial = keys.filter((k) => /^(trial\.|table\.|ключ)/.test(k));
  const a = homeWithOldStore('profile-move', 'old-store-table');
  const before = storeDigest(a.store);
  let h = await launchCore('profile_move', { home: a.home });
  try {
    const move = h.own.info.profileMove;
    T.ck('moveIsDone', move.state === 'done' && move.written === keys.length && move.leftOut.length === 0 && move.skipped.length === 0, move);
    const got = await storedItems(h, keys.concat([MOVE_MARK]));
    T.ck('everyOldItemIsStored', keys.every((k) => got[k] !== null) && trial.length >= 10 && trial.every((k) => got[k] === page[k]),
      { missing: keys.filter((k) => got[k] === null), differs: trial.filter((k) => got[k] !== page[k]) });
    const mark = JSON.parse(got[MOVE_MARK] || 'null');
    T.ck('markHoldsTheOutcome', mark && mark.written === keys.length && Array.isArray(mark.leftOut) && mark.leftOut.length === 0 && /^\d{4}-/.test(mark.at), mark);
    T.ck('secondReportRefused', (await seam(h, 'profile.moveDone', { written: 0, leftOut: [] })).refused === 'not_allowed');
    T.ck('badReportIsInvalid', (await seam(h, 'profile.moveDone', { written: 'all' })).refused === 'invalid');
    // the start notices come one after the other and the launcher has closed the last of
    // them where there is one; a second for a page that had none to close
    await sleep(1000);
    const quiet = await h.own.dialogs();
    T.ck('nothingToTell', !hasText(quiet, 'The settings and circuits of the previous version were moved.') && !hasText(quiet, 'The settings and circuits of the previous version could not be moved'), quiet);
    const st = moveState(a.home);
    T.ck('stateFileSaysDone', st && st.state === 'done' && st.written === keys.length && typeof st.at === 'string', st);
    T.ck('oldStoreUnchanged', storeDigest(a.store) === before);
    T.ck('noScratchCopyLeft', !fs.existsSync(path.join(placesOf(a.home).data, 'org.circuitjs1.desktop', 'old-store-copy')));
    await h.ev("localStorage.setItem('trial.latin', 'changed after the move'), 1");
    await endRun(h);

    // 2. the state file is lost while the store holds the mark: the old store is read again,
    //    the step writes nothing and reports what the mark holds
    fs.rmSync(path.join(placesOf(a.home).data, 'org.circuitjs1.desktop', 'shell-state.json'));
    h = await launchCore('profile_mark', { again: h });
    const again = h.own.info.profileMove;
    const kept = await storedItems(h, ['trial.latin']);
    T.ck('reportedFromTheMark', again.state === 'done' && again.written === keys.length && logLines(a.home).some((l) => l.includes('gets the move of the old profile')), again);
    T.ck('dataAfterTheMoveIsKept', kept['trial.latin'] === 'changed after the move', kept);
    T.ck('oldStoreUnchangedAgain', storeDigest(a.store) === before);
    await endRun(h);

    // 3. the move runs once: after `done` a start does not look for the old profile
    rmrf(path.join(a.home, '.config', 'CircuitSimulator'));
    const reads = () => logLines(a.home).filter((l) => l.includes('the old profile was read')).length;
    const readsBefore = reads();
    h = await launchCore('profile_once', { again: h });
    T.ck('doneIsNotMovedAgain', h.own.info.profileMove.state === 'done' && reads() === readsBefore, h.own.info.profileMove);
    await h.quit();

    // 4. a try that fails is told and repeated; the old values then replace what the run
    //    without the move stored under the same names
    const b = homeWithOldStore('profile-retry', null, (store) => fs.writeFileSync(store, 'not a store'));
    h = await launchCore('profile_failed', { home: b.home, keepNotice: true });
    const failed = h.own.info.profileMove;
    const TRIED = 'The settings and circuits of the previous version could not be moved';
    let shown = await until(async () => { const d = await h.own.dialogs(); return hasText(d, TRIED) ? d : null; }, 5000) || await h.own.dialogs();
    T.ck('failedTryIsTold', failed.state === 'failed' && /not a directory/.test(failed.reason || '')
      && hasText(shown, TRIED) && !hasText(shown, NOTICE) && shown.some((d) => d.includes('not a directory')), { failed, shown });
    await h.own.pressDialog(localeTexts('OK'));
    // the next message of the start follows it
    shown = await until(async () => { const d = await h.own.dialogs(); return hasText(d, NOTICE) ? d : null; }, 5000) || [];
    T.ck('drawingNoticeFollows', !h.own.info.engine.softwareRenderer || hasText(shown, NOTICE), shown);
    await h.own.pressDialog(localeTexts('OK'));
    await h.ev("localStorage.setItem('trial.latin', 'stored by a run without the move'), 1");
    await endRun(h);
    fs.rmSync(b.store);
    fs.cpSync(path.join(FIXTURES, 'old-store-log'), b.store, { recursive: true });
    h = await launchCore('profile_retry', { again: h });
    const retried = h.own.info.profileMove;
    const replaced = await storedItems(h, ['trial.latin', 'trial.cyr', MOVE_MARK]);
    T.ck('oldValueReplaces', retried.state === 'done' && replaced['trial.latin'] === 'plain ascii value' && replaced['trial.cyr'] === 'Коливальний контур — ґ є ї' && !!replaced[MOVE_MARK],
      { retried, latin: replaced['trial.latin'] });
    const st2 = moveState(b.home);
    T.ck('stateKeepsTheTries', st2 && st2.state === 'done' && st2.tries === 1 && st2.reason === null, st2);
    await h.quit();

    // 5. an old profile that does not fit the new store (text outside ASCII costs two bytes a
    //    character there): the shortest items enter, the room for the page is left free, the
    //    keys left out are named
    const small = [['fit.a', 'small'], ['fit.b', 'мале значення'], ['fit.c', 'x'.repeat(3000)]];
    const big = Array.from({ length: 8 }, (_, n) => ['big.' + n, 'ж'.repeat(420000 + n * 500)]);
    const c = homeWithOldStore('profile-full', null, (store) => {
      const items = path.join(path.dirname(store), 'items.json');
      fs.writeFileSync(items, JSON.stringify(big.concat(small)));
      const made = spawnSync('cargo', ['run', '--quiet', '--manifest-path', path.join(PROJECT, 'src-tauri', 'Cargo.toml'), '--features', 'tauri/custom-protocol',
        '--example', 'write_old_store', '--', items, store], { encoding: 'utf8' });
      fs.rmSync(items);
      if (made.status !== 0) throw new Error('the old store was not written: ' + clip(made.stderr, 600));
    });
    const fullBefore = storeDigest(c.store);
    h = await launchCore('profile_full', { home: c.home, keepNotice: true });
    const full = h.own.info.profileMove;
    const all = small.concat(big).map((i) => i[0]);
    const lengths = await h.ev(`(function () { var o = {}; ${JSON.stringify(all)}.forEach(function (k) { var v = localStorage.getItem(k); o[k] = v === null ? null : v.length; }); return o; })()`);
    const bigIn = big.filter((i) => lengths[i[0]] === i[1].length).map((i) => i[0]);
    T.ck('shortestEnter', full.state === 'done' && small.every((i) => lengths[i[0]] === i[1].length) && bigIn.length >= 3 && bigIn.length <= 6
      && bigIn.join() === big.slice(0, bigIn.length).map((i) => i[0]).join(), { state: full.state, written: full.written, bigIn, leftOut: full.leftOut });
    T.ck('leftOutAreNamed', full.leftOut.length === big.length - bigIn.length && full.leftOut.every((k) => /^big\./.test(k) && lengths[k] === null)
      && full.written === small.length + bigIn.length, { written: full.written, leftOut: full.leftOut });
    // the mark has its place in the room: the room less a few thousand characters is free
    const roomFree = await h.ev(`(function () { try { localStorage.setItem('room.check', new Array(${MOVE_ROOM - 8192} + 1).join('x')); localStorage.removeItem('room.check'); return true; } catch (e) { return e.name; } })()`);
    const fullMark = JSON.parse((await storedItems(h, [MOVE_MARK]))[MOVE_MARK] || 'null');
    T.ck('roomIsFreeAndTheMarkIsSet', roomFree === true && fullMark && fullMark.written === full.written && fullMark.leftOut.join() === full.leftOut.join(), { roomFree, fullMark });
    const NO_ROOM = 'There was no room for these items; they remain in the folder';
    shown = await until(async () => { const d = await h.own.dialogs(); return hasText(d, NO_ROOM) ? d : null; }, 5000) || await h.own.dialogs();
    const told = await h.ev("Array.from(document.querySelectorAll('.gwt-DialogBox')).map(function (d) { return d.innerText; }).join(' ')");
    T.ck('leftOutAreTold', hasText(shown, NO_ROOM) && full.leftOut.every((k) => told.includes(k))
      && told.includes(path.join(c.home, '.config', 'CircuitSimulator')), clip(told, 400));
    const st3 = moveState(c.home);
    T.ck('stateNamesTheLeftOut', st3 && st3.state === 'done' && st3.leftOut.join() === full.leftOut.join(), st3);
    T.ck('fullOldStoreUnchanged', storeDigest(c.store) === fullBefore);
    await h.own.pressDialog(localeTexts('OK'));
    await h.quit();
  } finally { await h.kill(); }
}

// SP_APC_05_02 "a run stays interruptible": while a user run ("Run for") is busy, the page of the
// shell's window goes on — time advances between two reads, frames and timers are served — and a
// pointer press on Stop ends the run within 100 ms. The slices follow each other as page tasks with
// no timer between them (SP_APC_02_08), so this is the check that the engine still serves the rest.
async function scenRunStop(T) {
  const h = await launchCore('runstop');
  try {
    await h.ev('CircuitJS1.setSimRunning(false)');
    const started = await h.ev(`new Promise(function (res) {
      var click = function (el) { el.dispatchEvent(new MouseEvent('click', { bubbles: true, cancelable: true, view: window })); };
      click(document.querySelector('#runForButton'));
      setTimeout(function () {
        var i = document.querySelector('#runForSpan'); i.value = '1000';
        click(i.closest('.gwt-DialogBox').querySelector('button'));
        setTimeout(function () { res(!!document.querySelector('.icon-stop')); }, 300);
      }, 150);
    })`);
    T.ck('runStarted', started === true, started);
    const live = await h.ev(`new Promise(function (res) {
      var t1 = CircuitJS1.getTime(), frames = 0, ticks = 0, on = true;
      var f = function () { if (on) { frames++; requestAnimationFrame(f); } }; requestAnimationFrame(f);
      var iv = setInterval(function () { ticks++; }, 10);
      setTimeout(function () { on = false; clearInterval(iv); res({ t1: t1, t2: CircuitJS1.getTime(), frames: frames, ticks: ticks, stop: !!document.querySelector('.icon-stop') }); }, 200);
    })`);
    T.ck('progressFramesAndTimers', live.stop && live.t2 > live.t1 && live.frames >= 3 && live.ticks >= 4, live);
    await h.ev(`(function () { window.__stopAt = null; window.__stopSeen = null;
      document.addEventListener('mousedown', function () { window.__stopAt = performance.now(); }, { capture: true, once: true });
      var iv = setInterval(function () { if (window.__stopAt !== null && !document.querySelector('.icon-stop')) { window.__stopSeen = performance.now(); clearInterval(iv); } }, 2);
      return 1; })()`);
    await h.own.session.clickElement('.icon-stop');
    await sleep(400);
    const stop = await h.ev('({ at: window.__stopAt, ms: window.__stopSeen === null || window.__stopAt === null ? null : window.__stopSeen - window.__stopAt, t: CircuitJS1.getTime() })');
    await sleep(200);
    const after = await h.ev('CircuitJS1.getTime()');
    T.note('stopMs', stop.ms);
    T.ck('pointerStopWithin100ms', stop.ms !== null && stop.ms < 100 && after === stop.t, { stop, after });
  } finally { await h.kill(); }
}

const SCENARIOS = { engine: scenEngine, window: scenWindow, hidden: scenHidden, runstop: scenRunStop, close: scenClose, question: scenQuestion, starts: scenStarts, program: scenProgram, files: scenFiles, links: scenLinks, profile: scenProfile };

// ---------------------------------------------------------------- the user's own things stay untouched
/**
 * The state of what the layer must never write — the user's profile of the program, registry and
 * handler file: a line per path, so a difference names its path. (A copy of the program the user
 * runs meanwhile changes them too.)
 */
function userState() {
  const home = os.userInfo().homedir;
  const places = ['.config/org.circuitjs1.desktop', '.local/share/org.circuitjs1.desktop', '.cache/org.circuitjs1.desktop', '.circuitjs1/instances',
    '.local/share/applications/circuitjs1-desktop.desktop', '.config/mimeapps.list', '.config/CircuitSimulator/Default/Local Storage/leveldb'].map((p) => path.join(home, p));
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
  // the handle `files_native` leaves a native file dialog open on purpose: its operations wait for a person
  const unended = settleLimits.filter((u) => !u.startsWith('files_native: '));
  RESULTS.layer = { checks: { fileOperationsEnded: { ok: unended.length === 0, info: unended.length ? clip(unended, 1200) : undefined } }, notes: {} };
  log(`  ${unended.length ? 'FAIL' : 'ok  '} layer.fileOperationsEnded${unended.length ? ' — still pending after the handle\'s limit: ' + clip(unended) : ''}`);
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
