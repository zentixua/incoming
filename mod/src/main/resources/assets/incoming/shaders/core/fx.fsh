#version 150

#moj_import <incoming:pall.glsl>
#moj_import <incoming:bloom.glsl>
#moj_import <incoming:see.glsl>
#moj_import <incoming:matter_front.glsl>
#moj_import <incoming:tube.glsl>
#moj_import <incoming:fx_balls.glsl>

// Effects layer (client/fx/layer). Blending ONE, ONE_MINUS_SRC_ALPHA: colour — light already multiplied by
// opacity, alpha — how much of what lies behind the particle is covered (sparks and halos: 0 — light adds up).
// The sheet texture is also premultiplied by alpha. Faint (alpha below 0.1) is not discarded, as in vanilla shaders:
// distant smoke and glow are exactly the faint ones.
uniform sampler2D Sampler0;
// distance to the world behind the pixel (SceneDepth)
uniform sampler2D Sampler1;
// atlas of distant models (client/render/FarModels), premultiplied by alpha, with downscaled copies
uniform sampler2D Sampler3;
// fireballs and Wilson clouds on the frame (NukePass): their light up to the world behind the pixel (rgb) and how much they pass (a)
uniform sampler2D Sampler6;
// 1: there are some
uniform float NukeOn;
// where the balls stand from the eye, and their radii
uniform mat4 NukeAt;
// place of the halo far/glow on the sheet (u0, v0, u1, v1; FxAtlas.glow)
uniform vec4 FxGlow;
// Ball: frame size (u, v), start (v), number of frames. Fire maps are mixed to alpha-over: without loss of opacity.
uniform vec4 FxFireball;
// motion vectors of the ball's frames: map size (u, v), start (v), displacement limit — share of a frame (FxAtlas.FIREBALL_FLOW / 256)
uniform vec4 FxFireFlow;
// Flame frames (fire particles, FxAtlas.flame): as FxFireball and FxFireFlow; a loop (the last frame blends into the first)
uniform vec4 FxFlame;
uniform vec4 FxFlameFlow;

uniform vec4 ColorModulator;
uniform vec2 ScreenSize;
uniform vec4 FxFogColor;
// 1 — distance to the world is present
uniform float FxScene;
// 1 — half-resolution smoke target (HalfPass): it has no hardware depth, so the world hides smoke by its distance; the
// composite adds the 8-bit noise
uniform float FxHalf;
// Split of the layer between frame and half-resolution target by tile (HalfPass): x — 0 none, 1 draw only where the quad
// lies behind (or is) its tile's last full-resolution quad, 2 only where it lies in front; z — tile side, frame pixels.
// HalfCut — per tile, sorted place of its last full-resolution quad (−1 — none), on its own texture unit (bound by the
// layer, as PallOpen: the 12 named samplers are taken)
uniform vec4 FxHalfSplit;
uniform sampler2D HalfCut;
flat in float quadPlace;
// see-through surfaces in front of the world (see.glsl): their own light and transmittance (SceneDepth.bindSee: own texture
// unit), their distance in the world distance texture (g); FxSee 1 — present this frame
uniform sampler2D FxGlass;
uniform float FxSee;
// the matter engine in front of a depth (MatterPass.bindFront: own texture unit); MatterFrontOn — how far it is shown, 0 none
uniform sampler3D MatterFront;
uniform sampler2D MatterSeen;   // the matter as the frame shows it
uniform sampler2D MatterOthers; // and its light where other clouds stand among it
uniform float MatterFrontOn;

in vec2 texCoord0;
in vec4 vertexColor;
in float viewDistance;
in float softness;
in float fog;
in float nearest;
in float opacity;
in float nukeFront;
// the square's place relative to the eye (fx.vsh: its real one)
in vec3 eyeAt;
// glow (FxBloom): how many times brighter than shown the light is; 0 — does not glow
in float emitGain;
// 1 — a spot of small glow (FxBloom.spots): halo far/glow by the formula at any size, colour — linear light
in float emitSpot;

// direction to the sun by day or the moon by night, w — share of direct light in the sky light (FxLayer.sun; the ribbon's shade)
uniform vec4 FxSun;

// Layer pass — colour; glow pass (FxBloom, FxGlowPass.x = 1) — emission that reaches the eye: rgb — linear light
// (white screen — 1) with premultiplied alpha, alpha — the same as the colour's. Blending is the same: smoke in front of fire dims the emission
// by the same share
// one array: two outputs with numbers of their own need OpenGL 3.3, the game 3.2
out vec4 fragData[2];
#define fragColor fragData[0]
// Glow pass: the share of the pixel occupied by the glowing thing itself. Fire is shown at its own exposure, and its halo,
// computed with the model's overexposure, would brighten the folds and soot on it — the halo lies around
#define fragCover fragData[1]
// x: 1 — glow pass (at the level of the FxBloom.glowLevel pyramid: emission and the glowing share, without light on smoke; what is behind
// the world — by distance to the world, it has no hardware depth); y — how many times larger the glow pass pixel is than the frame pixel
uniform vec2 FxGlowPass;

// Downscaled copies of the sheet (FxAtlas.MIPS)
const float FRAME_LEVELS = 4.0;

// Inset of the sample from the edge of the fire frames (fireFrames), in sheet texels: half a texel of the coarsest copy the sample reads (level —
// up from log2 of the sample step span, sheet texels per pixel; that is how OpenGL chooses; ceil — through floor: that is how it is computed
// and in PuffAtlasEdgeGlslTest). With an inset of half a sheet texel, the sample reaches the neighbouring frame already on the first copy, and on
// copies 3–4 its edge shows: a distant frame came out with thin lines of its neighbour across it
float frameInset(float span) {
    float level = clamp(-floor(-0.5 * log2(max(span * span, 1.0))), 0.0, FRAME_LEVELS);
    return 0.5 * pow(2.0, level);
}

