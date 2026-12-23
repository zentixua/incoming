#version 430
layout(local_size_x=8,local_size_y=8,local_size_z=4) in;
#include common
layout(rgba16f,binding=0) uniform writeonly image3D O;
layout(binding=3) uniform sampler3D PHI; // forward result for MacCormack
uniform int MODE; // 0 SL backward, 1 forward of PHI, 2 combine (binding 4 = back of PHI)
layout(binding=4) uniform sampler3D BAK;
uniform vec3 WIND; uniform float WREF;
vec3 vel(vec3 p){ // p in cells
  vec3 s=vec3(N)+1.; return vec3(textureLod(U,(p+vec3(.5,0,0))/s,0).x,textureLod(U,(p+vec3(0,.5,0))/s,0).y,textureLod(U,(p+vec3(0,0,.5))/s,0).z);}
vec3 trace(vec3 p,float k){vec3 v=vel(p);v=vel(p-.5*k*v);return p-k*v;}
void main(){ivec3 c=ivec3(gl_GlobalInvocationID); if(any(greaterThan(c,N)))return;
 vec3 r; vec3 s=vec3(N)+1.; float k=DT/H;
 for(int a=0;a<3;a++){vec3 o=vec3(.5);o[a]=0.; vec3 p=vec3(c)+o;
  if(MODE<2){vec3 q=trace(p,MODE==0?k:-k); vec3 so=vec3(0);so[a]=.5; r[a]=MODE==0?textureLod(U,(q+so)/s,0)[a]:textureLod(PHI,(q+so)/s,0)[a];}
  else {float f=texelFetch(PHI,c,0)[a]+.5*(texelFetch(U,c,0)[a]-texelFetch(BAK,c,0)[a]);
   vec3 q=trace(p,k); vec3 so=vec3(0);so[a]=.5; ivec3 b=ivec3(floor(q+so-.5)); float lo=1e9,hi=-1e9;
   for(int i=0;i<8;i++){float v=u_(b+ivec3(i&1,(i>>1)&1,i>>2))[a];lo=min(lo,v);hi=max(hi,v);} r[a]=clamp(f,lo,hi);}
 }
 imageStore(O,c,vec4(r,0));}
