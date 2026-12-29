// How matter leaves the air: the same as Leaving.java, which gives the numbers and says why. FINES: fall of fresh fine dust and of its smallest grains, m/s, its density from which it falls slower, 1/m, and the power;
// LAID: speeds at which the air lays fine dust and soot down, m/s; the time in which what is not seen passes into the haze, s.
uniform vec4 FINES;
uniform vec3 LAID;
const int STEPS = 8;         // Leaving.STEPS
float fineFall(float density) { return FINES.y + (FINES.x - FINES.y) * pow(clamp(density / FINES.z, 0., 1.), FINES.w); }
// Share left of fine dust of this density in a cell h m high over the ground after t s.
float fineLeft(float density, float h, float t) {
    if (density <= 1e-12) return 1.;
    float a = (FINES.x - FINES.y) / h, c = (FINES.y + LAID.x) / h, x = density / FINES.z, thick = 1., small = (a * pow(min(x, 1.), FINES.w) + c) * t;
    if (small < .01) return exp(-small);          // as good, and no difference of two numbers alike
    if (x > 1.) { float until = log(x) / (a + c); if (t <= until) return exp(-(a + c) * t); t -= until; thick = 1. / x; x = 1.; }
    float was = pow(x, -FINES.w); return thick * pow((was + a / c) * exp(FINES.w * c * t) - a / c, -1. / FINES.w) / x;
}
