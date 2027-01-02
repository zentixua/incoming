#version 150
// diagnostics (left at 0 by the game, set by the repository's shader checks: a cost split of the ray): a sum of 1 no mushroom steps, 2 no storm frame,
// 4 no smoke steps, 8 no pall steps; 0 the picture
#define PALL_RAY_DIAG
uniform float PallRayDiag;
// 1: Sampler0 is the dust wave's ray end (DustWallPass.limit), its g the depth behind which the dust lets DUST_SEEN_T through
#define PALL_DUST_SEEN
uniform float PallDustSeen;

// hero volumes of young blast clouds (hero.glsl): the general ray only
#define PALL_HERO
uniform float PallHeroes;
// density samples a pixel of the conventional volumes takes in all (PallPass.Quality.heroSamples × the rung's ray steps)
uniform float PallHeroBudget;
// sky light on hero volumes, linear (PallPass.Frame.heroSky: the puffs' open-sky law)
uniform vec3 HeroSky;
// the volumes' light cache (hero.glsl heroLit, PallPass.HERO_LIGHT_UNIT) and whether it holds this frame's
uniform sampler2D HeroLight;
uniform float HeroLightReady;
#moj_import <incoming:fx_pall.glsl>
