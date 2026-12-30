// The roll of a front that throws, as the eye sees it from afar: there cells are a third of a crest wide and more, and no lump can climb a face three cells high. So its dust is drawn: a round face,
// foot first and crest last, and on it lumps that climb it, pass over the crest and stay behind, while the front runs on and a new dark face stands before it. All by the age of the place since the front and its height; the front is where it is at the frame's own time.
// After detail.
uniform vec4 ROLL;                                                  // the burst across; how far the front's edge has run, m; its speed, m/s
uniform vec2 CEILING;                                               // heights between which a front's dust round the eye ends: single heaps over its crest stood on the horizon as balls
uniform vec2 CREST;                                                 // its crest, m (0: no roll); the ground under it
uniform float TROD;                                                 // 1: another front has gone over the eye before this one. Its dust lies ahead of this front and stays; else brown dust there is this front's own that ran ahead, and is cleared
#ifndef GOES_
#define GOES_ .2                                                      // presentation: share of the front's speed at which a lump goes along while it climbs; the front runs out from under it
#endif
#ifndef RISES
#define RISES 38.                                                     // how far behind the edge, m, by a crest of 25 m, the face is at the crest: by the way and not by the time, or a quicker front had a flatter face
#define GOESUP 1.3                                                    // throws in which a lump goes up all of it: fast at the foot, at a fifth of that by the crest, as measured in the series
#define STEEP 4.5                                                     // by which power of its height: dust stands up as a wall to 14 to 17 m of 25 and only then goes round to the crest
#endif
#ifndef TUBE
#define TUBE 2.                                                       // m, by a crest of 25 m: how far the roll itself stands over that; behind it the dust falls to its murk, HOLLOW lower, and rises again in hills. A body of its own lying before the murk and not the murk's edge
#define HOLLOW 5.
#define SWELLS 16.                                                    // m: how much higher the murk stands far behind, a kilometre from the edge: in the series its hills there rise over the eye, 33 m up, in rows to the sky's edge
#endif
#ifndef HUMPS
#define HUMPS 2.
#endif
#ifndef HANDS
#define HANDS 110.                                                    // the way from the eye, m, at which the roll takes over from the grains, and half the way it takes
#define WIDELY 40.
#endif
const float SOFTLY = 2.5, LEFT_ = 1.1, OVER_ = 1.6;                    // presentation: metres in which its top goes over to clear air, by a crest of 25 m; ages, s, from which on the cells' own dust is seen again and it alone.
// How far the roll is the picture's at a place, by its age and its way from the eye. Up to some 170 m the cells hold a lump and the air turns it, and by the eye the grains tell it: there the roll is not drawn. Laid over them it was a low lip with a flat shelf behind
// Whether any of it is drawn there: by the eye nobody asks the noise for nothing
bool drawn_(vec2 x) { return distance(x, EYE.xz) > HANDS - WIDELY; }
// Far from the eye it is drawn all the way in to the stem: there the cells are as wide as a crest is high and hold a slab
float afar(vec2 x) { return smoothstep(250., 500., distance(x, EYE.xz)); }
// The dust rises towards the stem, that draws it in: how much of MOUND at a share of the way the front has run
#ifndef MOUND
#define MOUND 85.                                                     // m, by a crest of 25 m
#endif
float mound(float share) { float m = clamp(1.12 - share / .85, 0., 1.); return m * m * (3. - 2. * m) * min(ROLL.z / (40. * CREST.x), 1.); }
// The ends of the front, where the eye sees it from the side: lower to each side. A wall as high to its last metre was a slab cut off upright. By how deep inside the edge the eye's ray passes: it is one for all that lies along it
#ifndef ENDS
#define ENDS .24                                                      // presentation: share of the way the front has run in which an end rounds down to the ground
#endif
float sunk_ = 0.;                                                     // of the ray, once: how far the front has gone down where it passes, m by a crest of 25 m
void ends(vec3 d) {
    vec2 a = ROLL.xy - EYE.xz, e = d.xz * inversesqrt(dot(d.xz, d.xz) + 1e-6); float m = clamp((ROLL.z - abs(a.x * e.y - a.y * e.x)) / max(ENDS * ROLL.z, 1.), 0., 1.);
    sunk_ = 25. * (1. - sqrt(m * (2. - m)) * (.5 + .5 * m)) * smoothstep(200., 500., dot(a, e)) * smoothstep(0., 150., length(a) - ROLL.z);      // far off alone, and until the front is over the eye
}
float drawnRoll(vec2 x, float s) { float a = afar(x), in_ = 1. - s * ROLL.w / ROLL.z; return smoothstep(HANDS - WIDELY, HANDS + WIDELY, distance(x, EYE.xz)) * (1. - smoothstep(LEFT_, OVER_, s * (1. - .97 * a))) * smoothstep(.35, .55, in_ + .3 * a); }      // nor in the inner half of the way the front has run: there stand the stem and the dust it draws in, the cells'
// Which lump of the noise is seen at a place. A lump is named by when it left the foot of the face, not by where: on the face it rides with the front and climbs, quick at the foot, slow at the crest; there it is let go, stays where it is in the world
// and sinks a little. So one lump is seen all its way from the foot over the crest into the mass. Named by its place, it stood while the front ran through it, and the face boiled. presentation: a pattern's way, not the air's.
// Under the ground's height, in a valley, the same goes on downward: held at the foot the lumps stood there as upright planks.
// q: across, from the burst, m; y, high: over the ground, and of the roll there, m; s: since the front came, s; one: what a throw takes, a fiftieth of the crest, s
const float LONGER = 1.6, SETTLED = .11;
// presentation: the hills of its murk lie along the wave's way, so many times as long as they are wide: as long as wide they were a field of round balls
const float LYING = 2.;
#define PEAK (RISES / ROLL.w)
#define CRESTED (2. * PEAK)
#define LETGO (CRESTED * vec2(.7, 1.1))
#define SETTLING (CRESTED + vec2(.1, 1.))
      // CRESTED: throws after the front at which a lump is at the crest and is let go; PEAK: the same in seconds, by a crest of 25 m.      // LONGER: lumps are so many times longer along the way than across it: what is low on the face is spread over the front's way
