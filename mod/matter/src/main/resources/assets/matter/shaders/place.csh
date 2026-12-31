#include common
#include node
#include parcel
// The two parcels nearest to each node at the time shown (parcel.glsl): a sample of the march is in one or the other. Each goes on evenly from solution to solution, so nothing is put back when the next one takes over.
// Made once a frame at the nodes, whichever solution a ray sees: a sample of the march would have to ask all the nodes round it.
#define LIVE 4
#include live
#define SOLUTIONS 2
#include drawn
layout(local_size_x = 5, local_size_y = 5, local_size_z = 5) in;    // 8 groups a brick, with its apron
layout(rgba16f, binding = 0) uniform writeonly image3D O0;      // from the node to the nearest, m; w: how broken the matter is
layout(rgba16, binding = 1) uniform writeonly image3D O1;
layout(rgba16f, binding = 2) uniform writeonly image3D O2;      // to the next; w: how much farther than it is that counts, by what comes and goes: squares of cells
layout(rgba16, binding = 3) uniform writeonly image3D O3;
layout(binding = 5) uniform sampler3D C0;
layout(binding = 6) uniform sampler3D C1;
layout(binding = 10) uniform sampler3D C2;
layout(binding = 9) uniform sampler3D FLOW;
layout(binding = 8) uniform sampler3D GLOW;                          // w: the size of cells the lumps are drawn for (light.csh)
uniform vec2 AGES, MIX; uniform ivec2 HALVES;     // march.csh
// presentation: what lies thin round a stem has mixed with the air and has no edges left: by whole lumps it was torn, and the sky stood in its gaps; on film of Fizeau it is a soft even veil. How strong the lumps of
// solution k may be there, by the optical depth of what is densest beside it: 1 as they are, below it weaker. Only under a cloud that draws its gas out (DRAWN) and by its stem:
// the cap's edge and the wave's dust keep theirs, and in small cells (`size`, m) so does the smoke of a fire or a hit there. Asked in the march it took 96 registers to 112.
const float VEILED = .3, THICK0 = .5, THICK1 = 2.;
float most(vec3 was, int k, float dense, float size) {
    float own = 0.;
    for (int n = 0; n < 4; n++) {
        vec4 a = DRAWN[8 * k + 2 * n], b = DRAWN[8 * k + 2 * n + 1]; if (b.z <= 0.) continue;
        own = max(own, smoothstep(0., .2, b.z) * (1. - smoothstep(.5, .65, length(was.xz - a.xy) / b.y)) * (1. - smoothstep(1., 3., (was.y - b.x - a.z) / a.w)));
    }
    return mix(1., mix(VEILED, 1., smoothstep(THICK0, THICK1, dense * size)), own * smoothstep(4., 12., size));
}
const int MANY = 16;                        // different parcels round a node: some 4 to 10
void main() {
    int g = int(gl_WorkGroupID.x), bi = list[OFS + g / 8]; if (live[bi].near == 0u) return;
    ivec3 q = ivec3(gl_LocalInvocationID) + 5 * oct(g % 8), to = nodeTexel(bi, q); vec3 h = CELL[br[bi].org.w], here = pos(bi, vec3(q) * 2. - 1.);
    float still[2]; for (int k = 0; k < 2; k++) { ivec3 t = inHalf(to, HALVES[k]); still[k] = min(texelFetch(C2, t, 0).w, most(here, k, texelFetch(FLOW, t, 0).w, texelFetch(GLOW, t, 0).w)); }
    float broken = mix(still[0], still[1], MIX.x);
    // no matter here or beside, as at most nodes of a brick: hardly a sample asks, and one that does has the node's own
    if (max(texelFetch(FLOW, inHalf(to, 0), 0).w, texelFetch(FLOW, inHalf(to, 1), 0).w) <= 0.) {
        ivec3 t = inHalf(to, HALVES.y); vec4 l = texelFetch(C1, t, 0); vec3 p = parcelOf(texelFetch(C0, t, 0), l, h.x).p + texelFetch(C2, t, 0).xyz * AGES.y;
        imageStore(O0, to, vec4(p, broken)); imageStore(O1, to, l); imageStore(O2, to, vec4(p, 0.)); imageStore(O3, to, l); return;
    }
    // Parcels of both solutions at the time shown, looked for round where what is here now stood at the one and will at the other. One that both have goes evenly from place to place. One that only the earlier has shrinks to nothing on
    // the way, one that only the later has grows out of nothing: so much is added to the square of its distance, cells. Told by the later alone, a squeezed parcel was gone at once with each solution (run.sh seam)
    const float GONE = 64.; vec3 ps[MANY]; vec4 ls[MANY]; float ws[MANY]; int of[MANY], n = 0;          // of: which solution knows it, 2 both
    for (int s = 0; s < 2; s++) {
        ivec3 on = ivec3(clamp(floor(-texelFetch(C2, inHalf(to, HALVES[s]), 0).xyz * AGES[s] / (2. * h) + .5), -7., 7.));
        for (int k = 0; k < 27; k++) {
            // the nodes of the bricks beside too, or at a brick's face one side would not know of the other's
            ivec3 o = ivec3(k % 3, (k / 3) % 3, k / 9) - 1 + on, m = q + o, side = ivec3(greaterThan(m, ivec3(8))) - ivec3(lessThan(m, ivec3(1))); int b = br[bi].nb[nbi(side)];
            if (b < 0) { b = bi; if (any(lessThan(m, ivec3(0))) || any(greaterThan(m, ivec3(9)))) continue; } else m -= 8 * side;
            // copies of one have one place in the noise, and most nodes round have the same few: that is asked first
            ivec3 t = inHalf(nodeTexel(b, m), HALVES[s]); vec4 l = texelFetch(C1, t, 0); int i = 0; for (; i < n; i++) if (all(lessThan(abs(l.xyz - ls[i].xyz), vec3(4e-6)))) break;
            bool met = i < n, both = met && s == 1 && of[i] == 0; if (met && !both) continue;
            vec4 w0 = texelFetch(C0, t, 0); if (w0.w < .5) continue;
            vec3 p = vec3(o) * 2. * h + parcelOf(w0, l, h.x).p + texelFetch(C2, t, 0).xyz * AGES[s];
            if (!met && n == MANY) { i = 0; for (int f = 1; f < n; f++) if (dot(ps[f], ps[f]) > dot(ps[i], ps[i])) i = f; if (dot(p, p) >= dot(ps[i], ps[i])) continue; }
            ps[i] = p; ls[i] = l; of[i] = both ? 2 : s; ws[i] = both ? 0. : s == 0 ? max(MIX.x, 1e-6) : 1. - MIX.x; if (!met && n < MANY) n += 1;
        }
    }
    float n0 = 1e9, n1 = 1e9, g0 = 0., g1 = 0.; vec3 p0 = vec3(0), p1 = vec3(0); vec4 l0 = vec4(0), l1 = vec4(0);
    for (int i = 0; i < n; i++) {
        float far = dot(ps[i], ps[i]) + ws[i] * GONE * h.x * h.x;
        if (far < n0) { n1 = n0; p1 = p0; l1 = l0; g1 = g0; n0 = far; p0 = ps[i]; l0 = ls[i]; g0 = ws[i]; } else if (far < n1) { n1 = far; p1 = ps[i]; l1 = ls[i]; g1 = ws[i]; }
    }
    if (n1 > 1e8) { p1 = p0; l1 = l0; g1 = g0; }
    imageStore(O0, to, vec4(p0, broken)); imageStore(O1, to, l0); imageStore(O2, to, vec4(p1, (g1 - g0) * GONE)); imageStore(O3, to, l1);
}
