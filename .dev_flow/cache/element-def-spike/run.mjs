import { simulate } from './sim.mjs'; import { circuits } from './circuits.mjs';
const res = {}; for (const [n, c] of Object.entries(circuits)) { try { const a = simulate(c.net, { dt: 5e-6, span: c.span, probes: c.probes }); res[n] = a; console.log(n, 'steps', a.steps, 'iter/step', (a.iters / a.steps).toFixed(2), 'unconverged', a.bad, JSON.stringify(a.probes, (k, v) => typeof v === 'number' ? +v.toPrecision(5) : v)); } catch (e) { console.log(n, 'ERR', e.message); } }
(await import('fs')).writeFileSync('def_results.json', JSON.stringify(res));
