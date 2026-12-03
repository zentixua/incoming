// Frame fireballs (FxLights) for the effects layer's particles and ribbons (fx.vsh balls), light per vertex.

// fireballs (FxLights), one column per ball: camera-relative center and radius (0 — absent); surface illuminance
// relative to light around eye, with color, and on-screen fire (w)
uniform mat4 FxBalls;
uniform mat4 FxBallLight;

const vec3 LUMA = vec3(0.2126, 0.7152, 0.0722);
// no ball illumination beyond this many radii (smooth fade from halfway): no shadows, so at night distant ball light
// would also hit smoke behind hills
const float BALL_REACH = 16.0;