// The face is the line its lumps draw: while one climbs, the front runs on by what the lump does not go along. A round face 35 m deep carried them along at .8 of the front's speed, and the roll turned too slowly.
// t: throws since the front came; the share of the crest to which the face stands there: 14, 17, 20 and 23 m at 5, 10, 25 and 45 m behind the edge
float faced(float t) { return pow(clamp(t / CRESTED, 0., 1.), 1. / STEEP); }
// What the roll adds to the face's height, m by a crest of 25 m: itself, the drop behind it and the murk's slow rise. u: the way behind the edge, in shares of RISES
// The roll has a height it nowhere falls under, and heaps on it that only add: swung both ways, it stood pinched thin in places
// The heaps stand on the widest wave alone, some 100 m from one to the next: with narrower ones as high the crest was a row of thumbs
float heaps(float v) { return .55 * (v + sqrt(v * v + .5)); }
float piped(float u) { return TUBE * smoothstep(.2, .7, u) * (1. - smoothstep(1., 1.5, u)) - HOLLOW * smoothstep(1.05, 4., u); }      // it falls once and does not come up again: ten metres down in .17 s and half of it up after, the murk went up and down in place like water that boils
vec3 onPipe(vec2 q, float y, float high, float s, float one) {
    float r = length(q), t = s / one, mass = smoothstep(LETGO.x, LETGO.y, t), at = mix(min(y / high, 1.), 1., mass), climbed = GOESUP * at * (.55 + .45 * at * at * at * at * at);       // throws it takes from the foot to that height
    vec2 e = EYE.xz - ROLL.xy; float far_ = max(length(e), 1.); e /= far_;       // across: by the angle from the eye's side, in metres as they are at the eye: by the metres at the front the lumps would slide as its ring widens
    return vec3((r - ROLL.w * one * (climbed - min(t, CRESTED))) / LONGER, (y - high) * mass + SETTLED * high * smoothstep(SETTLING.x, SETTLING.y, t), atan(e.x * q.y - e.y * q.x, dot(e, q)) * far_ * .7);
}
// The height at which the cells are asked for the dust of a place: in the face, before the roll has lifted it there, that of the foot. by: a chance, 0..1, each sample its own, so that the one goes over into the other without a line
float footed(vec3 x, float by) {
    float up = (x.y - CREST.y) / CREST.x; if (CREST.x <= 0. || up > 6.) return 1e9; float s = (ROLL.z - length(x.xz - ROLL.xy)) / ROLL.w, hill = mound(1. - s * ROLL.w / ROLL.z); if (s < 0. || up > 1.4 && up > 1.1 + MOUND / 25. * hill || drawnRoll(x.xz, s) * (up > .7 && hill > .02 ? 1. : 1. - smoothstep(.6, .9, s / PEAK)) <= by) return 1e9; return CREST.y + .16 * CREST.x;
}
// x: how full of dust the place is, 0..1; y: how far this says it; z: the lump it is in, a normal number: what lies on the face is seen by its tone, for nothing there is lit
vec3 rolling(vec3 x) {
    if (CREST.x <= 0. || !drawn_(x.xz)) return vec3(0); vec2 a = x.xz - ROLL.xy; float r = length(a), k = CREST.x / 25., s = (ROLL.z - r) / ROLL.w; if (s < -.8 || s * (1. - .97 * afar(x.xz)) > OVER_) return vec3(0); float hill = mound(r / ROLL.z);      // the first tongues of the cells run ahead of the drawn face, and were specks on the ground before it
    vec2 way_ = normalize(EYE.xz - ROLL.xy); vec3 wide_ = (textureLod(NOISE, vec3(mat2(.8, .6, -.6, .8) * (a - way_ * dot(a, way_) * (1. - 1. / LYING)) / (400. * k), .37), 0.).xyz - .64) * 4.6; READ(1); s -= max(.016 * wide_.y + .025, 0.); if (s <= 0.) return vec3(0, s < -.06 && TROD > .5 ? 0. : s < -.3 ? -drawnRoll(x.xz, 0.) : drawnRoll(x.xz, 0.), 0);
    float y = (x.y - CREST.y) / k + sunk_, high = 25. + HUMPS * heaps(2.9 * wide_.x) + SWELLS * smoothstep(2., 26., s / (k * PEAK)) + MOUND * hill * (1. + .45 * (1. - hill) * wide_.x), stays = clamp(s / (.83 * PEAK) - 1., 0., 1.); float over_ = hill > .3 || distance(x.xz, EYE.xz) < 500. + 60. * wide_.y ? 1. - smoothstep(.9, 1.3, s / PEAK) * smoothstep(1., 6., y - high) : 1.;      // what the cells hold over the mass is seen: hidden, the dust further behind hung over a gap of sky
    if (y > high + 10.) return vec3(0, drawnRoll(x.xz, s) * over_, 0);
    vec3 named = onPipe(a, y * k, high * k, s, k * .5);
    // the noise is a tile: read along its side it showed one figure again and again along the front. Turned askew to it, and a second, wider reading turned the other way
    vec3 one_ = mat3(.79, .36, -.49, -.21, .92, .33, .57, -.16, .81) * named, two_ = mat3(.62, -.31, .72, .47, .88, -.03, -.63, .36, .69) * named;
    float n = dot((textureLod(NOISE, one_ / (88. * k) + .137, 0.) - .64) * 4.6, vec4(.2, .5, .6, .45)) + .3 * (textureLod(NOISE, two_ / (230. * k) + .41, 0.).x - .64) * 4.6; READ(2); n *= .75 + .3 * wide_.z;
    return vec3(clamp((high * faced(s / (k * .5)) + piped(s / (k * PEAK)) + smoothstep(1., 5., s / (k * PEAK)) * (3.8 * wide_.z + 2.1 * wide_.x) + (n > 0. ? n : mix(.35, 1., stays) * n) * (1.7 - .6 * stays) - y) / (SOFTLY * (1. + stays + 1.5 * afar(x.xz))), 0., 1.), drawnRoll(x.xz, s) * over_, n);
}
// How the lump seen at a place goes, m/s, for the join with the last frames: by the air of the wide cells, which hardly moves, they drew every lump out into an upright strand. w: how far it is the roll's
vec4 rolls(vec3 x) {
    if (CREST.x <= 0.) return vec4(0); vec2 a = x.xz - ROLL.xy; float r = max(length(a), 1.), k = CREST.x / 25., s = (ROLL.z - r) / ROLL.w; if (s < -.05 || s > OVER_) return vec4(0);
    float mass = smoothstep(LETGO.x, LETGO.y, s / (k * .5)), at = clamp((x.y - CREST.y) / (25. * k), 0., 1.);
    return vec4(vec3(a.x / r * ROLL.w * GOES_, 50. / (GOESUP * (.55 + 2.7 * at * at * at * at * at)), a.y / r * ROLL.w * GOES_) * (1. - mass), drawnRoll(x.xz, s));
}
// What the lumps that stand on the face keep from it of the sun, optical depth: a sun that grazes the slope from behind the burst goes a long way through them, one from before the front or from above a short one.
// By the slope alone, 25 m on 115, such a sun lay on all of it, and the face was a bright scaly hill
#ifndef SHADY
#define SHADY .35                                                     // presentation: the same for a sun straight above
#endif
float shady(vec2 q) { return SHADY / max(SUN.y + 25. / (PEAK * ROLL.w) * dot(SUN.xz, q) * inversesqrt(dot(q, q) + 1.), .04); }
// 0 on the face, 1 in the mass behind the crest: asked anew, for kept through a sample it costs a card a block of registers
// The light's edge goes by the billows, z of rolling() and wider ones: what stands out of the crest is lit before it, and a hollow stays dark behind it. At one age for all it was a ruled line along the whole front, whatever the heights did
#ifndef LINED
#define LINED .12
#endif
float crossed(vec3 x, float lump) {
    vec2 a = x.xz - ROLL.xy; float t = (ROLL.z - length(a)) / (ROLL.w * PEAK); vec2 w = (textureLod(NOISE, vec3(a / (10.24 * CREST.x), .37), 0.).yz - .64) * 4.6; READ(1);
    return smoothstep(.55, .95, t + LINED * smoothstep(.35, .7, t) * min(w.x + w.y + .25 * lump, 0.));      // no lower than the upper third of the face: under it single lumps stood as gold specks
}
