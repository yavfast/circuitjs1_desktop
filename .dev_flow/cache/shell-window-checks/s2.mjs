import { launch, fresh, saver, sleep, xwins, sh, stopAll, closeButton, DIR } from './lib.mjs';
import fs from 'node:fs';
const S = saver(DIR + '/result-s2.json'); let h;
const names = () => xwins().map((w) => w.name);
try {
  const run = fresh('s2'); const answers = run + '/answers'; fs.writeFileSync(answers, 'wait\nclose\n');
  h = await launch(run, { CIRCUITJS_SHELL_TEST_ANSWERS: answers }); await h.ready();
  // a fresh profile on a virtual display shows the software-drawing notice: it is answered first
  await sleep(1500); S.put('notice', await h.press(['OK'])); await sleep(400);
  const w1 = xwins()[0].id;
  // F: a second application window
  S.put('F.open', await h.evA("CircuitShell.call('window.open', {})")); await sleep(6000);
  S.put('F.names', names()); const w2 = (xwins().find((w) => w.id !== w1) || {}).id;
  // G: links that ask for a new window
  await h.ev(`(function () { [['p4help', 'opampreal.html'], ['p4ext', 'https://example.com/'], ['p4app', 'circuitjs.html']].forEach(function (p, i) {
    var a = document.createElement('a'); a.id = p[0]; a.href = p[1]; a.target = '_blank'; a.textContent = p[0];
    a.style.cssText = 'position:fixed;left:' + (10 + 120 * i) + 'px;top:300px;z-index:99999;background:#fff;padding:8px'; document.body.appendChild(a); }); return 1; })()`);
  await h.click('#p4help'); await sleep(2500); S.put('G.help', names());
  const help = (xwins().find((w) => w.id !== w1 && w.id !== w2) || {}).id;
  await h.click('#p4ext'); await sleep(1200); await h.click('#p4app'); await sleep(1200); S.put('G.refused', names());
  S.put('G.scriptOpen', await h.ev("(function () { var w = window.open('about.html', '_blank'); return w ? 'opened' : 'null'; })()")); await sleep(1500); S.put('G.afterScriptOpen', names());
  // J: close buttons
  closeButton(help); await sleep(800); S.put('J.helpClosed', names());
  closeButton(w2); await sleep(1500); S.put('J.w2Closed', names());
  for (const w of xwins()) if (w.id !== w1) { closeButton(w.id); } await sleep(1000);
  // modify the document of w1
  sh('xdotool', ['windowfocus', w1]); await h.ev("(function () { var c = document.querySelector('canvas'); if (c) { c.focus(); } return document.activeElement.tagName; })()");
  const n0 = await h.ev('CircuitJS1.getElementCount()');
  try { await h.keys('\uE009', 'a'); await h.keys('\uE009', 'd'); } catch (e) { S.put('J.keysError', String(e)); }
  await sleep(300); let d = (await h.docs()).find((x) => x.active);
  S.put('J.modified', [n0, await h.ev('CircuitJS1.getElementCount()'), d && d.modified]);
  if (!(d && d.modified)) { S.put('J.edit', await h.ev(`CircuitJS1Agent.call('applyEdits', JSON.stringify({ edits: [{ op: 'add', type: 'ResistorElm', start: { x: 2, y: 2 }, end: { x: 5, y: 2 } }] }))`)); d = (await h.docs()).find((x) => x.active); S.put('J.modified2', d && d.modified); }
  closeButton(w1); await sleep(1200); S.put('J.prompt', (await h.dialogs()).slice(-1));
  // Enter answers nothing; Escape is Cancel (the keys go to the prompt, not to a dialog under it)
  await h.key('\uE007'); await sleep(400); S.put('J.afterEnter', [(await h.dialogs()).length, names().length]);
  await h.key('\uE00C'); S.put('J.cancel', 'Escape'); await sleep(600);
  S.put('J.afterCancel', [names(), (await h.dialogs()).length, await h.evA('window.__TAURI__.core.invoke("shell", { op: "window.closeReply", args: { decision: "keep" } })')]);
  // K: the page does not answer within the limit
  await h.click('#p4help'); await sleep(2000); S.put('K.helpOpen', names());
  const block = () => h.ev('(function () { setTimeout(function () { var t = Date.now(); while (Date.now() - t < 6000) {} }, 100); return 1; })()');
  await block(); await sleep(400); closeButton(w1); await sleep(8000);
  S.put('K.wait', { asked: fs.existsSync(answers + '.asked') ? fs.readFileSync(answers + '.asked', 'utf8') : null, names: names(), dialogs: (await h.dialogs()).length });
  await block(); await sleep(400); closeButton(w1); await sleep(5000);
  S.put('K.close', { asked: fs.readFileSync(answers + '.asked', 'utf8'), names: names(), alive: h.alive() });
  S.put('log', h.log().split('\n').map((l) => l.slice(0, 200)));
} catch (e) { S.put('error', String(e && e.stack || e)); if (h) S.put('log', h.log().split('\n').map((l) => l.slice(0, 200))); }
finally { if (h) await h.quit(); stopAll(); }
process.exit(0);
