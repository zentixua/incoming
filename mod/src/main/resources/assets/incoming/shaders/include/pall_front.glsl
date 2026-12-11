// Nuclear pall and strike smoke before a point: noiseless mean field (pall.glsl: import before this file), shared code/numbers for layer quads
// (fx.vsh: quad behind pall) and source probes (fx_probe: glare/veil behind dust), supplied
// by PallPass.bindFront. Frame mushrooms (mushroom.glsl) use own field separately; probes exclude own cap.

// pall (pall.glsl, PallPass): field table, detonation slots, bounds, mean light (w: 1 if pall in frame)
uniform sampler2D Sampler5;
uniform mat4 PallSlot0;
uniform mat4 PallSlot1;
uniform vec3 PallMin;
uniform vec3 PallMax;
uniform vec4 PallAmbient;
// frame air (pall.glsl: pallAir)
uniform vec4 PallAir;
// terrain/water under both slots' pall, one texture (pall.glsl: pallGroundUv), and their parameters: pall matter before point
uniform sampler2D Sampler9;
uniform vec4 PallGround0;
uniform vec4 PallGround1;
// slot Wilson cloud (client/nuclear/BlastWall)
uniform vec4 PallWilson0;
uniform vec4 PallWilson1;
// frame mushrooms (mushroom.glsl, MushroomField): mushroom occlusion before point
uniform sampler2D Sampler11;
// eye-local outdoor air (pall.glsl: pallOpen, client/fx/layer/OpenAir); own texture unit
uniform sampler3D PallOpen;
uniform vec4 PallOpenAt;
uniform vec3 PallOpenWrap;

// the dust pass's resolved atlas (DustWallPass), its divisor (0 — no dust pass this frame) and view
uniform sampler2D Sampler10;
#moj_import <incoming:wall_layer.glsl>
uniform mat4 DwViewProj;
uniform float DwDiv;

// Share of light from eye-relative p that the dust pass's ground dust in front of it passes (wallTo at p's depth); outside the
// atlas, 1
float dustWallThrough(sampler2D scene, vec3 p) {
    if (DwDiv <= 0.0) return 1.0;
    vec4 clip = DwViewProj * vec4(p, 1.0);
    if (clip.w <= 0.0) return 1.0;
    vec2 uv = clip.xy / clip.w * 0.5 + 0.5;
    if (any(lessThan(uv, vec2(0.0))) || any(greaterThanEqual(uv, vec2(1.0)))) return 1.0;
    ivec2 size = textureSize(scene, 0);
    vec2 pixel = uv * vec2(size);
    float here = pallScene(texelFetch(scene, ivec2(pixel), 0).r);
    return wallTo(wallLayer(Sampler10, scene, pixel, here, DwDiv), clip.w).a;
}

// the screen grid of the strike volumes (fx_hero_froxel, PallPass): its sums (froxelNear: light, rgb, and the share still seen
// from the eye, a) on their own texture unit, their slicing as PallFroxel's (cell width in full-frame pixels, first boundary, far
// boundary; w 1: a grid this frame, 2: a grid, and layer quads veiled by its cells' mean, DustWallDiag.heroFront) and the full
// frame's size in pixels
uniform sampler2D HeroFront;
uniform vec4 HeroFrontF;
uniform vec2 HeroFrontFrame;

// Share of light from eye-relative p that the strike volumes in front of it pass: the screen grid's sums at p's pixel and view
// depth, as the volumes' ray reads them (heroGridTo; the cells' mean, not the carve's billows). Without a grid this frame, 1
float heroFrontThrough(vec3 p) {
    if (HeroFrontF.w < 0.5) return 1.0;
    vec4 clip = DwViewProj * vec4(p, 1.0);
    if (clip.w <= 0.0) return 1.0;
    vec2 uv = clamp(clip.xy / clip.w * 0.5 + 0.5, vec2(0.0), vec2(1.0));
    return clamp(froxelNear(HeroFront, HeroFrontF, uv * HeroFrontFrame, clip.w).a, 0.0, 1.0);
}

