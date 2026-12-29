import { start, within, fresh, saver, sleep, sh, stopAll, coreLog, DIR } from './lib.mjs';
const S = saver(DIR + '/result-s5.json');
const all = () => sh('xdotool', ['search', '--onlyvisible', '--name', '']).split('\n').filter(Boolean).map((id) => [id, sh('xdotool', ['getwindowname', id]), sh('xdotool', ['getwindowgeometry', id]).replace(/\s+/g, ' ').slice(-30)]);
try {
  const run = fresh('s5'); const p = start(run, [], { TAURI_WEBVIEW_AUTOMATION: '' }); await sleep(9000); S.put('started', all());
  const s2 = start(run, ['circuitjs1://open?ctz=' + 'x'.repeat(60000)], { TAURI_WEBVIEW_AUTOMATION: '' }); S.put('secondExit', await within(s2.exit, 8000)); await sleep(2500);
  S.put('afterTooLong', all());
  sh('import', ['-window', 'root', run + '/shot.png']);
  S.put('log', coreLog(run).split('\n').map((l) => l.slice(25, 200)));
} catch (e) { S.put('error', String(e && e.stack || e)); }
finally { stopAll(); }
process.exit(0);
