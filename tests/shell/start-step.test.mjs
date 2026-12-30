// [SP_DSH_02_08] The window start step (src-tauri/js/start-step.js): the script the native
// core gives an application window to run before the page's own scripts. It runs here against
// a stand-in of the page's storage that bounds its size as the engine does; no window opens.
// Run: npm run test:shell-unit
import { test } from 'node:test';
import assert from 'node:assert/strict';
import vm from 'node:vm';
import fs from 'node:fs';

const SOURCE = fs.readFileSync(new URL('../../src-tauri/js/start-step.js', import.meta.url), 'utf8');
const SLOT = '/*STEP*/null';
const MARK = 'shell.profileMoved';
const PROBE = 'shell.profileMoveProbe';

/** The cost of a string in the stand-in: a byte for a character below 256, else two (measured in Phase 1). */
const cost = (text) => [...text].reduce((n, c) => n + (c.charCodeAt(0) < 256 ? 1 : 2), 0);

/** A storage of `size` bytes for keys and values together; `held` is what it holds at the start. */
function storage(size, held = {}) {
  const items = new Map(Object.entries(held));
  const used = () => [...items].reduce((n, [k, v]) => n + cost(k) + cost(v), 0);
  const log = [];
  return {
    log, items, used, free: () => size - used(),
    getItem: (key) => (items.has(key) ? items.get(key) : null),
    setItem(key, value) {
      const before = items.has(key) ? cost(key) + cost(items.get(key)) : 0;
      if (used() - before + cost(key) + cost(value) > size) {
        const e = new Error('The quota has been exceeded.');
        e.name = 'QuotaExceededError';
        throw e;
      }
      items.set(key, value);
      if (key !== PROBE) log.push(key);
    },
    removeItem: (key) => void items.delete(key)
  };
}

/** Runs the script with `step` in its slot; gives the reports it sent to the core. */
function run(step, store, { core = true, session = new Map() } = {}) {
  const reports = [];
  // the storage of the window's own life: it outlives a reload, not the window
  const sessionStorage = { getItem: (k) => (session.has(k) ? session.get(k) : null), setItem: (k, v) => void session.set(k, v) };
  const window = { localStorage: store, sessionStorage };
  if (core) {
    window.__TAURI_INTERNALS__ = { invoke: (command, message) => { reports.push({ command, ...JSON.parse(JSON.stringify(message)) }); return Promise.resolve({}); } };
  }
  assert.equal(SOURCE.split(SLOT).length, 2, 'the script has one slot');
  vm.runInNewContext(SOURCE.replace(SLOT, () => JSON.stringify(step)), { window, JSON, Date, Math, Array, String });
  return reports;
}

const step = (items, more = {}) => ({ mark: MARK, probe: PROBE, room: 100, listMax: 100, entryMax: 200, items, ...more });
const markOf = (store) => JSON.parse(store.getItem(MARK));

test('with no data, and in a page without storage, the script does nothing', () => {
  vm.runInNewContext(SOURCE, { window: {} });
  assert.deepEqual(run({ mark: MARK, probe: PROBE }, undefined), []);
});

test('every application window removes the probe a run left, and nothing more', () => {
  const store = storage(1000, { [PROBE]: 'xxxx', kept: 'v' });
  assert.deepEqual(run({ mark: MARK, probe: PROBE }, store), []);
  assert.deepEqual([...store.items], [['kept', 'v']]);
});

test('the items are written in their order, the old value replaces, the mark is set and reported', () => {
  const store = storage(10000, { theme: 'written by a run without the move', own: 'stays' });
  const reports = run(step([['empty', ''], ['theme', 'dark'], ['tabs', 'a longer value']]), store);
  assert.deepEqual(store.log, ['empty', 'theme', 'tabs', MARK]);
  assert.equal(store.getItem('theme'), 'dark');
  assert.equal(store.getItem('own'), 'stays');
  assert.equal(store.getItem(PROBE), null);
  const mark = markOf(store);
  assert.match(mark.at, /^\d{4}-\d\d-\d\dT\d\d:\d\d:\d\d\.\d{3}Z$/);
  assert.deepEqual([mark.written, mark.leftOut], [3, []]);
  assert.deepEqual(reports, [{ command: 'shell', op: 'profile.moveDone', args: { written: 3, leftOut: [] } }]);
});

// SP_DSH_05_01 "start step | the old profile does not fit"
test('what the storage has no room for is left out, and the room for the page is freed', () => {
  // 600 bytes: a, b and c enter (3 × 101), the item of text outside ASCII costs twice its
  // length and is refused; then the probe of 300 does not fit until c is taken back
  const store = storage(600);
  const items = [['a', 'x'.repeat(100)], ['b', 'y'.repeat(100)], ['c', 'z'.repeat(100)], ['wide', 'ж'.repeat(150)], ['huge', 'h'.repeat(5000)]];
  const reports = run(step(items, { room: 300 }), store);
  assert.deepEqual([...store.items.keys()], ['a', 'b', MARK]);
  const mark = markOf(store);
  assert.deepEqual([mark.written, mark.leftOut], [2, ['wide', 'huge', 'c']]);
  assert.deepEqual(reports[0].args, { written: 2, leftOut: ['wide', 'huge', 'c'] });
  assert.ok(store.free() + cost(MARK) + cost(store.getItem(MARK)) >= 300, 'the room is free, the mark has its place in it');
});

