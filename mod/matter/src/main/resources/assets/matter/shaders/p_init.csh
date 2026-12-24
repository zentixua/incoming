#include common
// First guess of the pressure: the parent level's new pressure plus this level's own detail of the last step (DETAIL 1);
// DETAIL 0 stores that detail after a step.
layout(local_size_x = 6, local_size_y = 6, local_size_z = 6) in;    // 27 groups: the brick with its apron
layout(r32f, binding = 0) uniform image3D O;
layout(binding = 0) uniform sampler3D P;
layout(binding = 1) uniform sampler3D A;
uniform int DETAIL;
// The parent's pressure at p. Ground has none: read with the air's, it would draw or push along the ground for good, and in a slit nothing holds that back.
float above(int b, vec3 p) {
    vec3 t = vec3(br[b].base.xyz) + 1. + p; ivec3 q = ivec3(floor(t - .5)); vec3 f = t - .5 - vec3(q); float s = 0., w = 0.; bool air[8]; int n = 0;
    for (int i = 0; i < 8; i++) { air[i] = texelFetch(A, q + oct(i), 0).w > 0.; if (air[i]) n++; }
    if (n % 8 == 0) return textureLod(P, t / SZ, 0.).x;
    for (int i = 0; i < 8; i++) if (air[i]) { vec3 o = vec3(oct(i)), g = mix(1. - f, f, o); float k = g.x * g.y * g.z + 1e-6; s += k * texelFetch(P, q + oct(i), 0).x; w += k; }
    return s / w;
}
void main() {
    int g = int(gl_WorkGroupID.x), bi = list[OFS + g / 27]; g %= 27;
    ivec3 c = ivec3(gl_LocalInvocationID) + 6 * ivec3(g % 3, (g / 3) % 3, g / 9) - 1;
    bool in_ = all(greaterThanEqual(c, ivec3(0))) && all(lessThan(c, ivec3(16))); if (DETAIL == 0 && !in_) return;     // the apron is made anew before it is read
    float v = 0.; int b = br[bi].par; vec3 p = vec3(c) + .5;
    if (b >= 0) { p = upf(bi, p); if (locate(b, p)) v = above(b, p); }
    float o = imageLoad(O, tex(bi, c)).x;
    if (DETAIL == 0) o -= v; else o = in_ ? v + o : v;
    imageStore(O, tex(bi, c), vec4(o));
}
