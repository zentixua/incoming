#version 430 core
// Joins this frame's rays with what the same matter looked like before, found by its own motion.
layout(local_size_x = 8, local_size_y = 8) in;
layout(rgba16f, binding = 0) uniform writeonly image2D O;
layout(rgba16f, binding = 1) uniform writeonly image2D OA;    // scene distance, frames gathered, distance the matter is seen at
layout(binding = 0) uniform sampler2D NOW;
layout(binding = 1) uniform sampler2D AUX;
layout(binding = 2) uniform sampler2D WAS;
layout(binding = 3) uniform sampler2D WASA;
layout(binding = 4) uniform sampler2D DIST;
uniform vec4 PIX;
uniform mat4 RAYS;
#include reach
uniform vec2 MIX;                                           // the later solution's share, the frame's number: march.csh
uniform float KEEP;                                         // frames a still picture is averaged over; 1: no past
#include rays
uniform ivec4 AREA;                                         // where there may be matter: first pixel, one past the last
uniform ivec2 FROM;                                         // first pixel of the dispatch, which also empties what an earlier frame left around
// The first pixel at or after p in the rows and columns that have rays, where every fourth has one.
ivec2 first(ivec2 p) { if (HALF.x == 2) p += (p - turnOf()) & 1; return p; }
void main() {
    ivec2 q = ivec2(gl_GlobalInvocationID.xy) + FROM, all_ = ivec2(PIX.xy) - 1, low = AREA.xy, hi = AREA.zw - 1; if (any(greaterThan(q, all_))) return;
    if (any(lessThan(q, low)) || any(greaterThan(q, hi))) { imageStore(O, q, vec4(0, 0, 0, 1)); imageStore(OA, q, vec4(12000, 0, 12000, 0)); return; }
    vec4 c = texelFetch(NOW, q, 0), x = texelFetch(AUX, q, 0), m = vec4(0), m2 = vec4(0), soft = vec4(0), a0 = vec4(0), a1 = vec4(0); float n = 0., sw = 0., n1 = 0., s1 = 0.; bool own = rayed(q), one = later(q, MIX.y, MIX.x);
    if (!own) {                                             // of the rays beside, the one whose scene is nearest to this pixel's
        vec2 uv = (vec2(q) + .5) / PIX.xy; vec4 r = RAYS * vec4(uv * 2. - 1., 1., 1.); ivec2 full = textureSize(DIST, 0);
        float e = min(reach(texelFetch(DIST, clamp(ivec2(uv * vec2(full)), ivec2(0), full - 1), 0).x, normalize(r.xyz / r.w)), 12000.), best = 1e9;
        ivec2 g0 = first(q - 1); int by = max(HALF.x, 1), most = HALF.x == 2 ? 4 : 9, row = HALF.x == 2 ? 2 : 3;
        for (int k = 0; k < most; k++) { ivec2 p = g0 + by * ivec2(k % row, k / row); if (any(greaterThan(p, q + 1)) || !rayed(p) || any(lessThan(p, low)) || any(greaterThan(p, hi))) continue; vec4 a = texelFetch(AUX, p, 0); float g = abs(a.y - e); if (g < best) { best = g; x = a; c = texelFetch(NOW, p, 0); } }
        x.x = min(x.x, e); x.y = e;
    }
    int R = 1 + min(HALF.x, 1);                                     // few rays judge the past badly: a wider window on the chessboard
    int by = max(HALF.x, 1); ivec2 f0 = first(q - R) - q;
    for (int j = f0.y; j <= R; j += by) for (int i = f0.x; i <= R; i += by) {
        ivec2 p = clamp(q + ivec2(i, j), low, hi); if (!rayed(p)) continue; vec4 v = texelFetch(NOW, p, 0), a = texelFetch(AUX, p, 0);
        // the same scene behind, or both see matter well before it
        if (abs(a.y - x.y) > .08 * max(a.y, x.y) + .3 && max(a.x, x.x) > .7 * min(a.y, x.y)) continue;
        float w = exp(-.7 * float(i * i + j * j)); m2 += v * v; n += 1.; soft += w * v; sw += w; if (later(p, MIX.y, MIX.x)) { a1 += v; n1 += 1.; s1 += w; } else { a0 += v; }
    }
    if (n == 0.) { n = sw = 1.; a0 = a1 = soft = c; m2 = c * c; if (one) { n1 = s1 = 1.; a0 = vec4(0); } }
    // rays see one of two solutions. What lies between those is no doubt about the past: judged with it, the past would lag while both are seen, and give that up all at
    // once when the next pair begins. So each side has its own mean, the two count by their shares, and which one a ray happened to see makes no noise
    float n0 = n - n1; vec4 dev = sqrt(max(m2 - (n0 > 0. ? a0 * a0 / n0 : vec4(0)) - (n1 > 0. ? a1 * a1 / n1 : vec4(0)), 0.) / n); soft /= sw;
    if (n0 > 0. && n1 > 0.) { a0 /= n0; a1 /= n1; vec4 d = a1 - a0; m = a0 + MIX.x * d; soft += (MIX.x - s1 / sw) * d; c += (MIX.x - (one ? 1. : 0.)) * d; } else { m = (a0 + a1) / n; }
    vec2 pu = x.zw + (vec2(q) + .5) / PIX.xy; float age = 0.; vec4 old = vec4(0);
    if (KEEP > 1. && all(greaterThan(pu, vec2(0))) && all(lessThan(pu, vec2(1)))) {
        vec2 f = pu * PIX.xy - .5, b = floor(f); f -= b; float s = 0.;
        for (int k = 0; k < 4; k++) {
            ivec2 o = ivec2(k & 1, k >> 1), p = clamp(ivec2(b) + o, ivec2(0), all_); vec2 a = texelFetch(WASA, p, 0).xy;
            vec2 g = mix(1. - f, f, vec2(o)); float w = g.x * g.y;
            if (abs(a.x - x.y) > .1 * max(a.x, x.y) + .5 && x.x > .7 * min(a.x, x.y)) w = 0.;
            old += w * texelFetch(WAS, p, 0); age += w * a.y; s += w;
        }
        if (s > .05) { old /= s; age *= 1. / s; if (s < .6) age *= s; } else age = 0.;
    }
    float moved = length((pu - (vec2(q) + .5) / PIX.xy) * PIX.xy), wide = mix(2.6, 1.3, clamp(moved * .5, 0., 1.));
    vec4 lo = m - dev * wide - .004, up = m + dev * wide + .004, kept = clamp(old, lo, up);
    age *= 1. - .75 * clamp(length((old - kept) / (abs(up - lo) + .02)), 0., 1.);
    float fresh = own ? 1. : HALF.x == 2 ? .25 : .5; age = min(age + fresh, mix(KEEP, min(KEEP, 8.), clamp(moved * .5, 0., 1.)));   // a moving past is resampled each frame: a shorter one stays sharp
    vec4 now = mix(soft, c, own ? clamp((age - 2.) / 6., 0., 1.) : 0.);
    imageStore(O, q, mix(kept, now, min(fresh / age, 1.))); imageStore(OA, q, vec4(x.y, age, x.x, 0));
}
