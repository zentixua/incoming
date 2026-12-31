// The roll of a front that throws, as the eye sees it from afar: there cells are a third of a crest wide and more, and no lump can climb a face three cells high. So its dust is drawn: a round face,
// foot first and crest last, and on it lumps that climb it, pass over the crest and stay behind, while the front runs on and a new dark face stands before it. All by the age of the place since the front and its height; the front is where it is at the frame's own time.
// After detail.
uniform vec4 ROLL;                                                  // the burst across; how far the front's edge has run, m; its speed, m/s
uniform vec2 CEILING;                                               // heights over land_ between which a front's dust ends: single heaps over its crest stood on the horizon as balls
uniform vec2 FIELD;                                                 // a quarter of the wave's reach and its crest there, m: field() in bank.glsl
// What of the law is the same for a whole picture, reckoned once (Waves.scales): the law is asked some eighty times a pixel, and a card would work it out anew each time
uniform vec2 SCALE;                                                 // k, the crest by one of 25 m; 1 / k
uniform vec4 GREATER_;                                              // by the burst's crest a quarter of its reach out, w, over that of 15 kt, g (no less than 1): root of w; g; 1 / (root of w, fourth root of g); root of w and g
uniform vec4 FROM_;                                                 // from the burst: the way to the eye, unit vector; how far the eye is, m; 1 / the front's speed, s/m
#define SHARE (ROLL.w * SCALE.y * (1. / RISES))                         // 1 / (k PEAK): an age by it is the way behind the edge in shares of RISES
uniform vec2 CREST;                                                 // its crest, m (0: no roll); the ground under it
#include land
uniform float DRAWS;                                                // how far the law still draws the bank, 0..1: some seconds after the edge has gone over the eye the cells hold all of it that is seen, and it lets go (Waves.holds)
uniform float TROD;                                                 // 1: another front has gone over the eye before this one. Its dust lies ahead of this front and stays; else brown dust there is this front's own that ran ahead, and is cleared
#ifndef GOES_
#define GOES_ .2                                                      // presentation: share of the front's speed at which a lump goes along while it climbs; the front runs out from under it
#endif
#ifndef GOESUP
#define GOESUP 1.3                                                    // throws in which a lump goes up all of it: fast at the foot, at a fifth of that by the crest, as measured in the reference
#endif
#ifndef HANDS
#define HANDS 110.                                                    // the way from the eye, m, at which the roll takes over from the grains, and half the way it takes
#define WIDELY 40.
#endif
const float SOFTLY = 2.5, LEFT_ = 1.1, OVER_ = 1.6;                    // presentation: metres in which its top goes over to clear air, by a crest of 25 m; ages, s, from which on the cells' own dust is seen again and it alone.
// How far the roll is the picture's at a place, by its age and its way from the eye. Up to some 170 m the cells hold a lump and the air turns it, and by the eye the grains tell it: there the roll is not drawn. Laid over them it was a low lip with a flat shelf behind
#ifdef CALM
// A picture no front runs in, before it, long after it or by any other cloud: the march without the law of the bank. A program is kept by the card whole, and with the law in it each sample cost a third more although the law was never asked
#define CREST vec2(0)
#endif
// Whether any of it is drawn there: by the eye nobody asks the noise for nothing
bool drawn_(vec2 x) { return true; }
// Far from the eye it is drawn all the way in to the stem: there the cells are as wide as a crest is high and hold a slab
// So many metres farther off than it is the bank counts as (Waves.FARTHER): for an eye high over thin dust. In the dust the roll lets go round the eye, and what is left is the murk's own; where little dust lies that was a round clearing of bare land, seen from above, which went with the eye
uniform float FARTHER;
float afar(vec2 x) { return smoothstep(250., 500., distance(x, EYE.xz) + FARTHER); }
// The dust rises towards the stem, that draws it in: how much of MOUND at a share of the way the front has run
#ifndef MOUND
#define MOUND 85.                                                     // m, by a crest of 25 m
#endif
float mound(float share) { float m = clamp(1.12 - share / .85, 0., 1.); return m * m * (3. - 2. * m) * min(ROLL.z / (40. * CREST.x), 1.); }
// The ends of the front, where the eye sees it from the side: lower to each side. A wall as high to its last metre was a slab cut off upright. By how deep inside the edge the eye's ray passes: it is one for all that lies along it
#ifndef ENDS
#define ENDS .24                                                      // presentation: share of the way the front has run in which an end rounds down to the ground
#endif
#define OFF FROM_.z                                 // how far the eye is from the burst, m
float sunk_ = 0.;                                                     // of the ray, once: how far the front has gone down where it passes, m by a crest of 25 m
void ends(vec3 d) {
    vec2 a = ROLL.xy - EYE.xz, e = d.xz * inversesqrt(dot(d.xz, d.xz) + 1e-6); float m = clamp((ROLL.z - abs(a.x * e.y - a.y * e.x)) / max(ENDS * ROLL.z, 1.), 0., 1.);
    sunk_ = 25. * (1. - sqrt(m * (2. - m)) * (.5 + .5 * m)) * smoothstep(200., 500., dot(a, e)) * smoothstep(0., 150., length(a) - ROLL.z);      // far off alone, and until the front is over the eye
}
float drawnRoll(vec2 x, float s) {
#ifdef CALM
    return 0.;
#endif
    float a = afar(x), u_ = s * SHARE, in_ = 1. - s * ROLL.w / ROLL.z; return max(smoothstep(HANDS - WIDELY, HANDS + WIDELY, distance(x, EYE.xz) + FARTHER), 1. - smoothstep(1.05, 1.35, u_)) * (1. - smoothstep(LEFT_, OVER_, s * (1. - .97 * a))) * smoothstep(.35, .55, in_ + .3 * a) * DRAWS; }      // nor in the inner half of the way the front has run: there stand the stem and the dust it draws in, the cells'
