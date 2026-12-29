// The page's end of the relay: a request of the core's server is answered by
// the page's JS API.
(function () {
  if (window.top !== window.self) return;
  function start() {
    var T = window.__TAURI__;
    if (!T) return;
    T.webviewWindow.getCurrentWebviewWindow().listen('relay', function (e) {
      var p = e.payload, result;
      Promise.resolve().then(function () {
        var api = window.CircuitJS1;
        if (!api && p.method !== '__eval') throw new Error('page not ready');
        if (p.method === '__eval') return (0, eval)(p.args[0]);
        return api[p.method].apply(api, p.args || []);
      }).then(function (v) { result = { ok: v === undefined ? null : v }; },
              function (err) { result = { error: String(err) }; })
        .then(function () { T.core.invoke('relay_answer', { id: p.id, result: result }); });
    });
  }
  if (document.readyState === 'loading') document.addEventListener('DOMContentLoaded', start); else start();
})();
