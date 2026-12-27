// Transient of a small netlist (stdin): trapezoidal rule, Gummel-Poon transistors (BD136) with a breakdown of the base, coupled windings, a filament that heats up from cold.
// gcc -O3 -march=native -o net net.c -lm; used by variants.py. R a b v | C a b v | W dot other L Rw | K i j k | Q c b e beta | V p volts Rs | F a b W Vnom | B breakdown | O step span record_from | M node of the frequency
#include <stdio.h>
#include <stdlib.h>
#include <string.h>
#include <math.h>
#define MX 26
char nm[MX][8]; int nn=0;
static int nd(char*s){if(!strcmp(s,"0"))return -1;for(int i=0;i<nn;i++)if(!strcmp(nm[i],s))return i;strcpy(nm[nn],s);return nn++;}
double G[MX][MX],C[MX][MX],J[MX]; int N; const double VT=.025865; double BVE=8;
typedef struct{int c,b,e;double beta;}Qt; Qt Q[4];int nq=0;
typedef struct{int a,b;double L,R;}Wt; Wt W[8];int nw=0; double Km[8][8];
typedef struct{int a,b;double P,Vn,p,r;}Ft; Ft F[2];int nf=0;
static double ex(double v,double n){double u=v/(n*VT);return u>45?exp(45)*(1+u-45):exp(u);}
static double dq(double c0,double vj,double m,double v){double f=.5*vj;if(v<f)return c0*vj/(1-m)*(1-pow(1-v/vj,1-m));
 double qf=c0*vj/(1-m)*(1-pow(.5,1-m)),cf=c0*pow(.5,-m),d=v-f;return qf+cf*d+cf*m/vj*d*d;}
static double tf=8e-10,tr=1e-7;
static void bjt(double vbe,double vbc,double beta,double*o){
 const double IS=2.95e-13,BR=23.8,IKF=1.1,IKR=.1,ISE=1.8e-13,NE=1.5,ISC=7e-12,NC=1.38,VAF=137,VAR=8.4;
 double f=IS*(ex(vbe,1)-1),r=IS*(ex(vbc,1)-1),a=1/fmax(1-vbc/VAF-vbe/VAR,.2),b=f/IKF+r/IKR,qb=a/2*(1+sqrt(1+4*fmax(b,-.24)));
 double e=ISE*(ex(vbe,NE)-1),c=ISC*(ex(vbc,NC)-1); double z=-1e-6*ex(-(vbe+BVE),4);
 o[0]=f/beta+e+z+r/BR+c;o[1]=(f-r)/qb-r/BR-c;o[2]=tf*f/qb+dq(2.2e-10,.72,.37,vbe);o[3]=tr*r+dq(6.8e-11,.55,.37,vbc);}
static double lampR(double p,double P,double Vn){double Rh=Vn*Vn/P;return fmax(Rh/11,Rh*pow(p/P,.24));}
#define AT(v,i) ((i)<0?0:(v)[i])
static void ev(const double*x,double*g,double*q,double M1[MX][MX],double M2[MX][MX]){
 for(int i=0;i<N;i++){double s=J[i],t=0;for(int j=0;j<N;j++){s+=G[i][j]*x[j];t+=C[i][j]*x[j];}g[i]=s;q[i]=t;}
 if(M1){memcpy(M1,G,sizeof G);memcpy(M2,C,sizeof C);}
 for(int m=0;m<nf;m++){double y=1/F[m].r;int a=F[m].a,b=F[m].b;double i=y*(AT(x,a)-AT(x,b));if(a>=0)g[a]+=i;if(b>=0)g[b]-=i;
  if(M1){if(a>=0)M1[a][a]+=y;if(b>=0)M1[b][b]+=y;if(a>=0&&b>=0){M1[a][b]-=y;M1[b][a]-=y;}}}
 for(int m=0;m<nq;m++){int c=Q[m].c,b=Q[m].b,e=Q[m].e;double vb=AT(x,b),ve=vb-AT(x,e),vc=vb-AT(x,c),o[4],p[4],r[4];bjt(ve,vc,Q[m].beta,o);
  g[b]+=o[0];g[c]+=o[1];if(e>=0)g[e]-=o[0]+o[1];q[b]+=o[2]+o[3];q[c]-=o[3];if(e>=0)q[e]-=o[2];
  if(M1){const double d=1e-6;bjt(ve+d,vc,Q[m].beta,p);bjt(ve,vc+d,Q[m].beta,r);
   for(int k=0;k<4;k++){p[k]=(p[k]-o[k])/d;r[k]=(r[k]-o[k])/d;}
   #define ST(M,row,de,dc,s) if(row>=0){M[row][b]+=s*(de+dc);M[row][c]-=s*(dc);if(e>=0)M[row][e]-=s*(de);}
   ST(M1,b,p[0],r[0],1) ST(M1,c,p[1],r[1],1) ST(M1,e,(p[0]+p[1]),(r[0]+r[1]),-1)
   ST(M2,b,(p[2]+p[3]),(r[2]+r[3]),1) ST(M2,c,p[3],r[3],-1) ST(M2,e,p[2],r[2],-1)}}}
