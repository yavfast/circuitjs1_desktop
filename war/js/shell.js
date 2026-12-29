// [SP_DSH_02_01] The shell seam: the only code of the page that reaches the desktop runtime.
// window.CircuitShell = { provider, available, call(op, args), on(type, handler) }.
//  - call(op, args) returns a promise: it resolves with the result object of the operation and
//    is rejected with a ShellError {code, message} (SP_DSH_01_02). No operation answers inside
//    the call.
//  - The provider is picked once, here: 'nwjs' in the NW.js runtime, else 'none', which refuses
//    every operation with 'unavailable' (SP_DSH_01_01).
// Operations of this file: app.hello, files.stat, files.read, files.write, files.chooseSave,
// log.append, log.write (SP_DSH_02_02, SP_DSH_02_03).
(function (global) {
  'use strict';

  var FILE_READ_MAX = 10485760;
  var LOG_TEXT_MAX = 1048576;
  var LOG_NAME = /^[A-Za-z0-9_-][A-Za-z0-9._-]{0,119}$/;

  function refuse(code, message) {
    return Promise.reject({ code: code, message: String(message) });
  }

  var handlers = {};

  function on(type, handler) {
    (handlers[type] = handlers[type] || []).push(handler);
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

    // [SP_DSH_01_04] AppInfo of this provider.
    function hello() {
      var manifest = (global.nw.App && global.nw.App.manifest) || {};
      var process = global.process || {};
      return Promise.resolve({
        provider: 'nwjs',
        name: (manifest.window && manifest.window.title) || manifest.name || '',
        version: manifest.version || '',
        windowLabel: 'w' + (process.pid || 0),
        engine: { name: 'NW.js', version: (process.versions && process.versions['node-webkit']) || '' },
        logDirectory: logDirectory() || '',
        profileMove: { state: 'none-found', written: 0, leftOut: [], skipped: [], reason: null, oldFolder: null, announce: false }
      });
    }

    var operations = {
      'app.hello': hello,
      'files.stat': stat,
      'files.read': read,
      'files.write': write,
      'files.chooseSave': chooseSave,
      'log.append': logAppend,
      'log.write': logWrite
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

  var node = nodeOf();
  global.CircuitShell = node ? nwjs(node) : none;
})(window);
