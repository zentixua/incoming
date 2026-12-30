// Effects layer (client/fx/layer): smoke, flames, sparks, flashes and everything distant in one pass after the world.
in vec3 Position;
in vec2 UV0;
// light already multiplied by opacity; alpha — how much of what is behind the particle is covered
in vec4 Color;
// x: softness of the edge at terrain, blocks × 16 (below zero — light at the eye from a source: minus the number of its
// probe,
// SourceProbes); y: how many times the point is moved nearer (beyond the far plane), × 32767
in ivec2 UV1;
// World lightmap (a glow spot carries its own numbers here)
in ivec2 UV2;
// x: Minecraft fog 0..1; y: 1 — particle (by the nearest pixel, as from the Minecraft atlas; 112/127 — a smoke particle,
// smooth when magnified, FxQuads.softTexels), −1 — a far-model atlas tile (the light is already in it), ½ — halo far/glow
// (large — by formula, fx.fsh), ⅝ — fire frames; z: opacity of a particle without texture, for fire — a mix of frames
in vec3 Normal;
// glow (FxBloom, FxQuads.emission): byte Emit — bloom.glsl
in float Emit;
// FxQuads.LOOK: x — how much of a fireball is melted into its smoke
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
// fireballs of the frame (nuke.glsl), 1: there are some
uniform float NukeOn;
uniform mat4 NukeAt;
uniform mat4 NukeLook;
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
// how much the balls between the eye and the square pass (their light: fx.fsh, by their picture)
out float nukeFront;
// the square's place relative to the eye (fx.fsh: the matter engine's front)
out vec3 eyeAt;
// a fireball: the share of it melted into its smoke, 0…1
out float melted;
// glow: how many times the light is brighter than shown; 0 — does not glow
out float emitGain;
// 1 — spot of a small glowing thing (FxQuads, FxBloom.spots): halo by formula, light linear
out float emitSpot;
// light of a burning city from below at point p (from the camera): flames from the whole area ~2h wide under it,
// by half: a particle is lit from below only on one side; near the ground — stronger, higher up the
// smoke between them dims it
vec3 firelight(sampler2D map, vec3 at, mat4 F, vec3 p) {
    if (F[0].x <= 0.0) return vec3(0.0);
    float h = p.y - at.y;
    float flame = textureLod(map, fireUv(at, F, p.xz), fireGlowLod(h, F[0].y)).r;
    return F[3].rgb * (0.5 * F[1].w * flame * exp(-max(h, 0.0) / F[0].z));
}

// how many times the point is moved nearer
float layerUnfold() {
    return max(float(UV1.y) / 32767.0, 1e-4);
}

// A corner of a square; place: where its matter stands from the eye, a smoke tube's own (fx.vsh)
void layerCorner(bool tube, vec3 place) {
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
    float unfold = layerUnfold();
    // Glow-spot UV2 stores its light (FxBloom.magnitude), not lightmap coordinates
    vec4 light = Normal.y < -0.5 || Emit > 129.5 ? vec4(1.0) : texelFetch(Sampler2, UV2 / 16, 0);
    if (Normal.y > -0.5 && Emit < 129.5 && any(lessThan(UV2, ivec2(240)))) {
        // Sky share at this point (sky 0..15): tint it like material under open sky, leaving block light unchanged.
        light.rgb *= mix(vec3(1.0), FxSkyFix, float(UV2.y) / 240.0);
        // Add fireball light to the lightmap relative to open-sky light on screen, capped at daylight brightness.
        // The screen cannot show more; self-lit material (FULL_BRIGHT) does not receive it.
        vec3 add = balls(Position / unfold, 0.0);
        add += firelight(Sampler7, PallFireAt0, PallFire0, Position / unfold) + firelight(Sampler8, PallFireAt1, PallFire1, Position / unfold);
        light.rgb += add / max(1.0, dot(add, LUMA));
    }
    // glare and veil at the eye are cut by nothing in front of them: they are visible as far as the source itself is
    // visible in the frame
    float seen = 1.0;
    if (UV1.x < 0 && FxProbes > 0.5) {
        int i = -UV1.x - 1, w = textureSize(Sampler4, 0).x;
        seen = texelFetch(Sampler4, ivec2(i % w, i / w), 0).r;
    }
    vertexColor = vec4(Color.rgb * light.rgb, Color.a) * seen;
    if (tube) vertexColor = Color;    // a tube works its light out itself
    // true distance along the view axis — the point moved nearer is taken back
    viewDistance = -view.z / unfold;
    softness = float(max(UV1.x, 0)) / 16.0;
    fog = Normal.x;
    nearest = Normal.y;
    opacity = Normal.z;
    emitGain = 0.0;
    emitSpot = 0.0;
    melted = 0.0;
    if (Normal.y > 0.55 && Normal.y < 0.68) melted = Look.x / 255.0;
    if (Emit > 129.5) {
        emitSpot = 1.0;
        emitGain = 1.0;
        // spot light is linear: hue — in the vertex colour, magnitude — in UV2.x, covered share — in UV2.y
        // (FxBloom.magnitude)
        vertexColor = vec4(Color.rgb * bloomMag(float(UV2.x)), bloomMag(float(UV2.y)));
    } else if (Emit > 1.5) {
        emitGain = bloomGain(Emit - 2.0);
    }
    // a spot — only in the glow pass; a square that glows by spots — only in the layer: the other one is beyond the
    // frame
    bool glowPass = FxGlowPass.x > 0.5;
    if ((Emit > 129.5 && !glowPass) || (Emit > 0.5 && Emit < 1.5 && glowPass)) gl_Position = vec4(2.0, 2.0, 2.0, 1.0);
    // glare and veil with a probe have it already (fx_probe): light at the eye comes from the source, not from the corners of its square
    nukeFront = 1.0;
    if (NukeOn > 0.5 && (UV1.x >= 0 || FxProbes < 0.5)) {
        vec3 p = place;
        float len = length(p);
        if (len > 1e-3) nukeFront = nukeThrough(NukeAt, NukeLook, p / len, len, false);
    }
    eyeAt = Position / unfold;
}
