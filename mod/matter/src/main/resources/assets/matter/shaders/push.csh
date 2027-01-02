#include common
#include touch
#include vel
#include source
#include pent
// The sources' push on the air and the room their gas needs, in place.
layout(rgba16f, binding = 0) uniform image3D O;
layout(std430, binding = 3) readonly buffer Sums { uint sum[]; };
uniform int ENDS;       // cells.glsl: the faces past the brick's high sides where its level ends
// A cell makes at most so many times its own air anew in a part of a step. A burst's first parts come to two; where the blocks had gone and the cells did not know it yet, all its gas came into the few that were open: 55, and 1900 m/s.
const float MAKES = 4.;
void main() {
    cell(); uint at = gl_LocalInvocationIndex; int only = -1;
    if (ENDS == 1) {
        only = c.z & 7; ivec2 q = c.xy & 7; ivec3 o = oct(eighth); if (only > 2 || o[only] == 0 || br[bi].nb[13 + (only == 0 ? 1 : only == 1 ? 3 : 9)] >= 0) return;
        c = o * 8; c[(only + 1) % 3] += q.x; c[(only + 2) % 3] += q.y; c[only] = 16; ivec3 i = c & 7; i[only] = 7; at = uint(i.x + 8 * i.y + 64 * i.z);
    }
    ivec3 t = tex(bi, c); vec4 a4 = texelFetch(A, t, 0), u = vec4(0); float roofs = 0.; if (a4.w <= 0.) return;
    vec3 mid = pos(bi, vec3(c) + .5), d; bool any_ = false;
    for (int k = 0; k < near; k++) {
        int i = touch[first + k]; uint n = sum[i]; if (n == 0u || !reached(k, at)) continue; Src q = src[i];
        float g = GRAIN / float(n); any_ = true; if (q.gas > 0.) { float w = q.gas * form(q, bi, c, mid, d) * g / DT; u.w += w; if (q.x0 > 0.) roofs += w; }       // gas that needs room: air flows out of the cell at this rate, 1/s
        for (int a = 0; a < 3; a++) if (a4[a] > 0. && (only < 0 || a == only)) { vec3 x = vec3(c) + .5; x[a] -= .5; ivec3 in_ = c; if (only >= 0) in_[only] = 15; float w = form(q, bi, in_, pos(bi, x), d); if (w > 0.) u[a] += w * g * (q.push[a] + q.push.w * d[a]); }
    }
    bool under = VENTS > 0. && roofs > .5 * u.w; u.w = min(u.w, MAKES / DT); if (under) u.w = -u.w;      // pent.glsl
    if (any_) { if (only >= 0) u.w = 0.; u += imageLoad(O, t); u.xyz = clamp(u.xyz, -400., 400.); imageStore(O, t, unrounded(u, t)); }
}
