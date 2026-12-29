// [SP_DSH_01_01] [SP_DSH_01_05] The provider `core` of the shell seam (war/js/shell.js): how the
// page's operations reach the native core, when its events reach the page, and what the seam
// keeps for a handler that is not registered yet. The file runs in a stand-in for a window of
// the core; no window is opened and no core runs.
// Run: npm run test:shell-unit
import { test } from 'node:test';
import assert from 'node:assert/strict';
import vm from 'node:vm';
import fs from 'node:fs';

const SOURCE = fs.readFileSync(new URL('../../war/js/shell.js', import.meta.url), 'utf8');
const turn = () => new Promise((r) => setImmediate(r));
const plain = (v) => JSON.parse(JSON.stringify(v));
const INFO = { provider: 'core', name: 'App 1.2.3', windowLabel: 'w1' };

/**
 * Loads shell.js as the page of a window of the core would. The stand-in of the core answers
 * app.hello with INFO and every other operation with what `answer` gives it; page.core(type,
 * payload) is the core sending an event to this window.
 */
function load({ application = true, answer = () => ({}) } = {}) {
  const page = { calls: [], order: [], listener: null };
  const timers = [];
  const window = {
    __TAURI__: {
      core: { invoke(command, message) {
        page.order.push('invoke ' + message.op);
        page.calls.push({ command, ...plain(message) });
        try {
          return Promise.resolve(message.op === 'app.hello' ? INFO : answer(message.op, message.args));
        } catch (e) {
          return Promise.reject(e);
        }
      } },
      webviewWindow: { getCurrentWebviewWindow: () => ({ listen(name, handler) {
        page.order.push('listen ' + name);
        return turn().then(() => { page.listener = handler; page.order.push('listening'); return () => { }; });
      } }) }
    },
    document: {
      currentScript: { hasAttribute: (name) => application && name === 'data-application' }
    },
    location: { search: '' },
    setTimeout: (f) => { timers.push(f); }
  };
  vm.runInNewContext(SOURCE, { window });
  page.shell = window.CircuitShell;
  page.flush = async () => {
    do {
      await turn();
      while (timers.length) timers.shift()();
      await turn();
    } while (timers.length);
  };
  page.core = (type, payload) => page.listener({ payload: { type, payload } });
  return page;
}

test('a page opened by the core has the provider core', () => {
  const page = load();
  assert.equal(page.shell.provider, 'core');
  assert.equal(page.shell.available, true);
});

test('an operation is carried to the core by its one command, and a refusal comes back as it is', async () => {
  const page = load({ answer(op, args) {
    if (op === 'window.setTitle') return { set: args.title };
    throw { code: 'unavailable', message: 'the shell has no operation ' + op };
  } });
  assert.deepEqual(plain(await page.shell.call('window.setTitle', { title: 'lamp.txt' })), { set: 'lamp.txt' });
  assert.deepEqual(page.calls[0], { command: 'shell', op: 'window.setTitle', args: { title: 'lamp.txt' } });
  // the list of operations is the core's: the seam refuses nothing by itself
  const refused = await page.shell.call('files.remove').then(() => null, (e) => e);
  assert.deepEqual(plain(refused), { code: 'unavailable', message: 'the shell has no operation files.remove' });
  assert.deepEqual(page.calls[1].args, {}, 'an operation without arguments sends an empty object');
});

test('the page of an application window listens before it says hello', async () => {
  const page = load();
  const info = await page.shell.call('app.hello');
  assert.deepEqual(plain(info), INFO);
  assert.deepEqual(page.order, ['listen shell-event', 'listening', 'invoke app.hello']);
  // a second hello of the same load asks the core again and registers no second listener
  await page.shell.call('app.hello');
  assert.deepEqual(page.order.slice(3), ['invoke app.hello']);
});

test('core events reach the page only after its app.hello was answered', async () => {
  const page = load();
  const seen = [];
  page.shell.on('open', (payload) => seen.push(plain(payload)));
  const hello = page.shell.call('app.hello');
  await turn();
  await turn();
  // the core sends what it kept for the window together with its answer
  page.core('open', { requests: [{ kind: 'file', path: '/a.txt' }] });
  assert.deepEqual(seen, [], 'not before the answer was handed to the page');
  await hello;
  await page.flush();
  assert.deepEqual(seen, [{ requests: [{ kind: 'file', path: '/a.txt' }] }]);
  page.core('open', { requests: [{ kind: 'too-long' }] });
  assert.deepEqual(seen[1], { requests: [{ kind: 'too-long' }] }, 'later events arrive at once');
});

test('an event without a payload reaches its handler as an empty object', async () => {
  const page = load();
  const seen = [];
  page.shell.on('close-request', (payload) => seen.push(plain(payload)));
  await page.shell.call('app.hello');
  await page.flush();
  page.core('close-request', null);
  assert.deepEqual(seen, [{}]);
});

// SP_DSH_01_05: "An event of a type the page has no handler for yet is kept by the seam ... and
// handed in order to the first handler the page registers for that type"
test('an event with no handler yet is kept for the first handler of its type', async () => {
  const page = load();
  await page.shell.call('app.hello');
  await page.flush();
  page.core('open', { requests: [{ kind: 'link', value: 'circuitjs1:1' }] });
  page.core('close-request', null);
  page.core('open', { requests: [{ kind: 'link', value: 'circuitjs1:2' }] });
  const first = [], second = [], closes = [];
  page.shell.on('open', (payload) => first.push(payload.requests[0].value));
  assert.deepEqual(first, ['circuitjs1:1', 'circuitjs1:2'], 'in the order they came');
  page.shell.on('open', (payload) => second.push(payload.requests[0].value));
  assert.deepEqual(second, [], 'only the first handler gets what was kept');
  page.shell.on('close-request', () => closes.push(1));
  assert.deepEqual(closes, [1], 'each type keeps its own');
});

test('a type nothing ever listens to keeps its newest hundred events', async () => {
  const page = load();
  await page.shell.call('app.hello');
  await page.flush();
  for (let i = 1; i <= 130; i++) page.core('agent-call', { callId: i });
  const seen = [];
  page.shell.on('agent-call', (payload) => seen.push(payload.callId));
  assert.equal(seen.length, 100);
  assert.deepEqual([seen[0], seen[99]], [31, 130]);
});

test('a page that is not the application takes no core events', async () => {
  const page = load({ application: false });
  assert.deepEqual(plain(await page.shell.call('app.hello')), INFO);
  assert.deepEqual(page.order, ['invoke app.hello'], 'a help page registers no listener');
});
