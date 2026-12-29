#version 150

#moj_import <incoming:pall.glsl>
#moj_import <incoming:nuke.glsl>
#moj_import <incoming:fx_balls.glsl>
#moj_import <incoming:bloom.glsl>

// Effects layer (client/fx/layer): smoke, flames, sparks, flashes and everything distant in one pass after the world.
in vec3 Position;
in vec2 UV0;
// light already multiplied by opacity; alpha — how much of what is behind the particle is covered
in vec4 Color;
// x: softness of the edge at terrain, blocks × 16 (below zero — light at the eye from a source: minus the number of its
// probe,
// SourceProbes); y: how many times the point is moved nearer (beyond the far plane), × 32767
in ivec2 UV1;
// World lightmap (a ribbon, a glow spot and the veil carry their own numbers here)
in ivec2 UV2;
// x: Minecraft fog 0..1; y: 1 — particle (by the nearest pixel, as from the Minecraft atlas; 112/127 — a smoke particle,
// smooth when magnified, FxQuads.softTexels), −1 — a far-model atlas tile (the light is already in it), ½ — halo far/glow
// (large — by formula, fx.fsh), ⅝ — fire frames; z: opacity of a particle without texture, for fire — a mix of frames
in vec3 Normal;
// glow (FxBloom, FxQuads.emission): byte Emit — bloom.glsl
in float Emit;
// look of a smoke ribbon (FxQuads.LOOK, FxQuads.ribbon): break-up, age, seed
in vec4 Look;
// x: 1 — glow pass (FxBloom); y — how many times the pass pixel is larger than the frame pixel
uniform vec2 FxGlowPass;
uniform sampler2D Sampler1;
// Half-resolution split (HalfPass): x — 1 clips each quad to its rectangle for this pass (an empty one drops it), HalfRect
// texel (quad % 1024, quad / 1024 + y) — NDC x0, y0, x1, y1; quad = vertex / 4, the sorted place. HalfRect is on its own
// texture unit (bound by the layer: the 12 named samplers are taken)
uniform vec4 FxHalfClip;
uniform sampler2D HalfRect;
// sorted place of the quad (fx.fsh: which side of its tile's cut)
flat out float quadPlace;

uniform sampler2D Sampler2;
// sky light on the substance in the air against the light map in the open sky (FarView.sky): the map paints blue
// already at sunset, Minecraft clouds — only when the light has gone; per channel, on screen
uniform vec3 FxSkyFix;
// visible share of the frame's sources (SourceProbes): probe i — pixel (i % width, i / width)
uniform sampler2D Sampler4;
// 1 — probes exist
uniform float FxProbes;

uniform mat4 ModelViewMat;
uniform mat4 ProjMat;
// fireballs and Wilson clouds of the frame (nuke.glsl), 1: there are some
uniform float NukeOn;
uniform mat4 NukeAt;
uniform mat4 NukeLook;
uniform mat4 NukeShell;
// fire storms: maps of their fires and ground zeros from the eye (pall.glsl), light of the fires from below on the layer's smoke and dust
uniform sampler2D Sampler7;
uniform sampler2D Sampler8;
uniform mat4 PallFire0;
uniform mat4 PallFire1;
uniform vec3 PallFireAt0;
uniform vec3 PallFireAt1;

out vec2 texCoord0;
out vec4 vertexColor;
out float viewDistance;
out float softness;
out float fog;
out float nearest;
out float opacity;
// how much the balls and shells between the eye and the square pass (their light: fx.fsh, by their picture)
out float nukeFront;
// the square's place relative to the eye (fx.fsh: the matter engine's front)
out vec3 eyeAt;
// smoke ribbon (FxQuads.ribbon, Normal.y RIBBON_MODE): break-up 0…1, matter age, s, trail seed 0…255; centre optical depth across
// (RibbonNoise.tau of the Emit byte) and the strip's half-width in σ (RibbonNoise.edge)
out vec3 ribbonLook;
out float ribbonTau;
out float ribbonEdge;
// the direct light's direction in the ribbon's own axes (FarSprites.sunWord in UV2): x along the strip's across vector (u = +1),
// y toward the eye's far side, z along the trail
out vec3 ribbonSunAcross;
const float RIBBON_MODE = 40.0 / 127.0;
const float RIBBON_TAU_MIN = 0.002, RIBBON_TAU_STEP = 0.045327, RIBBON_EDGE_TAU = 0.004, RIBBON_EDGE_MIN = 3.0, RIBBON_EDGE_MAX = 5.0;
// glow: how many times the light is brighter than shown; 0 — does not glow
out float emitGain;
// 1 — spot of a small glowing thing (FxQuads, FxBloom.spots): halo by formula, light linear
out float emitSpot;
// the veil of matter at the eye (FxQuads.VEIL in Normal.y, SmokeRibbons.Veil): optical depth of the vertex's ray around the
// eye and ahead (the opacity byte's −ln(1 − a) times the fog byte's 1000^fog, split by the near share in Normal.z), and each
// part's numbers × its own depth (fx.fsh divides by the interpolated depth: depths interpolate across a cell, not their
// product with a share, and a vertex without a part does not pull it): the near part's extent (softness),
// the part ahead's middle and width (UV2, quarter metres); 0 for other quads
out float veilNearDepth;
out float veilAheadDepth;
out float veilNearWidth;
out float veilMiddle;
out float veilWidth;
const float VEIL_MODE = 25.0 / 127.0;

