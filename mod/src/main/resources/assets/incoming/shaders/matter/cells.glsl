// One dispatch group per eighth of a brick.
layout(local_size_x = 8, local_size_y = 8, local_size_z = 8) in;
int bi = 0; ivec3 c = ivec3(0);
void cell() {
    bi = list[OFS + int(gl_WorkGroupID.x >> 3)];
    c = ivec3(gl_LocalInvocationID) + 8 * oct(int(gl_WorkGroupID.x & 7u));
}
