#include common
#include vel
#include node
// What the gas carries for the eddies too small for its cells (small.glsl): how far it has come since each of their two patterns was last laid on it, by how many turns they have turned, and how fast they are here.
layout(local_size_x = 10, local_size_y = 10, local_size_z = 10) in;
layout(rgba16f, binding = 0) uniform writeonly image3D O0;      // m; w: speed of the eddies of REF cells, m/s
layout(rgba16f, binding = 1) uniform writeonly image3D O1;      // m; w: radians the eddies of REF cells have turned by
layout(binding = 2) uniform sampler3D D0;
layout(binding = 3) uniform sampler3D D1;
uniform int BIRTH;
uniform vec2 NEW;                           // 1: this step lays that pattern anew
uniform float STRONG;
const float REF = 8.;
// Speed of the eddies that the cells still hold well, those of 4 to 12 of them: the mean motion of blocks 4 cells wide less the mean and less the even slope of the 27 about, for a slope is shear and no eddy.
float band(int b, vec3 c) {
    for (int i = 0; i < 2 && br[b].par >= 0; i++) { c = upf(b, c); b = br[b].par; }
    vec3 m = vec3(0), g[3] = vec3[3](vec3(0), vec3(0), vec3(0)); float s = 0.; vec3 h = CELL[br[b].org.w], e = vec3(1, h.x / h.y, 1);
    for (int k = 0; k < 27; k++) { vec3 o = vec3(k % 3, k / 3 % 3, k / 9) - 1.; vec3 v = velAt(U, b, c + o * e); m += v; s += dot(v, v); for (int a = 0; a < 3; a++) g[a] += v * o[a]; }
    m /= 27.; for (int a = 0; a < 3; a++) g[a] /= 18.;
    return sqrt(max(s / 27. - dot(m, m) - (dot(g[0], g[0]) + dot(g[1], g[1]) + dot(g[2], g[2])) * 2. / 3., 0.));
}
// The patterns go the bulk's way, by cells WIDER levels up, as the drawn lumps' parcels do (coords.csh): by the cells' own shear a billow was drawn out into folds of cloth within its life.
uniform int WIDER;
vec3 bulk(int b, vec3 x) { for (int i = 0; i < WIDER && br[b].par >= 0; i++) { x = upf(b, x); b = br[b].par; } return velAt(U, b, x); }
// To the finest brick at the place: all levels carry one pattern, or a brick that gives way to coarser cells changes it under the eye (coords.csh).
void deep(inout int b, inout vec3 p) {
    for (int k = 0; k < 8 && br[b].kids > 0; k++) { vec3 f = p * RAT[br[b].org.w - 1]; ivec3 o = clamp(ivec3(floor(f / 16.)), ivec3(0), ivec3(1)); int n = br[b].child[o.x + 2 * o.y + 4 * o.z]; if (n < 0) return; b = n; p = f - vec3(o) * 16.; }
}
void main() {
    int bi = list[OFS + int(gl_WorkGroupID.x)]; ivec3 q = ivec3(gl_LocalInvocationID), to = nodeTexel(bi, q); vec3 c = vec3(q) * 2. - 1., p = c, h = CELL[br[bi].org.w]; int b = bi;
    if (BIRTH == 1) { b = br[bi].par; p = upf(bi, p); vec4 a0 = vec4(0), a1 = vec4(0); if (b >= 0 && locate(b, p)) { a0 = textureLod(D0, nodeAt(b, p), 0.); a1 = textureLod(D1, nodeAt(b, p), 0.); } imageStore(O0, to, a0); imageStore(O1, to, a1); return; }
    vec3 v = bulk(bi, c), w = bulk(bi, c - clamp(.5 * DT * v / h, -7., 7.)) * DT; p -= clamp(w / h, -14., 14.);
    vec4 a0 = vec4(0), a1 = vec4(0); if (locate(b, p)) { deep(b, p); a0 = textureLod(D0, nodeAt(b, p), 0.); a1 = textureLod(D1, nodeAt(b, p), 0.); }
    float now = STRONG * band(bi, c); a0.w = now; a1.w += DT * now / (REF * h.x) * 6.2832;
    a0.xyz = NEW.x > 0. ? vec3(0) : a0.xyz + w; a1.xyz = NEW.y > 0. ? vec3(0) : a1.xyz + w;
    imageStore(O0, to, a0); imageStore(O1, to, a1);
}
