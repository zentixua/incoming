#include common
#include vel
#include node
#include source
#include waves
#include rim
#include drawn
#include parcel
// What the gas carries for the picture's sake: the parcel of drawn lumps each node lies in (parcel.glsl), how fast that goes, and how broken the matter is (0..1), made by shear and where matter is given, spent in calm.
layout(rgba16, binding = 0) uniform image3D O0;
layout(rgba16, binding = 1) uniform image3D O1;
layout(rgba16f, binding = 2) uniform image3D O2;    // m/s since the last solution was shown; w: how broken
layout(binding = 2) uniform sampler3D C0;
layout(binding = 8) uniform sampler3D C1;     // 5 to 7 are the waves' maps, of another kind: one unit takes one kind
layout(binding = 9) uniform sampler3D C2;
layout(binding = 3) uniform sampler3D S;
layout(binding = 4) uniform sampler3D S2;
layout(binding = 10) uniform sampler3D MOVED;  // the motion that carried the matter, eddies too small for the cells with it (stir.csh)
uniform int STIRS;                          // 1: there are such
layout(std430, binding = 6) readonly buffer Touch { int touch[]; };
uniform int BYBRICK;                        // where the bricks' own lists stand in it: first, how many
uniform int BIRTH;                          // a new brick takes the parent's
uniform float SINCE;                        // s from the last solution shown to the end of this part of a step
const float ROOM = 5.5;                     // cells from every parcel at which a gap takes a new one
const float DRAWS_IN = 2.;                  // s in which a parcel's lumps take the length the gas under a cloud is drawn to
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
        if (x.y > LOW - 2. * h.y && x.y < (course(k, r, 1).y > 0. ? max(g.x, land(k, q)) : g.x) + max(g.w, .5) + 2. * h.y) w = max(w, .8);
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
// The way of the gas a parcel goes: the bulk's, by cells eight times as wide. By smaller ones neighbours went ways of their own and slid over each other two to four times as much, and the gas went through them as before.
// And with the small eddies that carry its matter, or the smoke would slide through its lumps.
vec3 flowAt(int b, vec3 x) { vec3 own = STIRS == 0 ? vec3(0) : velAt(MOVED, b, x) - velAt(U, b, x); for (int i = 0; i < 3 && br[b].par >= 0; i++) { x = upf(b, x); b = br[b].par; } return velAt(U, b, x) + own; }
// A new parcel at the node with the piece of a.
Parcel goesOn(Parcel a, float u) { vec3 on = floor(-a.p * FAR_P / u + .5) * u / FAR_P; a.p += on; a.l += on * vec3(1., 1. - a.long_, 1.); return recut(a, u); }
// The parcel of brick bi's node q: of those that the nodes round (b, p) lay in, where the gas came from, the nearest once each has gone on by dt. was: its speed.
Parcel nearest(int bi, ivec3 q, int b, vec3 p, float dt, out vec3 was) {
    float u = CELL[br[bi].org.w].x, v = CELL[br[b].org.w].x, best = 1e9; Parcel own = Parcel(vec3(0), vec3(0), 0., false); was = vec3(0); const float REACH = 15.9;
    ivec3 low = ivec3(clamp(floor((p + 1.) * .5), 0., 8.)); vec3 met[8]; int n = 0;
    for (int k = 0; k < 8; k++) {
        ivec3 m = low + oct(k), t = nodeTexel(b, m); Parcel a = parcelOf(texelFetch(C0, t, 0), texelFetch(C1, t, 0), v); if (!a.is) continue;
        vec3 at = between(bi, q, b, m) + a.p; bool known = false; for (int i = 0; i < n; i++) if (all(lessThan(abs(met[i] - at), vec3(v / NEAR_P)))) known = true;
        if (known) continue; met[n++] = at; vec3 go = texelFetch(C2, t, 0).xyz;       // of a brick made between the parts of a step: how it went so far
        if (dt > 0.) {
            go = flowAt(b, vec3(m) * 2. - 1. + a.p / CELL[br[b].org.w]); float before = SINCE - dt; vec3 way = go * dt * NEAR_P / v;      // rounded by chance, the same for every copy: slow gas would not move it
            uvec3 id = uvec3(floor(a.l * FAR_P / v + .5)) + uvec3(TICK, 7 * TICK, 0); at += floor(way + vec3(rnd(id), rnd(id.yzx + 31u), rnd(id.zxy + 57u))) * v / NEAR_P;
            if (before > 1e-5) go = (texelFetch(C2, t, 0).xyz * before + go * dt) / SINCE;
        }
        a.p = at; a = recut(a, u); float far = dot(a.p, a.p); if (far < best) { best = far; own = a; was = go; }
    }
    // farther than the lattice tells, as where the cells beside are much wider: a new one here goes on with its piece
    if (own.is && any(greaterThan(abs(own.p), vec3(REACH * u)))) own = goesOn(own, u);
    return own;
}
// On their way to half floats, not left to the driver: one that cuts the rest off (llvmpipe) took a cloud's lumps in wide cells away in a minute and a half and held them back, for a step
// changes w there by less than a half float tells apart. w is rounded by chance, right in the mean; places to the nearest: by chance, lumps would tremble.
vec4 kept(vec4 x, ivec3 t) { x = most(x); vec4 e = exp2(floor(log2(max(abs(x), vec4(6.2e-5)))) - 10.); return vec4(floor(x.xyz / e.xyz + .5) * e.xyz, unrounded(x, t).w); }
void main() {
    int bi = list[OFS + int(gl_WorkGroupID.x)]; ivec3 q, at; if (!ringed(q)) return;
    vec3 c = vec3(q) * 2. - 1., p = c, h = CELL[br[bi].org.w], here = pos(bi, c), go = vec3(0); int b = bi; ivec3 to = nodeTexel(bi, q); Parcel own; vec4 r2 = vec4(0);
    if (BIRTH == 0 && RIM == 1 && beside(bi, q, at) >= 0) { imageStore(O0, to, imageLoad(O0, at)); imageStore(O1, to, imageLoad(O1, at)); imageStore(O2, to, imageLoad(O2, at)); return; }
    mat3 d = mat3(0); bool there = false;
    if (BIRTH == 1) {
        b = br[bi].par; p = upf(bi, p); own.is = false;
        if (b >= 0 && locate(b, p)) { r2.w = textureLod(C2, nodeAt(b, p), 0.).w; own = nearest(bi, q, b, p, 0., go); }
    } else {
        for (int i = 0; i < 3; i++) { vec3 e = vec3(0); e[i] = 1.; d[i] = (velAt(U, bi, c + e) - velAt(U, bi, c - e)) / (2. * h[i]); }
        vec3 v = velAt(U, bi, p) * DT; v = velAt(U, bi, p - .5 * v / h) * DT; p -= clamp(v / h, -14., 14.); there = locate(b, p); if (there) deep(b, p);
        int bg = bi; vec3 pg = c - clamp(flowAt(bi, c) * DT / h, -14., 14.); if (locate(bg, pg)) deep(bg, pg); else { bg = bi; pg = c; }
        own = nearest(bi, q, bg, pg, DT, go);
    }
    // a gap: every other node may fill it, or all of them would
    ivec3 all_ = br[bi].org.xyz * 8 + q;
    if (!own.is) {      // air nobody was in: a lattice of parcels that all go on with the world's own piece
        ivec3 mid = ivec3(floor((vec3(all_) + 1.5) / 3.)); vec3 off = vec3(rnd(uvec3(mid)), rnd(uvec3(mid.yzx) + 31u), rnd(uvec3(mid.zxy) + 57u)) * 2. - 1.;
        own.p = vec3(mid * 3 - all_) * 2. * h + floor(off * FAR_P) * h.x / FAR_P; own.l = mod(pos(bi, c), 1024. * h.x) + own.p; own.long_ = 0.; own.is = true; own = recut(own, h.x);
    } else if (dot(own.p, own.p) > ROOM * ROOM * h.x * h.x && (all_ & 1) == ivec3(0)) own = goesOn(own, h.x);
    if (BIRTH == 1) { imageStore(O0, to, toNear(own, h.x)); imageStore(O1, to, toFar(own, h.x)); imageStore(O2, to, vec4(go, r2.w)); return; }
    { float e = 2. * h.y, long_ = clamp((drawn(here + own.p - vec3(0, e, 0)) - drawn(here + own.p + vec3(0, e, 0))) / (2. * e), 0., .9); own.long_ += (long_ - own.long_) * (1. - exp(-DT / DRAWS_IN)); }
    float still = there ? brokenAt(b, p) : 0.;
    vec3 w = vec3(d[1].z - d[2].y, d[2].x - d[0].z, d[0].y - d[1].x);
    // the wind's own shear breaks nothing; an eddy of twice the size turns 2^(2/3) times slower and lives as much longer (Kolmogorov), so a cloud in
    // large cells is as broken as one in small, a column kilometres high too
    vec3 lean = (mean(here + vec3(0, h.y, 0), h) - mean(here - vec3(0, h.y, 0), h)) / (2. * h.y); vec3 turns = vec3(lean.z, 0., -lean.x);
    w -= turns * clamp(dot(w, turns) / max(dot(turns, turns), 1e-9), 0., 1.);        // no more of it than there is: in a room there is none
    float slow = pow(max(h.x, 1.), .667);
    float made = max(smoothstep(.08, .8, length(w) * slow), given(bi, here, h)), left = exp(-DT / (CALM * slow));
    imageStore(O0, to, toNear(own, h.x)); imageStore(O1, to, toFar(own, h.x)); imageStore(O2, to, kept(vec4(go, max(still * left, made)), to));
}
