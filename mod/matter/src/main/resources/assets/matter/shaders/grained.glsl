// What the grains say of a place (gather.csh): how much denser the dust is there than its cell's mean; how far they say it, 0..1. Four windows round the eye, each twice as wide as the one in it; of the two solutions one below the other.
layout(binding = 12) uniform sampler3D GRAINED;
uniform vec4 WINDOWS[8]; uniform vec3 WIDTH;                       // low corner, cell (0: none); cells of one
// Over the outer part of a window it goes over to the next, and from the last to nothing
const float EDGE = .14;
vec2 grained(vec3 x, int high) {
    vec2 sum_ = vec2(0); float left = 1.;
    for (int l = 0; l < 4; l++) {
        vec4 o = WINDOWS[4 * high + l]; if (o.w <= 0.) break; vec3 p = (x - o.xyz) / (o.w * WIDTH), e = min(p, 1. - p); float in_ = smoothstep(.01, EDGE, min(e.x, min(l == 3 ? 1. : 1. - p.y, e.z))) * step(0., p.y); if (in_ <= 0.) continue;
        p.z = (p.z + float(4 * high + l)) / 8.; READ(1); vec2 g = textureLod(GRAINED, p, 0.).rg; sum_ += left * in_ * vec2(g.x * g.y, g.y); left *= 1. - in_; if (left <= 0.) break;
    }
    return sum_.y > 0. ? vec2(sum_.x / sum_.y, sum_.y) : vec2(1, 0);
}
