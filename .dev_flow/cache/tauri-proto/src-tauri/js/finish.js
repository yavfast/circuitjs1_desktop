// End of the probe in the Tauri window: the cost of a call to the core, a few
// facts of the page's environment, then the result goes to the core.
window.__protoFinish = async function (out) {
  var inv = window.__TAURI__.core.invoke, i, r;
  var r2 = function (x) { return Math.round(x * 100) / 100; };
  var t = performance.now();
  for (i = 0; i < 200; i++) await inv('ping', { text: 'x' });
  var pingMs = (performance.now() - t) / 200;
  var big = new Array(1024 * 1024 + 1).join('a');
  t = performance.now();
  for (i = 0; i < 5; i++) r = await inv('echo', { text: big });
  var mbMs = (performance.now() - t) / 5;
  var ls;
  try { localStorage.setItem('protoKey', '1'); ls = localStorage.getItem('protoKey') === '1'; } catch (e) { ls = String(e); }
  var a = new Audio();
  out.env = {
    origin: location.origin, localStorage: ls, print: typeof window.print,
    wav: a.canPlayType('audio/wav'), ogg: a.canPlayType('audio/ogg'), mp3: a.canPlayType('audio/mpeg'),
    audioContext: typeof (window.AudioContext || window.webkitAudioContext),
    ipcPingMs: r2(pingMs), ipcEcho1MbMs: r2(mbMs), echoOk: r.length === big.length
  };
  await inv('probe_result', { json: JSON.stringify(out, null, 1) });
};
