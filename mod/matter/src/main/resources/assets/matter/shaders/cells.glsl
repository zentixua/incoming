// One dispatch group per eighth of a brick.
layout(local_size_x = 8, local_size_y = 8, local_size_z = 8) in;
int bi = 0; ivec3 c = ivec3(0);
// ENDS 1: instead of the cells the faces past the brick's high sides (cell 16, east, up, south) where its level ends there, two groups a brick. They are as much its own as the low
// ones its cells hold: left to the coarser level they lost at every step what the finer cells know, and a level's sides were unlike.
uniform int ENDS;
int only = -1;          // the axis of such a face
bool none() { return only > 2 || only >= 0 && br[bi].nb[13 + (only == 0 ? 1 : only == 1 ? 3 : 9)] >= 0; }
void cell() {
    if (ENDS == 1) {
        int n = int(gl_LocalInvocationIndex), g = int(gl_WorkGroupID.x); bi = list[OFS + (g >> 1)]; only = (n >> 8) + 2 * (g & 1); if (only > 2) return;
        c[only] = 16; c[(only + 1) % 3] = n & 15; c[(only + 2) % 3] = n >> 4 & 15; return;
    }
    bi = list[OFS + int(gl_WorkGroupID.x >> 3)];
    c = ivec3(gl_LocalInvocationID) + 8 * oct(int(gl_WorkGroupID.x & 7u));
}
// Whether finer bricks hold this eighth: what is found here is their mean in the end (restrict.csh).
bool covered() {
    if (ENDS == 1) return false;
    ivec3 o = oct(int(gl_WorkGroupID.x & 7u)); int L = br[bi].org.w; if (L == 0) return false; if (RAT[L - 1].y < 1.5) o.y = 0;
    return br[bi].child[o.x + 2 * o.y + 4 * o.z] >= 0;
}
