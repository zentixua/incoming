#include common
// A new brick takes the parent's matter (a slope inside each parent cell that keeps its total) and velocity.
layout(local_size_x = 6, local_size_y = 6, local_size_z = 6) in;
layout(rgba16f, binding = 0) uniform writeonly image3D M;
layout(rgba16f, binding = 1) uniform writeonly image3D V;
layout(r32f, binding = 2) uniform writeonly image3D P;
layout(binding = 0) uniform sampler3D U;
layout(binding = 1) uniform sampler3D A;
layout(binding = 2) uniform sampler3D S;
vec4 lin(sampler3D t, int b, vec3 p) { return textureLod(t, (vec3(br[b].base.xyz) + 1. + p) / SZ, 0.); }
void main() {
    int g = int(gl_WorkGroupID.x), bi = list[OFS + g / 27]; g %= 27;
    ivec3 c = ivec3(gl_LocalInvocationID) + 6 * ivec3(g % 3, (g / 3) % 3, g / 9) - 1; vec4 a4 = texelFetch(A, tex(bi, c), 0), m = vec4(0), u = vec4(0);
    int b = br[bi].par;
    if (b >= 0 && a4.w > 0.) {
        vec3 p = upf(bi, vec3(c) + .5); ivec3 q = ivec3(floor(p)); vec3 d = p - vec3(q) - .5; int b0 = b;
        q = clamp(q, 0, 15);
        vec4 o = texelFetch(S, tex(b, q), 0); m = o;
        for (int a = 0; a < 3; a++) {
            ivec3 e = ivec3(0); e[a] = 1; vec4 l = texelFetch(S, tex(b, q - e), 0), r = texelFetch(S, tex(b, q + e), 0), x = o - l, y = r - o;
            m += d[a] * mix(vec4(0), sign(x) * min(min(abs(x), abs(y)), abs(o) * .5), greaterThan(x * y, vec4(0)));
        }
        float w = texelFetch(A, tex(b, q), 0).w; m *= a4.w / max(w, .05);
    }
    for (int a = 0; a < 3; a++) {
        if (a4[a] <= 0.) continue;
        vec3 p = vec3(c) + .5; p[a] -= .5; u[a] = wind(pos(bi, p))[a]; b = br[bi].par;
        if (b >= 0) { p = upf(bi, p); if (locate(b, p)) { p[a] += .5; u[a] = lin(U, b, p)[a]; } }
    }
    imageStore(M, tex(bi, c), m); imageStore(V, tex(bi, c), u); imageStore(P, tex(bi, c), vec4(0));
}
