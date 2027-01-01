#version 430 core
// Matter engine: bricks of 16^3 cells with an apron of one cell in a shared atlas; levels nested two to one.
// Cell c of a brick lies at (org.xyz * 16 + c) * CELL[level] in engine space (metres).
const int B = 16;
struct Brick {
    ivec4 org;      // brick coordinates in its level, level
    ivec4 base;     // atlas texel of the apron corner, flags
    int par, poct;  // parent brick, octant in it (bits x y z)
    int kids, grain;  // number of children; sixteenths of the way from its own look to the parent's (Brick.grain)
    int child[8];
    int nb[27];     // neighbours of the same level, -1 where none
    int thin;       // how fast its matter passes into the world's haze (Leaving.pace)
};
layout(std430, binding = 0) readonly buffer Bricks { Brick br[]; };
layout(std430, binding = 1) readonly buffer Lists { int list[]; };
uniform int OFS;
const int LEVELS = 11;      // MatterGrid.LEVELS
uniform int TOP;            // the coarsest level in use
uniform vec3 CELL[LEVELS];
uniform vec3 RAT[LEVELS];   // parent cell over own cell
uniform vec3 SZ;            // atlas size in texels
uniform float DT;
uniform vec4 WIND;          // xz wind at height w, y ground height
uniform vec4 GUST[12], SWAY[12];    // eddies of the wind (Gusts): wave number and phase; motion m/s and turn rad/s
// The eddies cells of h metres can hold, and with them how fast they change where the wind carries them.
vec3 gust(vec3 p, float h, out vec3 change) {
    vec3 v = vec3(0); change = v;
    for (int i = 0; i < 12; i++) {
        float n = length(GUST[i].xyz), w = clamp(1.5708 / (n * h) - 1., 0., 1.); if (w <= 0.) break;      // from four cells a wave to eight; the long ones come first
        float t = dot(GUST[i].xyz, p) + GUST[i].w; v += SWAY[i].xyz * w * sin(t); change += SWAY[i].xyz * w * SWAY[i].w * cos(t);
    }
    return v;
}
// The wind's profile (WindProfile): a power of the height in the lowest EVEN metres, even above; mixed up to STIRRED, where all have the mean.
const float EVEN = 100.;
uniform float STIRRED;
float below(float y) { return y < EVEN ? pow(y, 1.15) / 1.15 : pow(EVEN, 1.15) / 1.15 + (y - EVEN) * pow(EVEN, .15); }
float through(float y, float mixed) { return y <= 0. ? 0. : y < mixed ? y / mixed * below(mixed) : below(y); }
// The mean wind of a cell with its middle at p, h.y high, over its part above the ground: so a coarse cell has just the mean of the finer ones in it, and no edge between levels
// makes a draught. Asked in one point a cell cut by the ground had half its wind, and the finer ones born of it far too much.
vec3 mean(vec3 p, vec3 h, float mixed) {
    float y = p.y - WIND.y, b = max(y + .5 * h.y, .5), a = clamp(y - .5 * h.y, 0., b - .1), m;
    if (a >= max(EVEN, mixed)) m = pow(EVEN, .15);
    else if (b <= mixed) m = below(mixed) / mixed;
    else if (a >= mixed && b <= EVEN && y > 8. * h.y) m = pow(y, .15);     // the two are alike there and their difference is lost in the rounding
    else m = (through(b, mixed) - through(a, mixed)) / (b - a);
    return vec3(WIND.x, 0., WIND.z) * m / pow(WIND.w, .15);
}
vec3 mean(vec3 p, vec3 h) { return mean(p, h, STIRRED); }
// The world's wind at p for cells of h metres.
vec3 wind(vec3 p, vec3 h) { vec3 change; return mean(p, h) + gust(p, h.x, change); }
// Some air of the brick has a shut face over it (Brick.under): it may have no way out.
// Flags of a brick (Brick.flags): 1 walls, 2 a body, 4 air under a shut face, 8 the brick over it has not heard of blocks that changed here, 16 nor had it as the pressure was solved last. Whoever asks for one leaves the others out.
bool walled(int b) { return (br[b].base.w & 3) != 0; }
bool roofed(int b) { return (br[b].base.w & 4) != 0; }
bool unheard(int b) { return (br[b].base.w & 8) != 0; }
bool alone(int b) { return (br[b].base.w & 16) != 0; }
ivec3 oct(int o) { return ivec3(o & 1, (o >> 1) & 1, o >> 2); }
int nbi(ivec3 o) { return o.x + 1 + 3 * (o.y + 1) + 9 * (o.z + 1); }
ivec3 tex(int b, ivec3 c) { return br[b].base.xyz + 1 + c; }
vec3 pos(int b, vec3 c) { return (vec3(br[b].org.xyz) * 16. + c) * CELL[br[b].org.w]; }
// Moves (b, c) into the brick that holds the cell; false where the level has none.
bool find(inout int b, inout ivec3 c) {
    ivec3 o = c >> 4;
    if (o == ivec3(0)) return true;
    int n = br[b].nb[nbi(clamp(o, -1, 1))];
    if (n < 0) return false;
    b = n; c -= o * 16;
    return true;
}
// Whether finer bricks hold the place of brick b's cell c: what is there is their mean, and they give and take themselves.
bool finer(int b, ivec3 c) { int L = br[b].org.w; if (L == 0) return false; ivec3 o = c >> 3; if (RAT[L - 1].y < 1.5) o.y = 0; return br[b].child[o.x + 2 * o.y + 4 * o.z] >= 0; }
// Cell of the parent level that holds cell c (which may lie outside the brick).
ivec3 up(int b, ivec3 c) { return ivec3(floor((vec3(c + oct(br[b].poct) * 16) + .5) / RAT[br[b].org.w])); }
vec3 upf(int b, vec3 p) { return (p + vec3(oct(br[b].poct) * 16)) / RAT[br[b].org.w]; }
// Moves (b, p) to the finest brick at or above b's level that holds the point; false in untouched air.
bool locate(inout int b, inout vec3 p) {
    for (int k = 0; k <= LEVELS; k++) {
        ivec3 o = ivec3(floor(p / 16.));
        if (o == ivec3(0)) return true;
        int n = br[b].nb[nbi(clamp(o, -1, 1))];
        if (n >= 0 && all(lessThanEqual(abs(o), ivec3(1)))) { b = n; p -= vec3(o) * 16.; return true; }
        n = br[b].par;
        if (n < 0) return false;
        p = upf(b, p); b = n;
    }
    return false;
}
float rnd(uvec3 v) {
    v = v * 1664525u + 1013904223u; v.x += v.y * v.z; v.y += v.z * v.x; v.z += v.x * v.y; v ^= v >> 16u;
    v.x += v.y * v.z;
    return float(v.x & 0xffffu) / 65536.;
}
// Stochastic rounding to half floats: plain rounding loses matter, or makes it. What is one already stays, so a copy is the same number. at: another number each time.
// And never more than one holds: a card makes infinity of it, the next step no number, and that went from cell to cell through pressure and air until the engine began anew. (The CPU renderer stops at the most by itself.) What is no number stays one, or the log would not tell of it.
const float MOST_HALF = 65504.;
vec4 most(vec4 r) { return mix(r, clamp(r, -MOST_HALF, MOST_HALF), greaterThan(abs(r), vec4(MOST_HALF))); }
vec4 grain(vec4 x, uvec3 at) { vec4 e = exp2(floor(log2(max(abs(x), vec4(6.2e-5)))) - 10.), f = x / e, i = floor(f); return most((i + vec4(greaterThan(f - i, vec4(rnd(at))))) * e); }
uniform int TICK;     // another each step: what comes to rest would be rounded the same way for ever
// More of it comes to texel t.
vec4 grown(vec4 was, vec4 more, ivec3 t) { return grain(was + more, uvec3(t) + uvec3(TICK, TICK * 7, 0) + floatBitsToUint(vec3(was.x + more.x + more.y, was.y + more.z + more.w, was.z + was.w))); }
// Velocity on its way to half floats at texel t. How it is rounded there is the driver's own affair; toward nothing (llvmpipe),
// every pass takes a little of all motion: 3 % of the wind a second.
vec4 unrounded(vec4 u, ivec3 t) { return grain(u, uvec3(t) + uvec3(TICK, TICK * 7, 0) + floatBitsToUint(vec3(u.x + u.y, u.y + u.z, u.z + u.w))); }
