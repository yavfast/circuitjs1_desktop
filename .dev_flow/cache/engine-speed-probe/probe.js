// Engine speed probe: the same script runs in Chromium and in WebKitGTK.
// For each circuit: idle frame cost (synchronous render) and a free run
// (frames per second, solver steps per wall second). Posts JSON to /result.
(function () {
  var CIRCUITS = ['lrc.txt', '555square.txt', 'alu74181.txt', 'multiplier4.txt', 'qam-256.txt'];
  var WARM_MS = 2000, RUN_MS = 4000;
  var sleep = function (ms) { return new Promise(function (r) { setTimeout(r, ms); }); };
  var med = function (a) { var b = a.slice().sort(function (x, y) { return x - y; }); return Math.round(b[Math.floor(b.length / 2)] * 100) / 100; };
  var out = { ua: navigator.userAgent, dpr: window.devicePixelRatio, inner: [innerWidth, innerHeight], visibility: document.visibilityState, circuits: {}, errors: [] };
  window.addEventListener('error', function (e) { out.errors.push(String(e.message)); });

  function bigCanvas() {
    return Array.prototype.slice.call(document.querySelectorAll('canvas')).sort(function (a, b) { return b.width * b.height - a.width * a.height; })[0];
  }
  function idleOnce() {
    var c = bigCanvas();
    var t = performance.now(); CircuitJS1Agent.debugCanvasPixels(); var all = performance.now() - t;
    var cp = document.createElement('canvas'); cp.width = c.width; cp.height = c.height; cp.getContext('2d').drawImage(c, 0, 0);
    t = performance.now(); cp.toDataURL('image/png');
    return Math.max(0, all - (performance.now() - t));
  }
  // rAF rate with nothing else going on: tells whether the window is presented at all
  async function rafRate() {
    var n = 0, on = true;
    (function tick() { if (!on) return; n++; requestAnimationFrame(tick); })();
    await sleep(1000); on = false; return n;
  }
  async function one(name) {
    var rec = {};
    var text = await (await fetch('circuitjs1/circuits/' + name)).text();
    CircuitJS1.setSimRunning(false);
    CircuitJS1.importCircuit(text, false);
    await sleep(500);
    var c = bigCanvas(); rec.canvas = [c.width, c.height];
    try {
      idleOnce(); idleOnce();
      var f = []; for (var k = 0; k < 7; k++) f.push(idleOnce());
      rec.idleFrameMs = med(f);
    } catch (e) { rec.idleError = String(e); }
    var frames = [];
    CircuitJS1.onupdate = function () { frames.push(performance.now()); };
    CircuitJS1.setSimRunning(true);
    await sleep(WARM_MS);
    frames.length = 0;
    var t0 = CircuitJS1.getTime(), w0 = performance.now();
    await sleep(RUN_MS);
    var i = CircuitJS1.getSimInfo(), t1 = CircuitJS1.getTime(), w1 = performance.now();
    var sec = (w1 - w0) / 1000, iv = [];
    for (var j = 1; j < frames.length; j++) iv.push(frames[j] - frames[j - 1]);
    rec.fps = Math.round(frames.length / sec * 10) / 10;
    rec.frameIntervalMs = iv.length ? med(iv) : null;
    rec.stepsPerSec = Math.round((t1 - t0) / i.timeStep / sec);
    rec.running = i.running; rec.stop = i.stopMessage || null;
    CircuitJS1.setSimRunning(false); CircuitJS1.onupdate = null;
    out.circuits[name] = rec;
  }
  async function main() {
    await sleep(1500);
    out.rafPerSec = await rafRate();
    for (var k = 0; k < CIRCUITS.length; k++) {
      try { await one(CIRCUITS[k]); } catch (e) { out.circuits[CIRCUITS[k]] = { error: String(e) }; }
    }
    out.visibilityEnd = document.visibilityState;
    await fetch('/result', { method: 'POST', body: JSON.stringify(out, null, 1) });
  }
  var prev = window.oncircuitjsloaded;
  window.oncircuitjsloaded = function (api) { if (prev) prev(api); main(); };
})();
