// Element definitions as data. `analog` = equations, `start` = decisions made once per time step.
const VT = 0.025865;
export const D = {
  R: { name: 'Resistor', pins: ['a', 'b'], params: { r: { default: 1000, unit: 'Ohm' } }, analog: 'I(a,b) <+ V(a,b)/r;' },
  C: { name: 'Capacitor', pins: ['a', 'b'], nodes: ['m'], params: { c: { default: 1e-5, unit: 'F' }, rs: { default: 1e-3, unit: 'Ohm' }, ic: { default: 1e-3, unit: 'V' } }, analog: 'I(a,m) <+ c*ddt(V(a,m), ic); I(m,b) <+ V(m,b)/rs;' },
  VS: { name: 'Voltage source', pins: ['n', 'p'], params: { wave: { default: 0 }, amp: { default: 5 }, f: { default: 40 }, off: { default: 0 }, duty: { default: 0.5 } },
    analog: 'w = 2*pi*f*$t; if (wave == 0) v = amp; else if (wave == 1) v = amp*sin(w); else v = mod(w, 2*pi) > 2*pi*duty ? -amp : amp; V(p,n) <+ v + off;' },
  D: { name: 'Diode', pins: ['a', 'k'], params: { is: { default: 1.7143528192808883e-7, unit: 'A' }, n: { default: 2 } },
    analog: `vs = n*${VT}; v = pnlim(V(a,k), vs, vs*ln(vs/(sqrt(2)*is))); I(a,k) <+ is*(exp(v/vs)-1) + 0.01*is*v;` },
  Q: { name: 'NPN', pins: ['b', 'c', 'e'], params: { is: { default: 1e-13 }, bf: { default: 100 }, br: { default: 1 }, pol: { default: 1 } },
    analog: `vt = ${VT}; vc = vt*ln(vt/(sqrt(2)*is)); vbe = pnlim(pol*V(b,e), vt, vc); vbc = pnlim(pol*V(b,c), vt, vc);
      ibe = is*(exp(vbe/vt)-1) + 1e-12*vbe; ibc = is*(exp(vbc/vt)-1) + 1e-12*vbc;
      I(c,e) <+ pol*(ibe-ibc); I(b,e) <+ pol*ibe/bf; I(b,c) <+ pol*ibc/br;` },
  M: { name: 'NMOS', pins: ['g', 's', 'd'], params: { vth: { default: 1.5 }, beta: { default: 0.02 }, pol: { default: 1 }, is: { default: 1.7143528192808883e-7 } },
    analog: `vs = dvlim(pol*V(s), 0.5); vd = dvlim(pol*V(d), 0.5); vg = pol*V(g);
      dir = vs > vd ? -1 : 1; vgs = vg - min(vs,vd); vds = abs(vd - vs); vo = vgs - vth;
      if (vo < 0) i = 1e-8*vds; else if (vds < vo) i = beta*(vo*vds - vds*vds/2); else i = beta*vo*vo/2 + (vds-vo)*1e-8;
      I(d,s) <+ pol*dir*i;
      nv = 2*${VT}; vb = pnlim(pol*V(s,d), nv, nv*ln(nv/(sqrt(2)*is))); I(s,d) <+ pol*(is*(exp(vb/nv)-1) + 0.01*is*vb);` },
  T555: { name: 'Timer 555', pins: ['dis', 'tr', 'th', 'vcc', 'ctl', 'out', 'rst', 'gnd'], state: { q: 0, sup: 0 },
    start: `q = V(out) > (V(vcc)+V(gnd))/2; if (V(th) > V(ctl)) q = 0; trg = (V(ctl)+V(gnd))/2 > V(tr); if (trg || sup) q = 1; if (V(rst) < 0.7+V(gnd)) { q = 0; sup = trg; } else sup = 0;`,
    analog: `I(vcc,ctl) <+ V(vcc,ctl)/5000; I(ctl,gnd) <+ V(ctl,gnd)/10000; I(dis,gnd) <+ q ? 0 : V(dis,gnd)/10; I(vcc,out) <+ q ? V(vcc,out) : 0; I(gnd,out) <+ q ? 0 : V(gnd,out);` },
  DFF: { name: 'D flip-flop', pins: ['d', 'q', 'nq', 'clk'], params: { vh: { default: 5 } }, state: { s: 0, last: 0 },
    start: 'c = V(clk) > vh/2; if (c && !last) s = V(d) > vh/2; last = c;', analog: 'V(q) <+ s ? vh : 0; V(nq) <+ s ? 0 : vh;' },
  OA: { name: 'Op-amp', pins: ['m', 'p', 'o'], params: { gain: { default: 1e5 }, hi: { default: 15 }, lo: { default: -15 } },
    analog: 'sp = (hi-lo)/gain; vd = rglim(V(p,m), -sp, sp, 0.6*sp); x = vd*gain + (hi+lo)/2; V(o) <+ x > hi ? hi + 1e-4*vd : x < lo ? lo + 1e-4*vd : x;' },
  X: { name: 'Transformer', pins: ['p1', 's1', 'p2', 's2'], nodes: ['pi_', 'si'], params: { l: { default: 4 }, ratio: { default: 1 }, k: { default: 0.99 }, rp: { default: 0.1 }, rs: { default: 0.1 } },
    analog: `l2 = l*ratio*ratio; m = k*sqrt(l*l2); det = l*l2 - m*m; I(p1,pi_) <+ V(p1,pi_)/rp; I(s1,si) <+ V(s1,si)/rs; v1 = V(pi_,p2); v2 = V(si,s2);
      I(pi_,p2) <+ idt((l2*v1 - m*v2)/det); I(si,s2) <+ idt((l*v2 - m*v1)/det);` },
  TR: { name: 'Triode', pins: ['p', 'g', 'c'], params: { mu: { default: 93 }, kg: { default: 680 }, rg: { default: 1e6 } },
    analog: `vp = dvlim(V(p),0.5); vc = dvlim(V(c),0.5); vgk = V(g) - vc; iv = vgk + (vp-vc)/mu; I(p,c) <+ (iv > 0 ? pow(max(iv,1e-12),1.5)/kg : 0) + 1e-8*V(p,c); I(g,c) <+ vgk > 0.01 ? V(g,c)/6000 : 0;` },
  LAMP: { name: 'Lamp', pins: ['a', 'b'], params: { pn: { default: 100 }, vn: { default: 120 }, warm: { default: 0.4 }, cool: { default: 0.4 } }, state: { temp: 300, res: 0, i0: 0 },
    start: `nr = vn*vn/pn; tp = min(temp, 5390); res = nr*(1.26104 - 4.90662*sqrt(17.1839/tp - 0.00318794) - 7.8569/(tp-187.56));
      cap = 1.57e-4*pn; temp = temp + V(a,b)*i0*$dt/(cap*warm/0.4); temp = temp - $dt*(temp-300)/(cap*cool/0.4*2600/pn);`,
    analog: 'I(a,b) <+ V(a,b)/res;', finish: 'i0 = V(a,b)/res;' },
};
