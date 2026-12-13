#version 430
// World bricks, one level a dispatch, finest first ({@code ProbePass.splat}): each texel (a cell with the one-cell apron)
// takes the average of its existing child brick's eight cells (restriction: all matter finer than this level), else the
// exact cell average of the puffs of this level or coarser listed for its brick (products of erf differences; no
// atomics). Channels: soot extinction, dust extinction, dust extinction times its albedo, extinction times its scale
// (log2 of the cell its puff takes: the noise's anchor).
layout(local_size_x = 10, local_size_y = 10, local_size_z = 10) in;
#include common
#include bricks
struct Puff { vec4 a; vec4 b; };    // (x, y, z from the origin, sigma_h), (sigma_v, soot, dust, dust albedo)
layout(std430, binding = 0) readonly buffer Puffs { Puff puffs[]; };
layout(std430, binding = 1) readonly buffer BrickInts { ivec4 bricks[]; };   // 2 per brick: coords and level | shape, list
layout(std430, binding = 2) readonly buffer Lists { int lists[]; };
layout(std430, binding = 5) readonly buffer PuffScale { float puffScale[]; };
layout(rgba16f, binding = 0) uniform image3D Atlas;
uniform int First;
uniform int Count;

void main() {
    int b = First + int(gl_WorkGroupID.x + gl_WorkGroupID.y * 256u);
    if (b >= First + Count) return;
    ivec4 key = bricks[2 * b];
    ivec4 lst = bricks[2 * b + 1];
    int l = key.w & 15, shape = key.w >> 4;
    ivec3 t = ivec3(gl_LocalInvocationID);
    ivec3 g = key.xyz * BRICK_N + t - 1;          // the cell's global index at this level
    ivec3 dst = brickSlot3(b) * BRICK_TEX + t;
    vec4 sum = vec4(0.0);
    int child = -1;
    if (l > 0) child = brickFind(ivec4(g.x >> 2, g.y >> 2, g.z >> 2, (l - 1) | shape << 4));
    if (child >= 0) {
        ivec3 base = brickSlot3(child) * BRICK_TEX + 1 + 2 * g - ((g >> 2) * BRICK_N);
        for (int c = 0; c < 8; c++) sum += imageLoad(Atlas, base + ivec3(c & 1, (c >> 1) & 1, (c >> 2) & 1));
        sum *= 0.125;
    } else {
        vec3 cell = brickCell(l, shape);
        vec3 lo = vec3(g) * cell, hi = lo + cell;
        float inv = 1.0 / (cell.x * cell.y * cell.z);
        for (int i = 0; i < lst.y; i++) {
            int j = lists[lst.x + i];
            Puff p = puffs[j];
            float sh = p.a.w, sv = p.b.x;
            float w = probeShare(lo.x, hi.x, p.a.x, sh) * probeShare(lo.z, hi.z, p.a.z, sh);
            if (w <= 0.0) continue;
            w *= probeShare(lo.y, hi.y, p.a.y, sv) * inv;
            float e = p.b.y + p.b.z;
            sum += w * vec4(p.b.y, p.b.z, p.b.z * p.b.w, e * puffScale[j]);
        }
    }
    imageStore(Atlas, dst, sum);
}
