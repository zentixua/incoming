#moj_import <incoming:pall.glsl>
#moj_import <incoming:mushroom.glsl>

// Post-blast pall (client/fx/layer/PallPass): eye ray through a low-resolution pixel to the world behind it (SceneDepth,
// including Distant Horizons LODs; no world — terrain under pall, PallGround), or pall bounds exit. Steps denser near
// the start (quadratic), offset by blue noise across frames (accumulation smooths grain, fx_pall_resolve). The pall's matter
// is the fire-zone haze (tabulated burst field × wind-carried 3D noise billows: coarse, with fine detail where the ray resolves
// it), firestorm smoke columns and whirls, the Wilson shell and the mushrooms; the ground dust,
// spray and base surge are the dust pass's (DustWallPass). Light (client/nuclear/PallLight): pall above/below point is a flat
// slab, with Eddington two-stream transfer after delta-Eddington: sun and ball light (black body, as mushroom body) as beams
// from above, sky above, fires below from below, ground beneath slab; local billows of the dust the stem's foot inflow lifts
// (noise samples toward key light) cause shadow or gap: deeper into slab or nearer edge. Toward eye, beams scatter with
// Henyey–Greenstein phase, diffuse light by Eddington; material uses dust, smoke, haze and mist albedo ω' and asymmetry
// g' (pall.glsl): thin matter glows by optical depth; light in dense matter decays slower than a direct beam. Light in
// linear shares (transfer linear in radiance); Minecraft frame uses display values:
// output pall material color (light / opacity) converted to display (pallDisplay), with film-like shoulder above 0.6.
// Display colors (dust/spray wall, soot, flame) converted to linear (pallLinear); fire reflection/glow added to display
// skylight uses conversion difference (pallLift); fire light no brighter than flame itself (pallFlame).
// Frame mushrooms (mushroom.glsl, MushroomField) share the ray: pall and mushroom steps interleave by distance, each
// step's light attenuating everything behind it. Mushroom is a non-tabulated field: cap material (fireball from frame
// one, rolling into its ring as one shape), stem, skirt (water burst also water column and crown), edges billowing with
// the same noise; light uses the same Eddington two streams in two slabs through the point (along sun — its beam,
// stem/skirt/column also ball beam; vertically — sky above, ground/fires below), with mean mushroom optical depth toward
// light, plus black-body emission by temperature (source function at depth is black-body radiance itself; near edge,
// with ω' share not supplied from inside).
// Output rgb is display pall color × opacity (pall light before world); a is world-light transmittance (extinction only:
// layer quads also use it, fx.fsh, where pall color is rgb / (1 − a); world pall shadow is in fx_pall_composite).
// Above-white light moves toward white (PALL_CROSS: incandescent is white-yellow, not saturated orange); overexposure becomes
// pixel coverage over the background behind matter (end of main).

// world distance behind pixel along view axis (full resolution); near-volume passes: the previous medium volume
// (fx_pall_froxel) or this frame's (fx_pall_froxel_sum)
uniform sampler2D Sampler0;
// Lifted dust light: azimuth × (radius, height, mushroom), this frame's prepass.
uniform sampler2D Sampler9;
uniform int PallFootReady;
// field table (PallField.row): the haze rows of two slots
uniform sampler2D Sampler1;
// 64×64 blue noise (BlueNoise)
uniform sampler2D Sampler2;
// billows (R), fine edges (G), seamless tile (VolumeNoise); own texture unit — PallPass
uniform sampler3D PallNoise;
// outdoor air near eye (pall.glsl: pallOpen, client/fx/layer/OpenAir); own texture unit
uniform sampler3D PallOpen;
uniform vec4 PallOpenAt;
uniform vec3 PallOpenWrap;
// Minecraft's lightmap (pall.glsl: pallLightmap); PallLamps 1 — the window holds block light (OpenAir, MovingLight)
uniform sampler2D Sampler11;
uniform float PallLamps;

uniform mat4 InvViewProj;
uniform vec3 PallForward;
// frame air (pall.glsl: pallAir)
uniform vec4 PallAir;
// airlight (pallAirLight): vanilla's sky colour and fog colour on screen; PallAirFog.w — render distance (sky fog end)
uniform vec3 PallAirSky;
uniform vec4 PallAirFog;
uniform mat4 PallSlot0;
// In a single dry burst only the primary slot exists and there are no whirls.
#ifdef PALL_SINGLE
#define Sampler4 Sampler3
const mat4 PallSlot1 = mat4(0.0);
const mat4 PallFire1 = mat4(0.0);
const vec4 PallGlow1 = vec4(0.0);
const vec4 PallHot1 = vec4(0.0);
const vec4 PallWilson1 = vec4(0.0);
const mat4 PallWhirlPos = mat4(0.0);
const mat4 PallWhirlShape = mat4(0.0);
const mat4 PallWhirlLean = mat4(0.0);
#else
uniform sampler2D Sampler4;
uniform mat4 PallSlot1;
uniform mat4 PallFire1;
uniform vec4 PallGlow1;
uniform vec4 PallHot1;
uniform vec4 PallWilson1;
uniform mat4 PallWhirlPos;
uniform mat4 PallWhirlShape;
uniform mat4 PallWhirlLean;
#endif
uniform vec3 PallMin;
uniform vec3 PallMax;
// sun direction (xyz), daytime sun strength 0..1 (w)
uniform vec4 PallSun;
// sun/sky light, linear (white wall at noon — 1); fire glow on a white wall beneath haze is in display values. PallSunLight is
// the sun on the ground; matter aloft takes pallSunBeam of its height
uniform vec3 PallSunLight;
// sun light above the air, linear (rgb, NukePall.Sky.top: weather, remainder to white after sky light); zero once the sun is
// below the horizon of the frame's highest matter. w — the eye's altitude above sea level (util/Terrain.sea), blocks
uniform vec4 PallSunTop;
uniform vec3 PallSkyLight;
uniform vec3 PallFireLight;
// frame display skylight (white wall: day 1, night as wall billows, FarView.ambient): dust wall adds fire reflection
// on screen, pall adds its linear difference (pallLift)
uniform float PallBase;
// slot pall ball/fire light (CloudPuffs.pallLight): x cap radius (ball radius while a ball), y fire incandescence,
// z cap-center downwind drift, w fire zone edge (blocks); Hot is black-body radiance at visible cap temperature
// (rgb, linear, relative to noon white wall, without eye adaptation), cap center height above ground (w, blocks)
uniform vec4 PallGlow0;
uniform vec4 PallHot0;
// reflection strength on smoke at frame skylight (CloudPuffs.glowOnSmoke)
uniform float PallGlowOnSmoke;
// x frame index (step jitter), y steps, z frame downscale factor, w eye haze extinction (1/block)
uniform vec4 PallFrame;
// interleaved rays (fx_pall_resolve): x n, yz this frame's ray pixel within each n × n block of the ray frame
uniform vec4 PallInterleave;
// near pall volume (pall.glsl: froxelNear): x tile in full-frame pixels, y first slice boundary, z far boundary (blocks along
// the view axis; rays here take the pall only beyond it — 0: no volume, rays take all of it)
uniform vec4 PallFroxel;
// volume passes (fx_pall_froxel): xy full frame size in pixels, z current frame's share of a cell, w 1 if the previous
// frame's volume exists; previous frame's view-projection and the eye's move since (xyz), as in fx_pall_resolve, and the
// previous volume's cell width in pixels (w)
#ifndef PALL_SINGLE
uniform vec4 PallFroxelFrame;
uniform mat4 PrevViewProj;
uniform vec4 PallReproject;
#endif
// vertical haze depth at eye: x above, y below to ground (NukePall.eyeDust); with PallFrame.w determines ray reach (pallClip)
uniform vec2 PallEyeTau;
// firestorm (client/nuclear/FireStorm, pall.glsl): slot fire maps (R flame, G column smoke, B G × risen share;
// mips aggregate sources), fire slots, storm bounds (denser ray steps there); frame whirls (up to four, per column:
// base/core radius; height/strength/seconds/swirl; tilt/flame/seed — PallPass.Frame)
uniform sampler2D Sampler3;
uniform mat4 PallFire0;
uniform vec3 PallFireMin;
uniform vec3 PallFireMax;
// terrain/water under slot pall (client/nuclear/PallGround, pall.glsl: pallFloor, pallWater), maps and parameters;
// frame world ends no closer than PallFloorFrom horizontal blocks from eye
uniform sampler2D Sampler5;
uniform sampler2D Sampler6;
uniform vec4 PallGround0;
uniform vec4 PallGround1;
uniform float PallFloorFrom;
// slot Wilson cloud (pall.glsl: pallWilson, client/nuclear/BlastWall)
uniform vec4 PallWilson0;
// frame mushrooms (MushroomField): mushroom and black-body light tables (mushroom.glsl)
uniform sampler2D Sampler7;
// sun mushroom shadow map (fx_mush_shadow, mushShadow): at night/without mushrooms, table contains no tiles
uniform sampler2D Sampler8;
// fireball surface pattern (NukeBallSurface): u, v octahedral direction map from ball center, third axis frames by rise
// path; 3D texture undeclared in JSON, bound manually (as PallNoise)
uniform sampler3D PallBall;
// mushroom mean optical depths baked this frame (fx_mush_taus, mushTauGrid): MUSH_TAU_N × MUSH_TAU_N cells across each of
// MUSH_TAU_N height layers, two blocks per mushroom
uniform sampler2D Sampler10;
// 1: Sampler10 holds this frame's grid; 0: no grid, ray steps compute the depths themselves
uniform int PallTauReady;
// texture pattern is p / BALL_P_MAX (NukeBallSurface.P_MAX)
const float BALL_P_MAX = 2.0;
// perceived light gain at frame skylight (Sight.adapted): mushroom emission in frame values
uniform float PallExposure;
// Firebody film exposure remains independent of the camera light at the eye.
uniform float PallBodyExposure;
// fireballs lighting the conventional volumes (hero.glsl, as FxLights): column i eye-relative center/radius (0 absent), surface
// white-wall light (rgb, linear, eye-adapted)
#ifndef PALL_SINGLE
uniform mat4 SmokeBalls;
uniform mat4 SmokeBallLight;
#endif

out vec4 fragColor;
#if defined(PALL_HERO) && !defined(PALL_HERO_LIGHT) && !defined(PALL_HERO_GRID)
// the conventional volumes alone on this ray (hero.glsl: their light with the air in front of each, linear, and their
// transmittance), beside the whole ray in fragColor: the composite splits each matter at a surface by its own share
out vec4 heroColor;
#endif

// Thick-layer color (determines material albedo, pall.glsl: PALL_DUST_W etc.): dust as dust wall (reference dry loamy soil under
// grass and forest; desert sand dust SAND — from AERONET desert-dust single-scattering albedo ω 0.92 at 440 nm, 0.97 at 670 nm,
// Dubovik et al. 2002, at 465/550/610 nm, delta-Eddington g = 0.6: NukePall.SAND), smoke, haze; mist white as spray wall over water
// (CloudPuffs.SPRAY: water pall continues its color)
const vec3 DUST = vec3(0.60, 0.53, 0.45);
const vec3 SAND = vec3(0.705, 0.669, 0.626);
const vec3 SMOKE = vec3(0.30, 0.27, 0.24);
const vec3 HAZE = vec3(0.44, 0.41, 0.38);
const vec3 MIST = vec3(0.902, 0.918, 0.929);
// fire flame beneath wall (CloudPuffs.FIRE)
const vec3 FIRE = vec3(1.0, 0.541, 0.180);
// firestorm/whirl column smoke: soot (thick-layer color; albedo PALL_SOOT_W); SOOT_LINEAR is its linear form (pallLinear)
const vec3 SOOT = vec3(0.21, 0.19, 0.17);
const vec3 SOOT_LINEAR = vec3(0.0322762, 0.0258975, 0.0202762);
// whirl flame hotter than city flame: yellower (display; WHIRL_FIRE_LINEAR in linear)
const vec3 WHIRL_FIRE = vec3(1.0, 0.58, 0.2);
const vec3 WHIRL_FIRE_LINEAR = vec3(1.0, 0.3016766, 0.0289912);
// regional glow share (fireAround): rest is glow beneath point, already covering half the sky near ground in the zone
const float AROUND = 0.6;
// terrain search steps for void ray (pallFloor): distant map cell no smaller than step
const int FLOOR_STEPS = 24;
// wind near whirl core, blocks/s (real whirls 10–50 m/s; faster is blurred rotation on screen)
const float WHIRL_SPEED = 15.0;
// above-white luminance adds this share of excess as white to all channels: film/eye overexposure
const vec3 LUMA = PALL_LUMA;
// mushroom optical depth toward light: four samples at path fractions (segment midpoints), weighted by segment fractions
const vec4 MUSH_AT = vec4(0.025, 0.1, 0.275, 0.7);
const vec4 MUSH_PART = vec4(0.05, 0.1, 0.25, 0.6);
// mean depth grid per mushroom (PallPass.MUSH_TAU_N): cells across its bounds cylinder and height layers
const int MUSH_TAU_N = 48;
// a ray ends once the background shows through less than this share of the pixel
const float RAY_EXIT = 0.02;
// The dust wave in front lets at most this share through behind PallDustSeen's depth (fx_dustwall_limit DW_SEEN_T): there a
// ray ends once its own transmittance is under RAY_EXIT / DUST_SEEN_T, what it would still gather reaching the eye under
// RAY_EXIT as at its own exit (the colour the composite draws in front of the dust is the ray's light per opacity: it moves
// by at most the dropped share, 0.2, toward the matter in front; tools/pall_dust_seen_exit_probe.py). In a measured city scene (175 s after the burst, MEDIUM floor) the rays spent 3.7 of their 6 ms on a mushroom
// the dust hid
const float DUST_SEEN_T = 0.1;

// frame mushrooms and ray interval in each. Every module global starts at its "none" value: a program whose main never
// sets one reads it as unset, not as whatever the register held (zero on NVIDIA, garbage elsewhere; ShaderSourceTest)
vec2 gMushSpan[MUSHROOMS] = vec2[MUSHROOMS](vec2(0.0), vec2(0.0), vec2(0.0), vec2(0.0));
int gMushes = 0;
#ifdef PALL_SINGLE
const int PALL_BODIES = 1;
#else
const int PALL_BODIES = MUSHROOMS;
#endif
vec3 gDir = vec3(0.0, 0.0, -1.0);
// angle between neighbouring rays of the frame (rad): a pixel's width per block of distance
float gPixel = 0.0;
// length of path the current ray step stands for (blocks, pallStep); 0: no step (froxel cells, light samples)
float gStep = 0.0;
int gFoot0 = -1, gFoot1 = -1;
vec2 gFootSpan0 = vec2(0.0, 1e9), gFootSpan1 = vec2(0.0, 1e9);
const int FOOT_LIGHT_AZ = 64;
const int FOOT_LIGHT_R = 16;
const int FOOT_LIGHT_H = 32;


float hg(float g, float c) {
    float k = 1.0 + g * g - 2.0 * g * c;
    return (1.0 - g * g) / (k * sqrt(k));
}

// Henyey–Greenstein phase for an extended disk source with angular-radius cosine mu0: along axis, use cone-averaged
// scattering rather than point-source peak, 2F/(1 − mu0), F = (1 − g²)/(2g)·(1/(1 − g) − 1/√(1 + g² − 2g·mu0))
// (phase integral over cone); farther off-axis, phase itself. A ball beside its Wilson shell spans tens of degrees;
// point-like droplet peak (g 0.85: 82 times mean) made the shell around the ball several times brighter than it
float hgDisc(float g, float c, float mu0) {
    float p = hg(g, c);
    if (1.0 - mu0 < 1e-3) return p;
    float f = (1.0 - g * g) / (2.0 * g) * (1.0 / (1.0 - g) - 1.0 / sqrt(1.0 + g * g - 2.0 * g * mu0));
    return min(p, 2.0 * f / (1.0 - mu0));
}

// Coarse-noise tile warp (tile fractions): tile repeats every tile blocks, visible as bands from above; smooth warp
// up to one sixth of a tile over two tiles breaks repetition (more stretches billows into bands), preserving value
// distribution (same noise elsewhere, mean billow shape remains 1)
vec3 warpAt(mat4 S, vec3 p) {
    vec3 q = vec3(p.x - S[0].x - S[1].x, 0.0, p.z - S[0].y - S[1].y) / S[3].y;
    vec2 w = texture(PallNoise, q * 0.07 + vec3(0.31, 0.5, 0.67)).rg - 0.5;
    return vec3(w.x, 0.0, w.y) * 0.3;
}

// Slot billows are a density multiplier averaging 1: noise drifts with dust, slowly billowing upward. Cascade: coarse
// tile billows (pallShape), fine billows inside at quarter tile size (pallDetail), while ray resolves them (fx_pall:
// slot, fine). Same field at any eye position — more detail nearby, not different billows.
// Point p (eye-relative) in noise tile
vec3 clumpUv(mat4 S, vec3 p, vec3 warp) {
    float tile = S[3].y, t = S[3].z;
    return vec3(p.x - S[0].x - S[1].x, (p.y - S[0].z) * 1.3 - 0.3 * min(t, 600.0), p.z - S[0].y - S[1].y) / tile + warp;
}

// Noise level of detail for one sample standing for a footprint (pixel width across, ray step along): the sample's deviation
// from the scale's mean is scaled to the spread a box average over that footprint has, scale by scale (variance-matched, as
// a mip level keeps it: VolumeNoise's billows R and their edges G at their own integral lengths, PallLodTest). The density's
// mean is unchanged. Unfiltered, a pixel kilometres out showed one billow edge of the many it covers, another each frame as
// the step jitter moved: the far pall shimmered and looked ragged. What the box average removes across the pixel the pixel
// would have shown as mean transmittance, which exceeds the transmittance of mean density: pallThin restores it.
// Integral lengths, tile shares: billows R; edges G (sampled 3.1 times finer)
const float PALL_BILLOW_L = 0.24;
const float PALL_EDGE_L = 0.016;
// variance of the shape over the tile (mean 1) carried by each scale: billows (pallEdgeMean of R), edges about that mean
const float PALL_BILLOW_VAR = 1.63;
const float PALL_EDGE_VAR = 0.20;

// Share of a noise scale's variance a box average keeps: across a pixel w wide (two axes), along a step a long, integral
// length l (blocks), 1/(1 + L/l) per axis: 1 below l, l/L far above it; w = 0 gives what the step alone keeps
float pallKept(float w, float a, float l) {
    float along = 1.0 / (1.0 + a / max(l, 1e-3)), across = 1.0 / (1.0 + w / max(l, 1e-3));
    return along * across * across;
}

// ∫ smoothstep(lo, 0.7, x) dx from lo to u
float pallShapeInt(float u, float lo) {
    float t = clamp((u - lo) / (0.7 - lo), 0.0, 1.0);
    return (0.7 - lo) * (t * t * t - 0.5 * t * t * t * t) + max(u - 0.7, 0.0);
}

// pallShape's mean over its edges G (uniform channel) at billow value r: the shape with edges averaged out
float pallEdgeMean(float r, float fill) {
    float lo = 0.4 - 0.45 * fill;
    return (pallShapeInt(r, lo) - pallShapeInt(r - 0.3, lo)) / (0.3 * (0.3 + 0.225 * fill));
}

// Optical depth share that keeps mean transmittance when the variance v of a step's optical depth mu is averaged away
// (Gamma-distributed depth: <e^-x> = (1 + v/mu)^(-mu²/v)); 1 for thin matter, lower for thick clumps with clear gaps
float pallThin(float mu, float v) {
    if (mu <= 1e-6) return 1.0;
    float th = v / mu;
    if (th <= 1e-6) return 1.0;
    return log2(1.0 + th) * 0.6931472 / th;
}

