#include common
// First guess of the pressure: the parent level's new pressure plus this level's own detail of the last step (DETAIL 1);
// DETAIL 0 stores that detail after a step.
layout(local_size_x = 6, local_size_y = 6, local_size_z = 6) in;    // 27 groups: the brick with its apron
layout(r32f, binding = 0) uniform image3D O;
layout(binding = 0) uniform sampler3D P;
layout(binding = 1) uniform sampler3D A;
uniform int DETAIL;
// A pocket that is pushed from within has as much pressure as its walls hold, and the step after they have gone began from that: a few sweeps do not wear a million off, and the air came out at 100 km/s and made matter.
// So a level keeps no more of its own than stops, over a cell, air as fast as the forces may make it, m/s (force.csh, push.csh); a blast in the open has up to 85.
const float STOPS = 400.;
// A level whose parent has not heard of blocks that changed here goes by its own pressure, and keeps all of it: a pocket the coarser cells still held shut pushed the finer air, free by then, to 4000 m/s,
// and two thirds of a charge's soot were made in a step.
#include above
void main() {
    int g = int(gl_WorkGroupID.x), bi = list[OFS + g / 27]; g %= 27;
    ivec3 c = ivec3(gl_LocalInvocationID) + 6 * ivec3(g % 3, (g / 3) % 3, g / 9) - 1;
    bool in_ = all(greaterThanEqual(c, ivec3(0))) && all(lessThan(c, ivec3(16))); if (DETAIL == 0 && !in_) return;     // the apron is made anew before it is read
    float v = above(bi, c), o = imageLoad(O, tex(bi, c)).x, most = STOPS * CELL[br[bi].org.w].x; bool own = unheard(bi);
    if (DETAIL == 0) o = clamp(own ? o : o - v, -most, most); else o = !in_ ? v : own || alone(bi) ? o : v + o;
    imageStore(O, tex(bi, c), vec4(o));
}
