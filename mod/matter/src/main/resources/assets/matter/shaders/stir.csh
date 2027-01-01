#include common
#include vel
#include node
// The gas's motion with that of the eddies too small for its cells, which carries matter alone: the air does not know of them, so they cannot feed on themselves. WHAT 0: their potential at the cells' edges; 1: its curl, without any divergence, on the faces.
layout(local_size_x = 6, local_size_y = 6, local_size_z = 6) in;    // 27 groups: the brick with its apron
layout(rgba16f, binding = 0) uniform writeonly image3D O;
layout(binding = 2) uniform sampler3D D0;
layout(binding = 3) uniform sampler3D D1;
layout(binding = 4) uniform sampler3D CHURN;      // a potential whose curl is 1 in the mean, by waves of a fifth of the tile
layout(binding = 5) uniform sampler3D PSI;
uniform int WHAT;
uniform vec2 PART;                          // share of each pattern
uniform vec3 LAID_[2];                      // where in the tile each is laid
const float REF = 8.;
vec3 potential(vec3 x, vec3 d, float l, float turn, int k) {
    vec3 at = (x - d) / (5. * l) + LAID_[k] + l * .0137; return textureLod(CHURN, at, 0.).xyz * cos(turn) + textureLod(CHURN, at.yzx + .37, 0.).xyz * sin(turn);
}
void main() {
    int g = int(gl_WorkGroupID.x), bi = list[OFS + g / 27]; g %= 27; ivec3 i = ivec3(gl_LocalInvocationID) + 6 * ivec3(g % 3, (g / 3) % 3, g / 9), c = i - 1, t = br[bi].base.xyz + i; vec3 h = CELL[br[bi].org.w];
    if (WHAT == 0) {
        vec3 n = nodeAt(bi, vec3(c)), x = pos(bi, vec3(c)), sum = vec3(0); vec4 a = textureLod(D0, n, 0.), b = textureLod(D1, n, 0.); float much = a.w * smoothstep(10., 30., h.x);
        if (much > 1e-3) for (int k = 0; k < 3; k++) {
            float rel = k == 0 ? 12. : k == 1 ? 6. : 3., l = rel * h.x, turn = b.w * pow(REF / rel, .667), lid = clamp((x.y - WIND.y) / (.5 * l), 0., 1.);
            sum += pow(rel / REF, .3333) * l * lid * (PART.x * potential(x, a.xyz, l, turn, 0) + PART.y * potential(x, b.xyz, l, turn, 1));
        }
        imageStore(O, t, vec4(sum * much, 0)); return;
    }
    vec4 u = texelFetch(U, t, 0), open = texelFetch(A, t, 0); ivec3 top = br[bi].base.xyz + 17; vec3 p = texelFetch(PSI, t, 0).xyz, px = texelFetch(PSI, min(t + ivec3(1, 0, 0), top), 0).xyz, py = texelFetch(PSI, min(t + ivec3(0, 1, 0), top), 0).xyz, pz = texelFetch(PSI, min(t + ivec3(0, 0, 1), top), 0).xyz;
    vec3 v = vec3((py.z - p.z) / h.y - (pz.y - p.y) / h.z, (pz.x - p.x) / h.z - (px.z - p.z) / h.x, (px.y - p.y) / h.x - (py.x - p.x) / h.y);
    u.xyz += v * step(vec3(1e-4), open.xyz); imageStore(O, t, unrounded(u, t));
}
