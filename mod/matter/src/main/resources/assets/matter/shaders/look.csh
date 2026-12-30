#include common
#define LIVE 4
#include live
// The matter as light meets it, in one volume for all that looks at it: what of the extinction is scattered back, by colour, and the extinction, 1/m.
layout(local_size_x = 6, local_size_y = 6, local_size_z = 6) in;    // 27 groups: the brick with its apron
layout(rgba16f, binding = 0) uniform writeonly image3D O;
layout(binding = 1) uniform sampler3D A;     // openness of the low faces; w: air
layout(binding = 2) uniform sampler3D S;
layout(binding = 3) uniform sampler3D S2;
#include source
#include waves
#include thrown
#include ramp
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
// A wide cell that is mostly ground is all ground, and a hill stood out of the dust that lies on it, bare to the cell's edge: to the eye such a cell holds what the open one above has, or those beside. The hill itself
// hides what is too much. m: from here on no room is told.
const float COARSE = 8.;
// presentation: how much of the dust in a cell is seen: what a front has raised stands as a land of clubs (thrown.glsl), whatever the solved air has mixed over and between them; let go of from HOLDS.x to HOLDS.y seconds after
const vec2 HOLDS = vec2(10, 22);
float stood(vec3 x, vec3 h) {
    float all = 1.;
    for (int k = 0; k < WAVES; k++) {
        vec2 q = x.xz - WAT[k].xy; float r = length(q); if (r >= WAT[k].z) continue;
        vec4 th = thrown(k, r); float since = WAGE[k].y - course(k, r).x; if (th.y <= 0. || since < 0. || since > HOLDS.y || r < 10. * th.z) continue;
        int n; float y = over(x.y, ground(k, q, n).x), broad = wide(th, h.x); if (y > 6. * th.z) continue;      // in wide cells its clubs are lost: there it lies in the heaps it was born in
        float in_ = y > 3. * th.z + RAMP + h.y && broad <= 0. ? 0. : clamp((mix(land(q, th.z, since), far(q, th.z), broad) * th.z - y) / (h.y + RAMP) + .5, 0., 1.); all = min(all, mix(in_, 1., smoothstep(HOLDS.x, HOLDS.y, since)));
    }
    return all;
}
void main() {
    int g = int(gl_WorkGroupID.x), bi = list[OFS + g / 27]; g %= 27; ivec3 t = br[bi].base.xyz + ivec3(gl_LocalInvocationID) + 6 * ivec3(g % 3, (g / 3) % 3, g / 9), to = t + ivec3(0, 0, HIGH * int(SZ.z));
    if (live[bi].near == 0u) { imageStore(O, to, vec4(0)); return; }
    vec4 all = seen(bi, t);
    if (GREAT > 0 && CELL[br[bi].org.w].x >= COARSE && texelFetch(A, t, 0).w <= 0.) {
        ivec3 low = br[bi].base.xyz, c = t - low; const ivec3 SIDE[5] = ivec3[5](ivec3(0, 1, 0), ivec3(1, 0, 0), ivec3(-1, 0, 0), ivec3(0, 0, 1), ivec3(0, 0, -1)); vec4 sum = vec4(0); float n = 0.;
        for (int i = 0; i < 5; i++) { ivec3 q = c + SIDE[i]; if (any(lessThan(q, ivec3(0))) || any(greaterThan(q, ivec3(17))) || texelFetch(A, low + q, 0).w <= 0.) continue; sum += seen(bi, low + q); n += 1.; if (i == 0) break; }
        if (n > 0.) all = sum / n;
    }
    float dust = texelFetch(S, t, 0).y; if (GREAT > 0 && WAVES > 0 && dust > .3 * all.w && all.w > 1e-6) all *= stood(pos(bi, vec3(t - br[bi].base.xyz) - .5), CELL[br[bi].org.w]);
    imageStore(O, to, all);
}
