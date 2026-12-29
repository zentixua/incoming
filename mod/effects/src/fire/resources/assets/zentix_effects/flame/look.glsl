// Where the picture may find flames: for four cells each way, and for a tile of eight. A sample between eight cells sees them all; the four cells round
// are how far the gas goes on between two steps (up to 17 m/s, for 1/30 s). What is not marked was wiped before.
// X: the step before, which the picture is made of as well.
layout(r8,binding=0) uniform writeonly image3D O; layout(r8,binding=1) uniform writeonly image3D O1;
void main(){ uvec3 l=gl_LocalInvocationID; if(any(greaterThan(l,uvec3(1)))) return; uint a=tile[gl_WorkGroupID.x]; ivec3 e=ivec3(a&1023u,a>>10&1023u,a>>20), b=e*2+ivec3(l);
 for(int i=0;i<216;i++){ vec3 p=vec3(b*4-4+2*ivec3(i%6,i/6%6,i/36)+1); if(texture(S,p/vec3(N)).r>5e-4||texture(X,p/vec3(N)).r>5e-4){ imageStore(O,b,vec4(1)); imageStore(O1,e,vec4(1)); return; } } }
