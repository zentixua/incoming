#include common
#include cells
#include vel
#include live
// Per brick, for the allocator: largest optical depth of a cell, stir and heat, matter near each side, detail over the parent.
layout(binding = 2) uniform sampler3D S;
layout(binding = 4) uniform sampler3D S2;
struct Stat { uint tau, stir, sides, fine, sum[4], div, speed, x0, x1; };
layout(std430, binding = 3) buffer Stats { Stat st[]; };
uniform float FALL;      // of thrown grains, m/s
uniform vec4 EPS;       // optical depth of a cell that counts, heat that counts, cells of margin
shared uint gT, gS, gD, gF, gV, gW; shared uint gQ[4]; shared uint gH, gH4, gX;
void main() {
    if (gl_LocalInvocationIndex == 0u) { gT = 0u; gS = 0u; gD = 0u; gF = 0u; gV = 0u; gW = 0u; gQ[0] = 0u; gQ[1] = 0u; gQ[2] = 0u; gQ[3] = 0u; gH = 0u; gH4 = 0u; gX = 0u; }
    barrier();
    cell(); vec3 h = CELL[br[bi].org.w]; vec4 s = texelFetch(S, tex(bi, c), 0), u = texelFetch(U, tex(bi, c), 0), a = texelFetch(A, tex(bi, c), 0);
    const ivec3 X = ivec3(1, 0, 0), Y = ivec3(0, 1, 0), Z = ivec3(0, 0, 1);
    vec4 s2 = texelFetch(S2, tex(bi, c), 0); float t = (s.x + s.y + s.z + s2.x + s2.y) * h.x, w = length(u.xyz - wind(pos(bi, vec3(c) + .5)));
    vec4 m = (texelFetch(S, tex(bi, c + X), 0) + texelFetch(S, tex(bi, c - X), 0) + texelFetch(S, tex(bi, c + Y), 0) + texelFetch(S, tex(bi, c - Y), 0) + texelFetch(S, tex(bi, c + Z), 0) + texelFetch(S, tex(bi, c - Z), 0)) / 6.;
    if (t > 1e-5 || abs(s.w) > .002) { ivec3 k = ivec3(gl_LocalInvocationID) >> 2; atomicOr(gH4, 1u << (k.x + 2 * k.y + 4 * k.z)); vec3 way = abs(u.xyz) * DT / h; if (max(way.x, max(way.y + FALL * DT / h.y, way.z)) > 2.9) atomicOr(gX, 1u); }
    atomicMax(gT, uint(min(t * 1e5, 4e9))); atomicMax(gS, uint(min(abs(s.w) * 1e4, 4e9)));
    atomicMax(gF, uint(min(abs(dot(s.xyz - m.xyz, vec3(1))) * h.x * 1e5, 4e9))); atomicMax(gW, uint(w * 100.)); if (!(dot(s, s) + dot(u, u) < 1e12)) atomicAdd(st[bi].x0, 1u);
    vec3 a1 = vec3(texelFetch(A, tex(bi, c + X), 0).x, texelFetch(A, tex(bi, c + Y), 0).y, texelFetch(A, tex(bi, c + Z), 0).z), u1 = vec3(texelFetch(U, tex(bi, c + X), 0).x, texelFetch(U, tex(bi, c + Y), 0).y, texelFetch(U, tex(bi, c + Z), 0).z);
    atomicMax(gV, uint(abs(dot((a1 * u1 - a.xyz * u.xyz) / h, vec3(1)) - u.w * a.w) * 1e4 * step(1e-3, a.w)));
    if (t > EPS.x || abs(s.w) > EPS.y) {
        vec3 v = u.xyz * DT / h; vec3 lo = vec3(EPS.z) - 4. * min(v, 0.), hi = vec3(EPS.z) + 4. * max(v, 0.);
        uint k = 0u;
        for (int i = 0; i < 3; i++) { if (float(c[i]) < min(lo[i], 12.)) k |= 1u << (2 * i); if (float(15 - c[i]) < min(hi[i], 12.)) k |= 2u << (2 * i); }
        atomicOr(gD, k);
    }
    ivec3 o = oct(int(gl_WorkGroupID.x & 7u)); int L = br[bi].org.w; if (L > 0 && RAT[L - 1].y < 1.5) o.y = 0;
    bool covered = L > 0 && br[bi].child[o.x + 2 * o.y + 4 * o.z] >= 0;       // finer bricks hold it: counted there
    if (!covered) atomicAdd(gH, uint((s.x + s.y) * clamp(pos(bi, vec3(c) + .5).y - WIND.y, 0., 4e3) * 50. + .5));   // height of the matter
    if (!covered) for (int i = 0; i < 4; i++) atomicAdd(gQ[i], uint(min(abs(s[i]) * 1e5, 1e6) + .5));
    barrier();
    if (gl_LocalInvocationIndex == 0u) {
        uint k = gH4; uvec2 on = uvec2(0);
        for (int i = 0; i < 8; i++) if ((k >> i & 1u) != 0u) { int n = blockOf(8 * oct(int(gl_WorkGroupID.x & 7u)) + 4 * oct(i)); on[n >> 5] |= 1u << (n & 31); }
        if (on.x != 0u) atomicOr(live[bi].hold.x, on.x); if (on.y != 0u) atomicOr(live[bi].hold.y, on.y); if (gX != 0u) atomicOr(live[bi].fast, 1u);
        atomicMax(st[bi].tau, gT); atomicMax(st[bi].stir, gS); atomicOr(st[bi].sides, gD); atomicMax(st[bi].fine, gF); atomicMax(st[bi].div, gV); atomicMax(st[bi].speed, gW); atomicAdd(st[bi].x1, gH);
        for (int i = 0; i < 4; i++) atomicAdd(st[bi].sum[i], gQ[i]);
    }
}
