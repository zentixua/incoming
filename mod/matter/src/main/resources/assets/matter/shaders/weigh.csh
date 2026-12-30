#include common
#include touch
layout(binding = 1) uniform sampler3D A;
#include source
// Sum of each source's weights over the finest cells, so that its amounts come out whole, and which cells see it.
layout(std430, binding = 3) buffer Sums { uint sum[]; };
// So many sources are asked between two barriers: at each the whole group waits for the longest way that one of its cells looks.
const int MANY = 16;
shared uint part[MANY], mask[MANY * 16];
void main() {
    cell(); uint id = gl_LocalInvocationIndex; int L = br[bi].org.w; ivec3 o = oct(eighth);
    if (L > 0) { if (RAT[L - 1].y < 1.5) o.y = 0; if (br[bi].child[o.x + 2 * o.y + 4 * o.z] >= 0) { if (id < 16u) for (int k = 0; k < near; k++) sees[(pair + k) * 16 + int(id)] = 0u; return; } }   // the finer cells take it, and their mean comes here
    float a = texelFetch(A, tex(bi, c), 0).w; vec3 h = CELL[L], x = pos(bi, vec3(c) + .5), d;
    for (int from = 0; from < near; from += MANY) {
        int n = min(near - from, MANY); if (id < uint(MANY)) part[id] = 0u; if (id < uint(MANY * 16)) mask[id] = 0u;
        barrier();
        if (a > 0.) for (int k = 0; k < n; k++) {
            Src s = src[touch[first + from + k]]; float w = form(s, bi, c, x, d);
            if (w > 0. && seen(s, bi, x) > 0.) { atomicOr(mask[k * 16 + int(id >> 5)], 1u << (id & 31u)); atomicAdd(part[k], uint(w * a * h.x * h.y * h.z * GRAIN + .5)); }
        }
        barrier();
        if (id < uint(n * 16)) sees[(pair + from) * 16 + int(id)] = mask[id];
        if (id < uint(n) && part[id] > 0u) atomicAdd(sum[touch[first + from + int(id)]], part[id]);
    }
}
