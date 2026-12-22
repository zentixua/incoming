#version 430 core
// Tiling noise: r billows (inverted cells, two octaves), g soft gradient noise; both about 0 with a spread near 1/3.
layout(local_size_x = 8, local_size_y = 8, local_size_z = 8) in;
layout(rgba8, binding = 0) uniform writeonly image3D O;
vec3 h33(ivec3 p) { uvec3 v = uvec3(p) * 1664525u + 1013904223u; v.x += v.y * v.z; v.y += v.z * v.x; v.z += v.x * v.y; v ^= v >> 16u; v.x += v.y * v.z; v.y += v.z * v.x; v.z += v.x * v.y; return vec3(v & 0xffffu) / 65536.; }
float cells(vec3 p, int n) {
    ivec3 i = ivec3(floor(p)); vec3 f = fract(p); float d = 9.;
    for (int k = 0; k < 27; k++) { ivec3 o = ivec3(k % 3, (k / 3) % 3, k / 9) - 1; vec3 r = vec3(o) + h33((i + o + n) % n + n * 131) - f; d = min(d, dot(r, r)); }
    return sqrt(d);
}
float grad(vec3 p, int n) {
    ivec3 i = ivec3(floor(p)); vec3 f = fract(p), u = f * f * f * (f * (f * 6. - 15.) + 10.); float r = 0.;
    for (int k = 0; k < 8; k++) { ivec3 o = ivec3(k & 1, (k >> 1) & 1, k >> 2); vec3 g = h33((i + o) % n + n * 77) * 2. - 1.; vec3 w = mix(1. - u, u, vec3(o)); r += w.x * w.y * w.z * dot(g, f - vec3(o)); }
    return r;
}
void main() {
    vec3 p = (vec3(gl_GlobalInvocationID) + .5) / 64.;
    float w = .65 * (1. - cells(p * 8., 8) * 1.75) + .35 * (1. - cells(p * 16., 16) * 1.75), g = grad(p * 8., 8) * 1.1 + grad(p * 16., 16) * .6;
    imageStore(O, ivec3(gl_GlobalInvocationID), vec4(clamp(w * .5 + .5, 0., 1.), clamp(g * .5 + .5, 0., 1.), 0, 1));
}
