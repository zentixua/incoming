#include common
#include body
#include over
// A new brick takes the parent's matter, all of it whatever its blocks are, and velocity.
layout(local_size_x = 6, local_size_y = 6, local_size_z = 6) in;
layout(rgba16f, binding = 0) uniform writeonly image3D M;
layout(rgba16f, binding = 1) uniform image3D V;
layout(r32f, binding = 2) uniform writeonly image3D P;
layout(rgba16f, binding = 3) uniform writeonly image3D M2;
layout(binding = 3) uniform sampler3D S2;
layout(binding = 0) uniform sampler3D U;
layout(binding = 1) uniform sampler3D A;
layout(binding = 2) uniform sampler3D S;
// A cell of the parent with a slope: at d from its middle.
vec4 split(sampler3D t, int b, ivec3 q, vec3 d) {
    vec4 o = texelFetch(t, tex(b, q), 0), m = o;
    for (int a = 0; a < 3; a++) {
        ivec3 e = ivec3(0); e[a] = 1; vec4 l = texelFetch(t, tex(b, q - e), 0), r = texelFetch(t, tex(b, q + e), 0), x = o - l, y = r - o;
        m += d[a] * mix(vec4(0), sign(x) * min(min(abs(x), abs(y)), abs(o) * .5), greaterThan(x * y, vec4(0)));
    }
    return m;
}
uniform int ONLY;       // 1: the velocity alone (Maps.java)
uniform int SEAM;       // 1: the low faces of the new bricks that a brick beside has as its high ones: its air goes on, as past the high side the neighbour's own face stands
int bi = 0;
// Air of a cell that the parent cell's matter may go into: an even byte is a room apart from it.
float air(ivec3 c) { float w = texelFetch(A, tex(bi, c), 0).w; return (int(w * 255. + .5) & 1) == 1 ? w : 0.; }
// The share of the cell in its parent cell's matter, times their number, and where the middle of all that air is. The shares follow the air of these very cells, never the
// parent's: it may know other ground (read at another time, or only guessed here), and by its air matter was made or lost at every birth. Where none has air
// the filled ones hold it until fill() moves it to the nearest open cell.
float share(ivec3 c, vec3 mid, out vec3 at) {
    ivec3 n = ivec3(RAT[br[bi].org.w] + .5), k = ivec3(floor(vec3(c) / vec3(n))) * n; float own = air(c), sum = 0., shut = 0., all_ = 0., many = 0.; at = vec3(0);
    for (int z = 0; z < n.z; z++) for (int y = 0; y < n.y; y++) for (int x = 0; x < n.x; x++) {
        ivec3 i = k + ivec3(x, y, z); if (any(lessThan(i, ivec3(-1))) || any(greaterThan(i, ivec3(16)))) continue;      // of the apron what is there
        many += 1.; float w = air(i); sum += w; at += w * ((vec3(x, y, z) + .5) / vec3(n) - .5);
        float any_ = texelFetch(A, tex(bi, i), 0).w; all_ += any_; if (any_ <= 0.) shut += 1.;
    }
    if (sum > 0.) { at /= sum; return own * many / sum; }
    at = mid; float w = texelFetch(A, tex(bi, c), 0).w; return shut > 0. ? (w <= 0. ? many / shut : 0.) : w * many / all_;
}
void main() {
    int g = int(gl_WorkGroupID.x); bi = list[OFS + g / 27]; g %= 27;
    ivec3 c = ivec3(gl_LocalInvocationID) + 6 * ivec3(g % 3, (g / 3) % 3, g / 9) - 1;
    if (SEAM == 1) {
        if (any(lessThan(c, ivec3(0))) || any(greaterThan(c, ivec3(15))) || all(greaterThan(c, ivec3(0)))) return;
        vec4 u = imageLoad(V, tex(bi, c)), a = texelFetch(A, tex(bi, c), 0);
        for (int x = 0; x < 3; x++) if (c[x] == 0 && a[x] > 0.) { int b = br[bi].nb[13 - (x == 0 ? 1 : x == 1 ? 3 : 9)]; if (b < 0) continue; ivec3 q = c; q[x] = 16; u[x] = imageLoad(V, tex(b, q))[x]; }
        imageStore(V, tex(bi, c), u); return;
    }
    vec4 a4 = texelFetch(A, tex(bi, c), 0), m = vec4(0), m2 = vec4(0), u = vec4(0);
    int b = br[bi].par;
    if (b >= 0) {
        vec3 p = upf(bi, vec3(c) + .5), at; ivec3 q = ivec3(floor(p)); vec3 d = p - vec3(q) - .5; float w = share(c, d, at); q = clamp(q, 0, 15);
        if (w > 0.) { m = split(S, b, q, d - at) * w; m2 = split(S2, b, q, d - at) * w; }
    }
    for (int a = 0; a < 3; a++) {
        if (a4[a] <= 0.) continue;
        vec3 p = vec3(c) + .5; p[a] -= .5; u[a] = wind(pos(bi, p), CELL[br[bi].org.w])[a]; b = br[bi].par;
        if (b >= 0) { p = upf(bi, p); if (locate(b, p)) u[a] = over(U, A, b, p, a, CELL[br[bi].org.w]); }
    }
    if (ONLY == 1) { imageStore(V, tex(bi, c), unrounded(u, tex(bi, c))); return; }
    imageStore(M, tex(bi, c), unrounded(m, tex(bi, c))); imageStore(M2, tex(bi, c), unrounded(m2, tex(bi, c))); imageStore(V, tex(bi, c), unrounded(u, tex(bi, c))); imageStore(P, tex(bi, c), vec4(0));
}
