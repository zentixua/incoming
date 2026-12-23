#version 430
layout(local_size_x=8,local_size_y=8,local_size_z=4) in;
#include common
layout(rgba16f,binding=0) uniform writeonly image3D O;
vec3 cc(ivec3 c){return .5*vec3(u_(c).x+u_(c+ivec3(1,0,0)).x,u_(c).y+u_(c+ivec3(0,1,0)).y,u_(c).z+u_(c+ivec3(0,0,1)).z);}
void main(){ivec3 c=ivec3(gl_GlobalInvocationID); if(any(greaterThanEqual(c,N)))return;
 vec3 dx=cc(c+ivec3(1,0,0))-cc(c-ivec3(1,0,0)),dy=cc(c+ivec3(0,1,0))-cc(c-ivec3(0,1,0)),dz=cc(c+ivec3(0,0,1))-cc(c-ivec3(0,0,1));
 vec3 w=vec3(dy.z-dz.y,dz.x-dx.z,dx.y-dy.x)*.5; if(f_(c).w<.5)w=vec3(0); imageStore(O,c,vec4(w,length(w)));}
