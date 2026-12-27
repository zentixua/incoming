#version 430
layout(local_size_x=8,local_size_y=8,local_size_z=4) in;
#include common
layout(rgba16f,binding=0) uniform writeonly image3D O; layout(rgba16f,binding=1) uniform writeonly image3D OU;
// source i: pos.xyz radius | soot dust coarse heat(b) per second | vel.xyz , radial speed | shape: flat, noise, -, -
struct Src{vec4 p,q,v,s;}; layout(std430,binding=0) buffer B{int n;int p0,p1,p2;Src a[];};
uniform vec4 WAVE; uniform vec4 WQ; // front centre x,z, radius, width | dust per s, outward m/s, layer m, coarse share
float h31(vec3 p){p=fract(p*.1031);p+=dot(p,p.zyx+31.32);return fract((p.x+p.y)*p.z);}
float vn(vec3 p){vec3 i=floor(p),f=p-i;f=f*f*(3.-2.*f);float r=0.;for(int k=0;k<8;k++){vec3 o=vec3(k&1,(k>>1)&1,k>>2);vec3 w=mix(1.-f,f,o);r+=w.x*w.y*w.z*h31(i+o);}return r;}
void main(){ivec3 c=ivec3(gl_GlobalInvocationID); if(any(greaterThan(c,N)))return;
 vec4 s=texelFetch(S,min(c,N-1),0); vec3 u=u_(c).xyz; vec4 f=f_(c);
 vec3 x=(vec3(c)+.5)*H;
 for(int i=0;i<n;i++){Src a=a[i]; 
  for(int k=0;k<4;k++){vec3 y=x; if(k<3)y[k]-=.5*H; vec3 d=y-a.p.xyz; vec3 e=d;e.y/=a.s.x; float r=length(e)/a.p.w; if(r>1.6)continue;
   vec3 dir=normalize(d+1e-3); float nz=mix(1.,2.*pow(vn(dir*3.+a.s.z)*.6+vn(dir*7.+a.s.z)*.4,1.5)/.75,a.s.y);
   float g=exp(-2.5*r*r); 
   if(k==3)s+=DT*a.q*g*nz*step(.5,f.w); else {vec3 t=a.v.xyz+a.v.w*dir*min(r,1.)*nz; float m=clamp(g*a.s.w*DT,0.,1.); u[k]=mix(u[k],t[k],m);} }
 }
 if(WQ.x+WQ.y>0.){ // the blast wave over the ground: only cells standing on a surface take dust
  vec2 d=x.xz-WAVE.xy; float r=length(d)+1e-3, g=exp(-pow((r-WAVE.z)/WAVE.w,2.)); float hs=1e3; for(int i=0;i<4;i++)if(f_(c-ivec3(0,i,0)).y<=0.){hs=(float(i)+.5)*H;break;}
  float l=exp(-hs/WQ.z); float nz=.35+1.3*vn(vec3(normalize(d)*9.,r*.12))*vn(vec3(x.xz*.35,7.))*2.; s.y+=DT*WQ.x*g*l*nz*(1.-WQ.w)*step(.5,f.w);s.z+=DT*WQ.x*g*l*nz*WQ.w*step(.5,f.w); vec2 t=normalize(d)*WQ.y*g*l*(.5+nz*.5); u.xz+=t*DT; }
 u*=vec3(greaterThan(f.xyz,vec3(0)));
 if(all(lessThan(c,N)))imageStore(O,c,s); imageStore(OU,c,vec4(u,0));}
