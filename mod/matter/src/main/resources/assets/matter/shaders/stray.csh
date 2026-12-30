#include common
#include live
#include account
// What went over the outer border along the axis just passed: where no brick is beside, of this level or a coarser one. Read from the fluxes that adv_m.csh left at the sides of each brick, not summed there:
// the few lines for the widest bricks alone made that program a third dearer for every brick.
layout(local_size_x = 16) in;
layout(std430, binding = 4) readonly buffer Edge { uvec4 edge[]; };      // adv_m.csh, edgeAt
uniform int AX, SEED;
shared vec2 part[16];
void main() {
    int id = int(gl_LocalInvocationIndex), bi = list[OFS + int(gl_WorkGroupID.x)], sd = AX == 0 ? 1 : AX == 1 ? 3 : 9; if (br[bi].par >= 0) return;
    bool low = br[bi].nb[13 - sd] < 0, high = br[bi].nb[13 + sd] < 0; if (!low && !high) return;
    uvec2 on = live[bi].awake; vec2 over = vec2(0);
    for (int n = 0; n < 16; n++) {
        // rows with nothing in them were not taken, and what lies in their place is of another pass
        ivec3 q = ivec3(0); q[(AX + 1) % 3] = id; q[(AX + 2) % 3] = n; bool any_ = false; for (int k = 0; k < 16; k += 4) { q[AX] = k; any_ = any_ || bitOf(on, blockOf(q)); }
        if (!any_) continue;
        int at = bi * 512 + id + 16 * n; if (low) over += max(-unpackHalf2x16(edge[at].x), 0.); if (high) over += max(unpackHalf2x16(edge[at + 256].x), 0.);
    }
    part[id] = over; barrier();
    if (id == 0) { vec2 s = vec2(0); for (int k = 0; k < 16; k++) s += part[k]; vec3 h = CELL[br[bi].org.w]; s *= h.x * h.y * h.z; uvec3 r = uvec3(SEED * 31, bi, AX); tell(6, s.x, r + 2u); tell(12, s.y, r + 5u); }
}
