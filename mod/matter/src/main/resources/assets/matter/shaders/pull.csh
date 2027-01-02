#include common
#include cells
#include vel
// Trial (Maps.java): a field of speeds as it was where the air came from, turned and stretched as the air was on its way (the pullback of a covector: Nabizadeh et al. 2022, Sun et al. 2025), plus one that stays where it is.
layout(rgba16f, binding = 0) uniform image3D O;
layout(binding = 2) uniform sampler3D D;
layout(binding = 3) uniform sampler3D STAYS;
uniform vec2 PARTS;          // of what is carried, of what stays
uniform int STRETCHES, CLAMPS, GAS;
void main() {
    cell(); if (none()) return; ivec3 t = tex(bi, c); vec4 a4 = texelFetch(A, t, 0), r = vec4(0), s = texelFetch(STAYS, t, 0); vec3 h = CELL[br[bi].org.w];
    for (int a = 0; a < 3; a++) {
        if (a4[a] <= 0. || only >= 0 && a != only) continue; ivec3 e = ivec3(0); e[a] = 1; vec3 d1 = texelFetch(D, t, 0).xyz, d0 = texelFetch(D, t - e, 0).xyz, p = vec3(c) + .5; p[a] -= .5; p += .5 * (d0 + d1) / h;
        vec3 f = clamp((d1 - d0) / h[a], -1.5, 1.5) * float(STRETCHES); f[a] += 1.; float v = 0.; for (int j = 0; j < 3; j++) v += f[j] * velComp(U, bi, p, j);
        r[a] = PARTS.x * v + PARTS.y * s[a];
        if (CLAMPS == 1) { float lo = s[a], hi = lo; for (int j = 0; j < 3; j++) { ivec3 o = ivec3(0); o[j] = 1; float x = texelFetch(STAYS, t - o, 0)[a], y = c[j] < 16 ? texelFetch(STAYS, t + o, 0)[a] : x; lo = min(lo, min(x, y)); hi = max(hi, max(x, y)); } r[a] = clamp(r[a], lo, hi); }
    }
    vec4 was = imageLoad(O, t); if (GAS == 1) r.w = was.w; if (only >= 0) { was[only] = r[only]; r = was; }
    imageStore(O, t, unrounded(r, t));
}
