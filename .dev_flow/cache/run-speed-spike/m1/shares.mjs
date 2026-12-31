// Shares of self time by part of the step, from a .cpuprofile of an agent run.
// Each sample is attributed to the leaf-most frame of its stack that matches a rule (so a GWT helper such as
// arraycopy counts for the part that called it). node shares.mjs <file>... ; JSON=1 prints JSON rows.
import fs from 'node:fs';
const RULES = [
  ['stamp', /(CircuitSimulator_\$?stamp[A-Z]\w*|LinearSystem_\$?(addEntry|addRhs|subtractRhs|findOrCreateSlot|addPending|markRightSideChanges)|^\$?stamp(Matrix|RightSide|Conductance|CurrentSource|Resistor|VoltageSource|VCCurrentSource|CCCS|VCVS|NonLinear)\w*|^\$?(addEntry|addRhs|subtractRhs)(_\d+)?$)/],
  ['factor', /(lu_1?factor|SparseLu_\$?(re)?factor|LinearSystem_\$?factor|SymbolicAnalysis|mergePending|^\$?(re)?factor(Sparse)?(_\d+)?$)/],
  ['solve', /(lu_1?solve|SparseLu_\$?solve|LinearSystem_\$?solve|^\$?solve(_\d+)?$)/],
  ['restore', /restoreSnapshot/],
  ['distribute', /(setNodeVoltages|applySolvedRightSide|setNodeVoltage|_\$?setCurrent__|^\$?setCurrent(_\d+)?$)/],
  ['startFinish', /(startIteration|stepFinished)/],
  ['scopesObserver', /(Scope\w*_\$?(timeStep|stepScope)|^\$?(timeStep|stepScope)(_\d+)?$|callTimeStepHook|afterStep|SimulationRun|ProbeRecorder|Probe)/],
  ['doStep', /(_\$?doStep__|^\$?doStep(_\d+)?$)/],
  ['stepLoop', /(stepLoop|runSteps|calcWireCurrents|undoFailedStep)/],
];
const short = (s) => s.replace(/com_lushprojects_circuitjs1_client_/g, '').replace(/__.*$/, '').slice(0, 60);
export function shares(file) {
  const p = JSON.parse(fs.readFileSync(file, 'utf8'));
  const byId = new Map(p.nodes.map((n) => [n.id, n])); const parent = new Map();
  for (const n of p.nodes) for (const c of n.children || []) parent.set(c, n.id);
  const cls = new Map(); // node id -> [category, frame name]
  const classify = (id) => {
    if (cls.has(id)) return cls.get(id);
    let cur = id, res = null;
    while (cur !== undefined) {
      const fn = byId.get(cur).callFrame.functionName || '';
      for (const [cat, re] of RULES) if (re.test(fn)) { res = [cat, fn]; break; }
      if (res) break; cur = parent.get(cur);
    }
    if (!res) { const fn = byId.get(id).callFrame.functionName || '(anon)'; res = [/^\((idle)\)$/.test(fn) ? 'idle' : /garbage/.test(fn) ? 'gc' : fn === '(program)' ? 'program' : 'other', fn]; }
    cls.set(id, res); return res;
  };
  const cat = {}, doStepCls = {}, leaf = {}, otherFn = {}; let total = 0;
  for (let i = 0; i < p.samples.length; i++) {
    const dt = (p.timeDeltas[i + 1] || 0) / 1000; const id = p.samples[i]; const [c, fn] = classify(id);
    total += dt; cat[c] = (cat[c] || 0) + dt;
    const lf = byId.get(id).callFrame.functionName || '(anon)';
    if (c === 'doStep') doStepCls[short(fn)] = (doStepCls[short(fn)] || 0) + dt;
    if (c === 'other') otherFn[short(lf)] = (otherFn[short(lf)] || 0) + dt;
    (leaf[c] || (leaf[c] = {}))[short(lf)] = ((leaf[c] || {})[short(lf)] || 0) + dt;
  }
  const busy = total - (cat.idle || 0);
  const pct = (v) => +(100 * v / busy).toFixed(1);
  const topOf = (o, n) => Object.entries(o).sort((a, b) => b[1] - a[1]).slice(0, n).map(([k, v]) => `${k} ${pct(v)}`);
  const out = { file: file.split('/').pop(), totalMs: Math.round(total), busyMs: Math.round(busy), idlePctOfTotal: +(100 * (cat.idle || 0) / total).toFixed(1), share: {}, doStepTop: topOf(doStepCls, 4), otherTop: topOf(otherFn, 8), leafTop: {} };
  for (const k of ['doStep', 'stamp', 'startFinish', 'restore', 'factor', 'solve', 'distribute', 'scopesObserver', 'stepLoop', 'gc', 'program', 'other']) out.share[k] = pct(cat[k] || 0);
  for (const k of ['doStep', 'stamp', 'restore', 'factor', 'distribute', 'startFinish', 'stepLoop', 'scopesObserver']) if (leaf[k]) out.leafTop[k] = topOf(leaf[k], 5);
  return out;
}
if (process.argv[1].endsWith('shares.mjs')) for (const f of process.argv.slice(2)) {
  const r = shares(f);
  if (process.env.JSON) { console.log(JSON.stringify(r)); continue; }
  console.log(`== ${r.file} busy ${r.busyMs} ms (idle ${r.idlePctOfTotal}% of total)`);
  console.log('  ' + Object.entries(r.share).map(([k, v]) => `${k} ${v}`).join(' | '));
  console.log('  doStep classes: ' + r.doStepTop.join(', '));
  for (const [k, v] of Object.entries(r.leafTop)) console.log(`  ${k} leaves: ` + v.join(', '));
  console.log('  other: ' + r.otherTop.join(', '));
}
