// What the picture needs about the gas, on nodes two cells apart: 10^3 a brick with the apron, node q at cell corner 2 q - 1.
ivec3 nodeTexel(int b, ivec3 q) { return br[b].base.xyz / 18 * 10 + q; }
vec3 nodeAt(int b, vec3 c) { return (vec3(br[b].base.xyz / 18 * 10) + .5 + (c + 1.) * .5) / (SZ / 18. * 10.); }   // c: cells of brick b
// The detail's two phases begin again in turn every QUICK of a long life, sooner than shear pulls a lump into a hair. They begin
// at a slow coordinate that goes with the flow's large motion, so the lumps stay themselves; it begins again once a long life.
// Not everywhere at once: all at once, the whole cloud changes its face together. Lives of phase k at a place, in short ones; a
// new life begins unseen, its share is 0 there. Not far apart either: where neighbours have begun at different seeds the slow coordinate smears over
// about three metres, and that must stay within the shares nobody sees (march.csh takes a phase from .3 on); with .3 for .1 it was a comb of rays.
uniform vec2 LIFE;          // solution's time in long lives, the step's length in them
const float QUICK = 4.;
float lives(vec3 x, int k, float cell) { return QUICK * (LIFE.x + .1 * min(2. / cell, 1.) * (sin(x.x * .061 + 1.7) + sin(x.z * .053 + x.y * .031))) + .5 * float(k); }   // a node knows no change faster than its spacing
vec3 lifeSeed(float n) { return vec3(mod(floor(n) * 5.13, 13.) - 6.5); }       // another piece of the noise, the same for all that begin together
