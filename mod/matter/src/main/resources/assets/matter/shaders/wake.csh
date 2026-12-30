#include common
#include live
#include waves
// Wakes the blocks matter is in and those it can come to within the step, and those a source or a wave reaches.
layout(local_size_x = 64) in;
layout(std430, binding = 6) readonly buffer Touch { int touch[]; };
uniform int WHAT;           // 0: marks what the sources touch; 1: wakes; 2: tells the bricks beside
uniform int TOUCHED;
shared uvec3 around[27];    // hold and fast of the bricks beside, xy zero where there is none
shared uint woken[2];       // the brick's awake blocks; one call writes them, for barrier() orders shared memory only: a buffer cleared before it may be cleared after what follows
// Whether block k, of this brick or up to two beyond its sides, holds matter that comes this far.
bool holds(int bi, ivec3 k, bool away) {
    ivec3 s = k >> 2; int n = nbi(s); uvec3 h = around[n]; k &= 3;
    if (h.z == 2u) {                        // the level ends here: the parent's block
        int p = br[bi].par; if (p < 0) return false;
        ivec3 q = up(bi, (k + s * 4) * 4 + 2) >> 2, t = q >> 2; if (t != ivec3(0)) { p = br[p].nb[nbi(clamp(t, -1, 1))]; if (p < 0) return false; }
        q &= 3; return (!away || (live[p].fast & farFor(DT)) != 0u) && bitOf(live[p].hold, q.x + 4 * q.y + 16 * q.z);
    }
    return (!away || h.z == 1u) && bitOf(h.xy, k.x + 4 * k.y + 16 * k.z);
}
// Whether a wave's front passes over the box while this step lasts, near the ground there.
bool swept(int b0, vec3 lo, vec3 hi) {
    for (int k = 0; k < WAVES; k++) {
        vec2 a = lo.xz - WAT[k].xy, b = hi.xz - WAT[k].xy; vec2 near = max(max(a, -b), vec2(0)), far = max(abs(a), abs(b)); float r0 = length(near), r1 = min(length(far), WAT[k].z);
        if (r0 >= WAT[k].z) continue;
        vec4 t0 = course(k, r0), t1 = course(k, r1); if (t0.x > WAGE[k].y || t1.x + 1.8 * max(max(t1.y, t1.w), max(t0.y, t0.w)) /* 1.8: late() */ < WAGE[k].x) continue;
        vec4 th = course(k, .5 * (r0 + r1), 1); float own = .25 * (hi.x - lo.x);
        for (int i = 0; i < 5; i++) {
            int n; vec2 q = i == 4 ? .5 * (a + b) : vec2((i & 1) == 0 ? a.x : b.x, i < 2 ? a.y : b.y); vec4 g = ground(k, q, n); if (LOW >= hi.y) continue;
            float top = max(g.w, .5), up = lo.y - g.x; if (top * tallest(th, own) > up) return true;
            if (th.y > 0. && top * max(HEAPED, TALL) > up && top * tallest(th, footing(b0, vec3(WAT[k].x + q.x, g.x + .1, WAT[k].y + q.y))) > up) return true;      // fine cells over wide ones: as high as the dust of these
        }
    }
    return false;
}
void main() {
    int i = int(gl_LocalInvocationIndex);
    if (WHAT == 0) { int k = int(gl_WorkGroupID.x) * 64 + i; if (k < TOUCHED) { int g = touch[4 * k]; uvec2 m = eighthOf(g & 7); atomicOr(live[g >> 3].hold.x, m.x); atomicOr(live[g >> 3].hold.y, m.y); } return; }
    int bi = list[OFS + int(gl_WorkGroupID.x)];
    if (WHAT == 1) {
        if (i < 27) { int n = br[bi].nb[i]; if (i == 13) n = bi; around[i] = uvec3(0, 0, 2); if (n >= 0) around[i] = uvec3(live[n].hold, uint((live[n].fast & farFor(DT)) != 0u)); }
        if (i < 2) woken[i] = 0u;
        barrier();
        ivec3 o = ivec3(i & 3, i >> 2 & 3, i >> 4); bool on = false;
        for (int k = 0; k < 27 && !on; k++) on = holds(bi, o + ivec3(k % 3, k / 3 % 3, k / 9) - 1, false);
        for (int k = 0; k < 125 && !on; k++) { ivec3 d = ivec3(k % 5, k / 5 % 5, k / 25) - 2; if (any(equal(abs(d), ivec3(2)))) on = holds(bi, o + d, true); }
        if (!on && WAVES > 0) { vec3 h = CELL[br[bi].org.w] * 4., lo = (vec3(br[bi].org.xyz * 4 + o)) * h; on = swept(bi, lo, lo + h); }
        if (on) atomicOr(woken[i >> 5], 1u << (i & 31));
        barrier();
        if (i == 0) { live[bi].was = live[bi].awake; live[bi].awake = uvec2(woken[0], woken[1]); }
    } else if (i == 0) {
        uvec2 m = live[bi].awake; for (int k = 0; k < 27; k++) { int n = br[bi].nb[k]; if (n >= 0) m |= live[n].awake; }
        if (br[bi].par >= 0) m |= live[br[bi].par].awake;                   // where the level ends the apron is the parent's
        live[bi].near = live[bi].near << 1 & 6u | uint((m.x | m.y) != 0u); live[bi].hold = uvec2(0); live[bi].fast = (live[bi].fast & 2u) << 1;
    }
}
