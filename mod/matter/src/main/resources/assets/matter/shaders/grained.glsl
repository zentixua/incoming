// What the grains say of a place (gather.csh): how much denser the dust is there than its cell's mean; how far they say it, 0..1. Four windows round the eye, each twice as wide as the one in it, one behind the other in z; of three solutions side by side.
layout(binding = 12) uniform sampler3D GRAINED;
uniform vec4 WINDOWS[8]; uniform float TOLDUP[8];                    // by the picture's half: low corner, cell (0: none); the share of its height that is told
uniform vec2 SHOWN; uniform vec3 WIDTH;                            // where each half's solution lies; cells of a window
uniform float FILLED;                                              // so much of its cell's dust a gap between the grains keeps, from seconds after the front has passed the eye: then they are few and old, and from inside the sky was seen between them
// Over the outer part of a window it goes over to the next, and from the last to nothing
const float EDGE = .14;
vec2 grained(vec3 x, int high) {
    vec2 sum_ = vec2(0); float left = 1.;
    for (int l = 0; l < 4; l++) {
        vec4 o = WINDOWS[4 * high + l]; if (o.w <= 0.) break; vec3 p = (x - o.xyz) / (o.w * WIDTH), e = min(p, 1. - p); float in_ = smoothstep(.01, EDGE, min(e.x, min(l == 3 ? 1. : TOLDUP[4 * high + l] - p.y, e.z))) * step(0., p.y) * step(p.y, TOLDUP[4 * high + l] - .01); if (in_ <= 0.) continue;
        READ(1); vec2 g = textureLod(GRAINED, vec3((p.x + SHOWN[high]) / 3., p.y, (p.z + float(l)) * .25), 0.).rg; sum_ += left * in_ * vec2(8. * g.x * g.x * g.y, g.y); left *= 1. - in_; if (left <= 0.) break;
    }
    return sum_.y > 0. ? vec2(sum_.x / sum_.y, sum_.y) : vec2(1, 0);
}
