#include common
#include page
#include node
// The matter as the eye sees it. Default: half the frame's resolution, one jittered ray a pixel. FRONT: a small frustum volume
// with light and share of the scene seen in front of each depth (front.glsl), for whatever else is drawn among the matter.
#ifdef FRONT
layout(local_size_x = 4, local_size_y = 4) in;
layout(rgba16f, binding = 0) uniform writeonly image3D O;
#else
layout(local_size_x = 8, local_size_y = 8) in;
layout(rgba16f, binding = 0) uniform writeonly image2D O;       // light in front of the scene, share of the scene seen
layout(rgba16f, binding = 1) uniform writeonly image2D OD;      // distance the matter is seen at, of the scene; how far it moved since last frame (0..1; an offset, a place in half floats is a fifth of a pixel off)
#endif
layout(binding = 0) uniform sampler2D DIST;                     // depth of the world behind the pixel (reach.glsl)
layout(binding = 1) uniform sampler3D A;                        // openness of the low faces; w: air, an even byte: apart from the parent's
layout(binding = 2) uniform sampler3D S;                        // look.csh: scattered back by colour, extinction
layout(binding = 3) uniform sampler3D LIGHT;
#ifdef TWO
layout(binding = 10) uniform sampler3D S2;
vec4 seenAt(vec3 at_) { vec4 a = textureLod(S, at_, 0.), a2 = textureLod(S2, at_, 0.); float dust = a.y + a.z + a2.y; vec2 rb = clamp(a2.zw / max(dust, 1e-9), 0., .97); return vec4(vec3(rb.x, sqrt(rb.x * rb.y), rb.y) * dust + vec3(.17, .16, .155) * a.x + vec3(.93) * a2.x, a.x + a2.x + dust); }
#else
vec4 seenAt(vec3 at_) { return textureLod(S, at_, 0.); }
#endif
layout(binding = 8) uniform sampler3D GLOW;
layout(binding = 9) uniform sampler3D FLOW;
uniform vec3 EYE, SUN, SUNC, SKYC; uniform mat4 RAYS, PREV;  // -1..1 square to direction; place from the eye to last frame's
uniform vec4 PIX;                                               // size, angle of a pixel, frame number
uniform vec4 JIT;                                               // place of the ray in its pixel, seconds since the last frame
#include rays
uniform ivec4 AREA;                                          // pixels this dispatch covers: first, and one past the last; beyond them there is no matter
uniform float AGE[8];                                           // seconds since each level was solved
uniform vec3 BOX0, BOX1;                                        // all the matter
uniform int LIGHTS;                                             // fires and flashes among the matter
uniform vec3 FOG;                                               // the world's fog where it is thick: start, end (0: none), 1 for an upright drum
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
// A brick as the samples in it need it: read once, not for each of them.
struct Held { int b, up; bool walls, upWalls; vec3 cell, org, base, node, upCell, upOrg, upBase; };
Held hold(int b) {
    Held h; ivec4 o = br[b].org, a = br[b].base; h.b = b; h.up = br[b].par; h.walls = a.w != 0; h.cell = CELL[o.w]; h.org = vec3(o.xyz) * 16.; h.base = vec3(a.xyz) + 1.; h.node = vec3(a.xyz / 18 * 10) + 1.;
    h.upWalls = false; h.upCell = vec3(1); h.upOrg = h.upBase = vec3(0);
    if (h.up >= 0) { ivec4 p = br[h.up].org, q = br[h.up].base; h.upWalls = q.w != 0; h.upCell = CELL[p.w]; h.upOrg = vec3(p.xyz) * 16.; h.upBase = vec3(q.xyz) + 1.; }
    return h;
}
// The light is known at places two cells apart: in dense matter the face the ray sees has that of the air before it, not of the dark inside.
void lifted(inout vec4 li, Held h, vec3 c, vec3 d, float dense, float T, vec3 nodes) {
    if (dense <= .5 || T <= .05) return;
    vec4 o = textureLod(LIGHT, (h.node + clamp(c - d * 3. * h.cell.x / h.cell, -1., 17.) * .5) * nodes, 0.); READ(1); float k = smoothstep(.5, 1.5, dense);
    li.x = mix(li.x, min(li.x, o.x - log(T)), k); li.yw = mix(li.yw, max(li.yw, o.yw), k);
}
#ifndef HOLE
#define HOLE .0
#endif
#ifndef HOPS
#define HOPS 1
#endif
#ifndef LEAP
#define LEAP 2.5
#endif
#ifndef ON
#define ON 1.
#endif
#ifndef THIN
#define THIN 1e-5
#endif
#ifndef DEEP
#define DEEP .025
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
    ivec2 full = textureSize(DIST, 0); float end = min(reach(texelFetch(DIST, clamp(ivec2(uv * vec2(full)), ivec2(0), full - 1), 0).x, d), 12000.);
    vec2 grid = HALF.x == 2 ? vec2(q >> 1) : HALF.x == 1 ? vec2(q.x >> 1, q.y) : vec2(q);      // even among this frame's rays
    float j = fract(52.9829189 * fract(dot(grid + 5.588238 * mod(PIX.w, 64.), vec2(.06711056, .00583715))));   // even in space; it wanders, or its columns stand as stripes in dense haze
