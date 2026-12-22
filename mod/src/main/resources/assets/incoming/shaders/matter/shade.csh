#include common
#include page
// Shadow of the matter: along the sun through a square of width 2 w across it. First and last matter on the way and its depth.
layout(local_size_x = 8, local_size_y = 8) in;
layout(rgba16f, binding = 0) uniform writeonly image2D O;
layout(binding = 2) uniform sampler3D S;
layout(binding = 3) uniform sampler3D S2;
float dense(vec3 at) { vec4 v = textureLod(S, at, 0.), w = textureLod(S2, at, 0.); return v.x + v.y + v.z + w.x + w.y; }
layout(std430, binding = 5) readonly buffer Seen { uint seen[]; };
uniform vec4 AT; uniform vec3 SUN, SU, SV; uniform float SIZE;
void main() {
    ivec2 q = ivec2(gl_GlobalInvocationID.xy); vec2 f = ((vec2(q) + .5) / SIZE * 2. - 1.) * AT.w; vec3 o = AT.xyz + SU * f.x + SV * f.y + SUN * AT.w, d = -SUN;
    d += vec3(equal(d, vec3(0))) * 1e-6; vec3 inv = 1. / d; float t = 0., end = 2. * AT.w, tau = 0., m = 0., a = end; int L = clamp(int(floor(log2(4. * AT.w / SIZE) + 1.5)), 0, 7);
    for (int n = 0; n < 160 && t < end && tau < 12.; n++) {
        vec3 p = o + d * (t + 1e-3); int l = L, b = -1; for (; l < 8; l++) { b = brickAt(l, p); if (b >= 0) break; } l = min(l, 7);
        vec3 bs = CELL[l] * 16.; if (b >= 0) bs *= .5; vec3 lo = floor(p / bs), ex = ((lo + step(0., d)) * bs - o) * inv; float te = min(min(ex.x, min(ex.y, ex.z)), end);
        if (b >= 0) { ivec3 k = ivec3(lo) - br[b].org.xyz * 2; if (uintBitsToFloat(seen[b * 8 + k.x + 2 * k.y + 4 * k.z]) * CELL[l].x < 1e-4) b = -1; }
        if (b < 0) { t = max(te, t + 1e-2) + 1e-3; continue; }
        int c = int(ceil((te - t) / CELL[l].x)); float s = (te - t) / float(max(c, 1));
        for (int i = 0; i < c; i++) { float x = t + (float(i) + .5) * s; float e = dense(atlas(b, o + d * x)) * s; if (tau < .02 && tau + e >= .02) a = x; tau += e; m += e * x; }
        t = te + 1e-3;
    }
    if (tau > 0.) m /= tau;
    imageStore(O, q, vec4(a, max(2. * m - a, a + 1.), tau, 0));
}
