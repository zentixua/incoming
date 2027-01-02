#include common
#include cells
#include body
// What a sweep of the pressure (smooth.csh) needs of a cell and no sweep changes: the gas that comes together in it, and whether it
// has walls: 0 no face open, -1 the same where air may be shut in, 1 all faces open, 2 some of them shut; what is over 2: how it gives way (GIVE).
layout(rg32f, binding = 0) uniform writeonly image3D R;
layout(binding = 0) uniform sampler3D U;
layout(binding = 1) uniform sampler3D A;
layout(binding = 2) uniform sampler3D P;
#include above
const float GIVE = 1. / 16.;            // 1/m2: air beside a body gives way to a pressure instead of letting it grow: in a pocket whose walls move no flow is without divergence
const float SLOT = .25;                 // the same in a slot of one cell, by its height: what a slab drives out of it goes off within two cells
const float SHARE = 1. / 16.;           // and never more of a cell's own openings by their size: coarse air gives way no more than fine
// Air shut in by blocks alone gives way so much less (est.). Hot air under a ceiling is held down by a pressure for as long as it is hot, and by that it gave way like air squeezed by a body, and left its heat there: in a shut pocket in the rock, with nothing
// given, 600 m/s2 became 5000 within a second of steps twice as long, and what was at rest leapt to 150 to 300 m/s. Not at all is too little: where the rock round 96 t went, 1200 m/s and smoke was made.
const float ROOFS = 1. / 64.;
// Whether a shut face stands over the cell in its brick: only such air can be shut in.
bool under() { for (int y = c.y + 1; y <= 16; y++) if (texelFetch(A, tex(bi, ivec3(c.x, y, c.z)), 0).y <= 0.) return true; return false; }
vec4 nx(ivec3 q) { int b = bi; ivec3 n = q; if (find(b, n)) return texelFetch(U, tex(b, n), 0); return texelFetch(U, tex(bi, q), 0); }
void main() {
    cell(); ivec3 t = tex(bi, c); vec3 h = CELL[br[bi].org.w]; const ivec3 X = ivec3(1, 0, 0), Y = ivec3(0, 1, 0), Z = ivec3(0, 0, 1);
    vec4 a = texelFetch(A, t, 0), u = texelFetch(U, t, 0); bool among = roofed(bi);
    // a cell with an open face has a pressure, however little air it holds and if that was rounded to none: without one what goes in by the face comes out nowhere, and ever faster
    vec3 a1 = vec3(texelFetch(A, t + X, 0).x, texelFetch(A, t + Y, 0).y, texelFetch(A, t + Z, 0).z);
    if (a.w <= 0. && a.xyz + a1 == vec3(0)) { imageStore(R, t, vec4(0, among ? -1. : 0., 0, 0)); return; }
    vec3 u1 = vec3(nx(c + X).x, nx(c + Y).y, nx(c + Z).z);
    float kind = 2.; if (all(equal(a.xyz, vec3(1))) && all(equal(a1, vec3(1)))) kind = 1.; else if (a.xyz + a1 == vec3(0)) kind = 0.;
    if (among && kind != 1.) { if (kind < .5) kind = -1.; else if (under()) kind += clamp(ROOFS * SHARE * dot(a.xyz + a1, 1. / (h * h)), 5e-7, ROOFS * GIVE); }     // less than 5e-7 is lost beside the 2
#ifdef SOLID
    if (bodied(bi)) {
        vec3 b = texelFetch(BODY, t, 0).xyz, b1 = vec3(texelFetch(BODY, t + X, 0).x, texelFetch(BODY, t + Y, 0).y, texelFetch(BODY, t + Z, 0).z);
        float took = dot(b + b1, vec3(1)); vec3 slot = (1. - a.xyz) * (1. - a1) / (h * h);      // shut on both sides: narrower than the cells can tell
        if (took > 0.) kind = kind < .5 ? -1. : max(kind, 2. + min(took, 1.) * max(GIVE, SLOT * max(slot.x, max(slot.y, slot.z))));
    }
#endif
    a = whole(bi, t, a); a1 = vec3(whole(bi, t + X, vec4(a1.x)).x, whole(bi, t + Y, vec4(a1.y)).y, whole(bi, t + Z, vec4(a1.z)).z);
    // it gives way to what the pressure is over that of the air round it, the level above: near a great burst that is thousands everywhere, and by its own height every eave drew in air for nothing
    float gives = kind > 2. ? (kind - 2.) * above(bi, c) : 0.;
    imageStore(R, t, vec4(dot((a1 * u1 - a.xyz * u.xyz) / h, vec3(1)) - u.w * a.w - gives, kind, 0, 0));
}
