#include common
#include cells
#include vel
#include body
#include over
// Velocity along itself: MODE 0 semi-Lagrangian; MODE 1 MacCormack correction, clamped (Selle et al. 2008).
layout(rgba16f, binding = 0) uniform image3D O;
layout(binding = 2) uniform sampler3D PHI;
uniform int MODE;
uniform int LOOSE;      // trial: the correction is not held between the speeds round the place it came from
vec3 k = vec3(0);
// Whether blocks shut any part of a face of cell q.
bool beside(ivec3 q) {
    ivec3 t = tex(bi, q); if (any(lessThan(whole(bi, t, texelFetch(A, t, 0)).xyz, vec3(1)))) return true;
    for (int a = 0; a < 3; a++) if (a != only || q[a] < 16) { ivec3 e = t; e[a]++; if (whole(bi, e, texelFetch(A, e, 0))[a] < 1.) return true; }     // the apron ends there
    return false;
}
// Whether the brick with its apron knows the speed along a at p.
bool mine(vec3 p, int a) { vec3 lo = vec3(-.5), hi = vec3(16.5); lo[a] = -1.; hi[a] = 16.; return all(greaterThanEqual(p, lo)) && all(lessThanEqual(p, hi)); }
float own_(sampler3D t, vec3 p, int a) { p[a] += .5; return lin(t, bi, p)[a]; }
float far_(sampler3D t, vec3 p, int a) {
    int b = bi; if (!locate(b, p)) return wind(pos(b, p), CELL[br[b].org.w])[a];
    if (br[b].org.w != br[bi].org.w) return over(t, A, b, p, a, CELL[br[bi].org.w]);
    p[a] += .5; return lin(t, b, p)[a];
}
// The speed along a at p. Where the level ends it goes over into the coarser one's within a cell, on every side alike: taken from there at once, the air that came in lost
// at every step, however short, what the last face knew.
float speed(sampler3D t, vec3 p, int a) {
    if (mine(p, a)) return own_(t, p, a);
    vec3 q = p; q[a] = 16.; if (p[a] > 16. && p[a] < 17. && mine(q, a) && br[bi].nb[13 + (a == 0 ? 1 : a == 1 ? 3 : 9)] < 0) { float o = own_(t, q, a); q[a] = 17.; return mix(o, far_(t, q, a), p[a] - 16.); }
    return far_(t, p, a);
}
// v: the velocity at p
vec3 trace(vec3 p, vec3 v, float s) { vec3 q = p - .5 * s * k * v; v = vec3(speed(U, q, 0), speed(U, q, 1), speed(U, q, 2)); return clamp(p - s * k * v, p - 14., p + 14.); }
void main() {
    cell(); if (none()) return; if (MODE == 1 && covered()) return; k = DT / CELL[br[bi].org.w];
    vec4 own = texelFetch(U, tex(bi, c), 0), r = vec4(0); vec4 a4 = whole(bi, tex(bi, c), texelFetch(A, tex(bi, c), 0));
    for (int a = 0; a < 3; a++) {
        if (a4[a] <= 0. || only >= 0 && a != only) continue;
        vec3 p = vec3(c) + .5; p[a] -= .5;
        // at the middle of its own face its own part is the cell's, the two others the mean of four
        vec3 v = own.xyz; for (int j = 1; j < 3; j++) { int e = (a + j) % 3; v[e] = own_(U, p, e); }
        vec3 q = trace(p, v, 1.);
        if (MODE == 0) { r[a] = speed(U, q, a); continue; }
        vec3 on = trace(p, v, -1.); float one = texelFetch(PHI, tex(bi, c), 0)[a], back = speed(PHI, on, a), more = .5 * (own[a] - back);
        // A jet does not close again behind an opening: what the air gained on its way in is lost there (Borda and Carnot). Fastest in the opening itself, it would get that back from
        // the correction, and any lasting draught between walls or hills would go ever faster
        ivec3 e = ivec3(0); e[a] = 1; float w = sign(own[a]);
        if (w * (own[a] - texelFetch(U, tex(bi, c - e), 0)[a]) > 0. && w * (own[a] - (only < 0 ? texelFetch(U, tex(bi, c + e), 0)[a] : speed(U, p + vec3(e), a))) > 0. && (beside(c) || beside(c - e))) more = 0.;
        // It knows the error of the way by going there and back, and so only where the two are alike: round an opening, where the air turns or is drawn in by more than a cell in a step, they end elsewhere, and what it gave back was speed of other air.
        // A steady blow out of a hole at 100 m/s ran at 190, and that of 10 t in a hall was torn into single cells at 250. Whole up to a cell apart, none from two on (est.). Only in bricks where some air is under a roof, for there are the openings: a cloud on open land keeps its shape.
        if (roofed(bi)) more *= any(greaterThan(max(abs(p - q), abs(on - p)), vec3(13.99))) ? 0. : clamp(2. - length(2. * p - q - on), 0., 1.);      // a way cut short (trace) says nothing of where it ends
        float f = one + more;
        int b = bi; bool own1 = mine(q, a) && q[a] >= 0.;
        if (!own1 && (!locate(b, q) || br[b].org.w != br[bi].org.w)) { r[a] = one; continue; }      // the coarser cells round it are no bounds for finer ones
        q[a] += .5; ivec3 s = min(ivec3(floor(q - .5)), 15); float lo = 1e9, hi = -1e9;
        for (int i = 0; i < 8; i++) { float v = texelFetch(U, tex(b, s + oct(i)), 0)[a]; lo = min(lo, v); hi = max(hi, v); }
        r[a] = LOOSE == 1 ? f : clamp(f, lo, hi);
    }
    if (only >= 0) { vec4 o = imageLoad(O, tex(bi, c)); o[only] = r[only]; r = o; }
    imageStore(O, tex(bi, c), unrounded(r, tex(bi, c)));
}
