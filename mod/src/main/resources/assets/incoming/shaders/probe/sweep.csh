#version 430
// Light sweep (smoke-options section 2: deep opacity maps): one thread per column of a coarse grid whose w axis runs along
// a light direction (the sun, or the zenith for the sky and ground), over the matter's box. The thread steps the column
// from its light end, reading the smooth bricks at the level of the grid's cell (finer matter arrives by restriction), and
// writes per cell the optical depth from the light end to the cell (R) and from the cell to the far end (G). The march reads
// one value per sample instead of tapping the bricks; the billows' own shadow stays the march's powder term. Runs once per
// build: the bricks change only then.
layout(local_size_x = 8, local_size_y = 8, local_size_z = 1) in;
#include common
#include bricks
layout(rg32f, binding = 1) uniform image3D Sweep;
uniform sampler3D Atlas;      // RGBA16F: soot ext, dust ext, ext x scale, ext x profile (1/m)
uniform vec3 AtlasTexels;
uniform float FlatTop;
uniform mat3 Basis;           // columns: u, v, w (w toward the light), orthonormal
uniform vec3 Lo;              // the grid's low corner in basis coordinates
uniform vec3 Size;            // the grid's extent in basis coordinates, m
uniform ivec3 Cells;
uniform int Level;            // the read level (its cell nearest the grid's)

float famExt(vec3 P, int shape) {
    for (int l = Level; l <= BRICK_TOP; l++) {
        vec3 cell = brickCell(l, shape);
        ivec3 b = ivec3(floor(P / (cell * float(BRICK_N))));
        int s = brickFind(ivec4(b, l | shape << 4));
        if (s >= 0) {
            vec3 local = clamp((P - vec3(b) * cell * float(BRICK_N)) / cell, vec3(-0.5), vec3(8.5));
            vec4 v = textureLod(Atlas, (vec3(brickSlot3(s) * BRICK_TEX) + 1.0 + local) / AtlasTexels, 0.0);
            return v.x + v.y;
        }
    }
    return 0.0;
}

void main() {
    ivec2 c = ivec2(gl_GlobalInvocationID.xy);
    if (c.x >= Cells.x || c.y >= Cells.y) return;
    float dw = Size.z / float(Cells.z);
    float acc = 0.0;
    // from the light end (high w) down: the depth to each cell's centre
    for (int k = Cells.z - 1; k >= 0; k--) {
        vec3 b = Lo + (vec3(vec2(c), float(k)) + 0.5) * Size / vec3(Cells);
        vec3 P = Basis * b;
        float e = famExt(P, 0);
        if (P.y <= FlatTop) e += famExt(P, 1);
        acc += 0.5 * e * dw;
        imageStore(Sweep, ivec3(c, k), vec4(acc, 0.0, 0.0, 0.0));
        acc += 0.5 * e * dw;
    }
    // the far side: the column's total less the depth to the cell (the thread reads back only its own writes)
    for (int k = 0; k < Cells.z; k++) {
        float r = imageLoad(Sweep, ivec3(c, k)).r;
        imageStore(Sweep, ivec3(c, k), vec4(r, max(acc - r, 0.0), 0.0, 0.0));
    }
}
