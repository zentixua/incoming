// A brick's nodes in dispatches of one group each: RIM 0 the 8^3 inside it, RIM 1 the ring of the apron around them; RIM 2, light alone: the 8^3 again,
// those where finer bricks are. A node of the ring
// lies inside the brick beside where there is one, and is taken from there: made once, the same on both sides.
layout(local_size_x = 512) in;
uniform int RIM;
bool ringed(out ivec3 q) {                  // this invocation's node; false: it has none
    int i = int(gl_LocalInvocationID.x); q = ivec3(i & 7, i >> 3 & 7, i >> 6) + 1; if (RIM != 1) return true;
    if (i >= 488) return false;
    if (i < 200) { q = ivec3(i % 10, i / 10 % 10, i < 100 ? 0 : 9); return true; }
    int k = (i - 200) % 36, z = (i - 200) / 36 + 1; q = k < 10 ? ivec3(k, 0, z) : k < 20 ? ivec3(k - 10, 9, z) : ivec3(k < 28 ? 0 : 9, (k - 20) % 8 + 1, z); return true;
}
// The brick beside that has the ring's node inside, -1 where none does; its texel there.
int beside(int b, ivec3 q, out ivec3 t) { ivec3 o = ivec3(equal(q, ivec3(9))) - ivec3(equal(q, ivec3(0))); int n = br[b].nb[nbi(o)]; t = n < 0 ? ivec3(0) : nodeTexel(n, q - 8 * o); return n; }
