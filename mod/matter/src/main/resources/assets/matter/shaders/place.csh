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
layout(binding = 8) uniform sampler3D GLOW;                          // w: the size of cells the lumps are drawn for (light.csh)
uniform vec2 AGES, MIX; uniform vec4 GOS; uniform ivec2 HALVES;     // march.csh
// presentation: what lies thin round a stem has mixed with the air and has no edges left: by whole lumps it was torn, and the sky stood in its gaps; on film of Fizeau it is a soft even veil. How strong the lumps of phase i of
// solution k may be there, by the optical depth of what is densest beside it: 2 as they are, below 1 the pair that is renewed soon is gone and they are weaker. Only under a cloud that draws its gas out (DRAWN) and by its stem:
// the cap's edge and the wave's dust keep theirs, and in small cells (`size`, m) so does the smoke of a fire or a hit there. Asked in the march it took 96 registers to 112.
const float VEILED = .3, THICK0 = .5, THICK1 = 2.;
float most(vec3 was, int k, int i, float dense, float size) {
    float own = 0.;
    for (int n = 0; n < 4; n++) {
        vec4 a = DRAWN[32 * k + 8 * i + 2 * n], b = DRAWN[32 * k + 8 * i + 2 * n + 1]; if (b.z <= 0.) continue;
        own = max(own, smoothstep(0., .2, b.z) * (1. - smoothstep(.5, .65, length(was.xz - a.xy) / b.y)) * (1. - smoothstep(1., 3., (was.y - b.x - a.z) / a.w)));
    }
    return mix(2., mix(VEILED, 2., smoothstep(THICK0, THICK1, dense * size)), own * smoothstep(4., 12., size));
}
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
        float dense = textureLod(FLOW, at, 0.).w, size = textureLod(GLOW, at, 0.).w;
        for (int i = 0; i < 4; i++) { r[k][i].xyz -= v; r[k][i].y += drawn(here + r[k][i].xyz, k, i); if (i < 2) r[k][i].w = min(r[k][i].w, most(here, k, i, dense, size)); }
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
