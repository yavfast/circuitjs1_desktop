// Transient of the resonant receiver: trapezoidal rule, Gummel-Poon BD139/BD140, coupled windings, diodes, a sine e.m.f. in series with winding 0.
// gcc -O3 -march=native -o rx rx.c -lm; used by scan.py. R a b v | C a b v | W dot other L Rw | K i j k | Q c b e (NPN) | P c b e (PNP) | D a k Is n Rs C (the first one is reported) | E amp f depth fm mode | O step span record_from
// mode 0: constant carrier, 1: sine modulation, 2: bursts of duty=depth at fm
#include <stdio.h>
#include <stdlib.h>
#include <string.h>
#include <math.h>
#define MX 16
char nm[MX][8]; int nn=0;
static int nd(char*s){if(!strcmp(s,"0"))return -1;for(int i=0;i<nn;i++)if(!strcmp(nm[i],s))return i;strcpy(nm[nn],s);return nn++;}
double G[MX][MX],C[MX][MX],J[MX]; int N; const double VT=.025865;
typedef struct{int c,b,e,s;}Qt; Qt Q[4];int nq=0; typedef struct{int a,k;double is,n,c;}Dt; Dt D[4];int ndd=0;
typedef struct{int a,b;double L,R;}Wt; Wt W[4];int nw=0; double Km[4][4];
typedef struct{double IS,BF,BR,IKF,IKR,ISE,NE,ISC,NC,VAF,VAR,CJE,VJE,MJE,CJC,VJC,MJC,TF,TR;}Mt;
Mt M[2]={{2.3985e-13,244.9,78.11,1.1863,1.096,1.0471e-14,1.2,1.9237e-13,1.10,98.5,7.46,2.92702e-10,.67412,.33,4.8831e-11,.5258,.3928,8e-10,1e-7},
         {2.9537e-13,201.4,23.8,1.0993,.1,1.8e-13,1.5,7e-12,1.38,137,8.4,2.2e-10,.72,.37,6.8291e-11,.55,.37,1e-9,1e-7}};
static double ex(double v,double n){double u=v/(n*VT);return u>45?exp(45)*(1+u-45):exp(u);}
static double dq(double c0,double vj,double m,double v){double f=.5*vj;if(v<f)return c0*vj/(1-m)*(1-pow(1-v/vj,1-m));
 double qf=c0*vj/(1-m)*(1-pow(.5,1-m)),cf=c0*pow(.5,-m),d=v-f;return qf+cf*d+cf*m/vj*d*d;}
static void bjt(const Mt*p,double vbe,double vbc,double*o){
 double f=p->IS*(ex(vbe,1)-1),r=p->IS*(ex(vbc,1)-1),a=1/fmax(1-vbc/p->VAF-vbe/p->VAR,.2),b=f/p->IKF+r/p->IKR,qb=a/2*(1+sqrt(1+4*fmax(b,-.24)));
 double e=p->ISE*(ex(vbe,p->NE)-1),c=p->ISC*(ex(vbc,p->NC)-1);
 o[0]=f/p->BF+e+r/p->BR+c;o[1]=(f-r)/qb-r/p->BR-c;o[2]=p->TF*f/qb+dq(p->CJE,p->VJE,p->MJE,vbe);o[3]=p->TR*r+dq(p->CJC,p->VJC,p->MJC,vbc);}
