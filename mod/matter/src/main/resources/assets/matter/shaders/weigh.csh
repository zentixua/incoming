#include common
#include touch
layout(binding = 1) uniform sampler3D A;
#include source
// Sum of each source's weights over the finest cells, so that its amounts come out whole, and which cells see it.
layout(std430, binding = 3) buffer Sums { uint sum[]; };
shared uint part, mask[16];
void main() {
    cell(); uint id = gl_LocalInvocationIndex; int L = br[bi].org.w; ivec3 o = oct(eighth);
    if (L > 0) { if (RAT[L - 1].y < 1.5) o.y = 0; if (br[bi].child[o.x + 2 * o.y + 4 * o.z] >= 0) { if (id < 16u) for (int k = 0; k < near; k++) sees[(pair + k) * 16 + int(id)] = 0u; return; } }   // the finer cells take it, and their mean comes here
    float a = texelFetch(A, tex(bi, c), 0).w; vec3 h = CELL[L], x = pos(bi, vec3(c) + .5), d;
    for (int k = 0; k < near; k++) {
        if (id == 0u) part = 0u; if (id < 16u) mask[id] = 0u;
        barrier(); int i = touch[first + k]; Src s = src[i]; float w = 0.; if (a > 0.) w = form(s, bi, c, x, d); if (w > 0. && seen(s, bi, x) > 0.) { atomicOr(mask[id >> 5], 1u << (id & 31u)); atomicAdd(part, uint(w * a * h.x * h.y * h.z * s.grain + .5)); }
        barrier(); if (id < 16u) sees[(pair + k) * 16 + int(id)] = mask[id]; if (id == 0u && part > 0u) atomicAdd(sum[i], part);
    }
}
