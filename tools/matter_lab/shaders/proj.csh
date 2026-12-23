#version 430
layout(local_size_x=8,local_size_y=8,local_size_z=4) in;
#include common
layout(binding=3) uniform sampler3D P; layout(rgba16f,binding=0) uniform writeonly image3D O;
float p_(ivec3 c){return inside(c)?texelFetch(P,c,0).r:-texelFetch(P,clamp(c,ivec3(0),N-1),0).r;}
void main(){ivec3 c=ivec3(gl_GlobalInvocationID); if(any(greaterThan(c,N)))return; vec3 u=u_(c).xyz; float p=p_(c);
 u-=vec3(p-p_(c-ivec3(1,0,0)),p-p_(c-ivec3(0,1,0)),p-p_(c-ivec3(0,0,1)))/H; u*=vec3(greaterThan(f_(c).xyz,vec3(0))); imageStore(O,c,vec4(u,0));}
