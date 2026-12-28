#include common
#include node
// Where each place of the time shown has its lumps: the way from it to its place in the noise, for both pairs of phases (coords.csh). The gas that is here now is found in both solutions
// by its velocity there, and its place in the noise goes from what the first gave it to what the second does: nothing is put back when the next solution takes over. Two pictures of the
// noise mixed would blur. Made once a frame at the nodes, whichever solution a ray sees: a sample of the march would have to read the second place after the first, and rays stood waiting for it.
#define LIVE 4
#include live
#define SOLUTIONS 2
#include drawn
layout(local_size_x = 5, local_size_y = 5, local_size_z = 5) in;    // 8 groups a brick, with its apron
layout(rgba16f, binding = 0) uniform writeonly image3D O0;
layout(rgba16f, binding = 1) uniform writeonly image3D O1;
layout(rgba16f, binding = 2) uniform writeonly image3D O2;
layout(rgba16f, binding = 3) uniform writeonly image3D O3;
layout(binding = 5) uniform sampler3D C0;
layout(binding = 6) uniform sampler3D C1;
layout(binding = 9) uniform sampler3D FLOW;
layout(binding = 10) uniform sampler3D Q0;
layout(binding = 11) uniform sampler3D Q1;
uniform vec2 AGES, MIX; uniform vec4 GOS; uniform ivec2 HALVES;     // march.csh
void main() {
    int g = int(gl_WorkGroupID.x), bi = list[OFS + g / 8]; if (live[bi].near == 0u) return;
    ivec3 q = ivec3(gl_LocalInvocationID) + 5 * oct(g % 8), to = nodeTexel(bi, q); vec3 c = vec3(q) * 2. - 1., here = pos(bi, c); vec4 r[2][4];
    for (int k = 0; k < 2; k++) {
        // at a solution's own time to the last bit what it has, whichever pair it is shown in
        bool its = abs(AGES[k]) < 1e-5; vec3 v = its ? vec3(0) : texelFetch(FLOW, inHalf(to, HALVES[k]), 0).xyz * AGES[k], own = c - v / CELL[br[bi].org.w], p = own; int b = bi;
        // the brick's own nodes as far as they go: a coarser brick beside it has the same a little otherwise
        if ((any(lessThan(p, vec3(-1))) || any(greaterThan(p, vec3(17)))) && !locate(b, p)) { b = bi; p = clamp(own, -1., 17.); }
        vec3 at = halfAt(nodeAt(b, p), HALVES[k]);
        if (its) { ivec3 t = inHalf(to, HALVES[k]); r[k] = vec4[4](texelFetch(C0, t, 0), texelFetch(C1, t, 0), texelFetch(Q0, t, 0), texelFetch(Q1, t, 0)); }
        else r[k] = vec4[4](textureLod(C0, at, 0.), textureLod(C1, at, 0.), textureLod(Q0, at, 0.), textureLod(Q1, at, 0.));
        for (int i = 0; i < 4; i++) { r[k][i].xyz -= v; r[k][i].y += drawn(here + r[k][i].xyz, k, i); }
        r[k][2].w += GOS[k + 2];       // how much of the second phase shows goes on too
    }
    vec4 o[4]; for (int i = 0; i < 4; i++) {
        // a phase that began again between them is not seen on the way: the one that leaves stays until the second's time
        float share = (int(MIX.y) >> i & 1) == 0 ? MIX.x : floor(MIX.x); if (share < 1e-5) share = 0.; o[i] = r[0][i] * (1. - share) + r[1][i] * share;
    }
    // the turn that ends between them goes on from the first to its end: the second tells of the next one, which has not begun, and mixed in it hurried every lump that was left within a frame or two
    if ((int(MIX.y) & 12) != 0 && MIX.x < 1.) o[2].w = r[0][2].w;
    imageStore(O0, to, o[0]); imageStore(O1, to, o[1]); imageStore(O2, to, o[2]); imageStore(O3, to, o[3]);
}
