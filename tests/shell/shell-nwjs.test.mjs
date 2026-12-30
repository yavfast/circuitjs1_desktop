// [SP_DSH_02_06] [SP_PLT_02_08] The provider `nwjs` of the shell seam (war/js/shell.js): what the
// arguments of a start become, who takes them, and what the window and link operations refuse.
// The file runs in a stand-in for the NW.js page; no window is opened.
// Run: npm run test:shell-unit
import { test } from 'node:test';
import assert from 'node:assert/strict';
import vm from 'node:vm';
import fs from 'node:fs';
import os from 'node:os';
import { createRequire } from 'node:module';

const require = createRequire(import.meta.url);
const SOURCE = fs.readFileSync(new URL('../../war/js/shell.js', import.meta.url), 'utf8');
const turn = () => new Promise((r) => setImmediate(r));
const plain = (v) => JSON.parse(JSON.stringify(v));

/**
 * Loads shell.js as the page of an NW.js window would. holdsLock: true — this window gets the
 * lock at once; false — another window holds it, and page.grantLock() hands it over;
 * 'later' — nothing is decided until page.decideLock(granted).
 */
function load({ argv = [], search = '', navigation = 'navigate', application = true, holdsLock = true } = {}) {
  const page = { starts: [], front: 0, opened: [], lockQueue: [] };
  // the page's timers run when the test lets them: no test waits on the clock
  const timers = [];
  const win = { setMinimumSize() { }, restore() { }, show() { page.front++; }, focus() { }, close() { } };
  const window = {
    nw: {
      require,
      App: { argv, manifest: { version: '1.2.3', window: { title: 'App' } }, on(type, f) { if (type === 'open') page.starts.push(f); } },
      Window: { get: () => win },
      Shell: { openExternal(url) { page.opened.push(url); } }
    },
    document: { currentScript: { hasAttribute: (name) => application && name === 'data-application' }, visibilityState: 'visible' },
    location: { search },
    navigator: { locks: { request(name, a, b) {
      const options = b ? a : {}, callback = b || a;
      const decide = (granted) => {
        if (granted) callback({ name });
        else if (options.ifAvailable) callback(null);
        else page.lockQueue.push(() => callback({ name })); // waits for the holder to go
      };
      if (holdsLock === 'later' && options.ifAvailable) page.decideLock = decide; else decide(holdsLock === true);
    } } },
    performance: { getEntriesByType: () => [{ type: navigation }] },
    URLSearchParams, setTimeout: (f) => { timers.push(f); }, process
  };
  vm.runInNewContext(SOURCE, { window });
  page.shell = window.CircuitShell;
  page.window = window;
  page.requests = [];
  /** Lets every promise and timer of the page that is due run. */
  page.flush = async () => {
    do {
      await turn();
      while (timers.length) timers.shift()();
      await turn();
    } while (timers.length);
  };
  /** The window that held the lock is gone. */
  page.grantLock = () => page.lockQueue.shift()();
  /** The page says app.hello and listens, as DesktopOpen does. */
  page.ready = async () => {
    page.shell.on('open', (payload) => page.requests.push(...plain(payload.requests)));
    await page.shell.call('app.hello');
    await page.flush();
  };
  page.secondStart = async (commandLine) => { page.starts.forEach((f) => f(commandLine)); await page.flush(); };
  return page;
}

const refusal = (promise) => promise.then(() => 'answered', (e) => e.code);

test('start arguments become open requests', async () => {
  const long = 'circuitjs1://open?ctz=' + 'A'.repeat(30000);
  const page = load({ argv: [
    '--some-switch',
    'circuitjs1://open?ctz=A',
    'CircuitJS1://open/?ctz=A',
    'http://localhost:8000/circuitjs.html?ctz=B',
    'http://[::1]/circuitjs.html?running=true&ctz=A',
    'file:///a/circuitjs.html?ctz=A',
    'https://www.falstad.com/circuit/circuitjs.html?ctz=C',   // another site: not a link, not a file
    'http://localhost.example.com/circuitjs.html?ctz=A',      // another computer
    'http://localhost:8000/circuitjs.html',                   // no circuit in it
    '/tmp/x y.txt',
    'file:///tmp/a%20b.txt',
    'file://localhost/tmp/c.txt',
    'relative.txt',
    os.tmpdir(),                                              // a folder: NW.js started with its application folder
    'circuitjs1://too-long',
    'circuitjs1://open?ctz=too-long',
    long
  ] });
  await page.ready();
  assert.deepEqual(page.requests, [
    { kind: 'link', value: 'circuitjs1://open?ctz=A' },
    { kind: 'link', value: 'CircuitJS1://open/?ctz=A' },
    { kind: 'link', value: 'http://localhost:8000/circuitjs.html?ctz=B' },
    { kind: 'link', value: 'http://[::1]/circuitjs.html?running=true&ctz=A' },
    { kind: 'link', value: 'file:///a/circuitjs.html?ctz=A' },
    { kind: 'file', path: '/tmp/x y.txt' },
    { kind: 'file', path: '/tmp/a b.txt' },
    { kind: 'file', path: '/tmp/c.txt' },
    { kind: 'too-long' },
    { kind: 'link', value: 'circuitjs1://open?ctz=too-long' },
    { kind: 'too-long' }
  ]);
  assert.equal(page.front, 1, 'the window comes forward once for the requests');
});

