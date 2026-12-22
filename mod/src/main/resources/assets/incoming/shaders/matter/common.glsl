#version 430 core
// Matter engine: bricks of 16^3 cells with an apron of one cell in a shared atlas; levels nested two to one.
// Cell c of a brick lies at (org.xyz * 16 + c) * CELL[level] in engine space (metres).
const int B = 16;
struct Brick {
    ivec4 org;      // brick coordinates in its level, level
    ivec4 base;     // atlas texel of the apron corner, flags
    int par, poct;  // parent brick, octant in it (bits x y z)
    int kids, age;  // number of children
    int child[8];
    int nb[27];     // neighbours of the same level, -1 where none
    int pad;
};
layout(std430, binding = 0) readonly buffer Bricks { Brick br[]; };
layout(std430, binding = 1) readonly buffer Lists { int list[]; };
uniform int OFS;
uniform vec3 CELL[8];
uniform vec3 RAT[8];        // parent cell over own cell
uniform vec3 SZ;            // atlas size in texels
uniform float DT;
uniform vec4 WIND;          // xz wind at height w, y ground height
vec3 wind(vec3 p) { return vec3(WIND.x, 0., WIND.z) * pow(clamp(p.y - WIND.y, .5, 1e4) / WIND.w, .15); }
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
// Cell of the parent level that holds cell c (which may lie outside the brick).
ivec3 up(int b, ivec3 c) { return ivec3(floor((vec3(c + oct(br[b].poct) * 16) + .5) / RAT[br[b].org.w])); }
vec3 upf(int b, vec3 p) { return (p + vec3(oct(br[b].poct) * 16)) / RAT[br[b].org.w]; }
// Moves (b, p) to the finest brick at or above b's level that holds the point; false in untouched air.
bool locate(inout int b, inout vec3 p) {
    for (int k = 0; k < 9; k++) {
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
