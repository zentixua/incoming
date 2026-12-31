#include common
#include live
#include account
// Blocks came to stand in air: the matter of the cells they fill goes to the nearest open one, at most DEEP away, of two as near the one its air flows to; no
// way leads through a wall that stood before, for such cells hold nothing. WHAT 0: finds the ways; 1: the open cells take it; 2: it is gone from the
// filled ones, and no air moves through a face that is shut now.
// WHAT 3: finer bricks go, and the cells of their parents take all they hold. The averages (restrict.csh) leave out rooms apart; with the brick that alone knew
// them their matter was lost.
layout(local_size_x = 8, local_size_y = 8, local_size_z = 8) in;
layout(rgba16f, binding = 0) uniform image3D M;
layout(rgba16f, binding = 1) uniform image3D N;
layout(rgba16f, binding = 2) uniform writeonly image3D WAY;
layout(rgba16f, binding = 3) uniform image3D V;
layout(binding = 1) uniform sampler3D A;
layout(binding = 2) uniform sampler3D W;        // side (0..5: low and high of x, y, z) + 6 * (cells to go - 1) + 1; 0: none
uniform int WHAT;
const int DEEP = 4;
shared vec2 shut_[512];
bool filled(ivec3 t) { return texelFetch(A, t, 0).w <= 0. && (any(notEqual(imageLoad(M, t), vec4(0))) || any(notEqual(imageLoad(N, t), vec4(0)))); }
void main() {
    if (WHAT == 2) {                        // the brick with its apron, which its record of the blocks covers
        int g = int(gl_WorkGroupID.x), b = list[OFS + g / 27]; g %= 27; ivec3 q = ivec3(gl_LocalInvocationID) + 8 * ivec3(g % 3, g / 3 % 3, g / 9) - 1; uint id = gl_LocalInvocationIndex; shut_[id] = vec2(0);
        if (all(lessThanEqual(q, ivec3(16)))) {
            ivec3 x = tex(b, q); vec4 a = texelFetch(A, x, 0); imageStore(V, x, mix(vec4(0), imageLoad(V, x), greaterThan(a, vec4(0))));
            // no open cell is near enough to have taken it: it is under the ground now, and the account hears of it. Land far off is only guessed, and a guess that rose took a whole brick's smoke with it unsaid
            if (a.w <= 0.) { if (all(greaterThanEqual(q, ivec3(0))) && all(lessThan(q, ivec3(16))) && !finer(b, q) && texelFetch(W, x, 0).x < .5) shut_[id] = imageLoad(M, x).xy; imageStore(M, x, vec4(0)); imageStore(N, x, vec4(0)); }
        }
        barrier(); if (id % 16u == 0u) { vec2 s = vec2(0); for (uint i = 0u; i < 16u; i++) s += shut_[id + i]; shut_[id] = s; } barrier();
        if (id == 0u) { vec2 s = vec2(0); for (int i = 0; i < 512; i += 16) s += shut_[i]; vec3 h = CELL[br[b].org.w]; s *= h.x * h.y * h.z; uvec3 r = uvec3(TICK * 31, gl_WorkGroupID.x, 11); tell(6, s.x, r); tell(12, s.y, r + 1u); }
        return;
    }
    if (WHAT == 3) {
        int g = int(gl_WorkGroupID.x), b = list[OFS + g / 2], up = br[b].par; ivec3 r = ivec3(RAT[br[b].org.w] + .5), k = ivec3(gl_LocalInvocationID) + ivec3(0, 8 * (g & 1), 0); k *= r; if (k.y > 15) return;
        vec4 m = vec4(0), n = vec4(0); for (int z = 0; z < r.z; z++) for (int y = 0; y < r.y; y++) for (int x = 0; x < r.x; x++) { ivec3 t = tex(b, k + ivec3(x, y, z)); m += imageLoad(M, t); n += imageLoad(N, t); }
        ivec3 q = ivec3(floor(upf(b, vec3(k) + .5))), t = tex(up, q); float w = 1. / float(r.x * r.y * r.z); imageStore(M, t, unrounded(m * w, t)); imageStore(N, t, unrounded(n * w, t));
        if (any(notEqual(m, vec4(0))) || any(notEqual(n, vec4(0)))) { int o = blockOf(q); atomicOr(live[up].hold[o >> 5], 1u << (o & 31)); } return;
    }
    int bi = list[OFS + int(gl_WorkGroupID.x >> 3)]; ivec3 c = ivec3(gl_LocalInvocationID) + 8 * oct(int(gl_WorkGroupID.x & 7u)), t = tex(bi, c);
    if (WHAT == 0) {
        float way = 0., ahead = 0.; int least = DEEP + 1;
        if (filled(t) && !finer(bi, c)) {
            vec3 u = imageLoad(V, t).xyz;
            for (int s = 0; s < 6; s++) {
                int a = s >> 1, sign_ = (s & 1) * 2 - 1; ivec3 e = ivec3(0); e[a] = sign_; int b = bi; ivec3 q = c;
                for (int j = 1; j <= min(least, DEEP); j++) {
                    q += e; if (!find(b, q)) break;
                    ivec3 x = tex(b, q); if (filled(x)) continue; if (texelFetch(A, x, 0).w <= 0. || finer(b, q)) break;
                    float f = float(sign_) * u[a]; if (j < least || f > ahead) { least = j; ahead = f; way = float(s + 6 * (j - 1) + 1); }
                    break;
                }
            }
        }
        imageStore(WAY, t, vec4(way)); return;
    }
    if (texelFetch(A, t, 0).w <= 0.) return;
    vec4 m = vec4(0), n = vec4(0);
    for (int s = 0; s < 6; s++) {
        ivec3 e = ivec3(0); e[s >> 1] = 1 - (s & 1) * 2; int b = bi; ivec3 q = c;        // back into what was filled
        for (int j = 1; j <= DEEP; j++) {
            q += e; if (!find(b, q)) break;
            ivec3 x = tex(b, q); if (!filled(x)) break;
            if (int(texelFetch(W, x, 0).x + .5) == s + 6 * (j - 1) + 1) { m += imageLoad(M, x); n += imageLoad(N, x); }
        }
    }
    if (any(notEqual(m, vec4(0))) || any(notEqual(n, vec4(0)))) { imageStore(M, t, grown(imageLoad(M, t), m, t)); imageStore(N, t, grown(imageLoad(N, t), n, t)); int k = blockOf(c); atomicOr(live[bi].hold[k >> 5], 1u << (k & 31)); }
}
