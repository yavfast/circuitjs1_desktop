import { launch, fresh, saver, sleep, sh, stopAll, DIR } from './lib.mjs';
const S = saver(DIR + '/result-s4.json'); let h;
const all = () => sh('xdotool', ['search', '--onlyvisible', '--name', '']).split('\n').filter(Boolean).map((id) => [sh('xdotool', ['getwindowname', id]), sh('xdotool', ['getwindowgeometry', id]).replace(/\s+/g, ' ').slice(-30)]);
try {
  const run = fresh('s4'); h = await launch(run); await h.ready();
  await h.ev("(function () { CircuitShell.on('open', function (p) { window.__seen = (window.__seen || []).concat([p]); }); setTimeout(function () { window.__r = 'before'; alert('p4 alert'); window.__r = 'after'; }, 100); return 1; })()"); await sleep(1500);
  S.put('alert', { text: await h.alertText(), wins: all() }); S.put('accept', await h.acceptAlert()); await sleep(300);
  S.put('after', [await h.ev('window.__r'), all().length]);
} catch (e) { S.put('error', String(e && e.stack || e)); }
finally { if (h) await h.quit(); stopAll(); }
process.exit(0);
