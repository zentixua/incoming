// The nuclear balls that light the world, and the open air their light comes through (fx_nuke and its parts); after pall.glsl.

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
    // the engine's light, or what stands for it while a wall breaks (OpenAir.late)
    vec2 light = texelFetch(PallOpen, (ivec3(floor(q)) + ivec3(PallOpenWrap)) % ivec3(PALL_OPEN_SIZE), 0).ra;
    return max(light.x, light.y);
}

// What a light whose strongest channel is most is taken by to stay under a ceiling: one share for all channels, so the hue stays. Each channel held by itself turns orange light
// white, then green, in rings
float ballHeld(float most, float ceiling) {
    return 1.0 / sqrt(1.0 + most * most / (ceiling * ceiling));
}
