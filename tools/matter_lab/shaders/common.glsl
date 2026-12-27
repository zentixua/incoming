uniform ivec3 N; uniform float H; uniform float DT;
layout(binding=0) uniform sampler3D U;   // face velocities m/s: x at -x face, y at -y face, z at -z face
layout(binding=1) uniform sampler3D F;   // openness of the same faces, w cell open
layout(binding=2) uniform sampler3D S;   // soot, dust, coarse (1/m), buoyancy m/s2
bool inside(ivec3 c){return all(greaterThanEqual(c,ivec3(0)))&&all(lessThan(c,N));}
vec4 f_(ivec3 c){return texelFetch(F,clamp(c,ivec3(0),N),0);}
vec4 u_(ivec3 c){return texelFetch(U,clamp(c,ivec3(0),N),0);}
