// What the picture needs about the gas, on nodes two cells apart: 10^3 a brick with the apron, node q at cell corner 2 q - 1.
ivec3 nodeTexel(int b, ivec3 q) { return br[b].base.xyz / 18 * 10 + q; }
vec3 nodeAt(int b, vec3 c) { return (vec3(br[b].base.xyz / 18 * 10) + .5 + (c + 1.) * .5) / (SZ / 18. * 10.); }   // c: cells of brick b
// The detail's two phases begin again in turn, each once a life, on another piece of the noise and while it has no share. A life is short where the flow
// pulls the cloud apart and long where it only rises (MatterPicture.life). The cloud never changes its face at once: each lump turns from the
// phase that leaves to the other at a moment of its own (light.csh), quickly, for two pieces mixed blur.
uniform vec2 LIFE;          // lives since the beginning, those the step takes
const float SPREAD = .7;    // of half a life: over so much of it the lumps' moments lie, the rest one lump takes to turn
vec3 lifeSeed(float n) { return vec3(mod(floor(n) * 5.13, 13.) - 6.5); }       // another piece of the noise, the same for all that begin together