// smoke tube (FxQuads.tube, fx.fsh): UV0.x its number, its numbers in TubeData, TUBE_TEXELS a tube
uniform sampler2D TubeData;
flat out vec4 tubeA;
flat out vec4 tubeB;
flat out vec4 tubeAt;
flat out vec4 tubeOn;
flat out vec4 tubeLook;
flat out vec3 tubeAlbedo;
flat out vec3 tubeGlow;
flat out vec4 tubeVeil;
flat out float tubeSky;
// the air before the matter, as the engine has it (matter/march.csh AIR, AIRC, NEARC, FOG)
uniform vec4 TubeAir;
uniform vec4 TubeHaze;
uniform vec4 TubeNear;
uniform vec4 TubeFog;
const float TUBE_MODE = 52.0 / 127.0;
const int TUBE_TEXELS = 5;

vec4 tubeTexel(int i) {
    return texelFetch(TubeData, ivec2(i % 1024, i / 1024), 0);
}

float tubeAlong(float x) {
    if (abs(x) < 1e-4) return 1.0 - 0.5 * x;
    return (1.0 - exp(-x)) / x;
}

// light at point p (from the camera) by fireballs on the screen (share of white, eye adaptation — already in
// FxBallLight): at the surface
// of the ball — its irradiance, farther — as (r/d)²; from the knee on — not brighter than the ball's own fire on
// screen: a lit thing is never brighter than
// its source. Sky light on screen is not multiplied in here: the night is already in eye adaptation (Sight.exposure); a
// second time it dimmed
// fire on smoke and particles at night 3 times
// tau: the depth of a wide trail's matter (as wide as ribbonBillow, fx.fsh), 0 for all else. What the eye sees of thick smoke is its near side: a ball behind it lights the far one, and an ICBM's
// trail before the fire of its own strike shone pink all over.
vec3 balls(vec3 p, float tau) {
    vec3 sum = vec3(0.0);
    for (int i = 0; i < 4; i++) {
        float r = FxBalls[i].w;
        if (r <= 0.0) continue;
        vec3 v = FxBalls[i].xyz - p;
        float d2 = max(dot(v, v), r * r), reach = BALL_REACH * r * BALL_REACH * r;
        float near = 1.0;
        if (tau > 0.0) near -= 0.45 * (1.0 - exp(-0.5 * tau)) * (1.0 + dot(v, p) / max(length(v) * length(p), 1e-4));
        vec3 add = near * FxBallLight[i].rgb * (r * r / d2) * (1.0 - smoothstep(0.25 * reach, reach, d2));
        sum += add / (1.0 + dot(add, LUMA) / max(FxBallLight[i].w, 1e-4));
    }
    return sum;
}

// light of a burning city from below at point p (from the camera): flames from the whole area ~2h wide under it,
// by half: a particle is lit from below only on one side; near the ground — stronger, higher up the
// smoke between them dims it
vec3 firelight(sampler2D map, vec3 at, mat4 F, vec3 p) {
    if (F[0].x <= 0.0) return vec3(0.0);
    float h = p.y - at.y;
    float flame = textureLod(map, fireUv(at, F, p.xz), fireGlowLod(h, F[0].y)).r;
    return F[3].rgb * (0.5 * F[1].w * flame * exp(-max(h, 0.0) / F[0].z));
}

