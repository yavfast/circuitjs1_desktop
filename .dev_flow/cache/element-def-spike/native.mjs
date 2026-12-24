import fs from 'fs'; import { execFileSync } from 'child_process'; import { circuits } from './circuits.mjs';
const [root, out] = process.argv.slice(2);
const js = fs.readFileSync('native.js.tpl', 'utf8').replace('__CIRCUITS__', () => JSON.stringify(circuits));
const txt = execFileSync('node', [root + '/tests/live/harness.mjs', 'eval'], { cwd: root, env: { ...process.env, EVAL: js, OUT_DIR: out }, encoding: 'utf8', maxBuffer: 1e9 });
const j = JSON.parse(txt.slice(txt.indexOf('{\n  "expr"'), txt.lastIndexOf('}\nuncaught') + 1));
fs.writeFileSync('native_results.json', j.value ?? JSON.stringify(j)); console.log(txt.slice(-200));
