#version 430
layout(local_size_x=8,local_size_y=8,local_size_z=4) in;
#include common
layout(rgba16f,binding=0) uniform writeonly image3D O;
uniform int AX; uniform float N2; uniform float VC; uniform float COOL;
// conservative flux-form semi-Lagrangian pass along AX (Lin-Rood walk, Easter air mass)
ivec3 E;
float d_(ivec3 c,int a){float d=u_(c)[a]*DT/H; return d;}
float mass(ivec3 c){float m=1.; for(int a=0;a<AX;a++){ivec3 e=ivec3(0);e[a]=1;m-=d_(c+e,a)-d_(c,a);} return max(m,.05);}
vec4 q_(ivec3 c){return inside(c)?texelFetch(S,c,0):vec4(0);}
vec4 flux(ivec3 c){ // through the -AX face of c, positive toward +
 float d=d_(c,AX); if(AX==1)d+=0.; if(f_(c)[AX]<=0.)return vec4(0); float sg=sign(d); float left=abs(d); vec4 fl=vec4(0); ivec3 k=d>0.?c-E:c; ivec3 st=d>0.?-E:E;
 for(int i=0;i<5&&left>1e-5;i++){ if(!inside(k))break; float m=mass(k); vec4 r=q_(k)/m; float t=min(left,m);
  float fr=t/m; if(fr<.999){ // van Leer slope along the walk (toward the face positive)
   vec4 a=q_(k-st)/mass(k-st),b=q_(k+st)/mass(k+st); if(f_(d>0.?k+E:k)[AX]<=0.)a=r; if(f_(d>0.?k:k+E)[AX]<=0.)b=r;
   vec4 x=a-r,y=r-b; vec4 s=mix(vec4(0),2.*x*y/(x+y+vec4(equal(x+y,vec4(0)))),greaterThan(x*y,vec4(0))); r+=.5*s*(1.-fr);}
  fl+=r*t; left-=t; if(f_(d>0.?k:k+E)[AX]<=0.)break; k+=st;}
 return fl*sg;}
float rn(uvec3 v){v=v*1664525u+1013904223u;v.x+=v.y*v.z;v.y+=v.z*v.x;v.z+=v.x*v.y;v^=v>>16u;v.x+=v.y*v.z;return float(v.x&0xffffu)/65536.;}
uniform int SEED;
vec4 qz(vec4 x,ivec3 c){float r=rn(uvec3(c)+uvec3(SEED,SEED*7,AX)); vec4 e=exp2(floor(log2(max(abs(x),vec4(6.2e-5))))-10.); return floor(x/e+r)*e;}
void main(){ivec3 c=ivec3(gl_GlobalInvocationID); if(any(greaterThanEqual(c,N)))return; E=ivec3(0);E[AX]=1;
 vec4 q=q_(c); q+=flux(c)-flux(c+E);
 if(AX==2){ // coarse settling, stratification, cooling
  vec4 up=q_(c+ivec3(0,1,0)); float w=VC*DT/H; q.z+=w*(up.z*step(.01,f_(c+ivec3(0,1,0)).y)-texelFetch(S,c,0).z);
  q.w-=DT*N2*.5*(u_(c).y+u_(c+ivec3(0,1,0)).y); q.w*=exp(-DT*COOL*abs(q.w));}
 if(f_(c).w<.5)q=vec4(0);
 q.xyz=max(q.xyz,0.); imageStore(O,c,qz(q,c));}
