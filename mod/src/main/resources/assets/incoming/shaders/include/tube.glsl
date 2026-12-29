// Thin smoke as a volume (client/far/SmokeTubes; held to its law by tools/tube_gl.py): a piece of a trail is a line A–B of smoke spread by a
// Gaussian of width sigma to all sides (a convolution surface of a line: McCormack and Sherstyuk 1998). Across a view ray the spread line
// is a flat Gaussian swept along the line's shadow, so its depth has a closed form for every angle, the end-on one too, and the
// pieces of a trail add up to the trail exactly wherever it is cut: no joints, no ends, no strip.

// standard normal distribution function (Abramowitz–Stegun 7.1.26)
float tubePhi(float x) {
    float z = abs(x) * 0.70710678, t = 1.0 / (1.0 + 0.3275911 * z);
    float tail = 0.5 * (((((1.061405429 * t - 1.453152027) * t) + 1.421413741) * t - 0.284496736) * t + 0.254829592) * t * exp(-z * z);
    if (x > 0.0) return 1.0 - tail;
    return tail;
}

// the same within a hundredth, and back: where along the ray the matter lies
float tubeStep(float x) {
    return 1.0 / (1.0 + exp(-1.702 * x));
}

float tubeBack(float p) {
    return log(p / (1.0 - p)) * 0.58754407;
}

const float TUBE_PAST = 2.5;
// mean of tubeStep over places spread evenly up to x (its integral)
float tubeEven(float x) {
    return max(x, 0.0) + log(1.0 + exp(-1.702 * abs(x))) * 0.58754407;
}

// The line's matter as the ray from the eye along `way` (unit) meets it before the world, `world` along it. a, b: the line's ends from the eye; sigma at each. Out: x: matter over
// the ray per unit of the line's extinction per metre, 1; y: the mean place along the line, 0…1; z: the mean distance along the ray; w: the
// spread of that distance.
vec4 tubeRay(vec4 a, vec4 b, vec3 way, float world) {
    float za = dot(a.xyz, way), zb = dot(b.xyz, way), rise = zb - za;
    // only what lies up to TUBE_PAST sigmas behind the eye and behind the world's face counts: of the rest nothing is seen, and the less there is of it the
    // better a mean and a spread stand for the matter's places
    float past = TUBE_PAST * max(a.w, b.w), per = 0.0;
    if (abs(rise) > 1e-3) per = 1.0 / rise;
    float c0 = (-past - za) * per, c1 = (world + past - za) * per;
    float q0 = clamp(min(c0, c1), 0.0, 1.0), q1 = clamp(max(c0, c1), 0.0, 1.0);
    if (abs(rise) < 1e-3) { q0 = 0.0; q1 = 1.0; }
    if (q1 - q0 < 1e-5) return vec4(0.0, q0, world, 1.0);
    vec4 line = b - a;
    b = a + line * q1;
    a += line * q0;
    za = dot(a.xyz, way);
    zb = dot(b.xyz, way);
    vec3 pa = a.xyz - way * za, u = b.xyz - way * zb - pa;
    float seen = length(u);
    float near = clamp(-dot(pa, u) / max(seen * seen, 1e-12), 0.0, 1.0);
    float sigma = mix(a.w, b.w, near);
    vec3 across = u / max(seen, 1e-6);
    float along = dot(pa, across), span = max(seen / sigma, 0.02), mid = (along + 0.5 * seen) / sigma;
    float h2 = max(dot(pa, pa) - along * along, 0.0) / (sigma * sigma);
    float x0 = mid - 0.5 * span, x1 = mid + 0.5 * span;
    float share = max(tubePhi(x1) - tubePhi(x0), 0.0);
    float f0 = exp(-0.5 * x0 * x0) * 0.39894228, f1 = exp(-0.5 * x1 * x1) * 0.39894228;
    float held = max(share, 1e-7);
    float mean = clamp((f0 - f1) / held, x0, x1);
    float spread = clamp(1.0 + (x0 * f0 - x1 * f1) / held - mean * mean, 0.0, 0.25 * span * span);
    float q = clamp((mean - x0) / span, 0.0, 1.0), lean = (zb - za) / span;
    float depth = length(b.xyz - a.xyz) * 0.39894228 / (sigma * sigma * span) * exp(-0.5 * h2) * share;
    float at = mix(za, zb, q), wide = sqrt(sigma * sigma + spread * lean * lean);
    // the share of it before the world and not behind the eye: matter as the bell lies about its mean; along the ray, where the line runs with it, evenly
    float bell = tubeStep((world - at) / wide) - tubeStep(-at / wide), even = bell, long_ = abs(zb - za) / sigma;
    if (long_ > 1.0) {
        float lo = min(za, zb) / sigma, hi = max(za, zb) / sigma, far = min(world / sigma, hi + 20.0);
        even = (tubeEven(far - lo) - tubeEven(far - hi) - tubeEven(-lo) + tubeEven(-hi)) / long_;
    }
    depth *= max(mix(bell, even, smoothstep(0.6, 0.95, 12.0 * spread / (span * span))), 0.0);
    return vec4(depth, mix(q0, q1, q), at, wide);
}

