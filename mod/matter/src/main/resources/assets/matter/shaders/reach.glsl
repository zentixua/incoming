uniform float REACH;                        // as far as matter is drawn, m
uniform vec4 CLOSES;                        // the fog that closes the edge of the drawn land: start, end (past everything: none), 1 for an upright drum; from where on rays pass that land (MatterEngine.edge)
// How far off the game's fog takes a place r m along the ray. By the place, not by d alone: what is the same all along a ray the compiler keeps through the march, and that took its program with VAST from 128 registers to 144.
float fogged(float r, vec3 d) { vec3 p = d * r; return CLOSES.z > .5 ? max(length(p.xz), abs(p.y)) : length(p); }
// Share of what stands there that this fog hides, as the game's own shaders have it.
float faded(float r, vec3 d) { return smoothstep(CLOSES.x, CLOSES.y, fogged(r, d)); }
// DIST holds depth along the view's axis (SceneDepth); the matter is measured along the ray. d: the ray, length 1.
float solid(float depth, vec3 d) { vec4 a = RAYS * vec4(0., 0., 1., 1.); return depth / max(dot(d, normalize(a.xyz / a.w)), .05); }
// What ends the matter's rays. Not the last of the drawn land: the eye sees the sky's colour there, and smoke beyond had a hole in it. composite.csh lays that land over the smoke, by what the fog leaves of it.
float reach(float depth, vec3 d) { float r = solid(depth, d); return fogged(r, d) > CLOSES.w ? 1e9 : r; }
