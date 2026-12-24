#include common
#include live
#include body
// Aprons: a copy of the neighbour, or the parent level interpolated where the level ends.
layout(local_size_x = 56) in;               // 1736 apron cells of a brick in 31 groups
layout(rgba16f, binding = 0) uniform image3D O;
layout(binding = 0) uniform sampler3D T;
layout(binding = 1) uniform sampler3D A;
layout(binding = 2) uniform sampler3D P;
layout(rgba16f, binding = 1) uniform writeonly image3D O2;
layout(binding = 3) uniform sampler3D T2;
uniform int WHAT;                           // 0: matter, both volumes; 1: velocity; 2: velocity after the pressure step; 3: velocity where the level ends, the rest stands
#define U T
vec4 lin(sampler3D t, int b, vec3 p) { return textureLod(t, (vec3(br[b].base.xyz) + 1. + p) / SZ, 0.); }
// The parent's speed at p from its open faces alone, as in birth.csh; one that a body covers is open and has the body's. A neighbour's faces are its own: this one's
// copy of them may be of the last step.
float open_(int b, vec3 p, int a) {
    ivec3 i = ivec3(floor(p - .5)); vec3 f = p - .5 - vec3(i); float sum = 0., all_ = 0.;
    for (int n = 0; n < 8; n++) { ivec3 o = oct(n), c = i + o; int d = b; find(d, c); ivec3 t = tex(d, c); vec3 w = mix(1. - f, f, vec3(o)); float k = w.x * w.y * w.z; if (whole(d, t, texelFetch(A, t, 0))[a] > 0.) { sum += k * texelFetch(T, t, 0)[a]; all_ += k; } }
    return all_ > 1e-4 ? sum / all_ : 0.;
}
void main() {
    int bi = list[OFS + int(gl_WorkGroupID.x) / 31]; if (WHAT == 0 && live[bi].near == 0u) return;
    int i = (int(gl_WorkGroupID.x) % 31) * 56 + int(gl_LocalInvocationID.x);
    ivec3 q;
    if (i < 648) { q = ivec3(i % 18, (i / 18) % 18, i / 324 * 17); }
    else { i -= 648; q.z = 1 + i / 68; i %= 68; if (i < 36) q.xy = ivec2(i % 18, i / 18 * 17); else { i -= 36; q.xy = ivec2(i / 16 * 17, 1 + i % 16); } }
    ivec3 c = q - 1, n = c; int b = bi; vec4 v;
    if (find(b, n)) { if (WHAT == 3) return; ivec3 t = tex(b, n); v = texelFetch(T, t, 0); if (WHAT == 0) imageStore(O2, tex(bi, c), texelFetch(T2, t, 0)); }
    else {
        vec4 own = texelFetch(A, tex(bi, c), 0), a4 = whole(bi, tex(bi, c), own);
        if (WHAT == 0) {
            vec3 p = vec3(c) + .5; b = br[bi].par; v = vec4(0); vec4 v2 = v;
            if (b >= 0 && a4.w > 0. && (int(a4.w * 255. + .5) & 1) == 1) { p = upf(bi, p); if (locate(b, p)) { v = lin(T, b, p); v2 = lin(T2, b, p); } }      // an even byte: the parent holds other air
            imageStore(O2, tex(bi, c), v2);
        }
        else {
            v = vec4(0);
            for (int a = 0; a < 3; a++) {
                if (a4[a] <= 0.) continue;
                vec3 p = vec3(c) + .5; p[a] -= .5; b = br[bi].par;
                ivec3 in_ = ivec3(greaterThanEqual(c, ivec3(0))) * ivec3(lessThan(c, ivec3(16))); in_[a] = 1;
                if (WHAT == 2 && c[a] == 16 && in_ == ivec3(1)) {   // the outer face of the last cell is this level's own
                    ivec3 e = ivec3(0); e[a] = 1;
                    float g = (texelFetch(P, tex(bi, c), 0).x - texelFetch(P, tex(bi, c - e), 0).x) / CELL[br[bi].org.w][a];
#ifdef SOLID
                    g *= airy(bi, own, a4)[a];
#endif
                    v[a] = imageLoad(O, tex(bi, c))[a] - g;
#ifdef SOLID
                    if (bodied(bi)) v[a] = clamp(v[a], -LIMIT, LIMIT);
#endif
                    continue;
                }
                if (b < 0) { v[a] = wind(pos(bi, p), CELL[br[bi].org.w])[a]; continue; }
                vec3 p1 = upf(bi, p);
                if (locate(b, p1)) { p1[a] += .5; v[a] = open_(b, p1, a); } else v[a] = wind(pos(bi, p), CELL[br[bi].org.w])[a];
            }
        }
    }
    imageStore(O, tex(bi, c), v);
}
