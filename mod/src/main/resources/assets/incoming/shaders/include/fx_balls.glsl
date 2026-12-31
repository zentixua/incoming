// Frame fireballs and jets (FxLights): their light on the effects layer's particles, one a vertex (fx.vsh), and on its thin smoke, one a pixel (fx.fsh).

// fireballs (FxLights), one column per ball: camera-relative center and radius (0 — absent); surface illuminance
// relative to light around eye, with color, and on-screen fire (w)
uniform mat4 FxBalls;
uniform mat4 FxBallLight;

const vec3 LUMA = vec3(0.2126, 0.7152, 0.0722);
// no ball illumination beyond this many radii (smooth fade from halfway): no shadows, so at night distant ball light
// would also hit smoke behind hills
const float BALL_REACH = 16.0;

// light at point p (from the camera) of ball i on the screen (share of white, eye adaptation — already in
// FxBallLight), to: the unit way to it. At the surface
// of the ball — its irradiance, farther — as (r/d)²; from the knee on — not brighter than the ball's own fire on
// screen: a lit thing is never brighter than
// its source. Sky light on screen is not multiplied in here: the night is already in eye adaptation (Sight.exposure); a
// second time it dimmed
// fire on smoke and particles at night 3 times
// What a thing's own shade takes comes off this, never off the light before the knee: a nuclear ball lights many times over it, and a tenth of that was as bright as the whole
vec3 ballAt(int i, vec3 p, out vec3 to) {
    float r = FxBalls[i].w;
    to = vec3(0.0, 1.0, 0.0);
    if (r <= 0.0) return vec3(0.0);
    vec3 v = FxBalls[i].xyz - p;
    float far2 = dot(v, v), d2 = max(far2, r * r), reach = BALL_REACH * r * BALL_REACH * r;
    to = v / sqrt(max(far2, 1e-8));
    vec3 add = FxBallLight[i].rgb * (r * r / d2) * (1.0 - smoothstep(0.25 * reach, reach, d2));
    return add / (1.0 + dot(add, LUMA) / max(FxBallLight[i].w, 1e-4));
}

// of all of them
vec3 balls(vec3 p) {
    vec3 sum = vec3(0.0), to;
    for (int i = 0; i < 4; i++) sum += ballAt(i, p, to);
    return sum;
}
