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
vec3 LSZ;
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
        vec3 bs = CELL[l] * 16., lo = floor(p / bs) * bs, ex = (mix(lo, lo + bs, greaterThan(d, vec3(0))) - EYE) * inv; float te = min(min(ex.x, min(ex.y, ex.z)), end);
        if (b < 0) { t = max(te, t + 1e-2) + 1e-3; continue; }
        float st = CELL[l].x * .7; float s = t + st * carry;
        for (; s < te && T > .01; s += st) {
            vec3 x = EYE + d * s; vec3 at = atlas(b, x); vec4 v = textureLod(S, at, 0.); float e = v.x + v.y + v.z; if (e < 1e-5) continue;
            vec2 li = textureLod(LT, (vec3(br[b].base.xyz / 18 * 10) + .5 + ((x / CELL[l] - vec3(br[b].org.xyz) * 16.) + 1.) * .5) / LSZ, 0.).xy;
            vec3 al = mix(DUSTC, vec3(.16, .15, .145), v.x / e), sc = vec3(0); float a = 1., k = 1., g = .6;
            for (int o = 0; o < 4; o++) { float ph = mix((1. - g * g) / pow(1. + g * g - 2. * g * ct, 1.5), .91 / pow(1.09 + .6 * ct, 1.5), .4) * .25; sc += a * pow(al, vec3(float(o) + 1.)) * SUNC * ph * exp(-k * li.x); a *= .75; k *= .4; g *= .5; }
            vec3 ms = al / (1.6 - .6 * al); sc = sc * 1.6 + ms * SKYC * li.y * .85 + ms * vec3(.20, .27, .12) * SUNC * .1 * li.y;
            float w = T * (1. - exp(-e * st)); C += w * sc; T -= w; md += w * s; mw += w;
        }
        carry = (s - te) / st; carry -= floor(carry); t = te + 1e-3;
    }
    imageStore(O, q, vec4(C, T)); imageStore(OD, q, vec4(mw > 0. ? md / mw : end));
}