// coarse billows at tile position q; kr, kg: the share of the billows' and the edges' deviation the footprint keeps
// (square roots of the kept variance shares, pallKept)
float coarseAt(mat4 S, vec3 q, float fill, float kr, float kg) {
    float tile = S[3].y, t = S[3].z;
    float r = texture(PallNoise, q).r;
    float billows = pallEdgeMean(r, fill), edges = billows;
    if (kg > 0.01) edges = pallShape(vec2(r, texture(PallNoise, q * 3.1 + vec3(0.37, 0.11 * min(t, 600.0) / tile, 0.71)).g), fill);
    return max(1.0 + (billows - 1.0) * kr + (edges - billows) * kg, 0.0);
}

// Pattern backflow near stem: ground air moves inward, then upward. Path length stemRise; turn direction and weak
// swirl are presentation: no vortex measurements. Two overlapping path segments (Vlachos 2010) keep the map from
// stretching into smooth arcs. Zero offset outside inflow zone — previous carpet and haze.
vec4 carpetFlow(Mush m, mat4 S, vec3 p) {
    float h = p.y - m.base.y;
    if (h < 0.0 || h >= m.footMerge) return vec4(0.0);
    vec3 q = mushLocal(m, p);
    float outer = 2.0 * m.stemR + 2.0 * m.stemFlare + 2.0 * m.footTop;
    if (any(greaterThan(abs(q.xz), vec2(outer)))) return vec4(0.0);
    float rho = length(q.xz), r = mushStemAt(m, q.y);
    float share = mushFootInfluence(q.y, rho, r, m.footTop, m.footShare, m.footMerge);
    if (share <= 0.0) return vec4(0.0);
    vec2 radial = q.xz / max(rho, 1.0);
    // Shift capped at a third of a tile (Valve, Water Flow 2010): otherwise map loses texture, stretching into arcs.
    float up = mushFootUp(q.y, m.footTop), cycle = max(S[3].y / 3.0, 1.0);
    float phase = m.stemRise / cycle + 0.5 * texture(PallNoise, vec3(q.x, 0.0, q.z) / (8.0 * cycle) + vec3(0.31, 0.23, 0.67)).r;
    vec2 inward = radial + 0.5 * MUSH_FOOT_TURN * vec2(-radial.y, radial.x);
    return vec4(vec3(inward.x * (1.0 - up), -up, inward.y * (1.0 - up)) * (cycle * share), phase);
}

// Cylinder checked once per pixel; outside it, original coordinates without looping over mushrooms.
vec4 carpetFlowAt(mat4 S, vec3 p) {
    if (gFoot0 < 0 && gFoot1 < 0) return vec4(0.0);
    float t = dot(p, gDir);
    if (S[0].x == PallSlot0[0].x && S[0].y == PallSlot0[0].y) {
        if (gFoot0 >= 0 && t >= gFootSpan0.x && t <= gFootSpan0.y) return carpetFlow(mushLoad(Sampler7, gFoot0), S, p);
    } else {
        if (gFoot1 >= 0 && t >= gFootSpan1.x && t <= gFootSpan1.y) return carpetFlow(mushLoad(Sampler7, gFoot1), S, p);
    }
    return vec4(0.0);
}

void carpetUv(mat4 S, vec3 p, vec3 warp, vec4 flow, out vec3 a, out vec3 b, out float blend) {
    a = clumpUv(S, p, warp);
    b = a;
    blend = 1.0;
    if (dot(flow.xyz, flow.xyz) < 1e-6) return;
    // clumpUv is an affine map. Both phases and all shadow samples reuse one evaluation.
    vec3 shift = flow.xyz * vec3(1.0, 1.3, 1.0) / S[3].y;
    b += shift * fract(flow.w + 0.5);
    a += shift * fract(flow.w);
    blend = mushLayerWeight(fract(flow.w));
}

float carpetCoarse(mat4 S, vec3 a, vec3 b, float blend, float fill, vec2 k) {
    float raw = coarseAt(S, a, fill, k.x, k.y);
    if (blend >= 1.0) return raw;
    return mix(coarseAt(S, b, fill, k.x, k.y), raw, blend);
}

// fine billows at tile position q (coarse multiplier)
float fineAt(vec3 q) {
    return pallDetail(textureLod(PallNoise, q * 4.0 + vec3(0.53, 0.29, 0.17), 0.0).r);
}

float carpetFine(vec3 a, vec3 b, float blend) {
    float raw = fineAt(a);
    if (blend >= 1.0) return raw;
    return mix(fineAt(b), raw, blend);
}

// Optical-depth deviation from mean toward light for one billow scale (size scale/8): samples at point (a), 0.06 and
// 0.22 scale toward light (b, c), weighted over 0.15 scale (farther billows are unrelated, their mean shadow is in the
// column above point); scale fractions × extinction
float clumpShade(float a, float b, float c) {
    return clamp(0.02 * (a - 1.0) + 0.06 * (b - 1.0) + 0.07 * (c - 1.0), -0.12, 0.24);
}

struct Sample {
    // local billowing pall: extinction (1/block), Σ extinction × albedo ω' (per channel), Σ extinction × asymmetry g'
    float sigma;
    vec3 albedo;
    float phase;
    // bottom fire light on slot haze (PallField.row): Σ extinction × ω' × linear fire light
    vec3 fire;
    // tabulated slab above point (no noise): depth above, whole-slab depth (pallField: slab, the foot inflow's column), material
    // (Σ depth × ω', × g'), water beneath (Σ depth × water share)
    float tau;
    float slab;
    vec3 slabAlbedo;
    float slabPhase;
    float water;
    // ball/fire light (CloudPuffs.pallLight), linear: ball beam (rgb on white wall), Σ beam strength × vertical cosine and
    // × view-ray cosine; fires below the matter give bottom light (rgb)
    vec3 cap;
    float capUp;
    float capView;
    vec3 burn;
    // local/neighbor billow shadow: excess depth over mean toward sun, ball (shadeCap), sky above, fires below
    float shadeSun;
    float shadeCap;
    float shadeUp;
    float shadeDown;
    // local pall billows (coarse × fine, mean 1): also billow wide storm smoke — same air mass
    float clumps;
};

Sample emptySample() {
    return Sample(0.0, vec3(0.0), 0.0, vec3(0.0), 0.0, 0.0, vec3(0.0), 0.0, 0.0, vec3(0.0), 0.0, 0.0, vec3(0.0), 0.0, 0.0, 0.0, 0.0, 1.0);
}

// Slot cap center (CloudPuffs.pallLight): above epicenter at H.w, downwind (S[2].xy) by G.z, as mushroom body
// (MushroomField.centre); ball is there while still a ball
vec3 pallBall(mat4 S, vec4 G, vec4 H) {
    return vec3(S[0].x + S[2].x * G.z, S[0].z + H.w, S[0].y + S[2].y * G.z);
}

// Ball light on a facing white wall at d from cap center, same as stem/particle light (MushroomModel.light,
// CloudPuffs.ball): Lambertian sphere of cap radius, black body at visible temperature, L·R²/d² (surface L)
float pallBallShare(float radius, float d) {
    return radius * radius / max(max(d * d, radius * radius), 1e-6);
}

// Slot ball light at d from cap center: G.x radius, H.rgb black-body light, × eye adaptation
vec3 pallBallLight(vec4 G, vec4 H, float d) {
    return H.rgb * (PallExposure * pallBallShare(G.x, d));
}

// Add slot pall at p to s: the fire-zone haze (pallField) and the dust the stem's foot inflow lifts (inflow.w, 1/block, at its
// mushroom base inflow.xyz; fx_pall_foot lights it); ground, R slot terrain/water map and parameters; G, H slot ball and fire
// light (PallGlow, PallHot); dir view ray; cone smallest resolved size here (blocks)
void slot(mat4 S, sampler2D ground, vec4 R, vec4 G, vec4 H, vec3 p, vec3 sunDir, vec3 dir, float cone, vec4 inflow, inout Sample s) {
    if (S[1].w < 0.5) return;
    // layer floor is local terrain (PallGround map): valley haze is still a slab, fires/ground at its bottom, not epicenter
    // ground height; no map, epicenter ground
    float floorUp = pallRelief(ground, S, R, p.xz);
    PallAt f = pallField(Sampler1, ground, S, R, p, floorUp);
    // Dust lifted by the foot inflow: the soil's colour at the point, spray over water; its own column above the point and slab
    // (mushFootColumn), so its light is computed with self-shadowing and above the haze it does not become flat gray fill
    float lifted = 0.0, liftedUp = 0.0, liftedSlab = 0.0, wet = f.wet;
    vec3 dustW = PALL_DUST_W;
    if (inflow.w > 0.0 && length(inflow.xz - S[0].xy) < 1.0) {
        vec2 rel = p.xz - S[0].xy;
        if (S[3].w > 0.5) wet = pallWater(ground, S, R, rel);
        dustW = pallDustW(pallSoil(ground, S, R, rel).y, 0.0, 1.0, 0.0);
        lifted = inflow.w;
        int k = length(inflow.xz - PallSlot0[0].xy) < 1.0 ? gFoot0 : gFoot1;
        if (k >= 0) {
            Mush m = mushLoad(Sampler7, k);
            vec3 q = mushLocal(m, p);
            float rho = length(q.xz), r = mushStemAt(m, q.y), wall = mushFootWall(rho, r);
            float removed = mushFootRemoved(Sampler7, k, m, rho - r);
            liftedUp = max(mushFootColumn(Sampler7, k, m, q.y) - removed, 0.0) * wall;
            liftedSlab = max(mushFootColumn(Sampler7, k, m, 0.0) - removed, 0.0) * wall;
        }
    }
    vec3 liftedW = mix(dustW, PALL_MIST_W, wet);
    s.tau += f.column + liftedUp;
    s.slab += f.slab + liftedSlab;
    s.slabAlbedo += f.slab * PALL_HAZE_W + liftedSlab * liftedW;
    s.slabPhase += f.slab * PALL_DUST_G + liftedSlab * mix(PALL_DUST_G, PALL_MIST_G, wet);
    s.water += (f.slab + liftedSlab) * wet;
    // Ball/fire light on the matter (CloudPuffs.pallLight): ball beam from cap center (pallBallLight, linear, like sun on a facing
    // white wall), bottom fire light (pallBurn); fire strength is smoke reflection (× PallGlowOnSmoke) divided by dust color,
    // added to display skylight, converted to linear by difference (pallLift): thick matter displays the reflected color.
    // Fire light capped at flame (pallFlame): at night above fires, reflection already has flame color; inversion through
    // dust color would give three times flame brightness — matter above 1 and flat (shoulder). Daytime fires under
    // it barely visible, like their haze glow (NukePall: fireLight). Strength G.y is the fires' own flame (PallField.fireLight,
    // the haze's fire light): next to none while the wave passes, full only once the fires have grown. No fires on water
    float r = length(p.xz - S[0].xy);
    float burn = pallBurn(r, 0.0, G.y, G.w) * (1.0 - 0.75 * PallSun.w) * (1.0 - wet);
    vec3 toLight = pallBall(S, G, H) - p;
    float toLen = length(toLight);
    vec3 lightDir = toLight / max(toLen, 1e-3);
    vec3 cap = pallBallLight(G, H, toLen);
    float capI = cap.r + cap.g + cap.b;
    s.cap += cap;
    s.capUp += capI * lightDir.y;
    s.capView += capI * dot(dir, lightDir);
    vec3 burnLight = vec3(0.0);
    if (burn > 0.0) burnLight = pallFlame(PallBase, FIRE * (burn * PallGlowOnSmoke) / DUST, FIRE);
    s.burn += burnLight;
    if (f.sigma + lifted <= 1e-7) return;
    // key light is sun, or while brighter, ball over epicenter or fires below (all nighttime light);
    // fires below mean direction toward them, not ball. Ball/fires share units: linear light on a white wall
    float lit = dot(cap, LUMA), fires = dot(burnLight, LUMA), heat = max(lit, fires);
    float key = clamp(heat / (heat + 0.5 * PallSun.w + 0.02), 0.0, 1.0);
    vec3 keyLight = lightDir;
    if (fires > lit) keyLight = vec3(0.0, -1.0, 0.0);
    vec3 keyDir = mix(sunDir, keyLight, key);
    keyDir /= max(length(keyDir), 1e-3);
    vec3 warp = warpAt(S, p);
    vec4 flow = carpetFlowAt(S, p);
    vec3 uvA, uvB;
    float phaseBlend;
    carpetUv(S, p, warp, flow, uvA, uvB, phaseBlend);
    // fine billows about 1/32 tile: fully visible while ray resolves twice finer (fine is share; 0 when below pixel/step —
    // mean 1, no sample)
    float tile = S[3].y, fine = 1.0 - smoothstep(0.5, 1.0, cone * 32.0 / tile);
    // billows of the haze: a mixed layer (pallMixed, fluctuations PALL_MIXED of the patches); the freshly lifted inflow dust keeps
    // its patches
    // footprint of this sample (pixel across, step along) by scale (coarseAt): deviation shares kept, and the variance taken
    // across the pixel that pallThin turns back into transmittance
    float across = length(p) * gPixel, along = max(gStep, across);
    float lR = tile * PALL_BILLOW_L, lG = tile * PALL_EDGE_L, keptR = pallKept(across, along, lR), keptG = pallKept(across, along, lG);
    vec2 k = sqrt(vec2(keptR, keptG));
    float lost = PALL_BILLOW_VAR * (pallKept(0.0, along, lR) - keptR) + PALL_EDGE_VAR * (pallKept(0.0, along, lG) - keptG);
    float raw = carpetCoarse(S, uvA, uvB, phaseBlend, 0.0, k), detail = fine > 0.0 ? carpetFine(uvA, uvB, phaseBlend) : 1.0;
    float shape = raw * mix(1.0, detail, fine), mixed = pallMixed(shape, 1.0);
    s.clumps = mixed;
    // the haze's billows have a tenth of the shape's contrast (pallMixed, half of it): their lost variance a hundredth
    float h = f.sigma * mix(1.0, mixed, 0.5), d = lifted * (1.0 - wet) * shape, m = lifted * wet * shape;
    if (lost > 0.0 && along > 0.0) {
        float a2 = along * along, hm = 0.5 * PALL_MIXED;
        h *= pallThin(h * along, f.sigma * f.sigma * a2 * hm * hm * lost);
        // dust and droplets are one field split by the water share: one thinning for their sum
        float thin = pallThin((d + m) * along, lifted * lifted * a2 * lost);
        d *= thin;
        m *= thin;
    }
    // Local/neighbor billow shadow of the lifted dust: depth toward key light relative to mean (clumpShade). Density is coarse ×
    // fine; depth deviation sums scales: coarse samples at 0.06 and 0.22 tile toward light, fine four times closer × containing
    // coarse density (nearly constant across a couple fine billows). Coarse shadows give large light/dark masses; fine shadows
    // their nearby edges. Two samples per scale, not one: one cannot distinguish local billow edge from depth, producing
    // blotches instead of lit/shaded sides. The haze, thin and mixed, casts none
    if (lifted > 0.0) {
        vec3 lightUv = keyDir * vec3(1.0, 1.3, 1.0);
        float clump = clumpShade(raw, carpetCoarse(S, uvA + lightUv * 0.06, uvB + lightUv * 0.06, phaseBlend, 0.0, k),
                carpetCoarse(S, uvA + lightUv * 0.22, uvB + lightUv * 0.22, phaseBlend, 0.0, k)) * lifted * tile;
        if (fine > 0.0) {
            clump += fine * clumpShade(detail, carpetFine(uvA + lightUv * 0.015, uvB + lightUv * 0.015, phaseBlend),
                    carpetFine(uvA + lightUv * 0.055, uvB + lightUv * 0.055, phaseBlend)) * lifted * raw * (0.25 * tile);
        }
        // shadow per light weighted by alignment with key light
        s.shadeSun += clump * max(dot(keyDir, sunDir), 0.0);
        s.shadeCap += clump * max(dot(keyDir, lightDir), 0.0);
        s.shadeUp += clump * max(keyDir.y, 0.0);
        s.shadeDown += clump * max(-keyDir.y, 0.0);
    }
    vec3 sc = d * dustW + h * PALL_HAZE_W + m * PALL_MIST_W;
    s.sigma += d + h + m;
    s.albedo += sc;
    s.phase += (d + h) * PALL_DUST_G + m * PALL_MIST_G;
    if (f.fire > 0.0) s.fire += sc * pallFlame(PallBase, f.fire * PallFireLight, PallFireLight / max(PallFireLight.r, 1e-4));
}

// Pall slab material above/below point by component optical depths: per-channel albedo, asymmetry (a)
vec4 slabMatter(Sample s) {
    vec4 w = vec4(PALL_DUST_W, PALL_DUST_G);
    if (s.slab > 1e-6) w = vec4(s.slabAlbedo, s.slabPhase) / s.slab;
    return w;
}

// ground beneath slab: land or water
float slabGround(Sample s) {
    float water = s.slab > 1e-6 ? clamp(s.water / s.slab, 0.0, 1.0) : 0.0;
    return mix(PALL_LAND, PALL_SEA, water);
}

// Diffuse pall light at point from above (sun strength sun, ball, sky), I0 + c·I1 per channel (pallDiffuse; excluding
// point albedo), at depth shifted by billow shadow toward it. Solution linear in sources: ball uses its own solution,
// only while not vanishingly small
vec3 scattered(Sample s, float c, vec3 sun) {
    float slab = max(s.slab, s.tau);
    vec4 w = slabMatter(s);
    float g = w.a, ground = slabGround(s);
    float muS = max(PallSun.y, 0.12);
    float top = clamp(s.tau + s.shadeUp, 0.0, slab);
    vec3 d = vec3(pallDiffuse(w.r, g, top, slab, ground, muS, sun.r, 1.0, 0.0, PallSkyLight.r, 0.0, c),
            pallDiffuse(w.g, g, top, slab, ground, muS, sun.g, 1.0, 0.0, PallSkyLight.g, 0.0, c),
            pallDiffuse(w.b, g, top, slab, ground, muS, sun.b, 1.0, 0.0, PallSkyLight.b, 0.0, c));
    float capI = s.cap.r + s.cap.g + s.cap.b;
    if (capI > 1e-5) {
        float muC = clamp(s.capUp / capI, 0.12, 1.0);
        d += vec3(pallDiffuse(w.r, g, top, slab, ground, muS, 0.0, muC, s.cap.r, 0.0, 0.0, c),
                pallDiffuse(w.g, g, top, slab, ground, muS, 0.0, muC, s.cap.g, 0.0, 0.0, c),
                pallDiffuse(w.b, g, top, slab, ground, muS, 0.0, muC, s.cap.b, 0.0, 0.0, c));
    }
    return max(d, vec3(0.0));
}

// Diffuse slab light from fires beneath dust (bottom light), at depth shifted by billow shadow toward them.
// This is fire: adds to point fire sum (main: fire), not overhead light
vec3 burnt(Sample s, float c) {
    if (s.burn.r + s.burn.g + s.burn.b <= 1e-5) return vec3(0.0);
    float slab = max(s.slab, s.tau);
    vec4 w = slabMatter(s);
    float g = w.a, ground = slabGround(s);
    float bottom = clamp(s.tau - s.shadeDown, 0.0, slab);
    vec3 d = vec3(pallDiffuse(w.r, g, bottom, slab, ground, 1.0, 0.0, 1.0, 0.0, 0.0, s.burn.r, c),
            pallDiffuse(w.g, g, bottom, slab, ground, 1.0, 0.0, 1.0, 0.0, 0.0, s.burn.g, c),
            pallDiffuse(w.b, g, bottom, slab, ground, 1.0, 0.0, 1.0, 0.0, 0.0, s.burn.b, c));
    return max(d, vec3(0.0));
}

