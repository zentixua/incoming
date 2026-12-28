// Bodies of gas so hot that it shines (MatterEngine.hot): middle and radius, 0: none and none after it; temperature where no air is mixed in yet, K, and its buoyancy there, m/s2; how far the skin has come apart, 0 to 1 (march.csh, TORN).
// Among them LIGHT.w is not the light of the ground but the temperature of the matter, over HOTTEST: with the heat, not with the density, or the cells showed as steps where the matter ends.
#ifndef HOTS
#define HOTS 4
#endif
uniform vec4 HOT[HOTS], CORE[HOTS];
const float HOTTEST = 5000.;
// How far a place is from the middle of one, of its radius.
float afar(int b, vec3 p) { return distance(p, HOT[b].xyz) / HOT[b].w; }
// Share of a place so far whose LIGHT.w is the temperature, not the light of the ground.
float inHot(float afar) { return 1. - smoothstep(1.25, 1.4, afar); }
// Share of it that shines: only where LIGHT.w is all temperature. In the rim it is part the light of the ground, and read as heat that was a ring of fire round any lump that stood out through it.
float shines(float afar) { return 1. - smoothstep(1.1, 1.25, afar); }
