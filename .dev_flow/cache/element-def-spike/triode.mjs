// native iteration of TriodeElm in "250 V - 100k - plate" at fixed grid voltage; dG = derivative with respect to the plate used by the stamp
for (const [name, k] of [['as in TriodeElm: Gds = q', 1], ['true derivative: Gds = q/mu', 1 / 93]]) for (const vg of [-0.5, -2.5]) {
  let v = 200, last = 200, n = 0; for (; n < 5000; n++) { let u = Math.min(Math.max(v, last - .5), last + .5); const done = Math.abs(last - u) <= .01 && n > 0; last = u; const iv = vg + u / 93; let i = 0, g = 1e-8; if (iv > 0) { i = iv ** 1.5 / 680; g = 1.5 * Math.sqrt(iv) / 680 * k; } const vn = (250 / 1e5 - i + g * u) / (1 / 1e5 + g); v = vn; if (done) break; }
  console.log(name, 'vg', vg, 'iterations', n, 'plate', v.toFixed(3)); }