// column position within map cell c (fractions from cell center, to ±0.25): unique per cell, avoiding rows
vec2 fireSpot(ivec2 c) {
    // sin-free hash (cheaper per ray step): map cells are integers up to a few hundred
    vec3 p = fract(vec3(vec2(c).xyx) * vec3(0.1031, 0.1030, 0.0973));
    p += dot(p, p.yzx + 33.33);
    return (fract((p.xx + p.yz) * p.zy) - 0.5) * 0.5;
}

// Slot firestorm at eye-relative p: x column-smoke extinction (1/block), y bottom fire glow (light per unit whiteness),
// z x × column-smoke optical depth toward sun (column self-shadow). Glow comes from the full ~2h-wide area below point
// (map mip with that cell width), flickering; column is smoke feed below point, drifted with height (fireBend).
// While column narrower than cell (fireWidth), each of four nearest cells has its own column at its position: density
// is cell feed × cell area / column area (same smoke), clear between columns; wider columns use the mip with cell size
// equal to column width: smoke spreads and density falls with area. cone is smallest resolved size, blocks (pixel width,
// third of step): do not read finer mips — distant columns neither shimmer nor appear as sparse translucent “rain”
// stripes narrower than a step; they are broad and soft there. clumps are local pall billows (Sample.clumps), also used
// for broad smoke (columns have their own finer noise).
vec3 storm(sampler2D map, mat4 S, mat4 F, vec3 p, float cone, float clumps) {
    if (F[0].x <= 0.0) return vec3(0.0);
    float h = p.y - S[0].z, mapCell = F[0].y, cell = fireSourceCell(mapCell), top = F[0].z, t = F[2].z;
    vec2 rel = p.xz - S[0].xy;
    float flame = textureLod(map, fireUv(S, F, p.xz), max(fireGlowLod(h, mapCell), fireLod(cone, mapCell))).r;
    float glow = 0.0;
    if (flame > 1e-4) {
        float flicker = 0.55 + 0.9 * texture(PallNoise, vec3(rel / 700.0, t * 0.021)).r;
        // smoke below point attenuates fire light: bright at ground, three times weaker by one fifth of storm top;
        // remainder is dim red underside light up to pall top
        float up = max(h, 0.0);
        glow = F[1].w * flame * flicker * (0.75 * exp(-up / (0.2 * top)) + 0.25 * exp(-up / top));
    }
    float col = fireColumn(h, top);
    if (col <= 0.0) return vec3(0.0, glow, 0.0);
    vec2 shift = F[1].xy * fireBend(h, F[0].w);
    vec2 uv = fireUv(S, F, p.xz - shift);
    float w = fireWidth(h, cell), wide = max(w, cone);
    // wide column and “no fire nearby” in one sample: mip cell at least 64 blocks covers the four nearest column cells
    // (mean of nonnegative values: zero means no smoke in any); above unburned ground, no column/noise samples
    vec3 m = textureLod(map, uv, max(fireLod(wide, mapCell), 1.0)).rgb;
    if (m.g + m.b <= 1e-6) return vec3(0.0, glow, 0.0);
    // column climbs from the ground: feed G below its head, which stands at the risen share B/G of the top
    float spread = smoothstep(0.4, 0.75, wide / cell);
    // billows rise at smoke speed and drift with column; same noise warps column lookup — billowing edge, not a flat stripe
    vec2 n = texture(PallNoise, vec3(rel.x - shift.x, h - 0.5 * F[1].z * min(t, 3000.0), rel.y - shift.y) / (2.0 * cell)).rg;
    // toward sun: horizontal column path grows by 1/cos sun elevation (high sun — capped at fourfold), no higher than column top
    vec3 sun = PallSun.xyz;
    float across = length(sun.xz), slant = 1.0 / max(across, 0.25);
    vec2 toSun = sun.xz / max(across, 1e-4);
    float feed = spread * fireRisen(h, top, m.g, m.b);
    // broad: smoke to column edge or top, averaged at half-path
    float tau = feed * 0.5 * min(wide * slant, max(top - h, 0.0) / max(sun.y, 0.1));
    float core = 0.6 * spread;
    if (spread < 1.0) {
        ivec2 size = textureSize(map, 0);
        vec2 sourceSize = vec2(size) * (mapCell / cell);
        vec2 g = fireUv(S, F, p.xz - shift + (n - 0.5) * (1.2 * w)) * sourceSize;
        ivec2 base = ivec2(floor(g - 0.5));
        float area = cell * cell / (3.14159 * w * w), pillars = 0.0, shade = 0.0, peak = 0.0;
        for (int j = 0; j <= 1; j++) {
            for (int i = 0; i <= 1; i++) {
                ivec2 c = base + ivec2(i, j);
                if (any(lessThan(c, ivec2(0))) || any(greaterThanEqual(vec2(c), sourceSize))) continue;
                vec3 mc;
                if (mapCell <= cell) mc = texelFetch(map, c, 0).rgb;
                else mc = textureLod(map, (vec2(c) + 0.5) / sourceSize, 0.0).rgb;
                vec2 d = (g - vec2(c) - 0.5 - fireSpot(c)) * cell / w;
                float axis = fireRisen(h, top, mc.g, mc.b) * area, r2 = dot(d, d), e = exp(-r2);
                pillars += axis * e;
                // Gaussian column depth toward sun: Gaussian across ray, erfc tail along it (via tanh),
                // sunward side bright, other side self-shadowed
                float ahead = dot(d, toSun);
                shade += axis * exp(-max(r2 - ahead * ahead, 0.0)) * (1.0 - tanh(1.2 * ahead)) * 0.886 * w * slant;
                peak = max(peak, e);
            }
        }
        feed += (1.0 - spread) * pillars;
        tau += (1.0 - spread) * shade;
        core += (1.0 - spread) * peak;
    }
    if (feed <= 1e-4) return vec3(0.0, glow, 0.0);
    // solid column core, edges break into billows; broad smoke uses pall billows
    float k = F[2].y * col * mix(pallShape(n, 0.2 + 0.7 * core), clumps, spread);
    return vec3(k * feed, glow, k * feed * k * tau);
}

// Regional glow (burning-city light scattered by surrounding dust/smoke, even without fire below point): full map fire
// as one city-sized volume source (mean map fire × area, 1×1 mip), 1/r² from center (soft inside fire zone), attenuated by
// smoke over fire (as local glow) and pall along path from zone edge; inside, path at least local glow width (nearer
// already counted there). Dust scattering phase makes it brighter toward an eye looking at city. sigma is local pall
// extinction (1/block), view is eye ray. x is city-side light (as storm y, from side), y path pall depth: diffuse light
// decays as e^(−kτ) (main, pallK) — early dense dust blocks nearly all distant fire light, nonabsorbing mist carries it far.
vec2 fireAround(sampler2D map, mat4 S, mat4 F, vec3 p, vec3 view, float sigma) {
    if (F[0].x <= 0.0) return vec2(0.0);
    float mean = textureLod(map, vec2(0.5), 16.0).r;
    if (mean <= 1e-5) return vec2(0.0);
    float side = F[0].x, top = F[0].z, zone = 0.6 * side;
    vec3 from = vec3(S[0].x, S[0].z, S[0].y), to = p - from;
    float h = max(to.y, 0.0), r2 = dot(to, to), rg = length(to.xz);
    float power = mean * 4.0 * side * side / 3.14159;
    float c = dot(to / max(sqrt(r2), 1.0), -view);
    float phase = mix(0.75 * hg(0.5, c) + 0.25 * hg(-0.2, c), 1.0, zone * zone / (zone * zone + r2));
    float smoke = 0.75 * exp(-h / (0.2 * top)) + 0.25 * exp(-h / top);
    float path = max(rg - zone, 2.0 * h + 2.0 * F[0].y);
    return vec2(AROUND * F[1].w * power / (zone * zone + r2) * min(phase, 3.0) * smoke, sigma * path);
}

// Fire whirl i (matrix column): dir ray entry/exit in surrounding cylinder (margin for upward widening and tilt);
// entry ≥ exit means miss
vec2 whirlSpan(int i, vec3 dir) {
    vec4 P = PallWhirlPos[i], A = PallWhirlShape[i], L = PallWhirlLean[i];
    if (A.y <= 0.0) return vec2(1.0, 0.0);
    vec2 c = P.xy + L.xy * 0.5 * A.x;
    float R = P.w * 2.6 + length(L.xy) * 0.5 * A.x;
    float a = dot(dir.xz, dir.xz), b = dot(dir.xz, c), cc = dot(c, c) - R * R;
    float disc = b * b - a * cc;
    if (a < 1e-8 || disc <= 0.0) return vec2(1.0, 0.0);
    float sq = sqrt(disc);
    vec2 t = vec2(b - sq, b + sq) / a;
    if (abs(dir.y) > 1e-5) {
        float ta = P.z / dir.y, tb = (P.z + A.x) / dir.y;
        t = vec2(max(t.x, min(ta, tb)), min(t.y, max(ta, tb)));
    } else if (P.z > 0.0 || P.z + A.x < 0.0) {
        return vec2(1.0, 0.0);
    }
    return vec2(max(t.x, 0.0), t.y);
}

// Whirl i at eye-relative q: x smoke extinction (1/block), y flame light per path block. Core widens upward; rotation
// is Lamb–Oseen (angular velocity (1 − e^(−r²/rc²))/r²: solid-body near axis, decays outward); noise rotates for two
// offset half-periods and blends (as map flow: otherwise twist accumulates endlessly into thin spirals), with curl
// noise displacement above (divergence-free field: billows tear, not drain); everything rises.
vec2 whirlAt(int i, vec3 q) {
    vec4 P = PallWhirlPos[i], A = PallWhirlShape[i], L = PallWhirlLean[i];
    float y = q.y - P.z, yn = y / A.x;
    if (yn < 0.0 || yn > 1.0) return vec2(0.0);
    vec2 rel = q.xz - P.xy - L.xy * y;
    float rc = P.w * (0.45 + 1.4 * yn * yn);
    float r2 = dot(rel, rel) / (rc * rc);
    if (r2 > 6.0) return vec2(0.0);
    // curl displacement of noise field ψ: v = (∂ψ/∂z, −∂ψ/∂x)
    float e = 0.04;
    vec3 c0 = vec3(rel.x / (4.0 * P.w), y / (1.5 * A.x) - 0.08 * A.z + L.w, rel.y / (4.0 * P.w));
    float psi = texture(PallNoise, c0).g;
    float dx = texture(PallNoise, c0 + vec3(e, 0.0, 0.0)).g - psi, dz = texture(PallNoise, c0 + vec3(0.0, 0.0, e)).g - psi;
    vec2 w = rel + vec2(dz, -dx) / e * 0.06 * rc;
    float vortex = r2 > 1e-4 ? (1.0 - exp(-r2)) / r2 : 1.0;
    float omega = A.w * 1.75 * WHIRL_SPEED / rc * vortex;
    float period = 3.0, ph = A.z / period;
    float a1 = omega * fract(ph) * period, a2 = omega * fract(ph + 0.5) * period;
    float k = 1.0 - abs(2.0 * fract(ph) - 1.0);
    vec2 w1 = mat2(cos(a1), sin(a1), -sin(a1), cos(a1)) * w, w2 = mat2(cos(a2), sin(a2), -sin(a2), cos(a2)) * w;
    float lift = y / (0.4 * A.x) - 0.35 * A.z + L.w;
    float n1 = texture(PallNoise, vec3(w1.x / (1.6 * P.w), lift, w1.y / (1.6 * P.w))).r;
    float n2 = texture(PallNoise, vec3(w2.x / (1.6 * P.w), lift + 0.5, w2.y / (1.6 * P.w))).r;
    float n = mix(n2, n1, k);
    float env = smoothstep(0.0, 0.06, yn) * (1.0 - smoothstep(0.7, 1.0, yn));
    float smoke = 0.2 * A.y * exp(-r2) * env * smoothstep(0.25, 0.7, n) * 2.0;
    float flame = 0.14 * L.z * A.y * exp(-2.5 * r2) * smoothstep(0.0, 0.03, yn) * (1.0 - smoothstep(0.1, 0.45, yn))
            * smoothstep(0.4, 0.75, n) * 3.0;
    return vec2(smoke, flame);
}

// Whirl i along ray [ta, tb]: light (rgb, linear), transmittance (a); lit is local pall/sun light (diffuse with soot
// asymmetry); fire is local fire light (fires beneath dust through slab and bottom glow; linear): with whirl flame,
// capped at flame. Thick whirl core (several optical depths across) reflects as thick soot layer, color SOOT rather than
// single-scattering albedo
vec4 whirl(int i, vec3 dir, float ta, float tb, float jitter, vec3 lit, vec3 fire, vec3 flame) {
    vec3 light = vec3(0.0);
    float tr = 1.0, ds = (tb - ta) / 10.0;
    for (int k = 0; k < 10; k++) {
        vec3 q = dir * (ta + (float(k) + jitter) * ds);
        vec2 w = whirlAt(i, q);
        if (w.x + w.y <= 1e-6) continue;
        float yn = (q.y - PallWhirlPos[i].z) / PallWhirlShape[i].x;
        // whirl smoke in skylight and base fire; flame emits
        float heat = 2.0 * PallWhirlLean[i].z * PallWhirlShape[i].y * (1.0 - yn) * (1.0 - yn);
        vec3 sc = SOOT_LINEAR * (lit + min(fire + pallFlame(PallBase, WHIRL_FIRE * heat, WHIRL_FIRE), flame));
        float a = exp(-w.x * ds);
        light += tr * (sc * (1.0 - a) + WHIRL_FIRE_LINEAR * (w.y * ds));
        tr *= a;
    }
    return vec4(light, tr);
}

// Pall ray reach from eye: beyond depth 12 along ray (e^−12), nothing visible, no steps spent. The pall's own medium at the eye
// (NukePall.eyeDust: the haze; never the ground dust of the dust pass, which this ray does not draw) is a layer:
// sigma eye extinction, tau vertical depth toward ray (above eye or below to ground), mu absolute vertical ray cosine.
// Layer is exponential with same total depth: ray depth tau/mu·(1 − e^(−t·mu·sigma/tau)), capped at tau/mu — a ray leaving
// the layer before depth 12 (toward cap above ground dust) is not clipped. Near-horizontal, 12/sigma as uniform dust;
// never clip closer. Eye-density-only clipping cut caps kilometers above thin dust: mushroom vanished when pall covered
// camera. Mushroom ray is never clipped: transmittance ends it behind dense dust. No depth but eye dust present
// (eye below coarse terrain map: under trees, between houses) — unknown layer, use 12/sigma
float pallClip(float sigma, float tau, float mu) {
    if (sigma <= 1e-4) return 1e6;
    if (tau <= 0.0) return 12.0 / sigma;
    if (tau <= 12.0 * mu) return 1e6;
    float x = 12.0 * mu / tau;
    if (x < 1e-3) return 12.0 / sigma * (1.0 + 0.5 * x);
    return -8.317766 * log2(max(1.0 - x, 1e-7)) / (x * sigma);
}

// Location of ordinary ray step u (0..1) along [t0, t1]: denser near the eye. Every ray has the same layout; a finer
// interval (the storm frame) adds its own grid on top of it. A ray through the storm frame that
// took its steps from the rest of the ray instead sampled the pall behind the frame coarser than the rays beside the frame:
// coarse steps let more light through clumped dust (the mean of exp(−σ·ds) exceeds exp of the mean), and the frame
// stood in the pall far away as a lighter rectangle with straight edges
float along(float u, float t0, float t1) {
    return t0 + (t1 - t0) * u * u;
}

// The sunbeam's air over a round earth (Sight.EARTH_R, AIR_HEIGHT, HAZE_HEIGHT, SHADOWED; vertical optical depths of clean air and
// clear-day haze at the display channels 610/550/465 nm, Sight.cleanDepth/hazeDepth): SightTest holds them equal to Java
const float SUN_EARTH_R = 6371000.0;
const float SUN_AIR_H = 8000.0;
const float SUN_HAZE_H = 1200.0;
const float SUN_SHADOWED = 10000.0;
const vec3 SUN_CLEAN = vec3(0.060825, 0.0928, 0.184086);
const vec3 SUN_HAZE = vec3(0.192993, 0.2208, 0.274651);

// Chapman function above the horizon, x = (R + z)/H, mu the sine of elevation ≥ 0 (Sight.chapman: erfcx bound, A&S 7.1.13)
float sunChapman(float x, float mu) {
    float y = sqrt(0.5 * x) * mu;
    return sqrt(2.0 * x) / (y + sqrt(y * y + 1.2732395));
}

// Air column along the sunbeam from height z (m) toward elevation sine s, scale height h, relative to the vertical column above
// the ground (Sight.column): Chapman function over a round earth; below the point's horizon the beam's lowest point passed twice,
// SUN_SHADOWED in the earth's shadow
float sunColumn(float z, float s, float h) {
    float zz = max(z, 0.0), e = clamp(s, -1.0, 1.0), x = (SUN_EARTH_R + zz) / h;
    if (e >= 0.0) return exp(-zz / h) * sunChapman(x, e);
    float c = sqrt(1.0 - e * e), low = zz * c - SUN_EARTH_R * e * e / (1.0 + c);
    if (low <= 0.0) return SUN_SHADOWED;
    return min(2.0 * exp(-low / h) * sqrt(3.14159265 * (SUN_EARTH_R + low) / (2.0 * h)) - exp(-zz / h) * sunChapman(x, -e), SUN_SHADOWED);
}

// Share of the beam above the air at which the cap's sun-axis depths fully enter its emission escape (mushAt), linear below it.
// Not physical: a bookkeeping ramp in place of an on/off cut; at a 3 degree sun the cap aloft holds 0.3-0.7 of it, the ground 0.01
const float MUSH_SUN_ESCAPE = 0.05;

// Sun light on matter z blocks (= m) above sea level (NukePall.Sky.sunAt, Sight.sunThroughAir): the beam above the air through the
// slant column of clean air and haze, relative to the overhead sun at that height (white at noon at every height). At a low sun a
// cap kilometres up keeps a golden beam the ground has lost; after ground sunset a red one, until the earth's shadow climbs past it
vec3 pallSunBeam(float z) {
    float clean = sunColumn(z, PallSun.y, SUN_AIR_H) - sunColumn(z, 1.0, SUN_AIR_H);
    float haze = sunColumn(z, PallSun.y, SUN_HAZE_H) - sunColumn(z, 1.0, SUN_HAZE_H);
    return PallSunTop.rgb * exp(-(clean * SUN_CLEAN + haze * SUN_HAZE));
}

// The sun lights some height this frame (PallPass.Frame.sunUp): sun branches and the shadow map exist
bool pallSunUp() {
    return PallSunTop.r + PallSunTop.g + PallSunTop.b > 0.0;
}

// Altitude of eye-relative p above sea level, blocks: the sun's height for cap, stem, pall and wall alike (one reference for every
// detonation: slot order or ground zero never moves it; NukePall.Sky.sunAt)
float pallSunHeight(vec3 p) {
    return p.y + PallSunTop.w;
}

