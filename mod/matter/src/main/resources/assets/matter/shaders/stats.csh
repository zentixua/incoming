#include common
#include vel
#include live
#include body
// A group takes an eighth of a brick, a call eight cells of it: the sums of a brick are common to all, so the fewer calls add to them the better.
// Per brick, for the allocator: largest optical depth of a cell, stir and heat, matter near each side, detail over the parent.
layout(local_size_x = 4, local_size_y = 4, local_size_z = 4) in;
layout(binding = 2) uniform sampler3D S;
layout(binding = 4) uniform sampler3D S2;
struct Stat { uint tau, stir, sides, fine, div, speed, broken, sum[10], race, hard, seen; };     // of soot, fine and coarse dust, heat and height of the matter: whole WHOLEs, then 2^-24 parts of one; seen: what the rays through it meet (sheer.csh)
layout(std430, binding = 3) buffer Stats { Stat st[]; };
uniform float NEXT;                     // length of the step this air will carry the matter, s
uniform float FALL;      // of thrown grains, m/s
uniform vec4 EPS;       // optical depth of a cell that counts, heat that counts, cells of margin
shared uint gT, gS, gD, gF, gV, gW, gH4, gX, gR, gK;
// In exact numbers, for thin smoke in the coarsest cells: a cubic metre holds millionths there, a cell metres. Rounded to 1e-5 it was read as double or as none
shared vec4 gQ[64]; shared float gH[64]; const float WHOLE = 32.;
int bi = 0;
bool covered(ivec3 o) { int L = br[bi].org.w; if (L == 0) return false; if (RAT[L - 1].y < 1.5) o.y = 0; return br[bi].child[o.x + 2 * o.y + 4 * o.z] >= 0; }
void main() {
    if (gl_LocalInvocationIndex == 0u) { gT = 0u; gS = 0u; gD = 0u; gF = 0u; gV = 0u; gW = 0u; gH4 = 0u; gX = 0u; gR = 0u; gK = 0u; }
    barrier();
    bi = list[OFS + int(gl_WorkGroupID.x >> 3)]; ivec3 o = oct(int(gl_WorkGroupID.x & 7u)); bool counted = !covered(o), matter = live[bi].near != 0u;      // finer bricks hold it: counted there
    const ivec3 X = ivec3(1, 0, 0), Y = ivec3(0, 1, 0), Z = ivec3(0, 0, 1); vec3 h = CELL[br[bi].org.w];
    uint lT = 0u, lS = 0u, lD = 0u, lF = 0u, lV = 0u, lW = 0u, lR = 0u, lK = 0u, bad = 0u, fast = 0u; vec4 lQ = vec4(0); float lH = 0.; bool holds = false, tears = false;
    for (int i = 0; i < 8; i++) {
        ivec3 c = 2 * ivec3(gl_LocalInvocationID) + oct(i) + 8 * o, t = tex(bi, c); vec4 s = vec4(0), u = texelFetch(U, t, 0), a = whole(bi, t, texelFetch(A, t, 0));
        vec3 blown = u.xyz - wind(pos(bi, vec3(c) + .5), h); float own = length(blown); lW = max(lW, uint(own * 100.));
        lK = max(lK, uint(length(blown * a.xyz) * 100.));      // what shoots through a slit between blocks is little air: for its sake no step is cut in parts
#ifdef SOLID
        if (bodied(bi) && any(greaterThanEqual(abs(u.xyz), vec3(.999 * LIMIT)))) lW |= 0x80000000u;      // the net holds it
#endif
        vec3 a1 = vec3(texelFetch(A, t + X, 0).x, texelFetch(A, t + Y, 0).y, texelFetch(A, t + Z, 0).z), u1 = vec3(texelFetch(U, t + X, 0).x, texelFetch(U, t + Y, 0).y, texelFetch(U, t + Z, 0).z);
        a1 = vec3(whole(bi, t + X, vec4(a1.x)).x, whole(bi, t + Y, vec4(a1.y)).y, whole(bi, t + Z, vec4(a1.z)).z);
        lV = max(lV, uint(abs(dot((a1 * u1 - a.xyz * u.xyz) / h, vec3(1)) - u.w * a.w) * 1e4));      // of cells with hardly any air too: what goes in there must come out
        if (matter) {
            s = texelFetch(S, t, 0); vec4 s2 = texelFetch(S2, t, 0); float d = (s.x + s.y + s.z + s2.x + s2.y) * h.x;
            vec4 m = (texelFetch(S, t + X, 0) + texelFetch(S, t - X, 0) + texelFetch(S, t + Y, 0) + texelFetch(S, t - Y, 0) + texelFetch(S, t + Z, 0) + texelFetch(S, t - Z, 0)) / 6.;
            float drops = s2.x + s2.y;      // mist and thrown grains over their neighbours' mean
            if (drops > 0.) drops -= dot(texelFetch(S2, t + X, 0).xy + texelFetch(S2, t - X, 0).xy + texelFetch(S2, t + Y, 0).xy + texelFetch(S2, t - Y, 0).xy + texelFetch(S2, t + Z, 0).xy + texelFetch(S2, t - Z, 0).xy, vec2(1)) / 6.;
            if (d > 1e-5) lR = max(lR, uint(min(own, length(u.xyz)) * 100.));      // what stands behind a wall and what goes with the wind are calm alike
            if (d > 1e-5 || abs(s.w) > .002) { holds = true; vec3 way = abs(u.xyz) / h; fast |= farIn(max(way.x, max(way.y + FALL / h.y, way.z)));
                 if (dot(max((u1 - u.xyz) / h, 0.), vec3(NEXT)) > .5) tears = true; }
            lT = max(lT, uint(min(d * 1e5, 4e9))); lS = max(lS, uint(min(abs(s.w) * 1e4, 4e9))); lF = max(lF, uint(min(abs(dot(s.xyz - m.xyz, vec3(1)) + drops) * h.x * 1e5, 4e9)));
            if (d > EPS.x || abs(s.w) > EPS.y) {
                vec3 v = u.xyz * DT / h, lo = vec3(EPS.z) - 2. * min(v, 0.), hi = vec3(EPS.z) + 2. * max(v, 0.);
                for (int k = 0; k < 3; k++) { if (float(c[k]) < min(lo[k], 12.)) lD |= 1u << (2 * k); if (float(15 - c[k]) < min(hi[k], 12.)) lD |= 2u << (2 * k); }
            }
            if (counted && dot(s, s) < 1e12) { lH += (s.x + s.y) * clamp(pos(bi, vec3(c) + .5).y - WIND.y, 0., 4e3); lQ += abs(s); }      // height of the matter, its sums
        }
        if (!(dot(s, s) + dot(u, u) < 1e12)) bad += 1u;
    }
    if (bad > 0u) atomicAdd(st[bi].broken, bad);
    atomicMax(gW, lW); atomicMax(gK, lK); atomicMax(gV, lV);
    gQ[gl_LocalInvocationIndex] = lQ; gH[gl_LocalInvocationIndex] = lH;
    if (matter) {
        ivec3 k = ivec3(gl_LocalInvocationID) >> 1; if (holds) atomicOr(gH4, 1u << (k.x + 2 * k.y + 4 * k.z)); if (fast != 0u || tears) atomicOr(gX, fast | (tears ? 2u : 0u));
        atomicMax(gT, lT); atomicMax(gS, lS); atomicMax(gF, lF); atomicMax(gR, lR); if (lD != 0u) atomicOr(gD, lD);
    }
    barrier();
    if (gl_LocalInvocationIndex == 0u) {
        uint k = gH4; uvec2 on = uvec2(0);
        for (int i = 0; i < 8; i++) if ((k >> i & 1u) != 0u) { int n = blockOf(8 * oct(int(gl_WorkGroupID.x & 7u)) + 4 * oct(i)); on[n >> 5] |= 1u << (n & 31); }
        if (on.x != 0u) atomicOr(live[bi].hold.x, on.x); if (on.y != 0u) atomicOr(live[bi].hold.y, on.y); if (gX != 0u) atomicOr(live[bi].fast, gX);
        atomicMax(st[bi].tau, gT); atomicMax(st[bi].stir, gS); atomicOr(st[bi].sides, gD); atomicMax(st[bi].fine, gF); atomicMax(st[bi].div, gV); atomicMax(st[bi].speed, gW); atomicMax(st[bi].race, gR); atomicMax(st[bi].hard, gK);
        if (matter && counted) {
            vec4 q = vec4(0); float height = 0.; for (int i = 0; i < 64; i++) { q += gQ[i]; height += gH[i]; }
            for (int i = 0; i < 5; i++) { float v = i < 4 ? q[i] : height, whole_ = floor(v / WHOLE); if (v > 0.) { atomicAdd(st[bi].sum[2 * i], uint(whole_)); atomicAdd(st[bi].sum[2 * i + 1], uint((v - whole_ * WHOLE) * 16777216. + .5)); } }
        }
    }
}
