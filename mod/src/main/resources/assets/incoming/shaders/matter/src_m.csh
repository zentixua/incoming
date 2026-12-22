#include common
#include cells
#include vel
#include source
layout(rgba16f, binding = 0) uniform writeonly image3D O;
layout(binding = 2) uniform sampler3D S;
void main() {
    cell(); vec4 s = texelFetch(S, tex(bi, c), 0); float w = texelFetch(A, tex(bi, c), 0).w;
    if (w > 0.) {
        vec3 x = pos(bi, vec3(c) + .5), h = CELL[br[bi].org.w];
        for (int i = 0; i < nSrc.x; i++) {
            Src a = src[i]; vec3 d = x - a.p.xyz, e = d; e.y /= a.s.x; float r = length(e) / a.p.w;
            if (r < 1.6) s += DT * a.q * exp(-2.5 * r * r) * lumps(normalize(d + 1e-3), a.s.z, a.s.y);
        }
        if (WAVQ.x > 0.) {
            vec2 d = x.xz - WAVE.xy; float r = length(d) + 1e-3, y = (r - WAVE.z) / WAVE.w;
            if (abs(y) < 3.) {
                float hs = aboveGround(bi, c, h.y);
                float n = .35 + 2.6 * vn(vec3(normalize(d) * 9., r * .12)) * vn(vec3(x.xz * .35, 7.));
                s.yz += DT * WAVQ.x * exp(-y * y - hs / WAVQ.z) * n * vec2(1. - WAVQ.w, WAVQ.w);
            }
        }
    }
    imageStore(O, tex(bi, c), s);
}