// Fire frames: frame k and the next, shifted along the motion vectors of frame k by
// the mix share m (k — back by m, k + 1 — forward by 1 − m), mixed in one fragment with premultiplied alpha (mixing frames
// with motion vectors is a common flipbook technique: Unity VFX Graph, Unreal Niagara). Fire flows between frames instead of
// showing doubled; two squares with weights would give 0.75 opacity halfway instead of 1, and a pulse of brightness
// Frames from sheet (frame size u, v; start v; count) with motion vectors flowSheet (map size u, v; start v; displacement limit — share
// of a frame); loop — the last frame blends into the first (flames), otherwise it stays (the fireball's last cooling frame).
vec4 fireFrames(vec2 uv, vec2 dx, vec2 dy, float m, vec4 sheet, vec4 flowSheet, bool loop) {
    vec2 tile = sheet.xy;
    float columns = floor(1.0 / tile.x + 0.5), frames = sheet.w;
    vec2 cell = clamp(floor((uv - vec2(0.0, sheet.z)) / tile), vec2(0.0), vec2(columns - 1.0, ceil(frames / columns) - 1.0));
    float index = cell.y * columns + cell.x;
    vec2 origin = vec2(cell.x * tile.x, sheet.z + cell.y * tile.y);
    float nextIndex = loop ? mod(index + 1.0, frames) : min(index + 1.0, frames - 1.0);
    vec2 next = vec2(mod(nextIndex, columns) * tile.x, sheet.z + floor(nextIndex / columns) * tile.y);
    vec2 local = uv - origin;
    // motion vectors of frame k: its own map (flowSheet: size, start, displacement limit — share of a frame)
    float flowColumns = floor(1.0 / flowSheet.x + 0.5);
    vec2 flowAt = vec2(mod(index, flowColumns) * flowSheet.x, flowSheet.z + floor(index / flowColumns) * flowSheet.y);
    vec2 toFlow = flowSheet.xy / tile;
    vec4 v = textureGrad(Sampler0, flowAt + local * toFlow, dx * toFlow, dy * toFlow);
    vec2 flow = (v.rg / max(v.a, 1e-3) - 0.5) * 2.0 * flowSheet.w * tile;
    vec2 size = vec2(textureSize(Sampler0, 0)), gx = dx * size, gy = dy * size;
    vec2 edge = frameInset(sqrt(max(dot(gx, gx), dot(gy, gy)))) / size;
    vec2 uv0 = clamp(origin + local - flow * m, origin + edge, origin + tile - edge);
    vec2 uv1 = clamp(next + local + flow * (1.0 - m), next + edge, next + tile - edge);
    return mix(textureGrad(Sampler0, uv0, dx, dy), textureGrad(Sampler0, uv1, dx, dy), m);
}

// Light of a ball's own soot of which `share` is left as it melts into the smoke (a: the frame's cover, light: its fire): the frame's soot is black against
// its fire, but once the sky shows through, a black film on it is a blue one. It gets the light of the flames round it, as the engine's smoke
// beside it does, and goes with them: gone before them it left holes of bare sky between the flames (presentation: the amount and the hue)
const vec3 BALL_SOOT = vec3(0.54, 0.37, 0.24);
float ballSoot(float a, float light, float share) {
    return max(a - light, 0.0) * (1.0 - share);
}

// Smoke and dust particles (FxQuads.softTexels): a texel larger than a screen pixel is sampled smoothly — from one pixel
// per texel (level 0) to two (level −1). Sampled by the nearest texel, a 64-pixel billow beside the eye draws flat texel
// squares 40–60 pixels wide with staircase edges. The smooth read is clamped into the sprite's atlas cell (SOFT_CELL =
// FxAtlas.CELL), so a resource-pack sprite without a transparent border never takes a neighbour's texels
const float SOFT_CELL = 64.0;
float softTexels(float level) {
    return clamp(-level, 0.0, 1.0);
}

// A particle up close fainter than 0.1 is not drawn (vanilla particle shader). For smoothly sampled smoke the cut is a ramp
// over the same threshold: a hard cut on bilinear alpha draws a contour line across the billow
float particleCut(float a, float lod, float soft) {
    float threshold = 0.1 * clamp(2.0 - lod, 0.0, 1.0);
    if (threshold <= 0.0) return 1.0;
    if (soft > 0.5) return smoothstep(0.5 * threshold, 1.5 * threshold, a);
    if (a < threshold) return 0.0;
    return 1.0;
}

// Particle up close — as from the Minecraft atlas (NEAREST_MIPMAP_LINEAR): the nearest pixel of the picture and its copy half
// the size, mixed between them; smoothed, it would come out soapy. Copies half that size or smaller (a particle of 32 pixels and less) —
// smooth, like everything distant: the steps only shimmer there. The copy level — as in OpenGL, by derivatives.
vec4 particle(vec2 uv, vec2 dx, vec2 dy, float soft, out float lod) {
    vec2 size = vec2(textureSize(Sampler0, 0));
    vec2 px = dx * size, py = dy * size;
    float level = 0.5 * log2(max(max(dot(px, px), dot(py, py)), 1e-12));
    lod = max(level, 0.0);
    if (lod >= 1.0) return textureGrad(Sampler0, uv, dx, dy);
    float blend = softTexels(level) * soft;
    // the smooth read stays within the sprite's own atlas cell: half a texel inside its edge (smoke slots are whole cells)
    vec2 cell = floor(uv * size / SOFT_CELL) * SOFT_CELL;
    vec4 fine = blend > 0.0 ? textureLod(Sampler0, clamp(uv * size, cell + 0.5, cell + SOFT_CELL - 0.5) / size, 0.0)
            : vec4(0.0);
    if (blend >= 1.0) return fine;
    vec4 a = textureLod(Sampler0, (floor(uv * size) + 0.5) / size, 0.0);
    vec4 near = a;
    if (lod > 0.0) {
        vec2 size1 = size * 0.5;
        near = mix(a, textureLod(Sampler0, (floor(uv * size1) + 0.5) / size1, 1.0), lod);
    }
    return blend > 0.0 ? mix(near, fine, blend) : near;
}

// Halo far/glow (tools/gen_particles.py, far_glow) at distance r from the middle in fractions of the half-size: exp(−(r/0.42)²),
// at the edge — zero without a step; the picture's peak — at the four middle pixels (r = √2/63), it is 1
float glowAlpha(float r) {
    return exp(-(r / 0.42) * (r / 0.42)) * smoothstep(0.0, 0.25, 1.0 - r) / 0.997147;
}

// Smoke ribbon (FxQuads.ribbon, RibbonNoise: the same numbers, RibbonNoiseTest): u across −1…1 of the strip's half-width
// ribbonEdge σ, v along the matter, m; opacity — the coarse noise length's share; ribbonLook — break-up (of a fireball: share melted), age, s, seed;
// ribbonTau — the tube's centre optical depth across. The view ray's depth is the law's Gaussian tube times a clump factor of
// mean 1 that tears a torn trail into clumps; the opacity is 1 − e^(−depth).
in vec3 ribbonLook;
in float ribbonTau;
in float ribbonEdge;
in vec3 ribbonSunAcross;
const float RIBBON_MODE = 40.0 / 127.0;
const float RIBBON_LENGTH = 4.0, RIBBON_STEP = 4.0, RIBBON_LEVELS = 4.0, RIBBON_BOIL = 0.2, RIBBON_ACROSS = 0.4246609, RIBBON_WOBBLE = 0.4;
const float RIBBON_CONTRAST = 0.35, RIBBON_CONTRAST_AGE = 1.25, RIBBON_SHIFT = 1.0, RIBBON_LEAST = 0.25, RIBBON_LEAST_AGE = 8.0;

float ribbonHash(ivec3 p) {
    uint h = uint(p.x) * 0x8da6b343u ^ uint(p.y) * 0xd8163841u ^ uint(p.z) * 0xcb1ab31fu;
    h ^= h >> 16;
    h *= 0x7feb352du;
    h ^= h >> 15;
    h *= 0x846ca68bu;
    h ^= h >> 16;
    return float(h) / 4294967295.0;
}

