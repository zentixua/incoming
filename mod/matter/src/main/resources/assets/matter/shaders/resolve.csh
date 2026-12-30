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
layout(binding = 5) uniform sampler2D WIDE;                 // wide.csh, by rays
layout(binding = 6) uniform sampler2D FOLDS;
uniform vec4 PIX;                                           // size, angle of a pixel, 1 while the matter goes on, falling to 0 once it stands
uniform vec2 LAST;                                          // size of the past: a picture given fewer or more rays (Screen.rays) goes on from the one before
uniform mat4 RAYS;
#include reach
uniform vec2 MIX;                                           // the later solution's share, the frame's number: march.csh
uniform float KEEP;                                         // frames a still picture is averaged over; 1: no past
#include rays
uniform ivec4 AREA;                                         // where there may be matter: first pixel, one past the last
uniform ivec2 FROM;                                         // first pixel of the dispatch, which also empties what an earlier frame left around
// The first pixel at or after p in the rows and columns that have rays, where every fourth has one.
ivec2 first(ivec2 p) { if (HALF.x == 2) p += (p - turnOf()) & 1; return p; }
#include alike
#include apart
#include tile
// Distance of the scene at pixel q itself, m.
float sceneAt(ivec2 q) {
    vec2 uv = (vec2(q) + .5) / PIX.xy; vec4 r = RAYS * vec4(uv * 2. - 1., 1., 1.); ivec2 full = textureSize(DIST, 0);
    return min(reach(texelFetch(DIST, clamp(ivec2(uv * vec2(full)), ivec2(0), full - 1), 0).x, normalize(r.xyz / r.w)), REACH);
}
// Over far ground a ray ends a tenth of its way further than the one a pixel under it, so by the distance alone no two rays there and no past belonged together, and the foot of far dust
// blinked with each lone ray. Ends of one height within what a pixel and a half spans are one ground. a, b: the scene's distances; da, db: how far those rays rise a metre
bool ground(float a, float da, float b, float db) { return max(a, b) < .99 * REACH && abs(a * da - b * db) <= 1.5 * PIX.z * min(a, b); }
// What a ray so many pixels off counts, along each side: the quadratic B-spline, as wide as three rays of the sparse picture. Those a pixel sees sum up to the same wherever it lies among them, and their mean goes evenly from pixel to pixel
float bell(int i) { float a = abs(float(i)) * .5; return a < .5 ? .75 - a * a : .5 * (1.5 - a) * (1.5 - a); }
void main() {
    ivec2 q = ivec2(gl_GlobalInvocationID.xy) + FROM, all_ = ivec2(PIX.xy) - 1, low = AREA.xy, hi = AREA.zw - 1; if (any(greaterThan(q, all_))) return;
    uint near = tileOf(q); if ((near & (NEAR | NEAR_OLD)) == 0u) return;      // nothing here, nor in the frame whose picture this one replaces
    if ((near & NEAR) == 0u || any(lessThan(q, low)) || any(greaterThan(q, hi))) { imageStore(O, q, vec4(0, 0, 0, 1)); imageStore(OA, q, vec4(REACH, 0, REACH, 0)); return; }
    // how much the ray of this pixel rises a metre, and those a pixel right and up of it more
    vec4 r0 = RAYS * vec4((vec2(q) + .5) / PIX.xy * 2. - 1., 1., 1.); vec3 v0 = r0.xyz / r0.w, vx = RAYS[0].xyz * 2. / PIX.x / r0.w, vy = RAYS[1].xyz * 2. / PIX.y / r0.w; float len = length(v0);
    vec3 rise = vec3((vx.y - v0.y * dot(v0, vx) / (len * len)) / len, (vy.y - v0.y * dot(v0, vy) / (len * len)) / len, v0.y / len);
    vec4 c = texelFetch(NOW, q, 0), x = texelFetch(AUX, q, 0), m = vec4(0), m2 = vec4(0), soft = vec4(0), m1 = vec4(0); float n = 0., sw = 0., n1 = 0., s1 = 0.; bool own = rayed(q);
    int R = 1 + min(HALF.x, 1), by = max(HALF.x, 1); ivec2 f0 = first(q - R) - q;       // few rays judge the past badly: a wider window on the chessboard
    if (!own) {                                             // of the rays beside, the one whose scene is nearest to this pixel's
        float best = 1e9, e = sceneAt(q);
        ivec2 g0 = first(q - 1); int most = HALF.x == 2 ? 4 : 9, row = HALF.x == 2 ? 2 : 3;
        for (int k = 0; k < most; k++) { ivec2 p = g0 + by * ivec2(k % row, k / row); if (any(greaterThan(p, q + 1)) || !rayed(p) || any(lessThan(p, low)) || any(greaterThan(p, hi))) continue; vec4 a = texelFetch(AUX, p, 0); float g = abs(a.y - e); if (g < best) { best = g; x = a; c = texelFetch(NOW, p, 0); } }
        x.x = min(x.x, e); x.y = e;
    }
    // The nearest matter the window sees, and what wide.csh knows about the four rays around
    float one = x.x, wides = 0., by_ = 0.; ivec2 at = q; bool clear = true; vec4 share_ = vec4(0); ivec2 ray0 = (q - turnOf()) >> 1;
    for (int j = f0.y; j <= R; j += by) for (int i = f0.x; i <= R; i += by) {
        ivec2 p = clamp(q + ivec2(i, j), low, hi); if (!rayed(p)) continue; if (texelFetch(NOW, p, 0) != vec4(0, 0, 0, 1)) clear = false;
        if (HALF.x == 2) { vec2 a = texelFetch(AUX, p, 0).xy; if (a.x < one && alike(a, texelFetch(NOW, p, 0).a, x.xy, c.a)) { one = a.x; at = p; } }
    }
    if (HALF.x == 2) {
        vec2 f = vec2((q - turnOf()) & 1) * .5;
        for (int k = 0; k < 4; k++) {
            ivec2 o = ivec2(k & 1, k >> 1), p = (ray0 + o) * 2 + turnOf(); vec2 g = mix(1. - f, f, vec2(o)); float w = g.x * g.y; if (w == 0. || any(lessThan(p, low)) || any(greaterThan(p, hi))) continue;
            vec2 known = texelFetch(FOLDS, ray0 + o, 0).xy; if (known.x >= 0. && alike(texelFetch(AUX, p, 0).xy, texelFetch(NOW, p, 0).a, x.xy, c.a)) { share_[k] = w; wides += w; by_ += w * known.y; }
        }
    }
    if (clear && wides == 0.) {                             // clear air all round: the past would be cut to it anyway, and counts for less where matter just was
        ivec2 was_ = ivec2((vec2(q) + .5) * (LAST / PIX.xy)); float age = 1.; if (KEEP > 1.) age = min(texelFetch(WASA, was_, 0).y * (texelFetch(WAS, was_, 0).w < .99 ? .25 : 1.) + 1., KEEP);
        imageStore(O, q, vec4(0, 0, 0, 1)); imageStore(OA, q, vec4(x.y, age, x.y, 0)); return;
    }
    vec2 pu = x.zw + (vec2(q) + .5) / PIX.xy; float moved = length(x.zw * PIX.xy);
    // Of rays two pixels apart the window holds four, six or nine by its place among them: its bounds jump from pixel to pixel, and grain whose past is cut
    // to them every frame stood as a net of dots, close by and in motion, towards the eye too. There the past is judged by a window so wide and soft that its place does not
    // matter; only where rays are grain, that is differ from the next as much as from any: where they agree there are folds to be kept
    float slides = smoothstep(.05, .5, moved), broad = 0., haze = 0.; vec4 near_ = x; vec2 pn = pu; float mn = moved;    // of the nearest matter beside
    if (HALF.x == 2) {                                              // one: m a pixel covers there, for a ray through a hole in it reports none
        // A ray tells the mean distance of what it crosses: one through near haze that also touched the thin rim of a far wall told of the wall, and the haze came late along its edge
        near_.x = one; if (wides > 0.) one = min(one, by_ / wides); one *= PIX.z; broad = 1. - smoothstep(.03, .08, one);
        // Rays that end in a near lobe have a past, those that slip by it to a far one often none: by its own ray each pixel showed the old picture or the
        // new, a net again. The nearest matter beside finds the past for all of them
        if (broad > 0. && at != q) { near_.zw = texelFetch(AUX, at, 0).zw; pn = near_.zw + (vec2(q) + .5) / PIX.xy; mn = length(near_.zw * PIX.xy); slides = max(slides, smoothstep(.05, .5, mn)); }
        broad *= max(slides, PIX.w); haze = broad; if (wides == 0.) broad = 0.; if (broad > 0.) { R = 3; f0 = first(q - R) - q; }
    }
    vec4 ws = vec4(0); float wsn = 0., ws1 = 0.;                    // a softer sum for the wide window
    // Along the edge of a far wall the rays of the narrow window differ by all there is, and any past passed: haze that thickens before both came later there than beside it
    for (int j = f0.y; j <= R; j += by) for (int i = f0.x; i <= R; i += by) {
        ivec2 p = clamp(q + ivec2(i, j), low, hi); if (!rayed(p)) continue; vec4 v = texelFetch(NOW, p, 0); vec2 a = texelFetch(AUX, p, 0).xy; if (!alike(a, v.a, x.xy, c.a) && !ground(a.y, rise.z + dot(vec2(p - q), rise.xy), x.y, rise.z)) continue;
        float r2 = float(i * i + j * j), g = later(p, MIX.y, MIX.x) ? 1. : 0.;
        float l = haze > 0. ? together(v, a.x, c, x.x) : 1.;
        if (max(abs(i), abs(j)) <= 2) { float o = mix(1., l, haze), w = o * exp(-.7 * r2); o *= bell(i) * bell(j); m += o * v; m2 += o * v * v; n += o; soft += w * v; sw += w; s1 += g * w; m1 += g * o * v; n1 += g * o; }
        if (broad > 0.) { float u = l * exp(-.35 * r2); ws += u * v; wsn += u; ws1 += g * u; }
    }
    if (n < .01) { n = sw = 1.; n1 = s1 = later(q, MIX.y, MIX.x) ? 1. : 0.; m = soft = c; m2 = c * c; }
    // Rays see one of two solutions. What lies between those, d, is no doubt about the past: judged with it, the past would lag while both are seen, and give that up
    // all at once when the next pair begins. So it is taken out of what rays differ by, the two count by their shares, and which one a ray happened to see makes no noise
    vec4 d = n1 > .02 * n && n1 < .98 * n ? m1 / n1 - (m - m1) / (n - n1) : vec4(0); float of1 = n1 / n;
    m /= n; vec4 dev = sqrt(max(m2 / n - m * m - of1 * (1. - of1) * d * d, 0.)); m += (MIX.x - of1) * d; soft = soft / sw + (MIX.x - s1 / sw) * d; if (own) c += (MIX.x - (later(q, MIX.y, MIX.x) ? 1. : 0.)) * d;
    vec4 wm = vec4(0), of = vec4(0), wf = vec4(0);
    if (broad > 0. && wsn > 0.) {
        float ratio = 0.; ivec2 z = textureSize(FOLDS, 0); d = vec4(0);
        for (int k = 0; k < 4; k++) { float w = share_[k] / wides; if (w == 0.) continue; ivec2 p = ray0 + ivec2(k & 1, k >> 1);
            ratio += w * texelFetch(FOLDS, p, 0).x; wm += w * texelFetch(WIDE, p, 0); of += w * texelFetch(WIDE, p + ivec2(z.x, 0), 0); wf += w * texelFetch(WIDE, p + ivec2(0, z.y), 0); d += w * texelFetch(WIDE, p + z, 0); }
        ws += (MIX.x * wsn - ws1) * d; float dim = .2 * (1. - smoothstep(.015, .03, one));       // the closer, the wider a fold
        // what crosses the screen so fast shows no folds, and the edges of lobes pass for them: there the window stays
        broad *= max(1. - smoothstep(.1 + dim, .4 + dim, 1. - ratio), smoothstep(.01, .04, mn * PIX.z));
        ws = clamp(ws / wsn, wm - .7 * of, wm + .7 * of);           // a lone bright ray is no spot either
        m = mix(m, wm, broad); dev = mix(dev, of, broad);
    } else broad = 0.;
    if (broad > .5) { pu = pn; moved = mn; } else near_ = x;
    float age = 0.; vec4 old = vec4(0);
    if (KEEP > 1. && all(greaterThan(pu, vec2(0))) && all(lessThan(pu, vec2(1)))) {
        vec2 f = pu * LAST - .5, b = floor(f), one_ = PIX.xy / LAST; f -= b; float s = 0.; ivec2 most_ = ivec2(LAST) - 1;
        for (int k = 0; k < 4; k++) {
            ivec2 o = ivec2(k & 1, k >> 1), p = clamp(ivec2(b) + o, ivec2(0), most_); vec3 a = texelFetch(WASA, p, 0).xyz; vec4 was = texelFetch(WAS, p, 0);
            vec2 g = mix(1. - f, f, vec2(o)); float w = g.x * g.y;
            if (abs(a.x - x.y) > .1 * max(a.x, x.y) + .5 && !ground(a.x, rise.z + dot((vec2(p) + .5) * one_ - pu * PIX.xy, rise.xy), x.y, rise.z) && (near_.x > SHORT_OF * min(a.x, x.y) || (a.x < x.y ? was.a - m.a : m.a - was.a) >= HID && !hidden(a.zx, was.a, x.xy, m.a))) w = 0.;
            old += w * was; age += w * a.y; s += w;
        }
        // Each frame takes the past from between its pixels, and taken evenly from four it is blurred again every time: over twenty frames of slow matter by several pixels. Where all
        // sixteen around see the same distance of the scene it is taken by a curve through them (Catmull-Rom), which keeps folds and outlines; no further than the four nearest go, or an outline would ring
        if (s > .999 && broad == 0. && any(greaterThan(abs(f - round(f)), vec2(.02)))) {
            vec2 g0 = f * (-.5 + f * (1. - .5 * f)), g1 = 1. + f * f * (1.5 * f - 2.5), g3 = f * f * (.5 * f - .5); vec4 gx = vec4(g0.x, g1.x, 1. - g0.x - g1.x - g3.x, g3.x), gy = vec4(g0.y, g1.y, 1. - g0.y - g1.y - g3.y, g3.y), sharp = vec4(0), least = vec4(1e9), most = vec4(-1e9); bool same = true;
            for (int k = 0; k < 16 && same; k++) {
                ivec2 o = ivec2(k & 3, k >> 2), p = clamp(ivec2(b) + o - 1, ivec2(0), most_); float a = texelFetch(WASA, p, 0).x;
                same = abs(a - x.y) <= .1 * max(a, x.y) + .5; vec4 was = texelFetch(WAS, p, 0); sharp += gx[o.x] * gy[o.y] * was; if ((o + 1) >> 1 == ivec2(1)) { least = min(least, was); most = max(most, was); }
            }
            if (same) old = s * clamp(sharp, least, most);
        }
        if (s > .05 && !any(isnan(old)) && !any(isinf(old))) { old /= s; age *= 1. / s; if (s < .6) age *= s; } else { old = m; age = 0.; }
    }
    float fast = broad * smoothstep(.01, .04, moved * PIX.z), wide = mix(mix(2.6, 1.3, clamp(moved * .5, 0., 1.)), .3, fast);   // pasts of near and far lobes side by side are a net too: a fast picture keeps to the window
    // The past gives way to the window towards its mean, all of it by one share: light and cover are one colour, and held each to bounds of its own they came apart, red and green dots along the edge of a cap
    vec4 most_far = dev * wide + .004, off = abs(old - m) / most_far, kept = m + (old - m) / max(max(max(off.r, off.g), max(off.b, off.a)), 1.);
    age *= 1. - .75 * clamp(length((old - kept) / (2. * most_far + .02)), 0., 1.);
    float fresh = mix(own ? 1. : HALF.x == 2 ? .25 : .5, .5, broad * slides); age = min(age + fresh, mix(KEEP, min(KEEP, 8.), clamp(moved * .5, 0., 1.)));   // a moving past is resampled each frame: a shorter one stays sharp
    // with no past yet (a quick look round) each lone bright ray, and each few that agree, stood as a dot: until there is one the whole window speaks
    if (broad > 0.) soft = mix(soft, mix(mix(wf, wm, clamp(age - .5, 0., 1.)), ws, clamp((age - 1.) / 4., 0., 1.) * (1. - fast)), broad);
    vec4 now = mix(soft, c, own ? clamp((age - 2.) / 6., 0., 1.) * (1. - broad * slides) : 0.);
    imageStore(O, q, mix(kept, now, min(fresh / age, 1.))); imageStore(OA, q, vec4(x.y, age, x.x, 0));
}
