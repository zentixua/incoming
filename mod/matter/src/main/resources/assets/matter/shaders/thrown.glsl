// Fronts that throw (Front.ahead, up). After source and waves.
// By distance: how fast the air near the ground is driven ahead and up, m/s, and the crest, m. No up: it throws nothing.
vec4 thrown(int k, float r) { return course(k, r, 1); }
// presentation: such a front comes in tongues, later by this at a place, in parts of the time its wind blows: as great as its crest is high, and small ones on them
float late(vec2 q, float top) { return .14 * unoise(91, vec3(q / top, 0)) + .06 * unoise(92, vec3(q / (.3 * top), 0)); }