// Slot Wilson cloud (S, L — pallWilson), eye ray dir crossing at t with depth tau: light (rgb), transmittance (a).
// Post-front condensation fog uses mist droplets (MIST): sky, sun, ball (pallBallLight — cloud forms while ball
// brightest), with droplet phase; depth billows by burst-relative direction (shell breaks into bands and patches).
// Ball beside shell is extended (hgDisc); shell sees its surface no brighter than on-screen ball
// (mushBallCap — presentation: NukeExposure): shell surrounds the ball, and at its hundreds-of-white brightness it
// merged with the fire-exposed ball into one white disk
vec4 wilsonLight(mat4 S, vec4 G, vec4 H, vec4 L, vec3 dir, vec3 sunDir, float t, float tau) {
    if (tau <= 0.0) return vec4(0.0, 0.0, 0.0, 1.0);
    vec3 q = dir * t;
    vec3 toBurst = vec3(S[0].x, S[0].z + L.w, S[0].y) - q;
    toBurst /= max(length(toBurst), 1e-3);
    tau *= 0.5 + textureLod(PallNoise, -toBurst * 1.7 + vec3(0.21, 0.47, 0.83), 0.0).r;
    vec3 toBall = pallBall(S, G, H) - q;
    float ballLen = length(toBall);
    // ball surface radiance for shell capped at on-screen ball brightness, then light there (L·R²/d²): shell/ball display
    // ratio matches reality (forward scattering near ball ~0.76·τ of its radiance), not shell hundreds of times brighter
    vec3 surface = H.rgb * PallExposure;
    vec3 cap = min(surface, mushBallCap(H.rgb * PallBodyExposure, PallBodyExposure)) * pallBallShare(G.x, ballLen);
    float sinBall = min(G.x / max(ballLen, 1e-3), 1.0);
    // the sun at the crossing's own altitude (pallSunBeam), as for the mushroom and dust beside it: a shell kilometres up keeps
    // the sun the ground has lost
    vec3 sun = pallSunUp() ? pallSunBeam(pallSunHeight(q)) : vec3(0.0);
    vec3 l = PALL_MIST_W * (0.5 * PallSkyLight + sun * (0.25 * hg(PALL_MIST_G, dot(dir, sunDir)))
            + cap * (0.25 * hgDisc(PALL_MIST_G, dot(dir, toBall / max(ballLen, 1e-3)), sqrt(1.0 - sinBall * sinBall))));
    float tr = exp(-tau);
    return vec4(l * (1.0 - tr), tr);
}

// This pixel's ray (gDir above) and shared step data: sun, cosines, soot, brightest flame, pixel width
vec3 gSun = vec3(0.0, 1.0, 0.0);
float gMuS = 1.0;
float gC = 0.0;
float gMv = 0.0;
vec3 gSootK = vec3(0.0);
float gSootSun = 0.0;
vec3 gFlame = vec3(0.0);
float gJitter = 0.5;
// whirls: light/transmittance of each and ray entry (main); likewise Wilson crossings (two per slot)
mat4 gWhirlLight = mat4(0.0);
vec4 gWhirlIn = vec4(1e9);
mat4 gWilsonLight = mat4(0.0);
vec4 gWilsonIn = vec4(1e9);
// eye-to-step mushroom depth: actual billowing depth — skylight from eye side lost before point
float gTauEye = 0.0;
// near sunward billow depth of mushroom gSunK last traced at ray distance gSunAt (mushSunTau); −1: none yet on this ray
int gSunK = -1;
float gSunAt = 0.0, gSunNear = 0.0;
#ifdef PALL_HERO
#moj_import <incoming:hero.glsl>
#endif

// Airlight along view direction dir (pallAirLightOf, pall.glsl) from the frame's sky and fog colours
vec3 pallAirLight(vec3 dir) {
    return pallAirLightOf(dir, PallAirSky, PallAirFog);
}

// Add matter of opacity 1 − tr and light l (already × opacity) at eye distance t to ray. Air haze to t (pallAir) shows
// 1 − air of the matter as airlight (haze: share of the pixel, pallAirLight at the end), the rest as the
// matter itself; the matter's opacity stays whole, so nothing behind it shows through the haze in front of it. The old
// path let the frame behind (sun, distant world) through the haze's share: the vanilla sun quad shone through a 15 kt cap
// 10 km away at 240 s, cap optical depth 11–130 (release 3.13.0 check)
void passMatter(float t, vec3 l, float tr, inout vec3 light, inout float transmit, inout float haze) {
    float air = pallAir(PallAir, t, gDir.y);
    light += transmit * air * l;
    haze += transmit * (1.0 - air) * (1.0 - tr);
    transmit *= tr;
}

// whirls and Wilson crossings entered before t add to ray light (each time)
void passesBefore(float t, inout vec3 light, inout float transmit, inout float haze) {
    for (int k = 0; k < 4; k++) {
        if (gWhirlIn[k] <= t) {
            passMatter(gWhirlIn[k], gWhirlLight[k].rgb, gWhirlLight[k].a, light, transmit, haze);
            gWhirlIn[k] = 1e9;
        }
        if (gWilsonIn[k] <= t) {
            passMatter(gWilsonIn[k], gWilsonLight[k].rgb, gWilsonLight[k].a, light, transmit, haze);
            gWilsonIn[k] = 1e9;
        }
    }
#ifdef PALL_HERO
    // hero volumes: the tile's heroes composited front to back with their own air (heroSetup), entered with the nearest
    if (gHeroIn <= t) {
        light += transmit * gHeroLight;
        haze += transmit * gHeroHaze;
        transmit *= gHeroTr;
        gHeroIn = 1e9;
    }
#endif
}


// Light of blocks at eye-relative p (pall.glsl: pallBlockLevel, pallLampLight): torches and lamps light the dust around them.
// Minecraft's block light is the same on every face of a block, so as light arriving alike from all around: dust scatters it
// whole (ω'·L; a wall under it shows L), against ½ for the sky's half sphere (PallLight.thin) and ¼ for a beam. Not dimmed by the
// matter between a lamp and the point (as Minecraft's light ignores it): within a lamp's 15 blocks the pall's matter is far
// thinner than one optical depth
vec3 pallLampsAt(vec3 p) {
    if (PallLamps < 0.5) return vec3(0.0);
    return pallLampLight(Sampler11, pallBlockLevel(PallOpen, PallOpenAt, PallOpenWrap, p));
}

// outdoor-air share at p (pall.glsl: pallOpen); terrain beyond window uses first available slot map
float pallOpenHere(vec3 p) {
    if (PallSlot0[1].w > 0.5) return pallOpen(PallOpen, PallOpenAt, PallOpenWrap, Sampler5, PallSlot0, PallGround0, p);
    return pallOpen(PallOpen, PallOpenAt, PallOpenWrap, Sampler6, PallSlot1, PallGround1, p);
}

// Sun above eye-relative pall point p (at its altitude, pallSunBeam) through mushrooms on its ray: shadow map as world
// (fx_pall_composite: shade), from matter above map midpoint (mushShadowFrom); no map while the sun lights no height, no lookup
// in the earth's shadow
vec3 pallSunAt(vec3 p) {
    if (!pallSunUp()) return vec3(0.0);
    vec3 beam = pallSunBeam(pallSunHeight(p));
    if (max(beam.r, max(beam.g, beam.b)) <= 0.0) return beam;
    return beam * mushShadowFrom(Sampler7, Sampler8, mushShadowSun(PallSun.xyz), p, 0.5);
}

void pallLighting(vec3 dir) {
    vec3 sunDir = PallSun.xyz;
    gDir = dir;
    gSun = sunDir;
    gMuS = max(sunDir.y, 0.12);
    gC = dot(dir, sunDir);
    // light path to eye opposes ray: its vertical cosine
    gMv = -dir.y;
    gSootK = vec3(pallK(PALL_SOOT_W.r, PALL_SOOT_G), pallK(PALL_SOOT_W.g, PALL_SOOT_G), pallK(PALL_SOOT_W.b, PALL_SOOT_G));
    gSootSun = 0.25 * hg(PALL_SOOT_G, gC);
    // Brightest frame flame, linear: fires beneath wall, slot storm flames, fires beneath haze (their light color).
    // Point fire is all fires summed: each capped individually (pallFlame), sum capped again — a point surrounded by flame
    // shines at flame brightness, not higher
    vec3 flame = max(pallLinear3(FIRE), max(pallLinear3(PallFire0[3].rgb), pallLinear3(PallFire1[3].rgb)));
    gFlame = max(flame, pallLinear3(PallFireLight / max(PallFireLight.r, 1e-4)));
}

// Shared source light for pall and dust lifted from it into stem base: needed above the former flat top too.
// inflow.xyz is its mushroom base, w lifted dust; ordinary pall uses 0.
vec4 pallSource(vec3 p, float cone, vec4 inflow, out vec3 dustLight) {
    vec3 dir = gDir, sunDir = gSun;
    float muS = gMuS, c = gC, mv = gMv;
    Sample s = emptySample();
    slot(PallSlot0, Sampler5, PallGround0, PallGlow0, PallHot0, p, sunDir, dir, cone, inflow, s);
    slot(PallSlot1, Sampler6, PallGround1, PallGlow1, PallHot1, p, sunDir, dir, cone, inflow, s);
    vec3 f0 = vec3(0.0), f1 = vec3(0.0);
    vec2 around0 = vec2(0.0), around1 = vec2(0.0);
    if (all(greaterThanEqual(p, PallFireMin)) && all(lessThanEqual(p, PallFireMax))) {
        f0 = storm(Sampler3, PallSlot0, PallFire0, p, cone, s.clumps);
        f1 = storm(Sampler4, PallSlot1, PallFire1, p, cone, s.clumps);
        around0 = fireAround(Sampler3, PallSlot0, PallFire0, p, dir, s.sigma);
        around1 = fireAround(Sampler4, PallSlot1, PallFire1, p, dir, s.sigma);
    }
    float soot = f0.x + f1.x;
    float st = s.sigma + soot;
    dustLight = vec3(0.0);
    if (st <= 1e-7 && inflow.w <= 0.0) return vec4(0.0);

    // local material: pall albedo/asymmetry (no pall here but storm smoke — use dust)
    vec3 w = PALL_DUST_W;
    float g = PALL_DUST_G;
    if (s.sigma > 1e-7) {
        w = s.albedo / s.sigma;
        g = s.phase / s.sigma;
    }
    // Above former flat top, slab still sets light for dust lifted by inflow.
    if (st <= 1e-7) {
        vec4 mat = slabMatter(s);
        w = mat.rgb;
        g = mat.a;
    }
    // Diffuse slab light and beams: sun/ball by Beer–Lambert through column above point and billow shadows,
    // Henyey–Greenstein phase (sphere mean 1, beam strength on white wall — hence ¼). Sun above pall first passes mushrooms
    // on its ray (shadow map, as world in fx_pall_composite): dust under cap is shadowed, as is cap-covered stem (mushSunTau)
    vec3 sun = pallSunAt(p);
    vec3 field = scattered(s, g * mv, sun);
    vec3 beams = sun * (0.25 * hg(g, c) * exp(-max(s.tau / muS + s.shadeSun, 0.0)));
    float capI = s.cap.r + s.cap.g + s.cap.b;
    if (capI > 1e-5) {
        float muC = clamp(s.capUp / capI, 0.12, 1.0);
        beams += s.cap * (0.25 * hg(g, clamp(s.capView / capI, -1.0, 1.0)) * exp(-max(s.tau / muC + s.shadeCap, 0.0)));
    }
    // Bottom light — fires beneath haze, storm glow — upward diffuse flux: point scatters toward eye by Eddington
    // ω'·(1/2 + 3/4·g'·μ) (brighter downward toward fire), beneath-point billow shadow as e^(−kτ) of diffuse light;
    // regional glow from side with its own phase (fireAround), half as from a bright half-space
    vec3 kd = vec3(pallK(w.r, g), pallK(w.g, g), pallK(w.b, g));
    vec3 under = (0.5 + 0.75 * g * mv) * exp(-kd * s.shadeDown);
    // storm/regional glow added to display skylight (as particles, fx.vsh), converted to linear by difference,
    // no brighter than flame (pallFlame)
    vec3 glow = vec3(0.0), around = vec3(0.0);
    if (f0.y + f1.y > 0.0) {
        vec3 strongest = f0.y >= f1.y ? PallFire0[3].rgb : PallFire1[3].rgb;
        glow = pallFlame(PallBase, f0.y * PallFire0[3].rgb + f1.y * PallFire1[3].rgb, strongest);
    }
    if (around0.x > 0.0) around += pallFlame(PallBase, 0.5 * around0.x * PallFire0[3].rgb, PallFire0[3].rgb) * exp(-kd * around0.y);
    if (around1.x > 0.0) around += pallFlame(PallBase, 0.5 * around1.x * PallFire1[3].rgb, PallFire1[3].rgb) * exp(-kd * around1.y);
    // point fire sums all fires, capped at flame: fires under dust through slab, bottom glow, fires under haze
    // (s.fire is their light × matter, divide by matter for light), regional glow
    vec3 below = burnt(s, g * mv);
    vec3 fire = min(below + under * (glow + s.fire / max(s.albedo, vec3(1e-7))) + around, gFlame);
    vec3 lamps = pallLampsAt(p);
    dustLight = w * (field + beams + fire + lamps);
    vec3 emit = s.albedo * (field + beams + fire + lamps);
    // firestorm column smoke (soot) in same light and self-shadow: direct light attenuated by column depth toward sun,
    // diffuse as e^(−kτ) of soot (sunward side and billow tops bright, opposite side and bottom dark: volumetric column,
    // not flat gray stripe); fire glow below
    if (soot > 0.0) {
        float self = (f0.z + f1.z) / soot;
        vec3 sootLit = field * exp(-gSootK * self) + sun * (gSootSun * exp(-max(s.tau / muS + s.shadeSun, 0.0) - self))
                + min(below * exp(-gSootK * self) + (0.5 + 0.75 * PALL_SOOT_G * mv) * glow + around, gFlame);
        emit += soot * PALL_SOOT_W * sootLit;
    }
    return vec4(emit, st);
}

void pallStep(float ta, float ds, float grid, inout vec3 light, inout float transmit, inout float haze) {
    passesBefore(ta, light, transmit, haze);
    vec3 p = gDir * ta;
    float cone = max(ta * gPixel, 0.35 * grid);
    float open = pallOpenHere(p);
    if (open <= 0.0) return;
    vec3 dustLight;
    gStep = ds;
    vec4 matter = pallSource(p, cone, vec4(0.0), dustLight);
    gStep = 0.0;
    if (matter.w <= 1e-7) return;
    float tr = exp(-matter.w * open * ds);
    passMatter(ta, matter.rgb * (1.0 - tr) / matter.w, tr, light, transmit, haze);
}

// Mean mushroom m depth from eye-relative p along v over len, four samples (MUSH_AT); parts selects cap, stem, skirt,
// water column
float mushTauOf(Mush m, vec3 p, vec3 v, float len, vec4 parts) {
    // A downward path's four samples end at the plane just under the epicenter's ground: the dust skirt's analytic lower half
    // reaches deeper and is not counted beyond it. Over the whole len (the view ray's beyond, away from a high sun: kilometers)
    // samples under that plane would drop out one by one as the ray tilts: the light of a point stepped in rings around the
    // nadir (a lighter disc in the haze below a viewer minutes after the burst).
    // The stem's column goes on under that plane down to the real ground (mushStemSigma), upright at its base radius (no drift
    // under the base, mushLocal): the path's part there is its chord through that column × the column's noise-free extinction
    // at the chord's middle (its edge share there), continuous as the ray tilts. Samples spread along a kilometres-long path
    // fall outside a column it crosses for hundreds of blocks. Without it a point under the plane (a valley lower than ground
    // zero) takes a path of one block, and its light steps against the stem's over the plane: a lighter band under the horizon
    // from an eye at that height (tools/mushroom_stem_floor_gl.py)
    // (under the base the stem's is mushMean's only stem term, taken directly: a fifth inlined mushMean grew fx_mush_taus on
    // AMD's compiler from 55 to 68 KB)
    float below = 0.0;
    if (v.y < 0.0) {
        float plane = (p.y - m.base.y + 0.02 * m.capBot) / -v.y, from = max(plane, 0.0);
        if (parts.y > 0.0 && m.stemTau > 0.0 && len > from) {
            vec2 c = p.xz + v.xz * from - m.base.xz;
            float r = mushStemAt(m, 0.0), a = dot(v.xz, v.xz), b = dot(c, v.xz), cc = dot(c, c) - r * r;
            vec2 chord = vec2(0.0, cc < 0.0 ? len - from : 0.0);
            if (a > 1e-8) {
                float disc = b * b - a * cc, sq = sqrt(max(disc, 0.0));
                chord = disc > 0.0 ? clamp(vec2(-b - sq, -b + sq) / a, 0.0, len - from) : vec2(0.0);
            }
            vec3 q = mushLocal(m, p + v * (from + 0.5 * (chord.x + chord.y)));
            float rq = mushStemAt(m, q.y), d = mushStemDist(length(q.xz) - rq, q.y, m.stemTop);
            below = mushStemSigma(q.y, m.capBot, m.stemTau, rq) * mushEdge(d, 0.5 * MUSH_STEM_LOBES * rq) * parts.y
                    * max(chord.y - chord.x, 0.0);
        }
        len = min(len, max(plane, 1.0));
    }
    float tau = 0.0;
    for (int i = 0; i < 4; i++) {
        tau += dot(mushMean(m, mushLocal(m, p + v * (len * MUSH_AT[i]))), parts) * MUSH_PART[i];
    }
    return tau * len + below;
}

float mushTau(Mush m, vec3 p, vec3 v, float len) {
    return mushTauOf(m, p, v, len, vec4(1.0));
}

// Mean mushroom m depths at body q, eye-relative p: block 0 up to bounds top, down to ground, away from eye along the view
// ray through p (at every ray step p lies on its pixel ray, so that ray is p's own direction), sunward from past the near
// billow layer (mushSunTau); block 1 away from sun, toward the ball (stem, skirt, water column only) and away from it.
// Smooth fields of position alone: fx_mush_taus bakes them once a frame (mushTauGrid) for every ray step to read
vec4 mushTausAt(Mush m, vec3 p, vec3 q, int block) {
    float across = 2.0 * m.boundR;
    if (block == 0) {
        float sun = 0.0;
        if (pallSunUp()) sun = mushTau(m, p + gSun * (0.75 * m.capTile), gSun, across);
        return vec4(mushTau(m, p, vec3(0.0, 1.0, 0.0), max(m.boundTop - q.y, 1.0)), mushTau(m, p, vec3(0.0, -1.0, 0.0), max(q.y, 1.0)),
                mushTau(m, p, p / max(length(p), 1e-3), across), sun);
    }
    vec4 r = vec4(0.0);
    if (pallSunUp()) r.x = mushTau(m, p, -gSun, across);
    if (m.capSigma > 0.0) {
        // toward cap center in world axes: height-dependent wind drift (mushLocal) means mushroom body axes are not world axes
        vec3 c = vec3(0.0, m.capY, 0.0) - q;
        c.xz += m.drift * (mushShare(m.capY, m.endTop) - mushShare(q.y, m.endTop));
        float dc = length(c);
        vec3 v = c / max(dc, 1e-3);
        r.y = mushTauOf(m, p, v, max(dc - m.capR, 0.0), vec4(0.0, 1.0, 1.0, 1.0));
        r.z = mushTau(m, p, -v, across);
    }
    return r;
}

// Mean depth grid of mushroom m (fx_mush_taus, PallPass): cell coordinates of body point q, x and z across its bounds
// cylinder, y from 5 % of its height under ground zero's ground to its top. A point deeper (the stem on lower ground) takes
// the bottom layer: the stem there is upright and even, so its light depths change little with height
vec3 mushTauCell(Mush m, vec3 q) {
    float lo = -0.05 * m.boundTop;
    vec3 u = vec3(0.5 * (q.x / m.boundR + 1.0), (q.y - lo) / (m.boundTop - lo), 0.5 * (q.z / m.boundR + 1.0));
    return clamp(u, 0.0, 1.0) * float(MUSH_TAU_N - 1);
}

// Body point of grid cell c (mushTauCell inverted)
vec3 mushTauPoint(Mush m, vec3 c) {
    float lo = -0.05 * m.boundTop;
    vec3 u = c / float(MUSH_TAU_N - 1);
    return vec3((2.0 * u.x - 1.0) * m.boundR, lo + u.y * (m.boundTop - lo), (2.0 * u.z - 1.0) * m.boundR);
}

