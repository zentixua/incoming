#include common
#include page
layout(local_size_x = 8, local_size_y = 8) in;
layout(rgba16f, binding = 0) uniform writeonly image2D O;       // light in front of the scene, share of the scene seen
layout(r32f, binding = 1) uniform writeonly image2D OD;         // distance the matter is seen at
layout(binding = 0) uniform sampler2D DIST;                     // world distance behind the pixel
layout(binding = 1) uniform sampler3D A;
layout(binding = 2) uniform sampler3D S;
layout(binding = 3) uniform sampler3D LT;
uniform vec3 EYE, SUN, SUNC, SKYC, DUSTC; uniform mat4 RAYS;    // pixel (0..1) to direction
uniform vec4 PIX;                                               // size, angle of a pixel, frame number
layout(binding = 5) uniform sampler3D C0;                       // carried coordinates, two phases
layout(binding = 6) uniform sampler3D C1;
layout(binding = 7) uniform sampler3D NOISE;
layout(binding = 8) uniform sampler3D S2;
uniform vec4 PHASE;                                             // weight of the second phase, seeds of both, detail on
vec3 LSZ = vec3(1);
// Billows below the cell: octaves the cells already resolve, or the pixel cannot, are left out.
float billow(vec3 x, float cell, float foot) {
    float n = 0., s = 0., a = 1.;
    for (float l = 8.; l > .1; l *= .5) {
        float w = a * smoothstep(5.5, 3., l / cell) * smoothstep(1.5, 3., l / foot); a = l < cell * 5.5 ? a * .62 : 1.;
        if (w > .01) { vec4 v = textureLod(NOISE, x / (l * 8.) + l * .37, 0.) * 2. - 1.; n += w * (v.x * .8 + v.y * .5); }
    }
    return n;
}
float shaped(float e, float m, float s, float n) {              // the same matter with an edge the noise breaks
    float q = clamp(e / max(m, 1e-6), 0., 1.);
    return mix(e, m * smoothstep(.18, .82, q + n * .42 * (1. - .55 * q)), s);
}
void main() {
    ivec2 q = ivec2(gl_GlobalInvocationID); if (any(greaterThanEqual(vec2(q), PIX.xy))) return;
    vec2 uv = (vec2(q) + .5) / PIX.xy; vec4 r = RAYS * vec4(uv * 2. - 1., 1., 1.); vec3 d = normalize(r.xyz / r.w);
    float end = min(textureLod(DIST, uv, 0.).x, 12000.); LSZ = SZ / 18. * 10.;
    d += vec3(equal(d, vec3(0))) * 1e-6; vec3 inv = 1. / d;
    float j = fract(52.9829189 * fract(dot(vec2(q) + 5.588238 * PIX.w, vec2(.06711056, .00583715)))), t = 0., T = 1., ct = dot(d, SUN), md = 0., mw = 0.; vec3 C = vec3(0);
    float carry = j;
    for (int n = 0; n < 220 && t < end && T > .01; n++) {
        vec3 p = EYE + d * (t + 1e-3); int L = clamp(int(floor(log2(max(t * PIX.z * 2., .5) * 2.))), 0, 7), b = -1, l = L;
        for (; l < 8; l++) { b = brickAt(l, p); if (b >= 0) break; }
        l = min(l, 7);
        // a coarser brick is read only as far as the place without a finer one reaches
        vec3 bs = CELL[l > L && b >= 0 ? l - 1 : l] * 16., lo = floor(p / bs) * bs, ex = (mix(lo, lo + bs, greaterThan(d, vec3(0))) - EYE) * inv; float te = min(min(ex.x, min(ex.y, ex.z)), end);
        if (b < 0) { t = max(te, t + 1e-2) + 1e-3; continue; }
        float st = CELL[l].x * .7; float s = t + st * carry;
        for (; s < te && T > .01; s += st) {
            vec3 x = EYE + d * s; vec3 at = atlas(b, x); vec4 v = textureLod(S, at, 0.), v2 = textureLod(S2, at, 0.); float e = v.x + v.y + v.z + v2.x + v2.y; if (e < 1e-5) continue;
            vec3 lc = (vec3(br[b].base.xyz / 18 * 10) + .5 + ((x / CELL[l] - vec3(br[b].org.xyz) * 16.) + 1.) * .5) / LSZ; vec4 li = textureLod(LT, lc, 0.);
            float fine = li.w * PHASE.w;
            if (fine > .01) {
                float foot = s * PIX.z * 2.; vec3 x0 = x + textureLod(C0, lc, 0.).xyz + PHASE.y, x1 = x + textureLod(C1, lc, 0.).xyz + PHASE.z, up_ = SUN * CELL[l].x * .8;
                float n = mix(billow(x0, CELL[l].x, foot), billow(x1, CELL[l].x, foot), PHASE.x), n1 = mix(billow(x0 + up_, CELL[l].x, foot), billow(x1 + up_, CELL[l].x, foot), PHASE.x);
                vec3 at1 = atlas(b, x + up_); vec4 v1 = textureLod(S, at1, 0.); vec2 w1 = textureLod(S2, at1, 0.).xy; float e1 = v1.x + v1.y + v1.z + w1.x + w1.y, e2 = shaped(e1, li.z, fine, n1);
                li.x = max(li.x + (e2 - e1) * CELL[l].x * 1.6, 0.); float e0 = shaped(e, li.z, fine, n); v *= e0 / e; v2 *= e0 / e; e = e0; if (e < 1e-5) continue;
            }
            // dust by its own colour, green between red and blue; drops white
            float dust = v.y + v.z + v2.y; vec2 rb = v2.zw / max(dust, 1e-6); vec3 own = DUSTC; if (dust > 1e-5) own = clamp(vec3(rb.x, sqrt(rb.x * rb.y), rb.y), 0., .97);
            vec3 al = (own * dust + vec3(.16, .15, .145) * v.x + vec3(.93) * v2.x) / e, sc = vec3(0); float a = 1., k = 1., g = .6;
            for (int o = 0; o < 4; o++) { float ph = mix((1. - g * g) / pow(1. + g * g - 2. * g * ct, 1.5), .91 / pow(1.09 + .6 * ct, 1.5), .4) * .25; sc += a * pow(al, vec3(float(o) + 1.)) * SUNC * ph * exp(-k * li.x); a *= .75; k *= .4; g *= .5; }
            vec3 ms = al / (1.6 - .6 * al); sc = sc * 1.6 + ms * SKYC * li.y * .85 + ms * vec3(.20, .27, .12) * SUNC * .1 * li.y;
            float w = T * (1. - exp(-e * st)); C += w * sc; T -= w; md += w * s; mw += w;
        }
        carry = (s - te) / st; carry -= floor(carry); t = te + 1e-3;
    }
    imageStore(O, q, vec4(C, T)); imageStore(OD, q, vec4(mw > 0. ? md / mw : end));
}
