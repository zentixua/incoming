#include common
#include vel
#include page
#include node
// Light that reaches the nodes. LIGHT: depth of matter and blocks toward the sun, openness to the sky, the densest matter
// around, light of the sunlit ground. GLOW: light of fires and flashes. FLOW: velocity,
// and the share of the detail's second phase.
layout(local_size_x = 10, local_size_y = 10, local_size_z = 5) in;
layout(rgba16f, binding = 0) uniform writeonly image3D LIGHT;
layout(rgba16f, binding = 1) uniform writeonly image3D GLOW;
layout(rgba16f, binding = 2) uniform writeonly image3D FLOW;
layout(binding = 2) uniform sampler3D S;
layout(binding = 3) uniform sampler3D S2;
float dense(vec3 at) { vec4 v = textureLod(S, at, 0.), w = textureLod(S2, at, 0.); return v.x + v.y + v.z + w.x + w.y; }
layout(binding = 5) uniform sampler3D C0;
layout(binding = 6) uniform sampler3D C1;
struct Ball { vec4 p, c; };                 // place and radius; brightness
layout(std430, binding = 5) buffer Seen { uint seen[]; };          // densest matter of each eighth of a brick, as float bits
layout(std430, binding = 6) readonly buffer Balls { ivec4 nBall; Ball ball[]; };
uniform vec3 SUN;
uniform float PHASE2;                       // share of the second phase by its age
#ifdef COUNT
layout(std430, binding = 7) buffer Count { uint cnt[8]; };
uint reads = 0u;
#define READ(n) reads += uint(n)
#else
#define READ(n)
#endif
float shut(int b, ivec3 g, int a) { READ(1); return texelFetch(A, tex(b, g - br[b].org.xyz * 16), 0)[a]; }
// Optical depth from p along d: PER cells of each of N levels from L up; a closed face between two cells shuts the way.
float depth(vec3 p, vec3 d, int L, int PER, int N, float reach) {
    float o = 0., t = 0.;
    for (int l = L; l < min(L + N, 8); l++) {
        float s = CELL[l].x; vec3 x = p + d * t; int b0 = finest(l, x); ivec3 g0 = ivec3(0);
        READ(1);
        if (b0 >= 0) g0 = ivec3(floor(x / CELL[br[b0].org.w]));
        for (int i = 0; i < PER && t < reach; i++) {
            x = p + d * (t + .5 * s); int b = finest(l, x); t += s; READ(1);
            if (b < 0) { b0 = -1; continue; }
            o += dense(atlas(b, x)) * s; READ(2);
            ivec3 g = ivec3(floor(x / CELL[br[b].org.w]));
            if (b0 >= 0 && br[b0].org.w == br[b].org.w) {
                float w = 1.;
                for (int a = 0; a < 3; a++) if (g[a] != g0[a]) {
                    if (d[a] > 0.) { w = min(w, shut(b, g, a)); } else { w = min(w, shut(b0, g0, a)); }
                }
                o -= log(max(w, 1e-4));
            }
            if (o > 9.) return o;
            b0 = b; g0 = g;
        }
    }
    return o;
}
void main() {
    int g = int(gl_WorkGroupID.x), bi = list[OFS + g / 2]; ivec3 q = ivec3(gl_LocalInvocationID) + ivec3(0, 0, 5 * (g & 1));
    int L = br[bi].org.w; vec3 h = CELL[L], c = vec3(q) * 2. - 1.; float m = 0.;
    // the cells that touch the node and those a cell farther: a layer one cell thick is matter too
    for (int i = 0; i < 16; i++) { int b = bi; vec3 x = c + (vec3(oct(i & 7)) * 2. - 1.) * (i < 8 ? .5 : 1.5); if (locate(b, x)) m = max(m, dense((vec3(br[b].base.xyz) + 1. + x) / SZ)); }
    READ(32);
    for (int i = 0; i < 8; i++) { vec3 o = vec3(oct(i)); if (all(lessThan(c - 2., (o + 1.) * 8.)) && all(greaterThan(c + 2., o * 8.))) atomicMax(seen[bi * 8 + i], floatBitsToUint(m)); }
    // a node inside blocks answers for the air beside it
    vec3 p = c;
    const vec3 SIDE[7] = vec3[7](vec3(.3), vec3(-.3), vec3(.3, 1.2, .3), vec3(1.3, .3, .3), vec3(-1.3, .3, .3), vec3(.3, .3, 1.3), vec3(.3, .3, -1.3));
    for (int i = 0; i < 7; i++) { READ(1); if (texelFetch(A, tex(bi, ivec3(clamp(floor(c + SIDE[i]), -1., 16.))), 0).w > .3) { p = c + SIDE[i]; break; } }
    p = pos(bi, p);
    float sun = 20., sky = 0., low = 0.; vec3 glow = vec3(0);
    if (m > 1e-6) {
        sun = depth(p, SUN, L, 5, 5, 1e9);
        sky = exp(-.42 * depth(p, vec3(0, 1, 0), L + 1, 2, 4, 1e9)) * .28;
        const vec2 D[4] = vec2[4](vec2(.8, .1), vec2(-.8, -.1), vec2(-.1, .8), vec2(.1, -.8));
        for (int i = 0; i < 4; i++) sky += .18 * exp(-.42 * depth(p, vec3(D[i].x, .592, D[i].y), L + 1, 2, 4, 1e9));
        // the ground under the node: matter down to it, and the sun it has left
        float down = 0., s = h.y, t = 0.; vec3 x = p;
        for (int i = 0; i < 6; i++) {
            x = p - vec3(0, t + .5 * s, 0); int b = finest(min(L + i / 2, 7), x); READ(2); if (b < 0) break;
            vec4 a4 = texelFetch(A, tex(b, ivec3(floor(x / CELL[br[b].org.w])) - br[b].org.xyz * 16), 0); if (a4.w < .5) break;
            down += dense(atlas(b, x)) * s; t += s; s *= 1.6;
        }
        float under = depth(p - vec3(0, max(t - .1, 0.), 0), SUN, L + 1, 3, 3, 1e9);
        low = exp(-.42 * down) * exp(-.42 * under);
        for (int i = 0; i < nBall.x; i++) {
            vec3 e = ball[i].p.xyz - p; float r = length(e), R = ball[i].p.w, u = min(R / max(r, 1e-3), 1.), w = .5 * (1. - sqrt(max(1. - u * u, 0.)));
            if (r < R) w = 1. - .5 * r / R;
            if (max(ball[i].c.x, max(ball[i].c.y, ball[i].c.z)) * w < 2e-3) continue;
            glow += ball[i].c.rgb * w * exp(-.42 * depth(p, e / max(r, 1e-3), L, 4, 5, max(r - R, 0.)));
        }
    }
    // stretched detail reads as fur: the phase the flow has pulled less is seen more
    float w[2] = float[2](1. - PHASE2, PHASE2);
    for (int f = 0; f < 2; f++) {
        mat3 j = mat3(1.);
        for (int a = 0; a < 3; a++) {
            ivec3 e = ivec3(0); e[a] = 1; ivec3 x = min(q + e, 9), y = max(q - e, 0); vec3 z;
            if (f == 0) { z = texelFetch(C0, nodeTexel(bi, x), 0).xyz - texelFetch(C0, nodeTexel(bi, y), 0).xyz; } else { z = texelFetch(C1, nodeTexel(bi, x), 0).xyz - texelFetch(C1, nodeTexel(bi, y), 0).xyz; }
            j[a] += z / (float(x[a] - y[a]) * 2. * h[a]);
        }
        float k = max((dot(j[0], j[0]) + dot(j[1], j[1]) + dot(j[2], j[2])) / 3., 1.); w[f] /= k * k; READ(6);
    }
    imageStore(LIGHT, nodeTexel(bi, q), vec4(sun, sky, m, low));
    imageStore(GLOW, nodeTexel(bi, q), vec4(glow, 0));
    imageStore(FLOW, nodeTexel(bi, q), vec4(velAt(U, bi, c), w[1] / max(w[0] + w[1], 1e-6))); READ(3);
#ifdef COUNT
    atomicAdd(cnt[0], 1u); atomicAdd(cnt[1], reads);
#endif
}
