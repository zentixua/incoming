// One group for each eighth of a brick a source reaches (Touch.java): TOUCH[4 g] is brick * 8 + eighth, then where its sources stand in the list, how many, and the
// place of the first among all such pairs.
layout(local_size_x = 8, local_size_y = 8, local_size_z = 8) in;
layout(std430, binding = 6) readonly buffer Touch { int touch[]; };
// What weigh.csh found, a bit a cell for each pair of an eighth and a source: the source reaches the cell and sees it.
layout(std430, binding = 4) buffer Sight { uint sees[]; };
int bi = 0, first = 0, near = 0, eighth = 0, pair = 0; ivec3 c = ivec3(0);
void cell() {
    int g = int(gl_WorkGroupID.x) * 4; bi = touch[g] >> 3; eighth = touch[g] & 7; first = touch[g + 1]; near = touch[g + 2]; pair = touch[g + 3];
    c = ivec3(gl_LocalInvocationID) + 8 * oct(eighth);
}
bool reached(int k, uint i) { return (sees[(pair + k) * 16 + int(i >> 5)] >> (i & 31u) & 1u) != 0u; }
bool reached(int k) { return reached(k, gl_LocalInvocationIndex); }
