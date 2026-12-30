// The fronts' maps (Waves.java): what a wave finds on the ground and when it comes.
layout(binding = 5) uniform sampler2DArray GROUND;  // by wave: surface height + 4096 by how far under it the lowest of the cell lies, fine and coarse dust of a square metre, top of its layer + 1000 by the ground's kind
layout(binding = 6) uniform sampler2DArray COURSE;  // by distance: arrival, seconds it lasts, buoyancy a square metre of heated ground gives (m3/s2) and the seconds it takes; second row: thrown.glsl
layout(binding = 7) uniform sampler2DArray LARGE;   // the same for wide waves, layers from 16 on
uniform vec4 WAT[16], WAGE[16]; uniform int WAVES;  // centre xz, reach, layer | age at the step's ends
vec4 course(int k, float r, int row) {
    float n = r / WAT[k].z * 64. - .5; int i = int(max(floor(n), 0.)), l = int(WAT[k].w);
    return mix(texelFetch(COURSE, ivec3(i, row, l), 0), texelFetch(COURSE, ivec3(min(i + 1, 63), row, l), 0), clamp(n - float(i), 0., 1.));
}
vec4 course(int k, float r) { return course(k, r, 0); }
// Height, fine, coarse, top between the map's places; the kind is the nearest one's. LOW: the lowest ground hereabouts where it lies far down, else that height. A cell of a great wave's map is forty metres wide: at the foot of a
// tower its height is not the ground's, and the dust was born at roof height round it, the square before it bare.
float LOW;
// Height, m, over the surface at y; under it, over the lowest ground.
float over(float y, float surface) { return y >= surface ? y - surface : y - LOW; }
// How much of lo to hi lies in the layer so high on the surface, or in that on the lowest ground.
float within(float lo, float hi, float surface, float high) {
    return max(min(hi, surface + high) - max(lo, surface), 0.) + max(min(hi, min(LOW + high, surface)) - max(lo, LOW), 0.);
}
vec4 ground(int k, vec2 q, out int kind) {
    int l = int(WAT[k].w); vec2 p = (q / WAT[k].z * .5 + .5) * (l < 16 ? 128. : 512.) - .5, b = floor(p), f = p - b; vec4 s = vec4(0); kind = 0; LOW = 1e9;
    for (int i = 0; i < 4; i++) {
        ivec2 o = ivec2(i & 1, i >> 1), a = ivec2(b) + o;
        vec4 g = l < 16 ? texelFetch(GROUND, ivec3(clamp(a, ivec2(0), ivec2(127)), l), 0) : texelFetch(LARGE, ivec3(clamp(a, ivec2(0), ivec2(511)), l - 16), 0); vec2 e = mix(1. - f, f, vec2(o));
        float under = floor(g.x / 4096. + .5); g.x -= 4096. * under; if (under > 0.) LOW = min(LOW, g.x - under);
        if (all(greaterThanEqual(e, vec2(.5)))) kind = int(g.w * .001);
        g.w = mod(g.w, 1000.); s += e.x * e.y * g;
    }
    LOW = min(LOW, s.x); return s;
}
// presentation: in cells as wide as the crest of a front that throws is high its ridges and hollows are lost, and the dust ended in a line as straight as the horizon: there it lies in heaps, the highest
// this many crests high (MatterEngine.HEAPED). No higher: the top of a heap of five, born in one wide cell, hung in the sky by itself once the cells beside it were finer
const float HEAPED = 1.3;
// presentation: and in narrower cells its ridges stand up to so many (MatterEngine.TALL)
const float TALL = 2.2;
// How much of that holds in cells so wide, 0 to 1. th: thrown()
float wide(vec4 th, float cell) { return th.y > 0. ? smoothstep(.8, 1.7, cell / th.z) : 0.; }
// The highest it can stand in them, in crests
float tallest(vec4 th, float cell) { return th.y > 0. ? mix(TALL, HEAPED, wide(th, cell)) : 1.; }
// The width of the cells that hold the ground at p, for one in brick b that has it over or under itself: how high the dust stands is asked of a whole column by these alone. The cells of a column may be of two levels, and each by its own
// width had another height: over dust 86 m high in cells of 32 m the ones of 64 m, that begin at 191 m, had the top of a heap of 246 m, a puff in clean air. Where no brick has it: the cell's own
float footing(int b, vec3 p) {
    int n = b; vec3 c = p / CELL[br[b].org.w] - vec3(br[b].org.xyz) * 16.; if (!locate(n, c)) return CELL[br[b].org.w].x;
    for (int l = br[n].org.w; l > 0; l--) {
        ivec3 o = ivec3(floor(p / CELL[l] - vec3(br[n].org.xyz) * 16.)) >> 3; if (RAT[l - 1].y < 1.5) o.y = 0; o = clamp(o, 0, 1);
        int f = br[n].child[o.x + 2 * o.y + 4 * o.z]; if (f < 0) break; n = f;
    }
    return CELL[br[n].org.w].x;
}
