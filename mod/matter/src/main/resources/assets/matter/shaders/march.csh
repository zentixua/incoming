#include common
#include page
#include node
// The matter as the eye sees it. Default: half the frame's resolution, one jittered ray a pixel. FRONT: a small frustum volume
// with light and share of the scene seen in front of each depth (front.glsl), for whatever else is drawn among the matter.
#ifdef FRONT
layout(local_size_x = 4, local_size_y = 4) in;
layout(rgba16f, binding = 0) uniform writeonly image3D O;
#else
layout(local_size_x = 8, local_size_y = 8) in;
layout(rgba16f, binding = 0) uniform writeonly image2D O;       // light in front of the scene, share of the scene seen
layout(rgba16f, binding = 1) uniform writeonly image2D OD;      // distance the matter is seen at, of the scene; how far it moved since last frame (0..1; an offset, a place in half floats is a fifth of a pixel off)
#endif
layout(binding = 0) uniform sampler2D DIST;                     // depth of the world behind the pixel (reach.glsl)
layout(binding = 1) uniform sampler3D A;                        // openness of the low faces; w: air, an even byte: apart from the parent's
layout(binding = 2) uniform sampler3D S;                        // look.csh: scattered back by colour, extinction
layout(binding = 3) uniform sampler3D LIGHT;
layout(binding = 8) uniform sampler3D GLOW;
layout(binding = 9) uniform sampler3D FLOW;
uniform vec3 EYE, SUN, SUNC, SKYC; uniform mat4 RAYS, PREV;  // -1..1 square to direction; place from the eye to last frame's
uniform vec4 PIX;                                               // size, angle of a pixel, frame number
uniform vec4 JIT;                                               // place of the ray in its pixel, seconds since the last frame
#include rays
uniform ivec4 AREA;                                          // pixels this dispatch covers: first, and one past the last; beyond them there is no matter
// The time shown lies between two solutions, the first and the second of what follows: seconds since each was solved (the second: below 0 until its time);
// the half of the volumes each has. MIX.x: the share of the second.
uniform vec2 AGES, MIX; uniform ivec2 HALVES;
uniform vec3 BOX0, BOX1;                                        // all the matter
uniform int LIGHTS;                                             // fires, flashes and lamps among the matter
#ifdef NIGHT
uniform float FIRE;                                             // their light at the eye, share of white
#endif
uniform vec3 FOG;                                               // the world's fog where it is thick: start, end (0: none), 1 for an upright drum
#ifdef FLAMES
layout(rgba16f, binding = 3) uniform readonly image2D FLAMEAT;  // flames in the frame, two layers: distance, cover; the game knows no texture unit past the eleventh
layout(rgba16f, binding = 2) uniform writeonly image2D OF;      // in thirds. The ray when it met the flame: share of the scene seen, light; the flame's distance; 1, or 0 for no flame. Then the same of the further layer. Then the ray at the face of a cloud that is not the engine's: share, light by colours
uniform ivec2 GIVEN;                                            // flames, such clouds
#include face
#endif
uniform vec3 NODES;                                             // a place in the nodes' volumes is (node + c / 2) of these (node.glsl)
uniform float NEARS;                                            // how much of the air over the land is ours: a pack's low air has its horizon's light from the eye on
uniform vec4 NEARC;                                             // light of the air before the matter; how much it is night, 0..1 (MatterPicture.near)
uniform vec4 AIR, AIRC;                                         // air: haze, clean, weather 1/m, 1/height of haze; its light
uniform vec3 AIRS[18];                                          // what that light is more or less by the way, sixteen of them (MatterPicture.way) and the first two again: under a shader pack its own horizon, else 0
vec3 round_(vec3 d) { float x = d.x / max(abs(d.x) + abs(d.z), 1e-9), u = d.z < 0. ? 12. + 4. * x : 4. - 4. * x; return mix(AIRS[int(u)], AIRS[int(u) + 1], fract(u)); }
#ifdef COUNT
layout(std430, binding = 7) buffer Count { uint cnt[48]; };
uint reads = 0u, backs = 0u, bare = 0u, clear = 0u;
// By the share of the scene still seen at a sample, six bins (1 .7 .5 .35 .2 .1): all reads, those of its light, samples, samples that were lit
uint deep[24]; int bin_ = 0; uint upto = 0u, from__ = 0u; int binOf(float T) { return T > .7 ? 0 : T > .5 ? 1 : T > .35 ? 2 : T > .2 ? 3 : T > .1 ? 4 : 5; }
#define LIGHTS_ON from__ = reads;
#define LIGHTS_OFF deep[6 + bin_] += reads - from__;
#define READ(n) reads += uint(n)
#define TICK(n) n += 1u
#else
#define READ(n)
#define LIGHTS_ON
#define LIGHTS_OFF
#define TICK(n)
#endif
#include walk
#include reach
#define TILE
#include tile
#include detail
#include parcel
#if defined(VAST) && !defined(FRONT)
#include grained
#define FIELDS
#include bank
#include rolling
#endif
// A trial, off (docs/design/matter/shared-light.md): SHARES_.5 (and FEW_4): where less than that share of the scene is still seen, a ray works out the light of every fourth of its samples alone and holds it for the three after
// it. Which ones goes by its own chance, so the rays beside it light those between, and the join over neighbours and frames (resolve.csh) is where they share. Density, detail and depth stay each sample's own.
#if defined(SHARES) && !defined(FRONT)
#ifndef FEW
#define FEW 4
#endif
#define OWN own_
#else
#define OWN true
#endif
// The other trial, off: STRIDE_.5: there every sample stands for twice as long a piece, density and all, and the rays beside it, begun at other places, have those between.
#if defined(STRIDE) && !defined(FRONT)
#define STRIDED (T < STRIDE ? 2. : 1.)
#else
#define STRIDED 1.
#endif
const float WIDE = .7;                  // share of a broken cell's matter spread over its parent's
const float LONG = .35, SHORT = .08;     // steps in cells
#ifndef THIN
#define THIN .004
#endif
// Where the densest cell of an eighth is under that depth its steps are longer, up to 12 cells (5 by the 2.5 of a step in thin matter): none passes over more than .01 of depth. Thin
// dust lies far round every cloud, and rays through it and nothing else took half of all samples. The longest step of the eighth says it all: one value more in the loop, or
// that depth kept from walk(), takes 96 registers to 112.
// Matter thinner than this, 1/m, has no colour to go by: over a piece of the ray it hides nothing. The middle of a piece of the ray in a fold of dust is clean air with a trace of soot or mist, and the whole piece was
// taken for the cloud's body and lit as such: a pale or black sliver with straight edges.
const float TRACE = 3e-4;
const float LEAST = .001;               // cover and light that no display shows
// presentation: what is left of daylight deep inside, through brown dust and up from the ground: thick smoke is a dark warm grey from below. AIRC.w: none where no sky reaches the eye.
// LUMPS: in the dust a great burst's wave throws up it lies on the lumps, on their backs and not in their folds: an even light left a street under the wave one dark screen, in which nothing was seen to move:
// no sun comes there and next to no sky, and a ray passes several lumps, so that of their shade a fiftieth was left. The ninth power brings a tenth of the light back as shape.
const vec3 LAST = vec3(.030, .024, .017), LUMPS = vec3(1.2, .7, .34);
// By the eye, wholly up to 1 m and no more from ALONE on, that light goes by those lumps alone that are seen whole, not much wider than they are far. Inside the dust one sees 1 to 4 m: a lump of 8 to 32 m is wider than
// the whole picture, and by such lumps it was one even sheet for as long as one of them stood round the eye, and leapt to a dark fold in a frame as the next flew past.
// NEARBY: strength of lumps 16, 8, 4 and 2 m wide, wide ones to narrow ones as in the detail (width to the .42); those 16 times narrower have .312 of it. BACK, BRIGHTEST: logarithm of the light of a mean place and of the
// brightest back, a ninth part of it: by them the dust inside is about as light as by all its lumps (street of 15 kt, 8.6 to 21 s).
const float ALONE = 5., BACK = -.089, BRIGHTEST = .04;
const vec4 NEARBY = vec4(3.234, 2.417, 1.807, 1.351);
const float FOLD = 1.2;                    // presentation: deepest shade of a fold of the detail, optical depth
// presentation: light of the sky away from a low sun, share of the mean one: .6 to .8 on a wall under a clear sky (est.), less here, for the depth of a wave of dust at sunset
const float AWAY = .4;
// presentation: the dust a wave throws up is dark within: of what lights it in its own shade it has only so much, light from grain to grain (GRAINS, other matter .78), of the sky's (UNDER) and of what is left deep inside (DEEP_).
// So its face turned away is dark and its crests alone are lit; by the light of other smoke face and crest were of one tone
// Close to an eye that stands in it (3 to 14 m) it has all of that last light, and by the reference that is a rust brown: there it is brown, not black. LUMPS and DEEP_ go together: their product is the shade of the mass seen from outside
// What looks at the open sky keeps it (TOPS), and a lump turned to the burst up to so much more of its light (LIT_): the crests alone are lit
// presentation: a burst's light goes from dust to dust in a wave and comes out of it a rust brown (BROWNS); and it comes round the crest to the side turned away, by the shade there and not by its fifth power (ROUNDS): by the
// evening sky alone the dark face was blue-black under a gold crest. In the light and not in the dust, which by day is a grey brown (GroundWave)
#ifndef FACED
#define FACED .26
#endif
// presentation, as the sample stands: how far it is on the front's face, which looks away from the burst and lacks DARKS of its light; how far it is the wave's own dust; and what the drawn roll has over its light: the face FACES; the murk
// behind the crest a bright band from afar, nearest to the crest most, and by the eye held down (MURKY), or it lay on the body as pale patches; and on the crest a thin rim (RIMS), where the dust is thin on the way to the burst (RIMT)
float face_ = 0., wave_ = 0., rim_ = 0.; const float DARKS = .1, LIFTS = .02, DIMS = .7, FACES = .4, MOST_ = .4, MURKY = -.4, RIMS = 1., RIMT = 4.;
const vec3 BROWNS = vec3(1.25, .62, .22); const float ROUNDS = 1.7;
const float GRAINS = .4, UNDER = .4, DEEP_ = .13, TOPS = 1., LIT_ = 1.5;
// Matter denser than this over the way to the sun, optical depth, shades its folds as if it were as dense as this: the shade goes by the fold's slope. By the whole depth, ten in a cell
// of a hundred metres, a fold was wholly dark or not at all, and a cloud under a high sun had the spots of camouflage.
const float HELD = 8.;
// presentation: clouds kilometres high (VAST: a program of its own, or every scene would pay its registers) have the light of a solid body of round knobs. A knob is lit by its slope: towards the sun where the sun
// comes, towards the sky in the shade, a slope over NEAR_ of a cell and not from knob to knob: a place a knob away is another knob, and light and shade fell in patches, as on cotton wool.
// Only the bottom of a crease is dark, from DEEP down. Slope and crease go by the lumps of 32 m and up (`knobs`): finer ones turn within the step, and their light and shade were a fur on every knob. In turn: how fast a slope takes light, how much of the sun's and of the sky's it takes, sunlight and skylight that a crease loses.
const float ROUND = 1., TURNED = .9, NEAR_ = .3, DEEP = .4, CREASE = 5., DIM = 1.5;
// A slope has no size, so by it a small knob takes as much light and shade as a great one, and the face was one even field of them, the "brain", whatever the gas did under it. The gas's own lobes are lit by the nodes (light.csh, `faced`), and
// there a GRAIN is left of the knobs' light (est., by the sizes of light and shade on film of Plumbbob): on a cap whose fire is out (EASE). The burning ball and the stem keep all of it.
const float GRAIN = .12;
// FULL: a cell through which so much optical depth lies is full, however much denser its neighbours are. By their share alone gas that nobody sees through was cut away beside a dense stem, and the stem to half its width.
// So it is with a wave's dust: its billows are as wide as it is thick, and they cut it through to the ground.
const float FULL = 3.;
// presentation: in cells wider than this, m, and by the way from the eye, the dust round the cloud keeps the lumps it has in such ones. Cells grow for the whole view together, and every billow of a band of dust gave way to one
// twice as wide within half a second. By one width everywhere the far dust was an even bristle.
// Nor are they narrower by the eye, where cells are of a metre or two.
const float ALIKE = 12., AFAR = .01, GATHERS = 3., VEIL = .3;
// And there the light is that of a clear day on a great body: the sun's part over that on other smoke, the sky's and the ground's, a fire's within. By the light of small smoke the sky gave as much
// as the sun, and a cap was pale all over.
const float SUNNY = .78, OPEN = .65, WITHIN = .7;
// presentation: what in the shade is turned to the sky has up to so much more of its light: dark smoke there was darker than the air before it is light, its knobs were lost and the face was flat
const float SHADED = 4.;
// A place in the cells of brick b, not nearer than its cell's middle to a side that is shut with air behind it: matter there is
// not mixed in. Ground and walls behind a side hold nothing, towards them the matter thins as in the open.
vec3 within(int b, bool walls, vec3 c, out bool apart) {
    apart = false; if (!walls) return c;
    ivec3 n = clamp(ivec3(floor(c)), ivec3(-1), ivec3(16)); vec3 f = c - vec3(n); vec4 o = texelFetch(A, tex(b, n), 0); READ(1);
    apart = (int(o.w * 255. + .5) & 1) == 0; if (o.w <= 0.) return c;
    for (int a = 0; a < 3; a++) {
        ivec3 e = ivec3(0); e[a] = 1;
        if (f[a] < .5) { if (o[a] <= 0. && n[a] > -1) { READ(1); if (texelFetch(A, tex(b, n - e), 0).w > 0.) c[a] = float(n[a]) + .5; } }
        else if (n[a] < 16) { vec4 q = texelFetch(A, tex(b, n + e), 0); READ(1); if (q[a] <= 0. && q.w > 0.) c[a] = float(n[a]) + .5; }
    }
    return c;
}
// Where a sample's brick lies is read for each sample, and again where it is needed again: kept, it costs a card more in registers than the reads do.
// high: the half of the volumes the ray sees.
vec3 cellsOf(int b, vec3 x) { return x / CELL[br[b].org.w] - vec3(br[b].org.xyz) * 16.; }          // a place in the brick's cells
vec3 nodeOf(int b, int high) { return vec3(inHalf(br[b].base.xyz / 18 * 10, high)) + 1.; }
vec4 cellAt(int b, vec3 c, int high, out bool apart) { bool w = walled(b); return textureLod(S, halfAt((vec3(br[b].base.xyz) + 1. + within(b, w, c, apart)) / SZ, high), 0.); }
// The sky's light on matter that a fire lights too. The blue of a night is what the eye makes of light too weak for colour: beside a fire it sees the
// flame's own hue, and what the sky adds is faint and grey; so it is wherever the eye looks, once the fire's light reaches it. Added as it is, the
// blue turned every cloud lit by a fire pink and violet. By day nothing changes, and the program of the day has none of it.
#ifdef NIGHT
vec3 beside(vec3 sky, vec3 fire, float night) {
    float s = dot(sky, vec3(.2126, .7152, .0722)), k = night * max(smoothstep(.2, 1.5, max(fire.r, max(fire.g, fire.b)) / max(s, 1e-5)), smoothstep(.01, .3, FIRE));
    return mix(sky, vec3(.3 * s), k);       // presentation: .3
}
#endif
float acrossOf(vec3 d, int l) { d = abs(d) / CELL[l]; return 1. / max(d.x, max(d.y, d.z)); }
const float NEARLY = 2.;                                        // the longest piece at the eye, m; farther off one is as long as half its way
const float PIECE = 20.;                                        // and where there is fire
uniform vec4 HEATED; uniform float HEATS;                       // MatterPicture.heated: which way fire lies and how far its nearest is, m; the least cosine to that way of a ray that may meet it
float foot(float t) { return max(t * PIX.z, .002) * 1.2; }        // of the detail's finest lumps on their way in the eighth that begins at t, m
float along(float x) { if (abs(x) < 1e-4) return 1. - .5 * x; return (1. - exp(-x)) / x; }
// The pixel of this ray, and its place in the frame. Asked for again at the end: what a ray keeps through its loop costs registers all the way.
ivec2 pixel() {
    ivec2 q = ivec2(gl_GlobalInvocationID.xy);
#ifndef FRONT
    if (HALF.x == 1) q.x = q.x * 2 + ((q.y + HALF.y) & 1); else if (HALF.x == 2) q = q * 2 + turnOf();
#endif
    return q + AREA.xy;
}
vec2 placeOf(ivec2 q) { return (vec2(q) + .5 + JIT.xy) / PIX.xy; }
#ifdef FLAMES
// Where on its way the ray d is asked for: the two flames, the cloud's face
vec3 stops(vec3 d) {
    ivec2 full = textureSize(DIST, 0); vec4 f = vec4(0); if (GIVEN.x == 1) f = imageLoad(FLAMEAT, clamp(ivec2(placeOf(pixel()) * vec2(full)), ivec2(0), full - 1));
    return vec3(f.y > .004 ? f.x : -1., f.w > .004 ? f.z : -1., GIVEN.y == 1 ? max(face(d), .01) : -1.);
}
// Keeps the ray as it is at the place it was asked for, and tells of the next; -1: none
float met(vec3 d, float at, float T, vec3 C) {
    vec3 s = stops(d); float next = 1e10; int third = imageSize(OF).x / 3;
    for (int k = 0; k < 3; k++) { if (abs(s[k] - at) <= 1e-5 * at) imageStore(OF, pixel() + ivec2(k * third, 0), k == 2 ? vec4(T, C) : vec4(T, C.r + C.g + C.b, at, 1)); if (s[k] > at + 1e-5 * at) next = min(next, s[k]); }
    return next < 1e10 ? next : -1.;
}
#endif
#if defined(VAST) && !defined(FRONT)
#define HOTS 8                                  // the earlier solution's four, then the later one's
#include hot
// Light of matter at a temperature, by day's white: the black body round the wavelengths of red, green and blue, each full on its own, as film takes it: red, orange, yellow, white.
// presentation: FILM: red is two thirds full at this temperature, K; SOFT: light goes with this power of the black body's, or between white and black lay but 200 K; TORN: a knob, that has
// shone longest, is so much cooler than the mean by its height, and what a crease lets out so much hotter: the crust breaks along the knobs, on film of Fizeau from the third second; BLINDS:
// HOTTER: what is white hot is by so much over the white of the screen, or it was a dull cream disc;
// burning gas hides what is behind it so many times more than its smoke does, or the sky stood lilac in its thin places
uniform vec2 FINER;                              // shares of the knobs and of those half as wide in the cracks of the fire (MatterPicture.cracks): one for the view
const float FILM = 1900., SOFT = .5, TORN = .18, BLINDS = 3., HOTTER = .8;
// presentation: the hue of what is over white is the drawn ball's on film: in neutral white, the smoke that comes out of it early stood beside it as cotton
const vec3 HOTTEST_HUE = vec3(1., .92, .55);
vec3 burns(float kelvin) { return vec3(1., .15, .02) * exp(vec3(23587., 26160., 30942.) * SOFT * (1. / FILM - 1. / clamp(kelvin, 300., 5000.))); }
// EASE: of the youngest cloud and of the next, how far the fire of its cap is out, 0 to 1; the height at which the great lobes begin (RELIEF in detail.glsl), under the cap, for the stem keeps its knobs; one over the
// height in which they do (MatterPicture.ease). They go in `great`, over 1, and the slope's strength SLOPE comes ready: a value more in the loop, or a product worked out here, took 96 registers to 112.
uniform float SLOPE; uniform vec3 EASE[2];
uniform vec4 SKIN[3], HUE[3];                   // bodies whose skin is young, from the ground to their top: middle across, height up to which it is but a stem (y), radius; how it tints the light it scatters, and how young it is, 2: its fire shows, under 1: its tint goes, 0: no longer
// presentation: nearer than some hundreds of m such a lump fills a good part of the view, and by the light of far ones it was one flat brown patch between blue black holes, as on camouflage. There slopes are softer
// to the light, and what comes through the smoke lies in the holes too: 1 far off, less by the eye (MatterPicture.hard).
#ifdef NIGHT
float hard() { return 1.; }                     // by night no such patches are seen, and it would take 96 registers to 110
#else
uniform float HARD; float hard() { return HARD; }
#endif
#endif
// How far the lumps in cells so wide are those of a cloud kilometres high: in a young one from cells half as large on. It begins in cells of 16 m, and drawn as small smoke until they grew it changed its whole skin
// within a second (11 kt at 9 s), and was a fur before. Beside it the dust of a wave is small smoke: by the great lumps it lay in long smooth smears.
// Steps and shade of lumps go by the cells they are drawn for, or the small ones were passed over.
#ifdef VAST
#define LUMPY min(cell, 1.4 * size_)
#else
#define LUMPY cell
#endif
#ifdef VAST
// How far out p is, in radii of cloud b. Under a cap that has risen the cloud is but its stem: the wave's dust on the ground there, taken for the cloud's own, lay in its great lumps as smooth brown patches on black
// between the stem and the small billows by the eye. The cloud's own mist and smoke hang there too, and are its own out to the cap's edge (`dust` 0): they stood white before the dark stem.
const float STEM = .35;
float outOf(int b, vec3 p, float dust) { vec4 c = SKIN[b]; return distance(p.xz, c.xz) / max(c.w * mix(mix(1., STEM, dust), 1., smoothstep(0., .4, (p.y - c.y) / max(c.w, 1e-3))), 1e-3); }
float great(float cell, vec3 p, float dust) { return smoothstep(10., 30., cell * (2. - smoothstep(.9, 1.1, outOf(0, p, dust)))); }
// Written two ways, for either way the card's compiler takes 96 registers by one light and 110 by the other. By day a place asks the cloud it is in; by night all, which is the same, as the older one's lobes begin over the younger.
float lobed(int k, float y) { return EASE[k].x * clamp((y - EASE[k].y) * EASE[k].z, 0., 1.); }
#ifndef NIGHT
float greater(float cell, vec3 p, float dust) { float out_ = smoothstep(.9, 1.1, outOf(0, p, dust)); return smoothstep(10., 30., cell * (2. - out_)) * (1. + mix(lobed(0, p.y), lobed(1, p.y), out_)); }
#define GREATER greater(size_, EYE + d * t, dust_)
#else
#define GREATER great(size_, EYE + d * t, dust_) * (1. + max(lobed(0, EYE.y + d.y * t), lobed(1, EYE.y + d.y * t)))
#endif
// The dust a wave throws up, by its colour, dark and brown (blue over red; share of the red given back): soot, drops and the pale dust of walls are none. Pale dust must be browner to be taken for it than dark dust.
// It lies beside the clouds: their caps and stems hold the same.
float brown(vec4 a) { float pale = smoothstep(.3, .36, a.r / (a.w + 1e-7)); return 1. - smoothstep(mix(.68, .56, pale), mix(.74, .66, pale), (a.b + 1e-7) / (a.r + 1e-7)); }
// That dust with the pale one of walls in it, by how much of the light it gives back: soot gives back a sixth, drops nearly all.
float dusty(vec4 a) { float g = a.r / (a.w + 1e-7); return max(brown(a), smoothstep(.22, .35, g) * (1. - smoothstep(.75, .88, g))); }
float beside_(vec3 p) { float o = 1.; for (int b = 0; b < 3; b++) o *= smoothstep(.9, 1.1, outOf(b, p, 1.)); return o; }
#else
float great(float cell, vec3 p, float dust) { return 0.; }
#define GREATER 0.
#endif
#if defined(VAST) && !defined(FRONT)
#ifndef TR
#define TR .45
#endif
#ifndef FRAY
#define FRAY .7
#endif
#ifndef GAIN
#define GAIN 1.25
#endif
#ifndef KEY
#define KEY .1
#endif
#ifndef SELF
#define SELF .32
#endif
#ifndef THICKS
#define THICKS 2.
#endif
#ifndef PALES
#define PALES .45
#endif
#ifndef ENDS_
#define ENDS_ 5.
#endif
// presentation: how much a lump of the drawn face is told by the face's own darkness: a hollow is darker, a back less dark, softly, for with hard ends the face was two flat tones. Told by the skylight alone (TONED) the colour evened it out, and one did not see the face turn
#ifndef LUMPED
#define LUMPED 2.4
#endif
#ifndef TONED
#define TONED .9
#endif
#ifndef SHUTS
#define SHUTS .4
#endif
#ifndef GAPS
#define GAPS .8
#endif
#ifndef OPENS
#define OPENS .24
#endif
const float FULLY = .5;      // FULLY: extinction, 1/m, of dust that shades wholly
#endif
#if defined(VAST) && !defined(FRONT)
uniform float VEILS;       // how far the eye is over thin dust, 0..1 (Waves.over)
#ifndef EVENLY
#define EVENLY .4
#endif
uniform float SPRAY;      // over open water the front's wall is white spray (Waves.sprays): metres between two of the four numbers; 0: all of it is earth
const float WHITED = .25;  // share of the open light that spray by the eye has at least
uniform vec4 SPRAYS[128];  // by the way out from the burst: how far it is spray, at its edge and so many metres behind it, twice, three times as many
float sprayed(vec2 x) {
    // presentation: where earth and spray meet the one goes into the other by lumps some tens of metres wide, not evenly: a coast along the front's way was a broad pale fade
    float lump_ = (textureLod(NOISE, vec3(x / 320., .61), 0.).x - .64) * 1.4; READ(1); x -= ROLL.xy; float u = fract(atan(x.y, x.x) / 6.2831853 + 1.) * 128., t = clamp((ROLL.z - length(x)) / SPRAY, 0., 3.); int i = int(u);
    float way_ = dot(mix(SPRAYS[i & 127], SPRAYS[(i + 1) & 127], fract(u)), max(1. - abs(t - vec4(0, 1, 2, 3)), 0.)); return smoothstep(.3, .7, way_ + 2. * way_ * (1. - way_) * lump_);
}
// How far this is the front's own: by its colour, brown dust or white spray
float waved(vec4 a) { return max(brown(a), step(1e-3, SPRAY) * step(.7 * a.w, a.b)); }
// How far a place is on a front's bank: from its edge to where its dust stands for itself, for its light, however long ago it passed: where the drawn roll ends the cells' dust beside it is as lit, or the one ended in a dark line. Not by the stem
float banked(vec2 x) { float a = afar(x), r = distance(x, ROLL.xy); return step(r, ROLL.z + ROLL.w) * smoothstep(.35, .55, r / ROLL.z + .3 * a) * DRAWS; }
#endif
void main() {
    float t = 0., T = 1., md = 0., end, stop, j; vec3 C = vec3(0), d; uvec2 phases; bool two;     // two: the ray sees the second solution
    {
    ivec2 q = pixel(); if (any(greaterThanEqual(q, AREA.zw))) return;
    vec2 uv = placeOf(q); uint met_ = tileOf(ivec2(uv * vec2(HALVED)));
#ifdef FRONT
    if ((met_ & (MAY | MAY_WAS)) == 0u) return;       // nothing now and nothing left of the last frame's
#endif
    vec4 r = RAYS * vec4(uv * 2. - 1., 1., 1.); d = normalize(r.xyz / r.w);
    d += vec3(equal(d, vec3(0))) * 1e-6; vec3 inv = 1. / d;
#ifdef FRONT
    end = 15600.; j = .5;
#else
    ivec2 full = textureSize(DIST, 0); end = min(reach(texelFetch(DIST, clamp(ivec2(uv * vec2(full)), ivec2(0), full - 1), 0).x, d), REACH);
    vec2 grid = gridOf(q);      // even among this frame's rays
    j = fract(52.9829189 * fract(dot(grid + 5.588238 * mod(PIX.w, 64.), vec2(.06711056, .00583715))));   // even in space; it wanders, or its columns stand as stripes in dense haze
#endif
    float ct = dot(d, SUN); vec4 ph; { float g = .62; for (int o = 0; o < 4; o++) { ph[o] = mix((1. - g * g) / pow(1. + g * g - 2. * g * ct, 1.5), .91 / pow(1.09 + .6 * ct, 1.5), .4) * .25; g *= .5; } }
    phases = packed_(ph);
#ifdef VAST
    ends(d);
#endif
    vec3 b0 = (BOX0 - EYE) * inv, b1 = (BOX1 - EYE) * inv, bn = min(b0, b1), bx = max(b0, b1); stop = min(end, min(bx.x, min(bx.y, bx.z))); t = max(max(bn.x, bn.y), max(bn.z, 0.)); if ((met_ & MAY) == 0u) stop = 0.;
    // a ray sees one of the two solutions all its way, the second with its share: the past averages them, and once its time has come every ray sees the second.
    // Here is no noise and no past in front of other things: there each sample of a ray sees one of them, each of its own, and so the ray their mean
#ifdef FRONT
    two = MIX.x >= 1.;
#else
#ifdef SAME
    two = MIX.x >= .5;
#else
    two = later(q, PIX.w, MIX.x);
#endif
#endif
    }
#ifdef COUNT
    for (int k = 0; k < 24; k++) deep[k] = 0u;
#endif
    float carry = j, fine = .5, first = t;     // never back behind the eye
#ifdef FLAMES
    float flame; { vec3 s = stops(d); s = mix(s, vec3(1e10), lessThan(s, vec3(0))); flame = min(s.x, min(s.y, s.z)); if (flame == 1e10) flame = -1.; for (int k = 0; k < 3; k++) imageStore(OF, pixel() + ivec2(k * (imageSize(OF).x / 3), 0), vec4(k == 2 ? -1 : 0)); }
#endif
#ifdef FRONT
    ivec2 q = pixel(); int slice = 0;
#endif
#ifdef FLAMES
    // Nothing is before what the eye stands in, a fireball by one inside its light
    if (flame > 0. && flame <= .01) flame = met(d, flame, 1., vec3(0));
#endif
    // Of the solution seen; by name, for read by index they cost a card more, and asked for each time
#define high (two ? HALVES.y : HALVES.x)
#define age (two ? AGES.y : AGES.x)
#define night NEARC.w
#define SEEN (int(SZ.x * SZ.y * SZ.z / 5832. + .5) * 8)
#if defined(SHARES) && !defined(FRONT)
    uint held_ = 0u;       // the light held, a byte a colour
#endif
    int b = -1, i = 0, nn = 0;
    for (int n = 0; n < 260 && t < stop && T > .025; n++) {
        nn = n; vec3 p = EYE + d * (t + 1e-3), lo, size; int l, L = clamp(int(floor(log2(max(t * PIX.z, .25) * 4.) + j - .5)), 0, TOP);
#ifdef FRONT
        if (MIX.x > 0. && MIX.x < 1.) { seenOr = SEEN; } else { seenAt = high * SEEN; }
#else
        seenAt = high * SEEN;
#endif
        bool any_ = walk(p, L, 2e-5, b, l, lo, size);
        float te = min(ahead((lo + step(0., d) * size - EYE) / d, t), stop);
        if (!any_) { t = max(te, t + 1e-2) + 1e-3; continue; }
#ifndef FRONT
        // the detail's finest waves are chosen once a piece: one that begins at the eye had those of a hand's breadth all its way, and its side stood as an upright edge in the dust
        te = min(te, 1.5 * t + NEARLY);
#ifdef VAST
        // nor is it longer than that where there is fire: whether smoke or a wave's dust is met is asked at one place of it, and in the wide cells at a stem's foot one ray took the smoke for dust and saw the white fire
        // through the gaps that dust has, its neighbour did not: a grid of bright dots. Everywhere it would cost a sixth of the frame's rate
        te = min(te, max(1.05 * t, dot(d, HEATED.xyz) > HEATS ? HEATED.w : 1e9) + PIECE);
#endif
#ifdef VAST
        float mid = mix(t, te, .5);                                                             // one place for all rays: by one of chance neighbours took a piece for smoke and for dust, white grains before the dust
#else
        float mid = mix(t, te, j);
#endif
#endif
        // cells of the coarse levels are flat: across, how far a ray goes in one of them
        float cell = CELL[l].x, most = min(cell, acrossOf(d, l)) * clamp(THIN / (heldAt(b * 8 + int(dot(floor(lo / size + .5) - vec3(br[b].org.xyz * 2), vec3(1., 2., 4.)) + .5)) * cell), 1., 5.), st = most * fine, s, wide;
#ifdef FLAMES
        // what a sample tells counts for the whole of its step: none that begins before a flame or a face reaches past it, or a ray whose chance put its first sample there had all that lies behind before it
        if (flame > t) st = min(st, max(flame - t, .01));
#endif
        s = t + st * carry; wide = st;
#ifndef FRONT
        // what waves the detail has goes by the size of cells without a step where a level ends (light.csh), or thin haze showed the border as a straight edge
        float dust_ = 0., got, size_ = textureLod(GLOW, (vec3(inHalf(br[b].base.xyz / 18 * 10, high)) + 1. + ((EYE + d * mid) / CELL[l] - vec3(br[b].org.xyz) * 16.) * .5) * NODES, 0.).w; READ(1); size_ = max(size_, cell * .5);
#ifdef VAST
        { vec4 y = vec4(0); for (int k = 0; k < 3 && y.w <= TRACE; k++) { y += textureLod(S, halfAt((vec3(br[b].base.xyz) + 1. + cellsOf(b, EYE + d * mix(t, te, k == 0 ? .5 : float(2 - k)))) / SZ, high), 0.); READ(1); }     // look.csh; the middle may be clear air, then the end and the beginning. Worded so that by day and by night the card's compiler takes 96 registers. Summed: the denser says the colour
          dust_ = max(brown(y), step(y.w, 0.)); soft = lies = brown(y) * beside_(EYE + d * mid); float was = size_; size_ = max(size_, ALIKE * dusty(y) * beside_(EYE + d * mid)); lies *= clamp(.2 * was - 1., 0., 1.); full = size_; size_ = mix(size_, min(size_, max(ALIKE, AFAR * mid)), lies); }
#endif
        Octaves wa = spread(GREATER, size_, foot(mid), T < .35 ? size_ * .4 : 0., got);
#endif
        for (; s < te && T > .025 && i < 400; s += st) {
#ifdef FLAMES
            for (int k = 0; k < 3 && flame > 0. && s >= flame; k++) flame = met(d, flame, T, C);     // kept to the end it would cost the loop registers
#endif
#ifdef FRONT
            for (; slice < 37 && exp2(float(slice) * 12. / 31.) - 1. < s; slice++) imageStore(O, ivec3(q, slice), vec4(C, T));
#endif
            i += 1;
#ifdef COUNT
            deep[bin_] += reads - upto; upto = reads; bin_ = binOf(T); deep[12 + bin_]++;
#endif
#ifdef FRONT
            two = fract(float(i) * .61803) < MIX.x || MIX.x >= 1.;
#endif
            // no compiler knows that these stay the same from sample to sample: it would read them once a brick and keep a dozen numbers through the loop, a block of registers more (NIL is 0)
            int h = b + int(NIL) * i;
            // a brick that begins or ends is seen as its parent, by as many samples as sixteenths of the way: its matter, light and densest neighbourhood at once, or thin edges leapt when it went.
            // Beside walls the parent does not have all the matter yet: there it is taken as the parent will have it
            // All that lies on the nodes is the parent's there too: by its own a hill's dust kept other lumps to the last moment, and they changed in one frame.
            bool as_ = fract(j + float(i) * .41421) < .0625 * float(br[h].grain) && br[h].par >= 0; if (as_ && !walled(h)) { h = br[h].par; as_ = false; }
            vec3 held = EYE + d * s;       // where the cells are asked
#if defined(VAST) && !defined(FRONT)
            // the face of a roll is its own: what is asked in it neither its being nor its dust nor its light has from the cells. In the first hundred metres behind the edge they hold none yet: asked there, at a place of chance, one ray found some
            // and its neighbour went deeper, and the face was a weave of dots; its foot, where they held none at all, was missing or as pale as the crest
            // Farther back, on the hill towards the stem, the old way: only where the cells have dust within 120 m
            { vec2 lies_ = lands(held.xz); land_ = lies_.x; soil_ = lies_.y; READ(1); }
            float foot_ = footed(held, fract(j + float(i) * .32471)); bool by_ = foot_ < 1e8 && held.y > min(land_, soil_) - max(4., .2 * CREST.x) && ROLL.z - distance(held.xz, ROLL.xy) < 5. * RISES;      // not under the ground: where the land is beyond the view's reach nothing hid it there
            if (foot_ < 1e8 && !by_) { held.y = min(held.y, foot_); held.xz -= normalize(held.xz - ROLL.xy) * 120. * fract(j + float(i) * .7549); h = finest(0, held); READ(1); if (h < 0) { s += most - st; continue; } as_ = false; }
#endif
            int n_ = as_ ? br[h].par : h; vec3 lc = (nodeOf(n_, high) + cellsOf(n_, held) * .5) * NODES; vec4 fl = textureLod(FLOW, lc, 0.); READ(1);
            vec3 gone = abs(fl.xyz * age) / CELL[br[n_].org.w]; float room = 2. - max(gone.x, max(gone.y, gone.z));                          // the nodes vouch for two cells around, less what the matter moved since
            float cell = CELL[br[h].org.w].x * (as_ ? 2. : 1.); bool empty_ = fl.w * cell < 1e-5 && room > 1. && !as_;
#ifdef FRONT
            // the way on is for both solutions: a burst that only the other has is not to be stepped over
            if (empty_ && seenOr > 0) { empty_ = textureLod(FLOW, vec3(lc.xy, lc.z + .5 - float(high)), 0.).w * cell < 1e-5; READ(1); }
#endif
#if defined(VAST) && !defined(FRONT)
            empty_ = empty_ && !by_;
#endif
            if (empty_) { TICK(clear); s += max(room * acrossOf(d, l), most) - st; continue; }
            bool apart, far_; vec4 a; {
                vec3 x = held - fl.xyz * age, c = cellsOf(h, x);
                if (age != 0.) {                                // between two solutions the matter goes with its velocity: on from the first, back from the second
                    if (any(lessThan(c, vec3(-.5))) || any(greaterThan(c, vec3(16.5)))) { h = finest(l, x); READ(1); if (h < 0) continue; c = cellsOf(h, x); as_ = false; }
                    if (as_) lc -= fl.xyz * age / CELL[br[n_].org.w] * .5 * NODES; else lc = (nodeOf(h, high) + c * .5) * NODES;
                }
                // what the parent's cells will hold there once this brick is gone: the middle of one of the eight around, each as often as it weighs there, and from the brick itself, for till then
                // the parent does not know of rooms and of the air over roofs (restrict.csh). A read of its own, or its densest matter, costs a card a block of registers more
                if (as_) { vec3 r = RAT[br[h].org.w], g = c / r - .5; c = clamp((floor(g) + step(fract(j * vec3(7.31, 13.77, 29.13) + float(i) * .7549), fract(g)) + .5) * r, vec3(-.5), vec3(16.5)); }
                a = cellAt(h, c, high, apart); READ(1);
            }
#if defined(VAST) && !defined(FRONT) && !defined(CALM)
            // The law is asked once a sample and here, before light, noise and grains are read: over the drawn bank there is nothing, whatever dust the cells hold there, and by the wave's coming that was every fourth sample of a ray.
            // Another's smoke is no matter of the law and goes on (`other_`)
            vec3 roll_ = vec3(0); if (CREST.x > 0. && T >= .1) {
                // as the bank goes a sample that by its chance cannot be the roll's does not ask: what it was told weighed nothing
                if (fract(j + float(i) * .32471) + 1e-4 <= DRAWS || DRAWS >= 1.) roll_ = rolled(EYE + d * s); if (roll_.x <= 0. && a.b <= .8 * a.r && a.r <= .32 * a.w && fract(j + float(i) * .32471) + 1e-4 <= (roll_.y < 0. ? -roll_.y * brown(a) : roll_.y)) {
                    float few_ = max(max(.4, .003 * s), -GAPS * roll_.x); TICK(bare); if (st > 1.7 * few_) { TICK(backs); s -= st; st = few_; s = max(s, first - (1. - j) * st); } else st = min(st * 1.6, few_); continue; }
            }
#endif
            LIGHTS_ON vec4 li = textureLod(LIGHT, lc, 0.); READ(1); LIGHTS_OFF
#if !defined FRONT && !defined VAST
            li.x += 1e-5 * size_;                               // nothing to the eye: used here, size_ lets the compiler do with 96 registers and not 112 (registers.py)
#endif
#if defined(SHARES) && !defined(FRONT)
            bool own_ = T >= SHARES || held_ == 0u || (i + int(j * 64.)) % FEW == 0;
#endif
            float heat = 0., k = DETAIL * min(li.z, 1.), g = WIDE * min(k, 1.), fold = 1.;
#ifdef VAST
            float vast_ = great(size_, EYE + d * t, dust_);
#ifndef FRONT
            if (by_) vast_ = 0.;
#endif
            float shut = mix(1., SUNNY, vast_), slope = 0.; g *= 1. - vast_;      // their bodies are full to the edge: beside one the parent's mean of it stood as a flat slab a brick away
#endif
            if (g > .02 && !apart) { int up_ = br[h].par;
                if (as_ && up_ >= 0) { int more = br[up_].par; if (more >= 0) up_ = more; }
                if (up_ >= 0) { a = mix(a, cellAt(up_, cellsOf(up_, held - fl.xyz * age), high, far_), g); READ(1); } }
#if defined(VAST) && !defined(FRONT)
            if (by_) a = mix(vec4(.054, .0446, .0352, .2), vec4(.17, .171, .174, .2), SPRAY > 0. ? sprayed(held.xz) : 0.);      // the wave's dust over turf, or its spray over open sea, dense enough for THICKS
#endif
            float e = a.w;
#ifdef VAST
            fl.w = mix(fl.w, max(e, min(fl.w, FULL / (size_ * (1. + .4 * smoothstep(7., 12., size_) * (1. - vast_))))), max(vast_, brown(a)));
            // presentation: thin dust by the eye gathers in its lumps, as much as before in all: spread evenly it was a smooth pale hump among billows
            fl.w = max(fl.w, min(GATHERS / size_, 5. * e) * dusty(a) * (1. - vast_) * (1. - smoothstep(150., 350., s)));
#endif
            if (e * cell < 1e-5) { TICK(bare); st = min(st * 1.6, most); continue; }
            wide = min(min(most, CELL[l].x) * max(mix(.6, .3, smoothstep(.05, .4, T)) / (max(fl.w, e) * CELL[l].x), mix(1., LONG, smoothstep(.01, .12, e / max(fl.w, e)))), 2.5 * most) * STRIDED;
#ifndef FRONT
#ifdef PLAIN
            k = 0.;
#endif
            if (T < .1) k = 0.;                                 // behind nine tenths of cover nobody sees it
            if (k > .02) {
#if defined(VAST) && !defined(FRONT)
                float e_ = e, li0 = li.x, sky0 = li.y;
#endif
#if defined(VAST) && !defined(FRONT) && !defined(CALM)
                // a sample that is the drawn roll's has its dust, its lumps and its light of the law alone: the detail, the grains and a fold's shade would be thrown away, and are not read
                bool drawn = roll_.x > 0. && fract(j + float(i) * .32471) + 1e-4 <= roll_.y && vast_ <= 0.;
#else
                const bool drawn = false;
#endif
                // the parcel of lumps the sample lies in, and from its place to that in the noise (parcel.glsl). In the solution that the ray sees, as the matter, where what is here was or will be: so there is nothing to work out for a frame, and one
                // that only the other solution has comes or goes with that one's share. Of the nearest node's parcel
                // and that of one of the eight round it, by chance, the one whose middle is nearer: so two parcels meet in the plane between them. By the nearest node alone they were cut along the nodes, straight edges in a burning
                // ball; by one of the eight alone a sample near two was their mean, and lumps in wide cells lost a sixth of their contrast
                vec3 c0; {
                    vec3 u_ = CELL[br[as_ && br[h].par >= 0 ? br[h].par : h].org.w]; vec3 t_ = lc / NODES; ivec3 q_ = ivec3(floor(t_)); c0 = (fract(t_) * 2. - 1.) * u_ - nearOf(texelFetch(C0, q_, 0), u_.x); READ(4);
                    { t_ += fract(j * vec3(7.31, 13.77, 29.13) + float(i) * vec3(.7549, .5698, .4302)) - .5; ivec3 r_ = ivec3(floor(t_)); vec3 b_ = (lc / NODES - vec3(r_)) * 2. * u_ - u_ - nearOf(texelFetch(C0, r_, 0), u_.x); if (dot(b_, b_) < dot(c0, c0)) { c0 = b_; q_ = r_; } }
                    c0 += (fl.xyz - texelFetch(C2, q_, 0).xyz) * age; vec4 l_ = texelFetch(C1, q_, 0); c0.y *= 1. - l_.w; c0 += l_.xyz * (65535. / FAR_P * u_.x) - held;
                }
                vec3 x0 = EYE + d * s + c0;
#ifdef VAST
                float ripe = mix(.5, 1., smoothstep(YOUNG, GROWN, size_));     // presentation: a young cap's knobs are low, its skin still whole; by the light of grown ones it was a hide of two colours
                float vast = vast_;      // by the nodes' size: by the cell's own a level would end as a line
                vec3 to = mix(SUN * LUMPY * .18, normalize(mix(vec3(0, 1, 0), SUN, exp(-.3 * li.x))) * max(size_, 40.) * NEAR_, vast);
#else
                const float vast = 0.; vec3 to = SUN * cell * .18;
#endif
                float nz = 0., e0 = 0.; if (!drawn) { nz = billow(x0, wa, size_, foot(mid)); e0 = broken(e, fl.w, nz, got, k);
#if defined(VAST) && !defined(FRONT)
                    // presentation: thin dust on the land seen from over it is a veil: by its lumps, right for an eye in it, it was torn into rags with bare grass between
                    float even_ = VEILS * EVENLY * brown(a) * (1. - vast_); e0 = mix(e0, e, even_); nz *= 1. - even_;
#endif
                }
#ifdef VAST
                // presentation: far off a gap between the lumps of dust on a slope is never clear air, or it lay on a dark hill as rags with hard edges.
                // The lumps stay: without them hills and trees stood printed in thick dust
                // Nor by the eye, which stands in it: there the gaps were a clean floor under a ceiling of dust
                e0 = max(e0, e * brown(a) * (1. - vast_) * max(VEIL * smoothstep(300., 600., s) * (1. - smoothstep(1., 5., (end - s) / size_)), .5 - .5 * smoothstep(20., 80., s)));
#endif
#if defined(VAST) && !defined(FRONT)
                // near the eye the grains say how a throwing front's dust lies in its cell, and the pattern of the noise gives way to them
                vec2 told_ = drawn ? vec2(1, 0) : grained(EYE + d * s - fl.xyz * age, high); e0 = mix(e0, max(e * told_.x * exp(FRAY * nz) - TR * FULLY * told_.y * smoothstep(2., 14., s) * (1. - .7 * smoothstep(60., 180., s)), e * INMURK * (.4 - .4 * smoothstep(20., 80., s))) * GAIN, told_.y); nz *= 1. - told_.y;
                // where the roll begins a sample is the roll's or the cells', whole, by the chance it was asked with: mixed, the thick dust asked at the foot stood as high as the crest in the light of the open sky, a bright soft slab
                face_ = 0.; wave_ = 0.; rim_ = 0.;
#ifdef CALM
                vec3 roll_ = vec3(0);
#endif
                if (roll_.y < 0.) roll_.y *= -brown(a);
                // Or pale: an ordinary burst's cloud is half earth. The wave's dust in a town takes pale dust of walls in, so that counts only ahead of the front and high over its crest; and not in the great cloud itself
                bool other_ = a.b > (.8 + .12 * j) * a.r + SPRAY * 1e3 * a.w || a.r > (.32 + .04 * j) * a.w && a.b > .6 * a.r && vast_ < .5 && (EYE.y + d.y * s > land_ + 2. * CREST.x || distance(EYE.xz + d.xz * s, ROLL.xy) > ROLL.z);
                // another's smoke, a fire's or a trail, keeps its place in the sky and its colour: it is grey or black, the wave's dust is brown even with soot in it (blue over red .65). By the ray's own chance: a share kept costs a card a block of registers
                // but not in the last .08 s before the edge: there it is the mist of the wave's own cells, and lay before the face as a grey dotted square
                { float off_ = distance(EYE.xz + d.xz * s, ROLL.xy) - ROLL.z; if (CREST.x > 0. && off_ > 0. && off_ < .08 * ROLL.w && TROD < .5) other_ = false; }
                if (roll_.x <= 0. && other_) roll_.y = 0.;
                // and where the drawn bank has dust it is the wave's own, far up a lump and deep in a hollow too: there the cells' soot lay in it as a dark block
                if (roll_.x > 0. && roll_.y > 0. && SPRAY <= 0. && ROLL.z - distance(EYE.xz + d.xz * s, ROLL.xy) < 5. * RISES) { a = vec4(.054, .0446, .0352, .2); vast_ = 0.; other_ = false; }
                roll_.y = step(fract(j + float(i) * .32471) + 1e-4, roll_.y); e0 *= 1. - brown(a) * (1. - vast_) * smoothstep(CEILING.x, CEILING.y, EYE.y + d.y * s - land_ - ENDS_ * nz) * (1. - smoothstep(600., 900., s));
                // one edge for the whole front: near the eye the cells' dust ran out before the line on which the drawn roll begins, and the bank stood broken where the one takes over from the other
                if (CREST.x > 0.) e0 *= mix(1., smoothstep(-7., 5., ROLL.z - distance(EYE.xz + d.xz * s, ROLL.xy) - .025 * ROLL.w + 2. * nz), max(waved(a), step(distance(EYE.xz + d.xz * s, ROLL.xy), ROLL.z + .08 * ROLL.w)) * (1. - roll_.y) * (1. - TROD));
                // presentation: where the ground comes near the layer's top there is little dust over it, and it thins out: as thick up to its end it lay on a hill's side with a cut edge
                float thin_ = clamp((land_ + 1.2 * CREST.x - soil_) / (.9 * max(CREST.x, 1.)), 0., 1.);
                told_.y *= 1. - roll_.y; e0 = mix(e0, min(max(fl.w, e) * 12., THICKS) * max(roll_.x, 0.) * thin_ * thin_, roll_.y); nz *= 1. - roll_.y;
                // whose light is the bank's: the roll's, and by a chance that of the wave's own dust on it (one light, below). On the face it is read over the crest: a dense wall's own cells keep little of the sky, and it stood beside the roll as a black one
                // Behind the crest it is so only far off: round an eye that the front has passed the murk keeps its own light, or it was slate black there
                bool on_ = roll_.y > .5, top_ = on_; if (!on_ && CREST.x > 0.) { float behind_ = (ROLL.z - distance(EYE.xz + d.xz * s, ROLL.xy)) / (ROLL.w * PEAK), front_ = 1. - smoothstep(.9, 1.6, behind_), luck_ = fract(j + float(i) * .32471) / max(waved(a) * (1. - vast_) * banked(EYE.xz + d.xz * s) * smoothstep(10., 40., s), 1e-4);
                    on_ = luck_ < max(front_, smoothstep(120., 260., s + FARTHER)); top_ = on_; }
                // its light is that over its crest, less what its own lumps take: in cells as high as a third of it the light went up its face in steps, ruled from end to end
                if (top_ && e0 > 0.) { vec3 over_ = EYE + d * s; over_.y = max(over_.y, land_ + .9 * CREST.x); int b_ = finest(l, over_); READ(1); if (b_ >= 0) { lc = (nodeOf(b_, high) + cellsOf(b_, over_) * .5) * NODES; li = textureLod(LIGHT, lc, 0.); li0 = li.x; sky0 = li.y; READ(1); } else { li.xy = vec2(0, 1); li0 = 0.; sky0 = 1.; } }
                // in the clear air over the drawn dust a step is as long as the way to it, no longer: by a fixed length the ray leapt over lumps far off, and they blinked
                // in the first metres shorter still: steps of 40 cm, begun by chance, were a woven net on the dust right before the eye
                if (roll_.y > .1) { float few_ = max(max(min(.03 * s, .4), .003 * s) + .03, -GAPS * roll_.x); wide = min(wide, few_); if (st > 1.7 * few_) { TICK(backs); s -= st; st = few_; s = max(s, first - (1. - j) * st); continue; } }
                // steps by what the grains tell and not by the cells, which are ten times as wide: by those a ray passed over most lumps
                // twice as long in a gap between them and behind thick dust: a twelfth of the reads, and no pixel tells
                // no step shorter than a fifth of a depth of the cell's dust: a lump so thin is not seen, and for seconds behind the front, while the grains live, a pixel over the thin murk took 1400 reads for 400
                if (told_.y > .1) { float few_ = max(max(.25, .008 * s), .2 / (e + 1e-3)) * (e0 > 0. ? 1. : 2.) * mix(2., 1., smoothstep(.2, .7, T)); wide = min(wide, few_); if (st > 1.7 * few_) { TICK(backs); s -= st; st = few_; s = max(s, first - (1. - j) * st); continue; } }
#endif
                if (e0 * cell < 1e-5) { TICK(bare); st = min(st * 1.6, wide); continue; }
#ifdef VAST
                nz = mix(nz, knobs, vast); heat = -nz; if (FINER.y > 0. && vast > 0.) heat = FINER.x * heat - FINER.y * finer(x0);
#endif
                // a front inside the step: back, and on in short steps, so that every ray finds the same surface
                if (e0 * st > (.1 + .8 * (1. - T)) * STRIDED && st > LUMPY * SHORT) { TICK(backs); s -= st; st = max(st * .35, LUMPY * SHORT); 
                    s = max(s, first - (1. - j) * st);
                    continue; }
                // the billow's own shade: what the detail adds or takes on the way to the sun, a fold and no deeper however dense it is
                float more = 0.;
                float deep_ = cell;
#ifdef VAST
                // a fold's shade goes by how thick its lump is, not the cell: in cells of a metre by the eye the wave's dust had none, and rose as a pale smooth lump out of the rest
                deep_ = max(cell, max(size_, 1. / fl.w) * dusty(a) * (1. - vast));
#endif
#ifdef NOFOLD
                if (false)
#else
                if (!drawn && OWN && T * e0 * st > .03)
#endif
                { LIGHTS_ON float n1 = billow(x0 + to, wa, size_, foot(mid)); LIGHTS_OFF more = (broken(e, fl.w, n1, got, k) - e) * min(deep_ * 1.6, HELD / fl.w);
#ifdef VAST
                  slope = (1. - (1. - GRAIN) * max(lobed(0, EYE.y + d.y * s), lobed(1, EYE.y + d.y * s))) * SLOPE * ripe * (knobs - nz) * k * min(fl.w * cell, 1.5);
                  slope *= vast / (1. + abs(slope)); more *= 1. - vast;
#endif
                  more *= FOLD / (FOLD + abs(more)); }
                float pit = max(-nz
#ifdef VAST
                    - DEEP * vast
#endif
                    , 0.) * k * min(fl.w * deep_, 1.5);
#ifdef VAST
                pit *= mix(1., ripe, vast); pit /= 1. + 4. * pit * vast; pit *= inversesqrt(sqrt(1. + 16. * brown(a) * (1. - vast) * pit * pit * pit * pit));    // and no darker however wide the hollow: a lump of 256 m missing was a black crescent on the sunny side, one of 32 m in dust a black hole
#endif
                li.x = max(li.x + more, li.x * .25) + mix(.9, CREASE, vast) * pit; float take = 1.;
#ifdef VAST
                // what little light dark dust passes on does not fill its folds: its share of the sky's light there is less, as on the way through it (`pale`, light.csh)
                { vec3 al_ = min(a.rgb / a.w, vec3(1)); take = mix(max(dot(sqrt((1.001 - al_) * (1. - .6 * al_)), vec3(1)) / 1.26, 1.), 1., vast); }
#endif
                fold = .4 * more + mix(.6, DIM, vast) * pit; fold = exp(-(fold > 0. ? fold * take : fold)); li.y = min(li.y * fold, max(li.y, 1.)); e = e0;
#if defined(VAST) && !defined(FRONT)
                // presentation: the key goes through a front's dust by a small extinction of its own (KEY of the dust's), and what shades a lump is what stands over 1.6, 4.5 and 10 m towards it: by the whole depth face and mass were one tone. As in the accepted prototype
                // the stem and what lies beyond the bank are the wave's dust too, and take its rust
                if (roll_.y < .5 && CREST.x > 0. && !other_ && drawn_(EYE.xz + d.xz * s)) wave_ = drawnRoll(EYE.xz + d.xz * s, 0.);
                // presentation: .8, .4 and .5: as bright and as deep as with a lump asked anew at each of the four
                float laid_ = told_.y + roll_.y; vec4 shade_ = vec4(0);
#ifndef CALM
                if (roll_.y > told_.y || roll_.y > .5) {
                    vec3 to_ = HEATED.w < 1e8 ? normalize(HEATED.xyz * vec3(1, 0, 1) + vec3(0, .5, 0)) : SUN; vec2 q_ = EYE.xz + d.xz * s - ROLL.xy; vec3 wide_ = field(q_, FIELD); READ(1);
                    float r_ = length(q_), high_ = 25. + HUMPS * heaps(2.9 * wide_.x) + smoothstep(300., 1000., OFF - r_) * (SWELLS * smoothstep(75., 1000., (ROLL.z - r_) * SCALE.y) + MOUND * mound(r_ / ROLL.z));
                    float there_; // what stands on the way is told by the lumps near by, read once
                    { vec3 x_ = EYE + d * s + to_ * 4.5; float behind_ = (ROLL.z - distance(x_.xz, ROLL.xy)) * FROM_.w - .25 * CREST.x * FROM_.w, y_ = (x_.y - land_) * SCALE.y + sunk_; vec2 e_ = EYE.xz - ROLL.xy; q_ = x_.xz - ROLL.xy;
                      vec4 v_ = (textureLod(NOISE, mat3(.62, -.31, .72, .47, .88, -.03, -.63, .36, .69) * (behind_ * SHARE < .9 ? vec3(y_ * SCALE.x - GOES_ * ROLL.z, behind_ * ROLL.w, atan(e_.x * q_.y - e_.y * q_.x, dot(e_, q_)) * FROM_.z) : x_) * (GREATER_.z * (1. / 16.4)) + .71, log2(GREATER_.y)) - .64) * 4.6; READ(1);
                      there_ = .54 * roll_.z + (1. - smoothstep(150., 420., s / GREATER_.y)) * 1.6 * .183 * GREATER_.w * SCALE.y * dot(v_, vec4(1., .75, .55, .4)); }
                    for (int i = 0; i < 4; i++) shade_[i] = stands(EYE + d * s + (i < 3 ? to_ * vec3(1.6, 4.5, 10.)[i] : vec3(-d.x, 2.5, -d.z) * 1.4), wide_, i == 1 ? .8 * there_ + .4 : i == 2 ? .4 * there_ + .5 : .8 * roll_.z + .5, high_, s); }
#endif
                if (roll_.y > .5 || !other_) wave_ = max(wave_, laid_); if (laid_ > 0.) {
                    vec3 at_ = EYE + d * s - fl.xyz * age, key_ = HEATED.w < 1e8 ? normalize(HEATED.xyz * vec3(1, 0, 1) + vec3(0, .5, 0)) : SUN, near3; if (roll_.y > told_.y) near3 = shade_.xyz; else near3 = vec3(min(min(e_ / FULLY, 1.3) * shaded(at_, high), 1.)); float self_ = SELF * dot(near3, vec3(2.4, 4., 7.));
                    li.x = mix(li.x, KEY * li0 + self_, laid_); fold = mix(fold, exp(.45 * (1.4 - self_)), laid_); li.y = mix(li.y, min(sky0 * fold, 1.), laid_);
                    // where a lump is let go two ways of naming it are mixed and it is drawn out into flat scales: there its tone is faint, or a torn black thread ran along the crest
                    // the face looks at the open sky: each lump on it is lit on its back and dim under it, with a tone of its own
                }
                // one light for the whole bank, by the place on it: whoever tells its dust, the drawn roll, the grains or the cells, a place on the face is as dark and one behind the crest as lit. A sample has it whole or not at all, by a chance: a share kept costs a card registers
                if (on_) {
                    // from high over the bank it is seen as from afar, however near below the eye
                    wave_ = 1.; float off_ = s + FARTHER, back_ = crossed(EYE + d * s, roll_.z), tone_ = roll_.y > .5 ? exp(TONED * (.45 + .3 * back_) * roll_.z) * mix(1., SHUTS, shade_.w) : min(fold * 1.2, 1.1);
                    fold = mix(mix(FACED, mix(.55, .7, smoothstep(40., 120., off_)), back_), .93, clamp((fold - .42) * 1.4, 0., 1.) * min(back_ * 6., 1.)) * pow(tone_, .35); li.y = OPENS * sky0 * tone_;
                    face_ = max(1. - 5.4 * back_, 0.) * (1. - LUMPED * roll_.y * (roll_.z - .2) * inversesqrt(1.6 + roll_.z * roll_.z));
                    // the ball stands behind the crest: its light comes over the edge and through the thin top of the face, most where the eye looks towards the ball
                    { float t_ = (ROLL.z - distance(EYE.xz + d.xz * s, ROLL.xy)) / (ROLL.w * PEAK); rim_ = mix(FACES, mix(mix(-.62, MURKY, smoothstep(40., 100., off_)), mix(mix(2.3, .7, smoothstep(1., 2.6, t_)), 2.4, smoothstep(4., 12., t_)), smoothstep(120., 260., off_)), back_) + roll_.y * RIMS * smoothstep(25., 90., s) * exp(-RIMT * (li.x - KEY * li0)) * smoothstep(.3, .7, t_) * (1. - smoothstep(1., 1.3, t_)); }
                    li.x += (1. - back_) * shady((EYE + d * s).xz - ROLL.xy);
                }
#endif

#ifdef VAST
                // read anew and here, not taken from billow(): kept from there it takes 96 registers to 110
                if (s < ALONE && vast_ < 1.) {
                    vec3 x = EYE + d * s + c0; READ(2);
                    float n = dot(NEARBY * clamp(s / vec4(16, 8, 4, 2) - .6, 0., 1.), textureLod(NOISE, x * (1. / 64.) + 8.768, 0.) - .64) + dot(.312 * NEARBY * clamp(s / vec4(1, .5, .25, .125) - .6, 0., 1.), textureLod(NOISE, x * .25 + .548, 0.) - .64);
                    // the wave's dust alone, or a fire's light on smoke by the eye would go by these lumps too; and nothing is left of it where the detail ends (k), or calm dust would have an edge there
                    fold = mix(fold, exp(min(k * n + BACK * min(5. * k, 1.), BRIGHTEST)), (1. - smoothstep(1., ALONE, s)) * (1. - vast_) * brown(a));
                }
#endif
            }
#endif
#ifdef COUNT
            if (OWN) { deep[18 + bin_]++; if (LIGHTS > 0) deep[6 + bin_]++; }
#endif
            vec3 al = a.rgb / a.w, fire = vec3(0);
#if defined(VAST) && !defined(FRONT)
            float out_ = 1., cold = 1., torn = 0.; for (int b = two ? 4 : 0, n_ = b + 4; b < n_ && HOT[b].w > 0.; b++) { float r = afar(b, EYE + d * s), in_ = shines(r); out_ *= 1. - inHot(r); cold *= 1. - in_; torn = mix(torn, CORE[b].z, in_); }
#ifdef SHARES
            own_ = own_ || out_ < 1.;       // fire is each sample's own
#endif
            if (out_ < 1.) { fire = (1. - cold) * burns(HOTTEST * clamp(li.w, 0., 1.) * (1. + TORN * torn * heat)); li.w *= out_; e *= 1. + BLINDS * (1. - exp(-fire.r)); }
#endif
#if defined(VAST) && !defined(FRONT)
            for (int b = 0; b < 3 && HUE[b].w > 0.; b++) al *= mix(vec3(1), HUE[b].rgb, min(HUE[b].w, 1.) * (1. - smoothstep(1., 1.3, outOf(b, EYE + d * s, brown(a)))));
#endif
            vec3 sc = vec3(0); if (OWN) {
            float laid = 0.;
#ifdef VAST
#ifndef FRONT
            laid = (1. - vast_) * waved(a);
#else
            laid = (1. - vast_) * brown(a);
#endif
#endif
            vec3 ap = al, gl = vec3(0); float am = 1., ex_ = 1.;
            if (LIGHTS > 0) { gl = textureLod(GLOW, lc, 0.).rgb 
#ifdef VAST
                * min(max(pow(fold, 2. + 3. * dusty(a) * (1. - vast_)), laid * min(ROUNDS * fold, .55)), 1. + LIT_ * laid);       // presentation: dust by a ball that lights it brighter than the day is still seen in its billows
#else
                * min(fold * fold, 1.);                         // presentation: twice the sky's shade, the fire is behind the folds
#endif
#ifdef VAST
                gl *= mix(vec3(1), BROWNS, laid);
#endif

#ifdef VAST
                // presentation: how much of the ball's light the shade of a wave holds has an end (MOST_): under a ball that fills the sky the dark face grew as bright as its crest
                // It is an end for the face, not for each lump: by the light in a fold alone all of them came up to it, and a face the ball alone lights, the day dimmed by its flash, was one flat brown
                { float in_ = laid * (1. - min(pow(fold, 2.), 1.)), lump_ = FACED / max(fold, .06), much_ = dot(gl, vec3(.2126, .7152, .0722)) / MOST_ * mix(lump_ * lump_, 1., smoothstep(.34, .5, fold)); gl *= inversesqrt(1. + in_ * much_ * much_); }
#endif
                READ(1); }
            vec4 ph = whole(phases);
            for (int o = 0; o < 4; o++) { sc += am * ap * ph[o] * exp(-ex_ * li.x); am *= mix(.78, GRAINS, laid); ex_ *= .4; ap *= al; }
            vec3 ms = al / (1.25 - .25 * al);
            // the sky's light comes down from grain to grain, and at each the matter keeps its share of every colour: under dust little blue is left.
            // By diffusion a colour fades with sqrt((1 - a)(1 - g a)), a its albedo, g = .6; their mean fades as li.y does (light.csh)
            vec3 fade = sqrt((1.001 - al) * (1. - .6 * al)), sky = SKYC * pow(vec3(max(li.y, 1e-3)), 3. * fade / (fade.r + fade.g + fade.b));
            // a low sun leaves the half of the sky behind it bright and the other dim, and matter in the shade of its own body looks at the dim one. By an even sky it was lit from every side alike: flat, and four fifths of all its light
            sky *= 1. - (1. - AWAY) * clamp(1.2 - 2. * SUN.y, 0., 1.) * smoothstep(0., .05, SUN.y) * SUNC.g / (SUNC.g + SKYC.g + 1e-4) * (1. - exp(-li.x));
            vec3 up = vec3(.20, .19, .14), last = LAST;
#ifdef VAST
            last *= mix(1., 6. - 5. * hard(), vast_); up *= mix(1., .55, vast_);      // kilometres up less of the ground is lit and near
            // the wave's dust is known by its colour, dark and brown: smoke and the pale dust of walls keep their light
            last = mix(last, mix(1., DEEP_, smoothstep(3., 14., s)) * LUMPS * mix(min(pow(fold, 9.), 6.), .28 * min(pow(fold, 5.), 4.), smoothstep(.03, .2, li.y)), (1. - vast_) * brown(vec4(al, 1.)));
#endif
            vec3 open = 1.35 * (sky + (SUNC * max(SUN.y, 0.) / 1.6 + SKYC) * (up * li.w + last * AIRC.w)); vec3 plain = ms * mix(1., mix(UNDER, TOPS, smoothstep(.25, .8, li.y)), laid);
#ifdef NIGHT
            if (night > 0.) {     // by night light the eye sees no hue of the matter: brown dust under a blue sky was violet
                plain = mix(ms, vec3(dot(ms, vec3(.2126, .7152, .0722))), night); if (LIGHTS > 0) open = beside(open, gl, night); }
#endif
#ifdef VAST
            sc *= shut * (1. - ROUND * slope); open *= mix(1., OPEN, vast_) * (1. - TURNED * slope); open *= 1. - SHADED * hard() * min(slope, 0.) * min(li.x, 1.); gl *= mix(1., WITHIN, vast_);
#endif
            sc = sc * 1.7 * SUNC + plain * open + ms * gl;     // SUNC: the beam by 1.6
#ifdef VAST
            // presentation: the wave's dust is seen in its own rust brown whatever sky lights it: by a violet evening it was mauve. The bright of it goes to orange, the dark to umber
            // Taken by the eye-dropper from the reference: its shade is grey brown, its middle brown, its light rust. By day a white sun lights it, and the light of it is the dust's own brown
            { float seen_ = dot(sc, vec3(.2126, .7152, .0722)), day_ = smoothstep(.05, .5, SUN.y); seen_ = mix(seen_, sqrt(seen_ * seen_ + LIFTS * LIFTS * seen_ / (seen_ + .01)) * (1. - DARKS * max(face_, 0.)) * (1. + rim_) * mix(DIMS, 1., day_), min(max(laid, wave_), 1.));
              seen_ = mix(seen_ * inversesqrt(1. + seen_ * seen_ * 12.), seen_, max(day_, 1. - min(max(laid, wave_), 1.)));      // a ball in the night lights it past white, and the rust of it went cream
              float far_ = smoothstep(120., 350., s) * (1. - day_);      // far off, near the ball, all of it is rustier
              float white_ = SPRAY > 0. ? smoothstep(.3, .7, al.b) : 0.;
              // presentation: drops send on nearly all the light they get, so by day one stands in spray as in a white cloud. By the shade of the wall's inside, dust's, it was smoke
              if (white_ > 0.) { float open_ = WHITED * (.6 + .6 * smoothstep(.08, .35, seen_)) * dot(SKYC + SUNC * max(SUN.y, 0.) / 1.6, vec3(.2126, .7152, .0722)); seen_ = mix(seen_, sqrt(seen_ * seen_ + open_ * open_), white_ * (1. - smoothstep(40., 160., s))); }
              vec3 hue_ = mix(mix(mix(vec3(1.37, .945, .47), vec3(1.7, .86, .32), smoothstep(.008, .03, seen_)), vec3(1.92, .8, .26), .8 * far_), mix(mix(vec3(2.19, .73, .19), vec3(2.42, .66, .17), far_), vec3(1.5, .92, .42), day_), smoothstep(.03, .09, seen_)); hue_ = mix(hue_, mix(mix(vec3(.97, 1., 1.08), vec3(1.4, .93, .58), smoothstep(.1, .5, seen_)), vec3(.98, 1., 1.05), day_), white_); sc = mix(sc, seen_ * hue_, .97 * max(laid, smoothstep(.1, .5, wave_))); }
#endif
            float air = exp(-s * (AIR.x * along(d.y * s * AIR.w) + AIR.y + AIR.z)); vec3 veil = mix(AIRC.rgb + round_(d * s), NEARC.rgb, air * NEARS);     // by the place, not by d: what is the same along a ray is kept for all of it, and the day's march with VAST took 110 registers, not 96
            
#ifdef VAST
            // the haze before the wave far off takes its rust: with the violet of an evening's air the crest was cream and the face slate
            veil = mix(veil, dot(veil, vec3(.2126, .7152, .0722)) * mix(vec3(1.9, .82, .26), vec3(1.2, .97, .7), smoothstep(.05, .5, SUN.y)), (SPRAY > 0. ? 1. - smoothstep(.3, .7, al.b) : 1.) * (1. - .25 * smoothstep(.05, .5, SUN.y)) * min(wave_, 1.));
            // presentation: what lies before a wave a kilometre off and more hides it sooner than clean air: each row of its hills stands paler than the one before it, and its edges go into the air
            air *= exp(-min(wave_, 1.) * (1. - smoothstep(4., 6., (EYE.y + d.y * s - land_) / max(CREST.x, 1.))) * max(s - 700., 0.) / (3000. + .7 * s));
#endif
            if (FOG.y > 0.) air *= 1. - smoothstep(FOG.x, FOG.y, s * (FOG.z > .5 ? max(length(d.xz), abs(d.y)) : 1.)); sc = mix(veil, sc, air);
#if defined(VAST) && !defined(FRONT)
            // on film what is many times brighter than white is white through haze too, and the haze is not seen before it: with the haze's blue added, fire far off was pink. Nor does the thin mist round a young ball dim it
            float clears = smoothstep(8., 20., fire.r) * smoothstep(.2, .5, T) * (1. - smoothstep(.4, .8, C.r / max(1. - T, 1e-3))); T += (1. - T) * clears; C *= 1. - clears; md *= 1. - clears; fire *= air; float bright = 1. - exp(-fire.r); sc = sc * (1. - bright) + 1. - exp(-fire) + HOTTER * HOTTEST_HUE * (1. - exp(-fire.b));
#endif
#if defined(SHOWGRAINS) && defined(VAST) && !defined(FRONT)
            { vec2 g_ = grained(EYE + d * s - fl.xyz * age, high); sc = vec3(.25 * g_.x * g_.y, .25 * g_.x * g_.y, 1. - g_.y); }
#endif
#if defined(SHARES) && !defined(FRONT)
            held_ = packUnorm4x8(vec4(sqrt(sc * .25), 1)); } else sc = unpackUnorm4x8(held_).rgb; if (!own_) sc *= sc * 4.;
#else
            }
#endif
            float thick = e * st, w = T * (1. - exp(-thick)); C += w * sc; T -= w;
            md += w * s; st = min(thick < (.07 + .5 * (1. - T)) * STRIDED ? st * 1.6 : st, wide);
        }
        carry = clamp((s - te) / st, 0., 1.); fine = min(st / most, 1.); t = te + 1e-3;
    }
