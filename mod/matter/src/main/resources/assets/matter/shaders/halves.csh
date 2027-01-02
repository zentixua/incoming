#include common
#include node
#include parcel
// A brick made between two solutions takes what the parent shows of each, so nothing changes in the picture until the next solution knows the brick itself.
layout(local_size_x = 6, local_size_y = 6, local_size_z = 6) in;    // cells: 27 groups a brick, with its apron; nodes: 8
layout(rgba16f, binding = 0) uniform writeonly image3D O;
layout(binding = 1) uniform sampler3D A;
layout(binding = 2) uniform sampler3D S;
#ifdef NODES
layout(rgba16f, binding = 1) uniform writeonly image3D O1;
layout(rgba16f, binding = 2) uniform writeonly image3D O2;
layout(rgba16, binding = 3) uniform writeonly image3D O3;
layout(rgba16, binding = 4) uniform writeonly image3D O4;
layout(rgba16f, binding = 5) uniform writeonly image3D O5;
layout(binding = 3) uniform sampler3D S1;
layout(binding = 4) uniform sampler3D S2;
layout(binding = 5) uniform sampler3D S3;
layout(binding = 6) uniform sampler3D S4;
layout(binding = 7) uniform sampler3D S5;
void main() {
    int g = int(gl_WorkGroupID.x), bi = list[OFS + g / 8]; ivec3 q = ivec3(gl_LocalInvocationID) + 6 * oct(g % 8); if (any(greaterThan(q, ivec3(9)))) return;
    int b = br[bi].par; vec3 p = vec3(0); bool any_ = b >= 0; if (any_) { p = upf(bi, vec3(q) * 2. - 1.); any_ = locate(b, p); }
    for (int k = 0; k < 2; k++) {
        ivec3 to = inHalf(nodeTexel(bi, q), k); vec4 a = vec4(20, 0, .5, 0), a1 = vec4(0), a2 = a1, a3 = a1, a4 = a1, a5 = a1;
        if (any_) { vec3 x = halfAt(nodeAt(b, p), k); a = textureLod(S, x, 0.); a1 = textureLod(S1, x, 0.); a2 = textureLod(S2, x, 0.);
            // the parcel nearest of those the parent's nodes round it have (parcel.glsl)
            float u = CELL[br[bi].org.w].x, v = CELL[br[b].org.w].x, best = 1e9; ivec3 low = ivec3(clamp(floor((p + 1.) * .5), 0., 8.));
            for (int i = 0; i < 8; i++) {
                ivec3 m = low + oct(i), t = inHalf(nodeTexel(b, m), k); Parcel w = parcelOf(texelFetch(S3, t, 0), texelFetch(S4, t, 0), v); if (!w.is) continue;
                w.p += between(bi, q, b, m); w = recut(w, u); float far = dot(w.p, w.p); if (far < best && all(lessThan(abs(w.p), vec3(15.9 * u)))) { best = far; a3 = toNear(w, u); a4 = toFar(w, u); a5.xyz = texelFetch(S5, t, 0).xyz; }
            }
            a5.w = textureLod(S5, x, 0.).w; }
        imageStore(O, to, a); imageStore(O1, to, a1); imageStore(O2, to, a2); imageStore(O3, to, a3); imageStore(O4, to, a4); imageStore(O5, to, a5);
    }
}
#else
layout(std430, binding = 5) buffer Seen { uint seen[]; };
void main() {
    int g = int(gl_WorkGroupID.x), bi = list[OFS + g / 27]; g %= 27; ivec3 c = ivec3(gl_LocalInvocationID) + 6 * ivec3(g % 3, (g / 3) % 3, g / 9) - 1; int b = br[bi].par, n = int(SZ.x * SZ.y * SZ.z / 5832. + .5);
    // an even byte: a room apart from the parent cell's air, so its matter is not here. Ground keeps the parent's: towards it the matter thins from what it holds
    int air = int(texelFetch(A, tex(bi, c), 0).w * 255. + .5); bool any_ = b >= 0 && (air == 0 || (air & 1) == 1);
    for (int k = 0; k < 2; k++) {
        vec4 a = vec4(0); if (any_) a = textureLod(S, halfAt((vec3(br[b].base.xyz) + 1. + upf(bi, vec3(c) + .5)) / SZ, k), 0.);
        imageStore(O, tex(bi, c) + ivec3(0, 0, k * int(SZ.z)), a);
        // a brick as high as its parent stands beside both the lower and the upper eighth of it
        int i = int(gl_LocalInvocationIndex); if (g == 0 && i < 8) seen[(k * n + bi) * 8 + i] = b >= 0 ? seen[(k * n + b) * 8 + (br[bi].poct | (RAT[br[bi].org.w].y < 1.5 ? i & 2 : 0))] : 0u;
    }
}
#endif
