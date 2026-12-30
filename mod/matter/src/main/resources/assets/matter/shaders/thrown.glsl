// Fronts that throw (Front.ahead, up). After source and waves.
// presentation: how high the hollows of its wall stand, in parts of its ridges, and the lowest and highest of these, in parts of its crest. With the highest at 3.6 dust was born to 50 m, where the reference has 18 to 28;
// hollows of a sixth of a crest and less lay under the rolls (hurl.csh), which swept them bare: one saw the sky from inside, and more dust only made it darker
const float HOLLOW = .45, LOWEST = .6, HIGHEST = 1.7;
// By distance: how fast the air near the ground is driven ahead and up, m/s, and the crest, m. No up: it throws nothing.
vec4 thrown(int k, float r) { return course(k, r, 1); }
// presentation: such a front comes in tongues, later by this at a place, in parts of the time its wind blows: great ones two or three crests wide, those as wide as its crest is high and small ones on them, or from afar its edge was a circle
float late(vec2 q, float top) { return .55 * smoothstep(.3, .75, unoise(90, vec3(q / (2.6 * top), 0))) + .14 * unoise(91, vec3(q / top, 0)) + .06 * unoise(92, vec3(q / (.3 * top), 0)); }
// The tongues it stands up in, 0 between them to 1: two or three crests wide and as wide as its crest is high. s: age there in parts of the time its wind blows
float tongues(vec2 q, float top, float s) { return smoothstep(.41, .67, .7 * unoise(17, vec3(q / (2.6 * top), 0)) + .3 * unoise(18, vec3(q / (.9 * top), s * 3.))); }
// Flutes along its way, a third to a half of its crest wide (they part as the front widens) and three times as long, 0 to 1
float flutes(vec2 q, float top) {
    float r = max(length(q), 1.), o = log2(max(r / (.4 * top), 1.)), f = smoothstep(.3, .7, fract(o)); vec2 d = q / r * exp2(floor(o)); float along = r / (1.2 * top);
    return mix(unoise(93, vec3(d, along)), unoise(93, vec3(2. * d, along)), f);
}
// How high it stands at a place, in parts of its crest: ridges two crests wide with hollows between, flutes on them, and long swells that lift a few and leave the rest low, or all would end at one height like a lid
float stands(vec2 q, float top) {
    float n = .85 * unoise(94, vec3(q / (2.2 * top), 0)) + .15 * flutes(q, top), swell = .5 * unoise(95, vec3(q / (1.7 * top), 0)) + .5 * unoise(96, vec3(q / (5. * top), 0));
    return mix(HOLLOW, 1., smoothstep(.28, .7, n)) * mix(LOWEST, HIGHEST, smoothstep(.3, .8, swell) * smoothstep(.3, .8, swell));
}
// The land such a front leaves standing: how high its dust is seen over the ground, in parts of the crest. Round clubs a crest and a half and three fifths of one wide, on swells of three and a half: from afar it is the swells
// that make hills of it, clubs of one height end in a ruled line. since: seconds since the front came by; each club swells and sinks by itself, ever slower.
// presentation: LANDS: that height over the clubs' own; RESTLESS: how fast they do, rad/s, by how much of their height, and the seconds in which it slows to a half
const float LANDS = .85; const vec3 RESTLESS = vec3(4.2, .3, 8.);
float clubs(int seed, vec2 p, float turn) {
    ivec2 i = ivec2(floor(p)); vec2 f = p - vec2(i); float m = 0.;
    for (int n = 0; n < 9; n++) {
        ivec2 o = ivec2(n % 3, n / 3) - 1; ivec3 at = ivec3(i + o, 0); float a = 6.2832 * uhash(seed, at), big = .55 + .45 * uhash(seed + 1, at);
        vec2 c = vec2(o) + .5 + .38 * vec2(cos(a), sin(a)) - f; float d = 1. - dot(c, c) / big; if (d > 0.) m = max(m, sqrt(d) * big * (1. + RESTLESS.y * sin(turn + 2.7 * a)));
    }
    return m;
}
float land(vec2 q, float top, float since) {
    vec2 m = q + .3 * top * (vec2(unoise(114, vec3(q / (.7 * top), 0)), unoise(115, vec3(q / (.7 * top), 0))) - .5); float turn = RESTLESS.x * RESTLESS.z * log(1. + max(since, 0.) / RESTLESS.z);
    return LANDS * (.78 * clubs(110, m / (1.55 * top), turn) + .34 * clubs(112, m / (.62 * top), 1.7 * turn)) * mix(.45, 1.75, smoothstep(.25, .8, unoise(96, vec3(q / (3.6 * top), 0))));
}
// The heaps, six crests wide, in crests (wide): few high ones among many low. With as many high as low they all ended in one line
float far(vec2 q, float top) { float n = .7 * unoise(97, vec3(q / (6. * top), 0)) + .3 * unoise(98, vec3(q / (2.6 * top), 0)); n = clamp((n - .32) / .5, 0., 1.); return mix(.5, HEAPED, n * n); }
