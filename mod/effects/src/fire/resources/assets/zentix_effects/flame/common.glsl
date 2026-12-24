#version 430
layout(local_size_x=8,local_size_y=8,local_size_z=8) in;
uniform ivec3 N; uniform float dt, t, h; uniform vec3 org;
layout(binding=0) uniform sampler3D V;   // velocity m/s, pressure memory
layout(binding=1) uniform sampler3D S;   // reaction 1..0, heat
layout(binding=2) uniform sampler3D B;   // solid 1/0, burning 0..1 of the solid
layout(binding=3) uniform sampler3D X;   // spare: curl and its length, or pressure
layout(binding=4) uniform sampler3D NO;  // noise
layout(binding=5) uniform sampler3D R;   // divergence, what is round the cell: a bit for each side that is solid, SELF, EDGE
const int SELF=64, EDGE=128;
float solid(ivec3 c){ if(c.y<0) return 1.; if(any(lessThan(c,ivec3(0)))||any(greaterThanEqual(c,N))) return 0.; return texelFetch(B,c,0).r; }
vec4 at(sampler3D s, ivec3 c){ return texelFetch(s,clamp(c,ivec3(0),N-1),0); }
const ivec3 D[6]=ivec3[6](ivec3(1,0,0),ivec3(-1,0,0),ivec3(0,1,0),ivec3(0,-1,0),ivec3(0,0,1),ivec3(0,0,-1));
// only tiles of eight cells that fire reaches are solved: x, y, z in ten bits each
layout(std430,binding=0) readonly buffer Tiles { uint tile[]; };
ivec3 cell(){ uint a=tile[gl_WorkGroupID.x]; return ivec3(a&1023u,a>>10&1023u,a>>20)*8+ivec3(gl_LocalInvocationID); }
