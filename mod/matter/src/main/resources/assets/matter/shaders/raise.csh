#include common
// What an eighth of a brick holds counts for every eighth above it. A brick's own cells do not tell: smoke of a room apart from the coarser cell's
// air is left out of its mean, the mean of a small cloud over cells of hundreds of metres is less than their numbers hold, and the first mean comes
// a step after the finer brick. A ray goes from the coarsest brick down (walk.glsl) and would pass over all of these.
layout(local_size_x = 8) in;
layout(std430, binding = 5) buffer Seen { uint seen[]; };
uniform int HIGH;       // the half written now
void main() {
    int b = list[OFS + int(gl_WorkGroupID.x)], i = int(gl_LocalInvocationID.x), at = HIGH * int(SZ.x * SZ.y * SZ.z / 5832. + .5);
    uint m = seen[(at + b) * 8 + i]; if (m == 0u) return;
    for (int k = 0; k < LEVELS && br[b].par >= 0; k++) {
        // a brick as high as its parent stands beside both the lower and the upper eighth of it
        i = br[b].poct | (RAT[br[b].org.w].y < 1.5 ? i & 2 : 0); b = br[b].par; atomicMax(seen[(at + b) * 8 + i], m);
    }
}