// Mean depths of mushroom k at body q, eye-relative p (mushTausAt): from this frame's grid, trilinear (bilinear in each of the
// two nearest height layers, never across a layer's edge into the next); without a grid, computed here
vec4 mushTauGrid(int k, Mush m, vec3 p, vec3 q, int block) {
    if (PallTauReady == 0) return mushTausAt(m, p, q, block);
    vec3 c = mushTauCell(m, q);
    float layer = min(floor(c.y), float(MUSH_TAU_N - 2));
    vec2 size = vec2(textureSize(Sampler10, 0));
    vec2 uv = vec2(layer * float(MUSH_TAU_N) + c.x + 0.5, float((2 * k + block) * MUSH_TAU_N) + c.z + 0.5) / size;
    return mix(texture(Sampler10, uv), texture(Sampler10, uv + vec2(float(MUSH_TAU_N) / size.x, 0.0)), c.y - layer);
}

// Billow edge offset at c (from mushroom part center, blocks), fraction of amplitude, to ±0.68: noise channel ch
// (VolumeNoise: R Perlin–Worley patches, B Worley domes), coarse billows at quarter tile, finer within, then four times
// finer while resolved (cone smallest resolved size); k is tile offset, unique pattern per part/mushroom
// billow channels: domes for cap, skirt, water crown (turbulent cloud, spray); patches for stem/column wall stretched
// into rising streams (height-stretched domes on thin stem would make a cell grid)
const vec3 MUSH_DOMES = vec3(0.0, 0.0, 1.0);
const vec3 MUSH_STREAKS = vec3(1.0, 0.0, 0.0);

float mushLobes(vec3 c, float tile, float cone, float k, vec3 ch) {
    vec3 u = c / tile + vec3(0.37, 0.11, 0.73) * k;
    float n = dot(texture(PallNoise, u).rgb, ch);
    float fine = 1.0 - smoothstep(0.5, 1.0, cone * 16.0 / tile);
    float f = 0.5;
    if (fine > 0.0) f = dot(textureLod(PallNoise, u * 4.0 + vec3(0.53, 0.29, 0.17), 0.0).rgb, ch);
    return (n - 0.5) + 0.35 * fine * (f - 0.5);
}

// New inflow dust retains carpet billow scale (256 m per whole tile), not the whole stem's stretched streams.
// Same carpetUv moves nearby carpet. Stem below keeps its old pattern, unmapped.
float mushInflowLobes(Mush m, vec3 q, float cone) {
    mat4 S = PallSlot0;
    if (length(m.base.xz - PallSlot1[0].xy) < 1.0 && PallSlot1[1].w > 0.5) S = PallSlot1;
    if (S[1].w < 0.5 || length(m.base.xz - S[0].xy) > 1.0) {
        return mushLobes(vec3(q.x, 0.5 * (q.y - m.stemRise), q.z), m.stemTile, max(cone, m.stemTile), 4.0, MUSH_STREAKS);
    }
    vec3 p = m.base + q;
    p.xz += m.drift * mushShare(q.y, m.endTop);
    vec3 a, b;
    float blend;
    carpetUv(S, p, warpAt(S, p), carpetFlow(m, S, p), a, b, blend);
    float n = mix(texture(PallNoise, b).r, texture(PallNoise, a).r, blend);
    float fine = 1.0 - smoothstep(0.5, 1.0, cone * 32.0 / max(S[3].y, 1.0));
    float detail = 0.5;
    if (fine > 0.0) detail = mix(textureLod(PallNoise, b * 4.0 + vec3(0.53, 0.29, 0.17), 0.0).r,
            textureLod(PallNoise, a * 4.0 + vec3(0.53, 0.29, 0.17), 0.0).r, blend);
    return n - 0.5 + 0.35 * fine * (detail - 0.5);
}

// Layer j billows of mushroom m cap pattern at body q and churn time, sunk into cap by MUSH_SINK × (1 − layer share):
// pattern rotates by section overturning since layer birth (roll — turnover share while ball rolls into ring),
// unique per layer lifetime
float mushCapLayer(Mush m, vec3 q, float cone, float k, float churn, float roll, float j) {
    float age = mushLayerAge(churn, j);
    vec3 c = mushFlow(m, q, age * MUSH_CYCLE * roll);
    vec3 shift = m.capTile * fract(mushLayerSeed(churn, j) * vec3(0.618034, 0.414214, 0.732051));
    return mushLobes(c + shift, m.capTile, cone, k, MUSH_DOMES) - MUSH_SINK * (1.0 - mushLayerWeight(age));
}

// Mushroom m cap billows at body q: material circulates around ring axis (Turner vortex: up inside, outward over top,
// down outside) at top-rise speed; billows follow (mushFlow). Turbulence lives/dies within: two pattern layers half a
// lifetime apart (Neyret 2003), each rotates from birth, sinks into cap near death, next pattern rises from it; edge is
// the higher layer corrected for mean (mushRise). Cap patches have local clocks (mushPhase). Before full ring roll-up
// (roll < 1), circulation scales by it. Weak layer cannot surface if strong layer exceeds its highest billow: skip it
float mushCapLobes(Mush m, vec3 q, float cone, float k) {
    float roll = clamp(m.ringR / max(MUSH_RING * m.capR, 1.0), 0.0, 1.0);
    float churn = m.churn + MUSH_CYCLE * mushPhase(m, q, k);
    float strong = mushLayerWeight(mushLayerAge(churn, 0.0)) >= 0.5 ? 0.0 : 1.0;
    float w = mushLayerWeight(mushLayerAge(churn, strong));
    float best = mushCapLayer(m, q, cone, k, churn, roll, strong);
    if (best < MUSH_LOBES_TOP - MUSH_SINK * w) best = max(best, mushCapLayer(m, q, cone, k, churn, roll, 1.0 - strong));
    return best + mushRise(1.0 - w);
}

// Extinction of mushroom m cap, stem, skirt, water column at body q with billows, 1/block; lobes cap edge offset as
// amplitude fraction; depth under mean cap edge in cap units (0 at edge); near distance to nearest billowing part edge,
// blocks (estimate: billows no steeper than their tile, ray step half tile; a part beyond its billow reach uses distance
// to that reach: otherwise mushGap's edge step would count as empty and skip outer billows along crown/cap ring).
// Cap, skirt, crown use round domes (same block offset in every direction); stem/column wall use rising streams
// (noise stretched vertically twofold)
vec4 mushDense(Mush m, vec3 q, float cone, float k, out float lobes, out float depth, out float near, out float carried) {
    lobes = 0.0;
    depth = 0.0;
    carried = 0.0;
    near = 1e9;
    vec4 sigma = vec4(0.0);
    vec4 d = mushDist(m, q);
    float uc = mushCapUnit(m);
    if (m.capSigma > 0.0 && d.x < MUSH_CAP_REACH * uc) {
        // below deepest billow hollow cap is entirely dense: no billows needed (every sunward-ray step from shadow)
        if (d.x + (MUSH_LOBES_DEEP * MUSH_CAP_LOBES * m.billows + MUSH_CAP_EDGE) * uc > 0.0) lobes = mushCapLobes(m, q, cone, k);
        float shifted = d.x - MUSH_CAP_LOBES * m.billows * uc * lobes;
        sigma.x = m.capSigma * mushEdge(shifted, MUSH_CAP_EDGE * uc);
        near = shifted - MUSH_CAP_EDGE * uc;
        depth = clamp(-d.x / max(uc, 1.0), 0.0, 1.0);
    } else if (m.capSigma > 0.0) {
        near = d.x - MUSH_CAP_REACH * uc;
    }
    if (m.stemTau > 0.0) {
        float r = mushStemAt(m, q.y), rho = length(q.xz), reach = MUSH_STEM_REACH * r;
        float stem = mushStemSigma(q.y, m.capBot, m.stemTau, r);
        if (stem > 0.0 && d.y < reach) {
            float l = mushLobes(vec3(q.x, 0.5 * (q.y - m.stemRise), q.z), m.stemTile, max(cone, m.stemTile), k + 4.0, MUSH_STREAKS);
            float shifted = d.y - MUSH_STEM_LOBES * r * l;
            sigma.y = stem * mushEdge(shifted, MUSH_STEM_EDGE * r);
            near = min(near, shifted - MUSH_STEM_EDGE * r);
        } else if (stem > 0.0) {
            near = min(near, d.y - reach);
        }
        float band = mushFootBandAt(m, q.y);
        if (band > 0.0 && q.y >= 0.0) {
            float df = rho - r - band, foot = mushFootSigma(m, q.y);
            if (foot > 0.0 && df < reach) {
                float l = mushInflowLobes(m, q, cone), join = mushFootNarrow(q.y, m.footTop, m.footMerge);
                if (join < 1.0) l = mix(mushLobes(vec3(q.x, 0.5 * (q.y - m.stemRise), q.z), m.stemTile, max(cone, m.stemTile), k + 4.0, MUSH_STREAKS), l, join);
                float shifted = df - MUSH_STEM_LOBES * r * l;
                carried = foot * mushFootWall(rho, r) * mushEdge(shifted, MUSH_STEM_EDGE * r);
                sigma.y = max(sigma.y, carried);
                near = min(near, shifted - MUSH_STEM_EDGE * r);
            } else if (foot > 0.0) {
                near = min(near, df - reach);
            }
        }
    }
    float uk = mushSkirtUnit(m);
    if (m.skirtSigma > 0.0 && d.z < MUSH_SKIRT_REACH * uk) {
        float l = mushLobes(q, max(2.0 * m.skirtH, 1.0), cone, k + 8.0, MUSH_DOMES);
        float shifted = d.z - MUSH_SKIRT_LOBES * uk * l;
        sigma.z = m.skirtSigma * mushEdge(shifted, MUSH_SKIRT_EDGE * uk);
        near = min(near, shifted - MUSH_SKIRT_EDGE * uk);
    } else if (m.skirtSigma > 0.0) {
        near = min(near, d.z - MUSH_SKIRT_REACH * uk);
    }
    float uw = mushColumnUnit(m);
    if (m.colSigma > 0.0 && d.w < MUSH_COLUMN_REACH * uw) {
        // wall water streams: patches stretched vertically twofold, moving with water (up while growing, down while falling);
        // no fine detail, stretched by rise; crown uses stopped-stream spray domes
        float crown = smoothstep(m.colTop - m.crownH, m.colTop, q.y), l = 0.0;
        if (crown < 1.0) l = mushLobes(vec3(q.x, 0.5 * (q.y - m.colRise), q.z), m.colTile, max(cone, m.colTile), k + 12.0, MUSH_STREAKS);
        if (crown > 0.0) l = mix(l, mushLobes(vec3(q.x, q.y - m.colTop, q.z), m.colTile, cone, k + 12.0, MUSH_DOMES), crown);
        float shifted = d.w - MUSH_COLUMN_LOBES * uw * l;
        sigma.w = m.colSigma * mushEdge(shifted, MUSH_COLUMN_EDGE * uw);
        near = min(near, shifted - MUSH_COLUMN_EDGE * uw);
    } else if (m.colSigma > 0.0) {
        near = min(near, d.w - MUSH_COLUMN_REACH * uw);
    }
    return sigma;
}

// Mushroom m sunward depth from eye-relative p. Nearby 0.75 billow tile uses actual billows, five segments each twice
// as long, frame-jittered sample within each (sunlit billow side and neighbor shadow give “cauliflower” cap); farther,
// mean field: billows average to it beyond the billow layer. Mean field from point would cover even sunlit billows with
// soft-edge depth along the surface (tens of optical depths sideways to sun)
float mushSunTau(int mk, Mush m, vec3 p, float k, float far) {
    float reach = 0.75 * m.capTile, len = reach / 31.0, t = 0.0, tau = 0.0;
    // the billow layer is resolved to its first segment: a ray step nearer than that to the last point it was traced from
    // (same mushroom) has the same sunward billows, so a ray traces them once per segment length, not once per step
    float along = dot(p, gDir);
    if (mk == gSunK && abs(along - gSunAt) < len) return gSunNear + far;
    for (int i = 0; i < 5; i++) {
        float lobes, depth, near, carried;
        tau += dot(mushDense(m, mushLocal(m, p + gSun * (t + gJitter * len)), len, k, lobes, depth, near, carried), vec4(1.0)) * len;
        t += len;
        len *= 2.0;
    }
    gSunK = mk;
    gSunAt = along;
    gSunNear = tau;
    // beyond the billow layer: mean field from the reach on (mushTausAt)
    return tau + far;
}

// Mushroom m ball surface pattern at body q (NukeBallSurface): local temperature excess relative to mean, by direction
// from cap center (height-dependent drift in mushLocal), frame m.ballFrame; before front breakaway pattern emerges by
// mushBallContrast, using first frame
float mushBallPattern(Mush m, vec3 q) {
    vec3 n = vec3(q.x, q.y - m.capY, q.z);
    if (dot(n, n) < 1e-6) return 1.0;
    float frames = float(textureSize(PallBall, 0).z);
    float f = max(m.ballFrame, 0.0);
    float p = texture(PallBall, vec3(mushOctU(n.x, n.y, n.z), mushOctV(n.x, n.y, n.z), (f + 0.5) / frames)).r * BALL_P_MAX;
    return mix(1.0, p, mushBallContrast(m.ballFrame));
}

// Each height block stores radii in rows, azimuth across X (last column repeats first).
// Two bilinear samples give trilinear light without azimuth seam or mixing adjacent heights/mushrooms.
vec3 mushFootLight(int k, Mush m, vec3 q) {
    float r = mushStemAt(m, q.y), band = mushFootBandAt(m, q.y);
    float radius = clamp((length(q.xz) - 0.6 * r) / max((0.4 + MUSH_STEM_REACH) * r + band, 1.0), 0.0, 1.0);
    float az = fract(atan(q.z, q.x) / 6.28318530718 + 1.0);
    float h = clamp(q.y / max(m.footMerge, 1e-6), 0.0, 1.0) * float(FOOT_LIGHT_H - 1);
    float hi = min(floor(h), float(FOOT_LIGHT_H - 2));
    float rows = float(FOOT_LIGHT_H * FOOT_LIGHT_R * MUSHROOMS);
    vec2 uv = vec2((az * float(FOOT_LIGHT_AZ) + 0.5) / float(FOOT_LIGHT_AZ + 1),
            (float(k * FOOT_LIGHT_H * FOOT_LIGHT_R) + hi * float(FOOT_LIGHT_R) + radius * float(FOOT_LIGHT_R - 1) + 0.5) / rows);
    return mix(texture(Sampler9, uv).rgb, texture(Sampler9, uv + vec2(0.0, float(FOOT_LIGHT_R) / rows)).rgb, h - hi);
}

