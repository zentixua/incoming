#include common
#include cells
#include vel
// Matter and heat: one axis of a conservative flux-form semi-Lagrangian step (Lin and Rood 1996) with van Leer slopes;
// each axis divides by the air left in the cell by the axes before it, so even matter stays even.
layout(rgba16f, binding = 0) uniform writeonly image3D O;
layout(rgba16f, binding = 1) uniform writeonly image3D O2;
layout(binding = 3) uniform sampler3D S2;   // mist, thrown grains: extinction 1/m; red and blue of dust and grains times their extinction
layout(binding = 2) uniform sampler3D S;    // soot, fine dust, coarse dust: extinction 1/m; w: buoyancy m/s2
uniform int AX, SEED;
uniform ivec3 DONE;                         // axes already passed
uniform vec4 LAW;                           // fall speed of coarse dust m/s, stable air 1/s2, cooling, fall speed of thrown grains m/s
ivec3 E = ivec3(0); vec3 k = vec3(0);
void place(inout int b, inout ivec3 q) {    // the cell, or the parent cell where the level ends
    if (find(b, q)) return;
    for (int i = 0; i < 7; i++) {
        if (br[b].par < 0) { b = -1; return; }
        q = up(b, q); b = br[b].par;
        if (find(b, q)) return;
    }
    b = -1;
}
// The eight kinds of matter as two columns.
mat2x4 qAt(ivec3 q) { int b = bi; place(b, q); if (b < 0) return mat2x4(0); ivec3 t = tex(b, q); return mat2x4(texelFetch(S, t, 0), texelFetch(S2, t, 0)); }
vec4 uAt(ivec3 q) {
    if (all(greaterThanEqual(q, ivec3(-1))) && all(lessThanEqual(q, ivec3(16)))) return texelFetch(U, tex(bi, q), 0);
    ivec3 q0 = q; int b = bi; place(b, q); if (b < 0) return vec4(wind(pos(bi, vec3(q0) + .5)), 0); return texelFetch(U, tex(b, q), 0);
}
float openAt(ivec3 q, int a) {
    if (all(greaterThanEqual(q, ivec3(-1))) && all(lessThanEqual(q, ivec3(16)))) return texelFetch(A, tex(bi, q), 0)[a];
    int b = bi; place(b, q); if (b < 0) return 1.; return texelFetch(A, tex(b, q), 0)[a];
}
float mass(ivec3 q) {
    vec4 u0 = uAt(q); float m = 1. + u0.w * DT;             // with the gas born in the cell
    for (int a = 0; a < 3; a++) if (DONE[a] == 1) { ivec3 e = ivec3(0); e[a] = 1; m -= (uAt(q + e)[a] - u0[a]) * k[a]; }
    return max(m, .05);
}
vec4 lean(vec4 r, vec4 a, vec4 b) {
    vec4 x = r - a, y = b - r, z = x + y;
    return mix(vec4(0), 2. * x * y / (z + vec4(equal(z, vec4(0)))), greaterThan(x * y, vec4(0)));
}
// Beyond the side of the level the coarser cell holds another body of air than a room apart does: nothing passes there.
bool apart(ivec3 q) {
    ivec3 n = q; int b = bi;
    return !find(b, n) && (int(texelFetch(A, tex(bi, q), 0).w * 255. + .5) & 1) == 0;
}
// Whether nothing passes the low face of q along AX.
bool shut(ivec3 q) { return openAt(q, AX) <= 0. || q[AX] == 0 && apart(q - E) || q[AX] == 16 && apart(q); }
mat2x4 flux(ivec3 q) {                        // through the low face of q along AX, positive upward
    float d = clamp(uAt(q)[AX] * k[AX], -6., 6.);
    if (d == 0. || shut(q)) return mat2x4(0);
    float sg = sign(d), left = abs(d); mat2x4 fl = mat2x4(0);
    ivec3 st = d > 0. ? -E : E, i = d > 0. ? q - E : q;
    for (int n = 0; n < 7 && left > 1e-5; n++) {
        float m = mass(i), t = min(left, m), fr = t / m; mat2x4 r = qAt(i) / m;
        if (fr < .999) {
            mat2x4 a = r, b = r;
            if (!shut(d > 0. ? i : i + E)) a = qAt(i + st) / mass(i + st);
            if (!shut(d > 0. ? i + E : i)) b = qAt(i - st) / mass(i - st);
            for (int j = 0; j < 2; j++) r[j] += .5 * lean(r[j], a[j], b[j]) * (1. - fr);
        }
        fl += r * t; left -= t;
        if (shut(d > 0. ? i : i + E)) break;
        i += st;
    }
    return fl * sg;
}
// Flux through the face between this cell and its neighbour on side sd (-1, 1): where the neighbour is held by finer bricks, the
// sum of what they pass, computed as they compute it, so nothing is lost or made at the edge of a level.
int kidAt(int b, ivec3 f) { ivec3 o = f >> 4; return br[b].child[o.x + 2 * o.y + 4 * o.z]; }
bool covered = false;                               // finer bricks hold this cell: it is overwritten by their average after the step
mat2x4 face(int sd) {
    ivec3 q = sd < 0 ? c : c + E, n = c + sd * E; int b = bi, L = br[bi].org.w;
    if (L > 0 && !covered && find(b, n)) {
        vec3 r = RAT[L - 1]; ivec3 f = n * ivec3(r); int kid = kidAt(b, f);
        if (kid >= 0) {
            f &= 15; if (sd < 0) f[AX] += int(r[AX]);
            int me = bi, i1 = (AX + 1) % 3, i2 = (AX + 2) % 3; vec3 mine = k; mat2x4 sum = mat2x4(0);
            bi = kid; k = DT / CELL[L - 1];
            for (int i = 0; i < int(r[i1]); i++) for (int j = 0; j < int(r[i2]); j++) { ivec3 g = f; g[i1] += i; g[i2] += j; sum += flux(g); }
            bi = me; k = mine; return sum / (r.x * r.y * r.z);
        }
    }
    return flux(q);
}
vec4 grain(vec4 x, int more) {                        // stochastic rounding to half floats: plain rounding loses matter
    vec4 e = exp2(floor(log2(max(abs(x), vec4(6.2e-5)))) - 10.);
    return floor(x / e + rnd(uvec3(br[bi].org.xyz * 16 + c + 40000) + uvec3(SEED, SEED * 7, AX + more))) * e;
}
void main() {
    cell(); E = ivec3(0); E[AX] = 1; k = DT / CELL[br[bi].org.w];
    vec4 a = texelFetch(A, tex(bi, c), 0);
    if (a.w <= 0.) { imageStore(O, tex(bi, c), vec4(0)); imageStore(O2, tex(bi, c), vec4(0)); return; }
    covered = br[bi].org.w > 0 && kidAt(bi, c * ivec3(RAT[br[bi].org.w - 1])) >= 0;
    mat2x4 own = qAt(c), all_ = own + face(-1) - face(1); vec4 q = all_[0], q2 = all_[1];
    if (AX == 1) {
        // coarse dust and grains take their share of the colour down; grains reach the ground and stay there
        float w = LAW.x * k.y, g = min(LAW.w * k.y, 1.); mat2x4 up_ = mat2x4(0); if (!shut(c + E)) up_ = qAt(c + E);
        q.z += w * (up_[0].z - own[0].z); q2.y += g * (up_[1].y - own[1].y);
        q2.zw += up_[1].zw * (w * up_[0].z + g * up_[1].y) / max(up_[0].y + up_[0].z + up_[1].y, 1e-9) - own[1].zw * (w * own[0].z + g * own[1].y) / max(own[0].y + own[0].z + own[1].y, 1e-9);
    }
    if (DONE.x + DONE.y + DONE.z == 2) {
        q.w -= DT * LAW.y * .5 * (uAt(c).y + uAt(c + ivec3(0, 1, 0)).y);
        q.w *= exp(-DT * LAW.z * abs(q.w));
    }
    q.xyz = max(q.xyz, 0.);
    imageStore(O, tex(bi, c), grain(q, 0)); imageStore(O2, tex(bi, c), grain(max(q2, 0.), 3));
}
