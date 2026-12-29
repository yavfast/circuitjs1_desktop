import { launch, fresh, saver, sleep, xwins, sh, stopAll, DIR } from './lib.mjs';
const S = saver(DIR + '/result-s1.json'); let h;
try {
  const run = fresh('s1'); h = await launch(run); S.put('namesAtStart', xwins()); await h.ready();
  S.put('A.provider', await h.ev('[CircuitShell.provider, CircuitShell.available, location.href, document.title]'));
  S.put('A.hello', await h.evA("CircuitShell.call('app.hello', {})"));
  S.put('A.api', await h.ev("[Object.keys(CircuitJS1).filter(function (k) { return /log|export|modif|unsaved/i.test(k); }), CircuitJS1.getElementCount()]"));
  S.put('A.dialogs', await h.ev("Array.from(document.querySelectorAll('.gwt-DialogBox')).map(function (d) { return d.innerText.slice(0, 300); })"));
  S.put('A.renderer', await h.ev("[localStorage.getItem('shellSoftwareDrawNoticeShown'), Object.keys(localStorage)]"));
  S.put('A.okPressed', await h.ev("(function () { var b = Array.from(document.querySelectorAll('.gwt-DialogBox button')); if (b.length) b[0].click(); return b.map(function (x) { return x.innerText; }); })()"));
  await sleep(300);
  S.put('A.dialogsAfter', await h.ev("document.querySelectorAll('.gwt-DialogBox').length"));
  await h.ev('CircuitJS1.setSimRunning(true)'); const t0 = await h.ev('CircuitJS1.getTime()'); await sleep(1500);
  S.put('A.sim', [t0, await h.ev('CircuitJS1.getTime()'), await h.ev('CircuitJS1.isRunning()')]);
  S.put('B.names', xwins());
  const inv = (op, args) => h.evA('window.__TAURI__.core.invoke("shell", ' + JSON.stringify({ op, args }) + ')');
  S.put('C.unknown', await inv('nope.op', {}));
  S.put('C.filesRead', await inv('files.read', { path: '/etc/hostname' }));
  S.put('C.title301', await inv('window.setTitle', { title: 'x'.repeat(301) }));
  S.put('C.closeReply', await inv('window.closeReply', { decision: 'keep' }));
  S.put('C.otherCommand', await h.evA('window.__TAURI__.core.invoke("plugin:dialog|message", { message: "x" })'));
  S.put('C.titleOk', await inv('window.setTitle', { title: 'Перевірка — p4' })); await sleep(300);
  S.put('C.names', xwins());
  await h.ev("(function () { setTimeout(function () { location.href = 'https://example.com/'; }, 50); return 1; })()"); await sleep(1500);
  S.put('D.href', await h.ev('location.href'));
  const ticks = () => h.evA('new Promise(function (r) { var n = 0, t = setInterval(function () { n++; }, 16); setTimeout(function () { clearInterval(t); r(n); }, 2000); })');
  const w = xwins()[0];
  const vis = (await ticks()).ok; sh('xdotool', ['windowunmap', w.id]); await sleep(1500);
  const hid = (await ticks()).ok; const hiddenFlag = await h.ev('document.hidden'); sh('xdotool', ['windowmap', w.id]); await sleep(500);
  S.put('E.ticks', { visible: vis, hidden: hid, documentHidden: hiddenFlag, after: (await ticks()).ok });
  S.put('log', h.log().split('\n').map((l) => l.slice(0, 220)));
} catch (e) { S.put('error', String(e && e.stack || e)); }
finally { if (h) await h.quit(); stopAll(); }
process.exit(0);
