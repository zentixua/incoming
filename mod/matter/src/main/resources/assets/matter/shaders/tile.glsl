// Where in a view matter is, by tiles of 16 pixels of the half-resolution picture (tiles.csh, march.csh). MAY: rays through the tile pass bricks that hold some; MAY_WAS: they did last
// frame. MET: a ray met enough to be seen. NEAR: one of the tile or of those beside did; NEAR_WAS, NEAR_OLD: last frame, the one before.
// AGREE, DIFFER: whether the rays of the tile end in dense matter close by and agree (wide.csh); from RESTS up: for how many frames they all did, 4 at most.
const uint MAY = 1u, MAY_WAS = 2u, MET = 4u, NEAR = 8u, NEAR_WAS = 16u, NEAR_OLD = 32u, AGREE = 64u, DIFFER = 128u, RESTS = 256u;
#ifndef TILE
#define TILE readonly
#endif
layout(std430, binding = 3) TILE buffer Tiles { uint tile[]; };
uniform ivec2 HALVED;                                       // size of the half-resolution picture
ivec2 tilesOf(int k) { return ((HALVED + 15) / 16 + (1 << k) - 1) >> k; }      // of level k, each tile two by two of the one before
int tileAt(ivec2 q) { ivec2 n = tilesOf(0), t = clamp(q >> 4, ivec2(0), n - 1); return t.x + t.y * n.x; }
uint tileOf(ivec2 q) { return tile[tileAt(q)]; }