// Depth from a place in the tube, c from its axis in sigmas, to the open along d (unit): f the part of d across the axis, to the unit
// side `side`; centre: the depth across the middle. Along the tube the way ends after TUBE_PATH sigmas (not physical: an endless
// line's would never).
const float TUBE_PATH = 7.0;
float tubeOut(vec3 c, float centre, vec3 side, float f) {
    float q = dot(c, side), b2 = max(dot(c, c) - q * q, 0.0), g = max(f, 1e-3);
    return centre * exp(-0.5 * b2) * (tubeStep(q + g * TUBE_PATH) - tubeStep(q)) / g;
}

// How hard the noise works on smoke out2 (squared, in sigmas) from the axis: the rim is rougher than the core, and so the outline billows.
const float TUBE_CORE = 0.35, TUBE_RIM = 0.35, TUBE_MOST = 1.1;
float tubeRough(float out2) {
    return min(TUBE_CORE + TUBE_RIM * out2, TUBE_MOST);
}

// Clumps: how many times the mean matter lies where the noise is n (mean 0, spread 1), rough: tubeRough there: the mean over the noise is 1
// everywhere (tube_gl.py); detail: how much of the noise a pixel resolves, 0…1, which rough has in it. Whole smoke has no clear hole in it; smoke torn `torn`, 0…1, breaks into scraps with clear air between.
float tubeClump(float torn, float rough, float n, float detail) {
    float whole = exp(rough * n - 0.5 * rough * rough * (1.0 + 0.125 * min(rough, 1.6)));    // billows lie a little more above their mean than below
    if (torn <= 0.0) return whole;
    float k = 0.5 + torn, x = (1.0 - torn) / k;
    float scraps = max(1.0 - torn + k * n, 0.0) / (k * (x * tubePhi(x) + 0.39894228 * exp(-0.5 * x * x)));
    return mix(whole, mix(1.0, scraps, detail), min(2.0 * torn, 1.0));
}

// How uneven the clumps are (the variance of tubeClump), and the depth that such smoke needs for as much light to be stopped on the mean as the even smoke of
// `depth` stops: lumps hide what is in them behind one another. Without it a trail came out a fifth narrower and paler than its law
// (matter spread by a gamma law of that variance: the mean of exp(-g c) is (1 + g v)^(-1/v)). TUBE_ALIKE: neighbouring places on a ray share their lumps.
const float TUBE_ALIKE = 2.3;
float tubeUneven(float torn, float rough, float detail) {
    float r2 = rough * rough;
    return mix(r2 * (1.0 + 0.5 * r2 * (1.0 + 0.33 * r2)), (0.5 + 1.6 * torn) * detail * detail, min(2.0 * torn, 1.0));
}

float tubeEvened(float depth, float uneven) {
    float v = max(TUBE_ALIKE * uneven, 1e-3);
    return (exp(min(depth * v, 3.0)) - 1.0) / v + max(depth - 3.0 / v, 0.0);
}

// The noise of a trail `width` m wide at a place: lumps as wide as the trail and finer, their lengths fixed powers of two that come and
// go with the width, so nothing slides as it grows. Out: the value (spread 1), its rise a metre toward `sun`, and the share
// of the clumps a pixel resolves, 0…1. foot: metres a pixel covers there.
const float TUBE_CELLS = 8.0;       // lattice cells along the noise volume's edge (TubeNoise)
const float TUBE_SPREADS = 4.6, TUBE_SLOPE = 18.7;   // what its bytes reach: spreads of the value, and of the value per cell (TubeNoise, and what reading between texels takes)
const float TUBE_FINER = 0.6;      // a length's weight over the one twice as long
vec3 tubeNoise(sampler3D noise, vec3 at, float width, float foot, float age, vec3 sun) {
    float level = log2(max(width, 0.05) * 1.4), base = floor(level), late = level - base;
    float span = exp2(base + 1.0), power = 0.0, kept = 0.0, fall = pow(TUBE_FINER, late);
    vec2 sum = vec2(0.0);
    for (int i = 0; i < 4; i++) {
        float weight = fall, own = base + 1.0 - float(i);
        if (i == 0) weight = late;
        if (i == 3) weight *= 1.0 - late;
        if (i > 0) fall *= TUBE_FINER;
        float seen = weight * (1.0 - smoothstep(0.3, 0.6, foot / span));
        if (seen > 0.01) {
            // each length drifts its own way as the smoke ages: together they boil
            vec3 way = fract(own * vec3(0.37, 0.61, 0.83)) - 0.5;
            vec4 s = textureLod(noise, at / (span * TUBE_CELLS) + way * (0.02 * age) + way.zxy, 0.0) * 2.0 - 1.0;
            sum += seen * vec2(s.w * TUBE_SPREADS, dot(s.xyz, sun) * TUBE_SLOPE / span);
        }
        power += weight * weight;
        kept += seen * seen;
        span *= 0.5;
    }
    return vec3(sum * inversesqrt(max(kept, 1e-4)), sqrt(kept / max(power, 1e-4)));
}

// Linear light of smoke with this share of the frame covered, in display values, as the matter engine lays its own (matter/shown.glsl).
vec3 tubeShown(vec3 light, float cover) {
    vec3 c = light / max(cover, 1e-4);
    c = pow(max(c + 0.15 * max(dot(c, vec3(0.2126, 0.7152, 0.0722)) - 1.0, 0.0), vec3(0.0)), vec3(0.4545455));
    float k = max(max(c.r, c.g), c.b);
    if (k > 0.6) c *= (0.6 + 0.4 * (1.0 - exp((0.6 - k) / 0.4))) / k;
    return c * cover;
}
