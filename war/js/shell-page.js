// [SP_DSH_02_05] What a static page of the program (About, help, licences) needs of the shell
// seam: its external links open outside the program, and it can show the AppInfo.
// The page is a frame of the application's window, or a window of its own that loaded shell.js;
// in a plain browser an external link opens in a new tab.
(function (global) {
  'use strict';

  /** @return the shell of this page or of the window it is a frame of; null without one */
  function shellOf() {
    try {
      if (global.CircuitShell) return global.CircuitShell;
      if (global.top && global.top !== global && global.top.CircuitShell) return global.top.CircuitShell;
    } catch (e) {
      // a frame of another origin
    }
    return null;
  }

  function openExternal(url) {
    var shell = shellOf();
    if (!shell || !shell.available) {
      global.open(url, '_blank', 'noopener');
      return;
    }
    shell.call('links.openExternal', { url: url }).catch(function (e) {
      global.console.error('The address was not opened (' + url + '): ' + (e && e.message ? e.message : e));
    });
  }

  // a link to another site, or to a mail address
  function isExternal(a) {
    if (a.protocol === 'mailto:') return true;
    return (a.protocol === 'http:' || a.protocol === 'https:') && a.host !== global.location.host;
  }

  function onLinkPressed(event) {
    // of the other buttons only the middle one opens a link; the right one asks for the menu
    if (event.type !== 'click' && event.button !== 1) return;
    var a = event.target && event.target.closest ? event.target.closest('a[href]') : null;
    if (!a || !isExternal(a)) return;
    event.preventDefault();
    openExternal(a.href);
  }

  global.document.addEventListener('click', onLinkPressed);
  // a press of another button comes as its own event
  global.document.addEventListener('auxclick', onLinkPressed);

  global.CircuitShellPage = {
    openExternal: openExternal,
    /** Calls back with the AppInfo (SP_DSH_01_04) when the page has a shell. */
    appInfo: function (callback) {
      var shell = shellOf();
      if (!shell || !shell.available) return;
      shell.call('app.hello').then(callback, function () { });
    }
  };
})(window);
