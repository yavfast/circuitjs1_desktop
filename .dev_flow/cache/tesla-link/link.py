# The link with an ideal gate drive (no oscillator): python3 link.py [distance|height|tuning]; needs coil.py beside it.
# Steady state of the switched circuit: MOSFET as Ron/Roff, body diode and avalanche as clamps; exact matrix exponentials
import numpy as np, sys
D=dict(vcc=15.,f0=1218.5e3,L2=6.6e-3,R2=296.,L1=1.68e-6,k1=.23,R1=.05,L3=1.70e-6,k3=.146,R3=.04,C3=1e-8,ke=.0072,Rt=29.,Coss=240e-12,Cd=0.,Ron=.1,vz=100.,duty=.5)
def expm(A):
    n=max(0,int(np.ceil(np.log2(max(1e-9,np.abs(A).sum(1).max()))))+3); B=A/2**n; X=np.eye(len(A)); T=np.eye(len(A))
    for k in range(1,10): T=T@B/k; X=X+T
    for _ in range(n): X=X@X
    return X
def run(f,steps=200,cycles=130,**o):
    p={**D,**o}; C2=1/((2*np.pi*p['f0'])**2*p['L2']); Cm=p['ke']*C2
    M1=p['k1']*np.sqrt(p['L1']*p['L2']); M3=p['k3']*np.sqrt(p['L3']*p['L2']); L3t=p['L3']+p.get('Lx',0.)
    # x = i1 (vcc->d), i2 (coil 1, into the top), i4 (coil 2), i3 (tank), vd, w1, w2, vc3 ; e.m.f. with dots at the tops
    L=np.array([[p['L1'],M1,0,0],[M1,p['L2'],0,0],[0,0,p['L2'],M3],[0,0,M3,L3t]]); Li=np.linalg.inv(L)
    C=np.array([[p['Coss']+p['Cd'],0,0,0],[0,C2,-Cm,0],[0,-Cm,C2,0],[0,0,0,p['C3']]]); Ci=np.linalg.inv(C)
    def mats(G,I0):
        A=np.zeros((9,9))
        # L di/dt = e : i1: vcc - vd - R1 i1 ; i2 (into dot from top): w1 - R2 i2 ; i4: w2 - R2 i4 ; i3: -(vc3 + (Rt+R3) i3)
        E=np.zeros((4,9)); E[0,8]=p['vcc'];E[0,4]=-1;E[0,0]=-p['R1']; E[1,5]=1;E[1,1]=-p['R2']; E[2,6]=1;E[2,2]=-p['R2']; E[3,7]=-1;E[3,3]=-(p['Rt']+p['R3'])
        J=np.zeros((4,9)); J[0,0]=1;J[0,4]=-G;J[0,8]=I0; J[1,1]=-1; J[2,2]=-1; J[3,3]=1
        A[:4]=Li@E; A[4:8]=Ci@J; return A
    dt=1/f/steps; on=expm(mats(1/p['Ron'],0)*dt); off=expm(mats(1e-7,0)*dt); Rc=.05
    neg=expm(mats(1/Rc,-.8/Rc)*dt); pos=expm(mats(1/Rc,p['vz']/Rc)*dt)
    x=np.zeros(9); x[8]=1; non=int(round(steps*p['duty'])); X=[]
    for c in range(cycles):
        for s in range(steps):
            m=on if s<non else (neg if x[4]<-.8 else pos if x[4]>p['vz'] else off)
            x=m@x
            if c>=cycles-20: X.append(np.r_[x,0 if s<non else 1])
    X=np.array(X); i1,i2,i4,i3,vd,w1,w2,vc=X[:,:8].T
    offp=X[:,9]>0
    pin=p['vcc']*i1.mean(); pl=p['Rt']*(i3**2).mean()
    pr=p['R2']*(i2**2).mean(); pr2=p['R2']*(i4**2).mean()
    return dict(f=f,pin=pin,pl=pl,eff=pl/pin,pcoil1=pr,pcoil2=pr2,vd=vd.max(),w1=np.abs(w1).max(),w2=np.abs(w2).max(),isw=(vd[~offp]/p['Ron']).max(),rest=pin-pl-pr-pr2)
def ct(R1,AL,f):   # lamp seen from the tank wire: R1 = R/n^2 beside the magnetising inductance of one pass
    X=2*np.pi*f*AL; return R1*X*X/(R1*R1+X*X), R1*R1*AL/(R1*R1+X*X)
def show(n,r): print(f"{n:22s} f={r['f']/1e3:7.1f}k Pin {r['pin']:5.2f} load {r['pl']:.3f} eff {r['eff']*100:4.1f}% coil1 {r['pcoil1']:.2f} coil2 {r['pcoil2']:.2f} switch {r['rest']:.2f} Vd {r['vd']:.0f} top1 {r['w1']:.0f} top2 {r['w2']:.0f} Isw {r['isw']:.1f}")
RT,LX=ct(16,5e-6,1.226e6)                      # lamp of 144 Ohm behind 1:3 on a core of 5 uH
B=dict(Rt=RT,Lx=LX,Cd=1e-9,duty=.33,steps=80,cycles=220)
def best(**o):                                # the frequency with the most power in the lamp: close coils have two peaks
    g=lambda fs: max((run(f*1e3,**{**B,**o}) for f in fs),key=lambda r:r['pl'])
    f=g(range(1150,1311,8))['f']/1e3; return g(f+x for x in range(-6,7,2))
if __name__=='__main__':
    from coil import Coil
    what=sys.argv[1] if len(sys.argv)>1 else 'distance'
    if what=='tuning':
        for f in (1210,1216,1219,1221,1223,1225,1227,1229,1232,1238): show('',run(f*1e3,**{**B,'steps':120}))
    elif what=='height':
        for h in (.02,.05,.1,.2,.4,.8): ke=float(Coil(1200,.029,.118,h,n=50).far(.472)[0]); show(f"h={h*100:.0f}cm ke={ke:.4f}",best(ke=ke))
    else:
        c=Coil(1200,.029,.118,.05,n=50)
        for d in (.15,.236,.354,.472,.708,.944): ke=float(c.far(d)[0]); show(f"d={d*1e3:.0f}mm ke={ke:.4f}",best(ke=ke))