float ribbonValue(vec3 p) {
    vec3 i = floor(p), f = p - i;
    f = f * f * (3.0 - 2.0 * f);
    ivec3 c = ivec3(i);
    float x00 = mix(ribbonHash(c), ribbonHash(c + ivec3(1, 0, 0)), f.x), x10 = mix(ribbonHash(c + ivec3(0, 1, 0)), ribbonHash(c + ivec3(1, 1, 0)), f.x);
    float x01 = mix(ribbonHash(c + ivec3(0, 0, 1)), ribbonHash(c + ivec3(1, 0, 1)), f.x), x11 = mix(ribbonHash(c + ivec3(0, 1, 1)), ribbonHash(c + ivec3(1, 1, 1)), f.x);
    return mix(mix(x00, x10, f.y), mix(x01, x11, f.y), f.z);
}

// variance of ribbonValue at its place (RibbonNoise.valueVariance): uniform lattice values (1/12) under the smoothstep weights
float ribbonValueVar(vec3 p) {
    vec3 f = fract(p);
    f = f * f * (3.0 - 2.0 * f);
    vec3 w = (1.0 - f) * (1.0 - f) + f * f;
    return w.x * w.y * w.z / 12.0;
}

// fourth cumulant of ribbonValue at its place (RibbonNoise.valueCumulant): uniform lattice values (−1/120), each to the fourth
// power of its smoothstep weight
float ribbonValueCum(vec3 p) {
    vec3 f = fract(p);
    f = f * f * (3.0 - 2.0 * f);
    vec3 g = 1.0 - f;
    vec3 w = g * g * g * g + f * f * f * f;
    return -w.x * w.y * w.z / 120.0;
}

// weight of a noise octave whose cells span `cells` per pixel (RibbonNoise.octave): finer than two pixels a cell shimmers as the
// noise boils, so it fades to its mean
float ribbonOctave(float cells) {
    return 1.0 - smoothstep(0.25, 0.5, cells);
}

// the noise lattice turned against the strip's axes by RibbonNoise.TURN (cos, sin): sampled along the axis, an axis-aligned
// value-noise lattice repeats once a cell (lumps strung at one period)
const vec2 RIBBON_TURN = vec2(0.87758256, 0.47942554);

vec2 ribbonTurn(vec2 p) {
    return vec2(RIBBON_TURN.x * p.x - RIBBON_TURN.y * p.y, RIBBON_TURN.y * p.x + RIBBON_TURN.x * p.y);
}

// the tube's depth a view ray crosses, σ (RibbonNoise.DEPTH)
const float RIBBON_DEPTH = 2.0;

// The share of a noise octave's clump contrast a view ray keeps through the tube (RibbonNoise.through): across cells per σ, and
// r — the strip's metres along per pixel over its metres across, 1/sine of the axis to the ray. A ray crossing the tube at that
// sine runs RIBBON_DEPTH·σ/sine through it and averages its independent cells
float ribbonThrough(float across, float r) {
    return sqrt((1.0 + RIBBON_DEPTH * across) / (1.0 + RIBBON_DEPTH * across * r));
}

// standard normal distribution function (Abramowitz–Stegun 7.1.26)
float ribbonPhi(float x) {
    float z = abs(x) * 0.70710678, t = 1.0 / (1.0 + 0.3275911 * z);
    float erf = 1.0 - (((((1.061405429 * t - 1.453152027) * t) + 1.421413741) * t - 0.284496736) * t + 0.254829592) * t * exp(-z * z);
    if (x < 0.0) erf = -erf;
    return 0.5 * (1.0 + erf);
}

// E[max(0, mu + k·z)] for a standardized noise z of excess kurtosis kurt (RibbonNoise.mean, Edgeworth): the turned lattice samples
// the noise on its lattice planes too, a few lattice values there, which clip less than a normal noise
float ribbonClumpMean(float mu, float k, float kurt) {
    float x = mu / k, phi = exp(-0.5 * x * x) * 0.39894228;
    return mu * ribbonPhi(x) + k * phi * (1.0 + kurt / 24.0 * (x * x - 1.0));
}

// px: the pixel's footprint, metres along the matter and σ across (fwidth of the strip's coordinates); look, tau, edge: the
// vertex's ribbonLook, ribbonTau, ribbonEdge (passed in: tools/ribbon_noise_gl.py runs this function as shipped)
// scale: the noise level as a share of the top one (RibbonNoise.scale: lengths ×RIBBON_STEP from RIBBON_LENGTH m by the width)
float ribbonAlpha(vec2 uv, float scale, vec3 look, float tau, float edge, vec2 px) {
    float sparse = look.x, t = look.y * RIBBON_BOIL + look.z * 7.1;
    float y = uv.x * edge, level = scale * (RIBBON_LEVELS - 1.0);
    float base = min(floor(level), RIBBON_LEVELS - 2.0), coarse = level - base;
    // two fixed noise lengths cross-faded by the trail's width: the pattern grows with the trail and never slides. A field whose
    // share is under a thousandth is not evaluated (below the 8-bit step: a thin trail is all fine, a wide one all coarse). One
    // loop body over the fields with bounds the compiler cannot fold: three inlined copies of the noise doubled the program's
    // AMD code (tools/amd_shader_check.py)
    // the strip's metres along over its metres across per pixel (σ in metres: cells per σ × a cell's length, the same at every level)
    float r = max(px.x / max(px.y * RIBBON_ACROSS * RIBBON_LENGTH * pow(RIBBON_STEP, level), 1e-6), 1.0);
    float n = 0.0;
    float w = 0.0;
    float spread = 0.0;
    float cum = 0.0;
    float detail = 0.0;
    int first = 0;
    int last = 2;
    if (coarse < 0.001) last = 1;
    if (coarse > 0.999) first = 1;
    for (int k = first; k < last; k++) {
        float share = 1.0 - coarse;
        if (k == 1) share = coarse;
        float kf = base + float(k);
        float span = RIBBON_LENGTH * pow(RIBBON_STEP, kf), a = uv.y / span;
        // across cells per σ: the trail's width over this field's length, a lump as wide as long; the axis half a cell off the lattice's origin
        float across = RIBBON_ACROSS * pow(RIBBON_STEP, level - kf);
        float cells = max(px.x / span, px.y * across);
        float fine = ribbonOctave(2.0 * cells);
        vec3 q = vec3(ribbonTurn(vec2(y * across + 0.5, a)), t + 31.0 * kf);
        vec3 q2 = 2.0 * q + 17.3;
        n += share * (0.65 * (ribbonValue(q) - 0.5) + 0.35 * fine * (ribbonValue(q2) - 0.5));
        spread += share * share * (0.4225 * ribbonValueVar(q) + 0.1225 * fine * fine * ribbonValueVar(q2));
        float s2 = share * share, f2 = fine * fine;
        cum += s2 * s2 * (0.17850625 * ribbonValueCum(q) + 0.01500625 * f2 * f2 * ribbonValueCum(q2));
        w += share * ribbonValue(vec3(a * 1.3, t, 50.0 + 31.0 * kf));
        detail += share * ribbonOctave(cells) * ribbonThrough(across, r);
    }
    // a field left out carries a share under a thousandth: the kept one stands for the whole
    float kept = 1.0;
    if (coarse < 0.001) kept = 1.0 - coarse;
    if (coarse > 0.999) kept = coarse;
    n /= kept;
    w /= kept;
    detail /= kept;
    float kurt = cum / (spread * spread);
    spread = sqrt(spread) / kept;
    float yw = y + RIBBON_WOBBLE * 2.0 * (w - 0.5);
    float e = clamp((1.0 - abs(uv.x)) / 0.25, 0.0, 1.0);
    float profile = exp(-0.5 * yw * yw) * e * e * (3.0 - 2.0 * e);
    float k = RIBBON_CONTRAST + RIBBON_CONTRAST_AGE * sparse, mu = 1.0 - RIBBON_SHIFT * sparse, least = RIBBON_LEAST * max(1.0 - RIBBON_LEAST_AGE * sparse, 0.0);
    // the clumps where the first octave resolves; their mean, 1, where it is finer than the pixel
    float clump = max(least, mu + k * n / spread) / ribbonClumpMean(mu, k, kurt);
    return 1.0 - exp(-tau * profile * mix(1.0, clump, detail));
}

