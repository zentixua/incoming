// One dispatch group per eighth of a brick.
layout(local_size_x = 8, local_size_y = 8, local_size_z = 8) in;
int bi = 0; ivec3 c = ivec3(0);
void cell() {
    bi = list[OFS + int(gl_WorkGroupID.x >> 3)];
    c = ivec3(gl_LocalInvocationID) + 8 * oct(int(gl_WorkGroupID.x & 7u));
}
// Whether finer bricks hold this eighth: what is found here is their mean in the end (restrict.csh).
bool covered() {
    ivec3 o = oct(int(gl_WorkGroupID.x & 7u)); int L = br[bi].org.w; if (L == 0) return false; if (RAT[L - 1].y < 1.5) o.y = 0;
    return br[bi].child[o.x + 2 * o.y + 4 * o.z] >= 0;
}
