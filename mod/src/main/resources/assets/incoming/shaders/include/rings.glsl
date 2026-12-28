// Condensation rings of a nuclear wave (client/nuclear/CondensationRings, client/fx/layer/RingPass). The table: a row a body of mist, the detonation's
// dome first, then its sheets, the farthest from the eye's height first. Texels 0 to 2 of a row are its numbers:
//   0: middle of it from the eye (the axis of a sheet, blown along by the wind); 1 a sheet, 2 a dome, 0 nothing
//   1: half-thickness of a sheet; how far it sways up and down; reach of its nodes; its detonation's column in RingBall
//   2: place in the noise; size of the noise outward, 1/block; ground from the eye
// and from RINGS_HEAD on its nodes from the axis to the reach: a sheet's extinction, 1/block, and how much of its mist has dried; a dome's depth along
// half a ray by the ray's nearest way to the middle, and where along that half the mist lies, in shares of the reach.
const int RINGS_HEAD = 3;
const int RINGS_STEPS = 6;
// a sheet is followed this many half-thicknesses up and down
const float RINGS_WIDE = 2.4;

// How much of the mist stands where the noise is n once a share of it has dried: it goes first where the air was drier, so a ring tears before it melts, whole while it is
// young: in the second half of its life
float ringTorn(float n, float dried) {
    float gone = 1.5 * dried * dried - 0.25;
    return smoothstep(gone - 0.25, gone + 0.25, n) * (0.2 + 0.4 * n + 1.2 * n * n);
}

// Place in the noise of p from the axis: once round the ring and outward, so that patches, gaps and strokes run along the ring, as the wave left them; across it they were
// rays from behind the cloud
vec2 ringNoise(vec2 p, vec4 own) {
    return vec2(atan(p.y, p.x + 1e-4) / 6.2831853 + own.x, length(p) * own.z + own.y);
}

// (est.) How much farther out by its mist a place lies than by its way from the axis, where the noise is n: never nearer, or mist would stand before the front
float ringBent(float n) {
    return 1.0 + 0.3 * n;
}

// Light l of the mist held under cap, what the ball beside it shows, by day a white wall if that is more
float ringUnder(float l, float cap) {
    return cap * (1.0 - exp(-l / max(cap, 1e-6)));
}

// presentation: mist shows no brighter than this share of the ball it stands round
const float RINGS_UNDER = 0.85;

// presentation: depth along a sheet seen edge on is no more than this: it is ragged, and through its gaps the stem behind it is seen; whole, it cut the stem in two
const float RINGS_EDGE = 1.3;
float ringAcross(float tau) {
    return RINGS_EDGE * (1.0 - exp(-tau / RINGS_EDGE));
}
