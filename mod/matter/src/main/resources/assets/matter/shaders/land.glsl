// The land a front's bank lies on. Each place has its own, for good: by one height for the whole front the wall and its murk went up and down as one with every hill the front ran over on the way to the eye.
// The bank's dust is heavier than air: it fills the low ground, its top is nearly even, and a hill higher than it stands out of it as out of clouds. So its height is told from a level, that of the lower ground of the country round, and not from the ground under it.
layout(binding = 14) uniform sampler2DArray LAND;                  // Country.java: the level and the ground itself, smoothed over a cell, both over BARE, m; whole before the front comes
uniform vec4 LANDS;                                                 // the burst, across, m; 1 / the map's width, 1/m; the front's layer
uniform float BARE;                                                 // height of the ground at the burst, m
float land_ = 0., soil_ = 0.;                                       // the level and the ground of the sample, read once for all that asks: what is some metres off takes them too
vec2 lands(vec2 x) { return textureLod(LAND, vec3((x - LANDS.xy) * LANDS.z + .5, LANDS.w), 0.).xy + BARE; }
float land(vec2 x) { return lands(x).x; }
