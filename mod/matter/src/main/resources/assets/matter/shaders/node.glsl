// What the picture needs about the gas, on nodes two cells apart: 10^3 a brick with the apron, node q at cell corner 2 q - 1.
ivec3 nodeTexel(int b, ivec3 q) { return br[b].base.xyz / 18 * 10 + q; }
vec3 nodeAt(int b, vec3 c) { return (vec3(br[b].base.xyz / 18 * 10) + .5 + (c + 1.) * .5) / (SZ / 18. * 10.); }   // c: cells of brick b
// The picture holds two solutions, the time shown lies between them (MatterPicture): a volume it keeps has two halves in z, one for each. The half's
// first node, and a place 0..1 in one half as the whole volume knows it; high: 0 or 1.
ivec3 inHalf(ivec3 t, int high) { return t + ivec3(0, 0, high * int(SZ.z / 18. * 10. + .5)); }
vec3 halfAt(vec3 t, int high) { return vec3(t.xy, (t.z + float(high)) * .5); }
// The detail's two phases begin again in turn, each once a life, on another piece of the noise and while it has no share. The cloud never changes its face at
// once: each lump turns from the phase that leaves to the other at a moment of its own (moment), quickly, for two pieces mixed blur.
// There are two such pairs (Neyret 2003): one lives long and is what is seen wherever its lumps are whole, the other begins again soon and stands in where the flow
// has drawn those out (torn, coords.csh). One life for the whole cloud went by its fastest gas: a jet in a house changed the face of the calm smoke over it five times a second.
const float SPREAD = .85;   // of a turn, which takes half a life less a step: over so much of it the lumps' moments lie, the rest one lump takes to turn
// Of a lump's turn the moment it comes at, 0..1: by waves of six metres that go with the phase that leaves, whose way to here is y. The same in every
// level up to cells of a metre, or a piece that goes to coarser cells would turn at once; there nodes cut the waves short, so they are given higher: as many
// lumps turn in any tenth of the time. turns: so far; second: how much of the second phase shows (Turns). March.csh takes the share from it at the frame's time.
// wide: 2^wide m, the cells the waves were chosen for (widths): the turn keeps them to its end, or a brick made or gone in the middle of it gave all its lumps other moments at once.
float moment(vec3 y, float cell, float wide, vec2 life) {
    float o = exp2(wide), high = 1.1 + 2.9 * min(cell * cell, 1.); y = y * 1.05 / o + life.x * 1.7;
    float turn = .5 + .5 * clamp(high * (1.1 * sin(y.x + 1.3 * sin(y.z * .8)) * sin(y.y * 1.1 + sin(y.x * .7)) + .66 * sin(y.z * 1.2 + 1.1 * sin(y.y * .9))), -1., 1.);
    return (life.y - SPREAD * turn) / (1. - SPREAD);
}
// Of both pairs, in one number: what a cell of h metres takes when a turn begins.
float widthOf(float h) { return max(0., floor(log2(h) + .5)); }
vec2 widths(float w) { w = floor(w + .5); return vec2(mod(w, 16.), floor(w / 16.)); }
vec3 lifeSeed(float n) { return vec3(mod(floor(n) * 5.13, 13.) - 6.5); }       // another piece of the noise, the same for all that begin together
