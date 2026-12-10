// The strike volumes' screen grid in front of a place (pall.glsl froxelNear: import before this file). Layer quads read it per
// fragment (fx.fsh), probes at their source (fx_probe through pall_front.glsl heroFrontThrough)

// the screen grid of the strike volumes (fx_hero_froxel, PallPass): its sums (froxelNear: light, rgb, and the share still seen
// from the eye, a) on their own texture unit, their slicing as PallFroxel's (cell width in full-frame pixels, first boundary, far
// boundary; w 1: a grid this frame) and the full frame's size in pixels
uniform sampler2D HeroFront;
uniform vec4 HeroFrontF;
uniform vec2 HeroFrontFrame;

// Share of light from a place, given as its clip position by DwViewProj (x, y, w), that the strike volumes in front of it pass: the
// screen grid's sums at its pixel and view depth, as the volumes' ray reads them (heroGridTo; the cells' mean, not the carve's
// billows). Without a grid this frame, or behind the eye, 1
float heroFrontAt(vec3 clip) {
    if (HeroFrontF.w < 0.5 || clip.z <= 0.0) return 1.0;
    vec2 uv = clamp(clip.xy / clip.z * 0.5 + 0.5, vec2(0.0), vec2(1.0));
    return clamp(froxelNear(HeroFront, HeroFrontF, uv * HeroFrontFrame, clip.z).a, 0.0, 1.0);
}
