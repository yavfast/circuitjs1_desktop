import { launch, start, within, fresh, saver, sleep, xwins, sh, stopAll, closeButton, coreLog, DIR } from './lib.mjs';
const S = saver(DIR + '/result-s6.json'); let h;
const all = () => sh('xdotool', ['search', '--onlyvisible', '--name', '']).split('\n').filter(Boolean).map((id) => ({ id, name: sh('xdotool', ['getwindowname', id]), geo: sh('xdotool', ['getwindowgeometry', id]).replace(/\s+/g, ' ').slice(-22) })).filter((w) => !/1400x900|1x1$/.test(w.geo));
const tail = (run) => coreLog(run).split('\n').filter(Boolean).map((l) => l.replace(/^\S+ /, '').slice(0, 170));
const plain = { TAURI_WEBVIEW_AUTOMATION: '' };
try {
  // M: an engine older than the floor
  let run = fresh('s6m'); let p = start(run, [], { ...plain, CIRCUITJS_SHELL_TEST_ENGINE: '2.40.1' }); await sleep(3500);
  let w = all(); S.put('M.windows', w); sh('import', ['-window', 'root', DIR + '/shot-m.png']);
  if (w[0]) closeButton(w[0].id); S.put('M.exit', await within(p.exit, 6000)); S.put('M.state', [require_ls(run + '/home/data'), tail(run)]);
  stopAll(); await sleep(500);
  // Q: the native question of the close flow, no scripted answers
  run = fresh('s6q'); h = await launch(run); await h.ready(); const w1 = xwins()[0].id;
  const block = () => h.ev('(function () { setTimeout(function () { var t = Date.now(); while (Date.now() - t < 6000) {} }, 100); return 1; })()');
  await block(); await sleep(400); closeButton(w1); await sleep(4300); w = all(); S.put('Q.question', w); sh('import', ['-window', 'root', DIR + '/shot-q.png']);
  let q = w.find((x) => x.id !== w1); if (q) closeButton(q.id); await sleep(3500); S.put('Q.afterDialogClosed', [all().map((x) => x.name), h.alive()]);
  await block(); await sleep(400); closeButton(w1); await sleep(4300); q = all().find((x) => x.id !== w1);
  if (q) { sh('xdotool', ['windowfocus', q.id]); await sleep(200); sh('xdotool', ['key', 'Return']); } await sleep(3500); S.put('Q.afterReturn', [all().map((x) => x.name), h.alive()]);
  await h.quit(); h = null; stopAll(); await sleep(500);
  // N: no session bus
  run = fresh('s6n'); const nobus = { ...plain, DBUS_SESSION_BUS_ADDRESS: 'unix:path=/nonexistent/bus' };
  const a = start(run, [], nobus); await sleep(5000); const b = start(run, [], nobus); await sleep(6000);
  S.put('N', { windows: all().length, alive: sh('pgrep', ['-f', 'target/debug/circuitjs1-desktop']).split('\n').filter(Boolean).length, errA: (await within(a.exit, 100)), log: tail(run) }); stopAll(); await sleep(800);
  // O: two starts at once
  run = fresh('s6o'); const o1 = start(run, ['/tmp/p4-a.txt'], plain), o2 = start(run, ['/tmp/p4-b.txt'], plain); await sleep(9000);
  S.put('O', { windows: all().length, alive: sh('pgrep', ['-f', 'target/debug/circuitjs1-desktop']).split('\n').filter(Boolean).length, exits: [await within(o1.exit, 100), await within(o2.exit, 100)].map((x) => x.code === undefined ? 'running' : x.code), log: tail(run) }); stopAll(); await sleep(800);
  // SW: software drawing (the virtual display draws in software)
  run = fresh('s6s'); h = await launch(run); await h.ready(); await sleep(800);
  const sw = async () => ({ renderer: (await h.evA("CircuitShell.call('app.hello', {})")).ok.engine.softwareRenderer, dialogs: (await h.dialogs()).filter((d) => !/^(Controls|Adjustable)/.test(d)), pref: await h.ev("localStorage.getItem('shellSoftwareDrawNoticeShown')"),
    marker: await h.evA("fetch('p4-marker.txt').then(function (r) { return r.status; }, function (e) { return String(e); })"), warned: await h.ev("JSON.stringify(CircuitJS1.getLastLogs(60)).split('Drawing is not accelerated').length - 1") });
  S.put('SW.first', await sw()); S.put('SW.pressed', await h.press(['OK', 'Ok', 'ОК', 'Гаразд', 'Закрити', 'Close'])); await sleep(400); S.put('SW.afterOk', (await sw()).dialogs); await sleep(1500); await h.quit();
  h = await launch(run); await h.ready(); await sleep(800); S.put('SW.second', await sw());
} catch (e) { S.put('error', String(e && e.stack || e)); }
finally { if (h) await h.quit(); stopAll(); }
process.exit(0);
function require_ls(d) { try { return sh('ls', ['-A', d]); } catch (e) { return String(e); } }
