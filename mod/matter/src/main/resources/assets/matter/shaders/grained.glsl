// What the grains say of a place (gather.csh): how much denser the dust is there than its cell's mean; how far they say it, 0..1. Four windows round the eye, each twice as wide as the one in it, one behind the other in z; of three solutions side by side.
layout(binding = 12) uniform sampler3D GRAINED;
uniform vec4 WINDOWS[8]; uniform float TOLDUP[8];                    // by the picture's half: low corner, cell (0: none); the share of its height that is told
uniform float INMURK;                                              // how deep the eye stands in the dust, 0: over its crest: so far a gap between the grains keeps dust of its cell, or what they take from thin old dust was a hole to the sky
uniform vec2 SHOWN; uniform vec3 WIDTH;                            // where each half's solution lies; cells of a window
// Over the outer part of a window it goes over to the next, and from the last to nothing; at its foot within the four cells it has under the ground (Grains.gather): cut there, it stood as a level line in the dust of a valley under a cliff
const float EDGE = .14;
vec2 grained(vec3 x, int high) {
    vec2 sum_ = vec2(0); float left = 1.;
    for (int l = 0; l < 4; l++) {
        vec4 o = WINDOWS[4 * high + l]; if (o.w <= 0.) break; vec3 p = (x - o.xyz) / (o.w * WIDTH), e = min(p, 1. - p); float in_ = smoothstep(.01, EDGE, min(e.x, min(l == 3 ? 1. : TOLDUP[4 * high + l] - p.y, e.z))) * smoothstep(0., .04, p.y) * step(p.y, TOLDUP[4 * high + l] - .01); if (in_ <= 0.) continue;
        READ(1); vec2 g = textureLod(GRAINED, vec3((p.x + SHOWN[high]) / 3., p.y, (p.z + float(l)) * .25), 0.).rg; sum_ += left * in_ * vec2(8. * g.x * g.x * g.y, g.y); left *= 1. - in_; if (left <= 0.) break;
    }
    return sum_.y > 0. ? vec2(sum_.x / sum_.y, sum_.y) : vec2(1, 0);
}
layout(binding = 13) uniform sampler3D SCREENED;
// How much of the light the lumps between a place and it hold back, 0..1, by dust that shades wholly (gather.csh, SHADE): the same windows, one going over to the next
float shaded(vec3 x, int high) {
    float sum_ = 0., left = 1.;
    for (int l = 0; l < 4; l++) {
        vec4 o = WINDOWS[4 * high + l]; if (o.w <= 0.) break; vec3 p = (x - o.xyz) / (o.w * WIDTH), e = min(p, 1. - p); float in_ = smoothstep(.01, EDGE, min(e.x, min(TOLDUP[4 * high + l] - p.y, e.z))) * step(0., p.y); if (in_ <= 0.) continue;
        READ(1); sum_ += left * in_ * textureLod(SCREENED, vec3((p.x + SHOWN[high]) / 3., p.y, (p.z + float(l)) * .25), 0.).r; left *= 1. - in_; if (left <= .02) break;
    }
    return sum_ + left;
}
