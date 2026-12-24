#include common
#include cells
#include vel
#include body
// Velocity along itself: MODE 0 semi-Lagrangian; MODE 1 MacCormack correction, clamped (Selle et al. 2008).
layout(rgba16f, binding = 0) uniform writeonly image3D O;
layout(binding = 2) uniform sampler3D PHI;
uniform int MODE;
const float SLIT = .25;         // a face less open than this is one (est.)
vec3 k = vec3(0);
// v: the velocity at p
vec3 trace(vec3 p, vec3 v, float s) { v = velAt(U, bi, p - .5 * s * k * v); return clamp(p - s * k * v, p - 14., p + 14.); }
void main() {
    cell(); if (MODE == 1 && covered()) return; k = DT / CELL[br[bi].org.w];
    vec4 own = texelFetch(U, tex(bi, c), 0), r = vec4(0); vec4 a4 = whole(bi, tex(bi, c), texelFetch(A, tex(bi, c), 0));
    for (int a = 0; a < 3; a++) {
        if (a4[a] <= 0.) continue;
        vec3 p = vec3(c) + .5; p[a] -= .5;
        // at the middle of its own face its own part is the cell's, the two others the mean of four
        vec3 v = own.xyz; for (int j = 1; j < 3; j++) { int e = (a + j) % 3; v[e] = velComp(U, bi, p, e); }
        vec3 q = trace(p, v, 1.);
        if (MODE == 0) { r[a] = velComp(U, bi, q, a); continue; }
        // a jet out of a slit does not close again: what the air gained on its way in is lost behind it (Borda and Carnot). Corrected, it got that back, and any lasting draught
        // through one made it ever faster
        float f = texelFetch(PHI, tex(bi, c), 0)[a] + .5 * min(a4[a] / SLIT, 1.) * (own[a] - velComp(PHI, bi, trace(p, v, -1.), a));
        int b = bi;
        if (!locate(b, q)) { r[a] = texelFetch(PHI, tex(bi, c), 0)[a]; continue; }
        q[a] += .5; ivec3 s = ivec3(floor(q - .5)); float lo = 1e9, hi = -1e9;
        for (int i = 0; i < 8; i++) { float v = texelFetch(U, tex(b, s + oct(i)), 0)[a]; lo = min(lo, v); hi = max(hi, v); }
        r[a] = clamp(f, lo, hi);
    }
    imageStore(O, tex(bi, c), r);
}
