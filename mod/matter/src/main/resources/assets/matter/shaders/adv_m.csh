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
// each axis divides by the air left in the cell by the axes before it, so even matter stays even. What falls is carried by the air's
// speed less its own fall, so it too is never less than nothing.
// A group takes 16 rows of a brick along AX: it reads each cell once, makes each flux once, and only then sums. Levels go from the
// finest up: a brick at the edge of its level leaves its fluxes in EDGE, and the coarser cell beyond takes those, so nothing is lost or
// made there.
// The card pays for texels, for the length of the program and for the registers it holds: a texel is read once and kept, what is long (a flux) stands in one place, in a loop.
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
const int H = 8, N = 16 + 2 * H;            // cells beyond the brick a flux may come from: seven it crosses and one for the slope, never more
// Shared memory is kept small: a card runs only as many groups at once as fit into it.
shared uvec4 R[N * 16];                     // matter of a cell as the volumes hold it: soot, fine, coarse, heat, mist, grains, red, blue
shared float M[N * 16];                     // its air; below zero: the cell's low face is shut
shared uvec4 F[272];                        // the same through the low face of a cell, positive upward: rounded, but one number for both its sides.
                                            // Until the fluxes are there: of every cell read the cells of air that cross its low face, positive upward, and the share of that face no body takes (way, free)
