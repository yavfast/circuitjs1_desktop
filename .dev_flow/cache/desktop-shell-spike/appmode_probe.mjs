// Probe of a Chromium --app window: what the page gets there. usage: xvfb-run -a node appmode_probe.mjs <site dir> <work dir>
import http from 'node:http';
import fs from 'node:fs';
import path from 'node:path';
import { spawn, execSync, execFileSync } from 'node:child_process';

const [SITE, WORK] = process.argv.slice(2);
const sleep = (ms) => new Promise((r) => setTimeout(r, ms));
const out = (k, v) => console.log(`${k}: ${typeof v === 'string' ? v : JSON.stringify(v)}`);
const TYPES = { '.html': 'text/html', '.js': 'text/javascript', '.css': 'text/css', '.json': 'application/json', '.png': 'image/png', '.txt': 'text/plain' };

const server = http.createServer((req, res) => {
  const p = path.join(SITE, decodeURIComponent(req.url.split('?')[0]));
  if (!p.startsWith(SITE) || !fs.existsSync(p) || fs.statSync(p).isDirectory()) { res.writeHead(404); res.end(); return; }
  res.writeHead(200, { 'content-type': TYPES[path.extname(p)] || 'application/octet-stream' });
  fs.createReadStream(p).pipe(res);
});
await new Promise((r) => server.listen(18732, '127.0.0.1', r));
const URL0 = 'http://127.0.0.1:18732/circuitjs.html';
const env = { ...process.env, XDG_SESSION_TYPE: 'x11' }; delete env.WAYLAND_DISPLAY;
const args = (url) => ['--ozone-platform=x11', `--app=${url}`, `--user-data-dir=${WORK}/udd2`, '--no-first-run', '--no-default-browser-check', '--remote-debugging-port=18733', '--window-size=1000,650'];
const chrome = spawn('chromium', args(URL0), { env, stdio: 'ignore' });
let exited = null; chrome.on('exit', (c) => { exited = c; });

const targets = async () => (await (await fetch('http://127.0.0.1:18733/json')).json()).filter((t) => t.type === 'page');
for (let i = 0; i < 60; i++) { try { if ((await targets()).length) break; } catch {} await sleep(500); }
await sleep(6000);
const page = (await targets())[0];
const ws = new WebSocket(page.webSocketDebuggerUrl);
await new Promise((r) => { ws.onopen = r; });
let id = 0; const pending = new Map(); const events = [];
ws.onmessage = (m) => { const d = JSON.parse(m.data); if (d.id) pending.get(d.id)?.(d); else events.push(d); };
const cdp = (method, params = {}) => new Promise((r) => { const i = ++id; pending.set(i, r); ws.send(JSON.stringify({ id: i, method, params })); });
const ev = async (expression, userGesture = false) => { const r = await cdp('Runtime.evaluate', { expression, returnByValue: true, userGesture, awaitPromise: true }); return r.result?.exceptionDetails ? `EXC ${r.result.exceptionDetails.exception?.description || r.result.exceptionDetails.text}` : r.result?.result?.value; };
const wins = () => { try { return execSync('xdotool search --onlyvisible --name . 2>/dev/null | while read w; do echo "$(xdotool getwindowname $w) [$(xdotool getwindowgeometry $w | grep -o "Geometry.*")]"; done | sort -u', { encoding: 'utf8' }).trim().split('\n'); } catch { return []; } };

await cdp('Page.enable');
out('title', await ev('document.title'));
out('display_mode', await ev("['standalone','minimal-ui','browser','fullscreen'].filter(m=>matchMedia('(display-mode: '+m+')').matches).join(',')"));
out('secure_context', await ev('isSecureContext'));
out('file_pickers', await ev("['showOpenFilePicker','showSaveFilePicker','showDirectoryPicker'].filter(k=>k in window).join(',')"));
out('nw_defined', await ev("typeof nw"));
out('sync_xhr', await ev("(function(){var x=new XMLHttpRequest();x.open('GET','/package.json',false);x.send();return x.status+' len='+x.responseText.length})()"));
out('outer_before', await ev('outerWidth+"x"+outerHeight'));
await ev('window.resizeTo(420,300)'); await sleep(800);
out('outer_after_resizeTo_420x300', await ev('outerWidth+"x"+outerHeight'));
out('window_open_returns', await ev("(function(){var w=window.open('about.html','_blank','width=420,height=320');return w?'window':'null'})()", true));
await sleep(2500);
out('targets_after_open', (await targets()).map((t) => t.url.replace('http://127.0.0.1:18732', '')));
out('x_windows', wins());
try { execFileSync('import', ['-window', 'root', `${WORK}/shot_two.png`]); } catch {}
// second start on the same profile
const second = spawn('chromium', args('http://127.0.0.1:18732/circuitjs.html?second=1').filter((a) => !a.startsWith('--remote-debugging')), { env, stdio: 'ignore' });
const t0 = Date.now(); let secondExit = 'still running after 6 s';
second.on('exit', (c) => { secondExit = `exit ${c} after ${Date.now() - t0} ms`; });
await sleep(6000);
out('second_start', secondExit);
out('targets_after_second_start', (await targets()).map((t) => t.url.replace('http://127.0.0.1:18732', '')));
// close prompt: beforeunload after a user gesture, then ask the window to close
await ev("window.addEventListener('beforeunload',function(e){e.preventDefault();e.returnValue='x';});'set'");
await cdp('Input.dispatchMouseEvent', { type: 'mousePressed', x: 500, y: 400, button: 'left', clickCount: 1 });
await cdp('Input.dispatchMouseEvent', { type: 'mouseReleased', x: 500, y: 400, button: 'left', clickCount: 1 });
events.length = 0;
cdp('Page.close');
await sleep(2500);
const dlg = events.find((e) => e.method === 'Page.javascriptDialogOpening');
out('close_prompt', dlg ? `${dlg.params.type}: "${dlg.params.message}"` : 'no dialog');
if (dlg) { await cdp('Page.handleJavaScriptDialog', { accept: false }); await sleep(800); out('page_alive_after_stay', (await ev('1+1')) === 2); }
// close every window; does the browser process end?
for (const t of await targets()) { try { await fetch(`http://127.0.0.1:18733/json/close/${t.id}`); } catch {} }
await sleep(1500);
try { const d2 = events.filter((e) => e.method === 'Page.javascriptDialogOpening').length; if (d2 > (dlg ? 1 : 0)) await cdp('Page.handleJavaScriptDialog', { accept: true }); } catch {}
await sleep(5000);
out('browser_exit_after_last_window', exited === null ? 'still running' : `exit ${exited}`);
try { ws.close(); } catch {}
if (exited === null) chrome.kill('SIGTERM');
try { second.kill('SIGTERM'); } catch {}
server.close();
await sleep(1500);
process.exit(0);