// Mushroom k at eye-relative p and local q: extinction (w, 1/block), eye-scattered light per path unit
// (rgb, Σ extinction × source function); own emission separate (end of main): hot unchanged (previous path), glow
// ball-exposed (film curve), film its luminance × curve share (mushFilmShareLit). cone smallest resolved size
vec4 mushAt(int k, Mush m, vec3 p, vec3 q, float cone, out float near, out vec3 hot, out vec3 glow, out float film) {
    hot = vec3(0.0);
    glow = vec3(0.0);
    film = 0.0;
    float lobes, depth, carried;
    float kk = float(k) * 13.0;
    vec4 sig = mushDense(m, q, cone, kk, lobes, depth, near, carried);
    float st = dot(sig, vec4(1.0));
    if (st <= 1e-7) return vec4(0.0);
    float fromCarpet = 0.0;
    // Carpet light only from its own active field and in base ray interval. Other mushrooms use stem light.
    if (PallFootReady > 0 && (k == gFoot0 || k == gFoot1)) fromCarpet = mushFootLightShare(q.y, m.footTop, m.footMerge, min(carried, sig.y), st);
    vec3 carpetLight = vec3(0.0);
    if (fromCarpet > 0.0) carpetLight = mushFootLight(k, m, q);
    if (fromCarpet >= 1.0) return vec4(st * carpetLight, st);
    vec3 w = (sig.x * m.capMat.rgb + sig.y * m.stemMat.rgb + sig.z * m.skirtMat.rgb + sig.w * m.colMat.rgb) / st;
    float g = (sig.x * m.capMat.a + sig.y * m.stemMat.a + sig.z * m.skirtMat.a + sig.w * m.colMat.a) / st;
    vec3 kd = vec3(pallK(w.r, g), pallK(w.g, g), pallK(w.b, g));
    // mean depth: up to bounds top, down to ground, toward/away from eye; daytime also toward/away from sun (mushTauGrid)
    vec4 taus = mushTauGrid(k, m, p, q, 0);
    float up = taus.x, down = taus.y;
    float lowShare = (sig.y + sig.z + sig.w) / st;
    vec4 more = vec4(0.0);
    if (pallSunUp() || (lowShare > 0.0 && m.capSigma > 0.0)) more = mushTauGrid(k, m, p, q, 1);
    // toward eye, depth traveled by ray (with billows: a hollow point is eye-exposed; mean field would block it with
    // nonexistent foreground billows); away from eye, mean field
    float toEye = gTauEye, beyond = taus.z;
    // within two cells of the eye the cells' own view directions fan out (up, sideways, behind): this ray's own direction there
    float diag = length(vec3(2.0 * m.boundR, 1.05 * m.boundTop, 2.0 * m.boundR)) / float(MUSH_TAU_N - 1);
    if (PallTauReady != 0 && dot(p, p) < 4.0 * diag * diag) beyond = mushTau(m, p, gDir, 2.0 * m.boundR);
    vec3 light = vec3(0.0);
    // emission escape depth: shortest optical depth
    float escape = min(min(up, down), toEye);
    // sun at the point's altitude (pallSunBeam): the cap kilometres up keeps it after the ground has lost it. The sun-axis depths
    // enter the escape of the matter's own emission by the share of the overhead beam that reaches the point (MUSH_SUN_ESCAPE:
    // full in daylight, none in the earth's shadow): continuous in place and time, no step at the frame's sun gate or at
    // the earth's shadow (an on/off cut changes the hot cloud's emission by a third)
    vec3 beam = pallSunUp() ? pallSunBeam(pallSunHeight(p)) : vec3(0.0);
    float sunShare = clamp(dot(beam, LUMA) / max(MUSH_SUN_ESCAPE * dot(PallSunTop.rgb, LUMA), 1e-6), 0.0, 1.0);
    if (sunShare > 0.0) {
        float toSun = mushSunTau(k, m, p, kk, taus.w), away = more.x;
        escape = mix(escape, min(escape, min(toSun, away)), sunShare);
        // sun beam along slab through point on sun axis (cosine 1): its diffuse light and direct beam
        float cs = g * dot(-gDir, gSun);
        light += vec3(pallDiffuse(w.r, g, toSun, toSun + away, 0.0, 1.0, beam.r, 1.0, 0.0, 0.0, 0.0, cs),
                pallDiffuse(w.g, g, toSun, toSun + away, 0.0, 1.0, beam.g, 1.0, 0.0, 0.0, 0.0, cs),
                pallDiffuse(w.b, g, toSun, toSun + away, 0.0, 1.0, beam.b, 1.0, 0.0, 0.0, 0.0, cs));
        light += beam * (0.25 * hg(g, gC) * exp(-toSun));
    }
    // Ball/cap light on stem, skirt, water column (MushroomModel.light): Lambertian sphere of cap radius, black-body
    // radiance at visible exterior temperature (core excess × edge share), L·R²/d², beam from cap center like sun, with
    // stem/skirt/column depth on path (to ball, beyond it emitting surface). Cap itself does not receive it: its light is
    // its own emission (below)
    if (lowShare > 0.0 && m.capSigma > 0.0) {
        // toward cap center in world axes: height-dependent wind drift (mushLocal) means mushroom body axes are not world axes
        vec3 c = vec3(0.0, m.capY, 0.0) - q;
        c.xz += m.drift * (mushShare(m.capY, m.endTop) - mushShare(q.y, m.endTop));
        float d2 = dot(c, c), r2 = m.capR * m.capR;
        vec3 ball = mushBlackBody(Sampler7, m.tAmb + m.dT * m.edge) * (PallExposure * r2 / max(d2, r2));
        if (dot(ball, LUMA) > 1e-4 * dot(PallSkyLight, LUMA)) {
            float dc = sqrt(d2);
            vec3 v = c / max(dc, 1e-3);
            float toBall = more.y, away = more.z;
            float cb = g * dot(-gDir, v);
            vec3 lit = vec3(pallDiffuse(w.r, g, toBall, toBall + away, 0.0, 1.0, ball.r, 1.0, 0.0, 0.0, 0.0, cb),
                    pallDiffuse(w.g, g, toBall, toBall + away, 0.0, 1.0, ball.g, 1.0, 0.0, 0.0, 0.0, cb),
                    pallDiffuse(w.b, g, toBall, toBall + away, 0.0, 1.0, ball.b, 1.0, 0.0, 0.0, 0.0, cb));
            light += lowShare * (max(lit, vec3(0.0)) + ball * (0.25 * hg(g, dot(gDir, v)) * exp(-toBall)));
        }
    }
    // Diffuse sky/ground light. Mushroom is a body, not slab: sky lights a side point from side, not through whole cap
    // above it. Two slabs through point: vertical (sky above, and cap emission below cap; mushroom-shadowed ground-reflected
    // sun and fires below), and view ray (horizon sky from both sides: half sky plus ground light). Point uses brighter
    // contribution: a longer path does not reduce light arriving by the shortest.
    // Sky seen from a cap-billow hollow through a gap (depth h beneath billow tops, neighbors half-billow c away:
    // illuminance share c/√(c² + h²)); rest blocked by neighboring walls, lit by reflection: diffuse-walled cavity light
    // is gap share / (1 − R∞·(1 − share)), R∞ thick-layer material reflectance (mushWallR: two streams, 0 for pure absorption —
    // ball before droplets — to 1). Without it, cap shadow side is flat fill: peaks and hollows see the same sky
    float hc = MUSH_CAP_LOBES * m.billows * mushCapUnit(m) * max(0.68 - lobes, 0.0), cc = 0.125 * m.capTile;
    float slot = cc / sqrt(hc * hc + cc * cc);
    vec3 rinf = vec3(mushWallR(w.r, g), mushWallR(w.g, g), mushWallR(w.b, g));
    vec3 open = mix(vec3(1.0), slot / (1.0 - rinf * (1.0 - slot)), sig.x / st);
    vec3 sky = PallSkyLight * open;
    // ground beneath mushroom is dust-layer top at stem base (MushroomField.groundUnder), not bare ground: stem stands on it
    vec3 floorR = texelFetch(Sampler7, ivec2(MUSH_SHADOW_TOP, k), 0).yzw;
    vec3 land = PallSunLight * floorR * max(PallSun.y, 0.0);
    vec3 bottom = land * exp(-min((up + down) / gMuS, 30.0));
    // fires below as storm glow beneath pall (storm): ground light (m.fire, display); aloft, visible fire-disk share
    // (R²/(R² + h²), as pall light from full ~2h-wide area) and storm smoke beneath point (all above its top): absent over
    // water and by day; burning city colors stem base at night, barely the cap kilometers above
    if (m.fire.r > 0.0) {
        float h = max(q.y, 0.0), hs = min(h, m.fireTop), r2 = m.fireR * m.fireR;
        float through = 0.75 * exp(-hs / (0.2 * m.fireTop)) + 0.25 * exp(-hs / m.fireTop);
        bottom += pallFlame(PallBase, m.fire * (through * r2 / max(r2 + h * h, 1.0)), m.fire / m.fire.r);
    }
    float cv = g * gMv;
    vec3 vertical = vec3(pallDiffuse(w.r, g, up, up + down, floorR.r, 1.0, 0.0, 1.0, 0.0, sky.r, bottom.r, cv),
            pallDiffuse(w.g, g, up, up + down, floorR.g, 1.0, 0.0, 1.0, 0.0, sky.g, bottom.g, cv),
            pallDiffuse(w.b, g, up, up + down, floorR.b, 1.0, 0.0, 1.0, 0.0, sky.b, bottom.b, cv));
    vec3 side = 0.5 * open * (PallSkyLight + floorR * PallSkyLight + land);
    vec3 sideways = vec3(pallDiffuse(w.r, g, toEye, toEye + beyond, 0.0, 1.0, 0.0, 1.0, 0.0, side.r, side.r, g),
            pallDiffuse(w.g, g, toEye, toEye + beyond, 0.0, 1.0, 0.0, 1.0, 0.0, side.g, side.g, g),
            pallDiffuse(w.b, g, toEye, toEye + beyond, 0.0, 1.0, 0.0, 1.0, 0.0, side.b, side.b, g));
    light += max(max(vertical, sideways), vec3(0.0));
    // emission: core temperature excess share — all for ball (nearly isothermal); rolled ring cap hotter toward core
    // (edge mixed with entrained air, m.edge of excess; billow tongues ± MUSH_SKIN of it); stem hot only near cap (ring
    // draws dusty air from below); skirt and water column cold
    float hw = clamp(q.y / max(m.capBot, 1.0), 0.0, 1.0);
    float skin = m.edge * (1.0 + MUSH_SKIN * lobes);
    // ball edge excess uses surface pattern (baked bubble, NukeBallSurface): hotter/colder than mean;
    // billow tongues are its ring share
    if (m.ballShare > 0.0 && sig.x > 0.0) skin = m.edge * mix(1.0 + MUSH_SKIN * lobes, mushBallPattern(m, q), m.ballShare);
    skin += (1.0 - m.edge) * smoothstep(0.0, 1.0, depth);
    float heat = (sig.x * skin + sig.y * 0.6 * hw * hw) / st;
    vec3 bb = mushBlackBody(Sampler7, m.tAmb + m.dT * heat) * PallExposure;
    // emission source function: black-body radiance at depth (internal scattering replenishes it); at edge, share ω'
    // escapes unreplaced (two streams: deficit decays inward as e^(−kτ))
    vec3 thermal = bb * (1.0 - w * 0.6 * exp(-kd * escape));
    vec3 source = w * light;
    if (fromCarpet > 0.0) source = mix(source, carpetLight, fromCarpet);
    hot = st * thermal * (1.0 - fromCarpet);
    // Ball exposure uses visible surface (cap edge temperature), as seen through air to point: a ball hundreds/thousands
    // of whites clipped to a flat disk; this preserves surface temperature pattern
    float key = dot(mushBlackBody(Sampler7, m.tAmb + m.dT * m.edge), LUMA) * PallBodyExposure * pallAir(PallAir, length(p), gDir.y);
    glow = hot * (PallBodyExposure / max(PallExposure, 1e-9)) * mushBallGain(key, PallBodyExposure);
    // Film curve while ball remains a ball (ring share) or its surface is still bright (mushFilmShareLit); rolled dim cap
    // uses previous path with pall: per-channel curve whitened orange interior at night and changed it through haze (review 441)
    float roll = clamp(m.ringR / max(MUSH_RING * m.capR, 1.0), 0.0, 1.0);
    film = dot(hot, LUMA) * mushFilmShareLit(roll, key / max(PallBodyExposure, 1e-9));
    return vec4(st * source, st);
}

// Mushroom step at ray t: extinction (w), scattered light per path unit (rgb); emission in heat (unchanged), glow
// (ball-exposed), film (luminance × curve share); gap is distance to matter (0 — here)
vec4 mushStep(float t, float cone, out float gap, out vec3 heat, out vec3 glow, out float film) {
    vec4 sum = vec4(0.0);
    heat = vec3(0.0);
    glow = vec3(0.0);
    film = 0.0;
    gap = 1e9;
    vec3 p = gDir * t;
    // mushroom matter is outdoor air, as the pall's and the smoke's (pallOpen): the stem stands on the real ground under it and
    // reaches no cave, bunker or rock below it (sky light 0), and cells under the ground skip its field. Read once per step, at
    // the first mushroom whose matter is near
    float open = -1.0;
    for (int k = 0; k < gMushes; k++) {
        vec2 span = gMushSpan[k];
        if (span.y <= span.x || t > span.y) continue;
        if (t < span.x) {
            // step to mushroom bounds
            gap = min(gap, span.x - t);
            continue;
        }
        Mush m = mushLoad(Sampler7, k);
        vec3 q = mushLocal(m, p);
        float g = mushGap(m, q);
        if (g > 0.0) {
            gap = min(gap, g);
            continue;
        }
        if (open < 0.0) open = pallOpenHere(p);
        if (open <= 0.0) {
            gap = 0.0;
            break;
        }
        // at edge without matter, step toward billowing edge (half estimate); otherwise ray would cross billow band in
        // pixel-sized steps and exhaust steps at the edge
        float near, partFilm;
        vec3 partHeat, partGlow;
        vec4 r = mushAt(k, m, p, q, cone, near, partHeat, partGlow, partFilm);
        gap = min(gap, r.w > 1e-7 ? 0.0 : 0.5 * max(near, 0.0));
        sum += r * open;
        heat += partHeat * open;
        glow += partGlow * open;
        film += partFilm * open;
    }
    return sum;
}

// Mushrooms on the eye ray dir (scene: world distance along it, 1e9 none): each one's ray interval (gMushSpan, gMushes) and
// the carpet field interval (gFoot*); returns the combined interval of matter (empty: x > y)
vec2 mushSetup(vec3 dir, float scene) {
    float m0 = 1e9, m1 = -1.0;
    gFoot0 = -1;
    gFoot1 = -1;
    gFootSpan0 = gFootSpan1 = vec2(1.0, 0.0);
    gMushes = 0;
    for (int k = 0; k < PALL_BODIES; k++) {
        if (!mushOn(Sampler7, k)) break;
        Mush body = mushLoad(Sampler7, k);
        vec2 sp = mushSpan(body, dir);
        sp.y = min(sp.y, scene);
        // no world and no terrain map (pall off or gone): the ground under the mushroom is no lower than its base; its bounds
        // reach far below the base (the stem stands on lower ground, mushStemSigma), and a downward ray would march under the
        // ground
        if (scene >= 1e8 && dir.y < 0.0) sp.y = min(sp.y, body.base.y / dir.y);
        gMushSpan[k] = sp;
        gMushes += 1;
        if (body.footShare > 0.0 && body.footMerge > 0.0) {
            Mush foot = body;
            foot.boundR = foot.stemR + foot.stemFlare + 2.0 * foot.footTop + length(foot.drift);
            foot.boundTop = foot.footMerge;
            vec2 fs = mushSpan(foot, dir);
            fs.y = min(fs.y, scene);
            if (scene >= 1e8 && dir.y < 0.0) fs.y = min(fs.y, foot.base.y / dir.y);
            if (fs.y > fs.x) {
                if (length(foot.base.xz - PallSlot0[0].xy) < 1.0) { gFoot0 = k; gFootSpan0 = fs; }
                if (length(foot.base.xz - PallSlot1[0].xy) < 1.0) { gFoot1 = k; gFootSpan1 = fs; }
            }
        }
        if (sp.y <= sp.x) continue;
        m0 = min(m0, sp.x);
        m1 = max(m1, sp.y);
    }
#ifdef PALL_SINGLE
    // This draw has precisely one active row, even on rays that miss its bounds.
    gMushes = 1;
#endif
    return vec2(m0, m1);
}

// Mean mushroom optical depth from the eye to distance t along dir (mushTau over each mushroom's interval before t): the depth
// a ray marched from the eye would have gathered there (gTauEye), for points reached without marching from the eye
float mushEyeTau(vec3 dir, float t) {
    float tau = 0.0;
    for (int k = 0; k < gMushes; k++) {
        vec2 sp = gMushSpan[k];
        if (sp.y <= sp.x || sp.x >= t) continue;
        float b = min(sp.y, t);
        tau += mushTau(mushLoad(Sampler7, k), dir * b, -dir, b - sp.x);
    }
    return tau;
}

// Whirls on ray dir before the world at distance scene: spans (gWhirlSpan, entry ≥ exit: miss) and the local light of each,
// taken once at the span's middle (lit: pall diffuse and sun through pall above it; fire: fire glow below), for the ray (whirl)
// and the near volume's cells on it (whirlCell) alike; a cell (at ≥ 0) lights only the whirls it lies in. Needs pallLighting(dir)
vec2 gWhirlSpan[4] = vec2[4](vec2(1e9, 0.0), vec2(1e9, 0.0), vec2(1e9, 0.0), vec2(1e9, 0.0));
mat4 gWhirlLit = mat4(0.0), gWhirlFire = mat4(0.0);

void whirlSetup(vec3 dir, float scene, float at) {
    vec3 sunDir = PallSun.xyz;
    gWhirlLit = mat4(0.0);
    gWhirlFire = mat4(0.0);
    for (int i = 0; i < 4; i++) {
        vec2 sp = whirlSpan(i, dir);
        sp.y = min(sp.y, scene);
        gWhirlSpan[i] = sp;
        if (sp.y <= sp.x || (at >= 0.0 && (at < sp.x || at > sp.y))) continue;
        vec3 mid = dir * (0.5 * (sp.x + sp.y));
        Sample m = emptySample();
        slot(PallSlot0, Sampler5, PallGround0, PallGlow0, PallHot0, mid, sunDir, dir, 1e9, vec4(0.0), m);
        slot(PallSlot1, Sampler6, PallGround1, PallGlow1, PallHot1, mid, sunDir, dir, 1e9, vec4(0.0), m);
        vec3 sun = pallSunAt(mid);
        vec3 lit = scattered(m, PALL_SOOT_G * gMv, sun) + sun * (gSootSun * exp(-m.tau / gMuS));
        float g0 = storm(Sampler3, PallSlot0, PallFire0, mid, 0.0, 1.0).y, g1 = storm(Sampler4, PallSlot1, PallFire1, mid, 0.0, 1.0).y;
        vec3 strongest = g0 >= g1 ? PallFire0[3].rgb : PallFire1[3].rgb;
        vec3 glow = pallFlame(PallBase, g0 * PallFire0[3].rgb + g1 * PallFire1[3].rgb, strongest);
        gWhirlLit[i] = vec4(lit, 0.0);
        gWhirlFire[i] = vec4(burnt(m, PALL_SOOT_G * gMv) + glow, 0.0);
    }
}

// Whirls at eye-relative point q = dir · t (whirlSetup on dir): emission per path block (rgb) and extinction (a), as one
// step of whirl takes them
vec4 whirlCell(vec3 q, float t, vec3 flame) {
    vec4 sum = vec4(0.0);
    for (int i = 0; i < 4; i++) {
        if (t < gWhirlSpan[i].x || t > gWhirlSpan[i].y) continue;
        vec2 w = whirlAt(i, q);
        if (w.x + w.y <= 1e-6) continue;
        float yn = (q.y - PallWhirlPos[i].z) / PallWhirlShape[i].x;
        float heat = 2.0 * PallWhirlLean[i].z * PallWhirlShape[i].y * (1.0 - yn) * (1.0 - yn);
        vec3 sc = SOOT_LINEAR * (gWhirlLit[i].rgb + min(gWhirlFire[i].rgb + pallFlame(PallBase, WHIRL_FIRE * heat, WHIRL_FIRE), flame));
        sum += vec4(sc * w.x + WHIRL_FIRE_LINEAR * w.y, w.x);
    }
    return sum;
}

