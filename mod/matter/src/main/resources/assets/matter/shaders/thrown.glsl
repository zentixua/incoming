// Fronts that throw (Front.ahead, up). After source and waves.
// presentation: how high the hollows of its wall stand, in parts of its ridges, and the lowest and highest of these, in parts of its crest
const float HOLLOW = .35, LOWEST = .65, HIGHEST = 1.45;
// By distance: how fast the air near the ground is driven ahead and up, m/s, and the crest, m. No up: it throws nothing.
vec4 thrown(int k, float r) { return course(k, r, 1); }
// presentation: such a front comes in tongues, later by this at a place, in parts of the time its wind blows: as great as its crest is high, and small ones on them
float late(vec2 q, float top) { return .14 * unoise(91, vec3(q / top, 0)) + .06 * unoise(92, vec3(q / (.3 * top), 0)); }
// The tongues it stands up in, 0 between them to 1: as wide as its crest is high, two fifths and a fifth of that. s: age there in parts of the time its wind blows
float tongues(vec2 q, float top, float s) { return smoothstep(.41, .67, .4 * unoise(17, vec3(q / top, 0)) + .33 * unoise(18, vec3(q / (.4 * top), s * 3.)) + .27 * unoise(19, vec3(q / (.18 * top), s * 3.))); }
// Flutes along its way, a fifth of its crest apart (twice that at most: they part as the front widens) and four times as long, 0 to 1
float flutes(vec2 q, float top) {
    float r = max(length(q), 1.), o = log2(max(r / (.4 * top), 1.)), f = smoothstep(.3, .7, fract(o)); vec2 d = q / r * exp2(floor(o)); float along = r / (1.2 * top);
    return mix(unoise(93, vec3(d, along)), unoise(93, vec3(2. * d, along)), f);
}
// How high it stands at a place, in parts of its crest: ridges two thirds of the crest wide with hollows between, flutes on them, and long swells that lift some and leave others low, or all would end at one height like a lid
float stands(vec2 q, float top) {
    float n = .62 * unoise(94, vec3(q / (.65 * top), 0)) + .38 * flutes(q, top), swell = .5 * unoise(95, vec3(q / (1.7 * top), 0)) + .5 * unoise(96, vec3(q / (5. * top), 0));
    return mix(HOLLOW, 1., smoothstep(.28, .7, n)) * mix(LOWEST, HIGHEST, smoothstep(.25, .75, swell));
}
