// Frame fireballs and jets (FxLights): their light on the effects layer's particles, one a vertex (fx.vsh), and on its thin smoke, one a pixel (fx.fsh).

// fireballs (FxLights), one column per ball: camera-relative center and radius (0 — absent); surface illuminance
// relative to light around eye, with color, and on-screen fire (w)
uniform mat4 FxBalls;
uniform mat4 FxBallLight;

const vec3 LUMA = vec3(0.2126, 0.7152, 0.0722);
// no ball illumination beyond this many radii (smooth fade from halfway): no shadows, so at night distant ball light
// would also hit smoke behind hills
const float BALL_REACH = 16.0;

// light at point p (from the camera) by fireballs on the screen (share of white, eye adaptation — already in
// FxBallLight): at the surface
// of the ball — its irradiance, farther — as (r/d)²; from the knee on — not brighter than the ball's own fire on
// screen: a lit thing is never brighter than
// its source. Sky light on screen is not multiplied in here: the night is already in eye adaptation (Sight.exposure); a
// second time it dimmed
// fire on smoke and particles at night 3 times
// tau: the depth of a wide trail's matter (as wide as ribbonBillow, fx.fsh), 0 for all else. What the eye sees of thick smoke is its near side: a ball behind it lights the far one, and an ICBM's
// trail before the fire of its own strike shone pink all over.
vec3 balls(vec3 p, float tau) {
    vec3 sum = vec3(0.0);
    for (int i = 0; i < 4; i++) {
        float r = FxBalls[i].w;
        if (r <= 0.0) continue;
        vec3 v = FxBalls[i].xyz - p;
        float d2 = max(dot(v, v), r * r), reach = BALL_REACH * r * BALL_REACH * r;
        float near = 1.0;
        if (tau > 0.0) near -= 0.45 * (1.0 - exp(-0.5 * tau)) * (1.0 + dot(v, p) / max(length(v) * length(p), 1e-4));
        vec3 add = near * FxBallLight[i].rgb * (r * r / d2) * (1.0 - smoothstep(0.25 * reach, reach, d2));
        sum += add / (1.0 + dot(add, LUMA) / max(FxBallLight[i].w, 1e-4));
    }
    return sum;
}
