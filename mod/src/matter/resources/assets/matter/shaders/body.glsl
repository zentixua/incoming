// Moving solids (solid.csh) in the programs of the flow. SOLID: one stands among the bricks. A holds what the blocks and the bodies leave open of a
// face, BODY what the bodies take of what the blocks leave: the flux of a face with a body is that of its whole width.
#ifdef SOLID
layout(binding = 8) uniform sampler3D BODY;
bool bodied(int b) { return (br[b].base.w & 2) != 0; }
// The openness the blocks leave.
vec4 whole(int b, ivec3 t, vec4 a) { if (bodied(b)) a.xyz += texelFetch(BODY, t, 0).xyz; return a; }
// Share of it that no body takes: the air there answers the pressure.
vec3 airy(int b, vec4 a, vec4 w) { return bodied(b) ? a.xyz / max(w.xyz, vec3(1e-3)) : vec3(1); }
uniform float LIMIT;         // of the air in a brick with a body, m/s: a net under the pressure, never met by sound numbers
#else
#define whole(b, t, a) (a)
#define airy(b, a, w) vec3(1)
#endif
