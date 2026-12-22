#include common
#include cells
#include live
// Empties the blocks that fell asleep, in both copies of its matter.
layout(rgba16f, binding = 0) uniform writeonly image3D A0; layout(rgba16f, binding = 1) uniform writeonly image3D A1;
layout(rgba16f, binding = 2) uniform writeonly image3D A2; layout(rgba16f, binding = 3) uniform writeonly image3D A3;
void main() {
    Lives l = live[list[OFS + int(gl_WorkGroupID.x >> 3)]]; uvec2 gone = l.was & ~l.awake; if ((gone & eighthOf(int(gl_WorkGroupID.x & 7u))) == uvec2(0)) return;
    cell(); if (!bitOf(gone, blockOf(c))) return; ivec3 t = tex(bi, c); imageStore(A0, t, vec4(0)); imageStore(A1, t, vec4(0)); imageStore(A2, t, vec4(0)); imageStore(A3, t, vec4(0));
}
