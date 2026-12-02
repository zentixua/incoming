#version 150
// The conventional volumes' light cache (hero.glsl heroLightDepths): every volume's envelope depths toward its lights at its
// HERO_LIGHT_N³ nodes, once a frame (PallPass)
#define PALL_HERO
#define PALL_HERO_LIGHT
uniform float PallHeroes;
uniform vec3 HeroSky;
// the volumes' light cache (hero.glsl heroLit, PallPass.HERO_LIGHT_UNIT) and whether it holds this frame's
uniform sampler2D HeroLight;
uniform float HeroLightReady;
#moj_import <incoming:fx_pall.glsl>