test('requests wait for app.hello and a listener', async () => {
  const page = load({ argv: ['circuitjs1://open?ctz=A'] });
  const got = [];
  page.shell.on('open', (payload) => got.push(...plain(payload.requests)));
  await page.flush();
  assert.deepEqual(got, [], 'nothing before app.hello');
  await page.shell.call('app.hello');
  await page.flush();
  assert.deepEqual(got, [{ kind: 'link', value: 'circuitjs1://open?ctz=A' }]);
});

test('the command line of a second start is split as NW.js writes it', async () => {
  const page = load();
  await page.ready();
  // as NW.js 0.123.0 reports it: only an item with special characters is in quotes
  await page.secondStart('/opt/a/nw --user-data-dir=/tmp/p circuitjs1://open?ctz=AB+C-d$&running=true');
  await page.secondStart('nw "/tmp/a b \\"c.txt"  x');
  await page.secondStart('nw "/tmp/a\\\\b.txt" ""');
  await page.secondStart(['nw /tmp/from-a-list.txt']);
  await page.secondStart('');
  await page.secondStart('nw');
  assert.deepEqual(page.requests, [
    { kind: 'link', value: 'circuitjs1://open?ctz=AB+C-d$&running=true' },
    { kind: 'file', path: '/tmp/a b "c.txt' },
    { kind: 'file', path: '/tmp/a\\b.txt' },
    { kind: 'file', path: '/tmp/from-a-list.txt' }
  ]);
  assert.equal(page.front, 4, 'a start with nothing leaves the window where it is');
});

test('a new window and a reloaded page take no start arguments, but answer second starts', async () => {
  for (const options of [{ search: '?newWindow=true' }, { navigation: 'reload' }, { navigation: 'back_forward' }]) {
    const page = load({ argv: ['circuitjs1://open?ctz=A'], ...options });
    await page.ready();
    assert.deepEqual(page.requests, [], JSON.stringify(options));
    await page.secondStart('nw circuitjs1://open?ctz=B');
    assert.deepEqual(page.requests, [{ kind: 'link', value: 'circuitjs1://open?ctz=B' }], JSON.stringify(options));
  }
});

test('a window that does not hold the lock drops a second start', async () => {
  const page = load({ holdsLock: false });
  await page.ready();
  await page.secondStart('nw circuitjs1://open?ctz=B');
  assert.deepEqual(page.requests, []);
});

test('a second start that comes before the lock is decided waits for the decision', async () => {
  const mine = load({ holdsLock: 'later' });
  await mine.ready();
  await mine.secondStart('nw circuitjs1://open?ctz=B');
  assert.deepEqual(mine.requests, [], 'not answered while undecided');
  mine.decideLock(true);
  await mine.flush();
  assert.deepEqual(mine.requests, [{ kind: 'link', value: 'circuitjs1://open?ctz=B' }]);

  const others = load({ holdsLock: 'later' });
  await others.ready();
  await others.secondStart('nw circuitjs1://open?ctz=B');
  others.decideLock(false);
  await others.flush();
  assert.deepEqual(others.requests, [], 'another window answers it');
});

test('a window that waited answers second starts once the holder is gone', async () => {
  const page = load({ holdsLock: false });
  await page.ready();
  await page.secondStart('nw circuitjs1://open?ctz=B');
  page.grantLock();
  await page.secondStart('nw circuitjs1://open?ctz=C');
  assert.deepEqual(page.requests, [{ kind: 'link', value: 'circuitjs1://open?ctz=C' }]);
});

