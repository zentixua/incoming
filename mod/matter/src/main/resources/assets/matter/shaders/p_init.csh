#include common
// First guess of the pressure: the parent level's new pressure plus this level's own detail of the last step (DETAIL 1);
// DETAIL 0 stores that detail after a step.
layout(local_size_x = 6, local_size_y = 6, local_size_z = 6) in;    // 27 groups: the brick with its apron
layout(r32f, binding = 0) uniform image3D O;
layout(binding = 0) uniform sampler3D P;
layout(binding = 1) uniform sampler3D A;
uniform int DETAIL;
// The parent's pressure at p. Ground has none: read with the air's, it would draw or push along the ground for good, and in a slit nothing holds that back.
// Past the brick's own cells the neighbour's are asked: the apron has what the level above guessed there, not what was found.
float above(int b, vec3 p) {
    vec3 s = p - .5; ivec3 i = ivec3(floor(s)); vec3 f = s - vec3(i); float sum = 0., all_ = 0.; bool air[8]; ivec3 at[8]; int n = 0; bool own = all(greaterThanEqual(i, ivec3(0))) && all(lessThan(i, ivec3(15)));
    for (int k = 0; k < 8; k++) { ivec3 c = i + oct(k); int d = b; if (!own) find(d, c); ivec3 t = tex(d, c); at[k] = t; air[k] = texelFetch(A, t, 0).w > 0.; if (air[k]) n++; }
    if (own && n % 8 == 0) return textureLod(P, (vec3(br[b].base.xyz) + 1. + p) / SZ, 0.).x;
    for (int k = 0; k < 8; k++) if (air[k] || n == 0) { vec3 o = vec3(oct(k)), g = mix(1. - f, f, o); float w = g.x * g.y * g.z + (n < 8 ? 1e-6 : 0.); sum += w * texelFetch(P, at[k], 0).x; all_ += w; }
    return sum / all_;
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
