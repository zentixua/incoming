// Plane pulse (triangular, peak and length given) against a rigid wall with a slit: the same solver as shade.cpp, planar. ./slit <slit m> <length L m> <peak Pa>
#include <cstdlib>
#define main axis_main
#include "shade.cpp"
#undef main
int main(int n,char**a){double g=atof(a[1]),Lw=atof(a[2]),pk=atof(a[3]),dx=min(g/8,Lw/20);double Xw=Lw*1.2+2,X=Xw+20,Z=26;int NX=X/dx,NZ=Z/dx,W=NX+4;vector<U>q(W*(NZ+4));vector<char>s(W*(NZ+4),0);auto I=[&](int i,int k){return (k+2)*W+i+2;};
 for(int k=0;k<NZ;k++)for(int i=0;i<NX;i++){double x=(i+.5)*dx,z=(k+.5)*dx,p=0,f=Lw*1.1;if(x<f&&x>f-Lw)p=pk*(1-(f-x)/Lw);double y=1+p/P0;double r=RHO*pow(y,1/G),c=sqrt(G*P0*y/r),c0=sqrt(G*P0/RHO),u=2/(G-1)*(c-c0);q[I(i,k)]={r,u,0,P0*y};if(g<90&&x>=Xw&&x<Xw+1&&z>g/2)s[I(i,k)]=1;}
 vector<float>P(NX*NZ,0),M(NX*NZ,0),B(NX*NZ,0);vector<C>c(q.size());double t=0,T=(X+Lw*1.5)/343;
 while(t<T){for(int k=0;k<NZ;k++)for(int h=1;h<=2;h++){q[I(-h,k)]=q[I(0,k)];q[I(NX-1+h,k)]=q[I(NX-1,k)];}for(int i=-2;i<NX+2;i++)for(int h=1;h<=2;h++){q[I(i,-h)]=q[I(i,h-1)];q[I(i,-h)].v*=-1;q[I(i,NZ-1+h)]=q[I(i,NZ-1)];}
  double m=0;for(int k=0;k<NZ;k++)for(int i=0;i<NX;i++){U&w=q[I(i,k)];if(!s[I(i,k)])m=max(m,max(fabs(w.u),fabs(w.v))+sqrt(G*w.p/w.r));}double dt=.4*dx/m;
  for(int k=0;k<NZ;k++)for(int i=0;i<NX;i++){int o=I(i,k);if(s[o])continue;C x=cons(q[o]);double L=dt/dx;for(int ax=0;ax<2;ax++)for(int sg=0;sg<2;sg++){int st=ax?W:1,l=sg?o:o-st,rr=l+st;auto get=[&](int j,int mi)->U{U w=q[j];if(s[j]){w=q[mi];(ax?w.v:w.u)*=-1;}return w;};
     U A=get(l,rr),D=get(rr,l);if(ax){swap(A.u,A.v);swap(D.u,D.v);}
     // slopes where both cells are free
     auto sl=[&](int j,double sgn,U b){if(s[j]||s[j-st]||s[j+st])return b;U d,e=q[j-st],f=q[j+st];if(ax){swap(e.u,e.v);swap(f.u,f.v);}d={lim(b.r-e.r,f.r-b.r),lim(b.u-e.u,f.u-b.u),lim(b.v-e.v,f.v-b.v),lim(b.p-e.p,f.p-b.p)};
       return U{b.r+.5*sgn*d.r-.5*L*(b.u*d.r+b.r*d.u),b.u+.5*sgn*d.u-.5*L*(b.u*d.u+d.p/b.r),b.v+.5*sgn*d.v-.5*L*b.u*d.v,b.p+.5*sgn*d.p-.5*L*(b.u*d.p+G*b.p*d.u)};};
     A=sl(l,1,A);D=sl(rr,-1,D);C f=hllc(A,D);if(ax)swap(f.mu,f.mv);double z=(sg?-1:1)*L;x.r+=z*f.r;x.mu+=z*f.mu;x.mv+=z*f.mv;x.e+=z*f.e;}c[o]=x;}
  for(int k=0;k<NZ;k++)for(int i=0;i<NX;i++){int o=I(i,k);if(s[o])continue;q[o]=prim(c[o]);float p=q[o].p-P0;int j=k*NX+i;P[j]=max(P[j],p);M[j]+=p*dt;B[j]=max(B[j],M[j]);}t+=dt;}
 for(double x:{2.,4.,8.,16.})for(double z:{0.,4.,8.,16.}){int j=(int)((z+.01)/dx)*NX+(int)((Xw+1+x)/dx);printf("%.0f %.0f %.0f %.3f\n",x,z,P[j],B[j]);}}