// The billows on a wide trail, about −2.5…2.5 with a mean of 0, and their variance. ribbonAlpha's lumps are as wide as the trail: an ICBM's minute-old column, 80 m
// across and 200 m off, had no pattern at all, and an interceptor's, 10-15 m, none where its base is seen along itself: ribbonAlpha's clumps are averaged along the
// ray there. Lengths from 32 m halving, those as wide as the trail at most, each while it resolves; nothing on a narrow trail.
const vec2 RIBBON_WIDE = vec2(5.0, 12.0);      // m of a trail's width over which they come in
vec2 ribbonBillow(vec2 uv, float scale, vec3 look, float edge, vec2 px) {
    float width = RIBBON_LENGTH * pow(RIBBON_STEP, scale * (RIBBON_LEVELS - 1.0)), wide = smoothstep(RIBBON_WIDE.x, RIBBON_WIDE.y, width);
    if (wide <= 0.0) return vec2(0.0);
    float metres = width * RIBBON_ACROSS, foot = max(px.x, px.y * metres), n = 0.0, spread = 0.0, weight = 1.0, span = 32.0, t = look.y * RIBBON_BOIL * 0.5 + look.z * 7.1;
    vec2 at = vec2(uv.x * edge * metres, uv.y);
    for (int i = 0; i < 6; i++) {
        // a billow wider than the trail is none; the widest that fits has the whole weight
        float seen = ribbonOctave(foot / span), fits = 1.0 - smoothstep(0.7 * width, 1.6 * width, span);
        if (seen <= 0.0) break;
        seen *= fits;
        at = ribbonTurn(at);
        n += weight * seen * (4.0 * ribbonValue(vec3(at / span + 7.7 * float(i), t + 13.0 * float(i))) - 2.0);
        spread += 0.5 * weight * weight * seen * seen;
        weight *= mix(1.0, 0.62, fits);
        span *= 0.5;
        t *= 1.6;
    }
    return vec2(n * wide, spread * wide * wide);
}

// The clump factor half a noise cell toward the direct light (RibbonNoise.sunLump, the same numbers): sun — the light's direction in
// the strip's plane, along its across vector and along the trail; the first octave only, fading as ribbonAlpha's clumps do. Its
// share of the depth the light crosses (ribbonSun's lump) lights a lump's sunward flank and shades its far side.
vec2 ribbonSunLump(vec2 uv, float scale, vec3 look, float edge, vec2 sun, vec2 px) {
    float sparse = look.x, t = look.y * RIBBON_BOIL + look.z * 7.1;
    float y = uv.x * edge, level = scale * (RIBBON_LEVELS - 1.0);
    float base = min(floor(level), RIBBON_LEVELS - 2.0), coarse = level - base;
    float r = max(px.x / max(px.y * RIBBON_ACROSS * RIBBON_LENGTH * pow(RIBBON_STEP, level), 1e-6), 1.0);
    float n = 0.0;
    float spread = 0.0;
    float here = 0.0;
    float spreadHere = 0.0;
    float cum = 0.0;
    float cumHere = 0.0;
    float detail = 0.0;
    int first = 0;
    int last = 2;
    if (coarse < 0.001) last = 1;
    if (coarse > 0.999) first = 1;
    for (int k = first; k < last; k++) {
        float share = 1.0 - coarse;
        if (k == 1) share = coarse;
        float kf = base + float(k);
        float span = RIBBON_LENGTH * pow(RIBBON_STEP, kf);
        float across = RIBBON_ACROSS * pow(RIBBON_STEP, level - kf);
        float cells = max(px.x / span, px.y * across);
        vec3 q0 = vec3(ribbonTurn(vec2(y * across + 0.5, uv.y / span)), t + 31.0 * kf);
        vec3 q = q0 + vec3(ribbonTurn(0.5 * sun), 0.0);
        n += share * 0.65 * (ribbonValue(q) - 0.5);
        spread += share * share * 0.4225 * ribbonValueVar(q);
        float s4 = share * share * share * share * 0.17850625;
        cum += s4 * ribbonValueCum(q);
        here += share * 0.65 * (ribbonValue(q0) - 0.5);
        spreadHere += share * share * 0.4225 * ribbonValueVar(q0);
        cumHere += s4 * ribbonValueCum(q0);
        detail += share * ribbonOctave(cells) * ribbonThrough(across, r);
    }
    float kept = 1.0;
    if (coarse < 0.001) kept = 1.0 - coarse;
    if (coarse > 0.999) kept = coarse;
    n /= kept;
    here /= kept;
    detail /= kept;
    float kurt = cum / (spread * spread), kurtHere = cumHere / (spreadHere * spreadHere);
    spread = sqrt(spread) / kept;
    spreadHere = sqrt(spreadHere) / kept;
    float k = RIBBON_CONTRAST + RIBBON_CONTRAST_AGE * sparse, mu = 1.0 - RIBBON_SHIFT * sparse, least = RIBBON_LEAST * max(1.0 - RIBBON_LEAST_AGE * sparse, 0.0);
    float toward = mix(1.0, max(least, mu + k * n / spread) / ribbonClumpMean(mu, k, kurt), detail);
    float at = mix(1.0, max(least, mu + k * here / spreadHere) / ribbonClumpMean(mu, k, kurtHere), detail);
    return vec2(toward, toward - at);
}

// The share of the direct light (sun or moon) that reaches the matter a ribbon fragment shows (RibbonNoise.sunShare, the same
// numbers): y — the place across in σ; tau — the tube's centre depth across; sp, sv — the sun's direction across the tube's axis,
// unit, along the strip's across vector and along the view ray (away from the eye); f — the length of that part of the sun's
// direction. The matter shown is the view ray's half-opacity depth z (σ, toward the eye in a thick tube), and the light reaches
// it through the Gaussian tube's depth toward the sun over RIBBON_SUN_PATH, τ₀·e^(−b²/2)·(Φ(−q) − Φ(−q − f·L))/f (q along the
// sun's direction, b across it; Φ as the logistic 1/(1 + e^(1.702 q))), in delta-Eddington depth (RIBBON_SUN_DEPTH): a thick
// trail's sunlit side bright, its far side and core in its own shade; a thin one lit through.
// s — the smoke's two-stream parameter √((1 − ω')/(1 − ω'g')) (the vertex's fog byte, FarSprites.shadeCode): the light passing that
// depth is the slab's two-stream transmission, so white smoke's far side is grey, soot's dark
const float RIBBON_SUN_DEPTH = 0.5;
const float RIBBON_SUN_G = 0.4117647;
// the tube's matter over half a clump cell per its centre depth and density e^(−z²/2), √(ln 2/π) (RibbonNoise.RELIEF): a lump's
// relief is about one optical depth at any thickness
const float RIBBON_RELIEF = 0.4697186;
// the beam's path along the tube toward the sun, σ (RibbonNoise.SUN_PATH; not physical)
const float RIBBON_SUN_PATH = 7.0;
// the sun's sine to the axis below which the beam along the trail averages its clumps, 1/(RIBBON_ACROSS·RIBBON_SUN_PATH)
// (RibbonNoise.SUN_ALONG)
const float RIBBON_SUN_ALONG = 0.3364029;

