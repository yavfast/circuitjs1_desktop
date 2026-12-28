# The tables of README.md: python3 scan.py [load|field|tune|led|am|const|lid|eff]; first gcc -O3 -march=native -o rx rx.c -lm (rx is not kept). Python standard library only
import json,os,subprocess,sys
from concurrent.futures import ThreadPoolExecutor as TP
D=dict(L=75e-6,RL=22.,Ca=4e-12,Cv=10e-12,C1=1e-8,C2=1e-8,R=1000.,Lp=114e-6,n=3.6,k=.98,Rp=.05,Rs=1.,Is=3.5e-22,N=2.55,Rd=5.,Cd=5e-11,Css=0.,E=1.,f=4.9e6,depth=0,fm=0,mode=0,h=2e-9,T=1.2e-4,rec=.6,load='R')
def net(**o):
    p={**D,**o}
    s=f"C ant 0 {p['Ca']}\nC ant e {p['Cv']}\nP cp 0 e\nQ cn 0 e\nC cp 0 {p['C1']}\nC cn 0 {p['C2']}\nW ant 0 {p['L']} {p['RL']}\n"
    if p['load']=='R': s+=f"R cp cn {p['R']}\n"
    elif p['load']=='LED': s+=f"D cp cn {p['Is']} {p['N']} {p['Rd']} {p['Cd']}\n"
    else: s+=f"W cp cn {p['Lp']} {p['Rp']}\nW s 0 {p['Lp']*p['n']**2} {p['Rs']}\nK 1 2 {p['k']}\nD {'s 0' if p['load']=='T' else '0 s'} {p['Is']} {p['N']} {p['Rd']} {p['Cd']}\n"
    return s+f"E {p['E']} {p['f']} {p['depth']} {p['fm']} {p['mode']}\nO {p['h']} {p['T']} {p['rec']}\n"
def run(**o):
    r=subprocess.run([os.path.join(os.path.dirname(os.path.abspath(__file__)),'rx')],input=net(**o),capture_output=True,text=True).stdout.strip().split('\n')
    d=json.loads(r[-1])
    if 'cp' in d: d['v']=d['cp'][2]-d['cn'][2]
    return d
F=4.92e6; LED=dict(load='T',mode=1,depth=1,fm=2e5,E=1,Cd=0,f=F,T=1.5e-4)
def tab(t,js):
    print('##',t)
    with TP(3) as p: rs=list(p.map(lambda j:run(**j[1]),js))
    for (n,o),r in zip(js,rs):
        if 'v' not in r: print(n,r); continue
        R=o.get('R',1000)
        a=f"V {r['v']:.3f} I {r['v']/R*1e3:.3g}mA P {r['v']**2/R*1e3:.3g}mW Vcp {r['cp'][2]:.3f}" if o.get('load','R')=='R' else f"LED mean {r['iled']*1e6:.3g}uA peak {r['iledpk']*1e3:.3g}mA {r['pled']*1e3:.3g}mW s {r['s'][0]:.1f}..{r['s'][1]:.1f}" if 's' in r else f"LED {r['iled']*1e6:.3g}uA V {r['cp'][1]-r['cn'][0]:.2f}"
        print(f"{n:22s} {a} | from field {r['pin']*1e3:.3g}mW transistors {sum(r['pq'])*1e3:.3g}mW loop {r['I0'][3]*1e3:.3g}mA top {r['ant'][1]:.0f}V")
