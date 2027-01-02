#include common
#include cells
// Trial (Maps.java): what the forces of a step gave the air.
layout(rgba16f, binding = 0) uniform image3D O;
layout(binding = 0) uniform sampler3D U;
layout(binding = 1) uniform sampler3D A;
layout(binding = 2) uniform sampler3D WAS;
void main() {
    cell(); if (none()) return; ivec3 t = tex(bi, c); vec4 r = vec4(0), a = texelFetch(A, t, 0); if (!covered()) r.xyz = mix(vec3(0), texelFetch(U, t, 0).xyz - texelFetch(WAS, t, 0).xyz, greaterThan(a.xyz, vec3(0)));
    if (only >= 0) { vec4 o = imageLoad(O, t); o[only] = r[only]; r = o; } imageStore(O, t, r);
}
