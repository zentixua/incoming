// Nuclear pall and strike smoke before a point: shared code/numbers (pall.glsl: import before this file) for layer quads
// (fx.vsh: quad behind pall) and source probes (fx_probe: glare/veil behind it), supplied
// by PallPass.bindFront. Frame mushrooms (mushroom.glsl) use own field separately; probes exclude own cap.

// pall (pall.glsl, PallPass): detonation slots, bounds, mean light (w: 1 if pall in frame)
uniform mat4 PallSlot0;
uniform mat4 PallSlot1;
uniform vec3 PallMin;
uniform vec3 PallMax;
uniform vec4 PallAmbient;
// frame air (pall.glsl: pallAir)
uniform vec4 PallAir;
// slot Wilson cloud (client/nuclear/BlastWall)
uniform vec4 PallWilson0;
uniform vec4 PallWilson1;
// frame mushrooms (mushroom.glsl, MushroomField): mushroom occlusion before point
uniform sampler2D Sampler11;
// this frame's view
uniform mat4 PallViewProj;

// the screen grid of the strike volumes (fx_hero_froxel, PallPass): its sums (froxelNear: light, rgb, and the share still seen
// from the eye, a) on their own texture unit, their slicing as PallFroxel's (cell width in full-frame pixels, first boundary, far
// boundary; w 1: a grid this frame, 2: a grid, and layer quads veiled by its cells' mean, PallDiag.heroFront) and the full
// frame's size in pixels
uniform sampler2D HeroFront;
uniform vec4 HeroFrontF;
uniform vec2 HeroFrontFrame;

// Share of light from eye-relative p that the strike volumes in front of it pass: the screen grid's sums at p's pixel and view
// depth, as the volumes' ray reads them (heroGridTo; the cells' mean, not the carve's billows). Without a grid this frame, 1.
// Source probes take it; layer quads take the frame's own transmittance at their pixel (fx.fsh heroFront), this only as the
// diagnostic PallDiag.heroFront 0
float heroFrontThrough(vec3 p) {
    if (HeroFrontF.w < 0.5) return 1.0;
    vec4 clip = PallViewProj * vec4(p, 1.0);
    if (clip.w <= 0.0) return 1.0;
    vec2 uv = clamp(clip.xy / clip.w * 0.5 + 0.5, vec2(0.0), vec2(1.0));
    return clamp(froxelNear(HeroFront, HeroFrontF, uv * HeroFrontFrame, clip.w).a, 0.0, 1.0);
}

// Slot Wilson cloud before point (up to end): transmittance of both ray crossings
float pallWilsonThrough(mat4 S, vec4 L, vec3 dir, float end) {
    vec4 w = pallWilson(S, L, dir, end);
    return exp(-w.y - w.w);
}

// Pall transmittance between eye and point dir·len (without mushrooms): the Wilson cloud over its ray crossings
float pallThrough(vec3 dir, float len) {
    if (PallAmbient.w < 0.5) return 1.0;
    vec2 span = pallBox(dir, PallMin, PallMax);
    float t1 = min(span.y, len);
    if (t1 <= span.x) return 1.0;
    return pallWilsonThrough(PallSlot0, PallWilson0, dir, t1) * pallWilsonThrough(PallSlot1, PallWilson1, dir, t1);
}