float ribbonSun(float y, float tau, float sp, float sv, float f, float s, float lump, float rise) {
    float ty = max(tau * exp(-0.5 * y * y), 0.001);
    float x = log2(2.0 / (1.0 + exp(-ty))) * 0.6931472 / ty;
    float z = log2(x / (1.0 - x)) * 0.6931472 / 1.702;
    float q = y * sp + z * sv;
    float b2 = max(y * y + z * z - q * q, 0.0);
    // presentation: the lump toward the light holds more or less than the matter shown (rise) times the tube's matter over half a
    // cell there (RIBBON_RELIEF): a lump's far flank in its shade, its sunward flank lit
    // the share of the tube's depth between the matter shown and f·L toward the sun, over f (RibbonNoise.sunShare)
    float crossed = 1.0 / (1.0 + exp(1.702 * q)), fl = max(f, 1e-4);
    float path = crossed - 1.0 / (1.0 + exp(1.702 * (q + fl * RIBBON_SUN_PATH)));
    // nearer the axis than RIBBON_SUN_ALONG the beam along the trail averages its clumps, spread √(f/RIBBON_SUN_ALONG), and the
    // relief fades to the share of the tube the beam crosses (RibbonNoise.sunShare)
    float along = min(fl / RIBBON_SUN_ALONG, 1.0), spread = sqrt(along);
    float relief = RIBBON_RELIEF * ty * exp(-0.5 * z * z) * rise * spread * (crossed + (1.0 - crossed) * along);
    // one thin lump sunward takes off at most its own share of the beam's depth: 1 across the tube, RIBBON_SUN_ALONG of the path
    // along the trail (RibbonNoise.sunShare)
    float column = tau * exp(-0.5 * b2) * path / fl * (1.0 + (lump - 1.0) * spread), share = along * (RIBBON_SUN_ALONG + (1.0 - RIBBON_SUN_ALONG) * along);
    float depth = RIBBON_SUN_DEPTH * max(column * (1.0 - share), column + relief);
    float r = (1.0 - s) / (1.0 + s), k = 2.0 * s * (1.0 - RIBBON_SUN_G) / (1.0 - s * s * RIBBON_SUN_G), e = exp(-k * depth);
    if (s < 0.001) return 1.0 / (1.0 + (1.0 - RIBBON_SUN_G) * depth);
    return (1.0 - r * r) * e / (1.0 - r * r * e * e);
}

// Smoke tube (FxQuads.tube, tube.glsl): its line from the eye with sigma at each end; the place in the noise at a, m, with the extinction per metre there; the
// way to the place at b, with b's; torn at a and b, age, s, and how far it has clumps of its own; what its smoke gives back; light of lamps and burning cities on it; light of the air before
// it, and how much of the tube's own that air leaves; the share of the open sky's light that reaches the place
flat in vec4 tubeA;
flat in vec4 tubeB;
flat in vec4 tubeAt;
flat in vec4 tubeOn;
flat in vec4 tubeLook;
flat in vec3 tubeAlbedo;
flat in vec3 tubeGlow;
flat in vec4 tubeVeil;
flat in float tubeSky;
uniform sampler3D TubeNoise;
// toward the sun; its beam and the light of the sky, linear, as the matter engine has them (TubePass.light); FxPixel: angle of a frame pixel
uniform vec3 TubeSun;
uniform vec3 TubeSunC;
uniform vec3 TubeSkyC;
// the light map under the open sky, linear
uniform vec3 TubeOpen;
uniform float FxPixel;
const float TUBE_MODE = 52.0 / 127.0;
const int TUBE_NODES = 4;

