// The fronts' maps (Waves.java): what a wave finds on the ground and when it comes.
layout(binding = 5) uniform sampler2DArray GROUND;  // by wave: surface height + 4096 by how far under it the lowest of the cell lies, fine and coarse dust of a square metre, top of its layer + 1000 by the ground's kind
layout(binding = 6) uniform sampler2DArray COURSE;  // by distance: arrival, seconds it lasts, buoyancy a square metre of heated ground gives (m3/s2) and the seconds it takes; second row: thrown.glsl
layout(binding = 7) uniform sampler2DArray LARGE;   // the same for wide waves, layers from 16 on
layout(binding = 13) uniform sampler2DArray LAND;   // by wave: the level its dust rests on and the ground itself (Country.java); PLAIN: of wide waves
layout(binding = 14) uniform sampler2DArray PLAIN;
uniform vec4 WAT[16], WAGE[16]; uniform int WAVES;  // centre xz, reach, layer | age at the step's ends, height of the ground at the burst
vec4 course(int k, float r, int row) {
    float n = r / WAT[k].z * 64. - .5; int i = int(max(floor(n), 0.)), l = int(WAT[k].w);
    return mix(texelFetch(COURSE, ivec3(i, row, l), 0), texelFetch(COURSE, ivec3(min(i + 1, 63), row, l), 0), clamp(n - float(i), 0., 1.));
}
vec4 course(int k, float r) { return course(k, r, 0); }
// Height, fine, coarse, top between the map's places; the kind is the nearest one's. LOW: the lowest ground hereabouts where it lies far down, else that height. A cell of a great wave's map is forty metres wide: at the foot of a
// tower its height is not the ground's, and the dust was born at roof height round it, the square before it bare.
float LOW;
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
// Under the dust of wave k, q from its burst, the same the drawn bank has (land.glsl), m: the level it rests on; the ground itself
vec2 lands(int k, vec2 q) { vec2 uv = q / WAT[k].z * .5 + .5; return (WAT[k].w < 16. ? textureLod(LAND, vec3(uv, WAT[k].w), 0.) : textureLod(PLAIN, vec3(uv, WAT[k].w - 16.), 0.)).xy + WAGE[k].z; }
float land(int k, vec2 q) { return lands(k, q).x; }
// How far the dust lies over a place, 1, or its ground stands out of it, 0. lies: lands() there. By that ground, smoothed as the level is: by each fold of its own a gentle rise the level is carried over had bare spots
// y: how far that rule holds, by the crest: whole for a low one, not for a high one, to which the sides of true hills are small rises too: they came to twice their dust, half as high again, and it hung there in dark rags
vec2 under(float crest, vec2 lies) { return clamp(vec2((lies.x + crest - lies.y) / min(.45 * crest, 6.), (15. - crest) / 4.), 0., 1.); }
// presentation: a summit that stands out of the dust gives a little of its own all the same: THINLY of it, up to VEIL of the law's height over its ground. A fold in ground that lies under it keeps DEEPER of that height
const float VEIL = .25, THINLY = .2, DEEPER = .5;
// How high over a ground the dust reaches that stands so high over the level: a low place is filled up to the level and the law's height over it. under: as above
float tall(float law, float level, float surface, vec2 under) { return law <= 0. ? 0. : max(level + law - surface, mix(VEIL, DEEPER, under.x * under.y) * law); }
// Share of its dust a place gives; under a high crest the less the higher its ground stands over the level
float gives(float law, float level, float surface, vec2 under) { return mix(THINLY, 1., mix(clamp((level + law - surface) / max(law, .5), 0., 1.), under.x, under.y)); }
// How high the dust of a front that throws may stand, in crests, in cells of any width: the bank with its highest heap and the lumps on it (bank.glsl; MatterEngine.STANDS). So high there have to be bricks
const float STANDS = 1.7;
