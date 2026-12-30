// Fronts that throw (Front.ahead, up): the great roll that lies along such a front and goes with it (docs/design/nuclear-wave.md). After source and waves.
// All of it is told in the front's own measures: heights in crests, speeds in parts of its throw, ages in throws (`throws`), the time a throw takes a crest up; so one law holds for any yield, distance and pace of the clock.
// By distance: how fast the air near the ground is thrown ahead and up, m/s, and the crest, m. No up: it throws nothing.
vec4 thrown(int k, float r) { return course(k, r, 1); }
// Seconds of one throw: the crest over the speed up. th: thrown()
float throws(vec4 th) { return th.z / max(th.y, 1.); }
// Noise in strips that lie along the front's way, across and along so many m; by the direction from the burst, as many round a circle as it holds at a power of two of its radius
float strips(int seed, vec2 q, float across, float along) {
    float r = max(length(q), 1.), o = log2(max(r / across, 1.)), f = smoothstep(.3, .7, fract(o)); vec2 d = q / r * exp2(floor(o));
    return mix(unoise(seed, vec3(d, r / along)), unoise(seed, vec3(2. * d, r / along)), f);
}
// presentation: how high the roll and the mass behind it stand at a place, in crests, by the reference's: long ridges along its way two crests wide, and on them lumps a crest and less wide with hollows between, that rise and sink as it goes by. The front
// has no gap: nowhere is it lower than LOW_. Behind it hollows are as deep as a third of a crest (DEEP_), and right behind the crest runs a trough (TROUGH): so its edge stands alone, lit from behind, with a shade after it
const float LOW_ = .84, HIGH_ = 1.4, DEEP_ = .62, TROUGH = .22, HIGHEST = 1.5; const vec2 SWELLS = vec2(.66, 1.35);
// s: age there, throws
float stands(vec2 q, float top, float s) {
    // half of the reference's relief is in waves of one to two crests; the widest are all that cells as wide as the crest is high can hold, and without them the mass far behind the front was a plate
    float n = .16 * strips(94, q, 1.8 * top, 8. * top) + .1 * strips(95, q, .75 * top, 6. * top) + .32 * unoise(93, vec3(q / (1.9 * top), .8 * s)) + .27 * unoise(96, vec3(q / top, 1.3 * s)) + .15 * unoise(97, vec3(q / (.45 * top), 2. * s));
    // and on wide swells: billows of one height end far off in a ruled line, and a swell so wide stands in cells of sixteen metres too
    float swell = mix(SWELLS.x, SWELLS.y, smoothstep(.25, .8, unoise(98, vec3(q / (3.6 * top), 0))));
    return min(mix(mix(LOW_, DEEP_, smoothstep(.6, 1.6, s)), HIGH_, smoothstep(.36, .64, n)) * (1. - TROUGH * smoothstep(.4, .7, s) * (1. - smoothstep(1., 1.8, s))) * swell, HIGHEST);
}
// presentation: a lump of the dust is light or heavy, and pale or dark with it: a noise of a crest to a sixth of it at its birth, a normal number. It is carried as the dust's own colour, so it goes with the dust and mixes as the dust does;
// SOIL: share of its light at the foot of the face, all at the crest; TONE: a lump's own part of it, by which its weight is read back (`heavy`)
const float SOIL = .72, TONE = .42, MIDDLE = .8;
float lump(vec3 x, float top, float cell) {
    vec3 p = x / top; vec3 told = 1. - smoothstep(vec3(.35), vec3(.7), cell / (top * vec3(1., .5, .25)));
    return 3.6 * dot(told * vec3(1.05, .85, .5), vec3(unoise(110, p), unoise(111, p / .5), unoise(112, p / .25)) - .5);
}
// presentation: where the front is late, by at most RAGGED throws, a sixth of a crest and more wide: the reference's edge spreads by .23 s at most, and a longer wait made gaps in the front
const float RAGGED = .2;
// What the cells there (so many m wide) cannot hold is its mean: in cells of sixteen metres a strip of four lit one of them alone, thirty metres ahead of the front
float late(vec2 q, float top, float cell) { vec2 told = 1. - smoothstep(vec2(.3), vec2(.7), cell / (top * vec2(1.5, .22))); return RAGGED * (.5 + .64 * told.x * (unoise(90, vec3(q / (1.5 * top), 0)) - .5) + .36 * told.y * (strips(91, q, .22 * top, 1.6 * top) - .5)); }
// How fast a place goes through the roll, about 1: neighbours are not in one beat
float paced(vec2 q, float top) { return .82 + .36 * unoise(92, vec3(q / (.45 * top), 0)); }
// The face is round: the front's edge runs so many crests ahead of the place where it stands full
const float ROUND_ = 1.9;
// Dust stands in the round face up to this share of its height: the air in it carries it over the crest
const float FACE = .62;
// The roll's own air at an age and a height, in parts of the throw: x ahead, y up. s: age in throws, already paced; at: height in crests, high: stands().
// Its ages are the reference's (docs/design/wave-passport.md): the air at the ground is torn ahead, at once goes up the face, is held at the crest, sinks a little behind it and stands: the dust stays where it was torn up.
// presentation: its pace and its speeds are the reference's, by the lumps followed there: before the crest they gain on it at 23 m/s of a throw of 50, behind it they sink at up to 10.
// SLOW: how fast it goes through its ages, of the table's own pace: at 1 a lump was over the crest twice too soon, and the whole roll turned over too fast. RUNS, CLIMBS: how much of the table's way ahead and up the face there is;
// HELD: from this height of the roll to that its air is braked ahead; SINKS: how fast it comes down behind the crest, from SUNK.x of the height up
const float SLOW = .72, RUNS = .9, CLIMBS = 1.6, SINKS = .12; const vec2 HELD = vec2(.2, .58), SUNK = vec2(.45, 1.);
const float LAST = 3.4;     // throws after which nothing of it is left
vec2 rolled(float s, float at, float high) {
    if (s <= 0. || s >= LAST) return vec2(0); float since = s; s *= SLOW;
    // each straight between the ages of the reference: the first value, then where a stretch begins, how long it is and its slope
    float ahead = 1.29 + dot(clamp(s - vec4(.086, .143, .23, .386), vec4(0), vec4(.057, .087, .156, .184)), vec4(-.8772, -1.149, -1.346, -2.228)) + dot(clamp(s - vec4(.57, .8, 1.11, 1.43), vec4(0), vec4(.23, .31, .32, 1.)), vec4(-1.652, -.4516, -.09375, .03));
    float turns = dot(clamp(s - vec4(.086, .143, .23, .386), vec4(0), vec4(.057, .087, .156, .184)), vec4(2.807, 3.448, .3205, -.6522)) + dot(clamp(s - vec4(.57, .8, 1.11, 1.43), vec4(0), vec4(.23, .31, .32, .5)), vec4(-.7826, -.4516, -.1563, -.04));
    float held = .4 + dot(clamp(s - vec4(0., .043, .714, 1.14), vec4(0), vec4(.043, .357, .426, .57)), vec4(4.884, .08403, -.5399, -.7193));
    // the way up is its own: thrown up at once, spent at the crest, a little down behind it, then nothing
    float up = .45 + dot(clamp(since - vec4(0., .08, .2, .62), vec4(0), vec4(.08, .12, .42, .3)), vec4(4., -.8, -1.6, -.5)) + .15 * smoothstep(1., 1.8, since);
    float r = at / high;
    float x = RUNS * ahead * (1. - held * smoothstep(HELD.x, HELD.y, r)) - turns * (min(at, 1.2 * high) - .45 * high);
    float y = CLIMBS * up * min(5. * at, 1.) * (up > 0. ? clamp((1.35 - r) / .6, 0., 1.) : 1.)
            - SINKS * smoothstep(SUNK.x, SUNK.y, r) * smoothstep(.6, .85, since) * (1. - smoothstep(1.6, 3.2, since));
    return vec2(x, y) * (1. - smoothstep(1.25, 1.7, r));
}
