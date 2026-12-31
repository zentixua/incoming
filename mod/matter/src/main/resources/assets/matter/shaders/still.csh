#include common
#include cells
#include live
#include account
// Empties the blocks that fell asleep, in both copies of its matter. What they still held, fainter than is worth a step (stats.csh, holds), has gone out of sight as over a border: the account hears of it. Unsaid, a small fire's thin smoke lost it a tenth in minutes.
layout(rgba16f, binding = 0) uniform image3D A0; layout(rgba16f, binding = 1) uniform writeonly image3D A1;
layout(rgba16f, binding = 2) uniform writeonly image3D A2; layout(rgba16f, binding = 3) uniform writeonly image3D A3;
shared vec2 held[512];
void main() {
    Lives l = live[list[OFS + int(gl_WorkGroupID.x >> 3)]]; uvec2 gone = l.was & ~l.awake; if ((gone & eighthOf(int(gl_WorkGroupID.x & 7u))) == uvec2(0)) return;
    uint id = gl_LocalInvocationIndex; cell(); held[id] = vec2(0);
    if (bitOf(gone, blockOf(c))) { ivec3 t = tex(bi, c); if (!covered()) held[id] = imageLoad(A0, t).xy; imageStore(A0, t, vec4(0)); imageStore(A1, t, vec4(0)); imageStore(A2, t, vec4(0)); imageStore(A3, t, vec4(0)); }
    barrier(); if (id % 16u == 0u) { vec2 s = vec2(0); for (uint i = 0u; i < 16u; i++) s += held[id + i]; held[id] = s; } barrier();
    if (id == 0u) { vec2 s = vec2(0); for (int i = 0; i < 512; i += 16) s += held[i]; vec3 h = CELL[br[bi].org.w]; s *= h.x * h.y * h.z; uvec3 r = uvec3(TICK * 31, gl_WorkGroupID.x, 9); tell(6, s.x, r); tell(12, s.y, r + 1u); }
}
