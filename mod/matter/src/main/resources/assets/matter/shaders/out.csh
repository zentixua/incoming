#include common
// The matter that rounding left in a moving solid goes out through the nearest side of it, at most DEEP cells; of two as near the one ahead. What finds no
// open way stays where it is until the body has gone on. Where finer bricks are, only they give and take: their mean here went out a second time over the side of their level. WHAT 0: finds the ways; 1: the cells beside take it; 2: it is gone from the body.
layout(local_size_x = 8, local_size_y = 8, local_size_z = 8) in;
layout(rgba16f, binding = 0) uniform image3D M;
layout(rgba16f, binding = 1) uniform image3D N;
layout(rgba16f, binding = 2) uniform writeonly image3D WAY;
layout(binding = 0) uniform sampler3D U;
layout(binding = 1) uniform sampler3D A;
layout(binding = 2) uniform sampler3D W;        // side (0..5: low and high of x, y, z) + 6 * (cells to go - 1) + 1; 0: none
layout(binding = 8) uniform sampler3D BODY;
layout(std430, binding = 7) readonly buffer Solids { int d[]; };
uniform int WHAT;
const int DEEP = 4;
int bi = 0;
bool inside(int b, ivec3 t) { return (br[b].base.w & 2) != 0 && texelFetch(BODY, t, 0).w > .5; }
float open(int b, ivec3 t, int a) { return texelFetch(A, t, 0)[a] + ((br[b].base.w & 2) != 0 ? texelFetch(BODY, t, 0)[a] : 0.); }
void main() {
    bi = d[4 * int(gl_WorkGroupID.x >> 3)]; ivec3 c = ivec3(gl_LocalInvocationID) + 8 * oct(int(gl_WorkGroupID.x & 7u)), t = tex(bi, c); bool in_ = inside(bi, t);
    if (WHAT == 0) {
        float way = 0.; int least = DEEP + 1; float ahead = 0.;
        if (in_ && texelFetch(A, t, 0).w > 0. && !finer(bi, c)) {
            vec3 u = texelFetch(U, t, 0).xyz;
            for (int s = 0; s < 6; s++) {
                int a = s >> 1, sign_ = (s & 1) * 2 - 1; ivec3 e = ivec3(0); e[a] = sign_; int b = bi; ivec3 q = c;
                for (int j = 1; j <= min(least, DEEP); j++) {
                    // the face between: the low one of the upper cell
                    if (sign_ < 0 && open(b, tex(b, q), a) <= 0.) break;
                    q += e; if (!find(b, q)) break;
                    ivec3 x = tex(b, q); if (sign_ > 0 && open(b, x, a) <= 0. || texelFetch(A, x, 0).w <= 0. || finer(b, q)) break;
                    if (inside(b, x)) continue;
                    float f = float(sign_) * u[a]; if (j < least || f > ahead) { least = j; ahead = f; way = float(s + 6 * (j - 1) + 1); }
                    break;
                }
            }
        }
        imageStore(WAY, t, vec4(way)); return;
    }
    if (WHAT == 2) { if (in_ && texelFetch(W, t, 0).x > .5) { imageStore(M, t, vec4(0)); imageStore(N, t, vec4(0)); } return; }
    if (in_) return;
    vec4 m = vec4(0), n = vec4(0);
    for (int s = 0; s < 6; s++) {
        ivec3 e = ivec3(0); e[s >> 1] = 1 - (s & 1) * 2; int b = bi; ivec3 q = c;        // back into the body
        for (int j = 1; j <= DEEP; j++) {
            q += e; if (!find(b, q)) break;
            ivec3 x = tex(b, q); if (!inside(b, x)) break;
            if (int(texelFetch(W, x, 0).x + .5) == s + 6 * (j - 1) + 1) { m += imageLoad(M, x); n += imageLoad(N, x); }
        }
    }
    if (any(greaterThan(abs(m), vec4(0))) || any(greaterThan(abs(n), vec4(0)))) { imageStore(M, t, grown(imageLoad(M, t), m, t)); imageStore(N, t, grown(imageLoad(N, t), n, t)); }
}
