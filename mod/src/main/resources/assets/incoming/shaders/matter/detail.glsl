// Billows below the cell. The cell holds e, its densest neighbourhood m. The share e / m is read as the chance that a normal
// threshold is passed; the octaves drawn here are the known part of it, the octaves left to the cell, to the pixel or to
// calm are the unknown part and only soften the edge. So the mean over the detail is e whatever is drawn, and nothing jumps
// where a level or a range begins.
layout(binding = 5) uniform sampler3D C0;       // carried coordinates of two phases; w: how broken the matter is
layout(binding = 6) uniform sampler3D C1;
layout(binding = 7) uniform sampler3D NOISE;
uniform vec4 PHASE;                             // share of the second phase, seeds of both, strength
const vec4 PART = vec4(.25, .125, .0625, .03125);
vec4 weights(float tile, float cell, float foot) {      // spread of each octave at cells and a footprint of these sizes
    vec4 l = tile * PART;
    return 1.05 * pow(l / (4. * cell), vec4(.42)) * smoothstep(vec4(6.5), vec4(3.5), l / cell) * smoothstep(vec4(1.), vec4(2.6), l / foot);
}
// Known part of the threshold at a place whose carried coordinates are x0, x1; got adds up its variance.
float billow(vec3 x0, vec3 x1, float cell, float foot, float least, inout float got) {
    float n = 0., w0 = sqrt(1. - PHASE.x), w1 = sqrt(PHASE.x);
    for (float tile = 1024.; tile > 2.; tile *= .0625) {
        if (tile * .25 < least) break;
        vec4 a = weights(tile, cell, foot); float s = dot(a, a); if (s < 4e-4) continue;
        vec4 v = vec4(0);
        if (w0 > .05) { v += w0 * (textureLod(NOISE, x0 / tile, 0.) - .65); READ(1); }
        if (w1 > .05) { v += w1 * (textureLod(NOISE, x1 / tile + .37, 0.) - .65); READ(1); }
        n += dot(a, v) * 4.; got += s;
    }
    return n;
}
float broken(float e, float m, float n, float got, float k) {
    float q = clamp(e / max(m, 1e-6), .004, .996), known = min(got * k * k, .985); n *= k * sqrt(known / max(got * k * k, 1e-6));
    return m / (1. + exp(-(log(q / (1. - q)) + 1.7 * n) / sqrt(1. - known)));
}
