#include common
#include vel
#include node
#include source
#include waves
#include rim
// What the gas carries for the picture's sake. Where the gas of a point was when its phase of
// the detail began, less the point itself (m; Max and Becker 1995), two phases renewed in turn, and how far the gas has left its bulk of late; w: how broken the
// matter is (0..1), made by shear and where matter is given, spent in calm.
layout(rgba16f, binding = 0) uniform image3D O0;    // the two phases, and the way of late
layout(rgba16f, binding = 1) uniform image3D O1;
layout(rgba16f, binding = 2) uniform image3D O2;
layout(binding = 2) uniform sampler3D C0;
layout(binding = 8) uniform sampler3D C1;     // 5 to 7 are the waves' maps, of another kind: one unit takes one kind
layout(binding = 9) uniform sampler3D C2;
layout(binding = 3) uniform sampler3D S;
layout(binding = 4) uniform sampler3D S2;
layout(std430, binding = 6) readonly buffer Touch { int touch[]; };
uniform int BYBRICK;                        // where the bricks' own lists stand in it: first, how many
uniform int BIRTH;                          // a new brick takes the parent's
const float TEAR = 3.;                      // 1/s, the fastest shear a lump follows whole
const float LATE = .25;                     // s in which a lump comes back to the way of its bulk
uniform int AGAIN;                          // the phase that begins again with this step, 1 or 2; 0: none
uniform float PIECE;                        // of the noise, on which it does
uniform float CALM;                         // seconds in which broken matter smooths
// Matter is given in turmoil: how broken what this step gives at x is.
float given(int b, vec3 x, vec3 h) {
    float w = 0.;
    for (int k = 0; k < touch[BYBRICK + 2 * b + 1]; k++) {
        int i = touch[touch[BYBRICK + 2 * b] + k];
        vec3 d = x - src[i].p.xyz; if (src[i].kind == COLUMN) d -= src[i].ax * clamp(dot(d, src[i].ax) / max(dot(src[i].ax, src[i].ax), 1e-6), 0., 1.);
        bool lay = src[i].kind == DISC || src[i].kind == RING; float r = src[i].p.w * (src[i].kind == BALL ? 1.35 : 1.) + 1.5 * h.x, up = lay ? src[i].high + src[i].p.w * .2 + 1.5 * h.y : r;
        if (abs(d.y) < up && length(lay ? vec3(d.x, 0, d.z) : d) < r) w = 1.;
    }
    for (int k = 0; k < WAVES; k++) {
        vec2 q = x.xz - WAT[k].xy; float r = length(q); if (r >= WAT[k].z) continue;
        vec4 t = course(k, r); if (WAGE[k].y < t.x || WAGE[k].x > t.x + t.y) continue;
        int n; vec4 g = ground(k, q, n);
        if (x.y > g.x - 2. * h.y && x.y < g.x + max(g.w, .5) + 2. * h.y) w = max(w, .8);
    }
    return w;
}
float load(int b, vec3 c) { vec3 t = (vec3(br[b].base.xyz) + 1. + clamp(c, -.5, 16.5)) / SZ; return dot(textureLod(S, t, 0.).xyz, vec3(1)) + dot(textureLod(S2, t, 0.).xy, vec2(1)); }
// How broken the matter at p of brick b is, by each phase: the nodes around weigh by the matter they hold. Clean air has no say, or
// every outline, where air and matter mix, would go smooth first.
vec2 brokenAt(int b, vec3 p) {
    vec3 g = clamp((p + 1.) * .5, 0., 8.999), i = floor(g), f = g - i; vec2 w = vec2(0); float s = 1e-9;
    for (int k = 0; k < 8; k++) {
        vec3 o = vec3(oct(k)), t = mix(1. - f, f, o), n = i + o; float a = t.x * t.y * t.z * (load(b, 2. * n - 1.) + 1e-7); ivec3 x = nodeTexel(b, ivec3(n));
        w += a * vec2(texelFetch(C0, x, 0).w, texelFetch(C1, x, 0).w); s += a;
    }
    return w / s;
}
// Moves (b, p) on to the finest brick under it. A coarse node goes on from what the fine ones there carry: one pattern in all levels, so a brick that gives way
// to coarser cells, and rays that take one level here and the next beside, show the same.
void deep(inout int b, inout vec3 p) {
    for (int k = 0; k < 8 && br[b].kids > 0; k++) {
        vec3 f = p * RAT[br[b].org.w - 1]; ivec3 o = clamp(ivec3(floor(f / 16.)), ivec3(0), ivec3(1)); int n = br[b].child[o.x + 2 * o.y + 4 * o.z]; if (n < 0) return;
        b = n; p = f - vec3(o) * 16.;
    }
}
void main() {
    int bi = list[OFS + int(gl_WorkGroupID.x)]; ivec3 q, at; if (!ringed(q)) return;
    vec3 c = vec3(q) * 2. - 1., p = c, v, h = CELL[br[bi].org.w], here = pos(bi, c); vec4 r0 = vec4(0), r1 = vec4(0), r2 = vec4(0); int b = bi; ivec3 to = nodeTexel(bi, q);
    if (BIRTH == 1) {
        b = br[bi].par; if (b >= 0) { p = upf(bi, p); if (locate(b, p)) { p = nodeAt(b, p); r0 = textureLod(C0, p, 0.); r1 = textureLod(C1, p, 0.); r2 = textureLod(C2, p, 0.); } }
        imageStore(O0, to, r0); imageStore(O1, to, r1); imageStore(O2, to, r2); return;
    }
    if (RIM == 1 && beside(bi, q, at) >= 0) { imageStore(O0, to, imageLoad(O0, at)); imageStore(O1, to, imageLoad(O1, at)); imageStore(O2, to, imageLoad(O2, at)); return; }
    // the bulk's way, eight cells wide: jets and rings are not in it
    int a = bi; vec3 x = c; for (int i = 0; i < 3 && br[a].par >= 0; i++) { x = upf(a, x); a = br[a].par; }
    vec3 bulk = velAt(U, a, x) * DT;
    // the phases
    mat3 d; for (int i = 0; i < 3; i++) { vec3 e = vec3(0); e[i] = 1.; d[i] = (velAt(U, bi, c + e) - velAt(U, bi, c - e)) / (2. * h[i]); }
    b = bi; p = c; v = velAt(U, bi, p) * DT; v = velAt(U, bi, p - .5 * v / h) * DT; p -= clamp(v / h, -14., 14.);
    // presentation: a lump goes with the gas as far as it lives through it, and with the large motion for the rest: fast shear drew it out into strokes
    float torn = sqrt(dot(d[0], d[0]) + dot(d[1], d[1]) + dot(d[2], d[2])); vec3 go = mix(bulk, v, min(1., TEAR / max(torn, 1e-3))), pg = c - clamp(go / h, -14., 14.); int bg = bi;
    if (locate(bg, pg)) {
        deep(bg, pg);
        // presentation: from four places a cell away, their mean: neighbours even out, so a lump goes where its gas goes and is not drawn out into a stroke
        for (int i = 0; i < 4; i++) { vec3 t = nodeAt(bg, pg + vec3(i < 2 ? 1. : -1., (i & 1) == 0 ? 1. : -1., i == 0 || i == 3 ? 1. : -1.)); r0 += .25 * textureLod(C0, t, 0.); r1 += .25 * textureLod(C1, t, 0.); r2 += .25 * textureLod(C2, t, 0.); }
    }
    bool there = locate(b, p); if (there) deep(b, p); v = go;
    // presentation: a lump goes with its gas and all the while comes back to the bulk's way, so an eddy moves it and never pulls it into hair, and nothing has to begin again for that
    vec3 back = r2.xyz * (1. - exp(-DT / LATE)); r2.xyz -= back + v - bulk;
    r0.xyz = AGAIN == 1 ? lifeSeed(PIECE) + r2.xyz : r0.xyz - v - back;
    r1.xyz = AGAIN == 2 ? lifeSeed(PIECE) + r2.xyz : r1.xyz - v - back;
    if (!there) r0.w = r1.w = 0.; else if (r0.w + r1.w > 0.) { vec2 w = brokenAt(b, p); r0.w = w.x; r1.w = w.y; }
    vec3 w = vec3(d[1].z - d[2].y, d[2].x - d[0].z, d[0].y - d[1].x);
    // the wind's own shear breaks nothing; an eddy of twice the size turns 2^(2/3) times slower and lives as much longer (Kolmogorov), so a cloud in
    // large cells is as broken as one in small; past 16 m that ends, there it is haze
    vec3 lean = (mean(here + vec3(0, h.y, 0)) - mean(here - vec3(0, h.y, 0))) / (2. * h.y); vec3 own = vec3(lean.z, 0., -lean.x);
    w -= own * clamp(dot(w, own) / max(dot(own, own), 1e-9), 0., 1.);        // no more of it than there is: in a room there is none
    float slow = pow(clamp(h.x, 1., 16.), .667);
    float made = max(smoothstep(.08, .8, length(w) * slow), given(bi, here, h)), left = exp(-DT / (CALM * slow));
    r0.w = max(r0.w * left, made); r1.w = max(r1.w * left, made);
    imageStore(O0, to, r0); imageStore(O1, to, r1); imageStore(O2, to, r2);
}
