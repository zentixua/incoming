#include common
#include cells
#include body
#include pent
layout(rgba16f, binding = 0) uniform image3D O;
layout(binding = 1) uniform sampler3D A;
layout(binding = 2) uniform sampler3D P;
float p_(ivec3 q) { int b = bi; ivec3 n = q; if (find(b, n)) return texelFetch(P, tex(b, n), 0).x; return texelFetch(P, tex(bi, q), 0).x; }
void main() {
    cell(); vec4 u = imageLoad(O, tex(bi, c)), a = texelFetch(A, tex(bi, c), 0); float p = p_(c);
    vec3 g = (vec3(p) - vec3(p_(c - ivec3(1, 0, 0)), p_(c - ivec3(0, 1, 0)), p_(c - ivec3(0, 0, 1)))) / CELL[br[bi].org.w];
#ifdef SOLID
    vec4 w = whole(bi, tex(bi, c), a); g *= airy(bi, a, w); a = w;
#endif
    u.xyz -= g; if (pent(u.w)) u.w *= -max(1. - p / PRESSED, 0.);
#ifdef SOLID
    if (bodied(bi)) u.xyz = clamp(u.xyz, -LIMIT, LIMIT);
#endif
    imageStore(O, tex(bi, c), unrounded(vec4(mix(vec3(0), u.xyz, greaterThan(a.xyz, vec3(0))), u.w), tex(bi, c)));
}
