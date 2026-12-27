import numpy as np
mu0=4e-7*np.pi; e0=8.8541878e-12; rho=1.72e-8
def KE(m):
    a=np.ones_like(m); b=np.sqrt(1-m); c=np.sqrt(m); s=0.5*c*c; p=1.0
    for _ in range(30):
        a,b,c=(a+b)/2,np.sqrt(a*b),(a-b)/2; s=s+p*c*c; p*=2
    K=np.pi/(2*a); return K,K*(1-s)
def Mloop(a,b,z):               # coaxial loops
    m=4*a*b/((a+b)**2+z*z); K,E=KE(m); k=np.sqrt(m); return mu0*np.sqrt(a*b)*((2/k-k)*K-2/k*E)
def Pring(a,b,z):               # potential on ring b of unit charge on ring a
    m=4*a*b/((a+b)**2+z*z); K,_=KE(m); return K/(2*np.pi**2*e0*np.sqrt((a+b)**2+z*z))
class Coil:
    def __init__(s,N,D,H,h0,n=80,top=0.0,rw=5e-4):
        # h0: bottom above the earth plane; top: length of the wire on the top (arrow)
        s.N,s.D,s.H=N,D,H; a=D/2; dz=H/n; z=h0+(np.arange(n)+.5)*dz; s.z=z; s.nt=N/n; s.a=a
        Z=z[:,None]-z[None,:]
        g=0.2235*dz                                            # GMD of a thin band
        A=np.full((n,n),a); s.L=s.nt**2*Mloop(A,A,np.where(np.eye(n)>0,g,Z))
        zz=z; r=np.full(n,a); w=np.full(n,g)
        if top>0:
            k=12; zt=h0+H+(np.arange(k)+.5)*top/k; zz=np.r_[z,zt]; r=np.r_[r,np.full(k,rw)]; w=np.r_[w,np.full(k,0.2235*top/k)]
        R1,R2=np.meshgrid(r,r); ZZ=zz[:,None]-zz[None,:]; ZI=zz[:,None]+zz[None,:]
        s.P=Pring(R1,R2,np.where(np.eye(len(zz))>0,w,ZZ))
        if h0<10: s.P=s.P-Pring(R1,R2,ZI)
        s.zz=zz; n2=len(zz); s.h0=h0
        C=np.linalg.inv(s.P); T=np.zeros((n2,n))              # node voltages by band: v = cumulative emf
        for i in range(n): T[i,:i]=1; T[i,i]=.5
        T[n:,:]=1
        # emf e = w^2 L i ; v = T e ; q = C v ; i = T^T q
        Mx=T.T@C@T@s.L; ev,vec=np.linalg.eig(Mx); k=np.argmax(ev.real); s.w=1/np.sqrt(ev[k].real); i=vec[:,k].real; 
        i=i/i[0]; s.i=i; s.v=T@(s.w**2*(s.L@i)); s.q=C@s.v     # per (A/w): V = w L I
        s.Ldc=s.L.sum(); s.Leq=i@s.L@i; s.f=s.w/2/np.pi; s.Ceq=1/(s.w**2*s.Leq)
        s.vtop=s.v[-1]/s.w                                     # volts at the top per ampere at the bottom
    def Rac(s,d):
        l=np.pi*s.D*s.N; r0=rho*l/(np.pi*d*d/4); n=s.N/s.H; B=mu0*n/2
        prox=np.pi*s.w**2*B*B*d**4/(128*rho)/(0.5*rho/(np.pi*d*d/4)); delta=np.sqrt(2*rho/(s.w*mu0))
        return r0, r0*(1+(d/2/delta)**4/48+prox)*np.mean(s.i**2)
    def loop(s,N,D,zc,d,p=1.3e-3):
        a=D/2; zs=zc+(np.arange(N)-(N-1)/2)*p; L=0
        for x in range(N):
            for y in range(N): L+= mu0*a*(np.log(8*a/(d/2))-2) if x==y else Mloop(np.array(a),np.array(a),np.array(zs[x]-zs[y]))
        M=sum((s.nt*Mloop(np.full(len(s.z),a),np.full(len(s.z),s.a),zz-s.z))@s.i for zz in zs); return L,M,M/np.sqrt(L*s.Leq)
    def far(s,d):
        dz=s.zz[:,None]-s.zz[None,:]; P=1/(4*np.pi*e0*np.sqrt(d*d+dz**2)); P0=P.copy()
        if s.h0<10: P=P-1/(4*np.pi*e0*np.sqrt(d*d+(s.zz[:,None]+s.zz[None,:])**2))
        ke=(s.q@P@s.q)/(s.q@s.P@s.q)
        m=s.nt*np.pi*s.a**2*s.i; Z=s.z[:,None]-s.z[None,:]; r=np.sqrt(d*d+Z*Z); Md=mu0/4/np.pi*(3*Z*Z/r**5-1/r**3)
        return ke,(m@Md@m)/s.Leq
if __name__=='__main__':
    for name,N,H,d in [('1200 turns, 118 mm, wire 0.08',1200,.118,.08e-3),('0.15 wire side by side in 118 mm, 700 turns',700,.118,.15e-3),('1200 turns of 0.15, 204 mm',1200,.204,.15e-3)]:
        for h0,top in [(99,0),(.05,0),(.05,.03),(.02,.0),(.10,.05)]:
            c=Coil(N,.029,H,h0,top=top); r0,ra=c.Rac(d); L1,M1,k1=c.loop(4,.055,h0+.012,1.1e-3); L3,M3,k3=c.loop(3,.082,h0+.012,1.1e-3); ke,km=c.far(.472)
            print(f"{name:44s} h0={h0:5} top={top:4} f={c.f/1e3:7.1f}k Ldc={c.Ldc*1e3:5.2f}m Leq={c.Leq*1e3:5.2f}m Ceq={c.Ceq*1e12:5.2f}p Vtop/I={c.vtop/1e3:5.1f}k Rdc={r0:4.0f} Rac={ra:4.0f} Q={c.w*c.Leq/ra:4.0f} | L4={L1*1e6:.2f}u k={k1:.3f} | L3={L3*1e6:.2f}u k={k3:.3f} f(10n)={1/2/np.pi/np.sqrt(L3*1e-8)/1e6:.3f}M | ke={ke:.4f} km={km:.5f}")
