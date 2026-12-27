# The steps from the sketch to the demonstration of the video, and the scans behind them (a minute each):
# python3 variants.py [joints | values]     needs net beside it: gcc -O3 -march=native -o net net.c -lm
import itertools, json, os, random, subprocess, sys
from concurrent.futures import ThreadPoolExecutor
HERE = os.path.dirname(os.path.abspath(__file__))
def netlist(plus='P', Rl=1e3, Rr=1e3, beta=200, br=None, Vn=24, Rs=.25, T=1.2e-3, h=1e-8, L=44e-6, k=.93, Rw=.2, C1=1e-8, cap='CP', layers=6.2e-10, chain=None, lamp='B'):
    """Nodes of the sketch: A, B collectors; P and C the two legs of the 10 nF. plus: the leg with the battery.
    chain: the four joints of the windings, first two aiding, the third opposing, as measured in the video; PABC is the sketch."""
    a, b, c, d = chain or 'PABC'; leg = {'x': 'b1', 'y': 'b2'}
    return '\n'.join([f"V vb 1.5 {Rs}", f"W {c} {b} {L} {Rw}", f"W {b} {a} {L} {Rw}", f"W {c} {d} {L} {Rw}", f"W vb {plus} 5e-7 .03", "W lx 0 3e-7 .02",
        f"K 0 1 {k}", f"K 0 2 {k}", f"K 1 2 {k}", f"R C b1 {Rl}", f"R P b2 {Rr}", "R b1 0 5e5", "R b2 0 5e5", f"C {leg.get(cap[0], cap[0])} {leg.get(cap[1], cap[1])} {C1}", f"C {lamp} ld 1e-6",
        f"F ld lx 10 {Vn}", f"Q A b1 0 {beta}", f"Q B b2 0 {br or beta}", f"C A B {layers}", "R A B 1000", "B 8", f"O {h} {T} .75", "M ld"]) + '\n'
def run(k):
    r = subprocess.run([os.path.join(HERE, 'net')], input=netlist(**k), capture_output=True, text=True)
    return json.loads(r.stdout) if r.returncode == 0 else None
def many(rows):
    with ThreadPoolExecutor(os.cpu_count()) as ex: return list(zip(rows, ex.map(run, rows)))
def show(name, r):
    print(f"{name:28}", 'no convergence' if not r else f"cell {r['pin']*1e3:5.0f} mW  lamp {r['pl']*1e3:4.0f} mW  {2700*(r['pl']/10)**.2:5.0f} K  {r['f']/1e3:.4g} kHz")
def chance():
    u = random.uniform; return dict(beta=u(100, 250), br=u(100, 250), k=u(.9, .96), layers=u(0, 1.2e-9), Rs=u(.15, .35), Rw=u(.1, .3), T=9e-4, h=2e-8)
if __name__ == '__main__':
    if not os.path.exists(os.path.join(HERE, 'net')): sys.exit('no program net: gcc -O3 -march=native -o net net.c -lm')
    what = sys.argv[1] if len(sys.argv) > 1 else ''; random.seed(3)
    if what == 'joints':          # every way to join the chain, lamp at either transistor
        sets = [{'T': 9e-4, 'h': 2e-8}] + [chance() for _ in range(5)]
        rows = many([dict(chain=''.join(p), lamp=l, **s) for p in itertools.permutations('PABC') for l in 'AB' for s in sets])
    elif what == 'values':        # the chain and the lamp as told in the video, everything else free; the 10 nF as on the sketch (CP) or on the left (Cx) or right base (Cy)
        lg = lambda a, b: a * (b / a) ** random.random()
        rows = many([dict(chance(), chain=random.choice(('PABC', 'CBAP')), cap=cap, Rl=random.choice((1e3, lg(80, 1200))), Rr=random.choice((1e3, lg(80, 1200))),
            Vn=random.choice((12, 24, 28)), C1=lg(3e-9, 1e-7), L=random.uniform(38e-6, 50e-6)) for cap, n in (('CP', 120), ('Cx', 50), ('Cy', 50)) for _ in range(n)])
    else:
        names, rows = zip(*(('sketch', {}), ('sketch, both 100 Ohm', dict(Rl=100, Rr=100)), ('plus moved', dict(plus='C')), ('plus moved, right 470 Ohm', dict(plus='C', Rr=470)),
            ('plus moved, right 220 Ohm', dict(plus='C', Rr=220)), ('plus moved, right 100 Ohm', dict(plus='C', Rr=100)), ('the same, 12 V lamp', dict(plus='C', Rr=100, Vn=12)),
            ('the same, 28 V lamp', dict(plus='C', Rr=100, Vn=28)), ('the same, gain 100', dict(plus='C', Rr=100, beta=100))))
        for n, (k, r) in zip(names, many(rows)): show(n, r)
        sys.exit()
    print(len(rows), 'runs,', sum(1 for x in rows if x[1]), 'converged; most power in the lamp:')
    for g in ('A', 'B') if what == 'joints' else ('CP', 'Cx', 'Cy'):
      best = sorted((x for x in rows if x[1] and x[0]['lamp' if what == 'joints' else 'cap'] == g), key=lambda x: -x[1]['pl'])
      for k, r in best[:4]: show(' '.join(f"{a}={b:.3g}" if isinstance(b, float) else f"{a}={b}" for a, b in k.items() if a not in ('T', 'h')) + '\n', r)
