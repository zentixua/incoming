#version 430
layout(local_size_x=8,local_size_y=8,local_size_z=4) in;
#include common
layout(rgba16f,binding=0) uniform writeonly image3D O;
layout(binding=3) uniform sampler3D W; // vorticity xyz, |w|
uniform float CONF; uniform vec3 WIND; uniform float WREF; uniform float KDUST;
vec3 conf(ivec3 c){ // confinement at cell centre
 c=clamp(c,ivec3(1),N-2); vec3 g=vec3(texelFetch(W,c+ivec3(1,0,0),0).w-texelFetch(W,c-ivec3(1,0,0),0).w,texelFetch(W,c+ivec3(0,1,0),0).w-texelFetch(W,c-ivec3(0,1,0),0).w,texelFetch(W,c+ivec3(0,0,1),0).w-texelFetch(W,c-ivec3(0,0,1),0).w);
 return CONF*cross(g/(length(g)+1e-4),texelFetch(W,c,0).xyz);}
float b_(ivec3 c){vec4 s=texelFetch(S,clamp(c,ivec3(0),N-1),0);return s.w-KDUST*(s.y+s.z);}
vec3 amb(float y){return WIND*pow(clamp(y,.5,1e4)/WREF,.15);}
void main(){ivec3 c=ivec3(gl_GlobalInvocationID); if(any(greaterThan(c,N)))return;
 vec3 u=u_(c).xyz; vec3 k=conf(c);
 u.x+=DT*.5*(k.x+conf(c-ivec3(1,0,0)).x);u.y+=DT*.5*(k.y+conf(c-ivec3(0,1,0)).y);u.z+=DT*.5*(k.z+conf(c-ivec3(0,0,1)).z);
 u.y+=DT*.5*(b_(c)+b_(c-ivec3(0,1,0)));
 // inflow boundary: relax to wind in the outer cells
 vec3 w=amb((float(c.y)+.5)*H); ivec3 d3=min(c,N-c); float e=clamp(1.-float(min(d3.x,min(d3.z,N.y-c.y)))/4.,0.,1.); u=mix(u,w,e*.5);
 vec4 f=f_(c); u*=vec3(greaterThan(f.xyz,vec3(0)));
 imageStore(O,c,vec4(u,0));}