shared uint far_, falls;                    // fastest crossing, thousandths of a cell; what falls: 1 coarse dust, 2 grains, 4 fine dust
shared uint full, more;                     // the rows with any soot, dust or heat, a bit each, and from bit 16 with any mist, grains or colour; over 0: a flux comes from farther than was read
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
// Beyond the side of the level the coarser cell holds another body of air than a room apart does: nothing passes there. air: of the cell at the side.
bool apart(float air) { return (int(air * 255. + .5) & 1) == 0; }
uvec4 pack(vec4 a, vec4 b) { return uvec4(packHalf2x16(a.xy), packHalf2x16(a.zw), packHalf2x16(b.xy), packHalf2x16(b.zw)); }
vec4 half0(uvec4 v) { return vec4(unpackHalf2x16(v.x), unpackHalf2x16(v.y)); }
vec4 half1(uvec4 v) { return vec4(unpackHalf2x16(v.z), unpackHalf2x16(v.w)); }
struct Cell { vec4 r0, r1; float m; };      // matter by the cell's air
float cross_ = 0., free_ = 1., air_ = 0.;      // of the cell read last: speed at its low face and the share of that no body takes, its air
// A cell just read has its matter as the volumes hold it, not by its air.
// A cell that a brick of this level holds, at texel t, with the velocity there: everything it needs lies in that brick and its apron. A block asleep is empty: only its air is asked.
Cell ownAt(int b, ivec3 t, vec4 u0, bool side, bool full_) {
    float m = 1. + u0.w * DT;                               // with the gas born in the cell
    if (DONE.x == 1) m -= (texelFetch(U, t + ivec3(1, 0, 0), 0).x - u0.x) * k.x;
    if (DONE.y == 1) m -= (texelFetch(U, t + ivec3(0, 1, 0), 0).y - u0.y) * k.y;
    if (DONE.z == 1) m -= (texelFetch(U, t + ivec3(0, 0, 1), 0).z - u0.z) * k.z;
    vec4 a = texelFetch(A, t, 0), w = whole(b, t, a); cross_ = u0[AX]; free_ = airy(b, a, w)[AX]; air_ = a.w; m = max(m, .05);
    Cell c = Cell(vec4(0), vec4(0), side || w[AX] <= 0. ? -m : m); if (full_) { c.r0 = texelFetch(S, t, 0); c.r1 = texelFetch(S2, t, 0); } return c;
}
// A cell past the side where this level ends: the parent level's, found once for all it is asked; where that ends too each cell is looked for by itself.
Cell overAt(ivec3 q) {
    int b = br[bi].par, own = b; bool near = q[AX] == -1 || q[AX] == 16, known = b >= 0; ivec3 p = q, n = q, t = ivec3(0), v = t;      // the first row's velocities are in the apron
    if (known) { p = up(bi, q); n = p; known = find(b, n); own = b; }
    if (!known) { own = bi; n = q; place(own, n); }
    if (own >= 0) t = tex(own, n); v = near ? base + q : t; bool any_ = near || own >= 0; int air = near ? bi : own;
    vec4 u0 = any_ ? texelFetch(U, v, 0) : vec4(wind(pos(bi, vec3(q) + .5), CELL[br[bi].org.w]), 0); float m = 1. + u0.w * DT;
    for (int a = 0; a < 3; a++) if (DONE[a] == 1) {
        ivec3 e = ivec3(0), at = q; e[a] = 1; at += e; vec4 u1;
        if (near) u1 = texelFetch(U, v + e, 0);
        else if (known) u1 = texelFetch(U, v + up(bi, at) - p, 0);
        else { int d = bi; ivec3 r = at; place(d, r); u1 = d < 0 ? vec4(wind(pos(bi, vec3(at) + .5), CELL[br[bi].org.w]), 0) : texelFetch(U, tex(d, r), 0); }
        m -= (u1[a] - u0[a]) * k[a];
    }
    vec4 a = any_ ? texelFetch(A, v, 0) : vec4(1), w = any_ ? whole(air, v, a) : a; cross_ = u0[AX]; free_ = known ? airy(air, a, w)[AX] : 1.; m = max(m, .05);
    Cell c = Cell(vec4(0), vec4(0), w[AX] <= 0. || q[AX] == 16 && apart(a.w) ? -m : m); if (own >= 0) { c.r0 = texelFetch(S, t, 0); c.r1 = texelFetch(S2, t, 0); } return c;
}
int row = 0, beyond = H; ivec3 at0 = ivec3(0);
ivec3 cellOf(int i) { ivec3 q = at0; q[AX] = i; return q; }
// Round a body, in a room without an outlet or where a source pushes hard the air of one axis may part or close by more than a cell within a step: the ways of
// the matter through faces side by side would cross and a cell give more than it holds, so matter would be made. The place each face's matter comes from is put
// back in order, half from the faces below it and half from those above, by the same rule whichever brick asks. In order already, nothing changes.
float way(int i) { int n = (i + H) * 16 + row; return uintBitsToFloat(F[n >> 1][(n & 1) * 2]); }
#ifdef SOLID
float free(int i) { int n = (i + H) * 16 + row; return uintBitsToFloat(F[n >> 1][(n & 1) * 2 + 1]); }
#else
#define free(i) 1.
#endif
float ordered(int f, float d, float fall) {         // of what falls so many cells a step, 0: of the air
    d -= fall * free(f); float lo = -d, hi = -d, s = 0.; const int FAR = 6;
    for (int n = 1; n <= FAR; n++) { int i = f - n; s += abs(M[(i + H) * 16 + row]); lo = max(lo, -s - way(i) + fall * free(i)); }
    s = 0.; for (int n = 1; n <= FAR; n++) { int i = f + n; s += abs(M[(i - 1 + H) * 16 + row]); hi = min(hi, s - way(i) + fall * free(i)); }
    return -.5 * (lo + hi);
}
bool tangled = false, ways = false;
void keep(int i, Cell c) {
    int n = (i + H) * 16 + row; uvec4 r = pack(c.r0, c.r1); R[n] = r; M[n] = c.m; uint any_ = ((r.x | r.y) != 0u ? 1u : 0u) | ((r.z | r.w) != 0u ? 1u << 16 : 0u); if (any_ != 0u) atomicOr(full, any_ << row);
    if (ways) {                                             // halves by name: the other one is another call's, and by a number a compiler might write the whole
        uvec2 g = floatBitsToUint(vec2(c.m < 0. ? 0. : clamp(cross_ * k[AX], -6., 6.), free_)); if ((n & 1) == 0) F[n >> 1].xy = g; else F[n >> 1].zw = g;
    }
}
float airOf(int i) { return M[(i + H) * 16 + row]; }
vec4 matterOf(int i, int k) { int n = (i + H) * 16 + row; return vec4(unpackHalf2x16(R[n][2 * k]), unpackHalf2x16(R[n][2 * k + 1])); }
Cell get(int i) { float m = airOf(i), v = 1. / abs(m); return Cell(matterOf(i, 0) * v, matterOf(i, 1) * v, m); }
// Whether what crosses the low face of cell i, d cells of air, comes from cells that were read, with the one behind them.
bool reaches(int i, float d) {
    float left = abs(d); int st = d > 0. ? -1 : 1; if (d > 0.) i -= 1;
    for (int n = 0; n < 7 && left > 1e-5; n++) {
        if (i + st < -beyond || i + st > 15 + beyond) return false;
        float m = M[(i + H) * 16 + row], next = M[(i + st + H) * 16 + row]; left -= min(left, abs(m)); if (d > 0. ? m < 0. : next < 0.) break; i += st;
    }
    return true;
}
vec4 lean(vec4 r, vec4 a, vec4 b) {
    vec4 x = r - a, y = b - r, z = x + y;
    return mix(vec4(0), 2. * x * y / (z + vec4(equal(z, vec4(0)))), greaterThan(x * y, vec4(0)));
}
// What crosses the low face of cell i, open, when d cells of air do.
void flux(int i, float d, out vec4 f0, out vec4 f1) {
    f0 = vec4(0); f1 = vec4(0); float left = abs(d); if (left <= 1e-5) return;
    int st = d > 0. ? -1 : 1, kinds = (full >> (16 + row) & 1u) != 0u ? 2 : 1; if (d > 0.) i -= 1;
    for (int n = 0; n < 7 && left > 1e-5; n++) {
        float mc = airOf(i), mx = airOf(i + st), my = airOf(i - st), m = abs(mc), t = min(left, m), fr = t / m;
        bool end = d > 0. ? mc < 0. : mx < 0., open = d > 0. ? my > 0. : mc > 0.;            // the far side of this cell is shut; its near one is not
        for (int k = 0; k < kinds; k++) {                   // one half of the eight after the other: half the registers, and the second only where there is any
            vec4 r = matterOf(i, k) * (1. / m);
            if (fr < .999) { vec4 a = r, b = r; if (!end) a = matterOf(i + st, k) * (1. / abs(mx)); if (open) b = matterOf(i - st, k) * (1. / abs(my)); r += .5 * lean(r, a, b) * (1. - fr); }
            if (k == 0) f0 += r * t; else f1 += r * t;
        }
        left -= t; if (end) break; i += st;
    }
    if (d < 0.) { f0 = -f0; f1 = -f1; }
}
#ifdef SLOW
// What eddies too small for the cells carry over the low face of cell i, from the fuller air to the emptier, as far as the lowest air is mixed (some 1.2 km by day, est.). In proportion to the time, so a cloud widens alike however rarely it is asked; never more than a quarter of a cell;
// d: how many cells of air, or of what falls, go over it already.
void mixed(int i, float d, float over, inout vec4 f0, inout vec4 f1) {
    Cell a = get(i - 1), b = get(i); if (b.m < 0.) return; ivec3 t = base + cellOf(i), e = E; vec4 open = texelFetch(A, t, 0); vec2 w = vec2(texelFetch(A, t - e, 0).w, open.w); if (min(w.x, w.y) <= 0.) return;
    float y = pos(bi, vec3(cellOf(i))).y - WIND.y, s = min(MIX[br[bi].org.w] * (1. - smoothstep(900., 1500., y)) * LONG / (over * over), .25) * max(1. - abs(d), 0.) * whole(bi, t, open)[AX] * min(w.x, w.y);
    f0.xyz += s * (a.r0.xyz / w.x - b.r0.xyz / w.y); f1 += s * (a.r1 / w.x - b.r1 / w.y);
}
#endif
// The finer brick that holds cell q of this brick or of a neighbour, -1 where none does.
int finer(inout ivec3 q, vec3 r) { int b = bi; if (!find(b, q)) return -1; q *= ivec3(r); ivec3 o = q >> 4; q &= 15; return br[b].child[o.x + 2 * o.y + 4 * o.z]; }
int edgeAt(int b, int side, ivec3 q) { return (b * 2 + side) * 256 + q[(AX + 1) % 3] + 16 * q[(AX + 2) % 3]; }
// Whether the rows through cell q of brick b were taken in this pass.
bool rowAwake(int b, ivec3 q) { uvec2 m = live[b].awake; q[AX] = 0; ivec3 e = E * 4; bool r = false; for (int n = 0; n < 4; n++) r = r || bitOf(m, blockOf(q + n * e)); return r; }
vec4 grain(vec4 x, int more, ivec3 c) { return grain(x, uvec3(br[bi].org.xyz * 16 + c + 40000) + uvec3(SEED, SEED * 7, AX + more)); }
void falling(Cell x) {
    uint f = (x.r0.z > 0. ? 1u : 0u) | (x.r1.y > 0. ? 2u : 0u);
#ifdef SLOW
    if (x.r0.y > 0.) f |= 4u;
#endif
    if (f != 0u) atomicOr(falls, f);
}
// Reads the cell that falls to call id of the rows beyond the brick, from the one after so many to so many on either side.
void outer(int id, int from, int to) {
    int own = row, n = id >> 4, many = to - from, i1 = (AX + 1) % 3, i2 = (AX + 2) % 3, sd = AX == 0 ? 1 : AX == 1 ? 3 : 9; ivec3 was = at0; row = id & 15;
    at0[i1] = (at0[i1] & 12) + (row & 3); at0[i2] = (at0[i2] & 12) + (row >> 2); n = n < many ? -1 - from - n : 16 + from + n - many;
    ivec3 h = cellOf(n); int nb = br[bi].nb[13 + (n < 0 ? -sd : sd)]; Cell x;
    if (nb >= 0) { h[AX] &= 15; ivec3 t = br[nb].base.xyz + 1 + h; x = ownAt(nb, t, texelFetch(U, t, 0), false, bitOf(live[nb].awake, blockOf(h))); } else x = overAt(h);
    keep(n, x); if (AX == 1) falling(x); row = own; at0 = was;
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
    if (id == 0) { far_ = 0u; falls = 0u; full = 0u; more = 0u; }
#ifdef SLOW
    if (id == 0) lays = 0u;
#endif
    barrier();
    int sd = AX == 0 ? 1 : AX == 1 ? 3 : 9, n0 = br[bi].nb[13 - sd], n1 = br[bi].nb[13 + sd]; bool here = crossed(bi), below = n0 >= 0 && crossed(n0), above = n1 >= 0 && crossed(n1);
    tangled = here || i == 0 && below || i == 16 && above; ways = here || below || above;
#ifdef SOLID
    ways = true;
#endif
    ivec3 c = cellOf(i); vec4 u0 = texelFetch(U, base + c, 0); float d = clamp(u0[AX] * k[AX], -6., 6.), rise = u0.y, air = 0.; vec2 fall = AX == 1 ? vec2(LAW.x, LAW.w) * k.y : vec2(0); bool awake = i < 16 && bitOf(on, blockOf(c));
    if (i < 16) { Cell x = ownAt(bi, base + c, u0, i == 0 && n0 < 0 && apart(texelFetch(A, base + c - E, 0).w), awake); air = air_; keep(i, x); if (AX == 1) falling(x);
#ifdef SLOW
        if (AX == 1 && (x.m < 0. || free_ < 1.)) atomicOr(lays, 1u);
#endif
    }
    atomicMax(far_, uint(abs(d) * 1000.));
    barrier();
    // rows of cells beyond the brick, as many as the fastest crossing needs with a neighbour for the slope; where the air parts so much that it is not enough, all of them
    beyond = here || below || above ? H : clamp(int(ceil(float(far_) * .00115 + (AX == 1 ? fall.y : 0.))) + 1, 2, H);
    float fine = 0., lies = 0.; vec3 df = vec3(d);          // share of the low face where what falls comes to lie on a body; the ways of what falls
    if (id < 32 * beyond) outer(id, 0, beyond);
    barrier();
#ifdef SLOW
    if ((falls & 4u) != 0u) fine = fineFall(get(i).r0.y) * LONG / CELL[L].y;      // as fast as what comes from over the face is dense
#endif
#ifdef SOLID
    lies = 1. - free(i);
#endif
    df = vec3(d) - vec3(fall, fine) * (1. - lies);
    if (beyond < H) {
        float most = max(d, max(df.x, max(df.y, df.z))), least = min(d, min(df.x, min(df.y, df.z))); if (!reaches(i, most) || !reaches(i, least)) atomicOr(more, 1u);
        barrier(); if (more != 0u) {
            if (id < 32 * (H - beyond)) outer(id, beyond, H); barrier();
#ifdef SLOW
            if ((falls & 4u) != 0u) { fine = fineFall(get(i).r0.y) * LONG / CELL[L].y; df.z = d - fine * (1. - lies); }      // the first of it may lie that far off
#endif
        }
    }
    if (tangled) {
        float raw = d; for (int n = 0; n < 4; n++) {        // the air first, then coarse dust, grains, fine dust
            if (n > 0 && falls == 0u) break; if (n == 3 && !(fine > 0.)) { df.z = 0.; break; }
            float v = ordered(i, raw, n == 0 ? 0. : n == 3 ? fine : fall[n - 1]); if (n == 0) d = v; else df[n - 1] = v;
        }
    }
    if (ways) barrier();                                    // the ways lie where the fluxes come
    bool shutEnd = false; if (i == 16) { vec4 a = texelFetch(A, base + c, 0); shutEnd = whole(bi, base + c, a)[AX] <= 0. || n1 < 0 && apart(a.w); }
    vec4 f0 = vec4(0), f1 = vec4(0); int kid = -1, side = 0; ivec3 q = c; vec3 r = vec3(2);
    if (L > 0) {                                            // finer cells on one side of the face: theirs is what passes
        r = RAT[L - 1]; ivec3 low = c - E, high = c; int a = finer(low, r), b = finer(high, r);
        if (a >= 0 && b < 0) { kid = a; side = 1; q = low; } else if (b >= 0 && a < 0) { kid = b; side = 0; q = high; }
    }
    if (kid >= 0) {
        for (int x = 0; x < int(r[i1]); x++) for (int y = 0; y < int(r[i2]); y++) {
            ivec3 g = q; g[i1] += x; g[i2] += y; if (!rowAwake(kid, g)) continue; uvec4 e = edge[edgeAt(kid, side, g)];
            f0 += half0(e); f1 += half1(e);
        }
        float v = 1. / (r.x * r.y * r.z); f0 *= v; f1 *= v;
    } else if ((full >> row & 0x10001u) != 0u && !(i < 16 ? M[(i + H) * 16 + row] < 0. : shutEnd)) {
        // the air's own flux, then what falls: coarse dust and grains take their share of the colour down
        float s = 0.; vec2 own = vec2(0), colour = vec2(0);
        for (int n = 0; n < 4; n++) {
            float v = d; if (n > 1) v = df[n - 2];
            if (n == 1) {
#ifdef SLOW
                if ((falls & 4u) != 0u) {                       // fine dust falls far less than the air goes: as much less, or more, of the same crosses
                    float slow = d - df.z; bool dust = slow > 0. && (d > slow || d < -4. * slow && slow - d < 1.); v = df.z;
                    if (dust) { f0.y *= (d - slow) / d; colour = own * f0.y; continue; }
                    if (slow > 0. && slow < .1 && abs(d) <= 4. * slow) {      // in still air, a sliver of the one cell
                        Cell from = get(df.z > 0. ? i - 1 : i); float all_ = from.r0.y + from.r0.z + from.r1.y; f0.y = df.z * from.r0.y; if (all_ > 1e-12) colour = from.r1.zw * f0.y / all_; continue;
                    }
                } else
#endif
                { colour = own * f0.y; continue; }
            }
            if (n > 1 && (falls & uint(n - 1)) == 0u) { colour += own * (n == 2 ? f0.z : f1.y); continue; }
            vec4 a0, a1; flux(i, v, a0, a1); s = a0.y + a0.z + a1.y;
            if (n == 0) { f0 = a0; f1 = a1; if (falls == 0u) break; if (abs(s) > 1e-9) own = f1.zw / s; continue; }
            float over = n == 1 ? a0.y : n == 2 ? a0.z : a1.y; if (n == 1) f0.y = over; else if (n == 2) f0.z = over; else f1.y = over;
            if (abs(s) > 1e-9) colour += a1.zw * over / s;
        }
        if (falls != 0u) f1.zw = colour;
#ifdef SLOW
        if (MIX[L] > 0.) mixed(i, max(abs(d), max(abs(df.x), abs(df.y))), CELL[L][AX], f0, f1);
#endif
    }
    uvec4 f = pack(f0, f1); F[id] = f; if (i == 0 || i == 16) edge[edgeAt(bi, i >> 4, c)] = f;
    barrier();
#ifdef SLOW
    vec4 gone = vec4(0);
#endif
    if (i < 16) {
        if (!awake) { if (WIPE == 1) { imageStore(O, base + c, vec4(0)); imageStore(O2, base + c, vec4(0)); } }        // empty in the other copy as well
        else if (air <= 0.) { imageStore(O, base + c, vec4(0)); imageStore(O2, base + c, vec4(0)); }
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
            if (DONE.x + DONE.y + DONE.z == 2) {
                q1.w -= DT * LAW.y * .5 * (rise + texelFetch(U, base + c + ivec3(0, 1, 0), 0).y);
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