// The tube's smoke along the ray `way` (unit) up to `world` along it: light in display values, cover; at: how far along the ray it is seen. Its
// smoke is taken at a few places that stand for an equal share of what is seen each, near to far, each with its own clump, shade and light: the law of the
// matter engine's picture (matter/march.csh), with what the engine reads from its cells worked out from the line
vec4 tubeSmoke(vec3 way, float world, float pixel, out float at) {
    vec4 ray = tubeRay(tubeA, tubeB, way, world);
    at = ray.z;
    float from = tubeStep(-ray.z / ray.w), to = tubeStep((world - ray.z) / ray.w), ext = mix(tubeAt.w, tubeOn.w, ray.y);
    float depth = ray.x * ext;
    if (depth < 0.0012) return vec4(0.0);
    vec3 line = tubeB.xyz - tubeA.xyz;
    float len = max(length(line), 1e-4);
    vec3 axis = line / len, sunSide = TubeSun - axis * dot(TubeSun, axis), upSide = vec3(0.0, 1.0, 0.0) - axis * axis.y;
    float sunF = length(sunSide), upF = length(upSide);
    sunSide /= max(sunF, 1e-4);
    upSide /= max(upF, 1e-4);
    float torn = mix(tubeLook.x, tubeLook.y, ray.y);
    // presentation: smoke comes out of the flame smooth, its lumps grow with it; a trail one sees through has fewer and softer ones than a dense one
    float wide = mix(tubeA.w, tubeB.w, ray.y), thick = 0.39894228 * ext / max(wide, 1e-4), body = smoothstep(0.2, 1.6, thick);
    float lumps = smoothstep(0.0, 1.0, tubeLook.z) * mix(0.45, 1.0, body);
    // a column of great depth is one lit body, with its lumps as a soft relief upon it: at full strength they lay on it as pebbles
    float calm = 1.0 - 0.55 * smoothstep(3.0, 9.0, thick);
    // presentation: a column with the sun straight along it leans out of its own shade sooner than a straight line would
    float beam = 1.0 - 0.7 * smoothstep(3.0, 9.0, thick) * (1.0 - smoothstep(0.1, 0.7, sunF));
    // a ray aslant goes by several lumps on its way across, and evens out what is shorter: else they show pressed together along the trail, as teeth
    float across = max(length(cross(way, axis)), 0.12), slant = sqrt(1.0 - min(across * across, 1.0)) / across, blur = pixel / across, lean = min(slant, 3.0);
    int nodes = TUBE_NODES;
    if (tubeLook.w <= 0.0 || mix(tubeA.w, tubeB.w, ray.y) < 0.6 * pixel * ray.z) nodes = 1;
    // how the smoke throws the sun's light on: forward and a little back, wider with each bounce
    float ct = dot(way, TubeSun), g = 0.62;
    vec4 phase = vec4(0.0);
    for (int o = 0; o < 4; o++) {
        phase[o] = mix((1.0 - g * g) / pow(1.0 + g * g - 2.0 * g * ct, 1.5), 0.91 / pow(1.09 + 0.6 * ct, 1.5), 0.4) * 0.25;
        g *= 0.5;
    }
    // what of each light the matter seen has, summed up over its places: the sun's beam, the open sky's, the sunlit ground's, all of it
    float gives = dot(tubeAlbedo, vec3(0.3333333)), kept = gives;
    for (int o = 0; o < 4; o++) {
        phase[o] *= kept;
        kept *= 0.78 * gives;
    }
    // a low sun leaves the half of the sky behind it bright and the other dim, and smoke in its own shade looks at the dim one
    float dim = 0.6 * clamp(1.2 - 2.0 * TubeSun.y, 0.0, 1.0) * smoothstep(0.0, 0.05, TubeSun.y) * TubeSunC.g / (TubeSunC.g + TubeSkyC.g + 1e-4);
    vec4 sum = vec4(0.0);
    // each place stands for an equal share of what is seen, not of the smoke: by shares of the smoke the first one lay deep in a dense column, in its own shade
    float through = 1.0, full = 1.0 - exp(-depth), begin = 0.0;
    for (int i = 0; i < TUBE_NODES; i++) {
        if (i >= nodes) break;
        float reached = -log(1.0 - full * (float(i) + 0.5) / float(nodes)), end = depth;
        if (i < nodes - 1) end = -log(1.0 - full * (float(i) + 1.0) / float(nodes));
        float layer = max(end - begin, 0.0);
        begin = end;
        float s = ray.z + ray.w * tubeBack(clamp(from + (to - from) * min(reached / depth, 1.0), 1e-4, 0.9999));
        vec3 x = way * s - tubeA.xyz;
        float run = dot(x, axis), q = clamp(run / len, 0.0, 1.0), sigma = mix(tubeA.w, tubeB.w, q);
        vec3 c = (x - axis * run) / sigma;
        float out2 = dot(c, c), beyond = (run - len * q) / sigma, centre = mix(tubeAt.w, tubeOn.w, q) * 0.39894228 / sigma, width = 2.355 * sigma;
        vec3 noise = vec3(0.0);
        if (nodes > 1) noise = tubeNoise(TubeNoise, tubeAt.xyz + tubeOn.xyz * q + x - axis * (len * q), width, blur * s + 0.09 * slant * width * (1.0 - 0.8 * torn * (1.0 - smoothstep(1.5, 4.0, slant))) + 0.15 * (1.0 - body) * (1.0 - torn) * width, tubeLook.z, TubeSun);
        float detail = pow(max(noise.z, 1e-4), 1.0 / (1.0 + lean)) * tubeLook.w, rough = tubeRough(out2 + beyond * beyond) * (1.0 + 0.25 * lean) * lumps * detail;
        float part = tubeEvened(layer, tubeUneven(torn, rough, detail)) * tubeClump(torn, rough, noise.x, detail), cover = through * (1.0 - exp(-part));
        // the lump's own shade: more or less matter on the way to the sun, over a fifth of the trail's width; a hollow lies in its lumps' shade
        float held = min(centre * 0.0798 / sigma * width * exp(-0.5 * out2), 1.5), more = 1.3 * rough * noise.y * 0.25 * width * held, pit = 0.8 * max(-noise.x, 0.0) * detail * held;
        more *= 1.2 / (1.2 + abs(more));
        more *= calm;
        pit *= calm;
        float sun = tubeOut(c, centre, sunSide, sunF) * beam;
        sun = max(sun + more, 0.25 * sun) + 0.9 * pit;
        float open = (0.28 * exp(-0.42 * tubeOut(c, centre, upSide, upF)) + 0.72 * exp(-0.3 * centre * exp(-0.5 * out2))) * min(exp(-0.4 * more - 0.6 * pit), 1.2);
        sum += cover * vec4(dot(phase, exp(-sun * vec4(1.0, 0.4, 0.16, 0.064))), open * (1.0 - dim * (1.0 - exp(-sun))),
                exp(-0.42 * tubeOut(c, centre, -upSide, upF)), s);
        through -= cover;
    }
    float cover = 1.0 - through;
    at = sum.w / max(cover, 1e-5);
    // the light of flames and fireballs, at the place the smoke is seen: one for a whole piece lit pieces by the flame alone, as clots
    vec3 lamps = tubeGlow + tubeSky * TubeOpen, fire = balls(way * at, thick * smoothstep(16.0, 48.0, 2.355 * wide));
    vec3 glow = tubeGlow + max(pow(pow(lamps, vec3(0.4545455)) + fire / max(1.0, dot(fire, LUMA)), vec3(2.2)) - lamps, vec3(0.0));
    vec3 soft = tubeAlbedo / (1.25 - 0.25 * tubeAlbedo), below = TubeSunC * max(TubeSun.y, 0.0) / 1.6 + TubeSkyC;
    vec3 light = tubeSky * (tubeAlbedo / max(gives, 1e-3) * 1.7 * TubeSunC * sum.x + soft * 1.35 * (TubeSkyC * sum.y + below * (vec3(0.20, 0.19, 0.14) * sum.z
            + vec3(0.030, 0.024, 0.017) * cover))) + soft * glow * cover;
    return vec4(tubeShown(light * tubeVeil.a + tubeVeil.rgb * cover, cover), cover);
}

// Emission of fragment c (screen values) in linear light × the overexposure gain the screen clipped, no brighter than the white point
// (BLOOM_WHITE): for particles and fire frames (cover) the colour is multiplied by opacity — the light of the colour by the same share; for cores and
// torches the colour is the light itself on top
vec3 bloomLight(vec4 c, float cover, float gain) {
    vec3 shown = c.rgb;
    float a = 1.0;
    if (cover > 0.5 && c.a > 0.004) {
        a = c.a;
        shown = c.rgb / a;
    }
    vec3 light = pow(clamp(shown, 0.0, 1.0), vec3(2.2)) * gain;
    return light * min(1.0, BLOOM_WHITE / max(max(light.r, max(light.g, light.b)), 1e-6)) * a;
}

// The veil of matter at the eye (SmokeRibbons.Veil, FxQuads.VEIL in Normal.y): the share of the vertex's opacity a that lies in
// front of the world at view-axis distance scene. Its ray's matter in two parts (fx.vsh: depths, each part's numbers × its
// depth), each even: around the eye over 0…w0 (density: the extinction at the eye), ahead over m ± √3 w cut at the eye.
// Optical depth to the world: near·clamp(scene/w0) + ahead·clamp((scene − from)/(to − from)). Beer–Lambert: a near block keeps e^(−σd) of its contrast, the sky takes the whole veil.
// Nearer than the mesh (SmokeRibbons.MESH_AT, 0.1 m) or the hand (PALL_HAND) nothing.
in float veilNearDepth;
in float veilAheadDepth;
in float veilNearWidth;
in float veilMiddle;
in float veilWidth;
const float VEIL_MODE = 25.0 / 127.0;

