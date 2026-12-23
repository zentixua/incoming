#include common
// First guess of the pressure: the parent level's new pressure plus this level's own detail of the last step (DETAIL 1);
// DETAIL 0 stores that detail after a step.
layout(local_size_x = 6, local_size_y = 6, local_size_z = 6) in;    // 27 groups: the brick with its apron
layout(r32f, binding = 0) uniform image3D O;
layout(binding = 0) uniform sampler3D P;
uniform int DETAIL;
const float KEEP = .5;                  // of a room's own detail: what gas gathered in it without a way out must not act all at once when a wall opens
void main() {
    int g = int(gl_WorkGroupID.x), bi = list[OFS + g / 27]; g %= 27;
    ivec3 c = ivec3(gl_LocalInvocationID) + 6 * ivec3(g % 3, (g / 3) % 3, g / 9) - 1;
    bool in_ = all(greaterThanEqual(c, ivec3(0))) && all(lessThan(c, ivec3(16))); if (DETAIL == 0 && !in_) return;     // the apron is made anew before it is read
    float v = 0.; int b = br[bi].par; vec3 p = vec3(c) + .5;
    if (b >= 0) { p = upf(bi, p); if (locate(b, p)) v = textureLod(P, (vec3(br[b].base.xyz) + 1. + p) / SZ, 0.).x; }
    float o = imageLoad(O, tex(bi, c)).x;
    if (DETAIL == 0) o -= v; else o = in_ ? v + o * (roofed(bi) ? KEEP : 1.) : v;
    imageStore(O, tex(bi, c), vec4(o));
}
