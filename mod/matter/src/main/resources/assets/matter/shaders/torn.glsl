// How a front that throws tears its dust up: its lumps, and when each part of the round face comes. For the cells (wave.csh) and the grains (grains.csh) alike. After thrown.
// presentation: that dust comes in lumps of a seventh to one and a half crests with clear hollows between them, from their birth: what is seen to rise and turn over is they, and at some depth of dust a metre a hollow only thinner is no hollow. The foot of the
// face is whole. Cells that cannot hold a lump give its mean, and the detail draws it
// The lumps are shreds, twice as long along the wave's way as across it, and lean with their height
float clump(vec3 x, vec2 q, float at, float top, float cell) {
    vec3 p = x * vec3(1., .6, 1.) / top; vec4 told = 1. - smoothstep(vec4(.3), vec4(.6), cell / (top * vec4(3.2, 1.5, .6, .28))); float lean = 1.7 * at * top; vec2 l = q * (1. + lean / max(length(q), 1.));
    vec4 n = vec4(unoise(81, p / 1.6), unoise(82, p / .75), strips(83, l, .3 * top, .8 * top), 0.) - .5; if (told.w > 0.) n.w = strips(84, l, .14 * top, .4 * top) - .5;
    return mix(1., 2.2 * smoothstep(-.03, .07, .27 * dot(told * n, vec4(1.1, 1.1, 1., .8))), told.x * smoothstep(.15, .5, at));
}
// presentation: a piece of the face comes later than its neighbours by up to so many throws, in patches a quarter of a crest high: without it whole tongues stood up at once, with an upright edge
const float APART = .16;
// Throws in which it comes there. Slower, the foot of the front was a strip of thin rags, ten metres wide, before a face that stood whole
const float COMES = .05;
// Share of the dust of a part of the face that has come up by age s, throws; at: its height in parts of the roll's; round_: throws the face takes to pass
float risen(float s, float at, float round_) { return clamp((s - round_ * (1. - sqrt(max(1. - at * at, 0.)))) / COMES, 0., 1.); }
