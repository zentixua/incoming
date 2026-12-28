#include common
#include vel
#include node
#include source
#include waves
#include rim
#include lobes
// What the gas carries for the picture's sake. Where the gas of a point was when its phase of
// the detail began, less the point itself (m; Max and Becker 1995), two phases renewed in turn, and how far the gas has left its bulk of late, its w: how broken the
// matter is (0..1), made by shear and where matter is given, spent in calm. The phases' own w: the same, and over 1 how far the flow has drawn this phase's lumps out (0..1 more).
// A second pair, renewed soon, stands in there (node.glsl); its first's w: how much of its second phase shows, for the lump here; its second's: the widths of both pairs' lumps.
layout(rgba16f, binding = 0) uniform image3D O0;    // the two phases, and the way of late
layout(rgba16f, binding = 1) uniform image3D O1;
layout(rgba16f, binding = 2) uniform image3D O2;
layout(rgba16f, binding = 3) uniform image3D O3;    // the pair that is renewed soon
layout(rgba16f, binding = 4) uniform image3D O4;
layout(binding = 2) uniform sampler3D C0;
layout(binding = 8) uniform sampler3D C1;     // 5 to 7 are the waves' maps, of another kind: one unit takes one kind
layout(binding = 9) uniform sampler3D C2;
layout(binding = 10) uniform sampler3D Q0;
layout(binding = 11) uniform sampler3D Q1;
layout(binding = 3) uniform sampler3D S;
layout(binding = 4) uniform sampler3D S2;
layout(std430, binding = 6) readonly buffer Touch { int touch[]; };
uniform int BYBRICK;                        // where the bricks' own lists stand in it: first, how many
uniform int BIRTH;                          // a new brick takes the parent's
const float TEAR = 3.;                      // 1/s, the fastest shear a lump follows whole
const vec2 TORN = vec2(1.15, 1.6);           // presentation: squares of the axes over a ball's, where lumps begin to look drawn out and where none is shown: 1.5 and 2 to 1
const float LEAD = 1.6;                      // s, half the life of a phase of the first pair (MatterPicture.LONG)
uniform int GREAT;                          // a great burst is about
const float LATE = .25;                     // s in which a lump comes back to the way of its bulk
uniform ivec2 AGAIN;                        // of each pair the phase that begins again with this step, 1 or 2; 0: none
uniform vec2 PIECE;                         // of the noise, on which it does
uniform vec2 LIFEQ;                         // of the pair renewed soon: turns so far, how much of the second phase shows (Turns)
uniform float CALM;                         // seconds in which broken matter smooths
// Matter is given in turmoil: how broken what this step gives at x is.
float given(int b, vec3 x, vec3 h) {
    float w = 0.;
    for (int k = 0; k < touch[BYBRICK + 2 * b + 1]; k++) {
        int i = touch[touch[BYBRICK + 2 * b] + k];
        vec3 d = x - src[i].p.xyz; if (src[i].kind == COLUMN) d -= src[i].ax * clamp(dot(d, src[i].ax) / max(dot(src[i].ax, src[i].ax), 1e-6), 0., 1.);
        bool lay = src[i].kind == DISC || src[i].kind == RING; float R = max(src[i].p.w, .1), r = R * (src[i].kind == BALL ? 1.35 : 1.) + 1.5 * h.x, low = src[i].high + 1.5 * h.y;
        // over a disc or a ring it fades up to half its radius and in its outer third: a burning town's would end at one height, a straight line through its cloud
        if (lay) w = max(w, (1. - smoothstep(low + .1 * R, low + .5 * R, abs(d.y))) * (1. - smoothstep(r - .3 * R, r, length(d.xz)))); else if (length(d) < r) w = 1.;
    }
    for (int k = 0; k < WAVES; k++) {
        vec2 q = x.xz - WAT[k].xy; float r = length(q); if (r >= WAT[k].z) continue;
        vec4 t = course(k, r); if (WAGE[k].y < t.x || WAGE[k].x > t.x + t.y) continue;
        int n; vec4 g = ground(k, q, n);
        if (x.y > LOW - 2. * h.y && x.y < g.x + max(g.w, .5) + 2. * h.y) w = max(w, .8);
    }
    return w;
}
float load(int b, vec3 c) { vec3 t = (vec3(br[b].base.xyz) + 1. + clamp(c, -.5, 16.5)) / SZ; return dot(textureLod(S, t, 0.).xyz, vec3(1)) + dot(textureLod(S2, t, 0.).xy, vec2(1)); }
// How broken the matter at p of brick b is: the nodes around weigh by the matter they hold. Clean air has no say, or
// every outline, where air and matter mix, would go smooth first.
float brokenAt(int b, vec3 p) {
    vec3 g = clamp((p + 1.) * .5, 0., 8.999), i = floor(g), f = g - i; float w = 0.; float s = 1e-9;
    for (int k = 0; k < 8; k++) {
        vec3 o = vec3(oct(k)), t = mix(1. - f, f, o), n = i + o; float a = t.x * t.y * t.z * (load(b, 2. * n - 1.) + 1e-7); ivec3 x = nodeTexel(b, ivec3(n));
        w += a * texelFetch(C2, x, 0).w; s += a;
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
// How far a phase has drawn its lumps out, 0..1: r at four corners of a cube of two cells h, ones that share no edge, give its slope. From a place to its carried coordinate a
// ball becomes an egg; twice as long as wide reads as strokes, as wide everywhere is a lump that grew with its cloud.
float torn(vec3 a, vec3 b, vec3 c, vec3 d, vec3 h, float own) {      // own: of the height, what the phase began with
    mat3 j = mat3((a + b - c - d) / (4. * h.x), (a - b + c - d) / (4. * h.y), (a - b - c + d) / (4. * h.z)); j[0].x += 1.; j[1].y += 1.; j[2].z += 1.; j[1].y /= own;
    float v = determinant(j); return max(smoothstep(TORN.x, TORN.y, (dot(j[0], j[0]) + dot(j[1], j[1]) + dot(j[2], j[2])) / (3. * pow(max(v, .02), .6667))), 1. - smoothstep(.15, .4, v));
}
// Whole numbers: of the nearest node.
float widthAt(int b, vec3 p) { return texelFetch(Q1, nodeTexel(b, clamp(ivec3(floor((p + 1.) * .5 + .5)), ivec3(0), ivec3(9))), 0).w; }
// On their way to half floats, not left to the driver: one that cuts the rest off (llvmpipe) took a cloud's lumps in wide cells away in a minute and a half and held them back, for a step
// changes w there by less than a half float tells apart. w is rounded by chance, right in the mean; places to the nearest: by chance, lumps would tremble.
vec4 kept(vec4 x, ivec3 t) { vec4 e = exp2(floor(log2(max(abs(x), vec4(6.2e-5)))) - 10.); return vec4(floor(x.xyz / e.xyz + .5) * e.xyz, unrounded(x, t).w); }
// presentation: a cloud that rises draws out the gas it drags after itself, from the ground to well under it, and lumps that lay in it are long strands: on film of Fizeau at 13 to 23 s the stem is smooth and stranded under a cap
// of round clubs. The flow of a phase's own life draws it out by half only, so a phase begins as drawn as the gas is: DRAWN of the height is taken out of its coordinate, from the ground up to a good way under the cloud: the
// gas that turns over and hangs under it as a collar is round. By the cloud's way, not by the flow at each place: a sum of that jumps from cell to cell and laid folds across the stem. x: what is taken out, m; y: which share of the height, there. It ends far from the
// axis, the farther the higher: more is taken out up there, and where it ended close by the lumps of the cap were combed. Only once the fire is out (SMALLS).
const float DRAWN = .62;
vec2 drawn(vec3 x) {
    vec2 most = vec2(0);
    for (int i = 0; i < 4 && ROLL[2 * i].w > 0.; i++) {
        vec4 at = ROLL[2 * i]; float high = max(ROLL[2 * i + 1].w, 1.), over = .35 * high, foot = at.y - 1.9 * high - LOW, y = x.y - LOW; if (SMALLS[i] <= 0. || foot <= over) continue;
        float far = mix(.4, 2., clamp(y / foot, 0., 1.)) * at.w, s = (foot - y) / over;
        vec2 own = SMALLS[i] * DRAWN * (1. - smoothstep(far, 2. * far, length(x.xz - at.xz))) * vec2(over * (s > 20. ? s : log(1. + exp(max(s, -20.)))) - foot, 1. / (1. + exp(clamp(-s, -20., 20.)))); if (own.x < most.x) most = own;
    }
    return most;
}
void main() {
    int bi = list[OFS + int(gl_WorkGroupID.x)]; ivec3 q, at; if (!ringed(q)) return;
    vec3 c = vec3(q) * 2. - 1., p = c, v, h = CELL[br[bi].org.w], here = pos(bi, c); vec4 r0 = vec4(0), r1 = vec4(0), r2 = vec4(0), q0 = vec4(0), q1 = vec4(0); int b = bi; ivec3 to = nodeTexel(bi, q);
    if (BIRTH == 1) {
        b = br[bi].par; if (b >= 0) { p = upf(bi, p); if (locate(b, p)) { float had = widthAt(b, p); p = nodeAt(b, p); r0 = textureLod(C0, p, 0.); r1 = textureLod(C1, p, 0.); r2 = textureLod(C2, p, 0.); q0 = textureLod(Q0, p, 0.); q1 = textureLod(Q1, p, 0.); q1.w = had; } }
        if (br[bi].grain == 0) { float own = widthOf(h.x); q1.w = own * 17.; }        // made in clear air: nothing of a parent's to keep
        imageStore(O0, to, r0); imageStore(O1, to, r1); imageStore(O2, to, r2); imageStore(O3, to, q0); imageStore(O4, to, q1); return;
    }
    if (RIM == 1 && beside(bi, q, at) >= 0) { imageStore(O0, to, imageLoad(O0, at)); imageStore(O1, to, imageLoad(O1, at)); imageStore(O2, to, imageLoad(O2, at)); imageStore(O3, to, imageLoad(O3, at)); imageStore(O4, to, imageLoad(O4, at)); return; }
    // the bulk's way, eight cells wide: jets and rings are not in it
    int a = bi; vec3 x = c; for (int i = 0; i < 3 && br[a].par >= 0; i++) { x = upf(a, x); a = br[a].par; }
    vec3 bulk = velAt(U, a, x) * DT;
    // presentation: air that flows back to the fire is drawn out towards it, and in a phase's life the dust's lumps with it, into combed fur. So a phase begins as far drawn together as half a life will draw it out: old
    // and new ones are off by half as much, and in the middle of its life a lump is round
    vec3 lead = vec3(0);
    if (GREAT > 0 && AGAIN.x > 0) for (int k = 0; k < WAVES; k++) {
        vec2 q = here.xz - WAT[k].xy; float r = length(q); if (r >= WAT[k].z || WAGE[k].y < course(k, r).x) continue;
        int n; ground(k, q, n); lead.xz = bulk.xz / DT * LEAD * (1. - smoothstep(200., 500., here.y - LOW)); break;
    }
    // the phases
    mat3 d; for (int i = 0; i < 3; i++) { vec3 e = vec3(0); e[i] = 1.; d[i] = (velAt(U, bi, c + e) - velAt(U, bi, c - e)) / (2. * h[i]); }
    vec2 less = GREAT > 0 ? drawn(here) : vec2(0); vec3 pull = vec3(0, less.x, 0);
    b = bi; p = c; v = velAt(U, bi, p) * DT; v = velAt(U, bi, p - .5 * v / h) * DT; p -= clamp(v / h, -14., 14.);
    // presentation: a lump goes with the gas as far as it lives through it, and with the large motion for the rest: fast shear drew it out into strokes
    float fast = sqrt(dot(d[0], d[0]) + dot(d[1], d[1]) + dot(d[2], d[2])); vec3 go = mix(bulk, v, min(1., TEAR / max(fast, 1e-3))), pg = c - clamp(go / h, -14., 14.); int bg = bi; vec2 out_ = vec2(0), wide_ = vec2(widthOf(h.x));
    if (locate(bg, pg)) {
        deep(bg, pg); vec2 had = widths(widthAt(bg, pg)); if (AGAIN.x == 0) wide_.x = had.x; if (AGAIN.y == 0) wide_.y = had.y;
        // presentation: from four places a cell away, their mean: neighbours even out, so a lump goes where its gas goes and is not drawn out into a stroke
        vec3 s0[4], s1[4];
        for (int i = 0; i < 4; i++) {
            vec3 t = nodeAt(bg, pg + vec3(i < 2 ? 1. : -1., (i & 1) == 0 ? 1. : -1., i == 0 || i == 3 ? 1. : -1.)); s0[i] = textureLod(C0, t, 0.).xyz; s1[i] = textureLod(C1, t, 0.).xyz;
            r0.xyz += .25 * s0[i]; r1.xyz += .25 * s1[i]; r2 += .25 * textureLod(C2, t, 0.); q0 += .25 * textureLod(Q0, t, 0.); q1 += .25 * textureLod(Q1, t, 0.);
        }
        vec3 wide = CELL[br[bg].org.w]; out_ = vec2(torn(s0[0], s0[1], s0[2], s0[3], wide, 1. - less.y), torn(s1[0], s1[1], s1[2], s1[3], wide, 1. - less.y));
    }
    bool there = locate(b, p); if (there) deep(b, p); v = go;
    // presentation: a lump goes with its gas and all the while comes back to the bulk's way, so an eddy moves it and never pulls it into hair, and nothing has to begin again for that
    vec3 back = r2.xyz * (1. - exp(-DT / LATE)); r2.xyz -= back + v - bulk;
    r0.xyz = AGAIN.x == 1 ? lifeSeed(PIECE.x) + r2.xyz + lead + pull : r0.xyz - v - back;
    r1.xyz = AGAIN.x == 2 ? lifeSeed(PIECE.x) + r2.xyz + lead + pull : r1.xyz - v - back;
    q0.xyz = AGAIN.y == 1 ? lifeSeed(PIECE.y) + r2.xyz + pull : q0.xyz - v - back;
    q1.xyz = AGAIN.y == 2 ? lifeSeed(PIECE.y) + r2.xyz + pull : q1.xyz - v - back;
    if (AGAIN.x > 0) out_[AGAIN.x - 1] = 0.;
    q0.w = moment(here + (mod(LIFEQ.x, 2.) < .5 ? q1.xyz : q0.xyz), h.x, wide_.y, LIFEQ); q1.w = wide_.x + 16. * wide_.y;
    float still = there ? brokenAt(b, p) : 0.;
    vec3 w = vec3(d[1].z - d[2].y, d[2].x - d[0].z, d[0].y - d[1].x);
    // the wind's own shear breaks nothing; an eddy of twice the size turns 2^(2/3) times slower and lives as much longer (Kolmogorov), so a cloud in
    // large cells is as broken as one in small, a column kilometres high too
    vec3 lean = (mean(here + vec3(0, h.y, 0), h) - mean(here - vec3(0, h.y, 0), h)) / (2. * h.y); vec3 own = vec3(lean.z, 0., -lean.x);
    w -= own * clamp(dot(w, own) / max(dot(own, own), 1e-9), 0., 1.);        // no more of it than there is: in a room there is none
    float slow = pow(max(h.x, 1.), .667);
    float made = max(smoothstep(.08, .8, length(w) * slow), given(bi, here, h)), left = exp(-DT / (CALM * slow));
    // two things in one number: how broken it is, and past 1 how far the phase is drawn out. Smooth old haze shows no lumps to be drawn out
    r2.w = still = max(still * left, made); out_ *= smoothstep(.6, 1., still); vec2 w2 = max(vec2(still), min(4. * out_, 1.)) + max(out_ - .25, 0.) / .75; r0.w = w2.x; r1.w = w2.y;
    imageStore(O0, to, kept(r0, to)); imageStore(O1, to, kept(r1, to)); imageStore(O2, to, kept(r2, to)); imageStore(O3, to, kept(q0, to)); imageStore(O4, to, kept(q1, to));
}
