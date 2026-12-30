'use strict';
// [PL_DSH] Phase 8. Writes what the native core serves of the tool catalogue, from the catalogue
// of this server, into src-tauri/catalogue/:
//   tools.json       {toolsVersion, instructions, tools: the tools/list descriptors}
//   resources.json   {resources: the fixed resources, templates: the resource templates}
//   plan-cases.json  what `plan(name, arguments)` gives for a list of calls: the contract and its
//                    arguments, or the text of the -32602 refusal - the measure the core's own
//                    argument mapping (src-tauri/src/mcp/tools.rs) is tested against
//   shape-cases.json what whole calls give against a stand-in for the Agent API: the calls made,
//                    the note, the length and a checksum of the text part - the measure of the
//                    core's reductions and result shaping
// Run by every build of the page (scripts/dev_n_build.js), by `npm run build:mcp`, or alone:
// `node mcp/server/tools/dump-catalogue.js`; a file that would not change is not written. A unit test
// (mcp/server/test/unit.test.js) fails when a committed file differs from a fresh dump.

const fs = require('fs');
const path = require('path');

// the bundle loads agent-format.md as a string (esbuild text loader); do the same here
if (!require.extensions['.md']) {
  require.extensions['.md'] = (module, filename) => {
    module.exports = fs.readFileSync(filename, 'utf8');
  };
}

const { createTools, descriptors } = require('../src/tools.js');
const { FIXED, TEMPLATES } = require('../src/resources.js');
const { TOOLS_VERSION, INSTRUCTIONS } = require('../src/index.js');

const OUT_DIR = path.resolve(__dirname, '..', '..', '..', 'src-tauri', 'catalogue');

