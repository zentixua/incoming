#include common
// Red-black relaxation of the pressure; closed faces have no flow, missing neighbours are the parent's pressure in the apron. A group takes the
// cells of one colour of an eighth of a brick.
layout(local_size_x = 4, local_size_y = 8, local_size_z = 8) in;
layout(r32f, binding = 0) uniform writeonly image3D O;
layout(rg32f, binding = 1) uniform readonly image3D R;      // parted.csh
layout(binding = 0) uniform sampler3D P;                    // the same volume as O: a sweep reads the other colour only, and its own cells
layout(binding = 1) uniform sampler3D A;
uniform int COL; uniform float OM;
int bi = 0;
float p_(ivec3 q) { int b = bi; ivec3 n = q; if (find(b, n)) return texelFetch(P, tex(b, n), 0).x; return texelFetch(P, tex(bi, q), 0).x; }
void main() {
    bi = list[OFS + int(gl_WorkGroupID.x >> 3)]; ivec3 c = ivec3(gl_LocalInvocationID); c.x = 2 * c.x + ((c.y + c.z + COL) & 1); c += 8 * oct(int(gl_WorkGroupID.x & 7u));
    ivec3 t = tex(bi, c); vec2 r = imageLoad(R, t).xy; if (abs(r.y) < .5) return;
    const ivec3 X = ivec3(1, 0, 0), Y = ivec3(0, 1, 0), Z = ivec3(0, 0, 1);
    vec3 h = CELL[br[bi].org.w], w = 1. / (h * h), lo = vec3(p_(c - X), p_(c - Y), p_(c - Z)), hi = vec3(p_(c + X), p_(c + Y), p_(c + Z)); float s, dg;
    if (r.y < 0.) { s = dot(w, lo + hi); dg = 2. * (w.x + w.y + w.z); r.x = 0.; }      // shut in by a body: what the air round it has, for when it opens
    else if (r.y < 1.5) { s = dot(w, lo + hi); dg = 2. * (w.x + w.y + w.z); }
    else {
        vec3 a = texelFetch(A, t, 0).xyz, a1 = vec3(texelFetch(A, t + X, 0).x, texelFetch(A, t + Y, 0).y, texelFetch(A, t + Z, 0).z);
        s = dot(w, a * lo + a1 * hi); dg = dot(a + a1, w) + (r.y - 2.);
    }
    imageStore(O, t, vec4(mix(texelFetch(P, t, 0).x, (s - r.x) / dg, OM)));
}