#if !defined(PALL_FROXEL) && !defined(PALL_FROXEL_SUM)
#ifndef PALL_MUSH_TAUS
#if !defined(PALL_FOOT_CACHE) && !defined(PALL_HERO_LIGHT) && !defined(PALL_HERO_ONLY) && !defined(PALL_HERO_GRID)
void main() {
    // ray-frame pixel of this target pixel: one per n × n block, the block's pixel taken this frame
    vec2 low = floor(gl_FragCoord.xy) * PallInterleave.x + PallInterleave.yz + 0.5;
    ivec2 full = ivec2((floor(low) + 0.5) * PallFrame.z);
    ivec2 size = textureSize(Sampler0, 0);
    float depth = texelFetch(Sampler0, clamp(full, ivec2(0), size - 1), 0).r;
    vec2 ndc = (vec2(full) + 0.5) / vec2(size) * 2.0 - 1.0;
    vec4 farPoint = InvViewProj * vec4(ndc, 1.0, 1.0);
    vec3 dir = normalize(farPoint.xyz / farPoint.w);
    // ray-frame pixel width at distance 1
    vec4 nextPoint = InvViewProj * vec4(ndc + vec2(0.0, 2.0 * PallFrame.z / float(size.y)), 1.0, 1.0);
    gPixel = length(normalize(nextPoint.xyz / nextPoint.w) - dir);
    float axis = max(dot(dir, PallForward), 1e-3);
    float scene = pallScene(depth);
    // where the dust in front has let DUST_SEEN_T through (along the ray)
    float seenT = 1e9;
#ifdef PALL_DUST_SEEN
    if (PallDustSeen > 0.5) {
        float seen = texelFetch(Sampler0, clamp(full, ivec2(0), size - 1), 0).g;
        if (seen < 1e8) seenT = seen / axis;
    }
#endif
    vec2 span = pallBox(dir, PallMin, PallMax);
    float jitter = fract(texelFetch(Sampler2, ivec2(mod(low, 64.0)), 0).r + PallFrame.x * 0.618034);
    gJitter = jitter;
    vec3 eyeMedium = vec3(PallFrame.w, PallEyeTau);
    float clip = dir.y >= 0.0 ? pallClip(eyeMedium.x, eyeMedium.y, dir.y) : pallClip(eyeMedium.x, eyeMedium.z, -dir.y);
    // and no closer than half a billow tile: clipping uses mean depth, but eye may lie in a gap (noise cell quarter tile).
    // In dense dust (meters of visibility), a ray clipped inside a gap never reached its walls, leaving sky visible through
    // tens of optical depths
    clip = max(clip, 0.5 * max(max(PallSlot0[3].y, 0.0) * step(0.5, PallSlot0[1].w), max(PallSlot1[3].y, 0.0) * step(0.5, PallSlot1[1].w)));
    if (scene < 1e8) {
        scene /= axis;
    } else {
        // no world behind pixel (beyond render range, beyond/between Distant Horizons LODs): ray ends on pall terrain (PallGround),
        // not epicenter ground plane — from a lower valley it would go beneath that plane at the eye, leaving no pall below horizon.
        // Searched to the map edge, not only within the pall: the mushroom ray ends there too; cut at the pall's reach, a ray
        // past the edge of the drawn chunks found no ground and marched the mushroom's foot under the terrain
        scene = min(pallFloor(Sampler5, PallSlot0, PallGround0, dir, PallFloorFrom, 1e6, FLOOR_STEPS, jitter),
                pallFloor(Sampler6, PallSlot1, PallGround1, dir, PallFloorFrom, 1e6, FLOOR_STEPS, jitter));
    }
    float t0 = span.x, t1 = min(min(span.y, scene), t0 + clip);
    // the pall nearer than the near volume's far boundary is that volume's (fx_pall_froxel, composited in front of this frame in
    // fx_pall_composite): its rays begin there. Mushrooms, smoke and whirls likewise; the Wilson cloud keeps the whole ray
    float nearT = 0.0;
    if (PallFroxel.z > 0.0) nearT = PallFroxel.z / axis;
    t0 = max(t0, nearT);
    vec3 sunDir = PallSun.xyz;
    pallLighting(dir);
    vec3 whirlFlame = max(gFlame, WHIRL_FIRE_LINEAR);
    vec3 light = vec3(0.0);
    // mushroom emission (mushAt): unchanged (previous path), ball-exposed (film curve), and luminance × curve share
    vec3 heat = vec3(0.0), emitted = vec3(0.0);
    float filmed = 0.0;
    float transmit = 1.0;
    // share of the pixel the air haze shows in place of matter (pallAir): airlight, never the background behind the matter
    float haze = 0.0;
    // whirls: ray interval and light precomputed, added to pall ray when step reaches entry (before world behind pixel)
    gMushes = 0;
    gFoot0 = -1;
    gFoot1 = -1;
    gFootSpan0 = gFootSpan1 = vec2(1.0, 0.0);
    gWhirlLight = mat4(0.0);
    gWhirlIn = vec4(1e9);
#ifndef PALL_SINGLE
    whirlSetup(dir, scene, -1.0);
    for (int i = 0; i < 4; i++) {
        // whirls nearer than the near volume's far boundary are that volume's (fx_pall_froxel); this ray takes the rest
        float a = gWhirlSpan[i].x;
        a = max(a, nearT);
        if (gWhirlSpan[i].y <= a) continue;
        gWhirlLight[i] = whirl(i, dir, a, gWhirlSpan[i].y, jitter, gWhirlLit[i].rgb, gWhirlFire[i].rgb, whirlFlame);
        gWhirlIn[i] = a;
    }
#endif
#ifdef PALL_HERO
    // hero volumes from the eye (never the near volume's: froxel cells do not resolve them), before the world behind the pixel
    heroSetup(dir, scene, jitter, ndc);
#endif
    // Wilson cloud: up to two shell crossings per slot, likewise when step reaches crossing (before world behind pixel)
    vec4 w0 = pallWilson(PallSlot0, PallWilson0, dir, scene), w1 = pallWilson(PallSlot1, PallWilson1, dir, scene);
    gWilsonLight = mat4(wilsonLight(PallSlot0, PallGlow0, PallHot0, PallWilson0, dir, sunDir, w0.x, w0.y),
            wilsonLight(PallSlot0, PallGlow0, PallHot0, PallWilson0, dir, sunDir, w0.z, w0.w),
            wilsonLight(PallSlot1, PallGlow1, PallHot1, PallWilson1, dir, sunDir, w1.x, w1.y),
            wilsonLight(PallSlot1, PallGlow1, PallHot1, PallWilson1, dir, sunDir, w1.z, w1.w));
    gWilsonIn = vec4(w0.x, w0.z, w1.x, w1.z);
    if (w0.y <= 0.0) gWilsonIn.x = 1e9;
    if (w0.w <= 0.0) gWilsonIn.y = 1e9;
    if (w1.y <= 0.0) gWilsonIn.z = 1e9;
    if (w1.w <= 0.0) gWilsonIn.w = 1e9;
    gSunK = -1;
    // mushrooms: individual ray intervals (before world behind pixel) and combined interval
    // mushrooms and explosion smoke nearer than the near volume's far boundary are that volume's (fx_pall_froxel): the ray takes
    // them from behind it, with the mushroom depth a ray from the eye would have gathered by then
    vec2 mm = mushSetup(dir, scene);
    float m0 = mm.x, m1 = mm.y;
    m0 = max(m0, nearT);
    int steps = int(PallFrame.y);
    float n = float(steps);
    // pall steps denser near eye (along); the storm frame adds a finer grid of its own: (entry, exit, grid step)
    vec3 storm = vec3(1e9, 1e9, 1.0);
    if (t1 > t0) {
        // storm frame: half the steps across it (columns are smaller than a whole-pall step), counting the ordinary steps
        // already there (along: u = √((t − t0)/(t1 − t0))) — near the eye they may be that many already
        vec2 fs = pallBox(dir, PallFireMin, PallFireMax);
        if (PallFireMax.x > PallFireMin.x && min(fs.y, t1) - max(fs.x, t0) > 1.0) {
            storm.xy = vec2(max(fs.x, t0), min(fs.y, t1));
            vec2 u = sqrt(clamp((storm.xy - t0) / (t1 - t0), 0.0, 1.0));
            float stormWant = max(0.5 * n - n * (u.y - u.x), 0.0);
            if (stormWant < 1.0) storm = vec3(1e9, 1e9, 1.0);
            else storm.z = (storm.y - storm.x) / floor(stormWant);
        }
    }
    // pall: i steps taken (with storm-frame steps, up to 2·steps + 16), base ordinary boundaries behind, nextBase next boundary
    int i = 0, base = 0, pallSteps = 2 * steps + 16;
    float ta = 1e9, nextBase = 1e9, lastBase = 1e9;
    if (t1 > t0) {
        ta = along(jitter / n, t0, t1);
        lastBase = ta;
        nextBase = along((1.0 + jitter) / n, t0, t1);
    }
    // mushroom: empty space to matter, then half optical depth, no finer than pixel or quarter pall step over its interval
    int mk = 0, mSteps = steps + 16;
#ifdef PALL_RAY_DIAG
    int rayDiag = int(PallRayDiag + 0.5);
    if ((rayDiag & 1) != 0) mSteps = 0;
    if ((rayDiag & 2) != 0) storm = vec3(1e9, 1e9, 1.0);
    if ((rayDiag & 8) != 0) pallSteps = 0;
#endif
    float tauEye = 0.0;
    if (m1 > m0 && nearT > 0.0) tauEye = mushEyeTau(dir, m0);
    float dsMin = 1.0, dsMax = 1.0, tm = 1e9;
    // empty step toward matter, capped at one sixth interval: gap estimate sees bounds conservatively
    if (m1 > m0) {
        dsMin = max(0.35 * m0 * gPixel, (m1 - m0) / float(4 * mSteps));
        dsMax = max((m1 - m0) / 6.0, dsMin);
        tm = m0 + jitter * dsMin;
    }
    for (int it = 0; it < pallSteps + mSteps; it++) {
        bool pallLeft = i < pallSteps && ta < t1;
        // mushroom behind a ray nearly opaque to itself is invisible even in haze (light weighted by transmit)
        bool mushLeft = mk < mSteps && tm < m1 && transmit >= 0.005;
        if (!pallLeft && !mushLeft) break;
        // behind the dust's DUST_SEEN_T depth what the ray would still gather reaches the eye under RAY_EXIT: the dust in front
        // (drawn by the composite) hides it; the rest of the pixel stays the ray's transmittance, seen through that dust. The
        // nearest sample still to come decides (a long pall step across the depth left matter in front of it untaken:
        // tools/pall_dust_seen_probe.py)
        float ahead = min(pallLeft ? ta : 1e9, mushLeft ? tm : 1e9);
        if (ahead > seenT && transmit * DUST_SEEN_T < RAY_EXIT) break;
        if (pallLeft && (!mushLeft || ta <= tm)) {
            // step end: ordinary boundary or storm interval entry; inside, nearest of its grid boundary (or exit) and ordinary
            // boundary: near eye ordinary steps are denser
            float next = nextBase, grid = nextBase - lastBase;
            if (storm.x <= ta && ta < storm.y) {
                grid = min(grid, storm.z);
                float j = floor((ta - storm.x) / storm.z - jitter + 1e-3) + 1.0;
                next = min(next, min(storm.x + (j + jitter) * storm.z, storm.y));
            } else if (storm.x > ta) {
                next = min(next, storm.x);
            }
            next = min(next, t1);
            for (int k = 0; k < steps && nextBase <= next + 1e-4; k++) {
                base += 1;
                lastBase = nextBase;
                nextBase = along((float(base) + 1.0 + jitter) / n, t0, t1);
            }
            if (next > ta) pallStep(ta, next - ta, grid, light, transmit, haze);
            i += 1;
            ta = next;
            if (i >= pallSteps || ta >= t1) ta = 1e9;
        } else {
            float cone = max(tm * gPixel, 0.35 * dsMin);
            float gap;
            gTauEye = tauEye;
            vec3 hot, glowing;
            float film;
            vec4 r = mushStep(tm, cone, gap, hot, glowing, film);
            // empty space toward matter plus jittered step fraction: otherwise steps to bounds/edge align every frame's rays
            // at identical positions, defeating accumulation smoothing
            float ds = clamp(gap + jitter * dsMin, dsMin, dsMax);
            if (r.w > 1e-7) {
                ds = clamp(0.5 / r.w, dsMin, dsMax);
                ds = min(ds, m1 - tm);
                passesBefore(tm, light, transmit, haze);
                // air haze to step (pallAir): a distant mushroom fades into the air's own light, not into what lies behind it
                float tr = exp(-r.w * ds), air = pallAir(PallAir, tm, dir.y);
                light += transmit * air * r.rgb * (1.0 - tr) / r.w;
                haze += transmit * (1.0 - air) * (1.0 - tr);
                float part = transmit * air * (1.0 - tr) / r.w;
                heat += part * hot;
                emitted += part * glowing;
                filmed += part * film;
                transmit *= tr;
                tauEye += r.w * ds;
            }
            tm += ds;
            mk += 1;
        }
        if (transmit < RAY_EXIT) {
            // what is left of the pixel looks like the matter so far: deeper matter takes the place of the background behind
            // it (dropping the rest instead would darken the pixel by up to its share, a few percent at this exit)
            float keep = 1.0 / (1.0 - transmit);
            light *= keep;
            haze *= keep;
            heat *= keep;
            emitted *= keep;
            filmed *= keep;
            transmit = 0.0;
            break;
        }
    }
    // whirls and Wilson cloud beyond last step (before world)
    passesBefore(1e8, light, transmit, haze);
    float cover = max(1.0 - transmit - haze, 0.0);
    // the haze share shows the airlight on screen (Koschmieder: L = T_air·L_matter + (1 − T_air)·airlight), not the frame
    // behind the matter; previous path: mushroom emission combined with pall light (pallShown)
    vec3 airlight = haze * pallAirLight(dir);
    vec3 shown = pallShown(light + heat, cover) + airlight;
    // Fireball as conventional ball (presentation: NukeExposure): ball-exposed emission (emitted) through per-channel film
    // curve (mushFilm3) over pall, summed in linear. Previous path turned everything above white into single-color pixel
    // coverage — flat disk without folds/pattern. Curve share follows ring share and surface brightness (mushFilmShareLit): rolled dim cap uses old path;
    // between them, blend completed images (blending emission would jump: even a small old-path share overexposes the pixel)
    float film = clamp(filmed / max(dot(heat, LUMA), 1e-30), 0.0, 1.0);
    if (film > 0.0) {
        vec3 lin = pallLinear3(pallShown(light, cover) + airlight) + mushFilm3(emitted);
        shown = mix(shown, min(vec3(pallDisplay(lin.r), pallDisplay(lin.g), pallDisplay(lin.b)), vec3(1.0)), film);
    }
    // invalid result (NaN/infinity from depth, matrices or field): transmittance −1; accumulation uses previous value here,
    // or pall-free pixel without history (fx_pall_resolve)
    // float32 fraction sum may exceed 1 by an ulp — pallValid would reject the pixel
    vec4 res = vec4(shown, min(transmit, 1.0));
    fragColor = pallValid(res) ? res : vec4(0.0, 0.0, 0.0, -1.0);
#ifdef PALL_HERO
    heroColor = vec4(min(gHeroLight, vec3(6.0e4)), clamp(gHeroTr, 0.0, 1.0));
#endif
}

#elif defined(PALL_HERO_ONLY)
// The conventional volumes alone (fx_pall_hero, PallPass.Frame.heroesOnly): the general ray's result where it has no pall, mushroom,
// fire, whirl, Wilson cloud or dust wave, which ends with its volumes merged after its empty loop (passesBefore at 1e8)
void main() {
    vec2 low = floor(gl_FragCoord.xy) * PallInterleave.x + PallInterleave.yz + 0.5;
    ivec2 full = ivec2((floor(low) + 0.5) * PallFrame.z);
    ivec2 size = textureSize(Sampler0, 0);
    float depth = texelFetch(Sampler0, clamp(full, ivec2(0), size - 1), 0).r;
    vec2 ndc = (vec2(full) + 0.5) / vec2(size) * 2.0 - 1.0;
    vec4 farPoint = InvViewProj * vec4(ndc, 1.0, 1.0);
    vec3 dir = normalize(farPoint.xyz / farPoint.w);
    vec4 nextPoint = InvViewProj * vec4(ndc + vec2(0.0, 2.0 * PallFrame.z / float(size.y)), 1.0, 1.0);
    gPixel = length(normalize(nextPoint.xyz / nextPoint.w) - dir);
    float axis = max(dot(dir, PallForward), 1e-3);
    // no world behind the pixel: with no detonation slot the general ray finds no pall terrain either (pallFloor: 1e9)
    float scene = pallScene(depth);
    if (scene < 1e8) scene /= axis;
    float jitter = fract(texelFetch(Sampler2, ivec2(mod(low, 64.0)), 0).r + PallFrame.x * 0.618034);
    gJitter = jitter;
    pallLighting(dir);
    heroCarve(dir, scene, axis, ndc);
    // the volumes and, between and behind them, the screen grid (heroSetup's last pass: to the world)
    heroSetup(dir, scene, jitter, ndc);
    vec4 res = vec4(pallShown(gHeroLight, max(1.0 - gHeroTr - gHeroHaze, 0.0)) + gHeroHaze * pallAirLight(dir), min(gHeroTr, 1.0));
    fragColor = pallValid(res) ? res : vec4(0.0, 0.0, 0.0, -1.0);
    heroColor = vec4(min(gHeroLight, vec3(6.0e4)), clamp(gHeroTr, 0.0, 1.0));
}

#elif defined(PALL_HERO_GRID)
// each cell's history length, the points its value holds (R8, n / 255; PallPass.VOLUME_AGES; the previous lengths are Sampler4,
// which the grid reads for no fire map). A converged cell is a mean of many frames' points, each taken from the reprojected
// history bilinearly at a jittered place: its value is spread over about three cells (variance 1/12 + 1/6 cell² a frame,
// summed over the 0.9 history: ~2.3 cell², sigma ~1.5 cells). A cell with no history (in view after a turn) taking one point
// of its own cell is a sharp cell with billow grain beside its blurred neighbours: a grid until the history blurs it. A young
// cell takes more points (GRID_POINTS_NEW, GRID_POINTS_YOUNG) spread over GRID_SPREAD cells, narrowing to its own cell by
// GRID_YOUNG points, and blends them as a running mean, points / (n + points), never below the converged share
// PallFroxelFrame.z: from GRID_YOUNG points on a cell is exactly as a converged one. The numbers are tools/hero_grid_gl.py's:
// a flick back within 1.5 x the still grid's grain from the third frame on every slice (1.38 x; one point unspread: 1.55 x)
// and on the floor rungs' one slice in four (1.38 x; one point spread: 1.53 x, spread 2: 1.59 x)
out vec4 fragAge;
#define GRID_HISTORY_CAP 32.0
#define GRID_YOUNG 8.0
#define GRID_POINTS_NEW 4
#define GRID_POINTS_YOUNG 2
#define GRID_SPREAD 3.0
// The screen grid's medium (fx_hero_froxel, PallPass: the near volume's atlases in frames of the conventional volumes alone): each
// cell's volumes (hero.glsl heroGridCell) at a point jittered across the cell by blue noise and frame, blended into the previous
// medium reprojected in world space, as the pall's near volume (PALL_FROXEL below, Wronski 2014, Frostbite): an average of many
// points of the cell without noise. Its slicing reaches the grid's far boundary (PallFroxel.z, HeroTiles.gridFar), the previous
// volume's its own (HeroGridPrev.x): a boundary moved by a far strike keeps the history. Sampler0 the previous medium, Sampler2 blue
// noise, Sampler4 the previous history lengths, Sampler7 the volume table and the grid's lists
void main() {
    ivec2 at = ivec2(gl_FragCoord.xy);
    int width = int(PallFroxel.x + 0.5);
    ivec2 tile = (ivec2(PallFroxelFrame.xy + 0.5) + width - 1) / width;
    ivec2 cell = at % tile;
    int k = (at.y / tile.y) * PALL_FROXEL_COLUMNS + at.x / tile.x;
    float b = texelFetch(Sampler2, (cell + ivec2(17, 29) * k) % 64, 0).r;
    vec3 j = fract(b + PallFrame.x * vec3(0.8191725, 0.6710436, 0.5497005));
    vec2 pixel = (vec2(cell) + j.xy) * PallFroxel.x;
    vec2 ndc = pixel / PallFroxelFrame.xy * 2.0 - 1.0;
    vec4 farPoint = InvViewProj * vec4(ndc, 1.0, 1.0);
    vec3 dir = normalize(farPoint.xyz / farPoint.w);
    float axis = max(dot(dir, PallForward), 1e-3);
    float z0 = froxelBoundary(PallFroxel, float(k)), z1 = froxelBoundary(PallFroxel, float(k + 1));
    float t0 = z0 / axis, t1 = z1 / axis;
    vec3 p = dir * mix(t0, t1, j.z);
    vec4 before = vec4(-1.0);
    float rays = 0.0;
    if (PallFroxelFrame.w > 0.5) {
        vec4 clip = PrevViewProj * vec4(p + PallReproject.xyz, 1.0);
        if (clip.w > 1e-3) {
            // the previous volume in its own cells and slicing (PallReproject.w: its cell width; HeroGridPrev.x: its far boundary)
            ivec2 tileBefore = textureSize(Sampler0, 0) / ivec2(PALL_FROXEL_COLUMNS, PALL_FROXEL_SLICES / PALL_FROXEL_COLUMNS);
            vec2 was = (clip.xy / clip.w * 0.5 + 0.5) * PallFroxelFrame.xy / PallReproject.w - 0.5;
            vec4 F0 = vec4(PallReproject.w, PallFroxel.y, HeroGridPrev.x, 0.0);
            float first = froxelBoundary(F0, 1.0);
            float s = clip.w < first ? 0.0 : log(clip.w / F0.y) / froxelGrowth(F0) - 0.5;
            if (all(greaterThanEqual(was, vec2(-0.5))) && all(lessThanEqual(was, vec2(tileBefore) - 0.5)) && s <= float(PALL_FROXEL_SLICES) - 0.5) {
                vec4 b0 = froxelLerp(Sampler0, was, s);
                if (pallValid(vec4(b0.rgb, 0.0)) && b0.w >= 0.0 && b0.w < 6.0e4) {
                    before = b0;
                    // the history length where it came from (HeroGridPrev.z 1: the previous atlas has one, a volume of this grid)
                    rays = HeroGridPrev.z > 0.5 ? 255.0 * froxelLerp(Sampler4, was, s).r : GRID_HISTORY_CAP;
                }
            }
        }
    }
    rays = before.w >= 0.0 ? clamp(floor(rays + 0.5), 1.0, GRID_HISTORY_CAP) : 0.0;
    fragAge = vec4(rays / 255.0);
    bool young = rays < GRID_YOUNG;
    // interleaved slices on the coarse rungs (PallFroxel.w), as the pall's near volume
    int every = int(PallFroxel.w + 0.5);
    if (every > 1 && before.w >= 0.0 && (k + int(PallFrame.x)) % every != 0) {
        fragColor = before;
        return;
    }
    // a cell the grid's own matter hid last frame (its previous sums, Sampler3, seen to this cell's front under GRID_HIDDEN) keeps
    // its value: a ray stops where it is opaque, and so does the grid (a raid seen from inside its smoke hides most cells)
    if (before.w >= 0.0 && HeroGridPrev.y > 0.5) {
        vec4 clip = PrevViewProj * vec4(dir * t0 + PallReproject.xyz, 1.0);
        if (clip.w > 1e-3) {
            vec2 was = (clip.xy / clip.w * 0.5 + 0.5) * PallFroxelFrame.xy;
            vec4 F0 = vec4(PallReproject.w, PallFroxel.y, HeroGridPrev.x, 0.0);
            if (all(greaterThanEqual(was, vec2(0.0))) && all(lessThan(was, PallFroxelFrame.xy))
                    && froxelNear(Sampler3, F0, was, clip.w).a < GRID_HIDDEN) {
                fragColor = before;
                return;
            }
        }
    }
    // this frame's points: one for a converged cell, more for a young one, spread over the cell (a stratified shift of the
    // frame's jittered point); divided by the interleave, at least GRID_POINTS_YOUNG without history: on every slice a new cell
    // takes 4 and a young one 2 for about three frames; on the floor rungs a new cell takes 2 (twice one point a cell, for the
    // turn's first frame) and a young one keeps the interleave with one, as a converged one
    int points = 1;
    if (before.w < 0.0) points = max(GRID_POINTS_NEW / every, GRID_POINTS_YOUNG);
    else if (young) points = max(GRID_POINTS_YOUNG / every, 1);
    float spread = mix(GRID_SPREAD, 1.0, clamp(rays / GRID_YOUNG, 0.0, 1.0));
    vec4 cur = vec4(0.0);
    for (int i = 0; i < GRID_POINTS_NEW; i++) {
        if (i >= points) break;
        vec3 ji = fract(j + float(i) / float(points) * vec3(1.0, 0.6180340, 0.3819660));
        vec2 pixelI = clamp((vec2(cell) + 0.5 + (ji.xy - 0.5) * spread) * PallFroxel.x, vec2(0.5), PallFroxelFrame.xy - 0.5);
        vec2 ndcI = pixelI / PallFroxelFrame.xy * 2.0 - 1.0;
        vec4 farI = InvViewProj * vec4(ndcI, 1.0, 1.0);
        vec3 dirI = normalize(farI.xyz / farI.w);
        float axisI = max(dot(dirI, PallForward), 1e-3);
        pallLighting(dirI);
        // the cell's width at distance 1: billows finer than the cell average out (heroStep's cone)
        vec4 farNext = InvViewProj * vec4(((pixelI + vec2(0.0, PallFroxel.x)) / PallFroxelFrame.xy) * 2.0 - 1.0, 1.0, 1.0);
        gPixel = length(normalize(farNext.xyz / farNext.w) - dirI);
        gJitter = ji.z;
        vec4 one = heroGridCell(dirI, z0 / axisI, z1 / axisI, ji.z, ndcI, k);
        if (all(equal(one.rgb, one.rgb))) one.rgb = min(one.rgb, vec3(5.0e4));
        if (!pallValid(vec4(one.rgb, 0.0)) || !(one.w >= 0.0 && one.w < 6.0e4)) one = vec4(0.0);
        cur += one;
    }
    cur /= float(points);
    if (before.w < 0.0) {
        fragColor = cur;
        fragAge = vec4(float(points) / 255.0);
        return;
    }
    float share = max(PallFroxelFrame.z, float(points) / (rays + float(points)));
    fragColor = mix(before, cur, share);
    fragAge = vec4(min(rays + float(points), GRID_HISTORY_CAP) / 255.0);
}

