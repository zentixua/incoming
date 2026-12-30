// Fronts that throw (Front.ahead, up). After source and waves.
// presentation: how high the hollows of its wall stand, in parts of its ridges, and the lowest and highest of these, in parts of its crest. With the highest at 3.6 dust was born to 50 m, where the reference has 18 to 28;
// hollows of a sixth of a crest and less lay under the rolls (hurl.csh), which swept them bare: one saw the sky from inside, and more dust only made it darker
// The recipe of an effects artist's shockwave: a ring that runs out stamps its dust to its full height at once and throws the air there ONCE; one ordinary solve does the rest.
// LASTS: how long its ring is over a place, in parts of the time the wind blows there
const float LASTS = .1;
// By distance: how fast the air near the ground is driven ahead and up, m/s, and the crest, m. No up: it throws nothing.
vec4 thrown(int k, float r) { return course(k, r, 1); }
// Its dust comes later than its wind, by this part of the time the wind blows (Waves.DUSTY), where the edge of the drawn roll runs
const float DUSTY = .17;
// No place is lower than LOW_ of the mean: from the ground a hollow stamped to nothing was a hole to the sky, where inside such a wave it is closed
const float LOW_ = .55;
// presentation: what a front leaves lies along the way it went, LONG_ times as long as it is wide. A place in that frame: drawn in toward the burst by a power of its distance, so the share of long to wide is the same everywhere
// and nowhere is a seam, as an angle has. In metres at a quarter of the wave's reach; nearer the burst lumps are narrower, farther wider
#ifndef LONG_
#define LONG_ 2.5
#endif
vec2 lying(vec2 q, int k) { return q * pow(.25 * WAT[k].z / max(length(q), 1.), 1. - 1. / LONG_); }
// How high a front stamps its dust at a place, in parts of its crest: lumps .7 of a crest wide on swells of three and a half, or all would end at one height like a lid
float stands(vec2 q, float top, int k) { q = lying(q, k);
    float n = .67 * unoise(94, vec3(q / (.72 * top), 0)) + .33 * unoise(95, vec3(q / (.35 * top), 0)), swell = unoise(96, vec3(q / (3.6 * top), 0));
    float s = max(1. + 2.4 * (n - .5), LOW_) * mix(.6, 1.36, smoothstep(.25, .8, swell)); return s / (1. + max(s - 1., 0.) * .35);   // the highest lean back, or one alone stood up as a tower
}
// What the matter does with the law (bank): it is stamped up to the law's height as the front runs on, and stands there; no air carries it up. The front goes 10 m in a step and its face stands 12 m high after that way: no push lifts dust so fast.
// Its speed at a place r from the burst, m by a second of its own clock
float ran(int k, float r) { return 16. / max(course(k, r + 8.).x - course(k, max(r - 8., 0.)).x, 1e-4); }
// The bank's field at a place, the same for the picture and the matter
vec3 field(int k, vec2 q) { float of = .25 * WAT[k].z; return field(q, vec2(of, thrown(k, of).z)); }
// When its dust comes there, by the front's clock; t: course there
float comes(vec4 t, float speed, vec3 w, float crest) { return t.x + DUSTY * t.y + begins(w, crest) / speed; }
// How high it has been filled so many metres behind its edge: as the law, but no higher than where the law comes to rest behind the crest (MURK shares of RISES). The roll over that passes on, and is drawn: dust
// stamped to its top stayed there, a dark bar over the murk with a ditch before it
const float MURK = 4.;
float filled(float behind, float crest, vec3 w) {
    if (behind <= 0.) return 0.; float rests = bank(MURK * RISES * crest / 25., crest, more(w, MURK)); return behind >= RISES * crest / 25. ? rests : min(bank(behind, crest, more(w, 0.)), rests);
}
float whole_(vec4 th, float cell) { return smoothstep(.3, .6, cell / th.z); }
// Parts of the time its wind blows in which it goes ahead unhindered, and till when it is driven
const float CLIMBS = .58, SETTLES = 1.;
// presentation: a lump's own tone, given at its birth, light or dark: the dust's colour goes with its mass, so the same lump is known from the foot over the crest into the murk. What a cell cannot hold drops out
const float TONE = .42, MIDDLE = .8;
float lump(vec3 x, float top, float cell) {
    vec3 p = x / top, told = 1. - smoothstep(vec3(.35), vec3(.7), cell / (top * vec3(1., .5, .25)));
    return clamp(3.6 * dot(told * vec3(1.05, .85, .5), vec3(unoise(110, p), unoise(111, p / .5), unoise(112, p / .25)) - .5), -1.5, 1.5);
}
