#version 430 core
// Joins this frame's rays with what the same matter looked like before, found by its own motion.
layout(local_size_x = 8, local_size_y = 8) in;
layout(rgba16f, binding = 0) uniform writeonly image2D O;
layout(rg16f, binding = 1) uniform writeonly image2D OA;    // scene distance, frames gathered
layout(binding = 0) uniform sampler2D NOW;
layout(binding = 1) uniform sampler2D AUX;
layout(binding = 2) uniform sampler2D WAS;
layout(binding = 3) uniform sampler2D WASA;
uniform vec4 PIX;
uniform float KEEP;                                         // frames a still picture is averaged over; 1: no past
void main() {
    ivec2 q = ivec2(gl_GlobalInvocationID.xy), hi = ivec2(PIX.xy) - 1; if (any(greaterThan(q, hi))) return;
    vec4 c = texelFetch(NOW, q, 0), x = texelFetch(AUX, q, 0), m = vec4(0), m2 = vec4(0), soft = vec4(0); float n = 0., sw = 0.;
    for (int j = -1; j <= 1; j++) for (int i = -1; i <= 1; i++) {
        ivec2 p = clamp(q + ivec2(i, j), ivec2(0), hi); vec4 v = texelFetch(NOW, p, 0), a = texelFetch(AUX, p, 0);
        // the same scene behind, or both see matter well before it
        if (abs(a.y - x.y) > .08 * max(a.y, x.y) + .3 && max(a.x, x.x) > .7 * min(a.y, x.y)) continue;
        float w = exp(-.7 * float(i * i + j * j)); m += v; m2 += v * v; n += 1.; soft += w * v; sw += w;
    }
    m /= n; vec4 dev = sqrt(max(m2 / n - m * m, 0.)); soft /= sw;
    vec2 pu = x.zw + (vec2(q) + .5) / PIX.xy; float age = 0.; vec4 old = vec4(0);
    if (KEEP > 1. && all(greaterThan(pu, vec2(0))) && all(lessThan(pu, vec2(1)))) {
        vec2 f = pu * PIX.xy - .5, b = floor(f); f -= b; float s = 0.;
        for (int k = 0; k < 4; k++) {
            ivec2 o = ivec2(k & 1, k >> 1), p = clamp(ivec2(b) + o, ivec2(0), hi); vec2 a = texelFetch(WASA, p, 0).xy;
            vec2 g = mix(1. - f, f, vec2(o)); float w = g.x * g.y;
            if (abs(a.x - x.y) > .1 * max(a.x, x.y) + .5 && x.x > .7 * min(a.x, x.y)) w = 0.;
            old += w * texelFetch(WAS, p, 0); age += w * a.y; s += w;
        }
        if (s > .05) { old /= s; age *= 1. / s; if (s < .6) age *= s; } else age = 0.;
    }
    float moved = length((pu - (vec2(q) + .5) / PIX.xy) * PIX.xy), wide = mix(2.6, 1.3, clamp(moved * .5, 0., 1.));
    vec4 lo = m - dev * wide - .004, up = m + dev * wide + .004, kept = clamp(old, lo, up);
    age *= 1. - .75 * clamp(length((old - kept) / (abs(up - lo) + .02)), 0., 1.);
    age = min(age + 1., mix(KEEP, min(KEEP, 8.), clamp(moved * .5, 0., 1.)));   // a moving past is resampled each frame: a shorter one stays sharp
    vec4 now = mix(soft, c, clamp((age - 2.) / 6., 0., 1.));
    imageStore(O, q, mix(kept, now, 1. / age)); imageStore(OA, q, vec4(x.y, age, 0, 0));
}