#endif
    float t = 0., T = 1., ct = dot(d, SUN), md = 0., mw = 0., carry = j, fine = .5; vec3 C = vec3(0), mv = vec3(0);
    float hidden = 1.; if (FOG.z > .5) hidden = max(length(d.xz), abs(d.y));
    vec4 ph; { float g = .62; for (int o = 0; o < 4; o++) { ph[o] = mix((1. - g * g) / pow(1. + g * g - 2. * g * ct, 1.5), .91 / pow(1.09 + .6 * ct, 1.5), .4) * .25; g *= .5; } }
    vec3 b0 = (BOX0 - EYE) * inv, b1 = (BOX1 - EYE) * inv, bn = min(b0, b1), bx = max(b0, b1); float stop = min(end, min(bx.x, min(bx.y, bx.z))); t = max(max(bn.x, bn.y), max(bn.z, 0.)); float first = t;     // never back behind the eye
    int b = -1, i = 0, nn = 0;
#ifdef FLAT
    // One loop, not one of samples in one of eighths: the rays of a group go through it together, and in two loops each would wait
    // at every eighth for the one with the most samples in it.
    int l = 7; float te = -1., s = 0., st = 0., go = 0., cell = 1., across = 1., most = 1., wide = 1.; vec3 nodes = 1.8 / SZ; Held home = hold(0), h = home;       // nodeAt(b, c) is (node + c / 2) * nodes
#ifndef FRONT
    vec4 wa[3]; float got = 0.; wa[0] = wa[1] = wa[2] = vec4(0);
