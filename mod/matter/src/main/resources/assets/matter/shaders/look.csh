#include common
#define LIVE 4
#include live
#include grown
// The matter as light meets it, in one volume for all that looks at it: what of the extinction is scattered back, by colour, and the extinction, 1/m.
layout(local_size_x = 6, local_size_y = 6, local_size_z = 6) in;    // 27 groups: the brick with its apron
layout(rgba16f, binding = 0) uniform writeonly image3D O;
layout(binding = 1) uniform sampler3D A;     // openness of the low faces; w: air
layout(binding = 2) uniform sampler3D S;
layout(binding = 3) uniform sampler3D S2;
uniform int HIGH;                           // the half of the volume this solution takes (node.glsl)
uniform int GREAT;                          // 1: the cells of the coarsest levels are hundreds of metres wide
// The apron over finer bricks holds the mean of their matter: beside it a wide cell of clear air was drawn half full, a dark scrap apart from the cloud. So it holds no more there than in proportion to the cell on this side.
float apart(int b, ivec3 t, float all) {
    ivec3 c = t - br[b].base.xyz - 1, o = ivec3(floor(vec3(c) / 16.)), q = (c - 16 * o) >> 3; int L = br[b].org.w, n; if (all <= 0. || L == 0 || o == ivec3(0)) return 1.;
    n = br[b].nb[nbi(o)]; if (RAT[L - 1].y < 1.5) q.y = 0; if (n < 0 || br[n].child[q.x + 2 * q.y + 4 * q.z] < 0) return 1.;
    t = br[b].base.xyz + 1 + clamp(c, 0, 15); return min(1., 4. * (dot(texelFetch(S, t, 0).xyz, vec3(1)) + dot(texelFetch(S2, t, 0).xy, vec2(1))) / all);
}
// dust by its own colour, green the mean of red and blue; drops white
vec4 seen(int b, ivec3 t) {
    vec4 a = texelFetch(S, t, 0), a2 = texelFetch(S2, t, 0); float dust = a.y + a.z + a2.y; vec2 rb = clamp(a2.zw / max(dust, 1e-9), 0., .97);
    float whole = a.x + a2.x + dust; vec4 all = vec4(vec3(rb.x, .5 * (rb.x + rb.y), rb.y) * dust + vec3(.17, .16, .155) * a.x + vec3(.93) * a2.x, whole); return GREAT > 0 ? all * apart(b, t, whole) : all;
}
// The skin of a grown cloud goes up in steps of a cell, 64 m at 15 kt, and by the light of its own lobes (light.csh, `eased`) the side of one stood as a panel laid on the cap, with straight upright edges (14 to 20 s). So SPREADS of what such
// a cell shows is its parent's, evenly between those: by .35 the cap swelled and its edge was rags. Here and not in the march, which it took from 128 registers to 144; the matter itself is not touched.
const float SPREADS = .07;
vec4 wider(int b, vec3 c) {
    vec3 at = (vec3(br[br[b].par].base.xyz) + 1. + upf(b, c)) / SZ; vec4 a = textureLod(S, at, 0.), a2 = textureLod(S2, at, 0.); float dust = a.y + a.z + a2.y; vec2 rb = clamp(a2.zw / max(dust, 1e-9), 0., .97);
    return vec4(vec3(rb.x, .5 * (rb.x + rb.y), rb.y) * dust + vec3(.17, .16, .155) * a.x + vec3(.93) * a2.x, a.x + a2.x + dust);
}
// The densest matter of a cell and of the six beside it, in the bricks beside this one too, or two of them would not show the same at their face. Not of those that finer bricks hold: a wide empty cell beside the cap's own took their mean for smoke
// of its size, and stood off the cap as a puff (24 s).
float beside(int b, ivec3 c) {
    float most = 0.; for (int i = 0; i < 7; i++) { int n = b; ivec3 q = c; if (i < 6) q[i % 3] += i < 3 ? 1 : -1; if (find(n, q) ? finer(n, q) : any(lessThan(q, ivec3(-1))) || any(greaterThan(q, ivec3(16)))) continue; q = tex(n, q); most = max(most, dot(texelFetch(S, q, 0).xyz, vec3(1)) + dot(texelFetch(S2, q, 0).xy, vec2(1))); } return most;
}
// A wide cell that is mostly ground is all ground, and a hill stood out of the dust that lies on it, bare to the cell's edge: to the eye such a cell holds what the open one above has, or those beside. The hill itself
// hides what is too much. m: from here on no room is told.
const float COARSE = 8.;
void main() {
    int g = int(gl_WorkGroupID.x), bi = list[OFS + g / 27]; g %= 27; ivec3 t = br[bi].base.xyz + ivec3(gl_LocalInvocationID) + 6 * ivec3(g % 3, (g / 3) % 3, g / 9), to = t + ivec3(0, 0, HIGH * int(SZ.z));
    if (live[bi].near == 0u) { imageStore(O, to, vec4(0)); return; }
    vec4 all = seen(bi, t);
    if (GREAT > 0 && CELL[br[bi].org.w].x >= COARSE && texelFetch(A, t, 0).w <= 0.) {
        ivec3 low = br[bi].base.xyz, c = t - low; const ivec3 SIDE[5] = ivec3[5](ivec3(0, 1, 0), ivec3(1, 0, 0), ivec3(-1, 0, 0), ivec3(0, 0, 1), ivec3(0, 0, -1)); vec4 sum = vec4(0); float n = 0.;
        for (int i = 0; i < 5; i++) { ivec3 q = c + SIDE[i]; if (any(lessThan(q, ivec3(0))) || any(greaterThan(q, ivec3(17))) || texelFetch(A, low + q, 0).w <= 0.) continue; sum += seen(bi, low + q); n += 1.; if (i == 0) break; }
        if (n > 0.) all = sum / n;
    }
    if (GREAT > 0 && br[bi].par >= 0 && EASE[0].x + EASE[1].x > 0.) {
        ivec3 c = t - br[bi].base.xyz - 1; float cell = CELL[br[bi].org.w].x, spreads = SPREADS * grown(pos(bi, vec3(c) + .5), cell);
        // where the cloud's own smoke, some depths thick, is no farther than a cell: else thick smoke's parent hung as a veil in clear air. And over finer bricks no more than `apart` lets
        if (spreads > 0.) { vec4 w = wider(bi, vec3(c) + .5); spreads *= smoothstep(1., 4., beside(bi, c) * cell) * apart(bi, t, w.w); all = mix(all, w, spreads); }
    }
    imageStore(O, to, all);
}
