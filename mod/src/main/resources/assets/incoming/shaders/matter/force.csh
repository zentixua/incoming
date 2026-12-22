#include common
#include cells
#include vel
#include source
// Buoyancy, weight of dust, vorticity confinement, pull of the world wind and the sources' push.
layout(rgba16f, binding = 0) uniform writeonly image3D O;
layout(binding = 2) uniform sampler3D S;
layout(binding = 3) uniform sampler3D W;
uniform vec4 FORCE;     // confinement, weight of dust, seconds to the world wind in clean air and in matter
vec3 h;
vec4 wF(ivec3 q) { int b = bi; ivec3 n = q; if (find(b, n)) return texelFetch(W, tex(b, n), 0); return texelFetch(W, tex(bi, clamp(q, -1, 16)), 0); }
vec3 conf(ivec3 q) {
    vec3 g = vec3(wF(q + ivec3(1, 0, 0)).w - wF(q - ivec3(1, 0, 0)).w, wF(q + ivec3(0, 1, 0)).w - wF(q - ivec3(0, 1, 0)).w, wF(q + ivec3(0, 0, 1)).w - wF(q - ivec3(0, 0, 1)).w);
    return FORCE.x * h.x * cross(g / (length(g) + 1e-4), wF(q).xyz);
}
void main() {
    cell(); h = CELL[br[bi].org.w]; vec4 u = texelFetch(U, tex(bi, c), 0), a4 = aF(bi, c); vec3 f = conf(c);
    vec4 s = texelFetch(S, tex(bi, c), 0); u.w = 0.;
    for (int a = 0; a < 3; a++) {
        if (a4[a] <= 0.) { u[a] = 0.; continue; }
        ivec3 e = ivec3(0); e[a] = 1; vec4 s1 = texelFetch(S, tex(bi, c - e), 0); vec3 x = vec3(c) + .5; x[a] -= .5; x = pos(bi, x);
        u[a] += DT * .5 * (f[a] + conf(c - e)[a]);
        if (a == 1) u.y += DT * .5 * (s.w + s1.w - FORCE.y * (s.y + s.z + s1.y + s1.z));
        float m = clamp((s.x + s.y + s.z) * h.x * 40., 0., 1.);
        u[a] += (wind(x)[a] - u[a]) * min(DT / mix(FORCE.z, FORCE.w, m), 1.);
        for (int i = 0; i < nSrc.x; i++) {
            Src q = src[i]; if (q.s.w <= 0.) continue; vec3 d = x - q.p.xyz, g = d; g.y /= q.s.x; float r = length(g) / q.p.w;
            if (r > 1.6) continue;
            vec3 dir = normalize(d + 1e-3); float t = q.v[a] + q.v.w * dir[a] * min(r, 1.) * lumps(dir, q.s.z, q.s.y);
            u[a] = mix(u[a], t, clamp(exp(-2.5 * r * r) * q.s.w * DT, 0., 1.));
        }
        if (WAVQ.y > 0. && a != 1) {
            vec2 d = x.xz - WAVE.xy; float r = length(d) + 1e-3, y = (r - WAVE.z) / WAVE.w;
            if (abs(y) < 3.) u[a] += DT * WAVQ.y * d[a >> 1] / r * exp(-y * y - aboveGround(bi, c, h.y) / WAVQ.z) * (.5 + .5 * vn(vec3(d / r * 9., r * .12)) * 2.);
        }
    }
    imageStore(O, tex(bi, c), u);
}