#define AT(v,i) ((i)<0?0:(v)[i])
#define AD(M,i,j,v) if((i)>=0&&(j)>=0)M[i][j]+=(v)
static void ev(const double*x,double*g,double*q,double M1[MX][MX],double M2[MX][MX]){
 for(int i=0;i<N;i++){double s=J[i],t=0;for(int j=0;j<N;j++){s+=G[i][j]*x[j];t+=C[i][j]*x[j];}g[i]=s;q[i]=t;}
 if(M1){memcpy(M1,G,sizeof G);memcpy(M2,C,sizeof C);}
 for(int m=0;m<ndd;m++){int a=D[m].a,k=D[m].k;double v=AT(x,a)-AT(x,k),i=D[m].is*(ex(v,D[m].n)-1),y=D[m].is*ex(v,D[m].n)/(D[m].n*VT);
  if(a>=0)g[a]+=i;if(k>=0)g[k]-=i;if(M1){AD(M1,a,a,y);AD(M1,k,k,y);AD(M1,a,k,-y);AD(M1,k,a,-y);}}
 for(int m=0;m<nq;m++){int c=Q[m].c,b=Q[m].b,e=Q[m].e,s=Q[m].s;const Mt*mo=&M[s<0];double vb=AT(x,b),ve=s*(vb-AT(x,e)),vc=s*(vb-AT(x,c)),o[4],p[4],r[4];bjt(mo,ve,vc,o);
  if(b>=0){g[b]+=s*o[0];q[b]+=s*(o[2]+o[3]);}if(c>=0){g[c]+=s*o[1];q[c]-=s*o[3];}if(e>=0){g[e]-=s*(o[0]+o[1]);q[e]-=s*o[2];}
  if(M1){const double d=1e-6;bjt(mo,ve+d,vc,p);bjt(mo,ve,vc+d,r);for(int k=0;k<4;k++){p[k]=(p[k]-o[k])/d;r[k]=(r[k]-o[k])/d;}
   #define ST(M,row,de,dc,z) {AD(M,row,b,z*((de)+(dc)));AD(M,row,c,-z*(dc));AD(M,row,e,-z*(de));}
   ST(M1,b,p[0],r[0],1) ST(M1,c,p[1],r[1],1) ST(M1,e,(p[0]+p[1]),(r[0]+r[1]),-1)
   ST(M2,b,(p[2]+p[3]),(r[2]+r[3]),1) ST(M2,c,p[3],r[3],-1) ST(M2,e,p[2],r[2],-1)}}}
static int solve(double M[MX][MX],double*b){for(int i=0;i<N;i++){int p=i;for(int j=i+1;j<N;j++)if(fabs(M[j][i])>fabs(M[p][i]))p=j;if(fabs(M[p][i])<1e-300)return 1;
 if(p!=i){for(int c=i;c<N;c++){double t=M[i][c];M[i][c]=M[p][c];M[p][c]=t;}double t=b[i];b[i]=b[p];b[p]=t;}
 for(int j=i+1;j<N;j++){double f=M[j][i]/M[i][i];if(f==0)continue;for(int c=i+1;c<N;c++)M[j][c]-=f*M[i][c];b[j]-=f*b[i];}}
 for(int i=N-1;i>=0;i--){for(int c=i+1;c<N;c++)b[i]-=M[i][c]*b[c];b[i]/=M[i][i];}return 0;}
double EA=0,EF=1,ED=0,EM=0;int mode=0;
static double emf(double t){double s=sin(2*M_PI*EF*t);if(mode==1)return EA*(1+ED*sin(2*M_PI*EM*t))*s;if(mode==2)return fmod(t*EM,1)<ED?EA*s:0;return EA*s;}
static int step(double*x,double*g0,double*q0,double h,double t1){double y[MX],g[MX],q[MX],R[MX];static double A[MX][MX],B[MX][MX];memcpy(y,x,sizeof y);J[nn]=-emf(t1);
 for(int it=0;it<60;it++){ev(y,g,q,A,B);for(int i=0;i<N;i++){R[i]=-((q[i]-q0[i])/h+.5*(g[i]+g0[i]));for(int j=0;j<N;j++)A[i][j]=.5*A[i][j]+B[i][j]/h;}
  if(solve(A,R))return 1;double m=0;for(int j=0;j<nn;j++){if(!isfinite(R[j]))return 1;if(j)m=fmax(m,fabs(R[j]));}double a=m>.3?.3/m:1;for(int j=0;j<N;j++)y[j]+=a*R[j];
  if(m<1e-7){memcpy(x,y,sizeof y);ev(x,g0,q0,0,0);return 0;}}return 1;}
