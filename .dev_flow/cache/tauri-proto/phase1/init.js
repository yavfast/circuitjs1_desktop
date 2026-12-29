// Phase 1, measurement 2: what a start script sees and can do before the page's scripts.
(function () {
  if (window.top !== window.self) return;
  var r = { at: performance.now(), href: location.href, readyState: document.readyState, scripts: document.scripts.length,
    hasBody: !!document.body, hasTauri: !!window.__TAURI__, hasInternals: !!window.__TAURI_INTERNALS__,
    hasInvoke: !!(window.__TAURI_INTERNALS__ && window.__TAURI_INTERNALS__.invoke), pageApi: typeof window.CircuitJS1 };
  try { r.before = localStorage.getItem('p1_start'); r.count = Number(localStorage.getItem('p1_count') || 0) + 1;
    localStorage.setItem('p1_start', 'written-by-start-script'); localStorage.setItem('p1_count', String(r.count)); r.storage = 'ok'; }
  catch (e) { r.storage = String(e); }
  window.__p1 = r;
  try {
    var inv = window.__TAURI__ ? window.__TAURI__.core.invoke : window.__TAURI_INTERNALS__.invoke;
    inv('save', { name: 'init-' + r.count + '.json', text: JSON.stringify(r) }).then(function (v) { r.invoke = 'answered ' + v + ' after ' + Math.round(performance.now() - r.at) + ' ms, readyState ' + document.readyState; },
      function (e) { r.invoke = 'rejected: ' + String(e); });
    r.invokeCalled = true;
  } catch (e) { r.invoke = 'threw: ' + String(e); }
})();
