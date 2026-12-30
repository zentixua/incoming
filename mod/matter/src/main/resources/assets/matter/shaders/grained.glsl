// What the grains say of a place (gather.csh): how much denser the dust is there than its cell's mean; how far they say it, 0..1. Four windows round the eye, each twice as wide as the one in it; of the two solutions one below the other.
layout(binding = 12) uniform sampler3D GRAINED;
uniform vec4 WINDOWS[8]; uniform vec3 WIDTH;                       // low corner, cell (0: none); cells of one
vec2 grained(vec3 x, int high, float j) {
    for (int l = 0; l < 4; l++) {
        vec4 o = WINDOWS[4 * high + l]; if (o.w <= 0.) return vec2(1, 0); vec3 p = (x - o.xyz) / (o.w * WIDTH), e = min(p, 1. - p);
        if (min(e.x, min(e.y, e.z)) <= .02 + .1 * j) continue;     // each ray goes over to the wider one at a place of its own
        p.z = (p.z + float(4 * high + l)) / 8.; READ(1); return textureLod(GRAINED, p, 0.).rg;
    }
    return vec2(1, 0);
}
