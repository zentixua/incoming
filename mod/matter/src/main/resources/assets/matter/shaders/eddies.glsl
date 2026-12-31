// Eddies that the cells are too wide to bear by themselves. Where a flow shears it falls into eddies, large ones first, and those feed smaller and weaker ones; in cells a few of which hold the whole flow none begins,
// and a cloud thirty cells wide stayed a smooth egg. So at each size that this level can hold air is pushed by what the shear at that size gives: of eddies `wave` m long shear S drives air by S² wave times a small share
// (Smagorinsky 1963 read backwards: Leith 1990, Mason and Thomson 1992, "backscatter"). Which way is chance, one pattern for each size that goes with the gas (coords.csh), and the pressure leaves of it what has no source.
// What moves, how large and how fast follow from the flow alone: a wide cloud has wide ones, calm air none.
uniform float FED;                          // that share
uniform float SHOWN;                        // how much of the second of the two phases counts (Turns)
layout(binding = 8) uniform sampler3D C0;
layout(binding = 9) uniform sampler3D C1;
uint mixed_(uvec3 v) { v = v * 1664525u + 1013904223u; v.x += v.y * v.z; v.y += v.z * v.x; v.z += v.x * v.y; v ^= v >> 16u; v.x += v.y * v.z; return v.x + (v.y ^ v.z * 747796405u); }
// Smooth chance along an axis, about -1 to 1, by places one apart.
float chance(vec3 x, int of) {
    vec3 i = floor(x), f = x - i; f = f * f * f * (f * (f * 6. - 15.) + 10.); float s = 0.;
    for (int k = 0; k < 8; k++) { ivec3 o = oct(k); vec3 w = mix(1. - f, f, vec3(o)); s += w.x * w.y * w.z * float(mixed_(uvec3(ivec3(i) + o + ivec3(of * 71, of * 37, 0))) >> 8u) / 8388608.; }
    return s - 1.;
}
// Shear at p of brick b, 1/s, in that brick's cells; what only widens is none.
float shear(int b, vec3 p) {
    vec3 h = CELL[br[b].org.w]; mat3 g; for (int i = 0; i < 3; i++) { vec3 e = vec3(0); e[i] = 1.; g[i] = (velAt(U, b, p + e) - velAt(U, b, p - e)) / (2. * h[i]); }
    float third = (g[0].x + g[1].y + g[2].z) / 3.; g[0].x -= third; g[1].y -= third; g[2].z -= third; g = .5 * (g + transpose(g)); return sqrt(2. * (dot(g[0], g[0]) + dot(g[1], g[1]) + dot(g[2], g[2])));
}
// What drives the air of this cell, m/s².
vec3 fed(ivec3 c) {
    vec3 p = vec3(c) + .5, here = pos(bi, p), n = nodeAt(bi, p), x0 = here + textureLod(C0, n, 0.).xyz, x1 = here + textureLod(C1, n, 0.).xyz, o = vec3(0); int b = bi; float second = smoothstep(0., 1., SHOWN);
    // larger ones feed smaller ones, never themselves: over two cells of half its length a wave has no slope, so its own shear is not seen. Read in finer cells each fed itself, and a cap was half as wide again within five seconds
    for (int i = 0; i < 6; i++) {
        if (br[b].par < 0) break; p = upf(b, p); b = br[b].par;
        float wave = 2. * CELL[br[b].org.w].x, s = shear(b, p), by = min(s * s * FED, .1 * s / DT) * wave; int own = 7 * br[b].org.w;
        for (int a = 0; a < 3; a++) o[a] += by * (second < 1. ? (1. - second) * chance(x0 * 2. / wave, own + a) : 0.) + by * (second > 0. ? second * chance(x1 * 2. / wave, own + a) : 0.);
    }
    return o;
}
