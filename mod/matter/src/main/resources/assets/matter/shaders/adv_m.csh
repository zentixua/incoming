#include common
#include vel
#include live
#include body
// SLOW: this pass has the laws too slow for every step too (Shifts): the fall of fine dust, what is laid down and passes into the haze, the eddies' mixing, over the time LONG since they last went along this axis.
#ifdef SLOW
#include leaving
#include account
#endif
// Matter and heat: one axis of a conservative flux-form semi-Lagrangian step (Lin and Rood 1996) with van Leer slopes;
// each axis divides by the air left in the cell by the axes before it, so even matter stays even (under a roof heat is kept as warmth instead: below). What falls is carried by the air's
// speed less its own fall, so it too is never less than nothing.
// A group takes 16 rows of a brick along AX: it reads each cell once, makes each flux once, and only then sums. Levels go from the
// finest up: a brick at the edge of its level leaves its fluxes in EDGE, and the coarser cell beyond takes those, so nothing is lost or
// made there.
layout(local_size_x = 272) in;              // 17 faces of 16 rows; 16 groups a brick
layout(rgba16f, binding = 0) uniform writeonly image3D O;
layout(rgba16f, binding = 1) uniform writeonly image3D O2;
layout(binding = 3) uniform sampler3D S2;   // mist, thrown grains: extinction 1/m; red and blue of dust and grains times their extinction
layout(binding = 2) uniform sampler3D S;    // soot, fine dust, coarse dust: extinction 1/m; w: buoyancy m/s2
layout(std430, binding = 4) buffer Edge { uvec4 edge[]; };      // by brick, side and place on it: the eight fluxes as half floats
uniform int AX, SEED;
#ifdef SLOW
uniform float LONG;                         // s
uniform float MIX[LEVELS];                  // by level: how the wind's eddies too small for its cells mix what is in them, m2/s (Gusts.mixes)
#endif
uniform int WIPE;                           // 1: the volume written to held something else before
uniform ivec3 DONE;                         // axes already passed
uniform vec4 LAW;                           // fall speed of coarse dust m/s, stable air 1/s2, cooling, fall speed of thrown grains m/s
const int H = 7, N = 16 + 2 * H;            // cells beyond the brick a flux may come from
// Shared memory is kept small: a card runs only as many groups at once as fit into it.
shared uvec4 R[N * 16];                     // matter of a cell as the volumes hold it: soot, fine, coarse, heat, mist, grains, red, blue
shared float M[N * 16];                     // its air; below zero: the cell's low face is shut
#ifdef SOLID
shared float D[N * 16];                     // cells of air that cross its low face, positive upward
shared float FREE[N * 16];                  // share of that face no body takes: what falls comes to lie on a body
#endif
shared uvec4 F[272];                        // the same through the low face of a cell, positive upward: rounded, but one number for both its sides
shared float G[272];                        // cells of air that crossed the low face with them
shared uint far_, falls;                    // fastest crossing, thousandths of a cell; what falls: 1 coarse dust, 2 grains, 4 fine dust
#ifdef SLOW
shared uint lays;                           // over 0: in some cell of the group matter comes to lie on what is under it
#endif
int bi = 0; ivec3 base = ivec3(0); ivec3 E = ivec3(0); vec3 k = vec3(0);
#ifdef SOLID
bool crossed(int b) { return bodied(b) || torn(b); }
#else
#define crossed(b) torn(b)
#endif
void place(inout int b, inout ivec3 q) {    // the cell, or the parent cell where the level ends
    if (find(b, q)) return;
    for (int i = 0; i < 7; i++) {
        if (br[b].par < 0) { b = -1; return; }
        q = up(b, q); b = br[b].par;
        if (find(b, q)) return;
    }
    b = -1;
}
bool held(ivec3 q) { return all(greaterThanEqual(q, ivec3(-1))) && all(lessThanEqual(q, ivec3(16))); }
vec4 uAt(ivec3 q) {
    if (held(q)) return texelFetch(U, base + q, 0);
    ivec3 q0 = q; int b = bi; place(b, q); if (b < 0) return vec4(wind(pos(bi, vec3(q0) + .5), CELL[br[bi].org.w]), 0); return texelFetch(U, tex(b, q), 0);
}
float openAt(ivec3 q) {
    if (held(q)) return whole(bi, base + q, texelFetch(A, base + q, 0))[AX];
    int b = bi; place(b, q); if (b < 0) return 1.; return whole(b, tex(b, q), texelFetch(A, tex(b, q), 0))[AX];
}
// Beyond the side of the level the coarser cell holds another body of air than a room apart does: nothing passes there.
bool apart(ivec3 q) {
    ivec3 n = q; int b = bi;
    return !find(b, n) && (int(texelFetch(A, tex(bi, q), 0).w * 255. + .5) & 1) == 0;
}
// Whether nothing passes the low face of q along AX.
bool shut(ivec3 q) { return openAt(q) <= 0. || q[AX] == 0 && apart(q - E) || q[AX] == 16 && apart(q); }
// Fast air takes what six cells hold over a face: more than a half float says, and infinity less infinity is no number. Both cells beside the face read the same, so what does not go stays.
uvec4 pack(vec4 a, vec4 b) { a = most(a); b = most(b); return uvec4(packHalf2x16(a.xy), packHalf2x16(a.zw), packHalf2x16(b.xy), packHalf2x16(b.zw)); }
vec4 half0(uvec4 v) { return vec4(unpackHalf2x16(v.x), unpackHalf2x16(v.y)); }
vec4 half1(uvec4 v) { return vec4(unpackHalf2x16(v.z), unpackHalf2x16(v.w)); }
struct Cell { vec4 r0, r1; float m; };      // matter by the cell's air
float cross_ = 0., free_ = 1.;              // speed at the low face of the cell read last, and the share of it no body takes
Cell cellAt(ivec3 q) {
    vec4 u0 = uAt(q); cross_ = u0[AX]; free_ = 1.; float m = 1. + u0.w * DT;             // with the gas born in the cell
    for (int a = 0; a < 3; a++) if (DONE[a] == 1) { ivec3 e = ivec3(0); e[a] = 1; m -= (uAt(q + e)[a] - u0[a]) * k[a]; }
    m = max(m, .05); Cell c = Cell(vec4(0), vec4(0), shut(q) ? -m : m);
    int b = bi; place(b, q); if (b >= 0) { ivec3 t = tex(b, q); c.r0 = texelFetch(S, t, 0) / m; c.r1 = texelFetch(S2, t, 0) / m; }
    return c;
}
// A cell that a brick of this level holds, at texel t: everything it needs lies in that brick and its apron.
Cell ownAt(int b, ivec3 t, bool side) {
    vec4 u0 = texelFetch(U, t, 0); float m = 1. + u0.w * DT;
    if (DONE.x == 1) m -= (texelFetch(U, t + ivec3(1, 0, 0), 0).x - u0.x) * k.x;
    if (DONE.y == 1) m -= (texelFetch(U, t + ivec3(0, 1, 0), 0).y - u0.y) * k.y;
    if (DONE.z == 1) m -= (texelFetch(U, t + ivec3(0, 0, 1), 0).z - u0.z) * k.z;
    vec4 a = texelFetch(A, t, 0), w = whole(b, t, a); cross_ = u0[AX]; free_ = airy(b, a, w)[AX]; m = max(m, .05); return Cell(texelFetch(S, t, 0) / m, texelFetch(S2, t, 0) / m, side || w[AX] <= 0. ? -m : m);
}
// A cell past the side where this level ends: the parent level's, found once for all it is asked.
Cell overAt(ivec3 q) {
    int b = br[bi].par; if (b < 0) return cellAt(q);
    ivec3 p = up(bi, q), n = p; if (!find(b, n)) return cellAt(q);
    ivec3 t = br[b].base.xyz + 1 + n; bool near = q[AX] == -1 || q[AX] == 16; ivec3 v = near ? base + q : t;      // the first row's velocities are in the apron
    vec4 u0 = texelFetch(U, v, 0); float m = 1. + u0.w * DT;
    for (int a = 0; a < 3; a++) if (DONE[a] == 1) { ivec3 e = ivec3(0); e[a] = 1; if (!near) e = up(bi, q + e) - p; m -= (texelFetch(U, v + e, 0)[a] - u0[a]) * k[a]; }
    vec4 a = texelFetch(A, v, 0), w = whole(near ? bi : b, v, a); cross_ = u0[AX]; free_ = airy(near ? bi : b, a, w)[AX]; m = max(m, .05); return Cell(texelFetch(S, t, 0) / m, texelFetch(S2, t, 0) / m, w[AX] <= 0. || q[AX] == 16 && apart(q) ? -m : m);
}
int row = 0, beyond = H; ivec3 at0 = ivec3(0);
ivec3 cellOf(int i) { ivec3 q = at0; q[AX] = i; return q; }
// Round a body, in a room without an outlet or where a source pushes hard the air of one axis may part or close by more than a cell within a step: the ways of
// the matter through faces side by side would cross and a cell give more than it holds, so matter would be made. The place each face's matter comes from is put
// back in order, half from the faces below it and half from those above, by the same rule whichever brick asks. In order already, nothing changes.
#ifdef SOLID
#define free(i) FREE[(i + H) * 16 + row]
#define way(i) D[(i + H) * 16 + row]
#else
#define free(i) 1.
float way(int i) { return M[(i + H) * 16 + row] < 0. ? 0. : clamp(uAt(cellOf(i))[AX] * k[AX], -6., 6.); }
#endif
float ordered(int f, float d, float fall) {         // of what falls so many cells a step, 0: of the air
    d -= fall * free(f); float lo = -d, hi = -d, s = 0.; const int FAR = 6;
    for (int n = 1; n <= FAR; n++) { int i = f - n; s += abs(M[(i + H) * 16 + row]); lo = max(lo, -s - way(i) + fall * free(i)); }
    s = 0.; for (int n = 1; n <= FAR; n++) { int i = f + n; s += abs(M[(i - 1 + H) * 16 + row]); hi = min(hi, s - way(i) + fall * free(i)); }
    return -.5 * (lo + hi);
}
void keep(int i, Cell c) { int n = (i + H) * 16 + row;
#ifdef SOLID
    D[n] = c.m < 0. ? 0. : clamp(cross_ * k[AX], -6., 6.); FREE[n] = free_;
#endif
    float m = abs(c.m); R[n] = pack(c.r0 * m, c.r1 * m); M[n] = c.m; }
