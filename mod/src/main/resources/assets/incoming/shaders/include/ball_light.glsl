// Light of the nuclear balls on the world's faces (fx_nuke, fx_nuke_hand); after pall.glsl and nuke.glsl.

// the strongest balls and caps at the eye: place from it and radius; light on a white wall at the surface, the frame's exposure in it, and the air's extinction
uniform mat4 PallBalls;
uniform mat4 PallBallLight;
// outdoor air near the eye (scene/view/OpenAir)
uniform sampler3D PallOpen;
uniform vec4 PallOpenAt;
uniform vec3 PallOpenWrap;

// Share of outdoor air at p from the eye; past the window, where the ray to it leaves it: the ray goes through air, so a long adit stays closed
float nukeOpen(vec3 p) {
    if (PallOpenAt.w < 0.5) return 1.0;
    vec3 e = -PallOpenAt.xyz, t = vec3(1e9);
    if (abs(p.x) > 1e-6) t.x = (step(0.0, p.x) * PALL_OPEN_SIZE.x - e.x) / p.x;
    if (abs(p.y) > 1e-6) t.y = (step(0.0, p.y) * PALL_OPEN_SIZE.y - e.y) / p.y;
    if (abs(p.z) > 1e-6) t.z = (step(0.0, p.z) * PALL_OPEN_SIZE.z - e.z) / p.z;
    vec3 q = clamp(e + p * clamp(min(min(t.x, t.y), t.z), 0.0, 1.0), vec3(0.5), PALL_OPEN_SIZE - 0.5);
    return texelFetch(PallOpen, (ivec3(floor(q)) + ivec3(PallOpenWrap)) % ivec3(PALL_OPEN_SIZE), 0).r;
}

// Fireball world light at eye-relative p, normal n, linear, on white wall (like PallSunLight): Lambertian sphere (MushroomModel.light) emits L·R²/max(d², R²).
// Its beam (nukeBallCosine, nukeBallRough) is held back by what stands in its way: seen is the share of each ball's disc the point sees (BallShadow). What the air
// scatters and the lit land throws back (nukeBallFace) comes from all round and has no shadow, but for the haze close round the ball (nukeBallNear): a shaded face is dark and warm, not black.
// open: how open to the sky the air here is; without shadows (traced 0) it alone says how much of the beam comes in too
vec3 ballLight(vec3 p, vec3 n, vec4 seen, float open, float traced) {
    vec3 sum = vec3(0.0);
    for (int i = 0; i < 4; i++) {
        vec4 b = PallBalls[i];
        if (b.w <= 0.0) continue;
        vec3 l = b.xyz - p;
        float d2 = dot(l, l), d = sqrt(d2), sd = PallBallLight[i].w * d;
        vec3 v = l / max(d, 1e-3);
        float nv = dot(n, v), direct = exp(-sd), c = nukeBallCosine(nv, min(b.w / max(d, 1e-3), 1.0));
        float beam = direct * (c + nukeBallRough(c, n.y)), rest = nukeBallFace(nv, v.y, n.y, sd, PALL_LAND, 1.0, 0.0) - direct * max(nv, 0.0) + nukeBallBounce(sd), near = nukeBallNear(nv, sd);
        sum += PallBallLight[i].rgb * (nukeBallFalloff(d2, b.w * b.w) * (beam * seen[i] * mix(open, 1.0, traced) + (rest - near * (1.0 - seen[i])) * open));
    }
    return sum;
}

// presentation: how much more red a green thing gives back in the balls' light than its colour under the sky says: on film of a burst over a field the grass is golden, and by
// the block's own colour under orange light it was lime. world is the pixel, linear
float ballGold(vec3 world) {
    return 1.0 + 0.9 * max(world.g - world.r, 0.0) / max(world.r, 1e-3);
}
