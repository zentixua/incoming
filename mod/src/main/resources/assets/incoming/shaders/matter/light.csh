#include common
#include page
// Depth of matter toward the sun and openness to the sky on a grid of two cells: 10^3 texels a brick with the apron.
layout(local_size_x = 10, local_size_y = 10, local_size_z = 5) in;
layout(rgba16f, binding = 0) uniform writeonly image3D O;
layout(binding = 2) uniform sampler3D S;
uniform vec3 SUN;
float depth(vec3 p, vec3 d, float s, int n, float g, int L) {
    float t = s * .5, o = 0.;
    for (int i = 0; i < n; i++) {
        vec3 x = p + d * t; int l = clamp(int(ceil(log2(s))), L, 7), b = finest(l, x);
        if (b >= 0) { vec4 v = textureLod(S, atlas(b, x), 0.); o += (v.x + v.y + v.z) * s; }
        t += .5 * s; s *= g; t += .5 * s;
    }
    return o;
}
void main() {
    int g = int(gl_WorkGroupID.x), bi = list[OFS + g / 2]; ivec3 q = ivec3(gl_LocalInvocationID) + ivec3(0, 0, 5 * (g & 1));
    int L = br[bi].org.w; vec3 h = CELL[L], p = pos(bi, vec3(q) * 2. - 1.);
    float sun = depth(p, SUN, h.x * 1.2, 24, 1.13, L), k = exp(-.45 * depth(p, vec3(0, 1, 0), h.x * 2., 8, 1.5, L)) * .28;
    const vec2 D[4] = vec2[4](vec2(.8, 0), vec2(-.8, 0), vec2(0, .8), vec2(0, -.8));
    for (int i = 0; i < 4; i++) k += .18 * exp(-.45 * depth(p, vec3(D[i].x, .6, D[i].y), h.x * 2., 8, 1.5, L));
    imageStore(O, br[bi].base.xyz / 18 * 10 + q, vec4(sun, k, 0, 0));
}