test('an item taken back is removed whole, with the value a run without the move had stored', () => {
  // 260 bytes: both items enter (63 + 84); the probe of 200 fits only once both are taken back
  const store = storage(260, { own: 'o'.repeat(50) });
  const reports = run(step([['own', 'n'.repeat(60)], ['more', 'm'.repeat(80)]], { room: 200 }), store);
  assert.deepEqual(reports[0].args, { written: 0, leftOut: ['more', 'own'] });
  assert.deepEqual([...store.items.keys()], [MARK]);
});

// SP_DSH_05_01 "start step | a run ended between the mark and the report"
test('a store that holds the mark is reported from it, and nothing is written', () => {
  const held = { [MARK]: JSON.stringify({ at: '2026-12-30T10:00:00.000Z', written: 7, leftOut: ['big', 5, 'bigger'] }), theme: 'light' };
  const store = storage(10000, held);
  const reports = run(step([['theme', 'dark'], ['new', 'v']]), store);
  assert.deepEqual(reports[0].args, { written: 7, leftOut: ['big', 'bigger'] });
  assert.deepEqual(store.log, []);
  assert.equal(store.getItem('theme'), 'light');
  // a mark that holds no outcome still stops the writing
  const odd = storage(10000, { [MARK]: 'not json' });
  assert.deepEqual(run(step([['theme', 'dark']]), odd)[0].args, { written: 0, leftOut: [] });
  assert.equal(odd.getItem('theme'), null);
});

test('a window that made the move does not write again when the mark is gone', () => {
  const store = storage(10000);
  const session = new Map();
  assert.equal(run(step([['theme', 'dark']]), store, { session }).length, 1);
  // the page's data is cleared in the same run, the user stores anew, the page loads again
  store.items.clear();
  store.setItem('theme', 'light');
  assert.deepEqual(run(step([['theme', 'dark']]), store, { session }), []);
  assert.deepEqual([...store.items], [['theme', 'light']]);
  // another start has no note: with no mark it moves, as SP_DSH_06 says of a deleted store
  assert.equal(run(step([['theme', 'dark']]), store).length, 1);
  assert.equal(store.getItem('theme'), 'dark');
});

test('a window that reported from the mark does not write when the mark is gone either', () => {
  const store = storage(10000, { [MARK]: JSON.stringify({ at: '2026-12-30T10:00:00.000Z', written: 1, leftOut: [] }), theme: 'light' });
  const session = new Map();
  assert.equal(run(step([['theme', 'dark']]), store, { session }).length, 1);
  store.items.clear();
  store.setItem('theme', 'stored after the clearing');
  assert.deepEqual(run(step([['theme', 'dark']]), store, { session }), []);
  assert.deepEqual([...store.items], [['theme', 'stored after the clearing']]);
});

test('a window whose own storage cannot be used moves by the mark alone', () => {
  const refuse = () => { throw new Error('no session storage'); };
  const window = { localStorage: storage(1000), sessionStorage: { getItem: refuse, setItem: refuse },
    __TAURI_INTERNALS__: { invoke: () => Promise.resolve({}) } };
  vm.runInNewContext(SOURCE.replace(SLOT, () => JSON.stringify(step([['a', 'v']]))), { window, JSON, Date, Math, Array, String });
  assert.equal(window.localStorage.getItem('a'), 'v');
  assert.equal(JSON.parse(window.localStorage.getItem(MARK)).written, 1);
});

test('what the step reports is text and a number the core can read', () => {
  // a key cut at its bound keeps whole characters; a mark with a number out of range counts as none
  const store = storage(600);
  const key = 'k'.repeat(199) + '🔌🔌';
  const reports = run(step([[key, 'v'.repeat(500)]], { room: 10 }), store);
  assert.deepEqual(reports[0].args.leftOut, ['k'.repeat(199) + '🔌']);
  const odd = storage(1000, { [MARK]: '{"written": 1e999, "leftOut": []}' });
  assert.deepEqual(run(step([]), odd)[0].args, { written: 0, leftOut: [] });
  // a core that refuses the call at once does not stop the script
  const window = { localStorage: storage(1000), __TAURI_INTERNALS__: { invoke() { throw new Error('no bridge yet'); } } };
  vm.runInNewContext(SOURCE.replace(SLOT, () => JSON.stringify(step([['a', 'v']]))), { window, JSON, Date, Math, Array, String });
  assert.equal(JSON.parse(window.localStorage.getItem(MARK)).written, 1);
});

test('a store with no room for the mark gets no report: the next start tries again', () => {
  // what a run without the move stored fills the store; the step can take back only its own
  const store = storage(120, { own: 'o'.repeat(110) });
  const reports = run(step([['a', 'v']], { room: 50 }), store);
  assert.deepEqual(reports, []);
  assert.deepEqual([...store.items.keys()], ['own']);
});

test('a long list of keys left out is cut to its bound', () => {
  // no item fits; the mark with its bounded list does
  const store = storage(30000);
  const value = 'v'.repeat(40000);
  const items = Array.from({ length: 150 }, (_, i) => ['k' + i + '-' + 'n'.repeat(300), value]);
  const reports = run(step(items, { room: 10 }), store);
  const { written, leftOut } = reports[0].args;
  assert.equal(written, 0);
  assert.equal(leftOut.length, 100);
  assert.equal(leftOut[0].length, 200);
  assert.equal(leftOut[99], '… and 51 more');
  assert.deepEqual(markOf(store).leftOut, leftOut);
});

test('outside a window of the core the step moves and sets the mark without a report', () => {
  const store = storage(1000);
  assert.deepEqual(run(step([['a', 'v']]), store, { core: false }), []);
  assert.equal(markOf(store).written, 1);
});