#endif
    for (int n = 0; n < 600 && T > DEEP; n++, s += go * st) {
        go = 0.;
        if (s >= te) {
            if (te >= 0.) { carry = clamp((s - te) / st, 0., 1.); fine = min(st / most, ON); t = te + 1e-3; te = -1.; }
            bool any_ = false; vec3 lo, size;
            for (int hop = 0; hop < HOPS && t < stop; hop++) {
                nn += 1; vec3 p = EYE + d * (t + 1e-3); int L = clamp(int(floor(log2(max(t * PIX.z, .25) * 4.) + j - .5)), 0, 7);
                any_ = walk(p, L, 2e-5, b, l, lo, size); te = min(ahead((lo + step(0., d) * size - EYE) * inv, t), stop);
                if (any_) break; t = max(te, t + 1e-2) + 1e-3;
            }
            if (!any_) { te = -1.; s = 0.; if (t >= stop) break; continue; }
            // cells of the coarse levels are flat: across, how far a ray goes in one of them
            vec3 per = abs(d) / CELL[l]; cell = CELL[l].x; across = 1. / max(per.x, max(per.y, per.z)); most = min(cell, across); st = most * fine; s = t + st * carry; wide = st; home = hold(b); h = home;
#ifndef FRONT
            spread(cell, max(t * PIX.z, .02) * 1.2, T < .35 ? cell * .4 : 0., wa, got);
#endif
            if (s >= te) continue;
        }
        go = 1.;
        {
#else
    for (int n = 0; n < 260 && t < stop && T > DEEP; n++) {
        nn = n; vec3 p = EYE + d * (t + 1e-3), lo, size; int l, L = clamp(int(floor(log2(max(t * PIX.z, .25) * 4.) + j - .5)), 0, 7); bool any_ = walk(p, L, 2e-5, b, l, lo, size);
        float te = min(ahead((lo + step(0., d) * size - EYE) * inv, t), stop);
        if (!any_) { t = max(te, t + 1e-2) + 1e-3; continue; }
        // cells of the coarse levels are flat: across, how far a ray goes in one of them
        vec3 per = abs(d) / CELL[l]; float cell = CELL[l].x, across = 1. / max(per.x, max(per.y, per.z)), most = min(cell, across), st = most * fine, s = t + st * carry, wide = st;
        Held home = hold(b), h = home; vec3 nodes = 1.8 / SZ;       // nodeAt(b, c) is (node + c / 2) * nodes
#ifndef FRONT
        vec4 wa[3]; float got = 0.; spread(cell, max(t * PIX.z, .02) * 1.2, T < .35 ? cell * .4 : 0., wa, got);
#endif
        for (; s < te && T > DEEP && i < 400; s += st) {
#endif
#ifdef FRONT
            for (; slice < 32 && exp2(float(slice) * 12. / 31.) - 1. < s; slice++) imageStore(O, ivec3(q, slice), vec4(C, T));
#endif
            i += 1; vec3 x = EYE + d * s; if (h.b != b) h = home;
#ifdef EACH
            h = hold(b);
#endif
            vec3 c = x / h.cell - h.org, lc = (h.node + c * .5) * nodes; vec4 fl = textureLod(FLOW, lc, 0.); READ(1);
            vec3 gone = abs(fl.xyz) * AGE[l] / CELL[l]; float room = 2. - max(gone.x, max(gone.y, gone.z));                          // the nodes vouch for two cells around, less what the matter moved since
            if (fl.w * cell < THIN && room > 1.) { TICK(clear); s += room * across - st; continue; }
            if (AGE[l] > 0.) {                                  // between two solutions the matter goes on with its velocity
                x -= fl.xyz * AGE[l]; c = x / h.cell - h.org;
                if (any(lessThan(c, vec3(-.5))) || any(greaterThan(c, vec3(16.5)))) { int bb = finest(l, x); READ(1); if (bb < 0) continue; h = hold(bb); c = x / h.cell - h.org; }
                lc = (h.node + c * .5) * nodes;
            }
            bool apart, far_; vec3 at_ = (h.base + within(h.b, h.walls, c, apart)) / SZ; vec4 a = seenAt(at_); READ(1);
            vec4 li = textureLod(LIGHT, lc, 0.); READ(1);
            // one phase of the detail a sample, by its share: the past averages them, and only for a moment (two mixed blur)
            vec4 c0; if (fract(j + float(i) * .61803) < smoothstep(.3, .7, li.z)) { c0 = textureLod(C1, lc, 0.); } else { c0 = textureLod(C0, lc, 0.); } READ(1);
            float k = DETAIL * c0.w, g = WIDE * min(k, 1.);
            if (h.up >= 0 && g > .02 && !apart) {
                vec3 ua = (h.upBase + within(h.up, h.upWalls, x / h.upCell - h.upOrg, far_)) / SZ; a = mix(a, seenAt(ua), g); READ(1);
            }
            float e = a.w;
            if (e * cell < 1e-5) { TICK(bare); st = min(st * 1.6, most); continue; }
            wide = most * clamp(.3 / (max(fl.w, e) * cell), mix(1., LONG, smoothstep(.01, .12, e / max(fl.w, e))), LEAP);
#ifndef FRONT
#ifdef PLAIN
            k = 0.;
#endif
            if (k > .02) {
                vec3 x0 = x + c0.xyz;
                vec3 to = SUN * cell * .18;
#ifdef SPREADEACH
                spread(cell, max(s * PIX.z, .02) * 1.2, T < .35 ? cell * .4 : 0., wa, got);
#endif
                float nz = billow(x0, wa), e0 = broken(e, fl.w, nz, got, k);
                if (e0 * cell < 1e-5) { TICK(bare); st = min(st * (1.6 + HOLE), mix(wide, max(wide, most), HOLE)); continue; }
                // a front inside the step: back, and on in short steps, so that every ray finds the same surface
                if (e0 * st > .1 + .8 * (1. - T) && st > cell * SHORT) { TICK(backs); s -= st; st = max(st * .35, cell * SHORT); 
#ifndef NOFIRST
                    s = max(s, first - (1. - j) * st);
#endif
                    continue; }
                lifted(li, h, c, d, fl.w * cell, T, nodes);
                // the billow's own shade: what the detail adds or takes on the way to the sun, a fold and no deeper however dense it is
                float more = 0.; if (T * e0 * st > .01) { float n1 = billow(x0 + to, wa); more = min((broken(e, fl.w, n1, got, k) - e) * cell * 1.6, FOLD); }
                float pit = max(-nz, 0.) * k * min(fl.w * cell, 1.5);
                li.x = max(li.x + more, li.x * .25) + .9 * pit; li.y *= exp(-.25 * max(more, 0.) - .6 * pit); e = e0;
            } else
#endif
            lifted(li, h, c, d, fl.w * cell, T, nodes);
            vec3 al = a.rgb / a.w, sc = vec3(0), ap = al, gl = vec3(0); float am = 1., ex_ = 1.;
            if (LIGHTS > 0) { gl = textureLod(GLOW, lc, 0.).rgb; READ(1); }
            for (int o = 0; o < 4; o++) { sc += am * ap * ph[o] * exp(-ex_ * li.x); am *= .78; ex_ *= .4; ap *= al; }
            vec3 ms = al / (1.25 - .25 * al);
            sc = sc * 1.7 * SUNC + ms * (SKYC * li.y * 1.35 + SUNC * SUN.y * vec3(.20, .19, .14) * .22 * li.w + gl);
            float air = exp(-s * (AIR.x * along(d.y * s * AIR.w) + AIR.y + AIR.z)); if (FOG.y > 0.) air *= 1. - smoothstep(FOG.x, FOG.y, s * hidden); sc = mix(AIRC.rgb, sc, air);
            float thick = e * st, w = T * (1. - exp(-thick)); C += w * sc; T -= w; md += w * s; mw += w; mv += w * fl.xyz; st = min(thick < .07 + .5 * (1. - T) ? st * 1.6 : st, wide);
        }
#ifndef FLAT
        carry = clamp((s - te) / st, 0., 1.); fine = min(st / most, ON); t = te + 1e-3;
#endif
    }
    if (T < DEEP * 1.4) { C /= 1. - T; T = 0.; }
#ifdef FRONT
    for (; slice < 32; slice++) imageStore(O, ivec3(q, slice), vec4(C, T));
#else
    if (any(isnan(C)) || any(isinf(C))) { C = vec3(0); T = 1.; mw = 0.; }
    float at = end; if (mw > 0.) { at = md / mw; mv /= mw; }
    vec4 was = PREV * vec4(d * at - mv * JIT.z, 1.); vec2 pu = vec2(-9.); if (was.w > 0.) pu = was.xy / was.w * .5 + .5 - uv;
    imageStore(O, q, vec4(C, T)); imageStore(OD, q, vec4(at, end, pu));
#endif
#ifdef COUNT
    atomicAdd(cnt[2], 1u); atomicAdd(cnt[6], uint(i)); atomicAdd(cnt[7], uint(nn)); atomicAdd(cnt[3], reads); atomicAdd(cnt[8], backs); atomicAdd(cnt[9], bare); atomicAdd(cnt[10], clear); if (mw > 0.) { atomicAdd(cnt[4], 1u); atomicAdd(cnt[5], reads); }
#endif
}
