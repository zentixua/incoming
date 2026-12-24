#include common
#include cells
#include vel
#include body
// Velocity along itself: MODE 0 semi-Lagrangian; MODE 1 MacCormack correction, clamped (Selle et al. 2008).
layout(rgba16f, binding = 0) uniform writeonly image3D O;
layout(binding = 2) uniform sampler3D PHI;
uniform int MODE;
vec3 k = vec3(0);
// Whether blocks shut any part of a face of cell q.
bool beside(ivec3 q) {
    const ivec3 X = ivec3(1, 0, 0), Y = ivec3(0, 1, 0), Z = ivec3(0, 0, 1); ivec3 t = tex(bi, q); vec3 lo = whole(bi, t, texelFetch(A, t, 0)).xyz;
    return any(lessThan(lo, vec3(1))) || whole(bi, t + X, texelFetch(A, t + X, 0)).x < 1. || whole(bi, t + Y, texelFetch(A, t + Y, 0)).y < 1. || whole(bi, t + Z, texelFetch(A, t + Z, 0)).z < 1.;
}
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
        float one = texelFetch(PHI, tex(bi, c), 0)[a], back = velComp(PHI, bi, trace(p, v, -1.), a), more = .5 * (own[a] - back);
        // A jet does not close again behind an opening: what the air gained on its way in is lost there (Borda and Carnot). Fastest in the opening itself, it would get that back from
        // the correction, and any lasting draught between walls or hills would go ever faster
        ivec3 e = ivec3(0); e[a] = 1; float w = sign(own[a]);
        if (w * (own[a] - texelFetch(U, tex(bi, c - e), 0)[a]) > 0. && w * (own[a] - texelFetch(U, tex(bi, c + e), 0)[a]) > 0. && (beside(c) || beside(c - e))) more = 0.;
        float f = one + more;
        int b = bi;
        if (!locate(b, q)) { r[a] = texelFetch(PHI, tex(bi, c), 0)[a]; continue; }
        q[a] += .5; ivec3 s = ivec3(floor(q - .5)); float lo = 1e9, hi = -1e9;
        for (int i = 0; i < 8; i++) { float v = texelFetch(U, tex(b, s + oct(i)), 0)[a]; lo = min(lo, v); hi = max(hi, v); }
        r[a] = clamp(f, lo, hi);
    }
    imageStore(O, tex(bi, c), r);
}