// Which lump of the noise is seen at a place. A lump is named by when it left the foot of the face, not by where: on the face it rides with the front and climbs, quick at the foot, slow at the crest; there it is let go, stays where it is in the world
// and sinks a little. So one lump is seen all its way from the foot over the crest into the mass. Named by its place, it stood while the front ran through it, and the face boiled. presentation: a pattern's way, not the air's.
// Under the ground's height, in a valley, the same goes on downward: held at the foot the lumps stood there as upright planks.
// q: across, from the burst, m; y, high: over the ground, and of the roll there, m; s: since the front came, s; one: what a throw takes, a fiftieth of the crest, s
const float LONGER = 1.6, SETTLED = .11;
#define PEAK (RISES * FROM_.w)
#define CRESTED (2. * PEAK)
#define LETGO (CRESTED * vec2(.7, 1.1))
#define SETTLING (CRESTED + vec2(.1, 1.))
      // CRESTED: throws after the front at which a lump is at the crest and is let go; PEAK: the same in seconds, by a crest of 25 m.      // LONGER: lumps are so many times longer along the way than across it: what is low on the face is spread over the front's way
// The face is the line its lumps draw: while one climbs, the front runs on by what the lump does not go along. A round face 35 m deep carried them along at .8 of the front's speed, and the roll turned too slowly.
// t: throws since the front came; the share of the crest to which the face stands there: 14, 17, 20 and 23 m at 5, 10, 25 and 45 m behind the edge
vec3 onPipe(vec2 q, float y, float high, float s, float one) {
    float r = length(q), t = s * 2. * SCALE.y, mass = smoothstep(.7, 1.1, s * SHARE), at = mix(min(y / high, 1.), 1., mass), a2_ = at * at, climbed = GOESUP * at * (.55 + .45 * a2_ * a2_ * at);       // throws it takes from the foot to that height
    vec2 e = FROM_.xy; float far_ = max(FROM_.z, 1.);       // across: by the angle from the eye's side, in metres as they are at the eye: by the metres at the front the lumps would slide as its ring widens
    return vec3((r - ROLL.w * one * (climbed - min(t, CRESTED))) * (1. / LONGER), (y - high) * mass + SETTLED * high * smoothstep(.1, 1., t - CRESTED), atan(e.x * q.y - e.y * q.x, dot(e, q)) * far_ * .7);
}
// The height at which the cells are asked for the dust of a place: in the face, before the roll has lifted it there, that of the foot. by: a chance, 0..1, each sample its own, so that the one goes over into the other without a line
float footed(vec3 x, float by) {
    float up = (x.y - land_) / CREST.x; if (CREST.x <= 0. || up > 6.) return 1e9; float s = (ROLL.z - length(x.xz - ROLL.xy)) / ROLL.w, hill = mound(1. - s * ROLL.w / ROLL.z); if (s < 0. || up > 1.4 && up > 1.1 + MOUND / 25. * hill || drawnRoll(x.xz, s) * (up > .7 && hill > .02 ? 1. : 1. - smoothstep(.6, .9, s / PEAK)) <= by) return 1e9; return max(land_, soil_) + .16 * CREST.x;       // on a slope over the level the cells have it over the ground itself
}
// Of a height y over the level, that over the ground of the sample's place where this stands higher, m by a crest of 25 m. The foot of the wall lies on the ground: told by the level it began on a slope as far back as the wall leans, and the slope before it lay bare in its shadow, black by a megaton
float overSoil(float y) { return max(y - max(soil_ - land_, 0.) * SCALE.y, min(y, 0.)); }
// x: how full of dust the place is, 0..1; y: how far this says it; z: the lump it is in, a normal number: what lies on the face is seen by its tone, for nothing there is lit
// Where x is not over 0 there is no dust, and it says about how far off that is, m, no farther than a twentieth of the crest too much: over it, or ahead of its edge. A ray may go so far at once (march.csh)
// Round the eye it lets go 1.35 RISES behind the edge, .3 more by the lumps and what begins() takes: past that nothing is asked, or in the murk nearly every sample read all its noises for a weight of nothing
vec3 rolled(vec3 x) {
    if (CREST.x <= 0. || !drawn_(x.xz)) return vec3(0); vec2 a = x.xz - ROLL.xy; float r = length(a), k = SCALE.x, s = (ROLL.z - r) * FROM_.w; if (s < -.8 || s * (1. - .97 * afar(x.xz)) > (distance(x.xz, EYE.xz) + FARTHER < HANDS - WIDELY ? min(1.9 * k * PEAK + .05, OVER_) : OVER_)) return vec3(0); float far_ = distance(x.xz, EYE.xz), hill = mound(r / ROLL.z);      // the first tongues of the cells run ahead of the drawn face, and were specks on the ground before it
    // over 25 m of crest the wall leans back from its foot over a third of its height: upright on the edge it had one tone with lumps as cut from paper, and with the foot as far back as the wall a strip of land lay bare
    vec3 wide_ = field(a, FIELD); READ(1); s -= (begins(wide_, CREST.x) + .25 * max(CREST.x - 25., 0.) * smoothstep(0., 8., overSoil((x.y - land_) * SCALE.y))) * FROM_.w; float u = s * SHARE; if (s <= 0.) return vec3(s * ROLL.w, s < -.06 && TROD > .5 ? 0. : s < -.3 ? -drawnRoll(x.xz, 0.) : drawnRoll(x.xz, 0.), 0);
    // the far murk's rise and the mound toward the stem are of the drawn dust alone, no cell stands so high: only far from the eye on the burst's side, or where the drawn goes over into the cells there was a step of ten metres and more, a dark band seen from a hill
    float y = (x.y - land_) * SCALE.y + sunk_, high = 25. + HUMPS * heaps(2.9 * wide_.x) + smoothstep(300., 1000., OFF - r) * (SWELLS * smoothstep(75., 1000., (ROLL.z - r) * SCALE.y) + MOUND * hill * (1. + .45 * (1. - hill) * wide_.x)), stays = clamp(u * k * (1. / .83) - 1., 0., 1.); float over_ = 1. - smoothstep(.9, 1.3, u * k) * clamp((y - high) / 5. - far_ / 250., 0., 1.);      // what the cells hold over the mass is seen: hidden, the dust further behind hung over a gap of sky. From half a cell over it on: far off a cell is eight metres high and its dust is blurred so far up, and lay on the mass in dark strokes
    if (y > high + 18.) return vec3((high + 18. - y) * k, drawnRoll(x.xz, s) * over_, 0);
    vec3 named = onPipe(a, y * k, high * k, s, k * .5);
    // the noise is a tile: read along its side it showed one figure again and again along the front. Turned askew to it, and a second, wider reading turned the other way
    vec3 one_ = mat3(.79, .36, -.49, -.21, .92, .33, .57, -.16, .81) * named, two_ = mat3(.62, -.31, .72, .47, .88, -.03, -.63, .36, .69) * named;
    float n = dot((textureLod(NOISE, one_ * (SCALE.y * (1. / 88.)) + .137, 0.) - .64) * 4.6, vec4(.2, .5, .6, .45)) + .3 * (textureLod(NOISE, two_ * (SCALE.y * (1. / 230.)) + .41, 0.).x - .64) * 4.6; READ(2); n *= .75 + .3 * wide_.z;
    // told_n: what its tone goes by, the great lump: told by themselves the small ones were white balls
    // near the eye round lumps of several sizes, some ten metres and smaller ones on them: on the face in a frame that goes with the front and up it at a fifth of its speed, in the mass by their place.
    // Not by their name: that lays a hundred metres of way on twenty of height, and what is as fine as this came out as flat scales
    float told_n = n, lone_ = GREATER_.x;      // by a greater crest its lumps grow by the root alone, and keep their size while the front runs: as great as the crest, a megaton's wall was a few smooth dunes
    // great_: a greater burst than 15 kt is looked at from farther off, so its lumps go on so many times farther, stand out by as great a share of the crest, and lose their finest, or they were white crumbs. Without it a megaton's wall was smooth dunes from 420 m on
    float let_ = smoothstep(.7, 1.1, u); float great_ = GREATER_.y; if (far_ < 420. * great_) {
        float near_ = 1. - smoothstep(150., 420., far_ / great_); n *= 1. - .65 * near_; told_n = n;
        vec4 v_ = (textureLod(NOISE, mat3(.62, -.31, .72, .47, .88, -.03, -.63, .36, .69) * (let_ < .5 ? vec3(y * k - GOES_ * ROLL.z, s * ROLL.w, named.z / .7) : x) * (GREATER_.z * (1. / 16.4)) + .71, log2(great_)) - .64) * 4.6; READ(1); near_ *= 1.6 * .183 * GREATER_.w * SCALE.y * (1. - .4 * smoothstep(.6, 1.4, u)) * min(3. * abs(2. * let_ - 1.), 1.); n += near_ * dot(v_, mix(vec4(.85, 1., .9, .7), vec4(1., .75, .55, .4), smoothstep(4., 18., y) * smoothstep(20., 90., far_ / great_))); told_n += near_ * dot(v_, vec4(.7, .5, .25, .1));
    }
    // the edge goes by the lumps, by up to a ninth of a crest and more where a hollow is: by the place along the front alone the face was a wall of slabs, each with a straight upright side, and its foot ran in even arcs
    // of a lump that stands out only so much, or it rose over the bricks the front has and was cut off flat; its tone is told by two thirds of it, or every knob had a pale rim, like cotton wool
    // How far off the dust is, where there is none: up to its top, or on to the face, whichever is nearer. The face is all but upright: by its top alone a ray at its foot was told to go thirty metres by a megaton, and went through all the dust that lies before a slope.
    // The face where a lump stands out the most (u, not in_): the ray's own lump is not the one it comes to
    float in_ = u - (1. / RISES) * SCALE.y * .11 * min(CREST.x, 25. + 8. * overSoil(y)) * clamp(1. - mix(.1, .7, smoothstep(0., 7., y)) * n, 0., 2.) * (1. - stays);
    float over = shaped(in_, high - 25.) + smoothstep(1., 5., u) * (mix(3.8, 1.2, afar(x.xz)) * wide_.z + 2.1 * wide_.x) + (n > 0. ? n / (1. + .35 * n) : mix(.35, 1., stays) * n) * (1.7 - .6 * stays) - y; return vec3(over > 0. ? min(over / (SOFTLY * (1. + stays + 1.5 * afar(x.xz))), 1.) : k * max(over, in_ < 1. && y < high ? min(u - pow(max(y, 0.) / high, STEEP), 0.) * RISES - 1. : over), drawnRoll(x.xz, s - .3 * k * PEAK * clamp(n, -1., 1.)) * over_, .65 * told_n);
}
// How full of dust a place toward the light is, 0..1, for the shade of a lump: rolled() with the wide shapes (wide_, high; far_, m) and the lump (n) of the shaded place itself, so that it asks no noise and names no lump. In full, four times for each sample seen, the shade was more than half of all the law's reckoning
float stands(vec3 x, vec3 wide_, float n, float high, float far_) {
    float y = (x.y - land_) * SCALE.y, s = (ROLL.z - distance(x.xz, ROLL.xy) - .25 * CREST.x) * FROM_.w; if (s <= 0. || s > OVER_) return 0.; y += sunk_;
    float u = s * SHARE, stays = clamp(u * SCALE.x * (1. / .83) - 1., 0., 1.), a_ = smoothstep(250., 500., far_); if (y > high + 18.) return 0.;
    return clamp((shaped(u - (1. / RISES) * SCALE.y * .11 * min(CREST.x, 25. + 8. * overSoil(y)) * clamp(1. - mix(.1, .7, smoothstep(0., 7., y)) * n, 0., 2.) * (1. - stays), high - 25.) + smoothstep(1., 5., u) * (mix(3.8, 1.2, a_) * wide_.z + 2.1 * wide_.x) + (n > 0. ? n / (1. + .35 * n) : mix(.35, 1., stays) * n) * (1.7 - .6 * stays) - y) / (SOFTLY * (1. + stays + 1.5 * a_)), 0., 1.);
}
vec3 rolling(vec3 x) { vec3 n = rolled(x); n.x = max(n.x, 0.); return n; }
// How the lump seen at a place goes, m/s, for the join with the last frames: by the air of the wide cells, which hardly moves, they drew every lump out into an upright strand. w: how far it is the roll's
vec4 rolls(vec3 x) {
    if (CREST.x <= 0.) return vec4(0); vec2 a = x.xz - ROLL.xy; float r = max(length(a), 1.), k = CREST.x / 25., s = (ROLL.z - r) / ROLL.w; if (s < -.05 || s > OVER_) return vec4(0);
    float mass = smoothstep(LETGO.x, LETGO.y, s / (k * .5)), at = clamp((x.y - land(x.xz)) / (25. * k), 0., 1.);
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
    vec2 a = x.xz - ROLL.xy; float t = (ROLL.z - length(a)) / (ROLL.w * PEAK); vec2 w = (textureLod(NOISE, vec3(a / (10.24 * FIELD.y), .37), 0.).yz - .64) * 4.6; READ(1);
    return smoothstep(.55, .95, t + LINED * smoothstep(.35, .7, t) * min(w.x + w.y + .25 * lump, 0.));      // no lower than the upper third of the face: under it single lumps stood as gold specks
}
