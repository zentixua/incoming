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
// presentation: how high the roll stands at a place, in crests, by the reference's crest: long ridges along its way two crests wide with lesser ones on them, and nowhere lower than LOW_: it has no gap
const float LOW_ = .74, HIGH_ = 1.4;
float stands(vec2 q, float top) {
    float n = .62 * strips(94, q, 1.8 * top, 8. * top) + .24 * strips(95, q, .75 * top, 6. * top) + .14 * unoise(96, vec3(q / (.4 * top), 0));
    return mix(LOW_, HIGH_, smoothstep(.27, .73, n));
}
// presentation: where the front is late, by at most RAGGED throws, a sixth of a crest and more wide: the reference's edge spreads by .23 s at most, and a longer wait made gaps in the front
const float RAGGED = .2;
float late(vec2 q, float top) { return RAGGED * (.64 * unoise(90, vec3(q / (1.5 * top), 0)) + .36 * strips(91, q, .22 * top, 1.6 * top)); }
// How fast a place goes through the roll, about 1: neighbours are not in one beat
float paced(vec2 q, float top) { return .82 + .36 * unoise(92, vec3(q / (.45 * top), 0)); }
// The face is round: the front's edge runs so many crests ahead of the place where it stands full
const float ROUND_ = 1.28;
// Dust stands in the round face up to this share of its height: the air in it carries it over the crest
const float FACE = .8;
// v at x, straight between the nodes
#define TABLE(N) float table(float x, const float at[N], const float v[N]) { if (x <= at[0]) return v[0]; for (int i = 1; i < N; i++) if (x < at[i]) return mix(v[i - 1], v[i], (x - at[i - 1]) / (at[i] - at[i - 1])); return v[N - 1]; }
TABLE(7)
TABLE(9)
TABLE(11)
// The roll's own air at an age and a height, in parts of the throw: x ahead, y up. s: age in throws, already paced; at: height in crests, high: stands().
// Its ages are the reference's (docs/design/wave-passport.md): the air at the ground is torn ahead, at once goes up the face, is held at the crest, sinks a little behind it and stands: the dust stays where it was torn up.
// presentation: by the lumps seen there: before the crest they go 10 m/s ahead and 17 up of a throw of 50, behind it they sink at up to 10
// CLIMBS: how fast it goes up the face; HOLDS_, between HELD.x and HELD.y of the roll's height: how much of its way ahead the air loses there; SINKS: how fast it comes down behind the crest, from SUNK.x of the height up
const float CLIMBS = .74, HOLDS_ = 1.1, SINKS = .2; const vec2 HELD = vec2(.35, .72), SUNK = vec2(.6, .95);
const float LAST = 2.5;     // throws after which nothing of it is left
vec2 rolled(float s, float at, float high) {
    if (s <= 0. || s >= LAST) return vec2(0);
    float ahead = table(s, float[9](.086, .143, .23, .386, .57, .8, 1.11, 1.43, 2.43), float[9](1.29, 1.24, 1.14, .93, .52, .14, 0., -.03, 0.));
    float turns = table(s, float[9](.086, .143, .23, .386, .57, .8, 1.11, 1.43, 1.93), float[9](0., .16, .46, .51, .39, .21, .07, .02, 0.));
    float held = table(s, float[7](0., .043, .257, .4, .714, 1.14, 1.71), float[7](.57, .82, .82, .29, .29, .41, 0.));
    float up = table(s, float[11](0., .071, .171, .286, .4, .514, .629, .771, .971, 1.29, 1.71), float[11](.41, .87, 1.1, 1.01, .83, .74, .46, .11, 0., -.02, 0.));
    float climbs = smoothstep(.29, .46, s) * (1. - smoothstep(.64, .93, s)), r = at / high;
    float x = ahead * (1. - min(HOLDS_ * held, .95) * smoothstep(HELD.x, HELD.y, r)) - turns * (min(at, 1.2 * high) - .45 * high);
    float y = CLIMBS * up * min(5. * at, 1.) * (up > 0. ? clamp((1.08 - r) / .8, 0., 1.) : 1.) + climbs * clamp(6.25 * at, 0., 1.) * (.6 * (1. - r) - .38 * min(r, 1.3))
            - SINKS * smoothstep(SUNK.x, SUNK.y, r) * smoothstep(.4, .65, s) * (1. - smoothstep(1.2, 2., s));
    return vec2(x, y) * (1. - smoothstep(1.25, 1.7, r));
}
