// Runs in a browser that took the page from the core's server over the network:
// the page works without the shell, and reaches the core and, through it, the
// page of the desktop window.
(function () {
  var timer = setInterval(async function () {
    if (!window.CircuitJS1) return;
    clearInterval(timer);
    var out = { ua: navigator.userAgent, origin: location.origin, hasTauri: !!window.__TAURI__, inner: [innerWidth, innerHeight] };
    try {
      var text = await (await fetch('circuitjs1/circuits/lrc.txt')).text();
      CircuitJS1.importCircuit(text, false);
      CircuitJS1.setSimRunning(true);
      var t0 = CircuitJS1.getTime();
      await new Promise(function (r) { setTimeout(r, 2000); });
      out.simTimeAdvanced = CircuitJS1.getTime() - t0;
      out.elements = CircuitJS1.getElements().length;
      out.core = await (await fetch('/api/info')).json();
      out.desktopPage = await (await fetch('/api/page', {
        method: 'POST', headers: { 'Content-Type': 'application/json' },
        body: JSON.stringify({ method: 'getTime', args: [] })
      })).json();
    } catch (e) { out.error = String(e); }
    await fetch('/api/report', { method: 'POST', body: JSON.stringify(out, null, 1) });
  }, 200);
})();
