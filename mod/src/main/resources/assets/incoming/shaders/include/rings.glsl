// Condensation rings of a nuclear wave (client/nuclear/CondensationRings, client/fx/layer/RingPass). The table: row 0 holds the frame's own numbers (RINGS_…, a texel each), then a row
// a body of mist, the detonation's dome first, then its sheets, the farthest from the eye's height first; how many, the first texel says. All that changes from frame to frame is here
// and in no uniform. Texels 0 to 3 of a row of mist are its numbers:
//   0: middle of it from the eye (the axis of a sheet, blown along by the wind); 1 a sheet, 2 a dome, 0 nothing
//   1: half-thickness of a sheet; how far it sways up and down; reach of its nodes; its detonation's column in RingBall
//   2: place in the noise; size of the noise outward, 1/block; ground from the eye
//   3: how far a sheet has grown uneven round its circle, 0 to 1; how far from its middle there is mist now, and from where on, blocks; the outer rim of a sheet by the wave, blocks
// and from RINGS_HEAD on its nodes from the axis to the reach: a sheet's extinction, 1/block, and how much of its mist has dried; a dome's depth along
// half a ray by the ray's nearest way to the middle, and where along that half the mist lies, in shares of the reach.
const int RINGS_HEAD = 4;
const int RINGS_STEPS = 6;
const int RINGS_EXPOSURE = 0;
const int RINGS_AIR = 1;
const int RINGS_AIR_SKY = 2;
const int RINGS_AIR_FOG = 3;
const int RINGS_SUN = 4;
const int RINGS_SUN_LIGHT = 5;
const int RINGS_SKY_LIGHT = 6;
const int RINGS_FLASH = 7;
const int RINGS_AMBER = 8;
const int RINGS_BALL = 9;
const int RINGS_LIGHT = 13;
const int RINGS_NUKE_AT = 17;
const int RINGS_NUKE_LOOK = 21;
const int RINGS_VIEW = 25;
const int RINGS_FORWARD = 29;
const int RINGS_MATTER = 30;
// a sheet is followed this many half-thicknesses up and down
const float RINGS_WIDE = 2.4;

// Patches of a ring from two readings of the noise, 6 and 12 of the coarsest round the circle: 0 to 1. None as wide as a quarter of the circle: by two or three broad ones an older
// ring was a pair of clouds beside the cap
float ringPatch(float n, float finer) {
    return smoothstep(0.15, 0.85, 0.35 * n + 0.65 * finer);
}

// Share of the mist in a patch: a little uneven from its birth, ragged when it is old, and never gone by this alone
float ringDense(float patchy, float uneven) {
    return mix(1.0, 0.22 + 1.56 * patchy, 0.4 + 0.5 * uneven);
}

// What is left where a share of the mist has dried. It goes with the drying itself, sooner where the air was drier, so a ring melts from the middle round its whole circle and has
// no cut edge inside
float ringMelt(float patchy, float dried, float uneven) {
    return pow(clamp(1.0 - dried, 0.0, 1.0), 1.3 * (1.5 - patchy) * (0.35 + 0.65 * uneven));
}

// Place in the noise of p from the axis: once round the ring and outward, so that patches, gaps and strokes run along the ring, as the wave left them; across it they were
// rays from behind the cloud
vec2 ringNoise(vec2 p, vec4 own) {
    return vec2(atan(p.y, p.x + 1e-4) / 6.2831853 + own.x, length(p) * own.z + own.y);
}

// (est.) How much farther out by its mist a place lies than by its way from the axis, by the broad noise and the finer: never nearer, or mist would stand before the front.
// Toward the outer rim, share 1 of the wave's radius, by the mean of the noise all round: that rim the wave has drawn, a clean circle on the photograph of Dominic Yeso; the inner one is uneven
float ringBent(float broad, float finer, float share) {
    return 1.0 + mix(0.11 * broad + 0.12 * finer, 0.115, smoothstep(0.55, 0.9, share));
}

// Light l of the mist held under cap, what the picture shows of the fire beside it
float ringUnder(float l, float cap) {
    return cap * (1.0 - exp(-l / max(cap, 1e-6)));
}

// presentation: mist shows no brighter than this share of the ball it stands round
const float RINGS_UNDER = 0.85;

// Share of the light droplets of some micrometres throw almost straight on: from a body wide on the sky it is not lost, only blurred a little (est., g of Mie scattering is .85 to .9)
const float RINGS_FORWARD_SHARE = 0.9;

// How much of a glowing body mist lets through as if it were not there, by what the picture shows of its fire: all while it is white or gold, none when it is dark red and patchy
float ringGlows(float fire) {
    return smoothstep(0.32, 0.42, fire);
}

// Light added to a sky of brightness behind, both linear, a white wall at noon 1. As it is while the two are under the sky by day; over that it nears white and never comes to it:
// cut off there, sheets seen from their edge were hoops of one white
const float RINGS_KNEE = 0.62;
const float RINGS_WHITEST = 0.88;
float ringHeld(float behind, float added) {
    float room = max(RINGS_WHITEST - max(behind, RINGS_KNEE), 0.02), free = min(added, max(RINGS_KNEE - behind, 0.0));
    return free + room * (1.0 - exp((free - added) / room));
}

// presentation: depth along a sheet seen edge on is no more than this: it is ragged, and through its gaps the stem behind it is seen; whole, it cut the stem in two
const float RINGS_EDGE = 1.3;
float ringAcross(float tau) {
    return RINGS_EDGE * (1.0 - exp(-tau / RINGS_EDGE));
}

// presentation: a sheet seen from its edge shows its patches as strongly as from above: along so long a way they average out, and on the photograph of Dominic Yeso the low ring too has
// its bands and its duller places. smoothed is its depth if it were even, share what its patches leave of that
float ringBands(float smoothed, float share) {
    return share * mix(1.0, share, clamp(1.6 * smoothed / RINGS_EDGE - 0.6, 0.0, 1.0));
}
