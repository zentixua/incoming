#version 430
layout(local_size_x=8,local_size_y=8,local_size_z=4) in;
#include common
layout(r32f,binding=0) uniform writeonly image3D O;
void main(){ivec3 c=ivec3(gl_GlobalInvocationID); if(any(greaterThanEqual(c,N)))return;
 vec3 a=u_(c).xyz*f_(c).xyz; float b=u_(c+ivec3(1,0,0)).x*f_(c+ivec3(1,0,0)).x+u_(c+ivec3(0,1,0)).y*f_(c+ivec3(0,1,0)).y+u_(c+ivec3(0,0,1)).z*f_(c+ivec3(0,0,1)).z;
 imageStore(O,c,vec4((b-a.x-a.y-a.z)*H));} // rhs of h^2 lap(phi)
