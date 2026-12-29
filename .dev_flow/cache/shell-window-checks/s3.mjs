import { launch, start, within, fresh, saver, sleep, xwins, sh, stopAll, closeButton, DIR } from './lib.mjs';
import fs from 'node:fs';
const S = saver(DIR + '/result-s3.json'); let h;
const names = () => xwins().map((w) => w.name);
const tail = (h) => h.log().split('\n').filter(Boolean).map((l) => l.replace(/^\S+ /, '').slice(0, 170));
const R = (n) => `$ 1 0.000005 10 50 5 50 5e-11\nR 96 96 48 96 0 0 40 5 0 0 0.5\nr 96 96 208 96 0 ${n}\ng 208 96 208 128 0 0\n`;
const alerts = async () => { const seen = []; for (let i = 0; i < 4; i++) { const t = await h.alertText(); if (t === null) break; seen.push(t.slice(0, 90)); await h.acceptAlert(); await sleep(400); } return seen; };
try {
  const run = fresh('s3'); h = await launch(run); await h.ready(); const w1 = xwins()[0].id;
  await h.ev(`(function () { var a = document.createElement('a'); a.id = 'p4help'; a.href = 'opampreal.html'; a.target = '_blank'; a.textContent = 'help';
    a.style.cssText = 'position:fixed;left:10px;top:300px;z-index:99999;background:#fff;padding:8px'; document.body.appendChild(a); return 1; })()`);
  await h.click('#p4help'); await sleep(2500); S.put('J.helpOpen', names());
  sh('xdotool', ['windowfocus', w1]); await h.ev("(function () { var c = document.querySelector('canvas'); if (c) c.focus(); return 1; })()");
  await h.keys('\uE009', 'a'); await h.keys('\uE009', 'd'); await sleep(300);
  closeButton(w1); await sleep(1200); const before = (await h.dialogs()).length;
  S.put('J.cancel', [await h.press(['Cancel', 'Скасувати']), before]); await sleep(600);
  S.put('J.afterCancel', [names(), (await h.dialogs()).length, await h.evA('window.__TAURI__.core.invoke("shell", { op: "window.closeReply", args: { decision: "keep" } })')]);
  sh('xdotool', ['windowsize', w1, '1000', '700']); await sleep(800); S.put('L.resized', xwins().map((w) => [w.name, w.w, w.h]));
  closeButton(w1); await sleep(1200); S.put('J.discard', await h.press(['Discard Changes', 'Відкинути зміни'])); await sleep(2500);
  S.put('J.afterDiscard', { names: names(), alive: h.alive(), state: fs.readdirSync(run + '/home/config').concat(fs.readdirSync(run + '/home/data')) });
  await h.quit();
  // L: the size of the first window is back; H: second starts with a link and with a file
  h = await launch(run); await h.ready(); S.put('L.back', xwins().map((w) => [w.name, w.w, w.h]));
  const A = await h.ev(`LZString.compressToEncodedURIComponent(${JSON.stringify(R(1001))})`); const first = await h.look(); S.put('H.before', first);
  let s2 = start(run, ['circuitjs1://open?ctz=' + A]); S.put('H.linkExit', await within(s2.exit, 8000)); await sleep(1500); S.put('H.link', await h.look());
  fs.writeFileSync(run + '/c1002.txt', R(1002)); s2 = start(run, [run + '/c1002.txt']); S.put('H.fileExit', await within(s2.exit, 8000)); await sleep(1500); S.put('H.fileAlerts', await alerts()); S.put('H.file', await h.look());
  s2 = start(run, ['file://' + run + '/c1002.txt', '--flag', 'relative.txt']); S.put('H.mixedExit', await within(s2.exit, 8000)); await sleep(1500); S.put('H.mixedAlerts', await alerts()); S.put('H.mixed', await h.look());
  // I: the link limit of a second start
  for (const n of [30000, 30001, 60000, 120000]) { const head = 'circuitjs1://open?ctz=' + A + '&pad='; const link = head + 'x'.repeat(n - head.length);
    s2 = start(run, [link]); const exit = await within(s2.exit, 8000); await sleep(1500); const alert = await alerts();
    S.put('I.' + n, { exit: exit.code === undefined ? exit : exit.code, alert, look: await h.look() }); }
  S.put('log', tail(h)); await h.quit();
  // first start with a link, fresh profile
  const run2 = fresh('s3b'); h = await launch(run2, {}, ['circuitjs1://open?ctz=' + A + '&running=true']); await h.ready(); await sleep(1000);
  S.put('H.firstStart', [await h.look(), await h.ev('CircuitJS1.isRunning()')]); S.put('log2', tail(h));
} catch (e) { S.put('error', String(e && e.stack || e)); if (h) S.put('logAtError', tail(h)); }
finally { if (h) await h.quit(); stopAll(); }
process.exit(0);
