// The lumps in which a front that throws tears its dust up, as its grains have them from their birth (grains.csh). After thrown.
// Noise in strips that lie along the front's way, across and along so many m; by the direction from the burst, as many round a circle as it holds at a power of two of its radius
float strips(int seed, vec2 q, float across, float along) {
    float r = max(length(q), 1.), o = log2(max(r / across, 1.)), f = smoothstep(.3, .7, fract(o)); vec2 d = q / r * exp2(floor(o));
    return mix(unoise(seed, vec3(d, r / along)), unoise(seed, vec3(2. * d, r / along)), f);
}
// presentation: that dust comes in lumps of a seventh to one and a half crests with clear hollows between them, from their birth: what is seen to rise and turn over is they, and at some depth of dust a metre a hollow only thinner is no hollow. The foot of the
// face is whole. Cells that cannot hold a lump give its mean, and the detail draws it
// The lumps are shreds, twice as long along the wave's way as across it, and lean with their height
float clump(vec3 x, vec2 q, float at, float top, float cell) {
    vec3 p = x * vec3(1., .6, 1.) / top; vec4 told = 1. - smoothstep(vec4(.3), vec4(.6), cell / (top * vec4(3.2, 1.5, .6, .28))); float lean = 1.7 * at * top; vec2 l = q * (1. + lean / max(length(q), 1.));
    vec4 n = vec4(unoise(81, p / 1.6), unoise(82, p / .75), strips(83, l, .3 * top, .8 * top), 0.) - .5; if (told.w > 0.) n.w = strips(84, l, .14 * top, .4 * top) - .5;
    return mix(1., 2.2 * smoothstep(-.03, .07, .27 * dot(told * n, vec4(1.1, 1.1, 1., .8))), told.x * smoothstep(.15, .5, at));
}
