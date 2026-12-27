#version 430 core
// Tiling billows for the detail below the cell: four octaves, 4 to 32 lobes across the tile, a channel each. A lobe is round
// on top and meets its neighbours in creases: minus the squared distance to the nearest of scattered points, mean 0 and
// spread 1, packed as v / 4.6 + .64.
layout(local_size_x = 8, local_size_y = 8, local_size_z = 8) in;
layout(rgba8, binding = 0) uniform writeonly image3D O;
vec3 h33(ivec3 p) { uvec3 v = uvec3(p) * 1664525u + 1013904223u; v.x += v.y * v.z; v.y += v.z * v.x; v.z += v.x * v.y; v ^= v >> 16u; v.x += v.y * v.z; v.y += v.z * v.x; v.z += v.x * v.y; return vec3(v & 0xffffu) / 65536.; }
float lobes(vec3 p, int n) {
    p *= float(n); ivec3 i = ivec3(floor(p)); vec3 f = p - vec3(i); float d = 9.;
    for (int k = 0; k < 27; k++) { ivec3 o = ivec3(k % 3, (k / 3) % 3, k / 9) - 1; vec3 r = vec3(o) + h33((i + o + n) % n + n * 131) - f; d = min(d, dot(r, r)); }
    return (.2985 - d) / .1808;
}
void main() {
    vec3 p = (vec3(gl_GlobalInvocationID) + .5) / vec3(imageSize(O));
    imageStore(O, ivec3(gl_GlobalInvocationID), clamp(vec4(lobes(p, 4), lobes(p, 8), lobes(p, 16), lobes(p, 32)) / 4.6 + .64, 0., 1.));
}
