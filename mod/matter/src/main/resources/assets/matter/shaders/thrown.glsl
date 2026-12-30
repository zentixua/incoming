// Fronts that throw (Front.ahead, up). After source and waves.
// presentation: how high the hollows of its wall stand, in parts of its ridges, and the lowest and highest of these, in parts of its crest. With the highest at 3.6 dust was born to 50 m, where the reference has 18 to 28;
// hollows of a sixth of a crest and less lay under the rolls (hurl.csh), which swept them bare: one saw the sky from inside, and more dust only made it darker
// The recipe of an effects artist's shockwave: a ring that runs out stamps its dust to its full height at once and throws the air there ONCE; one ordinary solve does the rest.
// LASTS: how long it is over a place, in parts of the time the wind blows there; STAMPED: how high its dust stands then, in crests
const float LASTS = .1, STAMPED = .4;
// By distance: how fast the air near the ground is driven ahead and up, m/s, and the crest, m. No up: it throws nothing.
vec4 thrown(int k, float r) { return course(k, r, 1); }
// presentation: its dust comes later than its wind by this at a place, in parts of the time the wind blows: from DUSTY (Waves.java) on, where the edge of the drawn roll runs, or it ran out before the roll and stood there as a second, torn edge; and a little in tongues, great and small
const float LATEST = .2;
float late(vec2 q, float top) { return .17 + .02 * unoise(90, vec3(q / (1.6 * top), 0)) + .01 * unoise(91, vec3(q / (.5 * top), 0)); }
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
// The roll: dust is cut from the ground at the foot of the front and rides up over a hump that runs along under it, slows, tips over the crest and stays behind. So it is born FOOT of a crest high: at once in its whole
// height, and no lump would ever be low on the face and later high; much lower, and the front is a ramp; the hump lifts it to RISES of a crest within CLIMBS of the time the wind blows. Cells too wide to tell a face stamp it whole
const float FOOT = .45, RISES = .76, CLIMBS = .58;
float whole_(vec4 th, float cell) { return smoothstep(.3, .6, cell / th.z); }
// How high the hump lifts the dust at a place, in crests: more even than the stamp, or it makes mountains
float humps(vec2 q, float top, int k) { return RISES * mix(1., stands(q, top, k), .2); }
// The top of the dust over it at an age in parts of that time, in crests, and how fast it goes up, crests in the time the wind blows: up, slower and slower, then a part of it (SINKS) down again behind the crest
const float SINKS = .4, SETTLES = 1.;
vec2 hump(float s, float high) {
    high = max(high, FOOT); if (s < CLIMBS) { float b = 1. - max(s, 0.) / CLIMBS; return vec2(FOOT + (high - FOOT) * (1. - b * b), 2. * (high - FOOT) * b / CLIMBS); }
    float b = (s - CLIMBS) / SETTLES, down = SINKS * (high - FOOT); return b < 1. ? vec2(high - down * b * b * (3. - 2. * b), -6. * down * b * (1. - b) / SETTLES) : vec2(high - down, 0.);
}
// presentation: a lump's own tone, given at its birth, light or dark: the dust's colour goes with its mass, so the same lump is known from the foot over the crest into the murk. What a cell cannot hold drops out
const float TONE = .42, MIDDLE = .8;
float lump(vec3 x, float top, float cell) {
    vec3 p = x / top, told = 1. - smoothstep(vec3(.35), vec3(.7), cell / (top * vec3(1., .5, .25)));
    return clamp(3.6 * dot(told * vec3(1.05, .85, .5), vec3(unoise(110, p), unoise(111, p / .5), unoise(112, p / .25)) - .5), -1.5, 1.5);
}
