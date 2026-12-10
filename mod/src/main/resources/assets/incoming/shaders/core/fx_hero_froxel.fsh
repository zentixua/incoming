#version 150
// The screen grid of the conventional volumes (fx_pall.glsl PALL_HERO_GRID, hero.glsl heroGridCell): every volume but the near
// few the per-pixel ray marches (HeroTiles), in the near volume's froxels, for frames with nothing else for the pall
#define PALL_HERO
#define PALL_HERO_GRID
uniform float PallHeroes;
// density samples a pixel of the conventional volumes takes in all (unused here: hero.glsl declares it for the ray)
uniform float PallHeroBudget;
uniform vec3 HeroSky;
uniform sampler2D HeroLight;
uniform float HeroLightReady;
// the previous medium volume's far boundary (its own slicing: HeroTiles.gridFar of the previous frame), and y 1 when the previous
// frame's sums (Sampler3) are the grid's: its cells hidden behind them keep their value; z 1 when Sampler4 holds the previous
// cells' history lengths (fx_pall.glsl PALL_HERO_GRID fragAge)
uniform vec4 HeroGridPrev;
#moj_import <incoming:fx_pall.glsl>
