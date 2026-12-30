// [SP_DSH_02_09] "Missing engine": the start script of the plain archive (scripts/core/start.sh).
// It runs here in a folder laid out as the archive is, with stand-ins for the program, for
// the loader's tool and for the desktop's message tool; no window opens and no core runs.
// Run: npm run test:shell-unit
import { test } from 'node:test';
import assert from 'node:assert/strict';
import { spawnSync } from 'node:child_process';
import fs from 'node:fs';
import os from 'node:os';
import path from 'node:path';
import { fileURLToPath } from 'node:url';

const SCRIPT = fileURLToPath(new URL('../../scripts/core/start.sh', import.meta.url));
const LIBRARY = 'libwebkit2gtk-4.1.so.0';

function executable(file, text) {
  fs.mkdirSync(path.dirname(file), { recursive: true });
  fs.writeFileSync(file, text, { mode: 0o755 });
}

/**
 * An unpacked archive in a scratch folder. `ldd` is what the stand-in of the loader's tool
 * prints (null: the system has no such tool), `ldconfig` what the stand-in of the system's
 * list of libraries prints (used without `ldd`; it stands first on the path, so the real one
 * of this machine is never asked), `program` whether the program is in its place, `dialog`
 * whether the desktop has a message tool, `more` further variables of the session. Gives the
 * run's result and what the stand-ins recorded.
 */
function run({ ldd = `\t${LIBRARY} => /usr/lib/${LIBRARY} (0x1)`, ldconfig = `\t${LIBRARY} (libc6,x86-64) => /usr/lib/${LIBRARY}`, program = true, dialog = true, display = ':7', args = [], from, more = {} } = {}) {
  const dir = fs.mkdtempSync(path.join(os.tmpdir(), 'circuitjs-start-script-'));
  try {
    const folder = path.join(dir, 'a folder with spaces', 'circuitjs1-desktop-1.2.3-linux-x64');
    const tools = path.join(dir, 'tools');
    const record = path.join(dir, 'record');
    fs.mkdirSync(tools, { recursive: true });
    executable(path.join(folder, 'circuitjs1-desktop'), fs.readFileSync(SCRIPT));
    if (program) executable(path.join(folder, 'bin/circuitjs1-desktop'), `#!/bin/sh\nfor a in "$@"; do printf 'program %s\\n' "$a" >> "${record}"; done\nprintf 'program started\\n' >> "${record}"\nexit 7\n`);
    // the script may use only what a plain system has, and the stand-ins
    for (const tool of ['sh', 'dirname', 'readlink', 'printf', 'cat']) {
      const found = spawnSync('sh', ['-c', `command -v ${tool}`], { encoding: 'utf8' }).stdout.trim();
      if (found.startsWith('/')) fs.symlinkSync(found, path.join(tools, tool));
    }
    if (ldd !== null) executable(path.join(tools, 'ldd'), `#!/bin/sh\nprintf 'ldd %s\\n' "$1" >> "${record}"\ncat <<'END'\n\tlinux-vdso.so.1 (0x0)\n${ldd}\n\tlibc.so.6 => /usr/lib/libc.so.6 (0x2)\nEND\n`);
    executable(path.join(tools, 'ldconfig'), `#!/bin/sh\nprintf 'ldconfig %s\\n' "$1" >> "${record}"\ncat <<'END'\n\tlibc.so.6 (libc6,x86-64) => /usr/lib/libc.so.6\n${ldconfig}\nEND\n`);
    if (dialog) executable(path.join(tools, 'zenity'), `#!/bin/sh\nfor a in "$@"; do printf 'zenity %s\\n' "$a" >> "${record}"; done\n`);
    const env = { PATH: tools, HOME: dir, ...more };
    if (display) env.DISPLAY = display;
    const started = spawnSync(path.join(folder, 'circuitjs1-desktop'), args, { env, cwd: from || dir, encoding: 'utf8' });
    const lines = fs.existsSync(record) ? fs.readFileSync(record, 'utf8').trim().split('\n') : [];
    return { code: started.status, err: started.stderr, lines, folder };
  } finally {
    fs.rmSync(dir, { recursive: true, force: true });
  }
}

