#include common
#include vel
#include node
// What the gas carries for the picture's sake, one volume a dispatch. WHAT 0, 1: where the gas of a point was when its phase of
// the detail began, less the point itself (m; Max and Becker 1995), two phases renewed in turn; w of phase 0: how broken the
// matter is (0..1), made by shear and spent in calm. WHAT 2: colour of the dust times its weight, and the weight.
layout(local_size_x = 10, local_size_y = 10, local_size_z = 5) in;
layout(rgba16f, binding = 0) uniform writeonly image3D O;
layout(binding = 2) uniform sampler3D C;
layout(binding = 3) uniform sampler3D S;
struct Stain { vec4 p, c; };                // place and radius; colour and extinction of dust added this step
layout(std430, binding = 4) readonly buffer Stains { ivec4 nStain; Stain stain[]; };
uniform int WHAT;
uniform int BIRTH;                          // a new brick takes the parent's
uniform int RENEW;                          // this phase starts again
uniform float CALM;                         // seconds in which broken matter smooths
void main() {
    int g = int(gl_WorkGroupID.x), bi = list[OFS + g / 2]; ivec3 q = ivec3(gl_LocalInvocationID) + ivec3(0, 0, 5 * (g & 1));
    vec3 c = vec3(q) * 2. - 1., p = c, v = vec3(0), h = CELL[br[bi].org.w]; vec4 r = vec4(0); int b = bi;
    if (BIRTH == 1) { b = br[bi].par; if (b < 0) { imageStore(O, nodeTexel(bi, q), vec4(0)); return; } p = upf(bi, p); }
    else {
        v = velAt(U, bi, p) * DT;
        v = velAt(U, bi, p - .5 * v / h) * DT; p -= clamp(v / h, -14., 14.);
    }
    if (locate(b, p)) r = textureLod(C, nodeAt(b, p), 0.);
    if (WHAT < 2) {
        if (RENEW == 1) r.xyz = vec3(0);
        r.xyz -= v;
        if (WHAT == 0 && BIRTH == 0) {
            mat3 d; for (int a = 0; a < 3; a++) { vec3 e = vec3(0); e[a] = 1.; d[a] = (velAt(U, bi, c + e) - velAt(U, bi, c - e)) / (2. * h[a]); }
            vec3 w = vec3(d[1].z - d[2].y, d[2].x - d[0].z, d[0].y - d[1].x);
            r.w = max(r.w * exp(-DT / CALM), smoothstep(.12, 1.1, length(w)));
        }
    } else if (BIRTH == 0) {
        vec3 x = pos(bi, c); vec2 have = textureLod(S, (vec3(br[bi].base.xyz) + 1. + c) / SZ, 0.).yz;
        for (int i = 0; i < nStain.x; i++) {
            vec3 e = x - stain[i].p.xyz; float a = stain[i].c.w * exp(-2.5 * dot(e, e) / (stain[i].p.w * stain[i].p.w));
            if (a > 1e-5) r = mix(r, vec4(stain[i].c.rgb, 1), a / (a + have.x + have.y));
        }
    }
    imageStore(O, nodeTexel(bi, q), r);
}
