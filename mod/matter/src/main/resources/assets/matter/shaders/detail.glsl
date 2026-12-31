// Billows below the cell. The cell holds e, its densest neighbourhood m. The share e / m is read as the chance that a normal
// threshold is passed; the octaves drawn here are the known part of it, the octaves left to the cell, to the pixel or to
// calm are the unknown part and only soften the edge. So the mean over the detail is e whatever is drawn, and nothing jumps
// where a level or a range begins.
layout(binding = 5) uniform sampler3D C0;       // the two parcels nearest to a node at the time shown (place.csh): the way to each; w of the first: how broken the matter is
layout(binding = 6) uniform sampler3D C1;       // and its place in the noise
layout(binding = 10) uniform sampler3D Q0;
layout(binding = 11) uniform sampler3D Q1;
layout(binding = 7) uniform sampler3D NOISE;
uniform float DETAIL;                           // strength
const vec4 PART = vec4(.25, .125, .0625, .03125);
// Spread of each octave of the tilings at 1024, 64 and 4 m, zero where one has nothing to say. Cells too small for the first have one at 1/4 m in its
// place: lumps down to 8 mm close to the eye, where one of 12 cm is a hundred pixels wide and the matter looked polished. Three by name: read by index they cost a card a tenth of the march.
// Cells wider than BROAD, in the clouds kilometres high alone, have lumps of half a kilometre and more: a tiling of 16 km in place of the 4 m one, whose
// lumps are below a pixel there.
const float BROAD = 80.;
// presentation: share of the lumps' spread in cells of a hundred metres. There the band of half filled cells round a cloud is hundreds of metres wide,
// wider than the cloud's own billows, and lumps by the whole spread stood in it as scraps torn off a ragged cap; by this share they stay on the cloud.
#ifndef VAST
const float HOLDS = .47, HOLD0 = 30., HOLD1 = 100.;
#else
const float HOLDS = .6, HOLD0 = 15., HOLD1 = 60.;
// presentation: share of lumps 256, 128, 64 and 32 m wide in those clouds. On film a cap of 900 m is covered by round knobs 60 to 130 m wide, not by larger patches.
const vec4 KNOBBED = vec4(.9, 1.8, 1.2, .7);
// One law for all else in and round such clouds, the cap whose fire is out (`great` over 1, march.csh) and the dust on the ground: the engine's motion makes what is wider than LAID cells, drawn is only what is narrower, each lump
// as high as it is wide, by the same share. A lump moves an edge by its weight times the cell, so by a weight in cells it has the same height in metres whatever the cells. By weights near one another every size stood out alike: a brain
// on the cap, bristle on the dust.
const float LAID = 4., RELIEF = 1.75;
// And in a cap still young, of cells up to YOUNG m: its knobs are a fifth of its radius too. By those of the grown one it stood in a few large patches of light and shade.
const vec4 KNOBS0 = vec4(0., .5, 1.8, 1.4); const float YOUNG = 35., GROWN = 80.;
// How far what the ray meets is the dust that lies round such a cloud, 0 to 1 (march.csh).
float lies = 0., soft = 0.;                      // soft: the same in cells of any size, lies only in those over 5 m
// presentation: that dust has soft edges: so much of its lumps' spread is taken for known, the rest softens them (`spread`). Known whole they ended as sharp as smoke's, and under any light every small one had
// a bright hem: moss, where the film has a mass of soft clubs. The lumps are the same, nothing is blurred
const float EDGES = .88;
float full = 0.;                                // the cells' own size where the lumps are drawn as in smaller ones: up to what is lost in them
#endif
// Kept through a ray's way in an eighth as half floats, two in a number: twelve registers less six are more rays at once on the card (matter-picture.md).
struct Octaves { uvec2 a, b, c; };
uniform uint NIL;                               // 0. A compiler that knew it would undo the packing and keep all eight halves whole
uvec2 packed_(vec4 w) { return uvec2(packHalf2x16(w.xy), packHalf2x16(w.zw)) ^ NIL; }
vec4 whole(uvec2 w) { return vec4(unpackHalf2x16(w.x), unpackHalf2x16(w.y)); }
bool broads(float cell, float foot) { return TOP > 7 && cell > BROAD && foot > 1.; }
bool small(float cell) { return cell < 4.5; }
// of one tiling, up_ its size ^ .42; got: the variance of all together
vec4 weights(float tile, float up_, vec4 grow, float great, float cell, float foot, float least, inout float got) {
    float most = cell;
#ifdef VAST
    most = clamp(full, cell, 2. * cell);         // no wider: a lump of 128 m in a layer of dust forty deep was a black pit hundreds of metres long with a level edge
#endif
    vec4 l = tile * PART; if (l.x < least || l.w > 6.5 * most || l.x < foot) return vec4(0);
    vec4 w = up_ * grow * smoothstep(vec4(6.5), vec4(3.5), l / most) * smoothstep(vec4(1.), vec4(2.6), l / foot);
#ifdef VAST
    if (tile > 500.) w *= mix(vec4(1.), tile < 2000. ? mix(KNOBS0, KNOBBED, smoothstep(YOUNG, GROWN, cell)) : vec4(0.), tile < 2000. ? min(great, 2. - great) : min(great, 1.));
    w *= mix(vec4(1.), RELIEF / LAID * l / (cell * up_ * grow), max(lies, clamp(great - 1., 0., 1.)));       // as a share of the weight before: written as a mean of the two it takes 96 registers to 109 by night
#endif
    float s = dot(w, w); if (s < 4e-4) return vec4(0);
    got += s; return w * mix(1., HOLDS, smoothstep(HOLD0, HOLD1, cell));
}
// cell: the size the lumps are drawn below, by the nodes (light.csh).
Octaves spread(float great, float cell, float foot, float least, out float got) {
    got = 0.; vec4 grow = vec4(.558644, .417544, .312082, .233257) * .95 * pow(4. * cell, -.42); Octaves o;
    vec4 a = small(cell) ? weights(.25, .558644, grow, great, cell, foot * 4., least, got) : weights(1024., 18.379174, grow, great, cell, foot, least, got), b = weights(64., 5.735820, grow, great, cell, foot, least, got),
         c = broads(cell, foot) ? weights(16384., 58.892700, grow, great, cell, foot, least, got) : weights(4., 1.790050, grow, great, cell, foot, least, got);
#ifdef VAST
    { float most = mix(max(got, .985), EDGES, soft); if (got > most) { most /= got; got *= most; most = sqrt(most); a *= most; b *= most; c *= most; } }      // here, once a brick: kept for each sample `soft` takes 96 registers to 112
#endif
    o.a = packed_(a); o.b = packed_(b); o.c = packed_(c); return o;
}
#ifdef VAST
float knobs = 0.;                               // billow's lumps of the widest tiling alone, 256 to 32 m: the shape that takes the light
#endif
// Known part of the threshold at a place whose carried coordinates are x.
float billow(vec3 x, Octaves o, float cell, float foot) {
    float n = 0.;
    if (o.a != uvec2(0)) { n += dot(whole(o.a), textureLod(NOISE, x * (small(cell) ? 4. : 1. / 1024.) + 140.288, 0.) - .64); READ(1); }
#ifdef VAST
    knobs = n * 4.6;
#endif
    if (o.b != uvec2(0)) { n += dot(whole(o.b), textureLod(NOISE, x * (1. / 64.) + 8.768, 0.) - .64); READ(1); }
    if (o.c != uvec2(0)) { n += dot(whole(o.c), textureLod(NOISE, x * (broads(cell, foot) ? 1. / 16384. : .25) + .548, 0.) - .64); READ(1); }
    return n * 4.6;
}
#ifdef VAST
// The lumps of the widest tiling (`knobs`) half as wide, for the cracks in the fire of a ball half as large (march.csh): by those of a great one a ball of 5 kt had seven across, and was a disc of light and dark squares.
// A reading of its own: taken from those of billow() and kept until there they take the march from 128 registers to 144.
float finer(vec3 x) { READ(1); return 4.6 * dot(textureLod(NOISE, x * (1. / 512.) + 140.288, 0.) - .64, KNOBS0); }
#endif
// The threshold is no rarer than one in 250: a thinner share has the same lumps, thinner by as much. Without that the merest trace beside dense dust was
// drawn as a 250th of it, and in cells of a hundred metres that is a dark cloud where there is none.
float broken(float e, float m, float n, float got, float k) {
    float r = e / max(m, 1e-6), q = clamp(r, .004, .996), known = min(got * k * k, .985); n *= k * sqrt(known / max(got * k * k, 1e-6));
    return m * min(r * 250., 1.) / (1. + exp(-(log(q / (1. - q)) + 1.7 * n) / sqrt(1. - known)));
}
