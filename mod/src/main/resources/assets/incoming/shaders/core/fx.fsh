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
// fireballs on the frame (NukePass): their light up to the world behind the pixel (rgb) and how much they pass (a)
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

// a fireball: the share of it melted into its smoke, 0…1
in float melted;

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
    } else if (nearest > 0.68) {
        // flame frames (FxQuads.flameMix)
        tex = fireFrames(texCoord0, dx, dy, opacity, FxFlame, FxFlameFlow, true);
    } else if (nearest > 0.55) {
        tex = fireFrames(texCoord0, dx, dy, opacity, FxFireball, FxFireFlow, false);
        lit = BALL_SOOT * ballSoot(tex.a, max(tex.r, max(tex.g, tex.b)), 1.0 - melted);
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
    if (FxScene > 0.5 && (softness > 0.0 || FxGlowPass.x > 0.5 || FxHalf > 0.5)) {
        // the square melts as it enters the ground and walls, and vanishes behind terrain (and behind Distant Horizons LOD)
        // invalid distance (NaN, behind the eye) — there is no world behind the pixel, as for the sky
        float scene = pallScene(texture(Sampler1, frag / ScreenSize).r);
        if (softness > 0.0) seen *= clamp((scene - viewDistance) / softness, 0.0, 1.0);
        // half-resolution target: without hardware depth, what lies behind the world is hidden by its distance (glare
        // in the eye has its probe instead, softness below zero, and is never cut by depth)
        else if (FxHalf > 0.5 && softness == 0.0 && nearest < 0.25 && scene < viewDistance) discard;
        // glow pass without hardware depth: what lies behind the world neither glows nor dims (for the layer, the frame's depth cuts it)
        if (FxGlowPass.x > 0.5 && scene < viewDistance * 0.999 - 0.05) discard;
    }
    // right at the camera the square does not cut the screen with the near-plane edge: it melts from 0.3 m over 1.2 m (a tube's
    // figure may stand at the eye: its smoke is where its line is)
    if (!isTube) seen *= clamp((viewDistance - 0.3) / 1.2, 0.0, 1.0);
    // Minecraft fog dims a particle rather than painting it its own colour: the world behind it is in fog anyway, and an opaque spot of the fog's
    // colour at the draw edge would cover the bands of plume trails and the distant picture of explosions, which particles replace there
    // a tube takes the fog with the rest of its air (fx.vsh)
    if (!isTube) seen *= 1.0 - fog * FxFogColor.a;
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
    // 8-bit frame: the faint edges of halos and smoke without mixed-in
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
