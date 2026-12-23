layout(binding = 0) uniform sampler3D U;    // face velocities, m/s; w: gas made here, 1/s
layout(binding = 1) uniform sampler3D A;    // openness of the low faces; w: air
vec4 lin(sampler3D t, int b, vec3 p) { return textureLod(t, (vec3(br[b].base.xyz) + 1. + p) / SZ, 0.); }
vec3 velAt(sampler3D t, int b, vec3 p) {
    if (!locate(b, p)) return wind(pos(b, p), CELL[br[b].org.w].x);
    return vec3(lin(t, b, p + vec3(.5, 0, 0)).x, lin(t, b, p + vec3(0, .5, 0)).y, lin(t, b, p + vec3(0, 0, .5)).z);
}
float velComp(sampler3D t, int b, vec3 p, int a) {
    if (!locate(b, p)) return wind(pos(b, p), CELL[br[b].org.w].x)[a];
    p[a] += .5;
    return lin(t, b, p)[a];
}
vec4 uF(int b, ivec3 c) {
    if (find(b, c)) return texelFetch(U, tex(b, c), 0);
    return texelFetch(U, tex(b, clamp(c, -1, 16)), 0);
}
vec4 aF(int b, ivec3 c) { return texelFetch(A, tex(b, clamp(c, -1, 16)), 0); }
