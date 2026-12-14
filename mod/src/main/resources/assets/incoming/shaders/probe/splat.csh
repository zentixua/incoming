#version 430
// World bricks, one level a dispatch, finest first ({@code ProbePass.splat}): each texel (a cell with the one-cell apron)
// takes the average of its existing child brick's eight cells (restriction: all matter finer than this level), else the
// exact cell average of the puffs of this level or coarser listed for its brick (products of erf differences; no
// atomics). A strike's cap instance (tag at or over PROBE_CAP_TAG) draws the young cloud's cap kernel instead: the mean
// over the cell's eight sub-cell points of its plateau, the edge shifted by its domes (presentation: billows; the matter
// is the ledger's). Channels: soot extinction, dust extinction, extinction times its scale (log2 of its puff's noise cell,
// sigma/8 over 0.5 m: the noise's anchor), extinction times its profile (the puff's own density over its peak: the erosion's
// density share, carving billows at its edge and keeping its core).
layout(local_size_x = 10, local_size_y = 10, local_size_z = 10) in;
#include common
#include bricks
struct Puff { vec4 a; vec4 b; };    // (x, y, z from the origin, sigma_h), (sigma_v, soot, dust, cap tag or 0)
layout(std430, binding = 0) readonly buffer Puffs { Puff puffs[]; };
layout(std430, binding = 1) readonly buffer BrickInts { ivec4 bricks[]; };   // 2 per brick: coords and level | shape, list
layout(std430, binding = 2) readonly buffer Lists { int lists[]; };
layout(std430, binding = 5) readonly buffer PuffScale { float puffScale[]; };
layout(rgba16f, binding = 0) uniform image3D Atlas;
uniform sampler3D Noise;      // RGBA8 brick noise (BrickNoise): the cap's domes ride on B
uniform int First;
uniform int Count;

// the young cloud's domes on the cap edge at un (offset in cap radii; two per cap radius) with a half-weight octave
// (BrickNoise.lobes, whose mean keep the cap's matter is divided by)
float capLobes(vec3 un, float phase) {
    vec3 c = un * 0.25 + phase * vec3(7.31, 3.17, 5.71);
    return textureLod(Noise, c, 0.0).b - 0.5 + 0.5 * (textureLod(Noise, c * 2.0 + vec3(0.41, 0.17, 0.83), 0.0).b - 0.5);
}

void main() {
    int b = First + int(gl_WorkGroupID.x + gl_WorkGroupID.y * 256u);
    if (b >= First + Count) return;
    ivec4 key = bricks[2 * b];
    ivec4 lst = bricks[2 * b + 1];
    int l = key.w & 15, shape = key.w >> 4;
    ivec3 t = ivec3(gl_LocalInvocationID);
    ivec3 g = key.xyz * BRICK_N + t - 1;          // the cell's global index at this level
    ivec3 dst = brickSlot3(b) * BRICK_TEX + t;
    vec4 sum = vec4(0.0);
    int child = -1;
    if (l > 0) child = brickFind(ivec4(g.x >> 2, g.y >> 2, g.z >> 2, (l - 1) | shape << 4));
    if (child >= 0) {
        ivec3 base = brickSlot3(child) * BRICK_TEX + 1 + 2 * g - ((g >> 2) * BRICK_N);
        for (int c = 0; c < 8; c++) sum += imageLoad(Atlas, base + ivec3(c & 1, (c >> 1) & 1, (c >> 2) & 1));
        sum *= 0.125;
    } else {
        vec3 cell = brickCell(l, shape);
        vec3 lo = vec3(g) * cell, hi = lo + cell;
        float inv = 1.0 / (cell.x * cell.y * cell.z);
        for (int i = 0; i < lst.y; i++) {
            int j = lists[lst.x + i];
            Puff p = puffs[j];
            float sh = p.a.w, sv = p.b.x;
            float e = p.b.y + p.b.z;
            if (p.b.w >= PROBE_CAP_TAG) {
                vec3 r = vec3(sh, sv, sh) * PROBE_CAP_R;
                vec2 tag = probeCapTag(p.b.w);
                vec3 at = lo - p.a.xyz;
                // cells beyond the farthest edge the domes can push hold nothing (their reach: 0.75 of their range)
                vec3 mid = (at + 0.5 * cell) / r;
                if (length(mid) - 0.87 * length(cell / r) > 1.05 + 1.5 * PROBE_CAP_LOBES) continue;
                float k = 0.0, kp = 0.0;
                for (int c = 0; c < 8; c++) {
                    vec3 un = (at + (vec3(float(c & 1), float((c >> 1) & 1), float((c >> 2) & 1)) * 0.5 + 0.25) * cell) / r;
                    float d = probeCapD(length(un.xz), un.y, tag.y) - 2.0 * PROBE_CAP_LOBES * capLobes(un, tag.x);
                    float f = probeCapProfile(d);
                    k += f;
                    kp += f * clamp(1.0 - d * d, 0.0, 1.0);
                }
                float u = 0.125 / (r.x * r.y * r.z);
                sum += vec4(p.b.y * k * u, p.b.z * k * u, e * k * u * puffScale[j], e * kp * u);
                continue;
            }
            float w = probeShare(lo.x, hi.x, p.a.x, sh) * probeShare(lo.z, hi.z, p.a.z, sh);
            if (w <= 0.0) continue;
            w *= probeShare(lo.y, hi.y, p.a.y, sv) * inv;
            // the profile: the cell's mean of density times its share of the peak, a Gaussian of sigma / sqrt 2 with
            // 2^-3/2 of the matter
            float g = probeShare(lo.x, hi.x, p.a.x, sh * 0.70710678) * probeShare(lo.z, hi.z, p.a.z, sh * 0.70710678)
                    * probeShare(lo.y, hi.y, p.a.y, sv * 0.70710678) * inv * 0.35355339;
            sum += vec4(w * p.b.y, w * p.b.z, w * e * puffScale[j], g * e);
        }
    }
    imageStore(Atlas, dst, sum);
}
