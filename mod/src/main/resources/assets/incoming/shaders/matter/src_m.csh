#include common
#include cells
#include vel
#include source
layout(rgba16f, binding = 0) uniform writeonly image3D O;
layout(rgba16f, binding = 1) uniform writeonly image3D O2;
layout(binding = 2) uniform sampler3D S;
layout(binding = 3) uniform sampler3D S2;
layout(std430, binding = 3) readonly buffer Sums { uint sum[]; };
layout(binding = 5) uniform sampler2DArray GROUND;  // by wave: surface height, fine and coarse dust of a square metre, top of its layer + 1000 by the ground's kind
layout(binding = 6) uniform sampler2DArray COURSE;  // by distance: arrival, seconds it lasts
uniform vec4 KIND[12];     // by ground: red, blue of its dust; share that is mist
uniform vec4 WAT[16], WAGE[16]; uniform int WAVES;  // centre xz, reach, layer | age at the step's ends
float lifted(float s) { float x = clamp(s, 0., 1.), y = 1. - x; return (.25 - exp(-2. * x) * (y * y / 2. - y / 2. + .25)) / .216166; } // DustModel.lifted
void main() {
    cell(); gather(0.); vec4 s = texelFetch(S, tex(bi, c), 0), s2 = texelFetch(S2, tex(bi, c), 0); float w = texelFetch(A, tex(bi, c), 0).w;
    if (w > 0.) {
        vec3 h = CELL[br[bi].org.w], x = pos(bi, vec3(c) + .5), d;
        for (int k = 0; k < nNear; k++) { Src a = src[near[k]]; uint n = sum[near[k]]; if (n == 0u) continue; float f = form(a, bi, c, x, d); if (f > 0.) { f *= seen(a, bi, x) * w * a.grain / float(n); s += a.m * f; s2 += a.more * f; } }
        for (int k = 0; k < WAVES; k++) {
            vec2 q = x.xz - WAT[k].xy; float r = length(q); if (r >= WAT[k].z) continue;
            vec4 t = texelFetch(COURSE, ivec3(int(r / WAT[k].z * 64.), 0, int(WAT[k].w)), 0);
            float share = lifted((WAGE[k].y - t.x) / t.y) - lifted((WAGE[k].x - t.x) / t.y); if (share <= 0.) continue;
            vec4 g = texelFetch(GROUND, ivec3(ivec2((q / WAT[k].z * .5 + .5) * 128.), int(WAT[k].w)), 0);
            vec4 kind = KIND[int(g.w * .001)]; float lo = x.y - .5 * h.y, top = max(mod(g.w, 1000.), .5), in_ = min(lo + h.y, g.x + top) - max(lo, g.x);
            if (in_ > 0.) { vec2 e = share * g.yz * in_ / (top * h.y), dry = e * (1. - kind.z); s.yz += dry; s2 += vec4((e.x + e.y) * kind.z, 0, (dry.x + dry.y) * kind.xy); }
        }
    }
    imageStore(O, tex(bi, c), s); imageStore(O2, tex(bi, c), s2);
}