Cell get(int i) { if (i < -beyond || i > 15 + beyond) return cellAt(cellOf(i)); int n = (i + H) * 16 + row; float m = M[n], v = 1. / abs(m); uvec4 r = R[n]; return Cell(half0(r) * v, half1(r) * v, m); }
vec4 lean(vec4 r, vec4 a, vec4 b) {
    vec4 x = r - a, y = b - r, z = x + y;
    return mix(vec4(0), 2. * x * y / (z + vec4(equal(z, vec4(0)))), greaterThan(x * y, vec4(0)));
}
// The finer brick that holds cell q of this brick or of a neighbour, -1 where none does.
int finer(inout ivec3 q, vec3 r) { int b = bi; if (!find(b, q)) return -1; q *= ivec3(r); ivec3 o = q >> 4; q &= 15; return br[b].child[o.x + 2 * o.y + 4 * o.z]; }
int edgeAt(int b, int side, ivec3 q) { return (b * 2 + side) * 256 + q[(AX + 1) % 3] + 16 * q[(AX + 2) % 3]; }
// Whether the rows through cell q of brick b were taken in this pass.
bool rowAwake(int b, ivec3 q) { uvec2 m = live[b].awake; q[AX] = 0; ivec3 e = E * 4; bool r = false; for (int n = 0; n < 4; n++) r = r || bitOf(m, blockOf(q + n * e)); return r; }
// What the finer brick's side gives the coarser cell beside it, which takes as many of its rows as it is wider: r.
void given(int kid, int side, ivec3 q, vec3 r, out vec4 f0, out vec4 f1) {
    f0 = f1 = vec4(0); int i1 = (AX + 1) % 3, i2 = (AX + 2) % 3;
    for (int x = 0; x < int(r[i1]); x++) for (int y = 0; y < int(r[i2]); y++) {
        ivec3 g = q; g[i1] += x; g[i2] += y; if (!rowAwake(kid, g)) continue; uvec4 e = edge[edgeAt(kid, side, g)];
        f0 += half0(e); f1 += half1(e);
    }
    float v = 1. / (r.x * r.y * r.z); f0 *= v; f1 *= v;
}
bool beside = false;                        // finer cells may stand in this row
// Whether the next cell after i is theirs, and they held what goes over to i to six of their cells.
bool held(int i, int st) {
    ivec3 near = cellOf(i), from = cellOf(i + st); vec3 r = RAT[br[bi].org.w - 1];
    return finer(near, r) < 0 && finer(from, r) >= 0 && abs(uAt(cellOf(max(i, i + st)))[AX]) * k[AX] * r[AX] > 6.;
}
// The cells of air that came with it: as much as the finer faces' own speeds carry, in cells of this level.
float airGiven(int kid, int side, ivec3 q, vec3 r) {
    float s = 0.; int i1 = (AX + 1) % 3, i2 = (AX + 2) % 3; q[AX] = 16 * side;
    for (int x = 0; x < int(r[i1]); x++) for (int y = 0; y < int(r[i2]); y++) { ivec3 g = q; g[i1] += x; g[i2] += y; s += clamp(texelFetch(U, tex(kid, g), 0)[AX] * k[AX] * r[AX], -6., 6.); }
    return s / (r.x * r.y * r.z);
}
float moved = 0.;                           // cells of air that flux() found the matter of: fewer than d where the way ends at a wall
// What crosses the low face of cell i, open, when d cells of air do.
void flux(int i, float d, out vec4 f0, out vec4 f1) {
    f0 = vec4(0); f1 = vec4(0); moved = 0.; float left = abs(d); if (left <= 1e-5) return;
    int st = d > 0. ? -1 : 1; if (d > 0.) i -= 1;
    Cell c = get(i);
    for (int n = 0; n < 7 && left > 1e-5; n++) {
        float m = abs(c.m), t = min(left, m), fr = t / m; Cell x = get(i + st); vec4 r0 = c.r0, r1 = c.r1;
        bool end = d > 0. ? c.m < 0. : x.m < 0.;            // the far side of this cell is shut
        if (fr < .999) {
            Cell y = get(i - st); vec4 a0 = r0, a1 = r1, b0 = r0, b1 = r1;
            if (!end) { a0 = x.r0; a1 = x.r1; }
            if (d > 0. ? y.m > 0. : c.m > 0.) { b0 = y.r0; b1 = y.r1; }
            r0 += .5 * lean(r0, a0, b0) * (1. - fr); r1 += .5 * lean(r1, a1, b1) * (1. - fr);
        }
        f0 += r0 * t; f1 += r1 * t; left -= t;
        if (end) break;
        i += st; c = x;
    }
    moved = d - sign(d) * left; if (d < 0.) { f0 = -f0; f1 = -f1; }
}
// The same where the way comes out of finer cells: these give what they gave, and no more. A step that has too few parts holds matter to six cells of its own level (d), and the coarser cells beside finer ones
// let go of what those had not brought: a twentieth of a great burst's soot was made so.
void bounded(int i, float d, inout vec4 f0, inout vec4 f1) {
    int st = d > 0. ? -1 : 1, n = d > 0. ? i - 1 : i; float left = abs(d); vec4 h0 = vec4(0), h1 = vec4(0), g0, g1;
    for (; n + st >= -beyond && n + st <= 15 + beyond; n += st) {
        int at = (n + H) * 16 + row, past = at + 16 * st; left -= abs(M[at]); if (left <= 1e-5 || M[d > 0. ? at : past] < 0.) return;      // it ends here or at a wall
        h0 += half0(R[at]); h1 += half1(R[at]); if (held(n, st)) break;             // all of this cell went over
    }
    if (n + st < -beyond || n + st > 15 + beyond) return;
    vec3 r = RAT[br[bi].org.w - 1]; ivec3 q = cellOf(n + st); int kid = finer(q, r); given(kid, d > 0. ? 1 : 0, q, r, g0, g1); float s = sign(d); h0 += vec4(max(s * g0.xyz, 0.), 0); h1 += max(s * g1, 0.);
    f0.xyz = s * min(s * f0.xyz, h0.xyz); f1 = s * min(s * f1, h1); float heat = s * f0.w - h0.w; if (abs(heat) > abs(g0.w)) f0.w = s * h0.w + g0.w;
}
#ifdef SLOW
// What eddies too small for the cells carry over the low face of cell i, from the fuller air to the emptier, as far as the lowest air is mixed (some 1.2 km by day, est.). In proportion to the time, so a cloud widens alike however rarely it is asked; never more than a quarter of a cell;
// d: how many cells of air, or of what falls, go over it already.
void mixed(int i, float d, float over, inout vec4 f0, inout vec4 f1) {
    Cell a = get(i - 1), b = get(i); if (b.m < 0.) return; ivec3 t = base + cellOf(i), e = E; vec2 w = vec2(texelFetch(A, t - e, 0).w, texelFetch(A, t, 0).w); if (min(w.x, w.y) <= 0.) return;
    float y = pos(bi, vec3(cellOf(i))).y - WIND.y, s = min(MIX[br[bi].org.w] * (1. - smoothstep(900., 1500., y)) * LONG / (over * over), .25) * max(1. - abs(d), 0.) * openAt(cellOf(i)) * min(w.x, w.y);
    f0.xyz += s * (a.r0.xyz / w.x - b.r0.xyz / w.y); f1 += s * (a.r1 / w.x - b.r1 / w.y);
}
#endif
vec4 grain(vec4 x, int more, ivec3 c) { return grain(x, uvec3(br[bi].org.xyz * 16 + c + 40000) + uvec3(SEED, SEED * 7, AX + more)); }
// What faint smoke gives over a face in a step is less than the least a half float tells apart (2^-24): rounded plainly it was nothing or twice as much, so in wide cells a small fire's dust stood still, its soot ran ahead, and what a level gave the next was lost.
// Such a number is rounded by chance, one chance for a whole row of cells and a step: so both bricks beside a face have the same, and a cell never gives more over its two faces than it holds, for the two are rounded the same way along the row.
vec4 fair(vec4 x, float by) { return mix(x, floor(x * 16777216. + by) / 16777216., lessThan(abs(x), vec4(6.1e-5))); }
void falling(Cell x) {
    uint f = (x.r0.z > 0. ? 1u : 0u) | (x.r1.y > 0. ? 2u : 0u);
#ifdef SLOW
    if (x.r0.y > 0.) f |= 4u;
#endif
    if (f != 0u) atomicOr(falls, f);
}
void main() {
    int id = int(gl_LocalInvocationIndex), i = id % 17, tile = int(gl_WorkGroupID.x) & 15; row = id / 17; bi = list[OFS + (int(gl_WorkGroupID.x) >> 4)];
    int i1 = (AX + 1) % 3, i2 = (AX + 2) % 3, L = br[bi].org.w; E = ivec3(0); E[AX] = 1; k = DT / CELL[L];
    uvec2 on = live[bi].awake; bool any_ = false; for (int n = 0; n < 4; n++) { ivec3 q = ivec3(0); q[AX] = n; q[i1] = tile & 3; q[i2] = tile >> 2; any_ = any_ || bitOf(on, q.x + 4 * q.y + 16 * q.z); }
    base = br[bi].base.xyz + 1; at0[i1] = (tile & 3) * 4 + (row & 3); at0[i2] = (tile >> 2) * 4 + (row >> 2);
    if (!any_) {                                            // nothing in these rows and nothing on its way there
        if (WIPE == 1 && i < 16) { ivec3 t = base + cellOf(i); imageStore(O, t, vec4(0)); imageStore(O2, t, vec4(0)); }
        return;
    }
    if (id == 0) { far_ = 0u; falls = 0u; }
#ifdef SLOW
    if (id == 0) lays = 0u;
#endif
    barrier();
    ivec3 c = cellOf(i); float d = clamp(texelFetch(U, base + c, 0)[AX] * k[AX], -6., 6.); vec2 fall = AX == 1 ? vec2(LAW.x, LAW.w) * k.y : vec2(0);
    if (i < 16) { Cell x = ownAt(bi, base + c, i == 0 && apart(c - E)); keep(i, x); if (AX == 1) falling(x);
#ifdef SLOW
        if (AX == 1 && (x.m < 0. || free_ < 1.)) atomicOr(lays, 1u);
#endif
    }
    atomicMax(far_, uint(abs(d) * 1000.));
    barrier();
    // rows of cells beyond the brick, as many as the fastest crossing needs with a neighbour for the slope
    beyond = clamp(int(ceil(float(far_) * .00115 + (AX == 1 ? fall.y : 0.))) + 1, 2, H);
    int sd = AX == 0 ? 1 : AX == 1 ? 3 : 9, n0 = br[bi].nb[13 - sd], n1 = br[bi].nb[13 + sd]; bool here = crossed(bi), below = n0 >= 0 && crossed(n0), above = n1 >= 0 && crossed(n1), tangled = here || i == 0 && below || i == 16 && above;
    if (here || below || above) beyond = H;
    beside = L > 0 && (br[bi].kids > 0 || n0 >= 0 && br[n0].kids > 0 || n1 >= 0 && br[n1].kids > 0);
    if (id < 32 * beyond) { int own = row, n = id >> 4; row = id & 15; ivec3 was = at0; at0[i1] = (tile & 3) * 4 + (row & 3); at0[i2] = (tile >> 2) * 4 + (row >> 2);
        n = n < beyond ? -1 - n : 16 + n - beyond; ivec3 h = cellOf(n); int nb = br[bi].nb[13 + (n < 0 ? -1 : 1) * (AX == 0 ? 1 : AX == 1 ? 3 : 9)]; Cell x;
        if (nb >= 0) { h[AX] &= 15; x = ownAt(nb, br[nb].base.xyz + 1 + h, false); } else x = overAt(h); keep(n, x); if (AX == 1) falling(x); row = own; at0 = was; }
    barrier();
    float fine = 0.;
#ifdef SLOW
    if ((falls & 4u) != 0u) fine = fineFall(get(i).r0.y) * LONG / CELL[L].y;      // as fast as what comes from over the face is dense
#endif
    vec3 down = vec3(fall, fine), df = vec3(d) - down; float lies = 0.;              // what falls; share of the low face where it comes to lie on a body
#ifdef SOLID
    lies = 1. - FREE[(i + H) * 16 + row]; df = vec3(d) - down * (1. - lies);
#endif
    if (tangled) { if (falls != 0u) df = vec3(ordered(i, d, fall.x), ordered(i, d, fall.y), fine > 0. ? ordered(i, d, fine) : 0.); d = ordered(i, d, 0.); }
    vec4 f0 = vec4(0), f1 = vec4(0); float air = 0.; int kid = -1, side = 0; ivec3 q = c; vec3 r = vec3(2);
    if (L > 0) {                                            // finer cells on one side of the face: theirs is what passes
        r = RAT[L - 1]; ivec3 low = c - E, high = c; int a = finer(low, r), b = finer(high, r);
        if (a >= 0 && b < 0) { kid = a; side = 1; q = low; } else if (b >= 0 && a < 0) { kid = b; side = 0; q = high; }
    }
    if (kid >= 0) {
        given(kid, side, q, r, f0, f1); if (roofed(bi)) air = airGiven(kid, side, q, r);
    } else if (!(i < 16 ? get(i).m < 0. : shut(c))) {
        flux(i, d, f0, f1); air = moved;
        if (falls != 0u) {                                  // coarse dust and grains take their share of the colour down
            float s = f0.y + f0.z + f1.y; vec4 a0, a1; vec2 own = abs(s) > 1e-9 ? f1.zw / s : vec2(0), colour = vec2(0); bool dust = true;      // its colour goes with the air's
#ifdef SLOW
            float slow = d - df.z;                            // fine dust falls far less than the air goes: as much less, or more, of the same crosses
            if ((falls & 4u) != 0u) {
                if (slow > 0. && (d > slow || d < -4. * slow && slow - d < 1.)) f0.y *= (d - slow) / d;
                else if (slow > 0. && slow < .1 && abs(d) <= 4. * slow) { Cell from = get(df.z > 0. ? i - 1 : i); float all_ = from.r0.y + from.r0.z + from.r1.y; f0.y = df.z * from.r0.y; dust = false; if (all_ > 1e-12) colour = from.r1.zw * f0.y / all_; }      // in still air, a sliver of the one cell
                else { flux(i, df.z, a0, a1); f0.y = a0.y; dust = false; s = a0.y + a0.z + a1.y; if (abs(s) > 1e-9) colour = a1.zw * a0.y / s; }
            }
#endif
            if (dust) colour = own * f0.y;
            for (int n = 0; n < 2; n++) {
                float over = n == 0 ? f0.z : f1.y;
                if ((falls & uint(1 + n)) != 0u) { flux(i, df[n], a0, a1); over = n == 0 ? a0.z : a1.y; s = a0.y + a0.z + a1.y; if (n == 0) f0.z = over; else f1.y = over; if (abs(s) > 1e-9) colour += a1.zw * over / s; }
                else colour += own * over;
            }
            f1.zw = colour;
        }
        if (beside) bounded(i, d, f0, f1);
#ifdef SLOW
        if (MIX[L] > 0.) mixed(i, max(abs(d), max(abs(df.x), abs(df.y))), CELL[L][AX], f0, f1);
#endif
    }
    ivec3 line = br[bi].org.xyz * 16 + c + 40000; line[AX] = L; float by = rnd(uvec3(line) + uvec3(SEED, SEED * 7, AX + 6)); uvec4 f = pack(fair(f0, by), fair(f1, by)); F[id] = f; G[id] = air; if (i == 0 || i == 16) edge[edgeAt(bi, i >> 4, c)] = f;
    barrier();
#ifdef SLOW
    vec4 gone = vec4(0);
#endif
    if (i < 16) {
        if (texelFetch(A, base + c, 0).w <= 0. || !bitOf(on, blockOf(c))) { imageStore(O, base + c, vec4(0)); imageStore(O2, base + c, vec4(0)); }
        else {
            float m = M[(i + H) * 16 + row]; uvec4 own = R[(i + H) * 16 + row]; vec4 q1 = half0(own) + half0(F[id]) - half0(F[id + 1]), q2 = half1(own) + half1(F[id]) - half1(F[id + 1]);
            q1.xyz = max(q1.xyz, 0.); q2 = max(q2, 0.); if (m < 0.) lies = 1.;
            if (AX == 1 && lies > 0.) {                            // on the ground what falls and what the air lays down leaves it
                float s = q1.y + q1.z + q2.y;
#ifdef SLOW
                float h = CELL[L].y; vec2 was = q1.xy; q1.xy *= vec2(exp(-LAID.y / h * LONG * lies), fineLeft(q1.y, h, LONG * lies)); gone.xy = was - q1.xy;
#endif
                if (falls != 0u) { q1.z *= exp(-fall.x * lies); q2.y *= exp(-fall.y * lies); if (s > 1e-9) q2.zw *= max((q1.y + q1.z + q2.y) / s, 0.); }
            }
            // Warmth belongs to the air: it is the heat an axis brought over the air it brought, so evenly warm air stays so in a cell of any shape and no cell gets warmer than what comes into it. The next axis counts the air by its speeds alone; but air that parts by more than
            // a cell in a part is held back (ordered), a half closed cell, as over a slab, has twice the speed through its half open sides, and one that gives way (parted.csh) has more come in than go. Each kept the heat of other air: at the foot of a draught a cell had five
            // times the heat of all round it, and in a shut cavity with rubble on its floor that stirred the air for ever, at 100 m/s and more, from the third second on after it had come to rest.
            if (roofed(bi)) {
                float was = abs(m), now_ = was + G[id] - G[id + 1]; q1.w = now_ > .05 ? q1.w / now_ : half0(own).w / was;
                // as the next axis counts it (ownAt); after the last it is that of one cell of air
                if (DONE.x + DONE.y + DONE.z < 2) { ivec3 t = base + c; vec4 u0 = texelFetch(U, t, 0); float next = 1. + u0.w * DT; for (int a = 0; a < 3; a++) if (DONE[a] == 1 || a == AX) { ivec3 e = ivec3(0); e[a] = 1; next -= (texelFetch(U, t + e, 0)[a] - u0[a]) * k[a]; } q1.w *= max(next, .05); }
            }
            if (DONE.x + DONE.y + DONE.z == 2) {
                q1.w -= DT * LAW.y * .5 * (texelFetch(U, base + c, 0).y + texelFetch(U, base + c + ivec3(0, 1, 0), 0).y);
                q1.w *= exp(-DT * LAW.z * abs(q1.w));
#ifdef SLOW
                if (AX == 1 && br[bi].thin > 0) { float left = exp(-LONG / LAID.z * float(br[bi].thin) / STEPS); gone.zw = q1.xy * (1. - left); q1.xyz *= left; q2 *= left; }
#endif
            }
#ifdef SLOW
            if (finer(bi, c)) gone = vec4(0);                      // counted there
#endif
            imageStore(O, base + c, grain(q1, 0, c)); imageStore(O2, base + c, grain(q2, 3, c));
        }
    }
#ifdef SLOW
    if (AX != 1 || lays == 0u && br[bi].thin == 0) return;     // nothing leaves here; the whole group knows it
    barrier();                                              // the others have read what is written over now
    F[id] = floatBitsToUint(gone); barrier();
    if (i == 0) { vec4 s = vec4(0); for (int n = 0; n < 16; n++) s += uintBitsToFloat(F[id + n]); F[id] = floatBitsToUint(s); }
    barrier();
    uvec3 at = uvec3(SEED * 31, gl_WorkGroupID.x, AX); float v = CELL[L].x * CELL[L].y * CELL[L].z;
    if (id == 0) { vec4 s = vec4(0); for (int n = 0; n < 272; n += 17) s += uintBitsToFloat(F[n]); tell(2, s.x * v, at); tell(4, s.z * v, at + 1u); tell(8, s.y * v, at + 3u); tell(10, s.w * v, at + 4u); }
#endif
}
