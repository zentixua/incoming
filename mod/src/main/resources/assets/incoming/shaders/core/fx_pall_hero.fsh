#version 150
// diagnostics (left at 0 by the game, set by the repository's shader checks: a cost split of the ray): a sum of 1 no mushroom steps, 2 no storm frame,
// 4 no smoke steps, 8 no pall steps; 0 the picture
#define PALL_RAY_DIAG
uniform float PallRayDiag;
// 1: Sampler0 is the dust wave's ray end (DustWallPass.limit), its g the depth behind which the dust lets DUST_SEEN_T through
#define PALL_DUST_SEEN
uniform float PallDustSeen;

// hero volumes of young blast clouds (hero.glsl): this program draws them alone, for frames with no other pall matter
// (PallPass.Frame.heroesOnly): the general ray holds every nuclear part too, and its registers (AMD: 256 VGPRs and scratch)
// leave the volumes' list walk and texture reads few waves to hide their latency in
#define PALL_HERO
#define PALL_HERO_ONLY
uniform float PallHeroes;
// density samples a pixel of the conventional volumes takes in all (PallPass.Quality.heroSamples × the rung's ray steps)
uniform float PallHeroBudget;
// sky light on hero volumes, linear (PallPass.Frame.heroSky: the puffs' open-sky law)
uniform vec3 HeroSky;
// the volumes' light cache (hero.glsl heroLit, PallPass.HERO_LIGHT_UNIT) and whether it holds this frame's
uniform sampler2D HeroLight;
uniform float HeroLightReady;
// the screen grid's sums (fx_pall_froxel_sum over fx_hero_froxel) on Sampler10 (the mushrooms' depth grid, which a frame of the
// volumes alone has none of: a sampler of its own took the program to 17, past the 16 every driver has), its slicing as PallFroxel
// (cell width, first boundary, far boundary) and whether this frame has one (hero.glsl heroGridTo)
#define HeroGrid Sampler10
uniform vec4 HeroGridF;
uniform float HeroGridOn;
#moj_import <incoming:fx_pall.glsl>
