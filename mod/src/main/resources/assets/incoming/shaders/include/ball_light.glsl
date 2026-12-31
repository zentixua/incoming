// Light of the nuclear balls on the world's faces (fx_nuke, fx_nuke_hand); after pall.glsl and nuke.glsl.

// the strongest balls and caps at the eye: place from it and radius; light on a white wall at the surface, the frame's exposure in it, and the air's extinction
uniform mat4 PallBalls;
uniform mat4 PallBallLight;
// ceiling of each one's light, 0: none
uniform vec4 BallHeld;
// the dust of each one's wave (UnderDust): how far its edge is from ground zero, length behind it where the wind still lifts, optical depth from above, top; height of the ground at the eye from it, or of the level the dust rests on there (NukePall)
uniform mat4 BallDust;
uniform float BallGround;
// how the lit frame is brought to the screen, of the day (NukeLight.day): x, by the film curve of a shader pack that drew it (packLit); y, its bright end drawn together (ballShown). 0 by night and with the flash switched off
uniform vec2 BallFilm;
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
    // the engine's light, or what stands for it while a wall breaks (OpenAir.late)
    vec2 light = texelFetch(PallOpen, (ivec3(floor(q)) + ivec3(PallOpenWrap)) % ivec3(PALL_OPEN_SIZE), 0).ra;
    return max(light.x, light.y);
}

// What a light whose strongest channel is most is taken by to stay under a ceiling: one share for all channels, so the hue stays. Each channel held by itself turns orange light
// white, then green, in rings
float ballHeld(float most, float ceiling) {
    return 1.0 / sqrt(1.0 + most * most / (ceiling * ceiling));
}

// A ball's light for a player who switched the flash off (NukeLight.GENTLE): brought under the ceiling most as a whole, so that no land near the ball is white; most 0: as it is
vec3 ballGentle(vec3 light, float most) {
    if (most <= 0.0) return light;
    return light * ballHeld(max(max(light.r, light.g), light.b), most);
}

// Share of a ball's light that comes through its wave's dust to a place r blocks from ground zero and z above the ground; 1 where the wave is yet to come and over the dust.
// dust: a column of BallDust; how much of it is above z is the layer's law (PallField.column). Grey light through a cloud of depth t is 1 / (1 + 3/4 (1 - g) t), g = .6 as the engine has it.
// presentation: dark dust takes more than that, but by its own law the land under it was black and one lost the ground; and it takes the light as it climbs into its way, evenly while the wind lifts it:
// by the amount lifted most went within a few hundredths of a second, a hard line running over the land
float ballDust(vec4 dust, float r, float z) {
    float s = dust.x - r;
    if (s <= 0.0) return 1.0;
    if (dust.z <= 0.0) return 1.0;
    float h = clamp(z / dust.w, 0.0, 1.0);
    return mix(1.0, 1.0 / (1.0 + 0.3 * dust.z * pow(1.0 - h, 2.45) * (1.0 + 0.83 * h)), smoothstep(0.0, dust.y, s));
}

// Whether a face sees any of the ball's disc over its own horizon, 0 to 1 (nv, wide as in nukeBallCosine). fx_nuke_shadow asks no ray of a face that sees none: it takes no beam, and
// the haze's light round the ball is not held back from it (it is its share already). A thousandth of the beam, at a thousand noons, lit the walls of a sealed cave
float ballFaces(float nv, float wide) {
    return smoothstep(-wide, -0.5 * wide, nv);
}

// Fireball world light at eye-relative p, normal n, linear, on white wall (like PallSunLight): Lambertian sphere (MushroomModel.light) emits L·R²/max(d², R²).
// Its beam (nukeBallCosine, nukeBallRough) is held back by what stands in its way: seen is the share of each ball's disc the point sees (BallShadow). What the air
// scatters and the lit land throws back (nukeBallFace) comes from all round and has no shadow, but for the haze close round the ball (nukeBallNear): a shaded face is dark and warm, not black.
// open: how open to the sky the air here is; without shadows (traced 0) it alone says how much of the beam comes in too, and the one answer gives way to the other
vec3 ballLight(vec3 p, vec3 n, vec4 seen, float open, float traced) {
    vec3 sum = vec3(0.0);
    for (int i = 0; i < 4; i++) {
        vec4 b = PallBalls[i];
        if (b.w <= 0.0) continue;
        vec3 l = b.xyz - p;
        float d2 = dot(l, l), d = sqrt(d2), sd = PallBallLight[i].w * d;
        vec3 v = l / max(d, 1e-3);
        float nv = dot(n, v), wide = min(b.w / max(d, 1e-3), 1.0), direct = exp(-sd), c = nukeBallCosine(nv, wide);
        float beam = direct * (c + nukeBallRough(c, n.y)) * ballFaces(nv, wide), rest = nukeBallFace(nv, v.y, n.y, sd, PALL_LAND, 1.0, 0.0) - direct * max(nv, 0.0) + nukeBallBounce(sd), near = nukeBallNear(nv, sd);
        sum += ballGentle(PallBallLight[i].rgb * (ballDust(BallDust[i], length(l.xz), p.y - BallGround) * nukeBallFalloff(d2, b.w * b.w) * (beam * mix(open, seen[i], traced) + (rest - near * traced * (1.0 - seen[i]) * ballFaces(nv, wide)) * open)), BallHeld[i]);
    }
    return ballGentle(sum, step(1e-9, dot(BallHeld, vec4(1.0))) * 0.7);
}

