// The roll of a front that throws, as the eye sees it from afar: there cells are a third of a crest wide and more, and no lump can climb a face three cells high. So its dust is drawn: a round face,
// foot first and crest last, and on it lumps that climb it, pass over the crest and stay behind, while the front runs on and a new dark face stands before it. All by the age of the place since the front and its height; the front is where it is at the frame's own time.
// After detail.
uniform vec4 ROLL;                                                  // the burst across; how far the front's edge has run, m; its speed, m/s
uniform vec2 CEILING;                                               // heights between which a front's dust round the eye ends: single heaps over its crest stood on the horizon as balls
uniform vec2 CREST;                                                 // its crest, m (0: no roll); the ground under it
#ifndef COMES_
#define COMES_ .17
#endif
#ifndef HUMPS
#define HUMPS 1.
#endif
#ifndef HANDS
#define HANDS 170.                                                    // the way from the eye, m, at which the roll takes over from the grains, and half the way it takes
#define WIDELY 60.
#endif
const float SOFTLY = 2.5, LEFT_ = .9, OVER_ = 1.4;                    // presentation: metres in which its top goes over to clear air, by a crest of 25 m; ages, s, from which on the cells' own dust is seen again and it alone. COMES_: s in which the face passes
// How far the roll is the picture's at a place, by its age and its way from the eye. Up to some 170 m the cells hold a lump and the air turns it, and by the eye the grains tell it: there the roll is not drawn. Laid over them it was a low lip with a flat shelf behind
float drawnRoll(vec2 x, float s) { return smoothstep(HANDS - WIDELY, HANDS + WIDELY, distance(x, EYE.xz)) * (1. - smoothstep(LEFT_, OVER_, s)); }
// Which lump of the noise is seen at a place. A lump is named by when it left the foot of the face, not by where: on the face it rides with the front and climbs, quick at the foot, slow at the crest; there it is let go, stays where it is in the world
// and sinks a little. So one lump is seen all its way from the foot over the crest into the mass. Named by its place, it stood while the front ran through it, and the face boiled. presentation: a pattern's way, not the air's.
// Under the ground's height, in a valley, the same goes on downward: held at the foot the lumps stood there as upright planks.
// q: across, from the burst, m; y, high: over the ground, and of the roll there, m; s: since the front came, s; one: what a throw takes, a fiftieth of the crest, s
#ifndef FOOTS
#define FOOTS 1.                                                      // throws a lump takes over the face, if it did not slow towards the crest, and what the slowing adds
#define SLOWS .85
#endif
#ifndef HEAPS
#define HEAPS 1.8                                                     // how much more a lump stands out in the mass than on the face, and how much less in passing the crest, where its pattern is drawn out
#endif
#ifndef LEAFS
#define LEAFS 1.2
#endif
#ifndef EDGED
#define EDGED 2.6                                                     // m by which small lumps, a quarter and an eighth of a crest, break the crest's line: they lie at rest over the ground, as all does there
#endif
#ifndef LARGER
#define LARGER 1.                                                    // how much larger the lumps are than the pattern of 64 m
#endif
#ifndef ALONG_
#define ALONG_ 1.6                                                    // and how many times longer along the way than across it: what is low on the face is spread over the front's way
#endif
const float CRESTED = .4; const vec2 LETGO = vec2(.18, .42), SETTLES = vec2(.4, 1.3); const float SETTLED = .11;
vec3 onPipe(vec2 q, float y, float high, float s, float one) {
    float r = length(q), t = s / one, mass = smoothstep(LETGO.x, LETGO.y, t), at = mix(min(y / high, 1.), 1., mass), a4 = max(at, 0.) * max(at, 0.) * at * at, climbed = FOOTS * at + SLOWS * a4 * a4 * a4;       // throws it takes from the foot to that height
    vec2 e = EYE.xz - ROLL.xy; float far_ = max(length(e), 1.); e /= far_;       // across: by the angle from the eye's side, in metres as they are at the eye: by the metres at the front the lumps would slide as its ring widens
    return vec3((r - ROLL.w * one * (climbed - min(t, CRESTED))) / ALONG_, (y - high) * mass + SETTLED * high * smoothstep(SETTLES.x, SETTLES.y, t), atan(e.x * q.y - e.y * q.x, dot(e, q)) * far_);
}
// The height at which the cells are asked for the dust of a place: in the face, before the roll has lifted it there, that of the foot. by: a chance, 0..1, each sample its own, so that the one goes over into the other without a line
float footed(vec3 x, float by) {
    if (CREST.x <= 0. || x.y > CREST.y + 1.4 * CREST.x) return 1e9; float s = (ROLL.z - length(x.xz - ROLL.xy)) / ROLL.w; if (s < 0. || drawnRoll(x.xz, s) * (1. - smoothstep(.08, .2, s)) <= by) return 1e9; return CREST.y + .16 * CREST.x;
}
// x: how full of dust the place is, 0..1; y: how far this says it; z: the lump it is in, a normal number: what lies on the face is seen by its tone, for nothing there is lit
vec3 rolling(vec3 x) {
    if (CREST.x <= 0.) return vec3(0); vec2 a = x.xz - ROLL.xy; float r = length(a), k = CREST.x / 25., s = (ROLL.z - r) / ROLL.w; if (s < -.8 || s > OVER_) return vec3(0);      // the first tongues of the cells run ahead of the drawn face, and were specks on the ground before it
    vec3 wide_ = (textureLod(NOISE, vec3(a / (256. * k), .37), 0.).xyz - .64) * 4.6; READ(1); s -= max(.016 * wide_.y + .025, 0.); if (s <= 0.) return vec3(0, s < -.3 ? -drawnRoll(x.xz, 0.) : drawnRoll(x.xz, 0.), 0);
    float y = (x.y - CREST.y) / k, q = max(1. - s / COMES_, 0.), high = 25. + HUMPS * (3.2 * wide_.x + 2. * wide_.y + 1.2 * wide_.z), stays = clamp((s - .2) / .5, 0., 1.); float over_ = 1. - smoothstep(.3, .6, s) * smoothstep(2., 6., y - high);      // what the cells hold over the mass is seen: hidden, the dust further behind hung over a gap of sky
    if (y > high + 10.) return vec3(0, drawnRoll(x.xz, s) * over_, 0);
    vec3 named = onPipe(a, y * k, high * k, s, k * .5);
    float n = dot((textureLod(NOISE, named / (64. * LARGER * k) + .137, 0.) - .64) * 4.6, vec4(.74, .5, .3, .18)); READ(1);
    float edge = EDGED * smoothstep(.08, .18, s) * (1. - smoothstep(.4, .8, s)); if (edge > 0.) { edge *= dot((textureLod(NOISE, x / (40. * k) + .61, 0.).xy - .64) * 4.6, vec2(1., .6)); READ(1); }
    return vec3(clamp((edge + high * sqrt(1. - q * q) + stays * (2.6 * wide_.z - 1.) + n * (1.7 + HEAPS * stays - LEAFS * smoothstep(.03, .1, s) * (1. - smoothstep(.2, .36, s))) - y) / SOFTLY, 0., 1.), drawnRoll(x.xz, s) * over_, n);
}
// How the lump seen at a place goes, m/s, for the join with the last frames: by the air of the wide cells, which hardly moves, they drew every lump out into an upright strand. w: how far it is the roll's
vec4 rolls(vec3 x) {
    if (CREST.x <= 0.) return vec4(0); vec2 a = x.xz - ROLL.xy; float r = max(length(a), 1.), k = CREST.x / 25., s = (ROLL.z - r) / ROLL.w; if (s < -.05 || s > OVER_) return vec4(0);
    float mass = smoothstep(LETGO.x, LETGO.y, s / (k * .5)), at = clamp((x.y - CREST.y) / (25. * k), 0., 1.), a4 = at * at * at * at;
    return vec4(vec3(a.x / r * ROLL.w, 50. / (FOOTS + 12. * SLOWS * a4 * a4 * at * at * at), a.y / r * ROLL.w) * (1. - mass), drawnRoll(x.xz, s));
}
// 0 on the face, 1 in the mass behind the crest: asked anew, for kept through a sample it costs a card a block of registers
float crossed(vec3 x) { return smoothstep(.1, .26, (ROLL.z - length(x.xz - ROLL.xy)) / ROLL.w); }
