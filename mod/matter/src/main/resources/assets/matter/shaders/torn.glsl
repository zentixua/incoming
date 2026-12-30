// The lumps in which a front that throws tears its dust up, as its grains have them from their birth (grains.csh). After thrown.
// presentation: that dust comes in lumps of a seventh to one and a half crests with clear hollows between them, from their birth: what is seen to rise and turn over is they, and at some depth of dust a metre a hollow only thinner is no hollow. The foot of the
// face is whole. Cells that cannot hold a lump give its mean, and the detail draws it
// The lumps are shreds, longer along the wave's way than across it (q: the place as lying() has it), each of its own height: the same at every height, on a bank that is born whole they were upright strands
float clump(vec3 x, vec2 q, float at, float top, float cell) {
    vec3 p = x * vec3(1., .6, 1.) / top; vec4 told = 1. - smoothstep(vec4(.3), vec4(.6), cell / (top * vec4(3.2, 1.5, .6, .28))); vec3 l = vec3(q.x, x.y, q.y) / top;
    vec4 n = vec4(unoise(81, p / 1.6), unoise(82, p / .75), unoise(83, l / .3), 0.) - .5; if (told.w > 0.) n.w = unoise(84, l / .14) - .5;
    return mix(1., 2.2 * smoothstep(-.03, .07, .27 * dot(told * n, vec4(1.1, 1.1, 1., .8))), told.x * smoothstep(.15, .5, at));
}
