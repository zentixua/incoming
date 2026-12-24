#include common
#include cells
#include live
#include body
// Averages of the finer level into its parents. WHAT 0: matter; 1: velocity on faces, weighted by their open share; 2: the same before the pressure. Then a
// face past the high side of a finer brick is this level's own: the brick's apron still has the last step's there, and a face that kept it had only
// the pressure's pushes, never the air that carries it on or the ground that stops it: in a shaft between houses 1000 m/s within a second.
layout(rgba16f, binding = 0) uniform image3D O;
layout(binding = 0) uniform sampler3D T;
layout(binding = 1) uniform sampler3D A;
layout(rgba16f, binding = 1) uniform writeonly image3D O2;      // the matter's other volume goes with it
layout(binding = 3) uniform sampler3D T2;
uniform int WHAT;
int kid(ivec3 q, out ivec3 k, vec3 r) {     // child brick of parent cell q and the first of its cells there
    int b = bi; k = ivec3(0);
    if (!find(b, q)) return -1;
    ivec3 f = q * ivec3(r), o = f >> 4; k = f & 15;
    return br[b].child[o.x + 2 * o.y + 4 * o.z];
}
void main() {
    int b0 = list[OFS + int(gl_WorkGroupID.x >> 3)]; if (WHAT == 0 && (br[b0].kids == 0 || live[b0].near == 0u)) return;
    vec3 r = RAT[br[b0].org.w - 1]; ivec3 at = oct(int(gl_WorkGroupID.x & 7u)) * 8, none; bi = b0;
    if (kid(at, none, r) < 0 && (WHAT != 1 || kid(at - ivec3(1, 0, 0), none, r) < 0 && kid(at - ivec3(0, 1, 0), none, r) < 0 && kid(at - ivec3(0, 0, 1), none, r) < 0)) return;   // an eighth has one finer brick or none
    cell(); ivec3 n = ivec3(r), k; int b = kid(c, k, r);
    bool plain = b >= 0 && !walled(b);      // no wall parts its air: one filtered read is the mean
    if (WHAT == 0) {
        if (b < 0) return;
        if (plain) { vec3 p = (vec3(tex(b, k)) + .5 * r) / SZ; imageStore(O, tex(bi, c), textureLod(T, p, 0.)); imageStore(O2, tex(bi, c), textureLod(T2, p, 0.)); return; }
        // the matter of a room apart, or of air over a roof, is not in the air this cell keeps: a finer brick made of it later would let it in
        vec4 s = vec4(0), s2 = s; for (int z = 0; z < n.z; z++) for (int y = 0; y < n.y; y++) for (int x = 0; x < n.x; x++) { ivec3 t = tex(b, k + ivec3(x, y, z)); if ((int(texelFetch(A, t, 0).w * 255. + .5) & 1) == 1) { s += texelFetch(T, t, 0); s2 += texelFetch(T2, t, 0); } }
        float w = 1. / float(n.x * n.y * n.z); imageStore(O, tex(bi, c), s * w); imageStore(O2, tex(bi, c), s2 * w);
    } else {
        vec4 s = imageLoad(O, tex(bi, c)), op = whole(bi, tex(bi, c), texelFetch(A, tex(bi, c), 0)); bool any_ = b >= 0;
        for (int a = 0; a < 3; a++) {
            int f = b; ivec3 q = k;
            if (f < 0) { if (WHAT == 2) continue; ivec3 e = ivec3(0); e[a] = 1; f = kid(c - e, q, r); if (f < 0) continue; any_ = true; q[a] += n[a]; }
            if (op[a] <= 0.) { s[a] = 0.; continue; }
            float v = 0., w = 0., g_ = 0.; int i1 = (a + 1) % 3, i2 = (a + 2) % 3;
            for (int i = 0; i < n[i1]; i++) for (int j = 0; j < n[i2]; j++) {
                ivec3 g = q; g[i1] += i; g[i2] += j; float o = whole(f, tex(f, g), texelFetch(A, tex(f, g), 0))[a]; v += o * texelFetch(T, tex(f, g), 0)[a]; w += 1.; g_ += o;
            }
            s[a] = v / max(w * op[a], max(g_, 1e-4));  // never faster than the fine faces, where the levels read the blocks differently
        }
        if (!any_) return;
        if (b >= 0) { float v = 0.; for (int z = 0; z < n.z; z++) for (int y = 0; y < n.y; y++) for (int x = 0; x < n.x; x++) { ivec3 g = k + ivec3(x, y, z); float o = texelFetch(A, tex(b, g), 0).w; v += o * texelFetch(T, tex(b, g), 0).w; }
            s.w = op.w > 0. ? v / (float(n.x * n.y * n.z) * op.w) : 0.; }      // the same gas: a hole of a block is far less air than the least a coarse cell can tell
        imageStore(O, tex(bi, c), s);
    }
}