test('requests wait for a listener that comes after app.hello', async () => {
  const page = load({ argv: ['circuitjs1://open?ctz=A'] });
  await page.shell.call('app.hello');   // as war/js/sys.js does, long before the application listens
  await page.flush();
  const got = [];
  page.shell.on('open', (payload) => got.push(...plain(payload.requests)));
  await page.flush();
  assert.deepEqual(got, [{ kind: 'link', value: 'circuitjs1://open?ctz=A' }]);
});

test('a help page takes no arguments', async () => {
  const page = load({ argv: ['circuitjs1://open?ctz=A'], application: false });
  await page.ready();
  assert.equal(page.starts.length, 0);
  assert.deepEqual(page.requests, []);
});

test('the status of the in-page server has the shape of an EndpointStatus', async () => {
  const page = load();
  await page.ready();
  const prefs = { enabled: true, host: '127.0.0.1', port: 7311, portRange: 20, title: 't' };
  const none = { instanceId: null, host: '', port: null, urls: [], toolCalls: 0, removedRecords: 0, registryError: null };
  // the server's script is absent
  assert.deepEqual(plain(await page.shell.call('agent.status')), { state: 'stopped', reason: null, ...none });
  assert.deepEqual(plain(await page.shell.call('agent.attach', prefs)),
    { state: 'failed', reason: 'server script not loaded (scripts/mcp-server.js)', ...none });
  let given = null;
  page.window.CircuitJS1Agent = {};
  page.window.CircuitJS1Mcp = {
    start(agent, p) { given = [agent === page.window.CircuitJS1Agent, p]; return Promise.resolve(this.status()); },
    status: () => ({ state: 'listening', reason: null, instanceId: '5-9', host: '127.0.0.1', port: 7312, urls: ['http://127.0.0.1:7312/mcp'],
      toolCalls: 3, removedRecords: ['a.json', 'b.json'], registryError: 'EACCES: no', recordFile: '/x', toolsVersion: '1.7' })
  };
  assert.deepEqual(plain(await page.shell.call('agent.attach', prefs)), { state: 'listening', reason: null, instanceId: '5-9', host: '127.0.0.1',
    port: 7312, urls: ['http://127.0.0.1:7312/mcp'], toolCalls: 3, removedRecords: 2, registryError: 'EACCES: no' });
  assert.deepEqual(plain(given), [true, { enabled: true, port: 7311, portRange: 20, host: '127.0.0.1' }]);
  // what the server leaves out or gives as null reads as the contract's empty values
  page.window.CircuitJS1Mcp.status = () => ({ state: 'disabled', reason: 'disabled in preferences', host: null, port: null });
  assert.deepEqual(plain(await page.shell.call('agent.status')), { state: 'disabled', reason: 'disabled in preferences', ...none });
  assert.equal(await refusal(page.shell.call('agent.answer', { callId: 'c1', result: {} })), 'not_allowed');
});

test('window and link operations refuse what the contract refuses', async () => {
  const { shell, opened } = load();
  assert.equal(await refusal(shell.call('window.setTitle', { title: 'x'.repeat(301) })), 'invalid');
  assert.equal(await refusal(shell.call('window.setTitle', { title: 'x'.repeat(300) })), 'answered');
  assert.equal(await refusal(shell.call('window.closeReply', { decision: 'maybe' })), 'invalid');
  assert.equal(await refusal(shell.call('window.closeReply', { decision: 'keep' })), 'not_allowed');
  assert.equal(await refusal(shell.call('links.openExternal', { url: 'www.example.com' })), 'invalid');
  assert.equal(await refusal(shell.call('links.openExternal', {})), 'invalid');
  for (const url of ['file:///etc/passwd', 'javascript:alert(1)', 'circuitjs1://open?ctz=A', 'chrome-extension://x/y']) {
    assert.equal(await refusal(shell.call('links.openExternal', { url })), 'not_allowed', url);
  }
  for (const url of ['https://www.falstad.com/', 'HTTP://example.com/a', 'mailto:someone@example.com']) {
    assert.equal(await refusal(shell.call('links.openExternal', { url })), 'answered', url);
  }
  assert.deepEqual(opened, ['https://www.falstad.com/', 'HTTP://example.com/a', 'mailto:someone@example.com']);
  // SP_DSH_03_04: at most 2000 characters
  assert.equal(await refusal(shell.call('links.openExternal', { url: 'https://a/' + 'x'.repeat(1991) })), 'invalid');
  assert.equal(await refusal(shell.call('links.openExternal', { url: 'https://a/' + 'x'.repeat(1990) })), 'answered');
  assert.equal(opened.length, 4);
  assert.equal(await refusal(shell.call('links.setHandler', { on: 'yes' })), 'invalid');
});
