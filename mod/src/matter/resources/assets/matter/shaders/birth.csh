#include common
// A new brick takes the parent's matter (a slope inside each parent cell that keeps its total) and velocity.
layout(local_size_x = 6, local_size_y = 6, local_size_z = 6) in;
layout(rgba16f, binding = 0) uniform writeonly image3D M;
layout(rgba16f, binding = 1) uniform writeonly image3D V;
layout(r32f, binding = 2) uniform writeonly image3D P;
layout(rgba16f, binding = 3) uniform writeonly image3D M2;
layout(binding = 3) uniform sampler3D S2;
layout(binding = 0) uniform sampler3D U;
layout(binding = 1) uniform sampler3D A;
layout(binding = 2) uniform sampler3D S;
// A cell of the parent with the slope that keeps its total.
vec4 split(sampler3D t, int b, ivec3 q, vec3 d) {
    vec4 o = texelFetch(t, tex(b, q), 0), m = o;
    for (int a = 0; a < 3; a++) {
        ivec3 e = ivec3(0); e[a] = 1; vec4 l = texelFetch(t, tex(b, q - e), 0), r = texelFetch(t, tex(b, q + e), 0), x = o - l, y = r - o;
        m += d[a] * mix(vec4(0), sign(x) * min(min(abs(x), abs(y)), abs(o) * .5), greaterThan(x * y, vec4(0)));
    }
    return m;
}
vec4 lin(sampler3D t, int b, vec3 p) { return textureLod(t, (vec3(br[b].base.xyz) + 1. + p) / SZ, 0.); }
void main() {
    int g = int(gl_WorkGroupID.x), bi = list[OFS + g / 27]; g %= 27;
    ivec3 c = ivec3(gl_LocalInvocationID) + 6 * ivec3(g % 3, (g / 3) % 3, g / 9) - 1; vec4 a4 = texelFetch(A, tex(bi, c), 0), m = vec4(0), m2 = vec4(0), u = vec4(0);
    int b = br[bi].par;
    // an even byte: a room apart from the parent cell's air, so its matter is not here
    if (b >= 0 && a4.w > 0. && (int(a4.w * 255. + .5) & 1) == 1) {
        vec3 p = upf(bi, vec3(c) + .5); ivec3 q = ivec3(floor(p)); vec3 d = p - vec3(q) - .5; int b0 = b;
        q = clamp(q, 0, 15);
        m = split(S, b, q, d); m2 = split(S2, b, q, d);
        float w = texelFetch(A, tex(b, q), 0).w; w = a4.w / max(w, .05); m *= w; m2 *= w;
    }
    for (int a = 0; a < 3; a++) {
        if (a4[a] <= 0.) continue;
        vec3 p = vec3(c) + .5; p[a] -= .5; u[a] = wind(pos(bi, p), CELL[br[bi].org.w].x)[a]; b = br[bi].par;
        if (b >= 0) { p = upf(bi, p); if (locate(b, p)) { p[a] += .5; u[a] = lin(U, b, p)[a]; } }
    }
    imageStore(M, tex(bi, c), m); imageStore(M2, tex(bi, c), m2); imageStore(V, tex(bi, c), u); imageStore(P, tex(bi, c), vec4(0));
}
