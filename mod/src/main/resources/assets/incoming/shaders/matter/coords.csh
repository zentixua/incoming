#include common
#include vel
// Where the gas of a point was when its phase of the detail began, less the point itself (m): the detail noise is carried by
// the flow (Max and Becker 1995). Two phases renewed in turn; nodes two cells apart, 10^3 a brick with the apron.
layout(local_size_x = 10, local_size_y = 10, local_size_z = 5) in;
layout(rgba16f, binding = 0) uniform writeonly image3D O;
layout(binding = 2) uniform sampler3D C;
uniform int BIRTH;      // a new brick takes the parent's
uniform int RENEW;      // this phase starts again
void main() {
    int g = int(gl_WorkGroupID.x), bi = list[OFS + g / 2]; ivec3 q = ivec3(gl_LocalInvocationID) + ivec3(0, 0, 5 * (g & 1));
    vec3 p = vec3(q) * 2. - 1., v = vec3(0), r = vec3(0); int b = bi;
    if (BIRTH == 1) { b = br[bi].par; if (b < 0) { imageStore(O, br[bi].base.xyz / 18 * 10 + q, vec4(0)); return; } p = upf(bi, p); }
    else if (RENEW == 0) {
        vec3 h = CELL[br[bi].org.w]; v = velAt(U, bi, p) * DT;
        v = velAt(U, bi, p - .5 * v / h) * DT; p = clamp(p - v / h, p - 14., p + 14.);
    }
    if (RENEW == 0 && locate(b, p)) r = textureLod(C, (vec3(br[b].base.xyz / 18 * 10) + .5 + (p + 1.) * .5) / (SZ / 18. * 10.), 0.).xyz;
    imageStore(O, br[bi].base.xyz / 18 * 10 + q, vec4(r - v, 0));
}
