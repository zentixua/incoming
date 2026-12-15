// World bricks (client/fx/probe/Bricks.java): the table lookup shared by the splat and the march. Keys are brick coords from
// the set's origin and level | shape << 4; Bricks.hash is the same 32-bit hash.
layout(std430, binding = 3) readonly buffer BrickKeys { ivec4 brickKeys[]; };
layout(std430, binding = 4) readonly buffer BrickSlots { int brickSlots[]; };
uniform int Cap;
uniform ivec3 AtlasBricks;  // atlas size in bricks (x, y, z)
const int BRICK_N = 8;
const int BRICK_TEX = 10;
const int BRICK_TOP = 9;
const float BRICK_FLAT = 16.0;  // Bricks.FLAT

int brickHash(ivec4 k) {
    return (k.x * 73856093) ^ (k.y * 19349663) ^ (k.z * 83492791) ^ (k.w * int(0x9E3779B1u));
}

int brickFind(ivec4 k) {
    int h = brickHash(k) & (Cap - 1);
    for (int i = 0; i < 256; i++) {
        ivec4 e = brickKeys[h];
        if (e.w < 0) return -1;
        if (e == k) return brickSlots[h];
        h = (h + 1) & (Cap - 1);
    }
    return -1;
}

ivec3 brickSlot3(int slot) {
    return ivec3(slot % AtlasBricks.x, (slot / AtlasBricks.x) % AtlasBricks.y, slot / (AtlasBricks.x * AtlasBricks.y));
}

// cell size (horizontal, vertical) of level l and shape
vec3 brickCell(int l, int shape) {
    float c = 0.5 * float(1 << l);
    return vec3(c, shape == 1 ? c / BRICK_FLAT : c, c);
}
