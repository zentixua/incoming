// The world in the balls' light as the screen shows it (fx_nuke, fx_nuke_even, fx_nuke_hand); after pall.glsl.

// how the lit frame is brought to the screen, of the day (NukeLight.day): x, by the film curve of a shader pack that drew it (packLit); y, its bright end drawn together (ballShown). 0 by night and with the flash switched off
uniform vec2 BallFilm;

// presentation: how much more red a green thing gives back in the balls' light than its colour under the sky says: on film of a burst over a field the grass is golden, and by
// the block's own colour under orange light it was lime. world is the pixel, linear
float ballGold(vec3 world) {
    return 1.0 + 0.9 * max(world.g - world.r, 0.0) / max(world.r, 1e-3);
}

// Light on a white block's face in the pixel, linear, so that lin / it is the block's colour: open where that explains the pixel. Brighter than it allows (a shader pack's room, a lamp in the
// hand): the colour's hue is kept, not turned white. traced 0 (no shadows): as it is
vec3 ballBase(vec3 lin, vec3 open, float traced) {
    vec3 over = lin / max(open, vec3(1e-6));
    return open * mix(1.0, max(max(max(over.r, over.g), over.b), 1.0), traced);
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
