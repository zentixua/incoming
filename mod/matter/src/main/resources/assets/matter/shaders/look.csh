#include common
#define LIVE 4
#include live
// The matter as light meets it, in one volume for all that looks at it: what of the extinction is scattered back, by colour, and the extinction, 1/m.
layout(local_size_x = 6, local_size_y = 6, local_size_z = 6) in;    // 27 groups: the brick with its apron
layout(rgba16f, binding = 0) uniform writeonly image3D O;
layout(binding = 2) uniform sampler3D S;
layout(binding = 3) uniform sampler3D S2;
uniform int HIGH;                           // the half of the volume this solution takes (node.glsl)
void main() {
    int g = int(gl_WorkGroupID.x), bi = list[OFS + g / 27]; g %= 27; ivec3 t = br[bi].base.xyz + ivec3(gl_LocalInvocationID) + 6 * ivec3(g % 3, (g / 3) % 3, g / 9), to = t + ivec3(0, 0, HIGH * int(SZ.z));
    if (live[bi].near == 0u) { imageStore(O, to, vec4(0)); return; }
    // dust by its own colour, green the mean of red and blue; drops white
    vec4 a = texelFetch(S, t, 0), a2 = texelFetch(S2, t, 0); float dust = a.y + a.z + a2.y; vec2 rb = clamp(a2.zw / max(dust, 1e-9), 0., .97);
    imageStore(O, to, vec4(vec3(rb.x, .5 * (rb.x + rb.y), rb.y) * dust + vec3(.17, .16, .155) * a.x + vec3(.93) * a2.x, a.x + a2.x + dust));
}