#elif defined(PALL_HERO_LIGHT)
// The volumes' light cache (hero.glsl heroLit): rows are (cloud row, group, z node), columns (cloud, height layer, x node); each
// texel one node's envelope depths of its group, once a frame for every ray sample to read
void main() {
    ivec2 at = ivec2(gl_FragCoord.xy);
    int k = (at.y / (HERO_LIGHT_GROUPS * HERO_LIGHT_N)) * HERO_PER_ROW + at.x / (HERO_LIGHT_N * HERO_LIGHT_N);
    int g = (at.y / HERO_LIGHT_N) % HERO_LIGHT_GROUPS;
    if (k >= int(PallHeroes + 0.5)) {
        fragColor = vec4(0.0);
        return;
    }
    heroLoad(k);
    vec3 c = vec3(float(at.x % HERO_LIGHT_N), float((at.x / HERO_LIGHT_N) % HERO_LIGHT_N), float(at.y % HERO_LIGHT_N));
    vec3 p = heroLightPoint(c);
    pallLighting(p / max(length(p), 1e-3));
    // half-float target: depths beyond 6·10⁴ pass no light anyway
    fragColor = min(heroLightDepths(p, g), vec4(6.0e4));
}
#else
// One table per frame, not one lighting calculation per ray step. The integration reads it only in carried dust.
void main() {
    ivec2 at = ivec2(gl_FragCoord.xy);
    int k = at.y / (FOOT_LIGHT_R * FOOT_LIGHT_H);
    if (k >= MUSHROOMS || !mushOn(Sampler7, k)) { fragColor = vec4(0.0); return; }
    Mush m = mushLoad(Sampler7, k);
    if (m.footShare <= 0.0 || m.footMerge <= 0.0) { fragColor = vec4(0.0); return; }
    gMushes = 0;
    gFoot0 = -1;
    gFoot1 = -1;
    gFootSpan0 = gFootSpan1 = vec2(0.0, 1e9);
    for (int j = 0; j < MUSHROOMS; j++) {
        if (!mushOn(Sampler7, j)) break;
        Mush other = mushLoad(Sampler7, j);
        gMushes += 1;
        if (length(other.base.xz - PallSlot0[0].xy) < 1.0) gFoot0 = j;
        if (length(other.base.xz - PallSlot1[0].xy) < 1.0) gFoot1 = j;
    }
    if (k != gFoot0 && k != gFoot1) { fragColor = vec4(0.0); return; }
    int layer = (at.y / FOOT_LIGHT_R) % FOOT_LIGHT_H;
    float h = m.footMerge * float(layer) / float(FOOT_LIGHT_H - 1);
    float r = mushStemAt(m, h), band = mushFootBandAt(m, h), width = (0.4 + MUSH_STEM_REACH) * r + band;
    float rho = 0.6 * r + width * float(at.y % FOOT_LIGHT_R) / float(FOOT_LIGHT_R - 1);
    float az = 6.28318530718 * float(at.x % FOOT_LIGHT_AZ) / float(FOOT_LIGHT_AZ);
    vec3 q = vec3(rho * cos(az), h, rho * sin(az));
    vec3 p = m.base + q;
    p.xz += m.drift * mushShare(h, m.endTop);
    gJitter = 0.5;
    pallLighting(p / max(length(p), 1e-3));
    // Filter fine lighting detail below the table cell; moving density/geometry retains its full detail in mushDense.
    float cone = max(m.footMerge / float(FOOT_LIGHT_H - 1), max(width / float(FOOT_LIGHT_R - 1), rho * 6.28318530718 / float(FOOT_LIGHT_AZ)));
    // Probe the radiative source also at empty nodes: the small test density supplies material, not rendered mass.
    float sigma = max(mushFootSigma(m, h) * mushFootWall(rho, r), 1e-6);
    vec3 light;
    pallSource(p, cone, vec4(m.base, sigma), light);
    fragColor = vec4(light, 1.0);
}
#endif
#else
// One grid of mean mushroom depths per frame (mushTausAt), not five four-sample paths at every mushroom ray step: rows are
// cells across z in blocks (mushroom, depth block), columns cells across x in height layers. A ray step reads only the
// eight cells around it, and only where it is in matter: cells farther from matter than a cell diagonal (mushGap: 1-Lipschitz
// distance bound) are never read and stay zero
void main() {
    ivec2 at = ivec2(gl_FragCoord.xy);
    int k = at.y / (2 * MUSH_TAU_N), block = (at.y / MUSH_TAU_N) % 2;
    if (k >= MUSHROOMS || !mushOn(Sampler7, k)) { fragColor = vec4(0.0); return; }
    Mush m = mushLoad(Sampler7, k);
    vec3 q = mushTauPoint(m, vec3(float(at.x % MUSH_TAU_N), float(at.x / MUSH_TAU_N), float(at.y % MUSH_TAU_N)));
    float cell = length(vec3(2.0 * m.boundR, 1.05 * m.boundTop, 2.0 * m.boundR)) / float(MUSH_TAU_N - 1);
    if (mushGap(m, q) > 1.5 * cell) { fragColor = vec4(0.0); return; }
    vec3 p = m.base + q;
    p.xz += m.drift * mushShare(q.y, m.endTop);
    pallLighting(p / max(length(p), 1e-3));
    // half-float target: depths beyond 6·10⁴ pass no light anyway
    fragColor = min(mushTausAt(m, p, q, block), vec4(6.0e4));
}
#endif
#else
// eye ray through full-frame position pixel (center +0.5) and its view-axis cosine
vec3 froxelRay(vec2 pixel, out float axis) {
    vec2 ndc = pixel / PallFroxelFrame.xy * 2.0 - 1.0;
    vec4 farPoint = InvViewProj * vec4(ndc, 1.0, 1.0);
    vec3 dir = normalize(farPoint.xyz / farPoint.w);
    axis = max(dot(dir, PallForward), 1e-3);
    return dir;
}

#ifdef PALL_FROXEL
// Medium of one near-volume cell (pall.glsl: froxelNear): emission (rgb) and extinction (a), pallSource at one point of the
// cell, jittered across the cell by blue noise and frame, both open-air shares as a ray step takes them (pallStep). The cell
// keeps its previous value reprojected from where this point was in the previous frame's volume (Sampler0), the current point
// taking PallFroxelFrame.z: an average of many points of the cell, without noise and without a screen-space history —
// the volume does not know the world's silhouettes, nothing at an edge to drag along or hold (Wronski 2014, slides 28–31;
// Frostbite: same reprojection). A cell outside the previous frustum or without a valid previous value takes the current point
// alone (Sampler0: previous volume; Sampler2: blue noise)
void main() {
    ivec2 at = ivec2(gl_FragCoord.xy);
    // this frame's cells (PallFroxel.x wide over the frame), not the previous volume's: across a floor rung's wider cells the
    // previous atlas keeps its own layout and is read in it below (tools/pall_froxel_tile_change_probe.py)
    int width = int(PallFroxel.x + 0.5);
    ivec2 tile = (ivec2(PallFroxelFrame.xy + 0.5) + width - 1) / width;
    ivec2 cell = at % tile;
    int k = (at.y / tile.y) * PALL_FROXEL_COLUMNS + at.x / tile.x;
    // point in the cell: blue noise across cells, golden-ratio steps across frames (R3 sequence)
    float b = texelFetch(Sampler2, (cell + ivec2(17, 29) * k) % 64, 0).r;
    vec3 j = fract(b + PallFrame.x * vec3(0.8191725, 0.6710436, 0.5497005));
    vec2 pixel = (vec2(cell) + j.xy) * PallFroxel.x;
    float axis;
    vec3 dir = froxelRay(pixel, axis);
    float z0 = froxelBoundary(PallFroxel, float(k)), z1 = froxelBoundary(PallFroxel, float(k + 1));
    float z = mix(z0, z1, j.z), t = z / axis;
    vec3 p = dir * t;
    // where this point was in the previous frame's volume (the reprojected value the cell keeps)
    vec4 before = vec4(-1.0);
    if (PallFroxelFrame.w > 0.5) {
        // its eye-relative position there, screen place and view depth
        vec4 clip = PrevViewProj * vec4(p + PallReproject.xyz, 1.0);
        if (clip.w > 1e-3) {
            // the previous volume in its own cells (PallReproject.w: their width; a floor rung's wider cells keep the history)
            ivec2 tileBefore = textureSize(Sampler0, 0) / ivec2(PALL_FROXEL_COLUMNS, PALL_FROXEL_SLICES / PALL_FROXEL_COLUMNS);
            vec2 was = (clip.xy / clip.w * 0.5 + 0.5) * PallFroxelFrame.xy / PallReproject.w - 0.5;
            float first = froxelBoundary(PallFroxel, 1.0);
            // slice centers at integers: slice 0 holds everything nearer than its far boundary
            float s = clip.w < first ? 0.0 : log(clip.w / PallFroxel.y) / froxelGrowth(PallFroxel) - 0.5;
            if (all(greaterThanEqual(was, vec2(-0.5))) && all(lessThanEqual(was, vec2(tileBefore) - 0.5)) && s <= float(PALL_FROXEL_SLICES) - 0.5) {
                vec4 b0 = froxelLerp(Sampler0, was, s);
                if (pallValid(vec4(b0.rgb, 0.0)) && b0.w >= 0.0 && b0.w < 6.0e4) before = b0;
            }
        }
    }
    // interleaved cells (PallFroxel.w = n, the rung's PallPass.Step.volume): a cell takes a new point every n-th frame and keeps
    // its reprojected value between; a cell with no previous value always takes one. Whole slices take turns (slice k when
    // (k + frame) mod n is 0): a slice is a tile of the atlas, so neighbouring fragments share the turn. A checkerboard of
    // cells left every GPU thread group with some cells to evaluate and saved nothing (a measured city scene: 3.5–4.3 ms at a
    // quarter of the cells against 3.7–5.0 at all of them)
    int every = int(PallFroxel.w + 0.5);
    if (every > 1 && before.w >= 0.0) {
        bool turn = (k + int(PallFrame.x)) % every == 0;
        if (!turn) {
            fragColor = before;
            return;
        }
    }
    pallLighting(dir);
    // mushrooms on this cell's ray (pallSource reads the carpet field's interval, gFoot*), up to the volume's far boundary: the
    // volume ends there, and each pixel reads it only in front of its own world depth (froxelNear), so the world ends a cell's
    // matter as it ends a ray's; cells in closed air skip the field (mushStep, pallOpenHere). The "no world" bound (scene 1e9)
    // would end a downward cell at ground zero's ground and leave lower ground clear under the stem (tools/mushroom_stem_floor_gl.py)
    vec2 mm = mushSetup(dir, PallFroxel.z / axis);
    gSunK = -1;
    vec4 farNext = InvViewProj * vec4(((pixel + vec2(0.0, PallFroxel.x)) / PallFroxelFrame.xy) * 2.0 - 1.0, 1.0, 1.0);
    // the cell's width at distance 1 and its depth: noise detail finer than the cell averages out (pallSource cone)
    gPixel = length(normalize(farNext.xyz / farNext.w) - dir);
    gJitter = j.z;
    float cone = max(t * gPixel, 0.35 * (z1 - z0) / axis);
    vec4 cur = vec4(0.0);
    // outside the pall's bounds (rays: pallBox) nothing to evaluate
    bool inside = all(greaterThanEqual(p, PallMin)) && all(lessThanEqual(p, PallMax));
    float open = inside ? pallOpenHere(p) : 0.0;
    if (open > 0.0) {
        vec3 dustLight;
        vec4 matter = pallSource(p, cone, vec4(0.0), dustLight);
        if (matter.w > 1e-7) cur = matter * open;
    }
    // mushrooms here (mushStep), as a ray step takes them: their incandescence (heat) joins the
    // light as it does in the ray's display (fx_pall main), the fireball's film curve stays with the rays (a ball nearer than
    // the far boundary is a rare few seconds, drawn in the plain display)
    if (t >= mm.x && t <= mm.y) {
        gTauEye = mushEyeTau(dir, t);
        float gap, film;
        vec3 hot, glowing;
        vec4 r = mushStep(t, cone, gap, hot, glowing, film);
        if (r.w > 1e-7) cur += vec4(r.rgb + hot, r.w);
    }
    // fire whirls likewise: the rays would add a whirl nearer than the far boundary behind this volume's whole depth
    whirlSetup(dir, 1e9, t);
    cur += whirlCell(p, t, max(gFlame, WHIRL_FIRE_LINEAR));
    // emission past half-float range (an incandescent ball near the eye at night exposure) saturates instead of punching a hole;
    // NaN still drops the cell
    if (all(equal(cur.rgb, cur.rgb))) cur.rgb = min(cur.rgb, vec3(5.0e4));
    if (!pallValid(vec4(cur.rgb, 0.0)) || !(cur.w >= 0.0 && cur.w < 6.0e4)) cur = vec4(0.0);
    fragColor = before.w >= 0.0 ? mix(before, cur, PallFroxelFrame.z) : cur;
}
#else
// Pall seen up to the far boundary of each near-volume cell (pall.glsl: froxelNear), front to back along the cell's center
// ray over the slices before it, as ray steps (pallStep, passMatter): each slice's light by its own transmittance, through
// the air haze before it (pallAir) and the slices nearer; stored as linear light and the share of what lies behind still
// seen, shown together with the rays behind (pall.glsl: froxelOver; Sampler0: medium volume, fx_pall_froxel).
// In two draws (PallSumBlocks): 1 — each block of PALL_SUM_BLOCK slices seen on its own (light, share), a tile per block side by
// side (Sampler0's first row); 2 — a cell composes the blocks in front of its own (Sampler1) and then its block's slices up to
// its own: at most 7 + 8 reads, not one per slice in front of it (up to 64; the sums cost 1.0–1.3 ms at MEDIUM in a
// measured city scene). 0 — one draw, every slice in front (the warm-up). (The uniform is declared in fx_pall_froxel_sum.fsh.)
const int PALL_SUM_BLOCK = 8;
// the slices [from, to] of a cell's column seen front to back from seen = 1: (linear light, share still seen)
vec4 froxelSlices(ivec2 cell, ivec2 tile, vec3 dir, float axis, vec3 airLinear, int from, int to) {
    vec3 light = vec3(0.0);
    float seen = 1.0, z0 = from == 0 ? 0.0 : froxelBoundary(PallFroxel, float(from));
    for (int i = from; i <= to; i++) {
        float z1 = froxelBoundary(PallFroxel, float(i + 1));
        vec4 m = texelFetch(Sampler0, cell + tile * ivec2(i % PALL_FROXEL_COLUMNS, i / PALL_FROXEL_COLUMNS), 0);
        if (m.w > 1e-7) {
            // same law as passMatter: haze shows airlight in place of matter, never what lies behind it
            float tr = exp(-m.w * (z1 - z0) / axis), air = pallAir(PallAir, 0.5 * (z0 + z1) / axis, dir.y);
            light += seen * (air * m.rgb / m.w + (1.0 - air) * airLinear) * (1.0 - tr);
            seen *= tr;
        }
        z0 = z1;
    }
    return vec4(light, seen);
}
void main() {
    ivec2 at = ivec2(gl_FragCoord.xy);
    ivec2 atlas = textureSize(Sampler0, 0);
    ivec2 tile = atlas / ivec2(PALL_FROXEL_COLUMNS, PALL_FROXEL_SLICES / PALL_FROXEL_COLUMNS);
    ivec2 cell = at % tile;
    int k = (at.y / tile.y) * PALL_FROXEL_COLUMNS + at.x / tile.x;
    float axis;
    vec3 dir = froxelRay((vec2(cell) + 0.5) * PallFroxel.x, axis);
    // airlight in this volume's linear light (its sum is shown with the rays behind, pallShown)
    vec3 airShown = pallAirLight(dir);
    vec3 airLinear = vec3(pallLinear(airShown.r), pallLinear(airShown.g), pallLinear(airShown.b));
    int mode = int(PallSumBlocks + 0.5);
    vec4 res;
    if (mode == 1) {
        // this draw's target is one row of tiles: tile column k is block k
        res = froxelSlices(cell, tile, dir, axis, airLinear, k * PALL_SUM_BLOCK, k * PALL_SUM_BLOCK + PALL_SUM_BLOCK - 1);
    } else if (mode == 2) {
        int block = k / PALL_SUM_BLOCK;
        vec3 light = vec3(0.0);
        float seen = 1.0;
        for (int b = 0; b < PALL_FROXEL_SLICES / PALL_SUM_BLOCK; b++) {
            if (b >= block) break;
            vec4 v = texelFetch(Sampler1, cell + ivec2(tile.x * b, 0), 0);
            light += seen * v.rgb;
            seen *= v.a;
        }
        vec4 own = froxelSlices(cell, tile, dir, axis, airLinear, block * PALL_SUM_BLOCK, k);
        res = vec4(light + seen * own.rgb, seen * own.a);
    } else {
        res = froxelSlices(cell, tile, dir, axis, airLinear, 0, k);
    }
    if (all(equal(res.rgb, res.rgb))) res.rgb = min(res.rgb, vec3(5.0e4));
    fragColor = pallValid(res) ? res : vec4(0.0, 0.0, 0.0, 1.0);
}
#endif
#endif