static int solve(double M[MX][MX],double*b){for(int i=0;i<N;i++){int p=i;for(int j=i+1;j<N;j++)if(fabs(M[j][i])>fabs(M[p][i]))p=j;if(fabs(M[p][i])<1e-300)return 1;
 if(p!=i){for(int c=i;c<N;c++){double t=M[i][c];M[i][c]=M[p][c];M[p][c]=t;}double t=b[i];b[i]=b[p];b[p]=t;}
 for(int j=i+1;j<N;j++){double f=M[j][i]/M[i][i];if(f==0)continue;for(int c=i+1;c<N;c++)M[j][c]-=f*M[i][c];b[j]-=f*b[i];}}
 for(int i=N-1;i>=0;i--){for(int c=i+1;c<N;c++)b[i]-=M[i][c]*b[c];b[i]/=M[i][i];}return 0;}
static int step(double*x,double*g0,double*q0,double h){double y[MX],g[MX],q[MX],R[MX];static double A[MX][MX],B[MX][MX];memcpy(y,x,sizeof y);
 for(int it=0;it<50;it++){ev(y,g,q,A,B);for(int i=0;i<N;i++){R[i]=-((q[i]-q0[i])/h+.5*(g[i]+g0[i]));for(int j=0;j<N;j++)A[i][j]=.5*A[i][j]+B[i][j]/h;}
  if(solve(A,R))return 1;double m=0;for(int j=0;j<nn;j++){if(!isfinite(R[j]))return 1;m=fmax(m,fabs(R[j]));}double a=m>.4?.4/m:1;for(int j=0;j<N;j++)y[j]+=a*R[j];
  if(m<1e-6){memcpy(x,y,sizeof y);ev(x,g0,q0,0,0);return 0;}}return 1;}