// [tool, arguments]: every tool, every action, every refusal of the mapping. `undefined`
// arguments stand for a call without arguments.
const CALLS = [
  ['circuit_types', {}],
  ['circuit_types', { filter: 'res' }],
  ['circuit_types', { type: 'Resistor' }],
  ['circuit_types', { doc: 'd2', type: 'R' }],
  ['circuit_types', { models: 'diode' }],
  ['circuit_types', { models: 'all', doc: 'd1' }],
  ['circuit_types', { models: 'diode', model: '1N4148' }],
  ['circuit_types', { model: 'x' }],
  ['circuit_types', { models: 'all', model: 'x' }],
  ['circuit_types', { models: 'diode', type: 'R' }],
  ['circuit_types', { models: 'diode', filter: 'x' }],
  ['circuit_types', { type: 'R', filter: 'x' }],
  ['circuit_types', { bogus: 1 }],
  ['circuit_types', { type: 5 }],
  ['circuit_types', { models: 'tube' }],
  ['circuit_documents', { action: 'list' }],
  ['circuit_documents', { action: 'create', activate: true, title: 't' }],
  ['circuit_documents', { action: 'activate' }],
  ['circuit_documents', { action: 'activate', doc: 'd2' }],
  ['circuit_documents', { doc: 'd2', discardChanges: true, action: 'close' }],
  ['circuit_documents', { action: 'list', title: 't' }],
  ['circuit_documents', {}],
  ['circuit_documents', { action: 'open' }],
  ['circuit_import', { circuit: { elements: [] } }],
  ['circuit_import', { circuit: '$ 1 0.000005 10 50 5 50', doc: 'd3' }],
  ['circuit_import', {}],
  ['circuit_import', { circuit: 5 }],
  ['circuit_edit', { edits: [{ op: 'delete', id: 'R1' }], detail: 'none' }],
  ['circuit_edit', { edits: [] }],
  ['circuit_edit', {}],
  ['circuit_get', {}],
  ['circuit_get', { limit: 10, offset: 0, ids: ['R1'], detail: 'full', doc: 'd1' }],
  ['circuit_get', { limit: 0 }],
  ['circuit_get', { limit: 501 }],
  ['circuit_get', { limit: 2.5 }],
  ['circuit_get', { detail: 'none' }],
  ['circuit_connectivity', {}],
  ['circuit_connectivity', { netFilter: ['a'], includeNets: false }],
  ['circuit_connectivity', { netFilter: [] }],
  ['circuit_read', { targets: [{ net: 'out' }, { element: 'R1', quantity: 'current' }] }],
  ['circuit_read', {}],
  ['circuit_render', {}],
  ['circuit_render', { format: 'svg', scale: 2, includeScopes: true }],
  ['circuit_render', { scale: 5 }],
  ['circuit_render', { format: 'gif' }],
  ['circuit_layout', undefined],
  ['circuit_layout', { includeBoxes: true }],
  ['circuit_sim', { action: 'run' }],
  ['circuit_sim', { action: 'stop', doc: 'd2' }],
  ['circuit_sim', { action: 'reset' }],
  ['circuit_sim', { action: 'configure', settings: { maxTimeStep: '1 us', dcOnReset: true } }],
  ['circuit_sim', { action: 'configure' }],
  ['circuit_sim', { action: 'solver', mode: 'sparse' }],
  ['circuit_sim', { action: 'solver' }],
  ['circuit_sim', { action: 'run', mode: 'auto' }],
  ['circuit_sim', { action: 'run', settings: {} }],
  ['circuit_sim', { action: 'configure', settings: { foo: 1 } }],
  ['circuit_run', { span: '5 ms', reset: true, probes: [{ net: 'out' }] }],
  ['circuit_run', { mode: 'settle', settle: { tolerance: '0.1 mV' }, budgetMs: 2000 }],
  ['circuit_run', { sweep: { element: 'R1', property: 'resistance', values: ['1k', 2, true] }, span: 0.001, maxPoints: 0 }],
  ['circuit_run', { sampleAt: [0.001, '2 ms'], cycles: { probe: 'out', level: 0 }, recordFrom: 0.5 }],
  ['circuit_run', { maxPoints: 3000 }],
  ['circuit_run', { cycles: {} }],
  ['circuit_diagnostics', {}],
  ['circuit_diagnostics', { log: { since: 0, limit: 20 } }],
  ['circuit_diagnostics', { log: { limit: 0 } }],
  ['circuit_checkpoint', { comment: 'add RC stage' }],
  ['circuit_checkpoint', { comment: '' }],
  ['circuit_checkpoint', {}],
  ['circuit_history', { action: 'list', limit: 5 }],
  ['circuit_history', { action: 'undo', steps: 2 }],
  ['circuit_history', { action: 'redo' }],
  ['circuit_history', { action: 'restore', checkpointId: 'cp2' }],
  ['circuit_history', { action: 'restore' }],
  ['circuit_history', { action: 'restore', checkpointId: 'nope' }],
  ['circuit_history', { action: 'undo', limit: 5 }],
  ['circuit_history', { action: 'list', steps: 1 }],
  ['circuit_file', { action: 'open', path: '/home/me/rc.json' }],
  ['circuit_file', { action: 'open', activate: true, into: 'd2', path: '/home/me/rc.txt' }],
  ['circuit_file', { action: 'open', example: 'lrc.txt', into: 'new' }],
  ['circuit_file', { action: 'open', example: 'lrc.txt', path: '/x.txt' }],
  ['circuit_file', { action: 'open' }],
  ['circuit_file', { action: 'save' }],
  ['circuit_file', { action: 'save', format: 'json', path: '/home/me/rc.json', doc: 'd2' }],
  ['circuit_file', { action: 'save', example: 'lrc.txt' }],
  ['circuit_file', { action: 'save', into: 'd2' }],
  ['circuit_file', { action: 'export' }],
  ['circuit_file', { action: 'export', format: 'spice' }],
  ['circuit_file', { action: 'export', path: '/x.txt' }],
  ['circuit_file', { action: 'open', path: '/x.txt', format: 'json' }],
  ['circuit_nope', {}],
  ['x'.repeat(70), {}],
];

function planCases() {
  const tools = createTools({ call: async () => ({ ok: true, issues: [], truncatedIssues: 0 }), reportError: () => {} });
  return CALLS.map(([tool, args]) => {
    const entry = { tool };
    if (args !== undefined) entry.arguments = args;
    try {
      const planned = tools.plan(tool, args);
      entry.op = planned.op;
      entry.args = planned.args;
    } catch (e) {
      entry.error = e.message.replace(/^MCP error -32602: /, '');
    }
    return entry;
  });
}

// ---- shape cases: whole calls against a stand-in for the Agent API. The stand-in answers by a
// rule both this script and the core's test (tools.rs) follow, so that the results of the calls -
// reductions, notes, cut texts, refusals - can be compared without the large texts themselves.

const pad = (n) => 'x'.repeat(n);
const list = (n, item) => Array.from({ length: n }, (_, i) => item(i));
const ISSUE = { code: 'w', severity: 'warning', message: 'm', hint: 'use getCircuit or saveFile', key: 'w|||' };

