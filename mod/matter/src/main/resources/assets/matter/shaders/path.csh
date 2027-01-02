#include common
#include vel
// Trial (Maps.java): where the air of a cell's middle was, or will be, a stretch of time away. One step of the way by the midpoint rule; the air over the step is the mean of that before and after it.
layout(local_size_x = 6, local_size_y = 6, local_size_z = 6) in;        // 27 groups a brick, its apron too: nobody has to hand the way over
layout(rgba32f, binding = 0) uniform image3D D;     // how far away, m
layout(binding = 2) uniform sampler3D U2;
uniform int FIRST; uniform float ALONG;              // s, less than nothing: back
vec3 air(int b, vec3 p) { return .5 * (velAt(U, b, p) + velAt(U2, b, p)); }
void main() {
    int g = int(gl_WorkGroupID.x), b = list[OFS + g / 27]; g %= 27; ivec3 c = ivec3(gl_LocalInvocationID) + 6 * ivec3(g % 3, (g / 3) % 3, g / 9) - 1, t = tex(b, c); vec3 h = CELL[br[b].org.w];
    vec3 d = FIRST == 1 ? vec3(0) : imageLoad(D, t).xyz, x = vec3(c) + .5; vec3 v = air(b, x + d / h); v = air(b, x + (d + .5 * ALONG * v) / h); imageStore(D, t, vec4(d + ALONG * v, 0));
}
