#include common
#include page
#include node
// The matter as the eye sees it. Default: half the frame's resolution, one jittered ray a pixel. FRONT: a small frustum volume
// with light and share of the scene seen in front of each depth (front.glsl), for whatever else is drawn among the matter.
#ifdef FRONT
layout(local_size_x = 4, local_size_y = 4) in;
layout(rgba16f, binding = 0) uniform image3D O;
uniform vec2 HERE;                                              // this solution's share; 1: over what the other left there
void put(ivec3 q, vec4 c) { c *= HERE.x; if (HERE.y > 0.) c += imageLoad(O, q); imageStore(O, q, c); }
#else
layout(local_size_x = 8, local_size_y = 8) in;
layout(rgba16f, binding = 0) uniform writeonly image2D O;       // light in front of the scene, share of the scene seen
layout(rgba16f, binding = 1) uniform writeonly image2D OD;      // distance the matter is seen at, of the scene; how far it moved since last frame (0..1; an offset, a place in half floats is a fifth of a pixel off)
#endif
layout(binding = 0) uniform sampler2D DIST;                     // depth of the world behind the pixel (reach.glsl)
layout(binding = 1) uniform sampler3D A;                        // openness of the low faces; w: air, an even byte: apart from the parent's
layout(binding = 2) uniform sampler3D S;                        // look.csh: scattered back by colour, extinction
layout(binding = 3) uniform sampler3D LIGHT;
layout(binding = 8) uniform sampler3D GLOW;
layout(binding = 9) uniform sampler3D FLOW;
uniform vec3 EYE, SUN, SUNC, SKYC; uniform mat4 RAYS, PREV;  // -1..1 square to direction; place from the eye to last frame's
uniform vec4 PIX;                                               // size, angle of a pixel, frame number
uniform vec4 JIT;                                               // place of the ray in its pixel, seconds since the last frame
#include rays
uniform ivec4 AREA;                                          // pixels this dispatch covers: first, and one past the last; beyond them there is no matter
// The time shown lies between two solutions, the first and the second of what follows: seconds since each was solved (the second: below 0 until its time); how far the detail's turn
// went on since; the half of the volumes each has. MIX.x: the share of the second; MIX.y: phases of the detail that began again between them, 1 + 2.
uniform vec2 AGES, MIX; uniform vec4 GOS; uniform ivec2 HALVES;
uniform vec3 BOX0, BOX1;                                        // all the matter
uniform int LIGHTS;                                             // fires, flashes and lamps among the matter
#ifdef NIGHT
uniform float FIRE;                                             // their light at the eye, share of white
#endif
uniform vec3 FOG;                                               // the world's fog where it is thick: start, end (0: none), 1 for an upright drum
#ifdef FLAMES
layout(rg16f, binding = 3) uniform readonly image2D FLAMEAT;    // flames in the frame: distance times cover, cover; the game knows no texture unit past the eleventh
layout(rgba16f, binding = 2) uniform writeonly image2D OF;      // of the matter this ray saw, what stands before the flame: share of its depth, of its light; the flame's distance; how much matter there was
#endif
uniform vec4 AIR, AIRC;                                         // air: haze, clean, weather 1/m, 1/height of haze; its light
#ifdef COUNT
layout(std430, binding = 7) buffer Count { uint cnt[12]; };
uint reads = 0u, backs = 0u, bare = 0u, clear = 0u;
#define READ(n) reads += uint(n)
#define TICK(n) n += 1u
#else
#define READ(n)
#define TICK(n)
#endif
#include walk
#include reach
#include detail
const float WIDE = .7;                  // share of a broken cell's matter spread over its parent's
const float LONG = .35, SHORT = .08;     // steps in cells
const vec3 LAST = vec3(.030, .024, .017);  // presentation: what is left of daylight deep inside, through brown dust and up from the ground: thick smoke is a dark warm grey from below. AIRC.w: none where no sky reaches the eye
const float FOLD = 1.2;                    // presentation: deepest shade of a fold of the detail, optical depth
// A place in the cells of brick b, not nearer than its cell's middle to a side that is shut with air behind it: matter there is
// not mixed in. Ground and walls behind a side hold nothing, towards them the matter thins as in the open.
vec3 within(int b, bool walls, vec3 c, out bool apart) {
    apart = false; if (!walls) return c;
    ivec3 n = clamp(ivec3(floor(c)), ivec3(-1), ivec3(16)); vec3 f = c - vec3(n); vec4 o = texelFetch(A, tex(b, n), 0); READ(1);
    apart = (int(o.w * 255. + .5) & 1) == 0; if (o.w <= 0.) return c;
    for (int a = 0; a < 3; a++) {
        ivec3 e = ivec3(0); e[a] = 1;
        if (f[a] < .5) { if (o[a] <= 0. && n[a] > -1) { READ(1); if (texelFetch(A, tex(b, n - e), 0).w > 0.) c[a] = float(n[a]) + .5; } }
        else if (n[a] < 16) { vec4 q = texelFetch(A, tex(b, n + e), 0); READ(1); if (q[a] <= 0. && q.w > 0.) c[a] = float(n[a]) + .5; }
    }
    return c;
}
// A brick as a sample in it needs it. Read for each sample: kept through the loop, it costs a card more in registers than the reads do.
struct Held { int b, up; bool walls, upWalls; vec3 cell, org, base, node, upCell, upOrg, upBase; };
int high = 0;                           // the half this ray sees
Held hold(int b) {
    Held h; ivec4 o = br[b].org, a = br[b].base; h.b = b; h.up = br[b].par; h.walls = walled(b); h.cell = CELL[o.w]; h.org = vec3(o.xyz) * 16.; h.base = vec3(a.xyz) + 1.; h.node = vec3(inHalf(a.xyz / 18 * 10, high)) + 1.;
    h.upWalls = false; h.upCell = vec3(1); h.upOrg = h.upBase = vec3(0);
    if (h.up >= 0) { ivec4 p = br[h.up].org, q = br[h.up].base; h.upWalls = walled(h.up); h.upCell = CELL[p.w]; h.upOrg = vec3(p.xyz) * 16.; h.upBase = vec3(q.xyz) + 1.; }
    return h;
}
// The light is known at places two cells apart: in dense matter the face the ray sees has that of the air before it, not of the dark inside.
void lifted(inout vec4 li, Held h, vec3 c, vec3 d, float m, float T, vec3 nodes) {
    if (m * h.cell.x <= .25 || T <= .05) return;
    // how far before goes by a size of cells that has no step where a level ends: there the picture had a straight edge
    float size = textureLod(GLOW, (h.node + c * .5) * nodes, 0.).w, dense = m * size; READ(1); if (dense <= .5) return;
    vec4 o = textureLod(LIGHT, (h.node + clamp(c - d * 3. * size / h.cell, -1., 17.) * .5) * nodes, 0.); READ(1); float k = smoothstep(.5, 1.5, dense);
    li.x = mix(li.x, min(li.x, o.x - log(T)), k); li.yw = mix(li.yw, max(li.yw, o.yw), k);
}
// The sky's light on matter that a fire lights too. The blue of a night is what the eye makes of light too weak for colour: beside a fire it sees the
// flame's own hue, and what the sky adds is faint and grey; so it is wherever the eye looks, once the fire's light reaches it. Added as it is, the
// blue turned every cloud lit by a fire pink and violet. By day nothing changes, and the program of the day has none of it.
#ifdef NIGHT
vec3 beside(vec3 sky, vec3 fire, float night) {
    float s = dot(sky, vec3(.2126, .7152, .0722)), k = night * max(smoothstep(.2, 1.5, max(fire.r, max(fire.g, fire.b)) / max(s, 1e-5)), smoothstep(.01, .3, FIRE));
    return mix(sky, vec3(.3 * s), k);       // presentation: .3
}
#endif
float along(float x) { if (abs(x) < 1e-4) return 1. - .5 * x; return (1. - exp(-x)) / x; }
void main() {
    ivec2 q = ivec2(gl_GlobalInvocationID.xy);
#ifndef FRONT
    if (HALF.x == 1) q.x = q.x * 2 + ((q.y + HALF.y) & 1); else if (HALF.x == 2) q = q * 2 + turnOf();
#endif
    q += AREA.xy; if (any(greaterThanEqual(q, AREA.zw))) return;
    vec2 uv = (vec2(q) + .5 + JIT.xy) / PIX.xy; vec4 r = RAYS * vec4(uv * 2. - 1., 1., 1.); vec3 d = normalize(r.xyz / r.w);
    d += vec3(equal(d, vec3(0))) * 1e-6; vec3 inv = 1. / d;
#ifdef FRONT
    float end = 4000., j = .5; int slice = 0;
#else
    ivec2 full = textureSize(DIST, 0); float end = min(reach(texelFetch(DIST, clamp(ivec2(uv * vec2(full)), ivec2(0), full - 1), 0).x, d), REACH);
    vec2 grid = gridOf(q);      // even among this frame's rays
    float j = fract(52.9829189 * fract(dot(grid + 5.588238 * mod(PIX.w, 64.), vec2(.06711056, .00583715))));   // even in space; it wanders, or its columns stand as stripes in dense haze
#endif
    float t = 0., T = 1., ct = dot(d, SUN), md = 0., carry = j, fine = .5; vec3 C = vec3(0);
#ifdef FLAMES
    float flame = 0., Tb = 1.; vec3 Cb = vec3(0); { vec2 f = imageLoad(FLAMEAT, clamp(ivec2(uv * vec2(full)), ivec2(0), full - 1)).rg; if (f.g > .004) flame = f.r / f.g; }
#endif
    float hidden = 1.; if (FOG.z > .5) hidden = max(length(d.xz), abs(d.y));
    vec4 ph; { float g = .62; for (int o = 0; o < 4; o++) { ph[o] = mix((1. - g * g) / pow(1. + g * g - 2. * g * ct, 1.5), .91 / pow(1.09 + .6 * ct, 1.5), .4) * .25; g *= .5; } }
    vec3 b0 = (BOX0 - EYE) * inv, b1 = (BOX1 - EYE) * inv, bn = min(b0, b1), bx = max(b0, b1); float stop = min(end, min(bx.x, min(bx.y, bx.z))); t = max(max(bn.x, bn.y), max(bn.z, 0.)); float first = t;     // never back behind the eye
#ifdef NIGHT
    float night = 1. - smoothstep(.1, .25, dot(SUNC + SKYC, vec3(.2126, .7152, .0722)));     // a full moon's sky: .09, the sun just down: .3; by .25 MatterPicture.DUSK
#endif
    // The air before the matter gives light too. All the way to the horizon that light is the horizon's; over some hundred metres it is daylight scattered once,
    // as much of each colour as the air takes (haze by the power 1.3 of the wavelength, clean air by 4.08, at 610, 550 and 465 nm), as bright. With the game's
    // saturated horizon for it the dark side of a cloud 100 m off was blue-black
    vec3 near = (SUNC / 1.6 + SKYC) * (AIR.x * vec3(.874, 1., 1.244) + AIR.y * vec3(.655, 1., 1.98) + AIR.z);
    near *= dot(AIRC.rgb, vec3(.2126, .7152, .0722)) / max(dot(near, vec3(.2126, .7152, .0722)), 1e-9);
#ifdef NIGHT
    near = mix(near, AIRC.rgb, night);
#endif
    // a ray sees one of the two solutions all its way, the second with its share: the past averages them, and once its time has come every ray sees the second
#ifdef FRONT
    int one = HERE.y > 0. || MIX.x >= 1. ? 1 : 0;
#else
#ifdef SAME
    int one = int(MIX.x >= .5);
#else
    int one = later(q, PIX.w, MIX.x) ? 1 : 0;
#endif
#endif
    high = HALVES[one]; seenAt = high * int(SZ.x * SZ.y * SZ.z / 5832. + .5) * 8;
#define AGE AGES[one]
    int b = -1, i = 0, nn = 0;
    for (int n = 0; n < 260 && t < stop && T > .025; n++) {
        nn = n; vec3 p = EYE + d * (t + 1e-3), lo, size; int l, L = clamp(int(floor(log2(max(t * PIX.z, .25) * 4.) + j - .5)), 0, TOP); bool any_ = walk(p, L, 2e-5, b, l, lo, size);
        float te = min(ahead((lo + step(0., d) * size - EYE) * inv, t), stop);
        if (!any_) { t = max(te, t + 1e-2) + 1e-3; continue; }
        // cells of the coarse levels are flat: across, how far a ray goes in one of them
        vec3 per = abs(d) / CELL[l]; float cell = CELL[l].x, across = 1. / max(per.x, max(per.y, per.z)), most = min(cell, across), st = most * fine, s = t + st * carry, wide = st;
        vec3 nodes = 1.8 / (SZ * vec3(1, 1, 2));       // nodeAt(b, c) is (node + c / 2) * nodes
#ifndef FRONT
        // what waves the detail has goes by the size of cells without a step where a level ends (light.csh), or thin haze showed the border as a straight edge
        float got, size_ = textureLod(GLOW, (vec3(inHalf(br[b].base.xyz / 18 * 10, high)) + 1. + ((EYE + d * mix(t, te, j)) / CELL[l] - vec3(br[b].org.xyz) * 16.) * .5) * nodes, 0.).w; READ(1); size_ = max(size_, cell * .5);
        Octaves wa = spread(size_, max(t * PIX.z, .002) * 1.2, T < .35 ? size_ * .4 : 0., got);
#endif
        for (; s < te && T > .025 && i < 400; s += st) {
#ifdef FRONT
            for (; slice < 32 && exp2(float(slice) * 12. / 31.) - 1. < s; slice++) put(ivec3(q, slice), vec4(C, T));
#endif
            i += 1; vec3 x = EYE + d * s; Held h = hold(b); vec3 c = x / h.cell - h.org, lc = (h.node + c * .5) * nodes; vec4 fl = textureLod(FLOW, lc, 0.); READ(1);
            vec3 gone = abs(fl.xyz * AGE) / CELL[l]; float room = 2. - max(gone.x, max(gone.y, gone.z));                          // the nodes vouch for two cells around, less what the matter moved since
            if (fl.w * cell < 1e-5 && room > 1.) { TICK(clear); s += room * across - st; continue; }
            if (AGE != 0.) {                                    // between two solutions the matter goes with its velocity: on from the first, back from the second
                x -= fl.xyz * AGE; c = x / h.cell - h.org;
                if (any(lessThan(c, vec3(-.5))) || any(greaterThan(c, vec3(16.5)))) { int bb = finest(l, x); READ(1); if (bb < 0) continue; h = hold(bb); c = x / h.cell - h.org; }
                lc = (h.node + c * .5) * nodes;
            }
            bool apart, far_; vec3 at_ = halfAt((h.base + within(h.b, h.walls, c, apart)) / SZ, high); vec4 a = textureLod(S, at_, 0.); READ(1);
            vec4 li = textureLod(LIGHT, lc, 0.); READ(1);
            // one phase of the detail a sample, by its share: the past averages them, and only for a moment (two mixed blur)
            bool second = fract(j + float(i) * .61803) < smoothstep(0., 1., li.z + GOS[one]); vec4 c0; if (second) { c0 = textureLod(C1, lc, 0.); } else { c0 = textureLod(C0, lc, 0.); } READ(1);
            int phase = int(second); float k = DETAIL * min(c0.w, 1.), g = WIDE * min(k, 1.), fold = 1.;
            if (h.up >= 0 && g > .02 && !apart) {
                vec3 ua = halfAt((h.upBase + within(h.up, h.upWalls, x / h.upCell - h.upOrg, far_)) / SZ, high); a = mix(a, textureLod(S, ua, 0.), g); READ(1);
            }
            float e = a.w;
            if (e * cell < 1e-5) { TICK(bare); st = min(st * 1.6, most); continue; }
            wide = most * clamp(mix(.6, .3, smoothstep(.05, .4, T)) / (max(fl.w, e) * cell), mix(1., LONG, smoothstep(.01, .12, e / max(fl.w, e))), 2.5);
#ifndef FRONT
#ifdef PLAIN
            k = 0.;
#endif
            if (T < .1) k = 0.;                                 // behind nine tenths of cover nobody sees it
            if (k > .02) {
                // the place in the noise goes from the one solution's to the other's, so nothing is put back when the next takes over; two pictures of the noise mixed would blur
                // where the flow has drawn its lumps out the pair that is renewed soon stands in
#ifdef NOSHORT
                if (false)
#else
                if (c0.w > 1. && fract(j + float(i) * .75488) < c0.w - 1.)
#endif
                {
                    vec4 c1 = textureLod(Q0, lc, 0.); READ(1); phase = 2; if (fract(j + float(i) * .61803) < smoothstep(0., 1., c1.w + GOS[one + 2])) { c1 = textureLod(Q1, lc, 0.); READ(1); phase = 3; } c0.xyz = c1.xyz; }
                vec3 x0 = x + c0.xyz;
                float share = one == 1 ? 1. - MIX.x : MIX.x;
#ifdef NOWAY
                share = 0.;
#endif
                if (share > 0. && (int(MIX.y) >> phase & 1) == 0) {
                    vec3 xo = EYE + d * s - fl.xyz * AGES[1 - one], lo_ = (h.node + clamp(xo / h.cell - h.org, -1., 17.) * .5) * nodes, co; lo_.z += .5 - float(high); if (phase > 1) { if (phase > 2) { co = textureLod(Q1, lo_, 0.).xyz; } else { co = textureLod(Q0, lo_, 0.).xyz; } } else if (phase > 0) { co = textureLod(C1, lo_, 0.).xyz; } else { co = textureLod(C0, lo_, 0.).xyz; } READ(1);
                    x0 = mix(x0, xo + co, share);
                }
                vec3 to = SUN * cell * .18;
                float nz = billow(x0, wa, size_), e0 = broken(e, fl.w, nz, got, k);
                if (e0 * cell < 1e-5) { TICK(bare); st = min(st * 1.6, wide); continue; }
                // a front inside the step: back, and on in short steps, so that every ray finds the same surface
                if (e0 * st > .1 + .8 * (1. - T) && st > cell * SHORT) { TICK(backs); s -= st; st = max(st * .35, cell * SHORT); 
                    s = max(s, first - (1. - j) * st);
                    continue; }
                lifted(li, h, c, d, fl.w, T, nodes);
                // the billow's own shade: what the detail adds or takes on the way to the sun, a fold and no deeper however dense it is
                float more = 0.; if (T * e0 * st > .03) { float n1 = billow(x0 + to, wa, size_); more = min((broken(e, fl.w, n1, got, k) - e) * cell * 1.6, FOLD); }
                float pit = max(-nz, 0.) * k * min(fl.w * cell, 1.5);
                li.x = max(li.x + more, li.x * .25) + .9 * pit; fold = exp(-.25 * max(more, 0.) - .6 * pit); li.y *= fold; e = e0;
            } else
#endif
            lifted(li, h, c, d, fl.w, T, nodes);
            vec3 al = a.rgb / a.w, sc = vec3(0), ap = al, gl = vec3(0); float am = 1., ex_ = 1.;
            if (LIGHTS > 0) { gl = textureLod(GLOW, lc, 0.).rgb * fold * fold; /* presentation: twice the sky's shade, the fire is behind the folds */ READ(1); }
            for (int o = 0; o < 4; o++) { sc += am * ap * ph[o] * exp(-ex_ * li.x); am *= .78; ex_ *= .4; ap *= al; }
            vec3 ms = al / (1.25 - .25 * al);
            // the sky's light comes down from grain to grain, and at each the matter keeps its share of every colour: under dust little blue is left.
            // By diffusion a colour fades with sqrt((1 - a)(1 - g a)), a its albedo, g = .6; their mean fades as li.y does (light.csh)
            vec3 fade = sqrt((1.001 - al) * (1. - .6 * al)), sky = SKYC * pow(vec3(max(li.y, 1e-3)), 3. * fade / (fade.r + fade.g + fade.b));
            vec3 open = 1.35 * (sky + (SUNC * max(SUN.y, 0.) / 1.6 + SKYC) * (vec3(.20, .19, .14) * li.w + LAST * AIRC.w)); vec3 plain = ms;
#ifdef NIGHT
            if (night > 0.) {     // by night light the eye sees no hue of the matter: brown dust under a blue sky was violet
                plain = mix(ms, vec3(dot(ms, vec3(.2126, .7152, .0722))), night); if (LIGHTS > 0) open = beside(open, gl, night); }
#endif
            sc = sc * 1.7 * SUNC + plain * open + ms * gl;     // SUNC: the beam by 1.6
            float air = exp(-s * (AIR.x * along(d.y * s * AIR.w) + AIR.y + AIR.z)); vec3 veil = mix(AIRC.rgb, near, air); if (FOG.y > 0.) air *= 1. - smoothstep(FOG.x, FOG.y, s * hidden); sc = mix(veil, sc, air);
            float thick = e * st, w = T * (1. - exp(-thick)); C += w * sc; T -= w;
#ifdef FLAMES
            if (s < flame) { Cb = C; Tb = T; }
#endif
            md += w * s; st = min(thick < .07 + .5 * (1. - T) ? st * 1.6 : st, wide);
        }
        carry = clamp((s - te) / st, 0., 1.); fine = min(st / most, 1.); t = te + 1e-3;
    }
#ifdef FLAMES
    if (flame > 0.) { vec3 one_ = vec3(1); imageStore(OF, q, vec4(log(max(Tb, 1e-4)) / min(log(max(T, 1e-4)), -1e-4), dot(Cb, one_) / max(dot(C, one_), 1e-5), flame, 1. - T)); } else imageStore(OF, q, vec4(0));
#endif
    float mw = 1. - T; if (T < .025 * 1.4) { C /= 1. - T; T = 0.; }
#ifdef FRONT
    for (; slice < 32; slice++) put(ivec3(q, slice), vec4(C, T));
#else
    if (any(isnan(C)) || any(isinf(C))) { C = vec3(0); T = 1.; mw = 0.; }
    // the motion is that of the gas at the mean depth: summed over the ray it kept three values through the loop
    float at = end; vec3 mv = vec3(0); if (mw > 1e-6) { at = md / mw; int b = finest(0, EYE + d * at); if (b >= 0) { Held h = hold(b); mv = textureLod(FLOW, (h.node + ((EYE + d * at) / h.cell - h.org) * .5) * 1.8 / (SZ * vec3(1, 1, 2)), 0.).xyz; } }
    vec4 was = PREV * vec4(d * at - mv * JIT.z, 1.); vec2 pu = vec2(-9.); if (was.w > 0.) pu = was.xy / was.w * .5 + .5 - uv;
    imageStore(O, q, vec4(C, T)); imageStore(OD, q, vec4(at, end, pu));
#endif
#ifdef COUNT
    atomicAdd(cnt[2], 1u); atomicAdd(cnt[6], uint(i)); atomicAdd(cnt[7], uint(nn)); atomicAdd(cnt[3], reads); atomicAdd(cnt[8], backs); atomicAdd(cnt[9], bare); atomicAdd(cnt[10], clear); if (mw > 0.) { atomicAdd(cnt[4], 1u); atomicAdd(cnt[5], reads); }
#endif
}
