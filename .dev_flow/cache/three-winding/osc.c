// Transient of the circuit of README.md: trapezoidal rule on charges, Gummel-Poon transistors.
// gcc -O3 -o osc osc.c -lm; ./osc beta=200 R=15 T=3e-4 rec=.8   (n1=-1: ends swapped; la=1 q2=0: lamp at Q1, no Q2)
#include <stdio.h>
#include <stdlib.h>
#include <string.h>
#include <math.h>
#define N 10
enum{P,A,B,C,B1,B2,LD,I2,I1,I3};
double V=1.5,L=44e-6,k=.93,n2=1,n1=1,n3=1,beta1=100,beta2=100,Cc=10e-9,Cl=1e-6,R=5,Rb=1e3,Rg=5e5,Rw=.2,Rs=.2,h=1e-8,T=1e-3,rec=.6,Cw=30e-12,q2=1,tr=1e-7,tf=8e-10,la=0;
int dump=0; const double VT=.025865;
static double lim(double v){return v>1.1?1.1:v;}
static double ex(double v,double n){double u=v/(n*VT); return u>45?exp(45)*(1+u-45):exp(u);} 
static double dq(double c0,double vj,double m,double v){ // depletion charge
  double f=.5*vj; if(v<f) return c0*vj/(1-m)*(1-pow(1-v/vj,1-m));
  double qf=c0*vj/(1-m)*(1-pow(.5,1-m)),cf=c0*pow(.5,-m); double d=v-f; return qf+cf*d+cf*m/(2*vj*.5)*d*d;}
static void bjt(double vbe,double vbc,double beta,double*ib,double*ic,double*qbe,double*qbc){
  const double IS=2.95e-13,BR=23.8,IKF=1.1,IKR=.1,ISE=1.8e-13,NE=1.5,ISC=7e-12,NC=1.38,VAF=137,VAR=8.4;
  double f=IS*(ex(vbe,1)-1),r=IS*(ex(vbc,1)-1),a=1/fmax(1-vbc/VAF-vbe/VAR,.2),b=f/IKF+r/IKR,qb=a/2*(1+sqrt(1+4*fmax(b,-.24)));
  double e=ISE*(ex(vbe,NE)-1),c=ISC*(ex(vbc,NC)-1);
  *ib=f/beta+e+r/BR+c; *ic=(f-r)/qb-r/BR-c; *qbe=tf*f/qb+dq(2.2e-10,.72,.37,vbe); *qbc=tr*r+dq(6.8e-11,.55,.37,vbc);}
static void eval(const double*x,double*g,double*q){
  memset(g,0,N*8);memset(q,0,N*8); double i,c;
#define RES(a,b,r) i=(x[a]-x[b])/(r);g[a]+=i;g[b]-=i;
#define CAP(a,b,cc) c=(cc)*(x[a]-x[b]);q[a]+=c;q[b]-=c;
  g[P]+=(x[P]-V)/Rs; RES(C,B1,Rb) RES(P,B2,Rb) g[B1]+=x[B1]/Rg; g[B2]+=x[B2]/Rg; g[LD]+=x[LD]/R;
  CAP(C,P,Cc) {int ln=la?A:B; CAP(ln,LD,Cl)} q[A]+=Cw*x[A];q[B]+=Cw*x[B];q[C]+=Cw*x[C]; q[B2]+=1e-13*x[B2];
  double ib,ic,qe,qc; bjt(x[B1],x[B1]-x[A],beta1,&ib,&ic,&qe,&qc); g[B1]+=ib;g[A]+=ic;q[B1]+=qe+qc;q[A]-=qc;
  if(q2){bjt(x[B2],x[B2]-x[B],beta2,&ib,&ic,&qe,&qc); g[B2]+=ib;g[B]+=ic;q[B2]+=qe+qc;q[B]-=qc;}
  double n[3]={n2,n1,n3}; int d[3]={A,B,B},s[3]={P,A,C};
  for(int j=0;j<3;j++){int r=7+j; g[d[j]]+=x[r];g[s[j]]-=x[r]; g[r]=-(x[d[j]]-x[s[j]])+Rw*fabs(n[j])*x[r];
    for(int m=0;m<3;m++) q[r]+=L*n[j]*n[m]*(j==m?1:k)*x[7+m];}
}
static int solve(double M[N][N],double*b){for(int i=0;i<N;i++){int p=i;for(int j=i+1;j<N;j++)if(fabs(M[j][i])>fabs(M[p][i]))p=j;
  if(fabs(M[p][i])<1e-300)return 1; if(p!=i){for(int c=0;c<N;c++){double t=M[i][c];M[i][c]=M[p][c];M[p][c]=t;}double t=b[i];b[i]=b[p];b[p]=t;}
  for(int j=i+1;j<N;j++){double f=M[j][i]/M[i][i]; if(f==0)continue; for(int c=i;c<N;c++)M[j][c]-=f*M[i][c]; b[j]-=f*b[i];}}
  for(int i=N-1;i>=0;i--){for(int c=i+1;c<N;c++)b[i]-=M[i][c]*b[c]; b[i]/=M[i][i];} return 0;}
