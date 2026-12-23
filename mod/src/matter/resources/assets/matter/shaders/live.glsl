// Which blocks of 4^3 cells of a brick have anything to carry, a bit each (x + 4 y + 16 z). hold: matter or heat was found there after the last
// step; fast: 1 it can cross more than three cells in one, 2 the air of a cell parted by more than half of it, 4 it had in the step before; awake: matter is there or can come within a step; was: the step before.
// A block asleep is empty in both copies of the matter, so nothing reads, writes or clears it.
struct Lives { uvec2 hold; uint fast, near; uvec2 awake, was; };      // near: this brick or one beside it had a block awake, a bit for each of the last steps
#ifndef LIVE
#define LIVE 5
#endif
layout(std430, binding = LIVE) buffer Live { Lives live[]; };
int blockOf(ivec3 c) { ivec3 q = c >> 2; return q.x + 4 * q.y + 16 * q.z; }
// The ways of matter through faces side by side may cross here: more could leave a cell than it holds.
bool torn(int b) { return (live[b].fast & 4u) != 0u; }
bool bitOf(uvec2 m, int k) { return (m[k >> 5] >> (k & 31) & 1u) != 0u; }
// The blocks of an eighth.
uvec2 eighthOf(int o) { uvec2 m = uvec2(0); m[o >> 2] = 0x00330033u << ((o & 1) * 2 + (o >> 1 & 1) * 8); return m; }