#ifdef FLAMES
    for (int k = 0; k < 3 && flame > 0.; k++) flame = met(d, flame, T, C);
#endif
    float mw = 1. - T; if (T < .025 * 1.4) { C /= 1. - T; T = 0.; }
#ifdef FRONT
    for (; slice < 37; slice++) imageStore(O, ivec3(q, slice), vec4(C, T));
#else
    if (any(isnan(C)) || any(isinf(C))) { C = vec3(0); T = 1.; mw = 0.; }
    // the motion is that of the gas at the mean depth: summed over the ray it kept three values through the loop
    float at = end; vec3 mv = vec3(0); if (mw > 1e-6) { at = md / mw; int b = finest(0, EYE + d * at); if (b >= 0) { mv = textureLod(FLOW, (nodeOf(b, high) + cellsOf(b, EYE + d * at) * .5) * NODES, 0.).xyz; } 
#if defined(VAST) && !defined(FRONT)
        { vec4 go_ = rolls(EYE + d * at); go_.y = min(go_.y, max(EYE.y + d.y * at - land(EYE.xz + d.xz * at) - 1.5 * at * PIX.z, 0.) / max(JIT.z, 1e-3));      // no lump of the foot was under the ground a frame ago: there the last picture had none, and land and sky shone through the foot in every other one
          mv = mix(mv, go_.xyz, go_.w * (1. - grained(EYE + d * at, high).y)); }
#endif
    }
    vec4 was = PREV * vec4(d * at - mv * JIT.z, 1.); vec2 pu = vec2(-9.); if (was.w > 0.) pu = was.xy / was.w * .5 + .5 - placeOf(pixel());
    ivec2 q = pixel(); if (max(mw, max(C.r, max(C.g, C.b))) > LEAST && (tileOf(q) & MET) == 0u) atomicOr(tile[tileAt(q)], MET); imageStore(O, q, vec4(C, T)); imageStore(OD, q, vec4(at, end, pu));
#endif
#ifdef COUNT
    deep[bin_] += reads - upto; for (int k = 0; k < 24; k++) atomicAdd(cnt[12 + k], deep[k]);
    atomicAdd(cnt[2], 1u); atomicAdd(cnt[6], uint(i)); atomicAdd(cnt[7], uint(nn)); atomicAdd(cnt[3], reads); atomicAdd(cnt[8], backs); atomicAdd(cnt[9], bare); atomicAdd(cnt[10], clear); if (mw > 0.) { atomicAdd(cnt[4], 1u); atomicAdd(cnt[5], reads); }
#endif
}
