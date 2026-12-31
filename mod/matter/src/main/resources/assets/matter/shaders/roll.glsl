#include lobes
uniform float ROLLS;    // how much of its own law's motion such a cloud takes on in the time it rises by its radius
// Air in and round a cloud that rises as one ring: Hill's vortex inside, what flows round a ball outside. xyz: m/s beside the air it is in, w: its share.
// DRAWS: a cloud that rises takes in air from behind (Turner 1957): at most so many times as fast as it rises air goes up its axis there. The flow has no source of its own: what goes up at a height (part x of its most)
// came in from the sides below it (y: how that part grows downwards), and in the cloud it goes out to the sides again. When more came in than went on, the rest fell, struck the ground at 80 m/s and swept
// the dust of the foot into two mounds beside the stem. Without it smoke stays under the edge as a cone that fills the neck (est., by the lab, 15 kt to 22 s). CORE: how wide that column of air is, of the cloud's radius, squared.
const float DRAWS = 4.8, CORE = .25, STEMS = .35, EARTH = .35, SOUND = 320.;   // EARTH: this share of it comes in along the ground; STEMS: how firmly the air under the cloud down to the ground is held to this motion. SOUND: with the ring's own 2.5 on the axis about no faster than this, m/s (.6 of the rise is always drawn in), or a young cloud's air outran sound: what is then slower goes up in a wider column (core), as much of it. With less air drawn in the smoke that slid off the ring stayed under it and hung beside the stem as a lump
vec2 part(float down, float from, float to) { float k = clamp((down - from) / (to - from), 0., 1.); return vec2(k * k * (3. - 2. * k), 6. * k * (1. - k) / (to - from)); }
vec2 drawn(float down, float low) {     // down: under the cloud's middle, low: where the ground is, of its half height: EARTH of it comes in along the ground, the rest close under it
    if (down < .9) return part(down, -.5, .9); vec2 near = part(down, .9, min(low, 1.9)), far = part(down, max(low - 1., .9), low); return vec2(1. - (1. - EARTH) * near.x - EARTH * far.x, (EARTH - 1.) * near.y - EARTH * far.y);
}
vec4 roll(vec3 x, int i) {
    vec4 at = ROLL[i], to = ROLL[i + 1]; if (to.y <= 0.) return vec4(0); vec3 q = (x - at.xyz) / vec3(at.w, to.w, at.w); float egg = 1. - EGG * clamp(q.y, -1., 1.); q.xz /= egg; float r = dot(q, q); vec2 out_ = vec2(0); if (PARTS[i / 2] + SMALLS[i / 2] > 0. && r > .01 && r < 4. * (1. + LOBED * (1. + UNEVEN)) * (1. + LOBED * (1. + UNEVEN))) { out_ = stands(q / sqrt(r), i / 2); q /= 1. + LOBED * out_.x; r = dot(q, q); } vec3 o = (x - at.xyz) / vec3(at.w, to.w, at.w); float low = (at.y - WIND.y) / to.w - .3, stem = o.y < 0. && -o.y < low + .3 ? STEMS * (1. - smoothstep(1., 2.5, dot(o.xz, o.xz))) : 0.; if (r >= 4. && stem <= 0.) return vec4(0); vec3 v;
    if (r < 1.) v = vec3(1.5 * q.x * q.y, 1. + 1.5 * (1. - 2. * (q.x * q.x + q.z * q.z) - q.y * q.y), 1.5 * q.z * q.y);
    else { vec3 n = q / sqrt(r); v = .5 / (r * sqrt(r)) * (3. * n.y * n - vec3(0, 1, 0)); }
    if (r > .01) { float off = sqrt(r) - 1.; v += q / sqrt(r) * BULGES * out_.y * smoothstep(-.8, -.1, q.y / sqrt(r)) * exp(-8. * off * off); }
    v.xz *= at.w / to.w * egg;
    { float much = min(DRAWS, max(SOUND / to.y - 2.5, .6)), core = CORE * DRAWS / much, w = core / (dot(o.xz, o.xz) + core); much *= smoothstep(.4, 1., low - .9);
      vec2 d = drawn(-o.y, max(low, 1.)); v += much * vec3(.5 * o.x * d.y * at.w / to.w * w, d.x * w * w, .5 * o.z * d.y * at.w / to.w * w); }
    // and as a ball sinks flat, its lower side comes up faster than its middle: without it what was there stayed behind as a tail
    v = v * to.y + q * to.xzx * (r < 1. ? 1. : 1. / (r * sqrt(r))); return vec4(v, min(ROLLS * DT * to.y / at.w, 1.) * max(1. - smoothstep(2., 4., r), stem));
}
// What the speed along a at x, `was`, takes on of the laws of the clouds it is in; air: the mean wind there.
float led(vec3 x, int a, float was, float air) {
    float v = was;
    // inside one of them the air is that one's alone: a smaller cloud that follows under a large one held its middle back, and the top sank in
    for (int i = 0; i < 8 && ROLL[i].w > 0.; i += 2) {
        vec4 to = roll(x, i); if (to.w <= 0.) continue;
        for (int j = 0; j < 8 && ROLL[j].w > 0.; j += 2) if (j != i && ROLL[j + 1].y > 0.) { vec3 q = (x - ROLL[j].xyz) / vec3(ROLL[j].w, ROLL[j + 1].w, ROLL[j].w), o = (x - ROLL[i].xyz) / vec3(ROLL[i].w, ROLL[i + 1].w, ROLL[i].w); if (dot(o, o) > dot(q, q)) to.w *= smoothstep(1., 2., dot(q, q)); }
        v += (air + to[a] - v) * to.w;
    }
    return v - was;
}
