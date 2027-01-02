#include common
#include touch
#include vel
#include source
#define ACCOUNT 7
#include account
// What the sources give to the matter, in place.
layout(rgba16f, binding = 0) uniform image3D O;
layout(rgba16f, binding = 1) uniform image3D O2;
layout(std430, binding = 3) readonly buffer Sums { uint sum[]; };
shared vec2 gives[512];
// Under a roof nothing that burns on and on makes the air of a cell hotter than itself: 4000 K, by g(T/T0 - 1) m/s2 (est.). What would come on top goes into the walls; in the open heat rises away, and a burst breaks its walls. A fire in a shut room stored heat of 27 000 K in ten seconds, and when the room opened all of it went at 200 m/s.
const float HOT = 126.;
void give() {
    cell(); ivec3 t = tex(bi, c); float w = texelFetch(A, t, 0).w; if (w <= 0.) return;
    vec4 s = vec4(0), s2 = vec4(0); vec3 x = pos(bi, vec3(c) + .5), d; bool any_ = false; float shut = 0.;
    for (int k = 0; k < near; k++) {
        int i = touch[first + k]; uint n = sum[i]; if (n == 0u || !reached(k)) continue; Src a = src[i]; float f = form(a, bi, c, x, d);
        f *= w * GRAIN / float(n); s += a.m * f; if (a.x0 > 1.) shut += a.m.w * f; s2 += a.more * f; any_ = true;
    }
    if (any_) { vec4 was = imageLoad(O, t); if (shut > 0.) s.w -= max(shut - max(HOT - was.w - s.w + shut, 0.), 0.); imageStore(O, t, grown(was, s, t)); imageStore(O2, t, grown(imageLoad(O2, t), s2, t)); if (!finer(bi, c)) gives[gl_LocalInvocationIndex] = s.xy * CELL[br[bi].org.w].x * CELL[br[bi].org.w].y * CELL[br[bi].org.w].z; }
}
void main() {
    gives[gl_LocalInvocationIndex] = vec2(0); give(); barrier();
    uint id = gl_LocalInvocationIndex; if (id % 16u == 0u) { vec2 g = vec2(0); for (uint i = 0u; i < 16u; i++) g += gives[id + i]; gives[id] = g; } barrier();      // one call that adds all 512 holds its group for as long
    if (id == 0u) { vec2 g = vec2(0); for (int i = 0; i < 512; i += 16) g += gives[i]; uvec3 at = uvec3(TICK * 31, gl_WorkGroupID.x, 5); tell(14, g.x, at); tell(16, g.y, at + 1u); }
}
