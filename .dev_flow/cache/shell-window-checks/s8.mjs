import { launch, fresh, saver, sleep, stopAll, DIR } from './lib.mjs';
import fs from 'node:fs';
const S = saver(DIR + '/result-s8.json'); let h;
const get = () => h.evA("fetch('p4-marker.txt?' + Date.now()).then(function (r) { return r.text(); }).then(function (t) { return t.slice(0, 40); })");
try {
  h = await launch(fresh('s8')); await h.ready(); S.put('built', await get());
  fs.writeFileSync(process.env.SITE_DIR + '/p4-marker.txt', 'marker-B\n'); S.put('changedOnDisk', await get());
  fs.rmSync(process.env.SITE_DIR + '/p4-marker.txt'); S.put('removed', await get());
} catch (e) { S.put('error', String(e && e.stack || e)); }
finally { if (h) await h.quit(); stopAll(); }
process.exit(0);
