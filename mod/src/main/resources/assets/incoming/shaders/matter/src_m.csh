#include common
#include cells
#include vel
#include source
#include waves
layout(rgba16f, binding = 0) uniform writeonly image3D O;
layout(rgba16f, binding = 1) uniform writeonly image3D O2;
layout(binding = 2) uniform sampler3D S;
layout(binding = 3) uniform sampler3D S2;
layout(std430, binding = 3) readonly buffer Sums { uint sum[]; };
uniform vec4 KIND[12];     // by ground: red, blue of its dust; share that is mist, share of the flash's heat it gives back
float lifted(float s) { float x = clamp(s, 0., 1.), y = 1. - x; return (.25 - exp(-2. * x) * (y * y / 2. - y / 2. + .25)) / .216166; } // DustModel.lifted
// 1 with open air over the cell as far as the dust layers reach, 0 in a room: the map of surfaces is too coarse for its walls.
float under() {
    for (int i = 1; i <= 16; i++) {
        ivec3 q = c + ivec3(0, i, 0); int b = bi;
        if (!find(b, q)) return 1.;
        if (texelFetch(A, tex(b, q), 0).y <= 0.) return 0.;
    }
    return 1.;
}
void main() {
    float sky = -1.; cell(); gather(0.); vec4 s = texelFetch(S, tex(bi, c), 0), s2 = texelFetch(S2, tex(bi, c), 0); float w = texelFetch(A, tex(bi, c), 0).w;
    if (w > 0.) {
        vec3 h = CELL[br[bi].org.w], x = pos(bi, vec3(c) + .5), d;
        for (int k = 0; k < nNear; k++) { Src a = src[near[k]]; uint n = sum[near[k]]; if (n == 0u) continue; float f = form(a, bi, c, x, d); if (f > 0.) { f *= seen(a, bi, x) * w * a.grain / float(n); s += a.m * f; s2 += a.more * f; } }
        for (int k = 0; k < WAVES; k++) {
            vec2 q = x.xz - WAT[k].xy; float r = length(q); if (r >= WAT[k].z) continue;
            vec4 t = course(k, r); float share = lifted((WAGE[k].y - t.x) / t.y) - lifted((WAGE[k].x - t.x) / t.y), warm = t.z > 0. ? clamp((WAGE[k].y - t.x) / t.w, 0., 1.) - clamp((WAGE[k].x - t.x) / t.w, 0., 1.) : 0.;
            if (share <= 0. && warm <= 0.) continue;
            int n; vec4 g = ground(k, q, n); vec4 kind = KIND[n]; float lo = x.y - .5 * h.y, top = max(g.w, .5), in_ = min(lo + h.y, g.x + top) - max(lo, g.x);
            if (in_ <= 0.) continue;
            if (sky < 0.) sky = under(); if (sky == 0.) break;
            in_ /= top * h.y; vec2 e = share * g.yz * in_, dry = e * (1. - kind.z); s.yz += dry; s.w += warm * t.z * kind.w * in_; s2 += vec4((e.x + e.y) * kind.z, 0, (dry.x + dry.y) * kind.xy);
        }
    }
    imageStore(O, tex(bi, c), s); imageStore(O2, tex(bi, c), s2);
}
