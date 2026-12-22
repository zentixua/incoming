// What the picture needs about the gas, on nodes two cells apart: 10^3 a brick with the apron, node q at cell corner 2 q - 1.
ivec3 nodeTexel(int b, ivec3 q) { return br[b].base.xyz / 18 * 10 + q; }
vec3 nodeAt(int b, vec3 c) { return (vec3(br[b].base.xyz / 18 * 10) + .5 + (c + 1.) * .5) / (SZ / 18. * 10.); }   // c: cells of brick b
// The detail's two phases begin again in turn, and not everywhere at once (all at once, the whole cloud changes its face
// together). The place's count of lives of phase k; the new life begins unseen, its share is 0 there.
uniform vec2 LIFE;          // solution's time in lives, the step's length in lives
float lives(vec3 x, int k) { return LIFE.x + .5 * float(k) + .3 * (sin(x.x * .061 + 1.7) + sin(x.z * .053 + x.y * .031)); }
float lifeSeed(vec3 x, int k) { return mod(floor(lives(x, k)) * 7.13, 61.) + 31.7 * float(k); }
