// World to brick for the picture: finest level first.
layout(binding = 4) uniform usampler3D PAGE;    // 64 x 32 x 64 bricks of each level, wrapped; level above level in z
uniform ivec3 PLO[LEVELS];                       // first brick of the window of each level
int brickAt(int L, vec3 p) {
    ivec3 b = ivec3(floor(p / (CELL[L] * 16.)));
    ivec3 r = b - PLO[L];
    if (any(lessThan(r, ivec3(0))) || any(greaterThanEqual(r, ivec3(64, 32, 64)))) return -1;
    return int(texelFetch(PAGE, ivec3(b.x & 63, b.y & 31, (b.z & 63) + 64 * L), 0).r) - 1;
}
int finest(int L, vec3 p) { for (; L <= TOP; L++) { int b = brickAt(L, p); if (b >= 0) return b; } return -1; }
vec3 atlas(int b, vec3 p) { return (vec3(br[b].base.xyz) + 1. + p / CELL[br[b].org.w] - vec3(br[b].org.xyz) * 16.) / SZ; }
