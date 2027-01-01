#include common
#include vel
#include page
#include node
// Light that reaches the nodes. LIGHT: depth of matter and blocks toward the sun, openness to the sky, how strong the drawn lumps are (broken matter has them, calm haze none),
// light of the sunlit ground. GLOW: light of fires, flashes and lamps; w: size of the cells here, m, going over from
// one level's to the next's. FLOW: velocity,
// and the densest matter around.
#include rim
#include drawn
layout(binding = 5) uniform sampler3D C2;                          // w: how broken the matter is (coords.csh)
layout(rgba16f, binding = 0) uniform writeonly image3D LIGHT;
layout(rgba16f, binding = 1) uniform writeonly image3D GLOW;
layout(rgba16f, binding = 2) uniform writeonly image3D FLOW;
layout(binding = 2) uniform sampler3D S;    // look.csh
uniform int HIGH, WAS;                      // the half of the picture's volumes this solution takes, and that of the one before (node.glsl)
float dense(vec3 at) { return textureLod(S, halfAt(at, HIGH), 0.).w; }
float pale = 1.;                            // what matter takes of the sky's light, share of what a dust of albedo .7 does; blocks take it all
layout(binding = 8) uniform sampler3D LIT;
layout(binding = 9) uniform sampler3D GLOWN;
layout(binding = 10) uniform sampler3D FLOWN;
struct Ball { vec4 p, c; };                 // place and radius; brightness, and the share of it that never leaves the smoke round it, and 128 times how far it is a core within a rolled cap, 1 to 2 how far that has gone out (MatterPicture.Ball.core)
layout(std430, binding = 5) buffer Seen { uint seen[]; };          // densest matter of each eighth of a brick, as float bits
layout(std430, binding = 6) readonly buffer Balls { ivec4 nBall; Ball ball[]; };
layout(binding = 3) uniform sampler3D OPEN;                  // near the eye, a texel a block, wrapped: green, the light lamps leave there (composite.csh)
uniform vec4 OPENAT; uniform vec3 OPENWRAP;                  // its low corner, given; where that corner lies in it
layout(binding = 11) uniform sampler3D HEAT;                 // the carried matter, w: buoyancy, m/s2
#include hot
#include lobes
#include grown
uniform float DAYLIT;                                        // how much it is day, 0..1
uniform float DAY;                                           // light of the open sky on a surface, theirs being 1
uniform int LAMPS;                                           // 1: some shine there
uniform int DARK;                           // 1, where the march is VAST: matter darker than a dust of .7 takes more of the sky's light, in small cells; 0: as much as that dust does
uniform vec3 EYE;
uniform vec3 SUN;
uniform int TURN;                           // whose turn it is to look at the sky and the ground again, 0 to 3; -1: every node's
#define LIVE 4
#include live
#ifdef COUNT
layout(std430, binding = 7) buffer Count { uint cnt[12]; };
uint reads = 0u;
#define READ(n) reads += uint(n)
#else
#define READ(n)
#endif
float shut(int b, ivec3 g, int a) { READ(1); return texelFetch(A, tex(b, g - br[b].org.xyz * 16), 0)[a]; }
// Optical depth from p along d: PER cells of each of N levels from L up; a closed face between two cells shuts the way.
float depth(vec3 p, vec3 d, int L, int PER, int N, float reach) {
    float o = 0., t = 0.;
    for (int l = L; l < min(L + N, TOP + 1); l++) {
        float s = CELL[l].x; vec3 x = p + d * t; int b0 = finest(l, x); ivec3 g0 = ivec3(0);
        READ(1);
        if (b0 >= 0) g0 = ivec3(floor(x / CELL[br[b0].org.w]));
        for (int i = 0; i < PER && t < reach; i++) {
            x = p + d * (t + .5 * s); int b = finest(l, x); t += s; READ(1);
            if (b < 0) { b0 = -1; continue; }
            o += dense(atlas(b, x)) * s * pale; READ(1);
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
// How far the way from p along d is open, in parts of d, n at most: cell by cell, for a closed face, or blocks, shut it.
float way(vec3 p, vec3 d, int L, float n) {
    vec3 h = CELL[L], g = p / h, one = 1. / max(abs(d / h), vec3(1e-6)), f = fract(g), t = mix(f, 1. - f, greaterThan(d, vec3(0))) * one; ivec3 q = ivec3(floor(g)), s = ivec3(sign(d)), g0 = q, g1;
    vec4 a0 = vec4(1), a1; int b0 = finest(L, p), b; if (b0 >= 0) { g0 = ivec3(floor(p / CELL[br[b0].org.w])); a0 = texelFetch(A, tex(b0, g0 - br[b0].org.xyz * 16), 0); } READ(2);
    for (int i = 0; i < 20; i++) {
        int a = t.x <= t.y && t.x <= t.z ? 0 : t.y <= t.z ? 1 : 2; float at = t[a]; if (at >= n) return n;
        q[a] += s[a]; t[a] += one[a]; vec3 x = (vec3(q) + .5) * h; b = finest(L, x); READ(2); if (b < 0) return at;
        g1 = ivec3(floor(x / CELL[br[b].org.w])); a1 = texelFetch(A, tex(b, g1 - br[b].org.xyz * 16), 0);
        if (a1.w < .5 || b0 >= 0 && br[b0].org.w == br[b].org.w && g1 != g0 && (d[a] > 0. ? a1[a] : a0[a]) < .5) return max(at - .02, 0.);
        b0 = b; g0 = g1; a0 = a1;
    }
    return 0.;
}
const float YOUNG = .4;                       // presentation: before the skin comes apart a body shines through what cold air its edge has taken in: with this power of its heat
const float LOADED = 16. * 1.;               // extinction of dust, over 16 cells, 1/m, that takes half of the heat of the gas it is in (est.)
void meet(int bi, vec3 c, float m) {        // the eighths this node speaks for
    for (int i = 0; i < 8; i++) { vec3 o = vec3(oct(i)); if (all(lessThan(c - 2., (o + 1.) * 8.)) && all(greaterThan(c + 2., o * 8.))) atomicMax(seen[(HIGH * int(SZ.x * SZ.y * SZ.z / 5832. + .5) + bi) * 8 + i], floatBitsToUint(m)); }
}
// The finer brick a node lies in, -1 where there is none, and its place there.
int finer(int b, inout vec3 c) {
    int L = br[b].org.w; if (L == 0) return -1;
    c *= RAT[L - 1]; ivec3 o = ivec3(floor(c / 16.)); c -= vec3(o) * 16.; return br[b].child[o.x + 2 * o.y + 4 * o.z];
}
// By a high sun a stem stands wholly in the shade of its cap, whose own skin the sun still reaches: what lights it is the sunlit land, dust and air round about, which has the sun's colour. So much of the sun it is on a face as open as an upright wall's (ROUNDABOUT, by the cube of the sun's
// height: a lower one lights the land less, throws the cloud's shade over more of it, and shapes the cloud from its side itself); a place less open has less of it by a power (FOLDED), and so has one that hangs over (TILTED: of how far it is turned up or down). presentation: FOLDED, or a stem at noon was one flat dark column, for the light that is the same everywhere outweighs the sky's.
const float ROUNDABOUT = .9, WALL = .5, FOLDED = 4., TILTED = .95;
const float NONE = 20.;                     // depth toward the sun where nobody asked for it
// Light at node x (in nodes) of brick n, by its nodes that have any, with the densest matter there in place of the phase; false: none has.
bool mean(int n, vec3 x, out vec4 l, out vec4 g) {
    l = vec4(0); g = vec4(0); vec3 i = min(floor(x), 8.), f = x - i; float sum = 0.;
    for (int k = 0; k < 8; k++) {
        vec3 o = vec3(oct(k)), w3 = mix(1. - f, f, o); ivec3 t = inHalf(nodeTexel(n, ivec3(i + o)), HIGH); float w = w3.x * w3.y * w3.z, m = texelFetch(FLOWN, t, 0).w; if (w <= 0.) continue;
        vec4 a = texelFetch(LIT, t, 0); if (a.x >= NONE) continue; a.z = m; l += w * a; g += w * texelFetch(GLOWN, t, 0); sum += w;
    }
    if (sum < .05) return false;
    l /= sum; g /= sum; return true;
}
// Light at a node of the ring where the level ends: the coarser level's, made before, by its nodes that have any. Both sides of the edge agree.
bool coarser(int b, vec3 c, out vec4 l, out vec4 g) {
    l = vec4(0); g = vec4(0); int n = br[b].par; if (n < 0) return false; vec3 p = upf(b, c); if (!locate(n, p) || br[n].org.w != br[b].org.w + 1) return false;
    return mean(n, clamp((p + 1.) * .5, 0., 8.999), l, g);
}
// Light of the world's lamps at p. The game says how much is left after the way through the air, a level a block, and where it grows; what
// the matter on that way takes is the engine's. Bright as the game's own table for a wall there (LightTexture, brightness
// at its default half), and half of it, as it comes from one side (est.); as little adapted to the dark as the game's walls are. The box moves with the eye by 16 blocks: the light ends inside what it holds
// wherever it stands, or its edge would cut a lamp's glow and move with every step of the player.
float level(ivec3 q, ivec3 z) { READ(1); return any(lessThan(q, ivec3(0))) || any(greaterThanEqual(q, z)) ? 0. : texelFetch(OPEN, (q + ivec3(OPENWRAP)) % z, 0).g; }
vec3 lamps(vec3 p, int L) {
    ivec3 z = textureSize(OPEN, 0); vec3 far = abs(p - EYE), end = vec3(z) * .5 - 8.;
    float near = 1. - smoothstep(.75, 1., max(length(far.xz) / end.x, far.y / end.y)); if (near <= 0.) return vec3(0);
    ivec3 q = ivec3(floor(p - OPENAT.xyz)); float v = level(q, z); if (v <= 0.) return vec3(0);
    vec3 d = vec3(0); for (int a = 0; a < 3; a++) { ivec3 o = ivec3(0); o[a] = 1; float hi = level(q + o, z), lo = level(q - o, z); d[a] = max(hi - v, 0.) - max(lo - v, 0.); }
    float n = length(d), f = v / (4. - 3. * v), way = n > 0. ? depth(p, d / n, L, 4, 3, max((1. - v) * 15., .5)) : 0.;
    f *= 1.5; vec3 w = min(vec3(f, f * ((f * .6 + .4) * .6 + .4), f * (f * f * .6 + .4)), 1.), dark = 1. - w; dark *= dark;
    return pow(mix(w, 1. - dark * dark, .5), vec3(2.2)) * .5 * near * exp(-.42 * way);
}
const float ROUND_ = .3, BY_DAY = .2;                     // presentation: of a great burst's light, what comes to matter from the lit ground and air round it, on the side away from the ball too. By count it is a third (ground of albedo .3 over half of what a wall sees, and the glowing air), and so it is by day; by that the wave stood by night as a black slab on the bright ground
// presentation: that light goes through the dust round the burst far more easily than the eye does: CLEAR of what other light loses on its way there, and NARROW of it once more over the last NEARBY m, which is what darkens the face. So the crest of a wave and all that stands out behind it is lit, its face turned
// away is dark by the dust behind it, foot most, and every billow has a side of its own. So much is lost far off as .03 to .06 a metre of a wave's dust, which is 1 to 2 thick to the eye. By the full loss a wave was lit in its uppermost metre alone, and face and mass were of one tone
const float CLEAR = .07, NARROW = 1.6, NEARBY = 16., KEY = .8;
// Smoke (soot and drops) is no such dust: it hangs as a body of its own, thin a metre and wide, .02 a metre over 150 m for the trail of a great motor a minute old. NEARBY took a fifth of the light off its far side, and it hung as one even orange
// patch. So its shade is that of all its body, by diffusion, BODY m of the way to the ball at most: what lies farther off is the dust round the burst again.
// presentation: by the shade of a dust of .7; drops hand on more, and a white column stood nearly as even as before
const float BODY = 400.;
// presentation: BALLLIT: near dust in this light is a dark brown; at 1.6 it glowed. TAWNY: what comes round, from dust to dust, is browner than the ball's own light, or near dust was orange-pink; what the ball lights straight keeps its colour: far crests
const vec3 TAWNY = vec3(.9, 1.36, 1.25);
const float BALLLIT = .12;                 // presentation: the same of what matter gives back by a great burst, held back less: light and shade of the billows stay apart
const float PASSED = .7;                    // presentation: what a node by great cells takes of its neighbours' fire light: it spreads over a node or two
// presentation: the light of a core within a rolled cap falls to the eye evenly, from NEAR to none at SPENT of its radii, after it is held back. Held back to its fourth root and cut off where the cloud's own smoke ends it lay
// by night as an even orange cone under the cap with a level edge across the stem, as a lampshade.
// Down the stem, whose middle is hot gas, it goes farther (SEEPS: of the depth on its way): in the shade of the first thick layer it ended along a level line.
const float NEAR = .3, SPENT = 3.4, SEEPS = .15;
const float FIRELIT = .25;                  // presentation: fire light above it is held back (1: .35, 10: .63), share of white
// presentation: what lies thin round a stem has mixed with the air and has no edges left: by whole lumps it was torn, and the sky stood in its gaps; on film of Fizeau it is a soft even veil. How strong the lumps may be there, by the optical depth of what is densest beside it: from 1 on as they are, below it weaker. Only under a cloud that draws its gas out (DRAWN) and by its stem:
// the cap's edge and the wave's dust keep theirs, and in small cells (`size`, m) so does the smoke of a fire or a hit there. Asked in the march it took 96 registers to 112.
const float VEILED = .3, THICK0 = .5, THICK1 = 2.;
float most(vec3 was, float dense, float size) {
    float own = 0.;
    for (int n = 0; n < 4; n++) {
        vec4 a = DRAWN[2 * n], b = DRAWN[2 * n + 1]; if (b.z <= 0.) continue;
        own = max(own, smoothstep(0., .2, b.z) * (1. - smoothstep(.5, .65, length(was.xz - a.xy) / b.y)) * (1. - smoothstep(1., 3., (was.y - b.x - a.z) / a.w)));
    }
    return mix(2., mix(VEILED, 2., smoothstep(THICK0, THICK1, dense * size)), own * smoothstep(4., 12., size));
}
void main() {
    int bi = list[OFS + int(gl_WorkGroupID.x)]; ivec3 q; if (!ringed(q)) return; ivec3 to = inHalf(nodeTexel(bi, q), HIGH), was_ = inHalf(nodeTexel(bi, q), WAS);
    if (live[bi].near == 0u) { imageStore(LIGHT, to, vec4(NONE, 0, .5, 0)); imageStore(GLOW, to, vec4(0)); imageStore(FLOW, to, vec4(0)); return; }
    int L = br[bi].org.w; vec3 h = CELL[L], c = vec3(q) * 2. - 1.; float m = 0.; vec4 look = vec4(0); vec3 thin = vec3(0); vec2 carried_ = vec2(0); float hot = 0.;
    if (RIM == 1) {
        ivec3 t; if (beside(bi, q, t) >= 0) {
            t = inHalf(t, HIGH);
            vec4 f = texelFetch(FLOWN, t, 0); meet(bi, c, f.w);
            imageStore(LIGHT, to, texelFetch(LIT, t, 0)); imageStore(GLOW, to, texelFetch(GLOWN, t, 0)); imageStore(FLOW, to, f); return;
        }
    }
    // where finer bricks hold the place its light is theirs, made after them: each level finds its own a little otherwise, and where one ends the
    // picture had a straight edge. So both sides go over into each other within a node
    vec3 there = c; int held = RIM == 1 ? -1 : finer(bi, there);
    if (RIM == 2) {
        vec4 l, g; if (held < 0 || live[held].near == 0u || !mean(held, (there + 1.) * .5, l, g)) return;
        l.z = texelFetch(LIT, to, 0).z; imageStore(LIGHT, to, l); imageStore(GLOW, to, g); return;
    }
    // the cells that touch the node and those a cell farther: a layer one cell thick is matter too
    for (int i = 0; i < 16; i++) { int b = bi; vec3 x = c + (vec3(oct(i & 7)) * 2. - 1.) * (i < 8 ? .5 : 1.5); if (locate(b, x)) { vec4 a = textureLod(S, halfAt((vec3(br[b].base.xyz) + 1. + x) / SZ, HIGH), 0.); m = max(m, a.w); look += a; if (DARK == 1 || HOT[0].w > 0.) { vec4 a1 = textureLod(HEAT, (vec3(br[b].base.xyz) + 1. + x) / SZ, 0.); hot += a.w * a1.w; carried_ += vec2(a1.x, a1.y + a1.z); } thin -= (vec3(oct(i & 7)) * 2. - 1.) * a.w; } }
    READ(16);
    meet(bi, c, m);
    // the air beside matter: the picture asks for its light between the nodes of the face behind it
    bool lit = m > 1e-6; vec4 near_ = look; 
    for (int i = 0; i < 8 && !lit; i++) { int b = bi; vec3 x = c + (vec3(oct(i)) * 2. - 1.) * 3.5; if (locate(b, x)) { vec4 a = textureLod(S, halfAt((vec3(br[b].base.xyz) + 1. + x) / SZ, HIGH), 0.); lit = a.w > 1e-6; if (lit) { near_ = a; if (DARK == 1) { a = textureLod(HEAT, (vec3(br[b].base.xyz) + 1. + x) / SZ, 0.); carried_ = vec2(a.x, a.y + a.z); } } } READ(1); }
    // share of soot and of drops: what is carried as no dust and gives back nearly all light, for thrown soil is told by its colour alone. None in an empty place
    float smoke = 0.; if (DARK == 1 && near_.w > 1e-6) { float rest = max(near_.w - carried_.x, 0.), drops = max(rest - carried_.y, 0.) * smoothstep(.6, .85, (near_.g - .16 * carried_.x) / max(rest, 1e-9)); smoke = min((carried_.x + drops) / near_.w, 1.); }
    // a node inside blocks answers for the air beside it
    vec3 p = c;
    const vec3 SIDE[7] = vec3[7](vec3(.3), vec3(-.3), vec3(.3, 1.2, .3), vec3(1.3, .3, .3), vec3(-1.3, .3, .3), vec3(.3, .3, 1.3), vec3(.3, .3, -1.3));
    for (int i = 0; i < 7; i++) { READ(1); if (texelFetch(A, tex(bi, ivec3(clamp(floor(c + SIDE[i]), -1., 16.))), 0).w > .3) { p = c + SIDE[i]; break; } }
    p = pos(bi, p);
    float sun = NONE, sky = 0., low = 0.; vec3 glow = vec3(0);
    float size = h.x * exp2(.0625 * float(br[bi].grain));       // a brick that begins or ends has its parent's; on the nodes, or lumps would end at its faces
    // A face has the light of the air before it, not of the dark inside: from out of the matter, the shortest way in cells, by where it thins. Taken towards the eye, a face that stands aslant had
    // the light of a place still inside: a cloud under a high sun was lit only where it faces the viewer, with straight edges
    float face = smoothstep(.5, 1.5, m * size) * min(length(thin) / max(look.w, 1e-9) * 3., 1.);
    // A fire's light is taken at the node itself: it stands near, and a few cells out it is another light
    vec3 own = p; if (face > .05) { vec3 d = normalize(thin) * h * size / h.x; p += d * way(p, d, L, 3. * face); }
    vec4 over, by; if (RIM == 1 && lit && coarser(bi, c, over, by)) { sun = over.x; sky = over.y; low = over.w; glow = by.rgb; size = by.w; m = max(m, over.z); }
    else if (lit && (held < 0 || live[held].near == 0u)) {
        // by great clouds every node looks as far as the coarsest: with an end a kilometre off for small cells, the shadow of a cloud on far dust stopped in squares
        sun = min(depth(p, SUN, L, 5, TOP > 7 ? TOP + 1 : 5, 1e9), NONE - 1.);
        // A cloud kilometres high is so thick that the depth to the sun is none before its skin and all behind it: its lobes were lit whole or not at all, in patches. Its skin is lit as a solid's, by how it is turned to the sun
        // (half of Lambert's: what is turned away has the light that goes round), written as depth
        float own_ = 0.; if (DARK == 1 && face > 0.) { float faced = grown(p, size); if (faced > 0.) sun = min(sun - faced * face * log(max(.5 + .5 * dot(normalize(thin), SUN), .02)), NONE - 1.); own_ = faced * face * under(0, p.y) * under(1, p.y); }
        // the sky's light is spread wide and changes slowly: three nodes of four keep what they found in the last three steps
        bool keep = TURN >= 0 && (q.x + 2 * q.y + 3 * q.z + TURN & 3) != 0 && texelFetch(LIT, was_, 0).x < NONE;
        for (int b = 0; b < 4 && HOT[b].w > 0.; b++) keep = keep && fract(inHot(afar(b, pos(bi, c)))) <= 0.;     // at the rim of a hot body w is part its heat already, and would be mixed again
        if (keep) { vec4 was = texelFetch(LIT, was_, 0); sky = was.y; low = was.w; } else {
        // by diffusion light fades with sqrt((1 - a)(1 - .6 a)), a the matter's albedo: .42 for a dust of .7. Spray and snow pass more on and are white in the shade too
        vec3 al = min(look.rgb / max(look.w, 1e-9), vec3(1.)), fade = sqrt((1.001 - al) * (1. - .6 * al)); pale = (fade.r + fade.g + fade.b) / 1.26; if (DARK == 0 || pale < 1. || look.w <= 0.) pale = min(pale, 1.); else pale = mix(pale, 1., smoothstep(10., 30., size));      // (a node with no matter by it is not black)
        sky = exp(-.42 * depth(p, vec3(0, 1, 0), L + 1, 2, 4, 1e9)) * .28;
        const vec2 D[4] = vec2[4](vec2(.8, .1), vec2(-.8, -.1), vec2(-.1, .8), vec2(.1, -.8));
        for (int i = 0; i < 4; i++) sky += .18 * exp(-.42 * depth(p, vec3(D[i].x, .592, D[i].y), L + 1, 2, 4, 1e9));
        // the ground under the node: matter down to it, and the sun it has left
        float down = 0., s = h.y, t = 0.; vec3 x = p;
        for (int i = 0; i < 6; i++) {
            x = p - vec3(0, t + .5 * s, 0); int b = finest(min(L + i / 2, TOP), x); READ(2); if (b < 0) break;
            vec4 a4 = texelFetch(A, tex(b, ivec3(floor(x / CELL[br[b].org.w])) - br[b].org.xyz * 16), 0); if (a4.w < .5) break;
            down += dense(atlas(b, x)) * s * pale; t += s; s *= 1.6;
        }
        float under = depth(p - vec3(0, max(t - .1, 0.), 0), SUN, L + 1, 3, 3, 1e9);
        low = exp(-.42 * down) * exp(-.42 * under); pale = 1.;
        }
        if (own_ > 0.) sun = min(sun, -log(max(own_ * ROUNDABOUT * max(SUN.y * SUN.y * SUN.y, 0.) * pow(sky / WALL, FOLDED) * max(1. + TILTED * normalize(thin).y, 0.), 1e-8)));
        vec3 beyond = vec3(0), heart = vec3(0); float shut_ = 0.;
        for (int i = 0; i < min(nBall.x, 64); i++) {
            vec3 e = ball[i].p.xyz - own; float r = length(e), R = ball[i].p.w, u = min(R / max(r, 1e-3), 1.), w = .5 * (1. - sqrt(max(1. - u * u, 0.)));
            float kept = mod(ball[i].c.w, 2.), dies = floor(ball[i].c.w * .5) / 64., core = min(dies, 1.), off = smoothstep(1.5, 3., r / R), left = 1. - kept, great_ = DARK == 1 ? smoothstep(40., 100., R) : 0., wall = great_ * max(off, 1. - smoothstep(0., .5, kept));       // the cloud's own smoke is lit from within; a house on fire under it is no great ball
            if (r < R) w = 1. - .5 * r / R; float all_ = w, near = core * min(2. - dies, 1.) * (1. - smoothstep(NEAR, SPENT, r / R)), was = 1. - core; if (r >= R) w *= 1. - kept * off;      // MatterPicture.Ball.leaves
            if (max(ball[i].c.x, max(ball[i].c.y, ball[i].c.z)) * max(max(w, near), wall * u * u * left) < 2e-3) continue;
            // and as far as to the ball, by great clouds: with an end for small cells the near dust was lit through a kilometre of it, up to a straight edge
            float deep = -.42 * depth(own, e / max(r, 1e-3), L, 4, great_ > 0. ? TOP + 1 : 5, max(r - R, 0.)), through = exp(deep), much = smoke * off, by_ = wall > 0. ? exp(CLEAR * deep - .42 * mix(NARROW, 1., much) * depth(own, e / max(r, 1e-3), L, 4, much > 0. ? TOP + 1 : 2, min(mix(NEARBY, BODY, much), max(r - R, 0.)))) : 0.;
            vec3 round_ = mix(ROUND_, BY_DAY, DAYLIT) * mix(TAWNY, vec3(1), much);
            // thick dust round a great burst is a wall to it, not a ball lit on one side: as much falls on it as on the ground there (the falloff of the drawn ball's light), and of what leaves the cloud alone
            glow += ball[i].c.rgb * w * (1. - wall) * through * was * was * was * was; beyond += ball[i].c.rgb * u * u * left * wall * (KEY * by_ + sky * round_); shut_ += much * max(ball[i].c.r, max(ball[i].c.g, ball[i].c.b)) * u * u * left * wall * (KEY * (1. - by_) + mix(ROUND_, BY_DAY, DAYLIT) * (1. - sky));
            // a core: held back by itself, then its fall. Held back with the rest, that fall would put out a lamp or a house on fire beside it; the ball it was goes as the fourth power, so evenly once held back
            if (near > 0.) { vec3 to_ = ball[i].c.rgb * all_ * exp(deep * mix(1., SEEPS, smoothstep(.55, .9, e.y / max(r, 1e-3)))); heart += to_ * near * pow(max(max(to_.r, max(to_.g, to_.b)) / FIRELIT, 1.), -.75); }
        }
        if (LAMPS > 0 && sky * DAY < 1.) glow += lamps(own, L) * (1. - sky * DAY);      // the game too lets a lamp add nothing to a noon's light
        // by a great burst it is what the matter gives back that is held back, not what falls on it: the ground there is as bright as its light, and dark dust beside it stood black before the ball
        float gives = near_.w > 0. ? clamp(max(near_.r, near_.b) / near_.w, .03, 1.) : 1.;
        // smoke lit by a fire stays under the fire itself on the screen, and what is lit ten times more is still seen brighter: added up and
        // cut at white, all of a cloud at night was one flat orange. Once: a coarser neighbour's light is held back already.
        // Lamps with it: a fire of blocks is a lamp too, and its light held back but once would come twice
        float lit = max(glow.x, max(glow.y, glow.z)); if (lit > FIRELIT) glow *= pow(lit / FIRELIT, -.75);
        glow += heart;
        // of smoke by the light it stands in, not by what of it comes through: its shade is as deep under a light far over white
        lit = (max(beyond.x, max(beyond.y, beyond.z)) + shut_) * gives; if (lit > BALLLIT) beyond *= pow(lit / BALLLIT, -.6); glow += beyond;
        // a ray to a fire's middle ends at the first dense cell, and held back so the light is even up to there: in a hollow of a great cloud it stood as a patch
        // cut off along the nodes. Smoke hands light on from grain to grain: a node takes part of what its neighbours had a step before
        float share = RIM == 0 && WAS != HIGH && nBall.x > 0 ? PASSED * smoothstep(10., 30., size) : 0.;
        if (share > 0.) {
            vec4 near = vec4(0);
            for (int i = 0; i < 6; i++) { ivec3 o = ivec3(0); o[i >> 1] = 1 - 2 * (i & 1); if (texelFetch(LIT, was_ + o, 0).x < NONE) near += vec4(texelFetch(GLOWN, was_ + o, 0).rgb, 1.); } READ(12);
            if (near.w > 0.) glow = mix(glow, near.rgb / near.w, share);
        }
    }
    float out_ = 1., of = 0., warm = 0.;
    for (int b = 0; b < 4 && HOT[b].w > 0.; b++) {
        float in_ = inHot(afar(b, pos(bi, c))); if (in_ <= 0.) continue;
        warm += in_ * (290. + (CORE[b].x - 290.) * pow(clamp(hot / max(look.w, 1e-9) / (CORE[b].y * (1. + look.w / LOADED)), 0., 1.), mix(YOUNG, 1., CORE[b].z))); of += in_; out_ *= 1. - in_;
    }
    if (of > 0.) low = mix(warm * fiery(pos(bi, c)) / of / HOTTEST, low, out_);
    imageStore(LIGHT, to, vec4(sun, sky, min(texelFetch(C2, nodeTexel(bi, q), 0).w, most(pos(bi, c), m, size)), low));
    imageStore(GLOW, to, vec4(glow, size));
    imageStore(FLOW, to, vec4(velAt(U, bi, c), m)); READ(3);
#ifdef COUNT
    atomicAdd(cnt[0], 1u); atomicAdd(cnt[1], reads);
#endif
}
