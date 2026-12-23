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
uniform vec4 PIX;                                           // size, angle of a pixel, 1 while the matter goes on, falling to 0 once it stands
uniform mat4 RAYS;
#include reach
uniform vec2 MIX;                                           // the later solution's share, the frame's number: march.csh
uniform float KEEP;                                         // frames a still picture is averaged over; 1: no past
#include rays
uniform ivec4 AREA;                                         // where there may be matter: first pixel, one past the last
uniform ivec2 FROM;                                         // first pixel of the dispatch, which also empties what an earlier frame left around
// The first pixel at or after p in the rows and columns that have rays, where every fourth has one.
ivec2 first(ivec2 p) { if (HALF.x == 2) p += (p - turnOf()) & 1; return p; }
// The rays around the group's pixels, read once for all of them: matter, and its distance and the scene's.
const int FAR = 6, HELD = 8 + 2 * FAR;
shared vec4 rays_[HELD * HELD]; shared vec2 away_[HELD * HELD]; shared float side_[HELD * HELD];       // side_: 1, the later solution's
shared uint seen_, close_;                                      // whether any of the rays a pixel of the group judges by met matter; the nearest of it or of the scene, m
// The same scene behind, or both see matter well before it.
bool alike(vec2 a, vec2 x) { return abs(a.y - x.y) <= .08 * max(a.y, x.y) + .3 || max(a.x, x.x) <= .7 * min(a.y, x.y); }
// Distance of the scene at pixel q itself, m.
float sceneAt(ivec2 q) {
    vec2 uv = (vec2(q) + .5) / PIX.xy; vec4 r = RAYS * vec4(uv * 2. - 1., 1., 1.); ivec2 full = textureSize(DIST, 0);
    return min(reach(texelFetch(DIST, clamp(ivec2(uv * vec2(full)), ivec2(0), full - 1), 0).x, normalize(r.xyz / r.w)), 12000.);
}
void main() {
    ivec2 q = ivec2(gl_GlobalInvocationID.xy) + FROM, all_ = ivec2(PIX.xy) - 1, low = AREA.xy, hi = AREA.zw - 1, held = ivec2(gl_WorkGroupID.xy) * 8 + FROM - FAR;
    int need = FAR - 1 - min(HALF.x, 1); uint near0 = 1000000u, met = 0u;
    if (gl_LocalInvocationIndex == 0u) { seen_ = 0u; close_ = near0; }
    barrier();
    for (int k = int(gl_LocalInvocationIndex); k < HELD * HELD; k += 64) {
        ivec2 o = ivec2(k % HELD, k / HELD), p = held + o; if (any(lessThan(min(o, HELD - 1 - o), ivec2(need))) || any(lessThan(p, low)) || any(greaterThan(p, hi)) || !rayed(p)) continue;
        vec4 v = texelFetch(NOW, p, 0); vec2 a = texelFetch(AUX, p, 0).xy; rays_[k] = v; away_[k] = a; side_[k] = later(p, MIX.y, MIX.x) ? 1. : 0.;
        if (v != vec4(0, 0, 0, 1)) met = 1u; near0 = min(near0, uint(min(a.x, 9000.) * 100.));
    }
    bool in_ = all(lessThanEqual(q, all_)) && all(greaterThanEqual(q, low)) && all(lessThanEqual(q, hi)), own = rayed(q); float e = in_ && !own ? sceneAt(q) : 12000.;
    near0 = min(near0, uint(min(e, 9000.) * 100.)); if (met != 0u) atomicOr(seen_, 1u); atomicMin(close_, near0);
    barrier();
    // the wide window is for the fewest rays only, and for what is close by (broad, below: no pixel of the group may ask for it where it was not read)
    bool wide_ = HALF.x == 2 && float(close_) * .01 * PIX.z < .081;
    if (wide_) for (int k = int(gl_LocalInvocationIndex); k < HELD * HELD; k += 64) {
        ivec2 o = ivec2(k % HELD, k / HELD), p = held + o; if (all(greaterThanEqual(min(o, HELD - 1 - o), ivec2(need))) || any(lessThan(p, low)) || any(greaterThan(p, hi)) || !rayed(p)) continue;
        vec4 v = texelFetch(NOW, p, 0); if (v != vec4(0, 0, 0, 1)) atomicOr(seen_, 1u); rays_[k] = v; away_[k] = texelFetch(AUX, p, 0).xy; side_[k] = later(p, MIX.y, MIX.x) ? 1. : 0.;
    }
    barrier();
    if (any(greaterThan(q, all_))) return;
    if (any(lessThan(q, low)) || any(greaterThan(q, hi))) { imageStore(O, q, vec4(0, 0, 0, 1)); imageStore(OA, q, vec4(12000, 0, 12000, 0)); return; }
    if (seen_ == 0u) {                                       // clear air all round: the past would be cut to it anyway
        if (own) e = sceneAt(q);
        imageStore(O, q, vec4(0, 0, 0, 1)); imageStore(OA, q, vec4(e, KEEP > 1. ? min(texelFetch(WASA, q, 0).y + 1., KEEP) : 1., e, 0)); return;
    }
    vec4 c = texelFetch(NOW, q, 0), x = texelFetch(AUX, q, 0), m = vec4(0), m2 = vec4(0), soft = vec4(0), m1 = vec4(0); float n = 0., sw = 0., n1 = 0., s1 = 0.;
    if (!own) {                                             // of the rays beside, the one whose scene is nearest to this pixel's
        float best = 1e9;
        ivec2 g0 = first(q - 1); int by = max(HALF.x, 1), most = HALF.x == 2 ? 4 : 9, row = HALF.x == 2 ? 2 : 3;
        for (int k = 0; k < most; k++) { ivec2 p = g0 + by * ivec2(k % row, k / row); if (any(greaterThan(p, q + 1)) || !rayed(p) || any(lessThan(p, low)) || any(greaterThan(p, hi))) continue; vec4 a = texelFetch(AUX, p, 0); float g = abs(a.y - e); if (g < best) { best = g; x = a; c = texelFetch(NOW, p, 0); } }
        x.x = min(x.x, e); x.y = e;
    }
    vec2 pu = x.zw + (vec2(q) + .5) / PIX.xy; float moved = length(x.zw * PIX.xy);
    // Of rays two pixels apart the window holds four, six or nine by its place among them: its bounds jump from pixel to pixel, and grain whose past is cut
    // to them every frame stood as a net of dots, close by and in motion, towards the eye too. There the past is judged by a window so wide and soft that its place does not
    // matter; only where rays are grain, that is differ from the next as much as from any: where they agree there are folds to be kept
    float one = x.x, slides = smoothstep(.05, .5, moved), broad = 0.; int R = 1 + min(HALF.x, 1), by = max(HALF.x, 1); ivec2 f0 = first(q - R) - q;       // few rays judge the past badly: a wider window on the chessboard
    ivec2 at = q; vec4 near_ = x; vec2 pn = pu; float mn = moved;    // of the nearest matter beside
    if (HALF.x == 2) {                                              // one: m a pixel covers there, for a ray through a hole in it reports none
        for (int j = f0.y; j <= R; j += by) for (int i = f0.x; i <= R; i += by) { ivec2 p = clamp(q + ivec2(i, j), low, hi); if (!rayed(p)) continue; vec2 a = away_[(p.y - held.y) * HELD + p.x - held.x]; if (alike(a, x.xy) && a.x < one) { one = a.x; at = p; } }
        near_.x = one; one *= PIX.z; broad = 1. - smoothstep(.03, .08, one);
        // Rays that end in a near lobe have a past, those that slip by it to a far one often none: by its own ray each pixel showed the old picture or the
        // new, a net again. The nearest matter beside finds the past for all of them
        if (broad > 0. && at != q) { near_.zw = texelFetch(AUX, at, 0).zw; pn = near_.zw + (vec2(q) + .5) / PIX.xy; mn = length(near_.zw * PIX.xy); slides = max(slides, smoothstep(.05, .5, mn)); }
        broad *= max(slides, PIX.w); if (broad > 0.) { R = FAR; f0 = first(q - R) - q; }
    }
    const vec3 EYES = vec3(.2126, .7152, .0722);
    vec4 wm = vec4(0), wm2 = vec4(0), ws = vec4(0), wf = vec4(0); float wn = 0., wsn = 0., wfn = 0., step_ = 0., steps = 0.;       // the wide window's; how far rays are from the next, squared
    vec4 wm1 = vec4(0); float wn1 = 0., ws1 = 0., wf1 = 0., mixed = 0.;                                                       // of it the later solution's; pairs of both
    for (int j = f0.y; j <= R; j += by) for (int i = f0.x; i <= R; i += by) {
        ivec2 p = clamp(q + ivec2(i, j), low, hi); if (!rayed(p)) continue; int k = (p.y - held.y) * HELD + p.x - held.x; vec4 v = rays_[k]; vec2 a = away_[k];
        if (!alike(a, x.xy)) continue;
        float r2 = float(i * i + j * j), g = side_[k];
        if (max(abs(i), abs(j)) <= 2) { float w = exp(-.7 * r2); m += v; m2 += v * v; n += 1.; soft += w * v; sw += w; m1 += g * v; n1 += g; s1 += g * w; }
        if (broad > 0.) {
            float w = exp(-.07 * r2), u = exp(-.35 * r2); wm += w * v; wm2 += w * v * v; wn += w; wm1 += g * w * v; wn1 += g * w; ws += u * v; wsn += u; ws1 += g * u; u = exp(-.02 * r2); wf += u * v; wfn += u; wf1 += g * u;
            if (i + 2 <= R && p.x + 2 <= hi.x && alike(away_[k + 2], x.xy)) { vec3 o = rays_[k + 2].rgb - v.rgb; step_ += w * dot(o * o, EYES); steps += w; mixed += w * abs(side_[k + 2] - g); }
            if (j + 2 <= R && p.y + 2 <= hi.y && alike(away_[k + 2 * HELD], x.xy)) { vec3 o = rays_[k + 2 * HELD].rgb - v.rgb; step_ += w * dot(o * o, EYES); steps += w; mixed += w * abs(side_[k + 2 * HELD] - g); }
        }
    }
    if (n == 0.) { n = sw = 1.; m = soft = c; m2 = c * c; }
    // Rays see one of two solutions. What lies between those, d, is no doubt about the past: judged with it, the past would lag while both are seen, and give that up
    // all at once when the next pair begins. So it is taken out of what rays differ by, the two count by their shares, and which one a ray happened to see makes no noise
    vec4 d = n1 > 0. && n1 < n ? m1 / n1 - (m - m1) / (n - n1) : vec4(0); float of1 = n1 / n;
    m /= n; vec4 dev = sqrt(max(m2 / n - m * m - of1 * (1. - of1) * d * d, 0.)); m += (MIX.x - of1) * d; soft = soft / sw + (MIX.x - s1 / sw) * d; if (own) c += (MIX.x - side_[(q.y - held.y) * HELD + q.x - held.x]) * d;
    if (broad > 0. && steps > 0.) {
        d = wn1 > .02 * wn && wn1 < .98 * wn ? wm1 / wn1 - (wm - wm1) / (wn - wn1) : vec4(0); of1 = wn1 / wn; step_ = max(step_ - mixed * dot(d.rgb * d.rgb, EYES), 0.);
        wm /= wn; vec4 of = max(wm2 / wn - wm * wm - of1 * (1. - of1) * d * d, 0.); wm += (MIX.x - of1) * d; ws += (MIX.x * wsn - ws1) * d; wf += (MIX.x * wfn - wf1) * d; float dim = .2 * (1. - smoothstep(.015, .03, one));       // the closer, the wider a fold
        // what crosses the screen so fast shows no folds, and the edges of lobes pass for them: there the window stays
        broad *= max(1. - smoothstep(.1 + dim, .4 + dim, 1. - step_ / steps / max(2. * dot(of.rgb, EYES), 1e-9)), smoothstep(.01, .04, mn * PIX.z)); of = sqrt(of);
        ws = clamp(ws / wsn, wm - .7 * of, wm + .7 * of);           // a lone bright ray is no spot either
        m = mix(m, wm, broad); dev = mix(dev, of, broad);
    } else broad = 0.;
    if (broad > .5) { pu = pn; moved = mn; } else near_ = x;
    float age = 0.; vec4 old = vec4(0);
    if (KEEP > 1. && all(greaterThan(pu, vec2(0))) && all(lessThan(pu, vec2(1)))) {
        vec2 f = pu * PIX.xy - .5, b = floor(f); f -= b; float s = 0.;
        for (int k = 0; k < 4; k++) {
            ivec2 o = ivec2(k & 1, k >> 1), p = clamp(ivec2(b) + o, ivec2(0), all_); vec2 a = texelFetch(WASA, p, 0).xy;
            vec2 g = mix(1. - f, f, vec2(o)); float w = g.x * g.y;
            if (abs(a.x - x.y) > .1 * max(a.x, x.y) + .5 && near_.x > .7 * min(a.x, x.y)) w = 0.;
            old += w * texelFetch(WAS, p, 0); age += w * a.y; s += w;
        }
        if (s > .05) { old /= s; age *= 1. / s; if (s < .6) age *= s; } else age = 0.;
    }
    float fast = broad * smoothstep(.01, .04, moved * PIX.z), wide = mix(mix(2.6, 1.3, clamp(moved * .5, 0., 1.)), .3, fast);   // pasts of near and far lobes side by side are a net too: a fast picture keeps to the window
    vec4 lo = m - dev * wide - .004, up = m + dev * wide + .004, kept = clamp(old, lo, up);
    age *= 1. - .75 * clamp(length((old - kept) / (abs(up - lo) + .02)), 0., 1.);
    float fresh = mix(own ? 1. : HALF.x == 2 ? .25 : .5, .5, broad * slides); age = min(age + fresh, mix(KEEP, min(KEEP, 8.), clamp(moved * .5, 0., 1.)));   // a moving past is resampled each frame: a shorter one stays sharp
    // with no past yet (a quick look round) each lone bright ray, and each few that agree, stood as a dot: until there is one the whole window speaks
    if (broad > 0.) soft = mix(soft, mix(mix(wf / max(wfn, 1e-6), wm, clamp(age - .5, 0., 1.)), ws, clamp((age - 1.) / 4., 0., 1.) * (1. - fast)), broad);
    vec4 now = mix(soft, c, own ? clamp((age - 2.) / 6., 0., 1.) * (1. - broad * slides) : 0.);
    imageStore(O, q, mix(kept, now, min(fresh / age, 1.))); imageStore(OA, q, vec4(x.y, age, x.x, 0));
}