test('with the engine in the system the program starts with the arguments, from any folder', () => {
  const r = run({ args: ['circuitjs1://open?ctz=abc', '/a path/with spaces.txt'], from: os.tmpdir() });
  assert.equal(r.code, 7, 'the exit code is the program\'s own');
  assert.deepEqual(r.lines, [
    `ldd ${r.folder}/bin/circuitjs1-desktop`,
    'program circuitjs1://open?ctz=abc', 'program /a path/with spaces.txt', 'program started'
  ]);
  assert.equal(r.err, '');
});

test('a missing engine is told on the error output and in a window; the program does not start', () => {
  const r = run({ ldd: `\t${LIBRARY} => not found` });
  assert.equal(r.code, 2);
  assert.match(r.err, /^This program needs WebKitGTK 2\.54 or newer .* has no WebKitGTK of the 4\.1 series\. Install the system package of the engine — webkit2gtk-4\.1 \(libwebkit2gtk-4\.1-0 on Debian and Ubuntu, webkit2gtk4\.1 on Fedora\) — and start the program again\. \(When the engine is installed where this check does not see it, set CIRCUITJS1_SKIP_ENGINE_CHECK=1\.\)\n$/);
  assert.equal(r.lines[0], `ldd ${r.folder}/bin/circuitjs1-desktop`);
  assert.deepEqual(r.lines.slice(1, 4), ['zenity --error', 'zenity --no-markup', 'zenity --title=CircuitJS1 Desktop Mod']);
  assert.equal(r.lines[4], 'zenity --text=' + r.err.trim());
  assert.ok(!r.lines.includes('program started'));
});

test('with no display and with no message tool the message goes to the error output alone', () => {
  for (const options of [{ display: null }, { dialog: false }]) {
    const r = run({ ldd: `\t${LIBRARY} => not found`, ...options });
    assert.equal(r.code, 2);
    assert.match(r.err, /has no WebKitGTK of the 4\.1 series/);
    assert.equal(r.lines.length, 1, 'only the loader\'s tool ran');
  }
});

test('another library that is missing leaves the word to the loader', () => {
  const other = run({ ldd: '\tlibgtk-3.so.0 => not found' });
  assert.equal(other.code, 7);
  assert.ok(other.lines.includes('program started'));
});

test('without the loader\'s tool the system\'s list of libraries is asked', () => {
  const listed = run({ ldd: null });
  assert.equal(listed.code, 7);
  assert.deepEqual(listed.lines, ['ldconfig -p', 'program started']);
  const absent = run({ ldd: null, ldconfig: '\tlibgtk-3.so.0 (libc6,x86-64) => /usr/lib/libgtk-3.so.0' });
  assert.equal(absent.code, 2);
  assert.match(absent.err, /has no WebKitGTK of the 4\.1 series/);
  assert.equal(absent.lines[0], 'ldconfig -p');
  assert.ok(!absent.lines.includes('program started'));
});

test('a session with library folders of its own is not judged by the system\'s list', () => {
  const r = run({ ldd: null, ldconfig: '\tlibgtk-3.so.0 (libc6,x86-64) => /usr/lib/libgtk-3.so.0', more: { LD_LIBRARY_PATH: '/opt/webkit/lib' } });
  assert.equal(r.code, 7);
  assert.deepEqual(r.lines, ['program started']);
});

test('the named variable starts the program without the check', () => {
  const r = run({ ldd: `\t${LIBRARY} => not found`, more: { CIRCUITJS1_SKIP_ENGINE_CHECK: '1' } });
  assert.equal(r.code, 7);
  assert.deepEqual(r.lines, ['program started']);
});

test('a folder without the program says so', () => {
  const r = run({ program: false });
  assert.equal(r.code, 2);
  assert.match(r.err, /^The program is not in its folder: .*\/bin\/circuitjs1-desktop is missing\./);
  assert.equal(r.lines[0], 'zenity --error');
});
