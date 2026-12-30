// [SP_DSH_02_01] The shell seam: the only code of the page that reaches the desktop runtime.
// window.CircuitShell = { provider, available, call(op, args), on(type, handler) }.
//  - call(op, args) returns a promise: it resolves with the result object of the operation and
//    is rejected with a ShellError {code, message} (SP_DSH_01_02). No operation answers inside
//    the call.
//  - The provider is picked once, here: 'nwjs' in the NW.js runtime, 'core' in a window of the
//    native core, else 'none', which refuses every operation with 'unavailable' (SP_DSH_01_01).
//    The provider 'core' carries every operation to the core, which holds the list of them.
//  - on(type, handler) registers a handler of a core event (SP_DSH_01_05); handler(payload).
// Operations of this file: app.hello, files.stat, files.read, files.write, files.chooseSave,
// log.append, log.write (SP_DSH_02_02, SP_DSH_02_03), window.open, window.setTitle,
// window.closeReply, window.close (SP_DSH_02_04), links.openExternal, links.handlerState,
// links.setHandler (SP_DSH_02_05); the event of this file: open (SP_DSH_02_06).
// The application's own page loads this file with the attribute data-application: only that page
// takes start arguments. A help page loads it without the attribute.
(function (global) {
  'use strict';

  var FILE_READ_MAX = 10485760;
  var LOG_TEXT_MAX = 1048576;
  var LOG_NAME = /^[A-Za-z0-9_-][A-Za-z0-9._-]{0,119}$/;
  var LINK_MAX = 30000;
  var TITLE_MAX = 300;
  var URL_MAX = 2000;
  var LINK_SCHEME = 'circuitjs1:';
  // what open-link.sh passes in place of a link that would end the running program
  var TOO_LONG_MARK = 'too-long';
  var LOCAL_PAGES = ['http://localhost', 'http://127.0.0.1', 'http://[::1]',
    'https://localhost', 'https://127.0.0.1', 'https://[::1]'];
  var NEW_WINDOW = 'newWindow';
  var HANDLER_ENTRY = 'circuitjs1-desktop.desktop';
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

  var listening = function () { };

  // [SP_DSH_01_05] events of a type nothing listens to yet; the first handler of the type gets them
  var kept = {};

  function on(type, handler) {
    (handlers[type] = handlers[type] || []).push(handler);
    var early = kept[type] || [];
    delete kept[type];
    early.forEach(function (payload) {
      handler(payload);
    });
    listening(type);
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

  // ------------------------------------------------------------------ start arguments (SP_PLT_02_08)

  /**
   * Splits the command line NW.js reports for a second start: items separated by spaces, an item
   * with special characters in double quotes, \" and \\ inside them.
   */
  function splitCommandLine(commandLine) {
    var items = [], item = '', quoted = false, started = false;
    for (var i = 0; i < commandLine.length; i++) {
      var c = commandLine.charAt(i), next = commandLine.charAt(i + 1);
      if (quoted && c === '\\' && (next === '"' || next === '\\')) {
        item += next;
        i++;
      } else if (c === '"') {
        quoted = !quoted;
        started = true;
      } else if (c === ' ' && !quoted) {
        if (started) items.push(item);
        item = '';
        started = false;
      } else {
        item += c;
        started = true;
      }
    }
    if (started) items.push(item);
    return items;
  }

  function isLocalPage(s) {
    if (s.indexOf('file://') === 0) return true;
    return LOCAL_PAGES.some(function (page) {
      // the host ends here: "http://localhost.example.com" is another computer
      return s.indexOf(page) === 0 && s.length > page.length && ':/?'.indexOf(s.charAt(page.length)) >= 0;
    });
  }

  /**
   * @return whether the argument is a link with a circuit: any address of the program's scheme,
   *         or the page of the web version on this computer with ctz in its query
   */
  function isLink(argument) {
    var s = argument.toLowerCase();
    if (s.indexOf(LINK_SCHEME) === 0) return true;
    return isLocalPage(s) && (s.indexOf('?ctz=') >= 0 || s.indexOf('&ctz=') >= 0);
  }

  /** @return the path of a file:// address */
  function pathOfFileAddress(address) {
    var path = address.substring('file://'.length);
    if (path.indexOf('localhost/') === 0) path = path.substring('localhost'.length);
    try {
      return decodeURIComponent(path);
    } catch (e) {
      return path; // not percent-encoded
    }
  }

  /**
   * [SP_DSH_02_06] onArguments: the OpenRequests of a list of arguments.
   * @param isAbsolute tells an absolute path
   * @param isFolder tells a path of a folder: NW.js started with its application folder names it
   */
  function openRequestsOf(args, isAbsolute, isFolder) {
    var requests = [];
    args.forEach(function (a) {
      a = String(a);
      if (a.charAt(0) === '-') return; // a switch
      if (isLink(a)) {
        var marked = a.toLowerCase().indexOf(LINK_SCHEME) === 0 && a.indexOf(TOO_LONG_MARK) >= 0 && a.indexOf('?') < 0;
        requests.push(marked || a.length > LINK_MAX ? { kind: 'too-long' } : { kind: 'link', value: a });
        return;
      }
      var path = a.indexOf('file://') === 0 ? pathOfFileAddress(a) : a;
      // a relative path (the folder of a second start is not known here) and anything else is ignored
      if (isAbsolute(path) && !isFolder(path)) requests.push({ kind: 'file', path: path });
    });
    return requests;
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

  // ------------------------------------------------------------------ provider 'nwjs'

  /** @return {fs, path, Buffer} of the NW.js runtime, or null in any other page */
  function nodeOf() {
    try {
      if (!global.nw || typeof global.nw.require !== 'function') return null;
      var fs = global.nw.require('fs'), path = global.nw.require('path'), buffer = global.nw.require('buffer');
      if (!fs || !path || !buffer || typeof fs.readFileSync !== 'function' || typeof path.resolve !== 'function') return null;
      return { fs: fs, path: path, Buffer: buffer.Buffer };
    } catch (e) {
      return null;
    }
  }

  function nwjs(n) {
    var fs = n.fs, np = n.path;

    /** The message of an io_error: the name of the system's error, then its own text. */
    function systemText(e) {
      var text = e && e.message ? String(e.message) : String(e);
      var name = e && typeof e.code === 'string' && e.code ? e.code
        : e && typeof e.errno === 'number' ? 'E' + Math.abs(e.errno) : 'EIO';
      return text.indexOf(name + ':') === 0 ? text : name + ': ' + text;
    }

    function ioError(e) {
      return refuse('io_error', systemText(e));
    }

    function absolute(path) {
      return typeof path === 'string' && path.length > 0 && np.isAbsolute(path);
    }

    /** @return {code, path, real, size, message}; code null for an existing regular file */
    function statOf(path) {
      var p0 = np.resolve(path);
      var real, st;
      try {
        real = fs.realpathSync(p0);
        st = fs.statSync(real);
      } catch (e) {
        var missing = e && (e.code === 'ENOENT' || e.code === 'ENOTDIR');
        return { code: missing ? 'not_found' : 'io_error', path: p0, real: p0, size: 0, message: systemText(e) };
      }
      if (!st.isFile()) {
        return { code: 'not_regular', path: p0, real: real, size: 0, message: p0 + ' is not a regular file' };
      }
      return { code: null, path: p0, real: real, size: st.size, message: null };
    }

    function stat(a) {
      if (!absolute(a.path)) return refuse('invalid', 'the path is not absolute');
      var s = statOf(a.path);
      if (s.code) return refuse(s.code, s.message);
      return Promise.resolve({ path: s.path, realPath: s.real, size: s.size });
    }

    function read(a) {
      if (!absolute(a.path)) return refuse('invalid', 'the path is not absolute');
      var max = a.maxBytes;
      if (typeof max !== 'number' || !(max >= 1) || max > FILE_READ_MAX || Math.floor(max) !== max) {
        return refuse('invalid', 'maxBytes is not a whole number from 1 to ' + FILE_READ_MAX);
      }
      var s = statOf(a.path);
      if (s.code) return refuse(s.code, s.message);
      if (s.size > max) return refuse('too_large', 'the file is larger than ' + max + ' bytes');
      var buf;
      try {
        buf = fs.readFileSync(s.real);
      } catch (e) {
        return ioError(e);
      }
      // the file may have grown since the stat
      if (buf.length > max) return refuse('too_large', 'the file is larger than ' + max + ' bytes');
      var text = buf.toString('utf8');
      if (text.charCodeAt(0) === 0xFEFF) text = text.substring(1);
      return Promise.resolve({ path: s.path, realPath: s.real, size: buf.length, text: text });
    }

    // [SP_DSH_02_02] files.write: a staging file in the target's directory, created exclusively
    // with the permission bits of the existing target, flushed, then renamed over the target.
    function write(a) {
      if (!absolute(a.path) || typeof a.text !== 'string') return refuse('invalid', 'a path that is absolute and a text are needed');
      var expected = a.expectedRealPath == null ? null : a.expectedRealPath;
      var p0 = np.resolve(a.path);
      var target = p0, mode;
      var s = statOf(a.path);
      if (s.code === null) {
        target = s.real;
        try { mode = fs.statSync(target).mode & 4095; } catch (e) { mode = undefined; }
      } else if (s.code === 'not_regular') {
        return refuse('not_regular', s.message);
      } else if (s.code !== 'not_found') {
        return refuse('io_error', s.message);
      } else {
        // a dangling symbolic link: lstat finds it although the target is missing
        var link = false;
        try { link = fs.lstatSync(p0).isSymbolicLink(); } catch (e) { link = false; }
        if (link) return refuse('io_error', 'ENOENT: the symbolic link points to a missing file');
      }
      // the target must still be the one the caller checked
      var nowReal = s.code === null ? target : null;
      if (nowReal !== expected) {
        return refuse('changed', 'the target changed after it was checked ('
          + (expected == null ? 'no file' : expected) + ' -> ' + (nowReal == null ? 'no file' : nowReal) + ')');
      }
      var dir = np.dirname(target);
      var staging = np.join(dir, '.' + np.basename(target) + '.' + Date.now().toString(36)
        + Math.floor(Math.random() * 1e9).toString(36) + '.tmp');
      var buf = n.Buffer.from(a.text, 'utf8');
      var fd = null, created = false;
      try {
        fd = fs.openSync(staging, 'wx', mode === undefined ? 438 : mode);
        created = true;
        if (mode !== undefined) {
          try { fs.fchmodSync(fd, mode); } catch (e) { }
        }
        var off = 0;
        while (off < buf.length) {
          off += fs.writeSync(fd, buf, off, buf.length - off);
        }
        fs.fsyncSync(fd);
        fs.closeSync(fd);
        fd = null;
        fs.renameSync(staging, target);
      } catch (e) {
        if (fd != null) {
          try { fs.closeSync(fd); } catch (e2) { }
        }
        // remove only a staging file this call created (an EEXIST from 'wx' is not ours)
        if (created) {
          try { fs.unlinkSync(staging); } catch (e2) { }
        }
        if (!created && e && (e.code === 'ENOENT' || e.code === 'ENOTDIR')) {
          return refuse('io_error', e.code + ': the directory ' + dir + ' does not exist');
        }
        return ioError(e);
      }
      return Promise.resolve({ path: p0, realPath: target, size: buf.length });
    }

    // [SP_FBR_02_05] files.chooseSave: the save dialog of NW.js (<input type=file nwsaveas>).
    // A new request replaces a dialog that was never answered; that one ends as cancelled.
    var pendingChoice = null;

    function chooseSave(a) {
      var doc = global.document;
      if (pendingChoice) pendingChoice(null);
      var old = doc.getElementById('SaveFileElement');
      if (old) old.parentNode.removeChild(old);
      return new Promise(function (resolve) {
        var input = doc.createElement('input');
        var finish = function (path) {
          if (pendingChoice !== finish) return;
          pendingChoice = null;
          if (input.parentNode) input.parentNode.removeChild(input);
          resolve({ path: path || null });
        };
        pendingChoice = finish;
        input.type = 'file';
        input.id = 'SaveFileElement';
        input.setAttribute('nwsaveas', typeof a.suggestedName === 'string' ? a.suggestedName : '');
        input.style.display = 'none';
        input.addEventListener('change', function () {
          var f = input.files && input.files[0];
          finish((f && f.path) || input.value);
        });
        input.addEventListener('cancel', function () {
          finish(null);
        });
        doc.body.appendChild(input);
        input.click();
      });
    }

    // [SP_DSH_02_03] The log directory and its fallback are those of SP_LOG.
    var logDir;

    function logDirectory() {
      if (logDir !== undefined) return logDir;
      try {
        fs.mkdirSync('/tmp/circuit/logs', { recursive: true });
        logDir = '/tmp/circuit/logs/';
      } catch (e) {
        try {
          var appDir = np.join(global.process.cwd(), 'logs');
          fs.mkdirSync(appDir, { recursive: true });
          logDir = appDir + '/';
        } catch (e2) {
          logDir = null;
        }
      }
      return logDir;
    }

    function logFile(a) {
      if (typeof a.fileName !== 'string' || !LOG_NAME.test(a.fileName) || typeof a.text !== 'string') {
        return { refused: refuse('invalid', 'a log file name and a text are needed') };
      }
      if (a.text.length > LOG_TEXT_MAX) {
        return { refused: refuse('too_large', 'the text is longer than ' + LOG_TEXT_MAX + ' characters') };
      }
      var dir = logDirectory();
      if (dir == null) return { refused: refuse('io_error', 'ENOENT: there is no log directory') };
      return { path: dir + a.fileName };
    }

    function logAppend(a) {
      var f = logFile(a);
      if (f.refused) return f.refused;
      try {
        fs.appendFileSync(f.path, a.text, 'utf8');
      } catch (e) {
        return ioError(e);
      }
      return Promise.resolve({});
    }

    function logWrite(a) {
      var f = logFile(a);
      if (f.refused) return f.refused;
      try {
        fs.writeFileSync(f.path, a.text, 'utf8');
      } catch (e) {
        return ioError(e);
      }
      return Promise.resolve({ path: f.path });
    }

    // ---------------------------------------------------------------- windows (SP_DSH_02_04)

    function windowOpen() {
      try {
        // a process of its own: a busy window does not slow the others down
        global.nw.Window.open('circuitjs.html?' + NEW_WINDOW + '=true', { new_instance: true, mixed_context: false });
      } catch (e) {
        return ioError(e);
      }
      // the new window is another process: its label is not known here
      return Promise.resolve({ windowLabel: '' });
    }

    function windowSetTitle(a) {
      if (typeof a.title !== 'string' || a.title.length > TITLE_MAX) {
        return refuse('invalid', 'a title of at most ' + TITLE_MAX + ' characters is needed');
      }
      // the frame of an NW.js window shows document.title, which the page writes itself
      return Promise.resolve({});
    }

    function windowCloseReply(a) {
      if (['asking', 'keep', 'close'].indexOf(a.decision) < 0) return refuse('invalid', 'the decision is asking, keep or close');
      // this provider sends no close-request
      return refuse('not_allowed', 'no close request is pending');
    }

    function windowClose() {
      try {
        global.nw.Window.get().close(true);
      } catch (e) {
        return ioError(e);
      }
      return Promise.resolve({});
    }

    // ---------------------------------------------------------------- links (SP_DSH_02_05)

    function openExternal(a) {
      var scheme = typeof a.url === 'string' ? /^([A-Za-z][A-Za-z0-9+.-]*):/.exec(a.url) : null;
      if (!scheme) return refuse('invalid', 'an address with a scheme is needed');
      if (a.url.length > URL_MAX) return refuse('invalid', 'an address of at most ' + URL_MAX + ' characters is needed');
      if (['http', 'https', 'mailto'].indexOf(scheme[1].toLowerCase()) < 0) {
        return refuse('not_allowed', 'only http, https and mailto addresses are opened');
      }
      try {
        global.nw.Shell.openExternal(a.url);
      } catch (e) {
        return ioError(e);
      }
      return Promise.resolve({});
    }

    /**
     * [SP_PLT_02_09] The desktop entry of this copy: {folder, path, text}; null when the program
     * is not the Linux application or runs without its script (development mode).
     */
    function handlerEntry() {
      var process = global.nw.process || global.process;
      if (!process || process.platform !== 'linux') return null;
      var os = global.nw.require('os');
      var packaged = np.join(np.dirname(process.execPath), 'package.nw');
      var isPackaged = fs.existsSync(packaged);
      var application = isPackaged ? packaged : process.cwd();
      var script = np.join(application, 'scripts', 'open-link.sh');
      if (!fs.existsSync(script)) return null;
      // Desktop Entry Specification: an argument in double quotes, then the escapes of a string value.
      // Quotes only where they are needed: xdg-open without a desktop environment does not read them
      var quote = function (s) {
        s = s.replace(/%/g, '%%');
        if (!/[\s"'\\><~|&;$*?#()`]/.test(s)) return s;
        return '"' + s.replace(/(["`$\\])/g, '\\$1').replace(/\\/g, '\\\\') + '"';
      };
      var program = [script, process.execPath].concat(isPackaged ? [] : [application]);
      var data = process.env.XDG_DATA_HOME || np.join(os.homedir(), '.local', 'share');
      var folder = np.join(data, 'applications');
      return { folder: folder, path: np.join(folder, HANDLER_ENTRY), text: [
        '[Desktop Entry]',
        'Type=Application',
        'Version=1.5',
        'Name=CircuitJS1',
        'Comment=Electronic circuit simulator',
        'Icon=' + np.join(application, 'icon.png').replace(/\\/g, '\\\\'),
        'Exec=sh ' + program.map(quote).join(' ') + ' %u',
        'Terminal=false',
        'Categories=Education;Electronics;',
        'MimeType=x-scheme-handler/circuitjs1;',
        ''
      ].join('\n') };
    }

    function handlerIsOn(entry) {
      try {
        return fs.readFileSync(entry.path, 'utf8') === entry.text;
      } catch (e) {
        return false; // no entry
      }
    }

    function handlerState() {
      var entry = handlerEntry();
      return Promise.resolve({ supported: entry != null, on: entry != null && handlerIsOn(entry) });
    }

    /** @return null, or the error that kept the entry in place */
    function removeEntry(entry) {
      try {
        fs.unlinkSync(entry.path);
      } catch (e) {
        if (e.code !== 'ENOENT') return e;
      }
      return null;
    }

    function setHandler(a) {
      if (typeof a.on !== 'boolean') return refuse('invalid', 'on is true or false');
      var entry = handlerEntry();
      if (entry == null) return refuse('unavailable', 'this copy of the program cannot take over the links');
      if (!a.on) {
        var kept = removeEntry(entry);
        return kept ? ioError(kept) : Promise.resolve({ on: false });
      }
      try {
        fs.mkdirSync(entry.folder, { recursive: true });
        fs.writeFileSync(entry.path, entry.text);
      } catch (e) {
        return ioError(e);
      }
      return new Promise(function (resolve, reject) {
        global.nw.require('child_process').execFile('xdg-mime',
          ['default', HANDLER_ENTRY, 'x-scheme-handler/circuitjs1'], { timeout: 15000 }, function (error) {
            if (!error) {
              resolve({ on: true });
              return;
            }
            removeEntry(entry); // the entry this call wrote
            reject({ code: 'io_error', message: systemText(error) });
          });
      });
    }

    // ---------------------------------------------------------------- the event open (SP_DSH_02_06)

    // Requests wait here until the page has said app.hello and listens (SP_DSH_01_05).
    var helloAnswered = false, waiting = [];

    function bringToFront() {
      var win = global.nw.Window.get();
      if (global.document.visibilityState === 'hidden') win.restore();
      win.show();
      win.focus();
    }

    function deliver() {
      if (!helloAnswered || !waiting.length || !(handlers.open && handlers.open.length)) return;
      var requests = waiting;
      waiting = [];
      // only when something is opened or refused: a start with nothing leaves the window where it is
      bringToFront();
      emit('open', { requests: requests });
    }

    function takeArguments(args) {
      var isFolder = function (path) {
        try {
          return fs.statSync(path).isDirectory();
        } catch (e) {
          return false;
        }
      };
      waiting = waiting.concat(openRequestsOf(args, absolute, isFolder));
      deliver();
    }

    listening = function (type) {
      if (type === 'open') deliver();
    };

    /**
     * [SP_PLT_02_08] NW.js tells every window about a second start. The window that holds the
     * lock answers it, the others drop it; when that window closes, the lock goes to the next one.
     * A command line that comes before the lock is decided waits.
     */
    function listenForStarts() {
      var app = global.nw.App, locks = global.navigator.locks;
      var lines = [], arrived = function () { };
      app.on('open', function (commandLine) {
        lines.push(commandLine);
        arrived();
      });
      var answer = function () {
        while (lines.length) {
          var line = lines.shift();
          // the first item is the program itself
          takeArguments(splitCommandLine(typeof line === 'string' ? line : String(line[0])).slice(1));
        }
      };
      var drop = function () {
        lines.length = 0;
      };
      var hold = function () {
        arrived = answer;
        answer();
        return new Promise(function () { });
      };
      locks.request('circuitjs1-open', { ifAvailable: true }, function (lock) {
        if (lock) return hold();
        arrived = drop; // another window answers
        drop();
        locks.request('circuitjs1-open', hold);
      });
    }

    function isPageRevisited() {
      var visit = global.performance && global.performance.getEntriesByType
        && global.performance.getEntriesByType('navigation')[0];
      return !!visit && (visit.type === 'reload' || visit.type === 'back_forward');
    }

    function isNewWindowPage() {
      var value = new global.URLSearchParams(global.location.search).get(NEW_WINDOW);
      return value != null && (value === '1' || value.toLowerCase() === 'true');
    }

    if (isApplicationPage && global.nw.App && typeof global.nw.App.on === 'function') {
      // the manifest gives the smallest size to the first window only
      global.nw.Window.get().setMinimumSize(640, 480);
      // the arguments belong to the first window, and to its first load
      if (!isNewWindowPage() && !isPageRevisited()) takeArguments(global.nw.App.argv || []);
      listenForStarts();
    }

    // [SP_DSH_01_04] AppInfo of this provider.
    function hello() {
      var manifest = (global.nw.App && global.nw.App.manifest) || {};
      var process = global.process || {};
      if (!helloAnswered) {
        // after the answer: events reach a page only after its app.hello
        global.setTimeout(function () {
          helloAnswered = true;
          deliver();
        }, 0);
      }
      return Promise.resolve({
        provider: 'nwjs',
        name: (manifest.window && manifest.window.title) || manifest.name || '',
        version: manifest.version || '',
        windowLabel: 'w' + (process.pid || 0),
        // NW.js brings its own engine with its own drawing: no software renderer is named
        engine: { name: 'NW.js', version: (process.versions && process.versions['node-webkit']) || '', softwareRenderer: null },
        logDirectory: logDirectory() || '',
        profileMove: { state: 'none-found', written: 0, leftOut: [], skipped: [], reason: null, oldFolder: null, announce: false }
      });
    }

    // [SP_DSH_01_06] EndpointStatus from the status of the in-page server (window.CircuitJS1Mcp).
    function endpointStatus(s) {
      s = s || {};
      return {
        state: typeof s.state === 'string' ? s.state : 'stopped',
        reason: s.reason == null ? null : String(s.reason),
        instanceId: s.instanceId == null ? null : String(s.instanceId),
        host: s.host == null ? '' : String(s.host),
        port: typeof s.port === 'number' ? s.port : null,
        urls: Array.isArray(s.urls) ? s.urls.slice() : [],
        toolCalls: typeof s.toolCalls === 'number' ? s.toolCalls : 0,
        removedRecords: Array.isArray(s.removedRecords) ? s.removedRecords.length : 0,
        registryError: s.registryError == null ? null : String(s.registryError)
      };
    }

    // [SP_DSH_02_07] Under this provider the endpoint of the window is the in-page server.
    function agentAttach(a) {
      var mcp = global.CircuitJS1Mcp;
      if (!mcp || typeof mcp.start !== 'function') {
        return Promise.resolve(endpointStatus({ state: 'failed', reason: 'server script not loaded (scripts/mcp-server.js)' }));
      }
      var prefs = { enabled: a.enabled !== false, port: a.port, portRange: a.portRange, host: a.host };
      return Promise.resolve(mcp.start(global.CircuitJS1Agent, prefs, null)).then(endpointStatus);
    }

    function agentStatus() {
      var mcp = global.CircuitJS1Mcp;
      return Promise.resolve(endpointStatus(mcp && typeof mcp.status === 'function' ? mcp.status() : null));
    }

    // the in-page server calls the Agent API itself: no call is ever relayed to answer
    function agentAnswer() {
      return refuse('not_allowed', 'the provider nwjs relays no agent call');
    }

    var operations = {
      'app.hello': hello,
      'files.stat': stat,
      'files.read': read,
      'files.write': write,
      'files.chooseSave': chooseSave,
      'log.append': logAppend,
      'log.write': logWrite,
      'window.open': windowOpen,
      'window.setTitle': windowSetTitle,
      'window.closeReply': windowCloseReply,
      'window.close': windowClose,
      'links.openExternal': openExternal,
      'links.handlerState': handlerState,
      'links.setHandler': setHandler,
      'agent.attach': agentAttach,
      'agent.status': agentStatus,
      'agent.answer': agentAnswer
    };

    return {
      provider: 'nwjs',
      available: true,
      on: on,
      call: function (op, args) {
        var f = Object.prototype.hasOwnProperty.call(operations, op) ? operations[op] : null;
        if (!f) return refuse('unavailable', 'the provider nwjs has no operation ' + op);
        try {
          return f(args || {});
        } catch (e) {
          // a defect of the seam: the caller's side reports it (RULE_ERR_004)
          return Promise.reject(e);
        }
      }
    };
  }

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
          // after the answer, as under nwjs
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

  var node = nodeOf();
  var tauri = node ? null : coreOf();
  global.CircuitShell = node ? nwjs(node) : tauri ? core(tauri) : none;
})(window);