function standIn(op, args) {
  let data = {};
  if (op === 'getCircuit') {
    const limit = Number.isInteger(args.limit) ? args.limit : 200;
    const width = args.detail === 'full' ? 400 : 150;
    data = { elements: list(limit, (i) => ({ id: 'R' + i, pad: pad(width) })), total: 5000 };
    if (!args.ids) data.nextOffset = (args.offset || 0) + limit;
  } else if (op === 'getConnectivity') {
    if (args.includeNets !== false) data.nets = list(2000, (i) => ({ name: 'n' + i, pad: pad(40) }));
    data.issues = [];
  } else if (op === 'checkLayout') {
    data = { issues: [], texts: 7 };
    if (args.includeBoxes === true) data.boxes = list(2000, (i) => ({ element: 'R' + i, pad: pad(40) }));
  } else if (op === 'getDiagnostics') {
    data = { stopped: false };
    if (args.log) data.log = { entries: list(Number.isInteger(args.log.limit) ? args.log.limit : 50, (i) => ({ seq: i, pad: pad(300) })), cursor: 9 };
  } else if (op === 'run') {
    data = { reason: 'span_reached', probes: [{ name: 'out', series: { t: list(6000, (i) => i * 0.001), v: list(6000, (i) => i * 0.25) } }] };
  } else if (op === 'exportCircuit') {
    data = { content: pad(70000) };
  } else if (op === 'render') {
    data = args.format === 'svg' ? { format: 'svg', width: 10, height: 20, content: pad(70000) }
      : { format: 'png', width: 10, height: 20, content: 'QUJD' };
  }
  return { ok: true, data, issues: [ISSUE], truncatedIssues: 0 };
}

const SHAPE_CALLS = [
  ['circuit_get', { doc: 'd1', detail: 'full', limit: 400 }],
  ['circuit_get', { limit: 500 }],
  ['circuit_get', { detail: 'full' }],
  ['circuit_get', { ids: ['R1'], detail: 'full', limit: 300 }],
  ['circuit_get', { limit: 100 }],
  ['circuit_connectivity', { netFilter: ['a'] }],
  ['circuit_connectivity', { includeNets: false }],
  ['circuit_layout', { includeBoxes: true }],
  ['circuit_diagnostics', { log: { since: 0, limit: 400 } }],
  ['circuit_diagnostics', {}],
  ['circuit_run', { span: 1 }],
  ['circuit_file', { action: 'export' }],
  ['circuit_render', { format: 'svg' }],
  ['circuit_render', {}],
  ['circuit_documents', { action: 'list' }],
];

/** FNV-1a over the UTF-16 units of a text: a checksum the core's test computes as well. */
function sum(text) {
  let h = 0x811c9dc5;
  for (let i = 0; i < text.length; i++) h = Math.imul(h ^ text.charCodeAt(i), 0x01000193) >>> 0;
  return h >>> 0;
}

async function shapeCases() {
  const out = [];
  for (const [tool, args] of SHAPE_CALLS) {
    const calls = [];
    const tools = createTools({
      call: async (op, a) => {
        calls.push({ op, args: JSON.parse(JSON.stringify(a || {})) });
        return standIn(op, a || {});
      },
      reportError: () => {},
    });
    const result = await tools.call(tool, args);
    const text = result.content[0].text;
    const entry = { tool, arguments: args, calls, isError: result.isError, units: text.length, sum: sum(text) };
    if (text[0] === '[') entry.note = text.slice(0, text.indexOf('\n'));
    const structured = JSON.stringify(result.structuredContent);
    if (structured.length <= 2000) entry.structured = result.structuredContent;
    else entry.structuredUnits = structured.length;
    if (result.content.length > 1) entry.image = result.content[1];
    out.push(entry);
  }
  return out;
}

/** The files of the dump: name -> text. */
async function dump() {
  const text = (value) => JSON.stringify(value, null, 1) + '\n';
  return {
    'tools.json': text({ toolsVersion: TOOLS_VERSION, instructions: INSTRUCTIONS, tools: descriptors() }),
    'resources.json': text({ resources: FIXED, templates: TEMPLATES }),
    'plan-cases.json': text(planCases()),
    'shape-cases.json': text(await shapeCases()),
  };
}

/**
 * Writes the files of a fresh dump; a file whose text is already the dump's is left untouched, so a
 * build of the page does not make cargo build the core again. Gives the names it wrote.
 */
async function writeCatalogue() {
  const files = await dump();
  fs.mkdirSync(OUT_DIR, { recursive: true });
  const written = [];
  for (const name of Object.keys(files)) {
    const file = path.join(OUT_DIR, name);
    let now = null;
    try { now = fs.readFileSync(file, 'utf8'); } catch (e) { /* no file yet */ }
    if (now === files[name]) continue;
    fs.writeFileSync(file, files[name]);
    written.push(name);
  }
  return written;
}

module.exports = { dump, writeCatalogue, OUT_DIR };

if (require.main === module) {
  writeCatalogue().then((written) => {
    console.log(written.length ? `MCP catalogue: wrote ${written.map((n) => path.join('src-tauri', 'catalogue', n)).join(', ')}` : 'MCP catalogue: src-tauri/catalogue/ is up to date');
  }, (e) => {
    console.error('MCP catalogue dump failed:', e && e.stack ? e.stack : e);
    process.exit(1);
  });
}
