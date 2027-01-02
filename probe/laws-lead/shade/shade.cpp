// Axisymmetric Euler equations (MUSCL-Hancock, HLLC, ideal air): what a rigid ring wall leaves of a blast behind it.
// g++ -O3 -march=native -fopenmp shade.cpp -o shade ; ./shade <R wall> <H wall, 0 none> <Rmax> <Zmax> <dx> <t end ms>    lengths in m for 1 kg of TNT in free air
#include <cmath>
#include <cstdio>
#include <cstdlib>
#include <vector>
#include <algorithm>
using namespace std; const double G=1.4,P0=101325,RHO=1.225; struct U{double r,u,v,p;}; struct C{double r,mu,mv,e;};
static C cons(const U&q){return {q.r,q.r*q.u,q.r*q.v,q.p/(G-1)+.5*q.r*(q.u*q.u+q.v*q.v)};}
static U prim(const C&c){U q;q.r=max(c.r,1e-4);q.u=c.mu/q.r;q.v=c.mv/q.r;q.p=max((G-1)*(c.e-.5*q.r*(q.u*q.u+q.v*q.v)),10.);return q;}
static C flux(const U&q){double e=q.p/(G-1)+.5*q.r*(q.u*q.u+q.v*q.v);return {q.r*q.u,q.r*q.u*q.u+q.p,q.r*q.u*q.v,(e+q.p)*q.u};}
static C hllc(const U&l,const U&r){double cl=sqrt(G*l.p/l.r),cr=sqrt(G*r.p/r.r),sl=min(l.u-cl,r.u-cr),sr=max(l.u+cl,r.u+cr);if(sl>=0)return flux(l);if(sr<=0)return flux(r);
 double sm=(r.p-l.p+l.r*l.u*(sl-l.u)-r.r*r.u*(sr-r.u))/(l.r*(sl-l.u)-r.r*(sr-r.u));const U&q=sm>=0?l:r;double s=sm>=0?sl:sr;C c=cons(q),f=flux(q);double k=q.r*(s-q.u)/(s-sm);
 C d={k,k*sm,k*q.v,k*(c.e/q.r+(sm-q.u)*(sm+q.p/(q.r*(s-q.u))))};return {f.r+s*(d.r-c.r),f.mu+s*(d.mu-c.mu),f.mv+s*(d.mv-c.mv),f.e+s*(d.e-c.e)};}
