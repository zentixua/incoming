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
layout(rgba16f, binding = 1) uniform writeonly image2D OD;      // distance the matter is seen at, of the scene; where it was last frame
#endif
layout(binding = 0) uniform sampler2D DIST;                     // world distance behind the pixel
layout(binding = 2) uniform sampler3D S;
layout(binding = 3) uniform sampler3D LIGHT;
layout(binding = 8) uniform sampler3D GLOW;
layout(binding = 9) uniform sampler3D FLOW;
layout(binding = 10) uniform sampler3D S2;
layout(std430, binding = 5) readonly buffer Seen { uint seen[]; };
uniform vec3 EYE, SUN, SUNC, SKYC, DUSTC; uniform mat4 RAYS, PREV;  // -1..1 square to direction; place from the eye to last frame's
uniform vec4 PIX;                                               // size, angle of a pixel, frame number
uniform vec4 JIT;                                               // place of the ray in its pixel, seconds since the last frame
uniform float AGE[8];                                           // seconds since each level was solved
uniform vec4 AIR, AIRC;                                         // air: haze, clean, weather 1/m, 1/height of haze; its light
#ifdef COUNT
layout(std430, binding = 7) buffer Count { uint cnt[8]; };
uint reads = 0u;
#define READ(n) reads += uint(n)
#else
#define READ(n)
#endif
#include detail
float along(float x) { if (abs(x) < 1e-4) return 1. - .5 * x; return (1. - exp(-x)) / x; }
void main() {
    ivec2 q = ivec2(gl_GlobalInvocationID.xy); if (any(greaterThanEqual(vec2(q), PIX.xy))) return;
    vec2 uv = (vec2(q) + .5 + JIT.xy) / PIX.xy; vec4 r = RAYS * vec4(uv * 2. - 1., 1., 1.); vec3 d = normalize(r.xyz / r.w);
    d += vec3(equal(d, vec3(0))) * 1e-6; vec3 inv = 1. / d;
#ifdef FRONT
    float end = 4000., j = .5; int slice = 0;
#else
    ivec2 full = textureSize(DIST, 0); float end = min(texelFetch(DIST, clamp(ivec2(uv * vec2(full)), ivec2(0), full - 1), 0).x, 12000.);
    float j = fract(52.9829189 * fract(dot(vec2(q) + 5.588238 * mod(PIX.w, 64.), vec2(.06711056, .00583715))));
#endif
    float t = 0., T = 1., ct = dot(d, SUN), md = 0., mw = 0., carry = j; vec3 C = vec3(0), mv = vec3(0);
    vec4 ph; { float g = .62; for (int o = 0; o < 4; o++) { ph[o] = mix((1. - g * g) / pow(1. + g * g - 2. * g * ct, 1.5), .91 / pow(1.09 + .6 * ct, 1.5), .4) * .25; g *= .5; } }
    for (int n = 0; n < 260 && t < end && T > .008; n++) {
        vec3 p = EYE + d * (t + 1e-3); int L = clamp(int(floor(log2(max(t * PIX.z, .25) * 4.) + j - .5)), 0, 7), b = -1, l = L;
        for (; l < 8; l++) { b = brickAt(l, p); READ(1); if (b >= 0) break; }
        l = min(l, 7);
        vec3 bs = CELL[l] * 16.; if (b >= 0) bs *= .5;           // eighths of a brick, by what they hold
        vec3 lo = floor(p / bs), ex = ((lo + step(0., d)) * bs - EYE) * inv; float te = min(min(ex.x, min(ex.y, ex.z)), end);
        if (b >= 0) { ivec3 o = ivec3(lo) - br[b].org.xyz * 2; if (uintBitsToFloat(seen[b * 8 + o.x + 2 * o.y + 4 * o.z]) * CELL[l].x < 2e-5) b = -1; }
        if (b < 0) { t = max(te, t + 1e-2) + 1e-3; continue; }
        float cell = CELL[l].x, st = cell * .7, s = t + st * carry;
        for (; s < te && T > .008; s += st) {
#ifdef FRONT
            for (; slice < 32 && exp2(float(slice) * 12. / 31.) - 1. < s; slice++) imageStore(O, ivec3(q, slice), vec4(C, T));
#endif
            vec3 x = EYE + d * s; int bb = b; vec3 lc = nodeAt(b, x / CELL[l] - vec3(br[b].org.xyz) * 16.), v = vec3(0);
            if (AGE[l] > 0.) {                                  // between two solutions the matter goes on with its velocity
                v = textureLod(FLOW, lc, 0.).xyz; READ(1); x -= v * AGE[l]; vec3 c = x / CELL[l] - vec3(br[b].org.xyz) * 16.;
                if (any(lessThan(c, vec3(-.5))) || any(greaterThan(c, vec3(16.5)))) { bb = finest(l, x); READ(1); if (bb < 0) continue; c = x / CELL[br[bb].org.w] - vec3(br[bb].org.xyz) * 16.; }
                lc = nodeAt(bb, c);
            }
            vec3 at_ = atlas(bb, x); vec4 a = textureLod(S, at_, 0.), a2 = textureLod(S2, at_, 0.); float e = a.x + a.y + a.z + a2.x + a2.y; READ(2); if (e * st < 1e-5) continue;
            vec4 li = textureLod(LIGHT, lc, 0.), gl = textureLod(GLOW, lc, 0.); READ(2);
#ifndef FRONT
            vec4 c0 = textureLod(C0, lc, 0.); float k = c0.w * PHASE.w; READ(1);
            if (k > .02) {
                vec3 x0 = x + c0.xyz + PHASE.y, x1 = x + textureLod(C1, lc, 0.).xyz + PHASE.z, to = SUN * cell * .9; READ(1);
                float foot = max(s * PIX.z, .02) * gl.w, cl = cell * gl.w, got = 0., got1 = 0., nz = billow(x0, x1, cl, foot, 0., got), e0 = broken(e, li.z, nz, got, k);
                if (e0 * st < 1e-5) continue;
                // the billow's own shade: what the detail adds or takes on the way to the sun
                vec3 to_ = atlas(bb, x + to); vec4 a1 = textureLod(S, to_, 0.); vec2 b1 = textureLod(S2, to_, 0.).xy; float e1 = a1.x + a1.y + a1.z + b1.x + b1.y; READ(2);
                float n1 = billow(x0 + to, x1 + to, cl, foot, cl * .8, got1), more = (broken(e1, li.z, n1, got1, k) - e1) * cell * 1.8;
                li.x = max(li.x + more, li.x * .25); float pit = max(-nz, 0.) * k * min(li.z * cell, 1.5); li.x += .55 * pit; li.y *= exp(-.25 * max(more, 0.) - .4 * pit); a *= e0 / e; a2 *= e0 / e; e = e0;
            }
#endif
            // dust by its own colour, green between red and blue; drops white
            float dust = a.y + a.z + a2.y; vec3 own = DUSTC; if (dust > 1e-5) { vec2 rb = clamp(a2.zw / dust, 0., .97); own = vec3(rb.x, sqrt(rb.x * rb.y), rb.y); }
            vec3 al = (own * dust + vec3(.17, .16, .155) * a.x + vec3(.93) * a2.x) / e, sc = vec3(0), ap = al; float am = 1., ex_ = 1.;
            for (int o = 0; o < 4; o++) { sc += am * ap * ph[o] * exp(-ex_ * li.x); am *= .78; ex_ *= .4; ap *= al; }
            vec3 ms = al / (1.25 - .25 * al);
            sc = sc * 1.7 * SUNC + ms * (SKYC * li.y * 1.35 + SUNC * SUN.y * vec3(.20, .19, .14) * .22 * li.w + gl.rgb);
            float air = exp(-s * (AIR.x * along(d.y * s * AIR.w) + AIR.y + AIR.z)); sc = mix(AIRC.rgb, sc, air);
            float w = T * (1. - exp(-e * st)); C += w * sc; T -= w; md += w * s; mw += w; mv += w * v;
        }
        carry = (s - te) / st; carry -= floor(carry); t = te + 1e-3;
    }
    if (T < .012) T = 0.;
#ifdef FRONT
    for (; slice < 32; slice++) imageStore(O, ivec3(q, slice), vec4(C, T));
#else
    if (any(isnan(C)) || any(isinf(C))) { C = vec3(0); T = 1.; mw = 0.; }
    float at = end; if (mw > 0.) { at = md / mw; mv /= mw; }
    vec4 was = PREV * vec4(d * at - mv * JIT.z, 1.); vec2 pu = vec2(-9.); if (was.w > 0.) pu = was.xy / was.w * .5 + .5 - JIT.xy / PIX.xy;
    imageStore(O, q, vec4(C, T)); imageStore(OD, q, vec4(at, end, pu));
#endif
#ifdef COUNT
    atomicAdd(cnt[2], 1u); atomicAdd(cnt[3], reads); if (mw > 0.) { atomicAdd(cnt[4], 1u); atomicAdd(cnt[5], reads); }
#endif
}