int main(int ac,char**av){char l[200],a[9],b[9],c[9],t;double v,w,h=2e-9,T=1e-4,rec=.6;int dump=ac>1?atoi(av[1]):0,every=ac>2?atoi(av[2]):1;nd("ant");
 while(fgets(l,200,stdin)){t=l[0];
  if(t=='Q'||t=='P'){sscanf(l+1,"%s %s %s",a,b,c);Q[nq].c=nd(a);Q[nq].b=nd(b);Q[nq].e=nd(c);Q[nq++].s=t=='Q'?1:-1;}
  else if(t=='O')sscanf(l+1,"%lf %lf %lf",&h,&T,&rec);
  else if(t=='E')sscanf(l+1,"%lf %lf %lf %lf %d",&EA,&EF,&ED,&EM,&mode);
  else if(t=='K'){int i,j;sscanf(l+1,"%d %d %lf",&i,&j,&v);Km[i][j]=Km[j][i]=v;}
  else if(t=='D'){double is,n,rs,cj;sscanf(l+1,"%s %s %lf %lf %lf %lf",a,b,&is,&n,&rs,&cj);int p=nd(a),k=nd(b),j;{char z[8];sprintf(z,"dj%d",ndd);j=nd(z);}D[ndd].a=j;D[ndd].k=k;D[ndd].is=is;D[ndd++].n=n;
   AD(G,p,p,1/rs);AD(G,j,j,1/rs);AD(G,p,j,-1/rs);AD(G,j,p,-1/rs);AD(C,j,j,cj);AD(C,k,k,cj);AD(C,j,k,-cj);AD(C,k,j,-cj);}
  else if(t=='R'||t=='C'||t=='W'){v=w=0;sscanf(l+1,"%s %s %lf %lf",a,b,&v,&w);int p=nd(a),n=nd(b);
   if(t=='W'){W[nw].a=p;W[nw].b=n;W[nw].L=v;W[nw++].R=w;}else{double(*M)[MX]=t=='R'?G:C;double y=t=='R'?1/v:v;AD(M,p,p,y);AD(M,n,n,y);AD(M,p,n,-y);AD(M,n,p,-y);}}}
 N=nn+nw;for(int i=0;i<nn;i++)G[i][i]+=1e-9;
 for(int i=0;i<nw;i++){int r=nn+i;AD(G,W[i].a,r,1);AD(G,r,W[i].a,-1);AD(G,W[i].b,r,-1);AD(G,r,W[i].b,1);G[r][r]+=W[i].R;
  for(int j=0;j<nw;j++)C[r][nn+j]+=i==j?W[i].L:Km[i][j]*sqrt(W[i].L*W[j].L);}
 // row of winding 0: R i + L di/dt - (va-vb) - emf = 0, so i flows out of the bottom, from a to b, driven by v + emf
 double x[MX]={0},g[MX],q[MX],mn[MX],mx[MX],me[MX]={0},sq[MX]={0},pe=0,pq[4]={0},id=0,pd=0,ip=0;J[nn]=0;ev(x,g,q,0,0);for(int j=0;j<N;j++){mn[j]=1e9;mx[j]=-1e9;}
 long n=(long)(T/h),r0=(long)(rec*n),ct=0;
 if(dump){printf("#t");for(int j=0;j<nn;j++)printf(" %s",nm[j]);for(int j=0;j<nw;j++)printf(" I%d",j);puts("");}
 for(long s=0;s<n;s++){if(step(x,g,q,h,(s+1)*h)){int bad=0;for(int z=0;z<16&&!bad;z++)bad=step(x,g,q,h/16,(s+(z+1)/16.)*h);if(bad){printf("{\"err\":%g}\n",s*h);return 1;}}
  if(dump&&s>=n-dump&&s%every==0){printf("%g",(s+1)*h);for(int j=0;j<N;j++)printf(" %.5g",x[j]);puts("");}
  if(s>=r0){ct++;pe+=emf((s+1)*h)*x[nn];for(int j=0;j<N;j++){mn[j]=fmin(mn[j],x[j]);mx[j]=fmax(mx[j],x[j]);me[j]+=x[j];sq[j]+=x[j]*x[j];}
   for(int m=0;m<nq;m++){double o[4],B=AT(x,Q[m].b),D=AT(x,Q[m].e),K=AT(x,Q[m].c);int z=Q[m].s;bjt(&M[z<0],z*(B-D),z*(B-K),o);pq[m]+=z*(o[1]*(K-D)+o[0]*(B-D));}
   if(ndd){double V=AT(x,D[0].a)-AT(x,D[0].k),i=D[0].is*(ex(V,D[0].n)-1);id+=i;pd+=i*V;ip=fmax(ip,i);}}}
 printf("{\"pin\":%g,\"pq\":[%g,%g],\"iled\":%g,\"pled\":%g,\"iledpk\":%g",pe/ct,pq[0]/ct,pq[1]/ct,id/ct,pd/ct,ip);
 for(int j=0;j<N;j++){char z[9];if(j<nn)strcpy(z,nm[j]);else sprintf(z,"I%d",j-nn);printf(",\"%s\":[%.4g,%.4g,%.4g,%.4g]",z,mn[j],mx[j],me[j]/ct,sqrt(sq[j]/ct));}puts("}");}
