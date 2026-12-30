// [SP_DSH_02_01] The shell seam: the only code of the page that reaches the desktop runtime.
// window.CircuitShell = { provider, available, call(op, args), on(type, handler) }.
//  - call(op, args) returns a promise: it resolves with the result object of the operation and
//    is rejected with a ShellError {code, message} (SP_DSH_01_02). No operation answers inside
//    the call.
//  - The provider is picked once, here: 'core' in a window of the native core, else 'none',
//    which refuses every operation with 'unavailable' (SP_DSH_01_01). The provider 'core'
//    carries every operation to the core, which holds the list of them.
//  - on(type, handler) registers a handler of a core event (SP_DSH_01_05); handler(payload).
// The application's own page loads this file with the attribute data-application: only that page
// takes start arguments. A help page loads it without the attribute.
(function (global) {
  'use strict';

  // the one event name of the native core; its payload is {type, payload}
  var CORE_EVENT = 'shell-event';
  // [SP_DSH_01_05] how many events of one type wait for their first handler
  var KEPT_MAX = 100;

  var script = global.document && global.document.currentScript;
  var isApplicationPage = !!(script && script.hasAttribute && script.hasAttribute('data-application'));

  function refuse(code, message) {
    return Promise.reject({ code: code, message: String(message) });
  }

  var handlers = {};

  // [SP_DSH_01_05] events of a type nothing listens to yet; the first handler of the type gets them
  var kept = {};

  function on(type, handler) {
    (handlers[type] = handlers[type] || []).push(handler);
    var early = kept[type] || [];
    delete kept[type];
    early.forEach(function (payload) {
      handler(payload);
    });
  }

  function emit(type, payload) {
    var list = handlers[type];
    if (!list || !list.length) {
      var waiting = kept[type] = kept[type] || [];
      waiting.push(payload);
      // a type no code of the page ever listens to must not grow without end: the oldest go
      if (waiting.length > KEPT_MAX) waiting.shift();
      return;
    }
    list.slice().forEach(function (handler) {
      handler(payload);
    });
  }

  // ------------------------------------------------------------------ provider 'none'

  var none = {
    provider: 'none',
    available: false,
    on: on,
    call: function (op) {
      return refuse('unavailable', 'this page has no desktop shell (' + op + ')');
    }
  };

  // ------------------------------------------------------------------ provider 'core'

  /** @return the interface of the native core, when the core opened this page in one of its windows */
  function coreOf() {
    var t = global.__TAURI__;
    var usable = t && t.core && typeof t.core.invoke === 'function' && t.webviewWindow
      && typeof t.webviewWindow.getCurrentWebviewWindow === 'function';
    return usable ? t : null;
  }

  /**
   * [SP_DSH_01_01] The provider 'core': every operation is carried to the native core by its
   * one command, and the core's events come back by the name of this window.
   */
  function core(t) {
    var heard = null;          // the promise of the registered listener of core events
    var helloAnswered = false; // [SP_DSH_01_05] events reach a page only after its app.hello
    var early = [];

    function arrived(message) {
      emit(message.type, message.payload == null ? {} : message.payload);
    }

    function hear() {
      if (!heard) {
        heard = t.webviewWindow.getCurrentWebviewWindow().listen(CORE_EVENT, function (event) {
          var message = event && event.payload;
          if (!message || typeof message.type !== 'string') return;
          if (helloAnswered) arrived(message);
          else early.push(message);
        });
      }
      return heard;
    }

    function ask(op, args) {
      return t.core.invoke('shell', { op: op, args: args || {} });
    }

    function hello() {
      // the page of an application window listens before it says hello: the core may send
      // what it kept for the window together with the answer. Other pages get no events.
      var asked = isApplicationPage ? hear().then(function () { return ask('app.hello'); }) : ask('app.hello');
      return asked.then(function (info) {
        if (isApplicationPage && !helloAnswered) {
          // after the answer, not inside it
          global.setTimeout(function () {
            helloAnswered = true;
            early.splice(0).forEach(arrived);
          }, 0);
        }
        return info;
      });
    }

    return {
      provider: 'core',
      available: true,
      on: on,
      call: function (op, args) {
        try {
          return op === 'app.hello' ? hello() : ask(op, args);
        } catch (e) {
          // a defect of the seam: the caller's side reports it (RULE_ERR_004)
          return Promise.reject(e);
        }
      }
    };
  }

  var tauri = coreOf();
  global.CircuitShell = tauri ? core(tauri) : none;
})(window);