static double lim(double a,double b){return a*b<=0?0:2*a*b/(a+b);}
int main(int n,char**a){double Rw=atof(a[1]),H=atof(a[2]),Rm=atof(a[3]),Zm=atof(a[4]),dx=atof(a[5]),T=atof(a[6])/1000;int NX=Rm/dx,NZ=Zm/dx,W=NX+4;vector<U>q(W*(NZ+4));vector<char>s(W*(NZ+4),0);
 auto I=[&](int i,int k){return (k+2)*W+i+2;};double r0=.25,E=4.6e6,vol=4./3*M_PI*r0*r0*r0;
 for(int k=0;k<NZ;k++)for(int i=0;i<NX;i++){double r=(i+.5)*dx,z=(k+.5)*dx,d=hypot(r,z);bool in=d<r0;q[I(i,k)]={in?RHO+1/vol:RHO,0,0,in?(G-1)*E/vol:P0};if(H>0&&r>=Rw&&r<Rw+max(.1,2.01*dx)&&z<H)s[I(i,k)]=1;}
 // the exact energy of what the cells hold
 double e=0;for(int k=0;k<NZ;k++)for(int i=0;i<NX;i++)if(hypot((i+.5)*dx,(k+.5)*dx)<r0)e+=q[I(i,k)].p/(G-1)*2*2*M_PI*(i+.5)*dx*dx*dx;
 for(int k=0;k<NZ;k++)for(int i=0;i<NX;i++)if(hypot((i+.5)*dx,(k+.5)*dx)<r0)q[I(i,k)].p*=E/e;
 vector<float>pk(NX*NZ,0),im(NX*NZ,0),best(NX*NZ,0);vector<C>c(q.size());double t=0;
 while(t<T){for(int k=0;k<NZ;k++){for(int g=1;g<=2;g++){q[I(-g,k)]=q[I(g-1,k)];q[I(-g,k)].u*=-1;q[I(NX-1+g,k)]=q[I(NX-1,k)];}}
  for(int i=-2;i<NX+2;i++)for(int g=1;g<=2;g++){q[I(i,-g)]=q[I(i,g-1)];q[I(i,-g)].v*=-1;q[I(i,NZ-1+g)]=q[I(i,NZ-1)];}
  double m=0;
#pragma omp parallel for reduction(max:m)
  for(int k=0;k<NZ;k++)for(int i=0;i<NX;i++){U&w=q[I(i,k)];if(!s[I(i,k)])m=max(m,max(fabs(w.u),fabs(w.v))+sqrt(G*w.p/w.r));}
  double dt=.4*dx/m;
#pragma omp parallel for schedule(static)
  for(int k=0;k<NZ;k++)for(int i=0;i<NX;i++){int o=I(i,k);if(s[o])continue;C x=cons(q[o]);double L=dt/dx,rc=(i+.5)*dx;
   for(int ax=0;ax<2;ax++)for(int sg=0;sg<2;sg++){int st=ax?W:1;int l=sg?o:o-st;// face between l and l+st
     auto get=[&](int j,int mirror)->U{U w=q[j];if(s[j]){w=q[mirror];(ax?w.v:w.u)*=-1;}return w;};
     int rr=l+st;U A=get(l-st,l),B=get(l,rr),D=get(rr,l),F=get(rr+st,rr);if(s[l]){A=get(rr+st,rr);(ax?A.v:A.u)*=-1;}if(s[rr]){F=get(l-st,l);(ax?F.v:F.u)*=-1;}
     auto half=[&](const U&a,const U&b,const U&c,double sgn){U d={lim(b.r-a.r,c.r-b.r),lim(b.u-a.u,c.u-b.u),lim(b.v-a.v,c.v-b.v),lim(b.p-a.p,c.p-b.p)};double un=ax?b.v:b.u,dn=ax?d.v:d.u;
       U o={b.r+.5*sgn*d.r-.5*L*(un*d.r+b.r*dn),b.u+.5*sgn*d.u-.5*L*(un*d.u),b.v+.5*sgn*d.v-.5*L*(un*d.v),b.p+.5*sgn*d.p-.5*L*(un*d.p+G*b.p*dn)};(ax?o.v:o.u)-=.5*L*d.p/b.r;if(o.r<=1e-4||o.p<=10)return b;return o;};
     U l2=half(A,B,D,1),r2=half(B,D,F,-1);if(ax){swap(l2.u,l2.v);swap(r2.u,r2.v);}C f=hllc(l2,r2);if(ax)swap(f.mu,f.mv);double sn=(sg?-1:1)*L,ar=ax?1:(sg?(i+1)*dx:i*dx)/rc;x.r+=sn*ar*f.r;x.mu+=sn*ar*f.mu;x.mv+=sn*ar*f.mv;x.e+=sn*ar*f.e;}
   x.mu+=dt*q[o].p/rc;c[o]=x;}
#pragma omp parallel for
  for(int k=0;k<NZ;k++)for(int i=0;i<NX;i++){int o=I(i,k);if(s[o])continue;q[o]=prim(c[o]);float p=q[o].p-P0;int j=k*NX+i;pk[j]=max(pk[j],p);im[j]+=p*dt;best[j]=max(best[j],im[j]);}
  t+=dt;}
 fprintf(stderr,"done %d x %d\n",NX,NZ);
 // table: ground distance behind the wall and height, in wall heights (or metres without a wall: every .25 m)
 for(double x=.25;x<Rm;x+=.25)for(double z:{0.,.25,.5,1.,2.,3.}){if(z>=Zm)continue;int j=(int)(z/dx)*NX+(int)(x/dx);printf("%.2f %.2f %.1f %.3f\n",x,z,pk[j],best[j]);}}
