#include common
#include cells
#include vel
#include source
// Buoyancy, weight of dust, vorticity confinement, pull of the world wind and the sources' push.
layout(rgba16f, binding = 0) uniform writeonly image3D O;
layout(binding = 2) uniform sampler3D S;
layout(binding = 3) uniform sampler3D W;
layout(binding = 4) uniform sampler3D S2;
layout(std430, binding = 3) readonly buffer Sums { uint sum[]; };
uniform float LOAD;     // weight of thrown grains over the air's, by their extinction, m
uniform vec4 FORCE;     // confinement, weight of dust, seconds to the world wind in clean air and in matter
vec3 h = vec3(0);
vec4 wF(ivec3 q) { int b = bi; ivec3 n = q; if (find(b, n)) return texelFetch(W, tex(b, n), 0); return texelFetch(W, tex(bi, clamp(q, -1, 16)), 0); }
vec3 conf(ivec3 q) {
    vec3 g = vec3(wF(q + ivec3(1, 0, 0)).w - wF(q - ivec3(1, 0, 0)).w, wF(q + ivec3(0, 1, 0)).w - wF(q - ivec3(0, 1, 0)).w, wF(q + ivec3(0, 0, 1)).w - wF(q - ivec3(0, 0, 1)).w);
    return FORCE.x * h.x * cross(g / (length(g) + 1e-4), wF(q).xyz);
}
void main() {
    cell(); gather(.5); h = CELL[br[bi].org.w]; vec4 u = texelFetch(U, tex(bi, c), 0), a4 = aF(bi, c); vec3 f = conf(c);
    vec4 s = texelFetch(S, tex(bi, c), 0), s2 = texelFetch(S2, tex(bi, c), 0); u.w = 0.;
    float way[MOST]; if (a4.w > 0.) for (int k = 0; k < nNear; k++) { vec3 d, x = pos(bi, vec3(c) + .5); way[k] = form(src[near[k]], bi, c, x, d) > 0. ? seen(src[near[k]], bi, x) : 0.; }
    for (int a = 0; a < 3; a++) {
        if (a4[a] <= 0.) { u[a] = 0.; continue; }
        ivec3 e = ivec3(0); e[a] = 1; vec4 s1 = texelFetch(S, tex(bi, c - e), 0); vec3 x = vec3(c) + .5; x[a] -= .5; x = pos(bi, x);
        u[a] += DT * .5 * (f[a] + conf(c - e)[a]);
        if (a == 1) {
            // air full of grains falls as they do: the more they outweigh it, the closer to free fall
            float load = LOAD * .5 * (s2.y + texelFetch(S2, tex(bi, c - e), 0).y);
            u.y += DT * (.5 * (s.w + s1.w - FORCE.y * (s.y + s.z + s1.y + s1.z)) - 9.81 * load / (1. + load));
        }
        float m = clamp((s.x + s.y + s.z + s2.x + s2.y) * h.x * 40., 0., 1.);
        u[a] += (wind(x)[a] - u[a]) * min(DT / mix(FORCE.z, FORCE.w, m), 1.);
        for (int k = 0; k < nNear; k++) {
            Src q = src[near[k]]; uint n = sum[near[k]]; if (n == 0u) continue;
            vec3 d; float w = form(q, bi, c, x, d); if (w <= 0. || way[k] <= 0.) continue; w *= q.grain / float(n); u[a] += w * (q.push[a] + q.push.w * d[a]);
        }
        u[a] = clamp(u[a], -400., 400.);
    }
    // gas that needs room: air flows out of the cell at this rate, 1/s
    if (a4.w > 0.) for (int k = 0; k < nNear; k++) { Src q = src[near[k]]; uint n = sum[near[k]]; vec3 d; if (n > 0u && q.gas > 0. && way[k] > 0.) u.w += q.gas * form(q, bi, c, pos(bi, vec3(c) + .5), d) * q.grain / (float(n) * DT); }
    imageStore(O, tex(bi, c), u);
}
