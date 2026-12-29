#include common
#include page
// What the eye can still see: rays from it all round through the finest cells there are, the matter on the whole way of each summed with the world's air before it, and every brick a ray met learns the most of them. Not by the density of a
// cell: a sheet too thin to be seen from below still shows along its length. Other rays each time, closest together at the horizon, along which sheets lie (Leaving, Brick.contrast).
layout(local_size_x = 64) in;
layout(binding = 2) uniform sampler3D S;
layout(binding = 3) uniform sampler3D S2;
layout(std430, binding = 3) buffer Stats { uint st[]; };
uniform vec3 EYE;
uniform vec2 AIRS;          // of the world's air: extinction round the eye, 1/m; 1/height in which it falls to a third
uniform float REACH;        // as far as matter is drawn, m
uniform int STAT;           // words of a brick (stats.csh); the last is this pass's
const int ACROSS = 64, UP = 16, MET = 64;
void main() {
    int id = int(gl_LocalInvocationIndex + 64u * gl_WorkGroupID.x); uvec3 n = uvec3(id, TICK, 7);
    int one = id % (ACROSS * UP); float a = (float(id % ACROSS) + rnd(n)) * 6.2831853 / float(ACROSS), s = mix(-1., 1., (float(one / ACROSS) + rnd(n + 11u)) / float(UP)), e = 1.57 * s * abs(s); vec3 d = vec3(cos(a) * cos(e), sin(e), sin(a) * cos(e));
    d += vec3(equal(d, vec3(0))) * 1e-6; float t = 0., depth = 0.; int met[MET], many = 0;
    for (int k = 0; k < 900 && t < REACH; k++) {
        vec3 p = EYE + d * t; if (p.y < WIND.y - 200. || p.y > WIND.y + 20000.) break;
        int b = finest(0, p);
        if (b < 0) { vec3 h = CELL[TOP] * 16., far = (floor(p / h) + step(0., d)) * h; vec3 o = (far - EYE) / d; t = max(min(o.x, min(o.y, o.z)), t) + .01; continue; }       // nothing up to the end of the widest brick
        vec3 h = CELL[br[b].org.w]; ivec3 q = clamp(ivec3(floor(p / h)) - br[b].org.xyz * 16, 0, 15); vec4 m = texelFetch(S, tex(b, q), 0); vec2 m2 = texelFetch(S2, tex(b, q), 0).xy; float x = m.x + m.y + m.z + m2.x + m2.y, go = min(h.x / max(length(d.xz), 1e-3), h.y / abs(d.y));
        depth += x * go * exp(-t * AIRS.x * exp(-max(p.y - EYE.y, 0.) * .5 * AIRS.y));
        if (many < MET && (many == 0 || met[many - 1] != b)) met[many++] = b;
        t += go;
    }
    uint most = 1u + uint(min(depth, 60000.) * 65536.); for (int i = 0; i < many; i++) atomicMax(st[met[i] * STAT + STAT - 1], most);
}