int main(int ac,char**av){char l[200],a[9],b[9],c[9],t;double v,w,h=2e-8,T=1e-3,rec=.7;int mon=0,dump=ac>1?atoi(av[1]):0;double vs=0,rs=0;int vp=0;
 while(fgets(l,200,stdin)){t=l[0];
  if(t=='Q'){sscanf(l+1,"%s %s %s %lf",a,b,c,&v);Q[nq].c=nd(a);Q[nq].b=nd(b);Q[nq].e=nd(c);Q[nq++].beta=v;}
  else if(t=='O')sscanf(l+1,"%lf %lf %lf",&h,&T,&rec); else if(t=='B')sscanf(l+1,"%lf",&BVE);
  else if(t=='K'){int i,j;sscanf(l+1,"%d %d %lf",&i,&j,&v);Km[i][j]=Km[j][i]=v;}
  else if(t=='M'){sscanf(l+1,"%s",a);mon=nd(a);}
  else if(t=='V'){sscanf(l+1,"%s %lf %lf",a,&vs,&rs);vp=nd(a);G[vp][vp]+=1/rs;J[vp]-=vs/rs;}
  else{v=w=0;sscanf(l+1,"%s %s %lf %lf",a,b,&v,&w);int p=nd(a),n=nd(b);
   if(t=='R'||t=='C'){double(*M)[MX]=t=='R'?G:C;double y=t=='R'?1/v:v;if(p>=0)M[p][p]+=y;if(n>=0)M[n][n]+=y;if(p>=0&&n>=0){M[p][n]-=y;M[n][p]-=y;}}
   if(t=='W'){W[nw].a=p;W[nw].b=n;W[nw].L=v;W[nw++].R=w;} if(t=='F'){F[nf].a=p;F[nf].b=n;F[nf].P=v;F[nf].Vn=w;F[nf].p=0;F[nf++].r=w*w/v/11;}}}
 N=nn+nw;for(int i=0;i<nn;i++)C[i][i]+=2e-12;
 for(int i=0;i<nw;i++){int r=nn+i;if(W[i].a>=0){G[W[i].a][r]+=1;G[r][W[i].a]-=1;}if(W[i].b>=0){G[W[i].b][r]-=1;G[r][W[i].b]+=1;}G[r][r]+=W[i].R;
  for(int j=0;j<nw;j++)C[r][nn+j]+=i==j?W[i].L:Km[i][j]*sqrt(W[i].L*W[j].L);}
 double x[MX]={0},g[MX],q[MX],mn[MX],mx[MX],pi=0,pl=0,me=0,pq[4]={0},ii=0,lv=0;ev(x,g,q,0,0);for(int j=0;j<N;j++){mn[j]=1e9;mx[j]=-1e9;}
 long n=(long)(T/h),r0=(long)(rec*n),ct=0;float*bb=malloc((n-r0+2)*4);double al=h/1.5e-4,ph=0; // the filament follows its power with 150 us, far faster than a real one: it only has to settle within a run

 for(long s=0;s<n;s++){if(step(x,g,q,h)){int bad=0;for(int z=0;z<32&&!bad;z++)bad=step(x,g,q,h/32);if(bad){printf("noconv %g\n",s*h);return 1;}}
  for(int m=0;m<nf;m++){double d=AT(x,F[m].a)-AT(x,F[m].b),p=d*d/F[m].r;F[m].p+=al*(p-F[m].p);F[m].r=lampR(F[m].p,F[m].P,F[m].Vn);if(s>=r0&&m==0){pl+=p;lv+=d*d;}}
  if(s==(r0+n)/2&&nf)ph=F[0].p;
  if(dump&&s>=n-dump){printf("%g",s*h);for(int j=0;j<N;j++)printf(" %g",x[j]);puts("");}
  if(s>=r0){bb[ct++]=x[mon];double i=(vs-x[vp])/rs;ii+=i;pi+=vs*i;for(int j=0;j<N;j++){mn[j]=fmin(mn[j],x[j]);mx[j]=fmax(mx[j],x[j]);}
   for(int m=0;m<nq;m++){double o[4],B=AT(x,Q[m].b),D=AT(x,Q[m].e),K=AT(x,Q[m].c);bjt(B-D,B-K,Q[m].beta,o);pq[m]+=o[1]*(K-D)+o[0]*(B-D);}}}
 if(dump){printf("#");for(int j=0;j<nn;j++)printf(" %s",nm[j]);puts("");}
 me=(mx[mon]+mn[mon])/2;double hy=.1*(mx[mon]-mn[mon]);long f1=-1,la=0;int nc=0,ar=0;for(long i=0;i<ct;i++){if(bb[i]<me-hy)ar=1;else if(ar&&bb[i]>me+hy){ar=0;if(f1<0)f1=i;else nc++;la=i;}}
 printf("{\"f\":%g,\"pin\":%g,\"pl\":%g,\"iin\":%g,\"q\":[%g,%g],\"drift\":%g,\"Rl\":%g,\"vrms\":%g",(nc?nc/((la-f1)*h):0),pi/ct,pl/ct,ii/ct,pq[0]/ct,pq[1]/ct,nf?F[0].p/fmax(ph,1e-9)-1:0,nf?F[0].r:0,sqrt(lv/ct));
 for(int j=0;j<N;j++)j<nn?printf(",\"%s\":[%.3g,%.3g]",nm[j],mn[j],mx[j]):printf(",\"I%d\":[%.3g,%.3g]",j-nn+1,mn[j],mx[j]);puts("}");}
