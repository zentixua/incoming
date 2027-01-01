#include common
#include node
// For the march: how far the gas at a node has come with each of the two patterns of the small eddies (ride.csh), and in w how far they have done their work on its smoke, 0 to 1. An eddy carries smoke about as far as it is wide and no farther however long it lives: its strength says only how soon. In gas that has
// hardly turned yet, and in calm air, nothing is astray. Four parts in z: a pattern's two solutions, then the other's.
layout(local_size_x = 10, local_size_y = 10, local_size_z = 10) in;
layout(rgba16f, binding = 0) uniform writeonly image3D O;
layout(binding = 2) uniform sampler3D D0;
layout(binding = 3) uniform sampler3D D1;
uniform int HIGH;
uniform float HAD;                          // radians they had turned before the eddies were known, where a trial goes on from a saved state; else 0
void main() {
    int bi = list[OFS + int(gl_WorkGroupID.x)]; ivec3 q = ivec3(gl_LocalInvocationID), to = nodeTexel(bi, q); float h = CELL[br[bi].org.w].x; vec4 a = texelFetch(D0, to, 0), b = texelFetch(D1, to, 0); float done = smoothstep(10., 30., h) * (1. - exp(-(b.w + HAD)));
    imageStore(O, inHalf(to, HIGH), vec4(a.xyz, done)); imageStore(O, inHalf(to, HIGH + 2), vec4(b.xyz, done));
}
