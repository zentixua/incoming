#include common
#include vel
#include node
#include source
// What the gas carries for the picture's sake, one volume a dispatch. WHAT 0, 1: where the gas of a point was when its phase of
// the detail began, less the point itself (m; Max and Becker 1995), two phases renewed in turn; w: how broken the
// matter is (0..1), made by shear and where matter is given, spent in calm. WHAT 2: colour of the dust times its weight, and the weight.
layout(local_size_x = 10, local_size_y = 10, local_size_z = 5) in;
layout(rgba16f, binding = 0) uniform writeonly image3D O;
layout(binding = 2) uniform sampler3D C;
layout(binding = 3) uniform sampler3D S;
struct Stain { vec4 p, c; };                // place and radius; colour and extinction of dust added this step
layout(std430, binding = 4) readonly buffer Stains { ivec4 nStain; Stain stain[]; };
uniform int WHAT;
uniform int BIRTH;                          // a new brick takes the parent's
uniform float CALM;                         // seconds in which broken matter smooths
layout(binding = 5) uniform sampler2DArray GROUND;     // the blast waves' maps (Waves.java)
layout(binding = 6) uniform sampler2DArray COURSE;
uniform vec4 WAT[16], WAGE[16]; uniform int WAVES;
// Matter is given in turmoil: how broken what this step gives at x is.
float given(vec3 x, vec3 h) {
    float w = 0.;
    for (int i = 0; i < nSrc.x; i++) {
        vec3 d = x - src[i].p.xyz; if (src[i].kind == COLUMN) d -= src[i].ax * clamp(dot(d, src[i].ax) / max(dot(src[i].ax, src[i].ax), 1e-6), 0., 1.);
        bool lay = src[i].kind == DISC || src[i].kind == RING; float r = src[i].p.w * (src[i].kind == BALL ? 1.35 : 1.) + 1.5 * h.x, up = lay ? src[i].high + src[i].p.w * .2 + 1.5 * h.y : r;
        if (abs(d.y) < up && length(lay ? vec3(d.x, 0, d.z) : d) < r) w = 1.;
    }
    for (int k = 0; k < WAVES; k++) {
        vec2 q = x.xz - WAT[k].xy; float r = length(q); if (r >= WAT[k].z) continue;
        vec4 t = texelFetch(COURSE, ivec3(int(r / WAT[k].z * 64.), 0, int(WAT[k].w)), 0); if (WAGE[k].y < t.x || WAGE[k].x > t.x + t.y) continue;
        vec4 g = texelFetch(GROUND, ivec3(ivec2((q / WAT[k].z * .5 + .5) * 128.), int(WAT[k].w)), 0);
        if (x.y > g.x - 2. * h.y && x.y < g.x + max(g.w, .5) + 2. * h.y) w = max(w, .8);
    }
    return w;
}
float load(int b, vec3 c) { vec4 v = textureLod(S, (vec3(br[b].base.xyz) + 1. + clamp(c, -.5, 16.5)) / SZ, 0.); return v.x + v.y + v.z; }
// How broken the matter at p of brick b is: the nodes around weigh by the matter they hold. Clean air has no say, or every
// outline, where air and matter mix, would go smooth first.
float brokenAt(int b, vec3 p) {
    vec3 g = clamp((p + 1.) * .5, 0., 8.999), i = floor(g), f = g - i; float w = 0., s = 1e-9;
    for (int k = 0; k < 8; k++) {
        vec3 o = vec3(oct(k)), t = mix(1. - f, f, o), n = i + o; float a = t.x * t.y * t.z * (load(b, 2. * n - 1.) + 1e-7);
        w += a * texelFetch(C, nodeTexel(b, ivec3(n)), 0).w; s += a;
    }
    return w / s;
}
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
        if (BIRTH == 0 && r.w > 0.) r.w = brokenAt(b, p);
        vec3 here = pos(bi, c); if (BIRTH == 0 && floor(lives(here, WHAT)) != floor(lives(here, WHAT) + LIFE.y)) r.xyz = vec3(0);
        r.xyz -= v;
        if (BIRTH == 0) {
            mat3 d; for (int a = 0; a < 3; a++) { vec3 e = vec3(0); e[a] = 1.; d[a] = (velAt(U, bi, c + e) - velAt(U, bi, c - e)) / (2. * h[a]); }
            vec3 w = vec3(d[1].z - d[2].y, d[2].x - d[0].z, d[0].y - d[1].x);
            r.w = max(r.w * exp(-DT / CALM), max(smoothstep(.08, .8, length(w)), given(pos(bi, c), h)));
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