// Share of the strike volumes' optical depth at eye-relative p's pixel that lies in front of p: the screen grid's depth at p over
// its depth up to the world behind that pixel (scene: Sampler1 distance). The grid gives where along the ray the matter lies, never
// how much: its 12-16 px cells hold a cell's average, so a layer quad veiled by the cells' amount inside a billowed cloud drew the
// cells' flat light with its own straight edges (the column's foot in its launch cloud). fx.fsh takes the amount at the quad's
// own pixel, the frame's transmittance there as the carve resolves it, and veils the quad by this share of it. Below 0: no
// strike volume at the pixel (nothing veils the quad)
float heroFrontShare(sampler2D scene, vec3 p) {
    if (HeroFrontF.w < 0.5 || HeroFrontF.w > 1.5) return -1.0;
    vec4 clip = DwViewProj * vec4(p, 1.0);
    float len = length(p);
    if (clip.w <= 0.0 || len < 1e-3) return -1.0;
    vec2 uv = clamp(clip.xy / clip.w * 0.5 + 0.5, vec2(0.0), vec2(1.0));
    vec2 pixel = uv * HeroFrontFrame;
    float whole = clamp(froxelNear(HeroFront, HeroFrontF, pixel, HeroFrontF.z).a, 0.0, 1.0);
    if (whole > 0.999) return -1.0;
    // the world behind the pixel, as view-axis depth along p's ray (clip.w / len: axis depth per metre of distance)
    ivec2 size = textureSize(scene, 0);
    float world = pallScene(texelFetch(scene, ivec2(min(uv * vec2(size), vec2(size - 1))), 0).r) * clip.w / len;
    float behind = clamp(froxelNear(HeroFront, HeroFrontF, pixel, min(world, HeroFrontF.z)).a, 0.0, 1.0);
    float before = clamp(froxelNear(HeroFront, HeroFrontF, pixel, clip.w).a, 0.0, 1.0);
    if (!(world > clip.w) || behind > 0.999) behind = whole;
    return clamp(log(max(before, 1e-6)) / log(min(behind, 0.999)), 0.0, 1.0);
}

// outdoor-air share at p (pall.glsl: pallOpen), outside-window terrain from first available slot map
float pallOpenHere(vec3 p) {
    if (PallSlot0[1].w > 0.5) return pallOpen(PallOpen, PallOpenAt, PallOpenWrap, Sampler9, PallSlot0, PallGround0, p);
    return pallOpen(PallOpen, PallOpenAt, PallOpenWrap, Sampler9, PallSlot1, PallGround1, p);
}

// Slot Wilson cloud before point (up to end): transmittance of both ray crossings
float pallWilsonThrough(mat4 S, vec4 L, vec3 dir, float end) {
    vec4 w = pallWilson(S, L, dir, end);
    return exp(-w.y - w.w);
}

// Pall transmittance between eye and point dir·len (without mushrooms): six noiseless-field steps of the haze (noise mean
// equals field), the Wilson cloud over its ray crossings, and the dust pass's ground dust (dustWallThrough). Real
// transmittance: haze in front of pall shows the air's own light in the pall frame (fx_pall: passMatter), it never makes the
// pall transparent to what lies behind it.
float pallThrough(sampler2D scene, vec3 dir, float len) {
    if (PallAmbient.w < 0.5) return 1.0;
    vec2 span = pallBox(dir, PallMin, PallMax);
    float t0 = span.x, t1 = min(span.y, len);
    float through = dustWallThrough(scene, dir * len);
    if (t1 <= t0) return through;
    float ds = (t1 - t0) / 6.0;
    for (int i = 0; i < 6; i++) {
        float t = t0 + (float(i) + 0.5) * ds, tau = 0.0;
        vec3 q = dir * t;
        if (PallSlot0[1].w > 0.5) {
            PallAt f = pallField(Sampler5, Sampler9, PallSlot0, PallGround0, q, pallRelief(Sampler9, PallSlot0, PallGround0, q.xz));
            tau += f.sigma * ds;
        }
        if (PallSlot1[1].w > 0.5) {
            PallAt f = pallField(Sampler5, Sampler9, PallSlot1, PallGround1, q, pallRelief(Sampler9, PallSlot1, PallGround1, q.xz));
            tau += f.sigma * ds;
        }
        through *= exp(-tau * pallOpenHere(q));
    }
    return through * pallWilsonThrough(PallSlot0, PallWilson0, dir, t1) * pallWilsonThrough(PallSlot1, PallWilson1, dir, t1);
}
