// The roll of a front that throws, as the eye sees it from afar: there cells are a third of a crest wide and more, and no lump can climb a face three cells high. So its dust is drawn by where it was born: it comes at the round face, foot first and crest last,
// goes ahead and up with the face, slows, passes over the crest and stays behind, while the front runs on and a new dark face stands before it. All by the age of the place since the front and its height; the front is where it is at the frame's own time.
// After detail.
uniform vec4 ROLL;                                                  // the burst across; how far the front's edge has run, m; its speed, m/s
uniform vec2 CREST;                                                 // its crest, m (0: no roll); the ground under it
#ifndef COMES_
#define COMES_ .17
#endif
#ifndef HUMPS
#define HUMPS 1.
#endif
const float SOFTLY = 2.5, LEFT_ = .9, OVER_ = 1.4;                    // presentation: metres in which its top goes over to clear air, by a crest of 25 m; ages, s, from which on the cells' own dust is seen again and it alone. COMES_: s in which the face passes
// x: how full of dust the place is, 0..1; y: how far this says it; z: the lump it is in, a normal number: what lies on the face is seen by its tone, for nothing there is lit
vec3 rolling(vec3 x) {
    if (CREST.x <= 0.) return vec3(0); vec2 a = x.xz - ROLL.xy; float r = length(a), k = CREST.x / 25., s = (ROLL.z - r) / ROLL.w; if (s < -.05 || s > OVER_) return vec3(0);
    vec3 wide_ = (textureLod(NOISE, vec3(a / (256. * k), .37), 0.).xyz - .64) * 4.6; READ(1); s -= .03 + .016 * wide_.y; if (s <= 0.) return vec3(0, 1, 0);
    float y = (x.y - CREST.y) / k, q = max(1. - s / COMES_, 0.), high = 21. + HUMPS * (2.2 * wide_.x + 1.3 * wide_.y), stays = clamp((s - .2) / .5, 0., 1.); if (y > high + 14.) return vec3(0, 1. - smoothstep(LEFT_, OVER_, s), 0);
    // the way of the dust since its birth: up the face, fast at its foot and slow at the crest, a little down behind it; ahead for as long as the front pushes it. Less ahead at the ground
    float lag = .55 + .45 * clamp(y / 14., 0., 1.), f = min(s / .18, 1.), ahead = 7. * (1. - exp(-s / .22)), up = 4.8 * f * (2. - f) - 2. * smoothstep(.2, .7, s);
    vec3 born = vec3(a - a / r * ahead * k * lag, y * k - up * k).xzy;
    float n = dot((textureLod(NOISE, born / (64. * k) + .137, 0.) - .64) * 4.6, vec4(.55, .5, .36, .24)); READ(1);
    return vec3(clamp((high * sqrt(1. - q * q) + stays * (2.6 * wide_.z - 1.) + n * (1.1 + 1.1 * stays) - y) / SOFTLY, 0., 1.), 1. - smoothstep(LEFT_, OVER_, s), n);
}