// presentation: how much more red a green thing gives back in the balls' light than its colour under the sky says: on film of a burst over a field the grass is golden, and by
// the block's own colour under orange light it was lime. world is the pixel, linear
float ballGold(vec3 world) {
    return 1.0 + 0.9 * max(world.g - world.r, 0.0) / max(world.r, 1e-3);
}

// The balls in level water at p, seen from the eye, linear on white: a path of light toward the eye. The slopes of small waves are spread evenly round zero (Cox and Munk 1954,
// mean square .04: a fresh breeze, est.), the disc spreads them more; Fresnel by Schlick. Light on a white wall is E, so of a mirror E·F·exp(-tan²/s)/(4·s·cos·cos⁴)
vec3 ballGlitter(vec3 p, vec4 seen, float open, float traced) {
    vec3 sum = vec3(0.0), toEye = -normalize(p);
    for (int i = 0; i < 4; i++) {
        vec4 b = PallBalls[i];
        if (b.w <= 0.0) continue;
        vec3 l = b.xyz - p;
        float d2 = dot(l, l), d = sqrt(d2), wide = min(b.w / max(d, 1e-3), 1.0);
        vec3 v = l / max(d, 1e-3);
        // the part of a low ball that stands over the water
        v = normalize(vec3(v.x, max(v.y, 0.42 * wide), v.z));
        vec3 h = normalize(v + toEye);
        float up = max(h.y, 0.05), spread = 0.04 + 0.25 * wide * wide, mirror = 0.02 + 0.98 * pow(1.0 - clamp(dot(h, v), 0.0, 1.0), 5.0);
        float slope = (1.0 - up * up) / (up * up);
        sum += ballGentle(PallBallLight[i].rgb * (ballDust(BallDust[i], length(l.xz), p.y - BallGround) * nukeBallFalloff(d2, b.w * b.w) * exp(-PallBallLight[i].w * d) * mix(open, seen[i], traced) * mirror * exp(-slope / spread) / (4.0 * spread * max(toEye.y, 0.15) * up * up * up * up)), BallHeld[i]);
    }
    return ballGentle(sum, step(1e-9, dot(BallHeld, vec4(1.0))) * 0.7);
}

// Light on the lit world to the screen, linear: washed toward white far over it (PALL_CROSS, pallWashWhite); by day the bright end is drawn together under white (pallPeak), by night cut off
// there, hue kept both ways. own: what of it was there without the balls: that stays as it is, or snow and far haze would grow dull with the first light of a ball and jump back with the last
vec3 ballShown(vec3 lit, vec3 own) {
    float drawn = BallFilm.y * smoothstep(0.0, 0.3, 1.0 - dot(own, PALL_LUMA) / max(dot(lit, PALL_LUMA), 1e-6));
    lit += vec3(PALL_CROSS * max(dot(lit, PALL_LUMA) - 1.0, 0.0));
    lit = pallWashWhite(lit);
    return mix(lit / max(max(max(lit.r, lit.g), lit.b), 1.0), pallPeak(lit), drawn);
}

// A shader pack's finished frame has been through its film curve: what it shows as f stands for more light than f, and more of the light does not make it so many times as bright. So the light
// is taken back through the curve, the ball's added there, and shown through it again; multiplied as a plain colour, sunlit land was one flat orange at white. The curve is x / (1 + x)
// (Reinhard et al. 2002, eq. 3): t times the light then shows t f / (1 + (t - 1) f), Photon's own curve (Lottes 2016) within .06 from a third of white on, .1 in darker land (BallExposureTest).
// own: the frame's channel at the frame's exposure, as the sky beside it has it; block: what the frame would show under one white; added: the ball's light, whites. All linear
float packLit(float own, float block, float added) {
    float light = own / max(1.0 - own, 0.004) + added * block / max(1.0 - block, 0.25);
    return light / (1.0 + light);
}
