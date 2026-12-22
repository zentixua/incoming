#include common
#include cells
layout(binding = 1) uniform sampler3D A;
#include source
// Sum of each source's weights over the finest cells, so that its amounts come out whole.
layout(std430, binding = 3) buffer Sums { uint sum[]; };
shared uint part[MOST];
void main() {
    int i0 = int(gl_LocalInvocationIndex); if (i0 < MOST) part[i0] = 0u;
    cell(); int L = br[bi].org.w; ivec3 o = oct(int(gl_WorkGroupID.x & 7u)); bool covered = false;
    if (L > 0) { if (RAT[L - 1].y < 1.5) o.y = 0; covered = br[bi].child[o.x + 2 * o.y + 4 * o.z] >= 0; }
    gather(0.);
    float a = texelFetch(A, tex(bi, c), 0).w; vec3 h = CELL[L], x = pos(bi, vec3(c) + .5), d;
    if (a > 0. && !covered) for (int k = 0; k < nNear; k++) { Src s = src[near[k]]; float w = form(s, bi, c, x, d); if (w > 0.) w *= seen(s, bi, x); atomicAdd(part[k], uint(w * a * h.x * h.y * h.z * s.grain + .5)); }
    barrier();
    if (i0 < nNear) atomicAdd(sum[near[i0]], part[i0]);
}
