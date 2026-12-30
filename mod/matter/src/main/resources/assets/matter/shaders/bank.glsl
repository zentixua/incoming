// The one shape of a front's dust, m over the ground, so many metres behind its edge. Who draws, stamps, lifts or keeps it asks here and nowhere else. FIELDS: the noise's tile (NOISE) is there, for field().
// presentation: the numbers were agreed by the eye with the reference; by a crest of 25 m
#ifndef RISES
#define RISES 38.                                                     // how far behind the edge, m, the face is at the crest: by the way and not by the time, or a quicker front had a flatter face
#define STEEP 4.5                                                     // by which power of its height: dust stands up as a wall to 14 to 17 m of 25 and only then goes round to the crest
#endif
#ifndef TUBE
#define TUBE 2.                                                       // m: how far the roll itself stands over the crest; behind it the dust falls to its murk, HOLLOW lower, and rises again in hills (SWELLS, a kilometre from the edge)
#define HOLLOW 5.
#define SWELLS 16.
#endif
#ifndef HUMPS
#define HUMPS 2.
#endif
const float LYING = 2.;                                               // its hills lie along the wave's way, so many times as long as they are wide: as long as wide they were a field of round balls
// What the roll adds to the face's height. u: the way behind the edge, in shares of RISES. It falls once and does not come up again: ten metres down in .17 s and half of it up after, the murk went up and down in place like water that boils
float piped(float u) { return TUBE * smoothstep(.2, .7, u) * (1. - smoothstep(1., 1.5, u)) - HOLLOW * smoothstep(1.05, 4., u); }
// The roll has a height it nowhere falls under, and heaps on it that only add: swung both ways, it stood pinched thin in places
float heaps(float v) { return .55 * (v + sqrt(v * v + .5)); }
// Three numbers of a place, about -1..1 and wide, one field for all who ask: x the heaps, y free, z the murk's hills. a: from the burst, m; of: a quarter of the wave's reach and its crest there, m.
// It asks neither for the eye nor for the front: what a place was given it keeps. Drawn in toward the burst by a power of its distance, 1 - 1 / LYING, as lying() is: no seam, no angle
#ifdef FIELDS
vec3 field(vec2 a, vec2 of) { a *= sqrt(of.x / max(length(a), 1.)); return (textureLod(NOISE, vec3(mat2(.8, .6, -.6, .8) * a / (16. * of.y), .37), 0.).xyz - .64) * 4.6; }
#endif
// How far behind the front's own edge its dust begins, m. The same at every place: made ragged by the place, it stood in steps with straight upright sides, and a lump's side does that better (rolling)
// No more by a higher crest: over 25 m of it a strip of land lay bare under the wall, in its full shadow, a black line at a megaton's foot
float begins(vec3 w, float crest) { return .25 * min(crest, 25.); }
// What the place adds to the crest, m by a crest of 25 m. u: as in piped(): taken from the metres anew it costs a card a block of registers
float more(vec3 w, float u) { return HUMPS * heaps(2.9 * w.x) + SWELLS * smoothstep(2., 26., u); }
// The same by a crest of 25 m, u shares of RISES behind the edge
float shaped(float u, float add) { return (25. + add) * pow(clamp(u, 0., 1.), 1. / STEEP) + piped(u); }
// behind: m behind the edge (begins() taken off); add: more(), and what else stands there
float bank(float behind, float crest, float add) { float k = crest / 25.; return k * shaped(behind / (RISES * k), add); }
