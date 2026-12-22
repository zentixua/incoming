// One group for each eighth of a brick a source reaches (Touch.java): TOUCH[4 g] is brick * 8 + eighth, then where its sources stand in the list and how many.
layout(local_size_x = 8, local_size_y = 8, local_size_z = 8) in;
layout(std430, binding = 6) readonly buffer Touch { int touch[]; };
int bi = 0, first = 0, near = 0, eighth = 0; ivec3 c = ivec3(0);
void cell() {
    int g = int(gl_WorkGroupID.x) * 4; bi = touch[g] >> 3; eighth = touch[g] & 7; first = touch[g + 1]; near = touch[g + 2];
    c = ivec3(gl_LocalInvocationID) + 8 * oct(eighth);
}
