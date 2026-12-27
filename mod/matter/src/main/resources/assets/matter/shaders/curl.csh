#include common
#include cells
#include vel
layout(rgba16f, binding = 0) uniform writeonly image3D O;
vec3 cc(ivec3 q) { return .5 * vec3(uF(bi, q).x + uF(bi, q + ivec3(1, 0, 0)).x, uF(bi, q).y + uF(bi, q + ivec3(0, 1, 0)).y, uF(bi, q).z + uF(bi, q + ivec3(0, 0, 1)).z); }
void main() {
    cell(); vec3 h = CELL[br[bi].org.w];
    vec3 dx = (cc(c + ivec3(1, 0, 0)) - cc(c - ivec3(1, 0, 0))) / h.x, dy = (cc(c + ivec3(0, 1, 0)) - cc(c - ivec3(0, 1, 0))) / h.y, dz = (cc(c + ivec3(0, 0, 1)) - cc(c - ivec3(0, 0, 1))) / h.z;
    vec3 w = vec3(dy.z - dz.y, dz.x - dx.z, dx.y - dy.x) * .5;
    if (aF(bi, c).w <= 0.) w = vec3(0);
    imageStore(O, tex(bi, c), vec4(w, length(w)));
}
