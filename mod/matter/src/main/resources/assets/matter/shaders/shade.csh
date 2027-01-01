#include common
#include page
#include node
// Shadow of the matter: along the sun through a square of width 2 w across it. First and last matter on the way, its depth, and where it truly ends (the second is of an even body with
// the same middle). In the right half how much there is of it, 0 to 1, and by that: red and blue of the light it scatters back (green is their mean), where it begins; so the end too. By that, or a mean with an empty texel is far off.
layout(local_size_x = 8, local_size_y = 8) in;
layout(rgba16f, binding = 0) uniform writeonly image2D O;
layout(binding = 2) uniform sampler3D S;    // look.csh
uniform int HIGH;                           // the solution's half of it
vec4 dense(vec3 at) { return textureLod(S, halfAt(at, HIGH), 0.); }
uniform vec4 AT; uniform vec3 SUN, SU, SV; uniform float SIZE, AHEAD, DEEP; uniform int ROW, WHOLE; uniform vec3 EDGE;     // m from the first matter to the centre, and to the last matter; first row of the square; a front that throws: the burst across, how far its edge has run (0: none)
#define READ(n)
#include walk
#include land
uniform float TALL;                          // the crest of that front, m
uniform float LEVEL;                         // of the cells the matter is read by; between two, both are, each with its share (MatterPicture.level)
// The matter on the way of a texel by the cells of one level: what goes into the left half and into the right one
void through(ivec2 q, int L, out vec4 left, out vec4 right) {
    vec2 f = ((vec2(q) + .5) / SIZE * 2. - 1.) * AT.w; vec3 o = AT.xyz + SU * f.x + SV * f.y + SUN * AHEAD, d = -SUN;
    d += vec3(equal(d, vec3(0))) * 1e-6; vec3 inv = 1. / d; float t = 0., end = DEEP, tau = 0., m = 0., a = end, f0 = 0., z = 0., all = 0.; vec2 hue = vec2(0); int w = -1;
    for (int n = 0; n < 160 && t < end && (tau < 12. || WHOLE == 1); n++) {
        vec3 p = o + d * (t + 1e-3), lo, size; int l; bool any_ = walk(p, L, 1e-4, w, l, lo, size); int b = w;
        float te = min(ahead((lo + step(0., d) * size - o) * inv, t), end);
        if (!any_) { t = max(te, t + 1e-2) + 1e-3; continue; }
        int c = int(ceil((te - t) / CELL[l].x)); float s = (te - t) / float(max(c, 1));
        for (int i = 0; i < c; i++) { float x = t + (float(i) + .5) * s; vec4 v = dense(atlas(b, o + d * x)) * s;
            // the front's brown dust reaches ahead of it in wide cells; the picture leaves it out there (march.csh), and its shadow lay on clear land before the far end of the bank as a black fringe. Less the few metres after which the drawn dust begins, and half a texel, over which the shadow is spread
            if (EDGE.z > 0. && v.b < .74 * v.r && distance((o + d * x).xz, EDGE.xy) > EDGE.z - 8. - AT.w / SIZE) continue;
            // and over a summit that stands out of the bank the cells hold dust the picture has not: its shadow made that summit black
            if (EDGE.z > 0. && v.b < .74 * v.r) { vec3 q_ = o + d * x; vec2 lies_ = lands(q_.xz); float out_ = (lies_.y - lies_.x) / TALL; if (out_ > .1 && q_.y > lies_.x + mix(1.7, 1., smoothstep(.1, .5, out_)) * TALL) continue; }
            float e = v.w; hue += v.rb; all += e; if (e > .003 * s) { if (z <= 0.) f0 = x; z = x; } if (tau >= 12.) continue; if (tau < .02 && tau + e >= .02) a = x; tau += e; m += e * x; }
        t = te + 1e-3;
    }
    if (tau > 0.) m /= tau; float w_ = 1. - exp(-.42 * tau); if (z <= 0.) f0 = z = a;
    left = vec4(a, max(2. * m - a, a + 1.), tau, z * w_); right = vec4(hue / max(all, 1e-6), f0, 1) * w_;
}
void main() {
    seenAt = HIGH * int(SZ.x * SZ.y * SZ.z / 5832. + .5) * 8;
    ivec2 q = ivec2(gl_GlobalInvocationID.xy); int L = min(int(LEVEL), TOP); float next = L < TOP ? fract(LEVEL) : 0.; vec4 left, right; through(q, L, left, right);
    if (next > 0.) {      // where the way goes by one level only that one says where the matter lies
        vec4 l, r; through(q, L + 1, l, r); float by = next * l.z / max(mix(left.z, l.z, next), 1e-6); left = vec4(mix(left.xy, l.xy, left.z > 0. ? by : 1.), mix(left.zw, l.zw, next)); right = mix(right, r, next);
    }
    imageStore(O, q + ivec2(0, ROW), left); imageStore(O, q + ivec2(int(SIZE), ROW), right);
}
