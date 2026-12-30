#include common
#include page
// The grains of a window (grains.csh) as the picture asks for them: how much denser the dust is here than its cell's mean, and how far there are grains to say so.
layout(local_size_x = 8, local_size_y = 8, local_size_z = 8) in;
#if defined(TOLD)
layout(rg8, binding = 0) uniform writeonly image3D O;
#else
layout(r16f, binding = 0) uniform writeonly image3D O;
#endif
layout(std430, binding = 7) readonly buffer Counts { uint sum[]; };
layout(binding = 0) uniform sampler3D G;                            // the grains' density, 1 as they lie in the ground; its levels are their means over 2, 4, ... cells
uniform int LAYER, SLOT, LEVEL; uniform ivec3 SIDE; uniform vec4 WINDOW; uniform float NORM;
const float WIDEST = 4.;                                          // m: in wider cells their own mean would show them as squares
const float FAINT = .015;                                           // density at which a grain more or less says nothing
void main() {
    ivec3 c = ivec3(gl_GlobalInvocationID); if (any(greaterThanEqual(c, SIDE))) return;
#if defined(MEAN)
    // its next level, the mean of eight cells of the one before: a driver may make the levels of a volume on the processor, and the frame waits for it
    imageStore(O, c, vec4(textureLod(G, (vec3(c) + .5) / vec3(SIDE), float(LEVEL - 1)).r));
#elif !defined(TOLD)
    imageStore(O, c, vec4(float(sum[(c.z * SIDE.y + c.y) * SIDE.x + c.x]) * NORM));
#else
    vec3 uv = (vec3(c) + .5) / vec3(SIDE); float g = 0.; for (int n = 0; n < 8; n++) g += .125 * textureLod(G, uv + (vec3(oct(n)) - .5) / vec3(SIDE), 0.).r;
    vec3 p = WINDOW.xyz + (vec3(c) + .5) * WINDOW.w; int b = finest(0, p); float cell = b < 0 ? 4. : min(CELL[br[b].org.w].x, WIDEST), l = max(log2(cell / WINDOW.w), 1.), m = textureLod(G, uv, l).r;
    // told by the mean of six metres: what a cell has mixed out of its dust into the clear air beside it is taken back, or every lump had a skin of fog that hid it
    float near_ = textureLod(G, uv, log2(6. / WINDOW.w)).r;
    imageStore(O, c + ivec3(SLOT * SIDE.x, 0, LAYER * SIDE.z), vec4(sqrt(min((g + FAINT) / (m + FAINT), 8.) / 8.), smoothstep(.01, .07, near_), 0, 0));
#endif
}
