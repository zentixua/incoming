// Fronts that throw (Front.ahead, up). After source and waves.
// By distance: how fast the air near the ground is driven ahead and up, m/s, and the crest, m. No up: it throws nothing.
vec4 thrown(int k, float r) { return course(k, r, 1); }
// presentation: such a front comes in tongues, later by this at a place, in parts of the time its wind blows: as great as its crest is high, and small ones on them
float late(vec2 q, float top) { return .14 * unoise(91, vec3(q / top, 0)) + .06 * unoise(92, vec3(q / (.3 * top), 0)); }
// The tongues it stands up in, 0 between them to 1: as wide as its crest is high, two fifths and a fifth of that. s: age there in parts of the time its wind blows
float tongues(vec2 q, float top, float s) { return smoothstep(.41, .67, .4 * unoise(17, vec3(q / top, 0)) + .33 * unoise(18, vec3(q / (.4 * top), s * 3.)) + .27 * unoise(19, vec3(q / (.18 * top), s * 3.))); }
