#include common
#include page
#include node
// Shadow of the matter: along the sun through a square of width 2 w across it. First and last matter on the way and its depth; in the right half its colour, what of the light it scatters back.
layout(local_size_x = 8, local_size_y = 8) in;
layout(rgba16f, binding = 0) uniform writeonly image2D O;
layout(binding = 2) uniform sampler3D S;    // look.csh
uniform int HIGH;                           // the solution's half of it
vec4 dense(vec3 at) { return textureLod(S, halfAt(at, HIGH), 0.); }
uniform vec4 AT; uniform vec3 SUN, SU, SV; uniform float SIZE, AHEAD, DEEP; uniform int ROW;     // m from the first matter to the centre, and to the last matter; first row of the square
#define READ(n)
#include walk
void main() {
    seenAt = HIGH * int(SZ.x * SZ.y * SZ.z / 5832. + .5) * 8;
    ivec2 q = ivec2(gl_GlobalInvocationID.xy); vec2 f = ((vec2(q) + .5) / SIZE * 2. - 1.) * AT.w; vec3 o = AT.xyz + SU * f.x + SV * f.y + SUN * AHEAD, d = -SUN;
    d += vec3(equal(d, vec3(0))) * 1e-6; vec3 inv = 1. / d; float t = 0., end = DEEP, tau = 0., m = 0., a = end; vec3 hue = vec3(0); int w = -1, L = clamp(int(floor(log2(4. * AT.w / SIZE) + 1.5)), 0, TOP);
    for (int n = 0; n < 160 && t < end && tau < 12.; n++) {
        vec3 p = o + d * (t + 1e-3), lo, size; int l; bool any_ = walk(p, L, 1e-4, w, l, lo, size); int b = w;
        float te = min(ahead((lo + step(0., d) * size - o) * inv, t), end);
        if (!any_) { t = max(te, t + 1e-2) + 1e-3; continue; }
        int c = int(ceil((te - t) / CELL[l].x)); float s = (te - t) / float(max(c, 1));
        for (int i = 0; i < c; i++) { float x = t + (float(i) + .5) * s; vec4 v = dense(atlas(b, o + d * x)) * s; float e = v.w; hue += v.rgb; if (tau < .02 && tau + e >= .02) a = x; tau += e; m += e * x; }
        t = te + 1e-3;
    }
    if (tau > 0.) m /= tau;
    imageStore(O, q + ivec2(0, ROW), vec4(a, max(2. * m - a, a + 1.), tau, 0)); imageStore(O, q + ivec2(int(SIZE), ROW), vec4(hue, tau));
}
