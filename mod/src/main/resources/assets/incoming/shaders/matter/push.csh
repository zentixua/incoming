#include common
#include touch
#include vel
#include source
// The sources' push on the air and the room their gas needs, in place.
layout(rgba16f, binding = 0) uniform image3D O;
layout(std430, binding = 3) readonly buffer Sums { uint sum[]; };
void main() {
    cell(); ivec3 t = tex(bi, c); vec4 a4 = texelFetch(A, t, 0), u = vec4(0); if (a4.w <= 0.) return;
    vec3 mid = pos(bi, vec3(c) + .5), d; bool any_ = false;
    for (int k = 0; k < near; k++) {
        int i = touch[first + k]; uint n = sum[i]; if (n == 0u) continue; Src q = src[i];
        float own = form(q, bi, c, mid, d); if (own <= 0. || seen(q, bi, mid) <= 0.) continue;
        float g = q.grain / float(n); any_ = true; if (q.gas > 0.) u.w += q.gas * own * g / DT;       // gas that needs room: air flows out of the cell at this rate, 1/s
        for (int a = 0; a < 3; a++) if (a4[a] > 0.) { vec3 x = vec3(c) + .5; x[a] -= .5; float w = form(q, bi, c, pos(bi, x), d); if (w > 0.) u[a] += w * g * (q.push[a] + q.push.w * d[a]); }
    }
    if (any_) { u += imageLoad(O, t); u.xyz = clamp(u.xyz, -400., 400.); imageStore(O, t, u); }
}
