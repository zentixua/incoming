#include common
#include cells
// Red-black relaxation of the pressure; closed faces have no flow, missing neighbours are the parent's pressure in the apron.
layout(r32f, binding = 0) uniform coherent image3D P;
layout(binding = 0) uniform sampler3D U;
layout(binding = 1) uniform sampler3D A;
uniform int COL; uniform float OM;
float p_(ivec3 q) { int b = bi; ivec3 n = q; if (find(b, n)) return imageLoad(P, tex(b, n)).x; return imageLoad(P, tex(bi, q)).x; }
vec4 nx(sampler3D t, ivec3 q) { int b = bi; ivec3 n = q; if (find(b, n)) return texelFetch(t, tex(b, n), 0); return texelFetch(t, tex(bi, q), 0); }
void main() {
    cell(); if (((c.x + c.y + c.z) & 1) != COL) return;
    vec3 h = CELL[br[bi].org.w], w = 1. / (h * h);
    vec4 a = texelFetch(A, tex(bi, c), 0), u = texelFetch(U, tex(bi, c), 0);
    const ivec3 X = ivec3(1, 0, 0), Y = ivec3(0, 1, 0), Z = ivec3(0, 0, 1);
    vec3 a1 = vec3(texelFetch(A, tex(bi, c + X), 0).x, texelFetch(A, tex(bi, c + Y), 0).y, texelFetch(A, tex(bi, c + Z), 0).z);
    vec3 u1 = vec3(nx(U, c + X).x, nx(U, c + Y).y, nx(U, c + Z).z);
    float dg = dot(a.xyz + a1, w); if (dg < 1e-5 || a.w <= 0.) return;
    float s = w.x * (a.x * p_(c - X) + a1.x * p_(c + X)) + w.y * (a.y * p_(c - Y) + a1.y * p_(c + Y)) + w.z * (a.z * p_(c - Z) + a1.z * p_(c + Z));
    float div = dot((a1 * u1 - a.xyz * u.xyz) / h, vec3(1)) - u.w * a.w;
    float o = imageLoad(P, tex(bi, c)).x;
    imageStore(P, tex(bi, c), vec4(mix(o, (s - div) / dg, OM)));
}