S=dict(
 load=lambda:tab('load, 1 V',[(f'R={R}',dict(R=R,f=F)) for R in (30,100,200,300,500,1000,3000,10000)]),
 field=lambda:tab('field, 1 kOhm',[(f'E={E}',dict(E=E,f=F,T=2e-4,rec=.8)) for E in (.1,.2,.3,.4,.5,.7,1,2,5,10)]),
 tune=lambda:tab('plates, 1 kOhm, 1 V',[(f'Cv={c}p',dict(Cv=c*1e-12,f=F)) for c in (8,9,9.4,9.6,9.8,10,10.2,10.4,10.6,11,12)]),
 led=lambda:tab('plates, LED, 1 V',[(f'Cv={c}p',{**LED,'Cv':c*1e-12}) for c in (8,8.5,9,9.25,9.5,9.8,10,10.2,10.5,10.8,11,11.5,12)]+[(f'E={E}',{**LED,'E':E}) for E in (.3,.5,.7,2,5,10)]),
 am=lambda:tab('modulation, LED, 1 V',[(f'fm={m}k',{**LED,'fm':m*1e3}) for m in (50,100,150,180,200,220,250,300,400)]+[(f'depth={x}',{**LED,'depth':x}) for x in (0,.1,.3,.5)]+[(f'n={n}',{**LED,'n':n}) for n in (1,2,3,5)]+[(f'Lp={x}u fm={m}k',{**LED,'Lp':x*1e-6,'fm':m*1e3}) for x,m in ((60,200),(60,280),(90,200),(90,230),(150,200),(150,180))]+[('LED without transformer',{**LED,'load':'LED'})]),
 const=lambda:tab('constant field, transformer and LED',[(f'E={E}',{**LED,'depth':0,'E':E,'T':6e-4,'rec':.8}) for E in (1,5,10,20,40)]),
 lid=lambda:tab('lid, LED, 1 V',[(f'lid={a}p Cv={c}p',{**LED,'Ca':(4+a)*1e-12,'Cv':c*1e-12}) for a,c in ((0,10),(1,10),(2,10),(3,10),(1,9),(2,8),(3,7))]))
# Two Schottky diodes in place of the transistors, the LED straight between the outputs, constant field; the frequency with the most power in the LED
def schottky(f,Cv=3.,RL=22.,E=1.,total=14.,T=1.2e-4,d='2.2e-8 1.08 6 0.7e-12'):
    s=f"D cp cn {D['Is']} {D['N']} {D['Rd']} 0\nD e cp {d}\nD cn e {d}\nC ant 0 {(total-Cv)*1e-12}\nC ant e {Cv*1e-12}\nW ant 0 {D['L']} {RL}\nC cp 0 1e-9\nC cn 0 1e-9\nE {E} {f*1e3} 0 0 0\nO 2e-9 {T} .7\n"
    r=json.loads(subprocess.run([os.path.join(os.path.dirname(os.path.abspath(__file__)),'rx')],input=s,capture_output=True,text=True).stdout); return {**r,'f':f}
def peak(o):
    c=max((schottky(f,T=8e-5,**o) for f in range(4800,5250,25)),key=lambda r:r['pled'])['f']
    return max((schottky(c+d,**o) for d in (-16,-8,0,8,16)),key=lambda r:r['pled'])
def eff():
    J=[dict(Cv=c) for c in (1.5,2,3,4,6)]+[dict(Cv=c,RL=11) for c in (2,3,4,6)]+[dict(E=e) for e in (.2,.3,.5,2)]
    print('## Schottky diodes and LED')
    with TP(4) as p:
        for o,r in zip(J,p.map(peak,J)): print(f"{str(o):24s} {r['f']}k LED {r['iled']*1e6:.3g}uA {r['pled']*1e3:.3g}mW | from field {r['pin']*1e3:.3g}mW, {r['pled']/r['pin']*100:.0f}% coil {o.get('RL',22)*r['I0'][3]**2*1e3:.3g}mW top {r['ant'][1]:.0f}V")
    tab('weak field, frequency kept: diodes 4.917 MHz',[]); [print(f"E={e} LED {schottky(4917,E=e)['iled']*1e6:.2g}uA") for e in (.2,.3,.5)]
    tab('weak field, transistors and LED, modulated',[(f'E={e} f={f}k',{**LED,'E':e,'f':f*1e3}) for e in (.3,.5,.7) for f in (4900,4920,4940,4960,4980)])
S['eff']=eff
if __name__=='__main__':
    for w in sys.argv[1:] or S: S[w]()
