// Billows below the cell. The cell holds e, its densest neighbourhood m. The share e / m is read as the chance that a normal
// threshold is passed; the octaves drawn here are the known part of it, the octaves left to the cell, to the pixel or to
// calm are the unknown part and only soften the edge. So the mean over the detail is e whatever is drawn, and nothing jumps
// where a level or a range begins.
layout(binding = 5) uniform sampler3D C0;       // carried coordinates of two phases; w: how broken the matter is
layout(binding = 6) uniform sampler3D C1;
layout(binding = 7) uniform sampler3D NOISE;
#ifndef TINY
#define TINY 4e-4
#endif
uniform float DETAIL;                           // strength
const vec4 PART = vec4(.25, .125, .0625, .03125);
const vec3 TILE = vec3(1024, 64, 4);
// Spread of each octave of the three tilings at cells and a footprint of these sizes, zero where a tiling has nothing to say; got: their variance together.
void spread(float cell, float foot, float least, out vec4 a[3], out float got) {
    got = 0.; vec4 grow = vec4(.558644, .417544, .312082, .233257) * .95 * pow(4. * cell, -.42);        // PART ^ .42
    const vec3 UP = vec3(18.379174, 5.735820, 1.790050);                                                 // TILE ^ .42
    for (int n = 0; n < 3; n++) {
        a[n] = vec4(0); vec4 l = TILE[n] * PART; if (l.x < least || l.w > 6.5 * cell || l.x < foot) continue;
        vec4 w = UP[n] * grow * smoothstep(vec4(6.5), vec4(3.5), l / cell) * smoothstep(vec4(1.), vec4(2.6), l / foot);
        float s = dot(w, w); if (s < TINY) continue;
        a[n] = w; got += s;
    }
}
// Known part of the threshold at a place whose carried coordinates are x.
float billow(vec3 x, vec4 a[3]) {
    float n = 0.;
    for (int i = 0; i < 3; i++) { if (a[i] == vec4(0)) continue; n += dot(a[i], textureLod(NOISE, x / TILE[i] + TILE[i] * .137, 0.) - .64) * 4.6; READ(1); }
    return n;
}
float broken(float e, float m, float n, float got, float k) {
    float q = clamp(e / max(m, 1e-6), .004, .996), known = min(got * k * k, .985); n *= k * sqrt(known / max(got * k * k, 1e-6));
    return m / (1. + exp(-(log(q / (1. - q)) + 1.7 * n) / sqrt(1. - known)));
}
#ifdef UNROLL
struct Octaves { vec4 a, b, c; };
vec4 weights(float tile, float up_, vec4 grow, float cell, float foot, float least, inout float got) {
    vec4 l = tile * PART; if (l.x < least || l.w > 6.5 * cell || l.x < foot) return vec4(0);
    vec4 w = up_ * grow * smoothstep(vec4(6.5), vec4(3.5), l / cell) * smoothstep(vec4(1.), vec4(2.6), l / foot);
    float s = dot(w, w); if (s < TINY) return vec4(0);
    got += s; return w;
}
Octaves spread(float cell, float foot, float least, out float got) {
    got = 0.; vec4 grow = vec4(.558644, .417544, .312082, .233257) * .95 * pow(4. * cell, -.42); Octaves o;
    o.a = weights(1024., 18.379174, grow, cell, foot, least, got); o.b = weights(64., 5.735820, grow, cell, foot, least, got); o.c = weights(4., 1.790050, grow, cell, foot, least, got); return o;
}
#ifndef MIP
#define MIP 0.
#endif
// Four texels of the volume make its finest lobe: where that octave is not drawn, half of them do, and so on.
float lod(vec4 w) { return MIP * (w.w > .0 ? 0. : w.z > 0. ? 1. : 2.); }
float billow(vec3 x, Octaves o) {
    float n = 0.;
    if (o.a != vec4(0)) { n += dot(o.a, textureLod(NOISE, x * (1. / 1024.) + 140.288, lod(o.a)) - .64); READ(1); }
    if (o.b != vec4(0)) { n += dot(o.b, textureLod(NOISE, x * (1. / 64.) + 8.768, lod(o.b)) - .64); READ(1); }
    if (o.c != vec4(0)) { n += dot(o.c, textureLod(NOISE, x * .25 + .548, lod(o.c)) - .64); READ(1); }
    return n * 4.6;
}
#endif