static int step(double*x,double*g0,double*q0,double h){
  double y[N],g[N],q[N],g1[N],q1[N],M[N][N],F[N]; memcpy(y,x,sizeof y);
  for(int it=0;it<60;it++){eval(y,g,q); for(int i=0;i<N;i++)F[i]=-((q[i]-q0[i])/h+.5*(g[i]+g0[i]));
    for(int j=0;j<N;j++){double e=1e-6,s=y[j];y[j]+=e;eval(y,g1,q1);y[j]=s;for(int i=0;i<N;i++)M[i][j]=((q1[i]-q[i])/h+.5*(g1[i]-g[i]))/e;}
    if(solve(M,F))return 1; double m=0; for(int j=0;j<7;j++)m=fmax(m,fabs(F[j])); double a=m>.3?.3/m:1; for(int j=0;j<N;j++)y[j]+=a*F[j];
    if(m<1e-6){memcpy(x,y,sizeof y);eval(x,g0,q0);return 0;}} return 1;}
int main(int c,char**v){struct{char*n;double*p;}K[]={{"V",&V},{"L",&L},{"k",&k},{"n2",&n2},{"n1",&n1},{"n3",&n3},{"beta1",&beta1},{"beta2",&beta2},{"C",&Cc},{"Cl",&Cl},{"R",&R},{"Rb",&Rb},{"Rg",&Rg},{"Rw",&Rw},{"Rs",&Rs},{"h",&h},{"T",&T},{"rec",&rec},{"Cw",&Cw},{"q2",&q2},{"tr",&tr},{"tf",&tf},{"la",&la}};
  for(int i=1;i<c;i++){char*e=strchr(v[i],'=');if(!e)continue;*e=0;double z=atof(e+1);if(!strcmp(v[i],"beta"))beta1=beta2=z;else if(!strcmp(v[i],"dump"))dump=(int)z;else{int ok=0;for(int j=0;j<23;j++)if(!strcmp(K[j].n,v[i])){*K[j].p=z;ok=1;}if(!ok){printf("? %s\n",v[i]);return 1;}}*e='=';}
  double x[N]={0},g[N],q[N];eval(x,g,q); long n=(long)(T/h),r0=(long)(rec*n),cnt=0; double mn[7],mx[7],pi=0,pl=0,me=0,p1=0,p2=0,iv2=0; for(int j=0;j<7;j++){mn[j]=1e9;mx[j]=-1e9;}
  float*bb=malloc((n-r0+2)*4); 
  for(long s=0;s<n;s++){ if(step(x,g,q,h)){int bad=0;double hh=h/16;for(int z=0;z<16&&!bad;z++)bad=step(x,g,q,hh);if(bad){printf("no convergence at %g\n",s*h);return 1;}}
    if(dump&&s>=n-dump)printf("%g %g %g %g %g %g %g %g %g %g %g\n",s*h,x[0],x[1],x[2],x[3],x[4],x[5],x[6],x[7],x[8],x[9]);
    if(s>=r0){bb[cnt]=x[C];cnt++;for(int j=0;j<7;j++){mn[j]=fmin(mn[j],x[j]);mx[j]=fmax(mx[j],x[j]);} double i=(V-x[P])/Rs;pi+=V*i;pl+=x[LD]*x[LD]/R;double a,b_,e,f;bjt(x[B1],x[B1]-x[A],beta1,&a,&b_,&e,&f);p1+=b_*x[A]+a*x[B1];bjt(x[B2],x[B2]-x[B],beta2,&a,&b_,&e,&f);p2+=q2*(b_*x[B]+a*x[B2]);}}
  for(long i=0;i<cnt;i++)me+=bb[i];me/=cnt; double hy=.1*(mx[C]-mn[C]);long f1=-1,l=0;int nc=0,ar=0;for(long i=0;i<cnt;i++){if(bb[i]<me-hy)ar=1;else if(ar&&bb[i]>me+hy){ar=0;if(f1<0)f1=i;else nc++;l=i;}}
  double fr=nc?nc/((l-f1)*h):0; if(!dump)printf("f=%.1fkHz Pin=%.4gW Pl=%.4gW eff=%.2g%% Q1=%.3gW Q2=%.3gW A[%.2f %.2f] B[%.2f %.2f] C[%.2f %.2f] b1[%.2f %.2f]\n",fr/1e3,pi/cnt,pl/cnt,100*pl/pi,p1/cnt,p2/cnt,mn[A],mx[A],mn[B],mx[B],mn[C],mx[C],mn[B1],mx[B1]);
}
