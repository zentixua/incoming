#include common
#include vel
#include page
// On nodes two cells apart, 10^3 a brick with the apron: depth of matter toward the sun, openness to the sky, the densest
// matter around, and how strongly the flow stirs here (0..1).
layout(local_size_x = 10, local_size_y = 10, local_size_z = 5) in;
layout(rgba16f, binding = 0) uniform writeonly image3D O;
layout(binding = 2) uniform sampler3D S;
layout(binding = 3) uniform sampler3D S2;
float all_(vec3 at) { vec4 v = textureLod(S, at, 0.), w = textureLod(S2, at, 0.); return v.x + v.y + v.z + w.x + w.y; }
uniform vec3 SUN;
float depth(vec3 p, vec3 d, float s, int n, float g, int L) {
    float t = s * .5, o = 0.;
    for (int i = 0; i < n; i++) {
        vec3 x = p + d * t; int l = clamp(int(ceil(log2(s))), L, 7), b = finest(l, x);
        if (b >= 0) { o += all_(atlas(b, x)) * s; }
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
    vec3 c = vec3(q) * 2. - 1.; float m = 0.; mat3 du;
    for (int i = 0; i < 8; i++) { int b = bi; vec3 x = c + (vec3(oct(i)) * 2. - 1.) * 1.5; if (locate(b, x)) { m = max(m, all_((vec3(br[b].base.xyz) + 1. + x) / SZ)); } }
    for (int a = 0; a < 3; a++) { vec3 e = vec3(0); e[a] = 1.; du[a] = (velAt(U, bi, c + e) - velAt(U, bi, c - e)) / (2. * h[a]); }
    float stir = length(vec3(du[1].z - du[2].y, du[2].x - du[0].z, du[0].y - du[1].x));
    imageStore(O, br[bi].base.xyz / 18 * 10 + q, vec4(sun, k, m, smoothstep(.15, 1.5, stir)));
}
