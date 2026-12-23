// What the picture needs about the gas, on nodes two cells apart: 10^3 a brick with the apron, node q at cell corner 2 q - 1.
ivec3 nodeTexel(int b, ivec3 q) { return br[b].base.xyz / 18 * 10 + q; }
vec3 nodeAt(int b, vec3 c) { return (vec3(br[b].base.xyz / 18 * 10) + .5 + (c + 1.) * .5) / (SZ / 18. * 10.); }   // c: cells of brick b
// The picture holds two solutions, the time shown lies between them (MatterPicture): a volume it keeps has two halves in z, one for each. The half's
// first node, and a place 0..1 in one half as the whole volume knows it; high: 0 or 1.
ivec3 inHalf(ivec3 t, int high) { return t + ivec3(0, 0, high * int(SZ.z / 18. * 10. + .5)); }
vec3 halfAt(vec3 t, int high) { return vec3(t.xy, (t.z + float(high)) * .5); }
// The detail's two phases begin again in turn, each once a life, on another piece of the noise and while it has no share. A life is short where the flow
// pulls the cloud apart and long where it only rises (MatterPicture.life). The cloud never changes its face at once: each lump turns from the
// phase that leaves to the other at a moment of its own (light.csh), quickly, for two pieces mixed blur.
const float SPREAD = .85;   // of a turn, which takes half a life less a step: over so much of it the lumps' moments lie, the rest one lump takes to turn
vec3 lifeSeed(float n) { return vec3(mod(floor(n) * 5.13, 13.) - 6.5); }       // another piece of the noise, the same for all that begin together
