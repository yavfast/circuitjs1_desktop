import { launch, fresh, saver, sleep, stopAll, DIR } from './lib.mjs';
const S = saver(DIR + '/result-s7.json'); let h;
const probe = "CircuitShell.call('app.hello', {}).then(function (i) { return fetch('p4-marker.txt').then(function (r) { return r.status + ' ' + r.statusText; }, function (e) { return 'failed ' + e; }).then(function (t) { return { engine: i.engine, marker: t, dialogs: Array.from(document.querySelectorAll('.gwt-DialogBox')).map(function (d) { return d.innerText.replace(/\\s+/g, ' ').slice(0, 120); }).slice(2), pref: localStorage.getItem('shellSoftwareDrawNoticeShown') }; }); })";
try {
  for (const [name, env] of [['default', {}], ['software', { LIBGL_ALWAYS_SOFTWARE: '1' }]]) {
    h = await launch(fresh('s7' + name), env); await h.ready(); await sleep(800); S.put(name, await h.evA(probe)); await h.quit(); h = null; await sleep(500); }
} catch (e) { S.put('error', String(e && e.stack || e)); }
finally { if (h) await h.quit(); stopAll(); }
process.exit(0);