float veilBefore(float scene, float a) {
    if (!(a > 0.0) || !(scene >= viewDistance) || pallHand(scene)) return 0.0;
    float nearDepth = max(veilNearDepth, 1e-6), aheadDepth = max(veilAheadDepth, 1e-6);
    float w0 = max(veilNearWidth / nearDepth, 1.0 / 16.0);
    float m = max(veilMiddle / aheadDepth, 0.0), w = max(veilWidth / aheadDepth, 0.25);
    float from = max(m - 1.7320508 * w, 0.0), to = m + 1.7320508 * w;
    float beyond = clamp((scene - from) / max(to - from, 0.25), 0.0, 1.0);
    float depth = veilNearDepth * clamp(scene / w0, 0.0, 1.0) + veilAheadDepth * beyond;
    return min((1.0 - exp(-depth)) / a, 1.0);
}

void main() {
    // derivatives — before the branch (outside it they are defined for all pixels)
    vec2 dx = dFdx(texCoord0), dy = dFdy(texCoord0);
    if (FxHalfSplit.x > 0.5) {
        bool behind = quadPlace <= texelFetch(HalfCut, ivec2(gl_FragCoord.xy * FxGlowPass.y / FxHalfSplit.z), 0).r;
        if (behind != (FxHalfSplit.x < 1.5)) discard;
    }
    float lod = 0.0, soft = 0.0;
    vec4 tex;
    // where the fragment's matter lies from the eye, and that along the view axis: the square's, but a tube's own
    vec3 placeAt = eyeAt;
    float viewAt = viewDistance;
    bool isTube = abs(nearest - TUBE_MODE) < 0.004;
    vec3 lit = vec3(0.0);    // light on the fireball frame's own soot: no light of its own
    if (isTube) {
        float ahead = length(eyeAt), slant = ahead / max(viewDistance, 1e-4), world = 1e7, at = 0.0;
        vec3 way = eyeAt / ahead;
        if (FxScene > 0.5) {
            world = pallScene(texture(Sampler1, gl_FragCoord.xy * FxGlowPass.y / ScreenSize).r);
            if (pallHand(world)) discard;
            world *= slant;
        }
        tex = tubeSmoke(way, world, FxPixel * FxGlowPass.y, at);
        if (tex.a < 0.001) discard;
        placeAt = way * at;
        viewAt = at / slant;
    } else if (emitSpot > 0.5) {
        // the spot — always by formula: sampling at pixel middles carries the same energy at any shift (FxBloomTest)
        vec2 local = ((texCoord0 - FxGlow.xy) / (FxGlow.zw - FxGlow.xy) * 2.0 - 1.0) * (64.0 / 63.0);
        tex = vec4(glowAlpha(length(local)));
    } else if (nearest > 0.75) {
        soft = nearest < 0.95 ? 1.0 : 0.0;
        tex = particle(texCoord0, dx, dy, soft, lod);
    } else if (abs(nearest - RIBBON_MODE) < 0.004) {
        float sunW = FxSun.w;
        float alpha = ribbonAlpha(texCoord0, opacity, ribbonLook, ribbonTau, ribbonEdge, vec2(fwidth(texCoord0.y), fwidth(texCoord0.x) * ribbonEdge));
        // the direct light's part across the tube in the strip's axes, interpolated from its vertices (FarSprites.sunWord)
        // (the sun along the tube, f → 0: its side across is no longer defined and ribbonSun needs none)
        float f = length(ribbonSunAcross.xy), lit = 1.0;
        if (sunW > 0.0 && ribbonSunAcross.z < -1.004) {
            // an end-on capsule (FarSprites.meanWord: −128 along the trail): its matter's mean share of the light around its axis
            lit = 1.0 - sunW + sunW * clamp(ribbonSunAcross.y, 0.0, 1.0);
        } else if (sunW > 0.0) {
            vec2 px = vec2(fwidth(texCoord0.y), fwidth(texCoord0.x) * ribbonEdge);
            vec2 lump = ribbonSunLump(texCoord0, opacity, ribbonLook, ribbonEdge, vec2(ribbonSunAcross.x, ribbonSunAcross.z), px);
            vec2 side = f > 1e-4 ? ribbonSunAcross.xy / f : vec2(1.0, 0.0);
            lit = 1.0 - sunW + sunW * ribbonSun(texCoord0.x * ribbonEdge, ribbonTau, side.x, side.y, min(f, 1.0), fog, lump.x, lump.y);
        }
        // presentation: a hollow holds less matter and lies in its billows' shade, whatever lights them; the matter is the same in the mean
        vec2 billow = ribbonBillow(texCoord0, opacity, ribbonLook, ribbonEdge, vec2(fwidth(texCoord0.y), fwidth(texCoord0.x) * ribbonEdge));
        if (billow.y > 0.0) {
            alpha = 1.0 - pow(max(1.0 - alpha, 1e-6), exp(0.45 * billow.x - 0.10125 * billow.y));
            lit *= clamp(1.0 + 0.17 * billow.x, 0.45, 1.5);
        }
        tex = vec4(vec3(alpha * lit), alpha);
    } else if (nearest > 0.68) {
        // flame frames (FxQuads.flameMix)
        tex = fireFrames(texCoord0, dx, dy, opacity, FxFlame, FxFlameFlow, true);
    } else if (nearest > 0.55) {
        tex = fireFrames(texCoord0, dx, dy, opacity, FxFireball, FxFireFlow, false);
        lit = BALL_SOOT * ballSoot(tex.a, max(tex.r, max(tex.g, tex.b)), 1.0 - ribbonLook.x);
        tex.rgb += lit;
    } else if (nearest < -0.5) {
        tex = textureGrad(Sampler3, texCoord0, dx, dy);
    } else {
        tex = textureGrad(Sampler0, texCoord0, dx, dy);
        if (nearest > 0.25) {
            // a halo (FxQuads.glowShape) larger than a quarter of the picture on screen — by formula: from a 64×64 picture it would come out
            // as steps of squares by its pixel. The middles of the picture's edge pixels — r = 1 (63 steps across 64 pixels)
            vec2 size = vec2(textureSize(Sampler0, 0)), px = dx * size, py = dy * size;
            if (max(dot(px, px), dot(py, py)) < 16.0) {
                vec2 local = ((texCoord0 - FxGlow.xy) / (FxGlow.zw - FxGlow.xy) * 2.0 - 1.0) * (64.0 / 63.0);
                tex = vec4(glowAlpha(length(local)));
            }
        }
    }
    // a particle up close fainter than 0.1 is not drawn, as in the vanilla particle shader: otherwise the faint halos of particles
    // add up into a murky haze. Far away (smaller than 16 pixels) — without the cut: distant ones are faint anyway
    float cut = nearest > 0.75 ? particleCut(tex.a * opacity, lod, soft) : 1.0;
    if (cut <= 0.0) discard;
    vec4 color = vec4(vertexColor.rgb * tex.rgb, vertexColor.a * tex.a) * cut;
    // frame pixel (for the glow pass — larger)
    vec2 frag = gl_FragCoord.xy * FxGlowPass.y;
    vec3 glow = vec3(0.0);
    // particles and fire frames — with premultiplied alpha
    float cover = 0.0;
    if (nearest > 0.55) cover = 1.0;
    if (FxGlowPass.x > 0.5 && emitSpot > 0.5) {
        glow = color.rgb * emitGain;
    } else if (FxGlowPass.x > 0.5 && emitGain > 0.0) {
        glow = bloomLight(vec4(color.rgb - vertexColor.rgb * lit * cut, color.a), cover, emitGain);
    }
    vec4 clouds = vec4(0.0);      // their light, and how much of them stands before the square
    vec3 own = color.rgb;
    float closed = 0.0;           // a ball hides all behind it
    if (NukeOn > 0.5) {
        // a ball or a shell in front of the square dims it, and what the square covers is already their light: by the square's share of all they cover on the
        // frame, which reaches up to the world
        vec4 frame = texture(Sampler6, frag / ScreenSize);
        if (!pallValid(frame)) frame = vec4(0.0, 0.0, 0.0, 1.0);
        float front = max(nukeFront, frame.a);
        clouds = vec4(frame.rgb, (1.0 - front) / max(1.0 - frame.a, 1e-3));
        own *= front;
        color.rgb = color.a * clouds.rgb * clouds.a;
        glow *= front;
        closed = 1.0 - smoothstep(0.0, 0.15, frame.a);
    } else {
        color.rgb = vec3(0.0);
    }
    if (MatterFrontOn > 0.0) {
        float eyeWay = length(placeAt);
        vec4 matter = vec4(0.0);
        if (FxScene > 0.5) {
            float world = pallScene(texture(Sampler1, frag / ScreenSize).r) * eyeWay / max(viewAt, 1e-3);
            matter = matterFrontSeen(MatterFront, MatterSeen, MatterOthers, clouds, frag / ScreenSize, eyeWay, min(world, 15600.0));
        } else {
            matter = matterFront(MatterFront, frag / ScreenSize, eyeWay);
        }
        float left = mix(1.0, matter.a, MatterFrontOn);
        color.rgb = color.rgb * left + color.a * matter.rgb * MatterFrontOn;
        // A flare in the eye shines before such a ball, and only the matter before the ball dims it: the ball's own fire is the engine's too, and dimmed by that the flare lay
        // only in the ring round the fire, a disc within a disc. Short of the face by the front volume's slice, which holds that fire
        if (closed > 0.0 && FxScene > 0.5) {
            vec3 way = placeAt / max(eyeWay, 1e-3);
            float face = eyeWay;
            for (int k = 0; k < 4; k++) {
                vec3 c = cross(NukeAt[k].xyz, way);
                float r2 = NukeAt[k].w * NukeAt[k].w, at = dot(NukeAt[k].xyz, way) - sqrt(max(r2 - dot(c, c), 0.0));
                if (dot(c, c) < r2 && at > 0.0) face = min(face, 0.8 * at);
            }
            if (face < eyeWay) left = mix(left, mix(1.0, matterFront(MatterFront, frag / ScreenSize, face).a, MatterFrontOn), closed);
        }
        own *= left;
        glow *= left;
    }
    color.rgb += own;
    // visible share of the square — colour and emission have the same one
    float seen = 1.0;
    bool veil = abs(nearest - VEIL_MODE) < 0.004;
    if (FxScene > 0.5 && (softness > 0.0 || veil || FxGlowPass.x > 0.5 || FxHalf > 0.5)) {
        // the square melts as it enters the ground and walls, and vanishes behind terrain (and behind Distant Horizons LOD)
        // invalid distance (NaN, behind the eye) — there is no world behind the pixel, as for the sky
        float scene = pallScene(texture(Sampler1, frag / ScreenSize).r);
        if (veil) seen *= veilBefore(scene, vertexColor.a);
        else if (softness > 0.0) seen *= clamp((scene - viewDistance) / softness, 0.0, 1.0);
        // half-resolution target: without hardware depth, what lies behind the world is hidden by its distance (glare
        // in the eye has its probe instead, softness below zero, and is never cut by depth)
        else if (FxHalf > 0.5 && softness == 0.0 && nearest < 0.25 && scene < viewDistance) discard;
        // glow pass without hardware depth: what lies behind the world neither glows nor dims (for the layer, the frame's depth cuts it)
        if (FxGlowPass.x > 0.5 && scene < viewDistance * 0.999 - 0.05) discard;
    }
    // right at the camera the square does not cut the screen with the near-plane edge: it melts from 0.3 m over 1.2 m (the veil's
    // own mesh lies at the eye on purpose: its matter starts there)
    if (!veil && !isTube) seen *= clamp((viewDistance - 0.3) / 1.2, 0.0, 1.0);
    // Minecraft fog dims a particle rather than painting it its own colour: the world behind it is in fog anyway, and an opaque spot of the fog's
    // colour at the draw edge would cover the bands of plume trails and the distant picture of explosions, which particles replace there
    // a ribbon's fog byte is its smoke's two-stream parameter (ribbonSun): ribbons take no Minecraft fog
    if (!veil && !isTube && abs(nearest - RIBBON_MODE) >= 0.004) seen *= 1.0 - fog * FxFogColor.a;
    fragColor = color * seen * ColorModulator;
    // a see-through surface between the eye and this fragment (glass, ice, a portal, water seen from below): the fragment
    // reaches the eye as the world behind the surface does, under the surface's own light (see.glsl); a halo behind it
    // glows by the share it lets through
    float through = 1.0;
    if (FxSee > 0.5) {
        vec2 at = frag / ScreenSize;
        if (seeBehind(viewAt, texture(Sampler1, at).g)) {
            vec4 g = texture(FxGlass, at);
            through = g.a;
            if (FxGlowPass.x < 0.5) fragColor.rgb = seeThrough(fragColor.rgb, fragColor.a, g);
        }
    }
    // the half-resolution target is float: clamp as the 8-bit frame does before blending (NaN — nothing)
    if (FxHalf > 0.5) fragColor = any(isnan(fragColor)) ? vec4(0.0) : clamp(fragColor, 0.0, 1.0);
    // 8-bit frame: the smooth veil of matter at the eye (the ray grid, SmokeRibbons.Veil) and the faint edges of halos without mixed-in
    // noise come in steps — noise at half a step (Jimenez 2014, as for the halo), in the share of what the square lays down
    if (FxGlowPass.x < 0.5 && FxHalf < 0.5) {
        float noise = fract(52.9829189 * fract(dot(gl_FragCoord.xy, vec2(0.06711056, 0.00583715))));
        fragColor.rgb = max(fragColor.rgb + (noise - 0.5) / 255.0 * fragColor.a, vec3(0.0));
    }
    fragCover = vec4(0.0);
    if (FxGlowPass.x > 0.5) {
        // what covers the halo in the pixel (bloomCovers): the glowing thing and the smoke in front of it; the spot — by its own opacity
        float emits = 0.0;
        if (emitGain > 0.0 && emitSpot < 0.5) emits = 1.0;
        float covers = bloomCovers(fragColor.a, max(fragColor.r, max(fragColor.g, fragColor.b)), emits);
        fragCover = vec4(covers, 0.0, 0.0, fragColor.a);
        fragColor = vec4(glow * seen * through * ColorModulator.rgb, fragColor.a);
    }
}
