#include common
#include touch
#include vel
#include source
// What the sources give to the matter, in place.
layout(rgba16f, binding = 0) uniform image3D O;
layout(rgba16f, binding = 1) uniform image3D O2;
layout(std430, binding = 3) readonly buffer Sums { uint sum[]; };
void main() {
    cell(); ivec3 t = tex(bi, c); float w = texelFetch(A, t, 0).w; if (w <= 0.) return;
    vec4 s = vec4(0), s2 = vec4(0); vec3 x = pos(bi, vec3(c) + .5), d; bool any_ = false;
    for (int k = 0; k < near; k++) {
        int i = touch[first + k]; uint n = sum[i]; if (n == 0u || !reached(k)) continue; Src a = src[i]; float f = form(a, bi, c, x, d);
        f *= w * GRAIN / float(n); s += a.m * f; s2 += a.more * f; any_ = true;
    }
    if (any_) { imageStore(O, t, grown(imageLoad(O, t), s, t)); imageStore(O2, t, grown(imageLoad(O2, t), s2, t)); }
}