void main() {
    vec4 view = ModelViewMat * vec4(Position, 1.0);
    gl_Position = ProjMat * view;
    vec4 clip = vec4(1.0);
    int quad = gl_VertexID / 4;
    quadPlace = float(quad);
    if (FxHalfClip.x > 0.5) {
        vec4 r = texelFetch(HalfRect, ivec2(quad % 1024, quad / 1024 + int(FxHalfClip.y)), 0);
        clip = vec4(gl_Position.x - r.x * gl_Position.w, r.z * gl_Position.w - gl_Position.x, gl_Position.y - r.y * gl_Position.w,
                r.w * gl_Position.w - gl_Position.y);
    }
    gl_ClipDistance[0] = clip.x;
    gl_ClipDistance[1] = clip.y;
    gl_ClipDistance[2] = clip.z;
    gl_ClipDistance[3] = clip.w;
    texCoord0 = UV0;
    bool veil = abs(Normal.y - VEIL_MODE) < 0.004;
    bool ribbon = abs(Normal.y - RIBBON_MODE) < 0.004;
    float unfold = max(float(UV1.y) / 32767.0, 1e-4);
    // Glow-spot UV2 stores its light (FxBloom.magnitude), not lightmap coordinates; the veil's, where its matter
    // lies (its light is open sky)
    ivec2 lightmap = veil ? ivec2(0, 240) : UV2;
    // a ribbon's light levels are 4 bits each in UV2.x's low byte (FarSprites.sunWord)
    if (ribbon) lightmap = ivec2((UV2.x & 15) * 16, ((UV2.x >> 4) & 15) * 16);
    float glows = Emit;
    if (ribbon) glows = 0.0;
    vec4 light = Normal.y < -0.5 || glows > 129.5 ? vec4(1.0) : texelFetch(Sampler2, lightmap / 16, 0);
    if (Normal.y > -0.5 && glows < 129.5 && any(lessThan(lightmap, ivec2(240)))) {
        // Sky share at this point (sky 0..15): tint it like material under open sky, leaving block light unchanged.
        light.rgb *= mix(vec3(1.0), FxSkyFix, float(lightmap.y) / 240.0);
        // Add fireball light to the lightmap relative to open-sky light on screen, capped at daylight brightness.
        // The screen cannot show more; self-lit material (FULL_BRIGHT) does not receive it.
        vec3 add = balls(Position / unfold, ribbon && Emit > 0.5 ? RIBBON_TAU_MIN * exp((Emit - 1.0) * RIBBON_TAU_STEP) * smoothstep(16.0, 48.0, 4.0 * pow(64.0, Normal.z)) : 0.0);
        add += firelight(Sampler7, PallFireAt0, PallFire0, Position / unfold) + firelight(Sampler8, PallFireAt1, PallFire1, Position / unfold);
        light.rgb += add / max(1.0, dot(add, LUMA));
    }
    tubeA = vec4(0.0);
    tubeB = vec4(0.0);
    tubeAt = vec4(0.0);
    tubeOn = vec4(0.0);
    tubeLook = vec4(0.0);
    tubeAlbedo = vec3(0.0);
    tubeGlow = vec3(0.0);
    tubeVeil = vec4(0.0);
    tubeSky = 0.0;
    vec3 place = Position / unfold;
    if (abs(Normal.y - TUBE_MODE) < 0.004) {
        int first = int(UV0.x + 0.5) * TUBE_TEXELS;
        tubeA = tubeTexel(first);
        tubeB = tubeTexel(first + 1);
        tubeAt = tubeTexel(first + 2);
        tubeOn = tubeTexel(first + 3);
        vec4 rest = tubeTexel(first + 4);
        int tint = int(rest.w + 0.5);
        tubeLook = vec4(rest.x, fract(rest.y), rest.z, floor(rest.y) / 255.0);
        tubeAlbedo = vec3(float(tint & 255), float((tint >> 8) & 255), float((tint >> 16) & 255)) / 255.0;
        place = 0.5 * (tubeA.xyz + tubeB.xyz);
        // what the light map gives here is parted: the open sky's share goes to the sun and the sky, the rest is lamps' and fires'
        vec3 full = texelFetch(Sampler2, ivec2(0, 15), 0).rgb, under = texelFetch(Sampler2, ivec2(0, UV2.y / 16), 0).rgb;
        vec3 here = texelFetch(Sampler2, UV2 / 16, 0).rgb;
        tubeSky = pow(clamp(dot(under, LUMA) / max(dot(full, LUMA), 1e-3), 0.0, 1.0), 2.2);
        float width = 1.1775 * (tubeA.w + tubeB.w), thick = 0.39894228 * (tubeAt.w + tubeOn.w) / (tubeA.w + tubeB.w);
        vec3 add = balls(place, thick * smoothstep(16.0, 48.0, width)) + firelight(Sampler7, PallFireAt0, PallFire0, place) + firelight(Sampler8, PallFireAt1, PallFire1, place);
        here += add / max(1.0, dot(add, LUMA));
        tubeGlow = max(pow(here, vec3(2.2)) - pow(under, vec3(2.2)), vec3(0.0));
        float away = length(place);
        float air = exp(-away * (TubeAir.x * tubeAlong(place.y * TubeAir.w) + TubeAir.y + TubeAir.z));
        vec3 veil = mix(TubeHaze.rgb, TubeNear.rgb, air);
        if (TubeFog.y > 0.0) air *= 1.0 - smoothstep(TubeFog.x, TubeFog.y, mix(away, max(length(place.xz), abs(place.y)), step(0.5, TubeFog.z)));
        tubeVeil = vec4(veil * (1.0 - air), air);
    }
    // glare and veil at the eye are cut by nothing in front of them: they are visible as far as the source itself is
    // visible in the frame
    float seen = 1.0;
    if (UV1.x < 0 && FxProbes > 0.5) {
        int i = -UV1.x - 1, w = textureSize(Sampler4, 0).x;
        seen = texelFetch(Sampler4, ivec2(i % w, i / w), 0).r;
    }
    vertexColor = vec4(Color.rgb * light.rgb, Color.a) * seen;
    if (abs(Normal.y - TUBE_MODE) < 0.004) vertexColor = Color;    // a tube works its light out itself
    // true distance along the view axis — the point moved nearer is taken back
    viewDistance = -view.z / unfold;
    softness = float(max(UV1.x, 0)) / 16.0;
    fog = Normal.x;
    nearest = Normal.y;
    opacity = Normal.z;
    emitGain = 0.0;
    emitSpot = 0.0;
    ribbonLook = vec3(0.0);
    ribbonTau = 0.0;
    ribbonEdge = 1.0;
    ribbonSunAcross = vec3(0.0);
    if (ribbon) {
        ribbonLook = vec3(Look.x / 255.0, (Look.y + 256.0 * Look.z) / 20.0, Look.w);
        if (Emit > 0.5) ribbonTau = RIBBON_TAU_MIN * exp((Emit - 1.0) * RIBBON_TAU_STEP);
        ribbonEdge = clamp(sqrt(2.0 * log(max(ribbonTau, RIBBON_EDGE_TAU) / RIBBON_EDGE_TAU)), RIBBON_EDGE_MIN, RIBBON_EDGE_MAX);
    }
    // a fireball: the share of it melted into its smoke (FxQuads.fireballMix)
    if (Normal.y > 0.55 && Normal.y < 0.68) ribbonLook.x = Look.x / 255.0;

    if (ribbon) ribbonSunAcross = vec3(float(((UV2.y & 255) ^ 128) - 128) / 127.0, float(UV2.x >> 8) / 127.0, float(UV2.y >> 8) / 127.0);
    veilNearDepth = 0.0;
    veilAheadDepth = 0.0;
    veilNearWidth = 0.0;
    veilMiddle = 0.0;
    veilWidth = 0.0;
    if (veil) {
        float depth = -log(max(1.0 - Color.a, 1e-3)) * pow(1000.0, Normal.x);
        veilNearDepth = Normal.z * depth;
        veilAheadDepth = depth - veilNearDepth;
        veilNearWidth = softness * veilNearDepth;
        veilMiddle = float(UV2.x) / 4.0 * veilAheadDepth;
        veilWidth = float(UV2.y) / 4.0 * veilAheadDepth;
    }
    if (!ribbon && Emit > 129.5) {
        emitSpot = 1.0;
        emitGain = 1.0;
        // spot light is linear: hue — in the vertex colour, magnitude — in UV2.x, covered share — in UV2.y
        // (FxBloom.magnitude)
        vertexColor = vec4(Color.rgb * bloomMag(float(UV2.x)), bloomMag(float(UV2.y)));
    } else if (!ribbon && Emit > 1.5) {
        emitGain = bloomGain(Emit - 2.0);
    }
    // a spot — only in the glow pass; a square that glows by spots — only in the layer: the other one is beyond the
    // frame
    bool glowPass = FxGlowPass.x > 0.5;
    if (!ribbon && ((Emit > 129.5 && !glowPass) || (Emit > 0.5 && Emit < 1.5 && glowPass))) gl_Position = vec4(2.0, 2.0, 2.0, 1.0);
    // glare and veil with a probe have it already (fx_probe): light at the eye comes from the source, not from the corners of its square
    nukeFront = 1.0;
    if (NukeOn > 0.5 && (UV1.x >= 0 || FxProbes < 0.5)) {
        vec3 p = place;
        float len = length(p);
        if (len > 1e-3) nukeFront = nukeThrough(NukeAt, NukeLook, NukeShell, p / len, len, false);
    }
    eyeAt = Position / unfold;
}
