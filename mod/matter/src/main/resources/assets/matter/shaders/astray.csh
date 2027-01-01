#include common
#include node
// For the march: what to take from a place in the tile of each of the two patterns of the small eddies, for the gas has come a way since it was laid (ride.csh), and in w how far its eddies have taken the smoke here, m. With the solution, for the solver lays one anew before the picture is there. An eddy carries smoke about as far as it is wide and no farther however long it lives: its strength says only how soon. In gas that has
// hardly turned yet, and in calm air, nothing is astray. Four parts in z: a pattern's two solutions, then the other's.
layout(local_size_x = 10, local_size_y = 10, local_size_z = 10) in;
layout(rgba16f, binding = 0) uniform writeonly image3D O;
layout(binding = 2) uniform sampler3D D0;
layout(binding = 3) uniform sampler3D D1;
uniform int HIGH; uniform vec4 LAIDS[2]; uniform vec2 SHARES;      // where each is laid, one over its tile, 1/m; how far it takes smoke at most, m
uniform float HAD;                          // radians they had turned before the eddies were known, where a trial goes on from a saved state; else 0
void main() {
    int bi = list[OFS + int(gl_WorkGroupID.x)]; ivec3 q = ivec3(gl_LocalInvocationID), to = nodeTexel(bi, q); float h = CELL[br[bi].org.w].x; vec4 a = texelFetch(D0, to, 0), b = texelFetch(D1, to, 0); float done = smoothstep(10., 30., h) * (1. - exp(-(b.w + HAD)));
    imageStore(O, inHalf(to, HIGH), vec4(a.xyz * LAIDS[0].w - LAIDS[0].xyz, done * SHARES.x)); imageStore(O, inHalf(to, HIGH + 2), vec4(b.xyz * LAIDS[1].w - LAIDS[1].xyz, done * SHARES.y));
}
