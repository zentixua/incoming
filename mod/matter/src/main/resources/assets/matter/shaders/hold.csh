#include common
#include cells
// Trial (Maps.java): the air of a long path, held near what the ordinary steps found there: no faster or slower than the faces round it there by more than so much of what these differ by; beside a shut face just that. Without it the air of a strike ran away over the ground within two seconds.
layout(rgba16f, binding = 0) uniform image3D O;
layout(binding = 1) uniform sampler3D A;
layout(binding = 2) uniform sampler3D STEPS;
uniform float SLACK;
void main() {
    cell(); if (none()) return; ivec3 t = tex(bi, c); vec4 u = imageLoad(O, t); vec3 own = texelFetch(STEPS, t, 0).xyz, lo = own, hi = own; bool shut = false;
    for (int k = -1; k < 2; k++) for (int j = -1; j < 2; j++) for (int i = -1; i < 2; i++) { ivec3 q = c + ivec3(i, j, k); if (any(greaterThan(q, ivec3(16)))) continue; q = tex(bi, q); vec3 v = texelFetch(STEPS, q, 0).xyz; lo = min(lo, v); hi = max(hi, v); if (any(lessThan(texelFetch(A, q, 0).xyz, vec3(1)))) shut = true; }
    vec3 more = SLACK * (hi - lo), r = shut ? own : clamp(u.xyz, lo - more, hi + more);
    if (only >= 0) u[only] = r[only]; else u.xyz = r; imageStore(O, t, u);
}
