// Smoke matter probe: closed-form Gaussian integrals, the same formulas as client/fx/probe/ProbeMath.java.
const float PROBE_SQRT2 = 1.41421356;
const float PROBE_TWO_PI_15 = 15.7496099; // (2 pi)^1.5
const float PROBE_SQRT2PI = 2.50662827;

float probeErf(float x) {
    float a = abs(x);
    float t = 1.0 / (1.0 + 0.3275911 * a);
    float y = 1.0 - (((((1.061405429 * t - 1.453152027) * t) + 1.421413741) * t - 0.284496736) * t + 0.254829592) * t * exp(-a * a);
    return sign(x) * y;
}

// share of a unit Gaussian (centre c, deviation s) between a and b
float probeShare(float a, float b, float c, float s) {
    return 0.5 * (probeErf((b - c) / (PROBE_SQRT2 * s)) - probeErf((a - c) / (PROBE_SQRT2 * s)));
}

// optical depth along o + t d (d unit) between t0 and t1 of a puff of cross-section e, centre c, deviations sh (x, z), sv (y)
float probeRayTau(float e, vec3 o, vec3 d, vec3 c, float sh, float sv, float t0, float t1) {
    float ih = 1.0 / (sh * sh);
    float iv = 1.0 / (sv * sv);
    vec3 p = o - c;
    float a = (d.x * d.x + d.z * d.z) * ih + d.y * d.y * iv;
    float b = -((p.x * d.x + p.z * d.z) * ih + p.y * d.y * iv);
    float cc = (p.x * p.x + p.z * p.z) * ih + p.y * p.y * iv;
    float tm = b / a;
    float qmin = max(0.0, cc - b * b / a);
    float sa = inversesqrt(a);
    float norm = e / (PROBE_TWO_PI_15 * sh * sh * sv);
    return norm * exp(-0.5 * qmin) * PROBE_SQRT2PI * sa * probeShare(t0, t1, tm, sa);
}

// ---- light on matter: the young cloud's model (include/hero.glsl heroShade), so the crossfade changes no light.
// probeBeamMu and probeDiffuse are pall.glsl's pallBeamMu and pallDiffuse verbatim (ProbeShaderTest keeps them equal):
// the two-stream slab with a beam (PallLight).
float probeBeamMu(float k, float mu) {
    float d = k * k * mu * mu - 1.0;
    if (abs(d) >= 0.05) return mu;
    if (d < 0.0) return 0.9746794 / k;
    return 1.0246951 / k;
}

float probeDiffuse(float w, float g, float tau, float tc, float ground, float mu1, float f1, float mu2, float f2, float top, float bottom, float c) {
    float q = 1.0 - w * g;
    float k = sqrt(max(3.0 * (1.0 - w) * q, 1e-6));
    float p = 0.6666667 * k / q;
    float e = exp(-k * tc);
    float m1 = probeBeamMu(k, mu1), m2 = probeBeamMu(k, mu2);
    float a1 = 0.75 * w * m1 * m1 * f1 * (1.0 + g * (1.0 - w)) / (k * k * m1 * m1 - 1.0);
    float b1 = 0.75 * w * m1 * f1 - 3.0 * m1 * (1.0 - w) * a1;
    float a2 = 0.75 * w * m2 * m2 * f2 * (1.0 + g * (1.0 - w)) / (k * k * m2 * m2 - 1.0);
    float b2 = 0.75 * w * m2 * f2 - 3.0 * m2 * (1.0 - w) * a2;
    float e1 = exp(-tc / m1), e2 = exp(-tc / m2);
    float r1 = top - a1 - a2 + 0.6666667 * (b1 + b2);
    float r2 = bottom + ground * (m1 * f1 * e1 + m2 * f2 * e2) - ((1.0 - ground) * a1 + 0.6666667 * (1.0 + ground) * b1) * e1
            - ((1.0 - ground) * a2 + 0.6666667 * (1.0 + ground) * b2) * e2;
    float m11 = 1.0 + p, m12 = e * (1.0 - p), m21 = e * (1.0 - ground - (1.0 + ground) * p), m22 = 1.0 - ground + (1.0 + ground) * p;
    float det = m11 * m22 - m12 * m21;
    float c1 = (r1 * m22 - m12 * r2) / det, c2 = (m11 * r2 - m21 * r1) / det;
    float x = exp(-k * tau), y = exp(-k * (tc - tau));
    float t1 = exp(-tau / m1), t2 = exp(-tau / m2);
    float i0 = c1 * x + c2 * y + a1 * t1 + a2 * t2;
    float i1 = k / q * (c2 * y - c1 * x) + b1 * t1 + b2 * t2;
    return i0 + c * i1;
}

// Henyey-Greenstein without 1/(4 pi) (fx_pall.glsl hg)
float probeHg(float g, float c) {
    float k = 1.0 + g * g - 2.0 * g * c;
    return (1.0 - g * g) / (k * sqrt(k));
}

// delta-Eddington soot (SmokeGrid.SOOT_W, SOOT_G) and dust asymmetry (SmokeGrid.DUST_G), as hero.glsl
const float PROBE_SOOT_W = 0.31034483;
const float PROBE_SOOT_G = 0.33333334;
const float PROBE_DUST_G = 0.375;
// ground albedo under the matter (pall.glsl PALL_LAND)
const float PROBE_LAND = 0.2;

// light per unit extinction (already times the albedo) of matter with soot share sootShare and dust albedo dustW, at optical
// depth toSun from the sun with away beyond it along the sun's line, up above it and down below it; heroShade's law: sun by
// the two-stream slab plus its single-scattered peak, sky and the sunlit ground from below by the vertical slab. sun = (x, y,
// z, daylight), view = the eye ray's direction
vec3 probeLight(float sootShare, vec3 dustW, float toSun, float away, float up, float down, vec3 view, vec4 sun, vec3 sunLight,
                vec3 sky) {
    vec3 w = mix(dustW, vec3(PROBE_SOOT_W), sootShare);
    float g = mix(PROBE_DUST_G, PROBE_SOOT_G, sootShare);
    vec3 light = vec3(0.0);
    if (sun.w > 0.0) {
        float cs = g * dot(-view, sun.xyz);
        light += vec3(probeDiffuse(w.r, g, toSun, toSun + away, 0.0, 1.0, sunLight.r, 1.0, 0.0, 0.0, 0.0, cs),
                probeDiffuse(w.g, g, toSun, toSun + away, 0.0, 1.0, sunLight.g, 1.0, 0.0, 0.0, 0.0, cs),
                probeDiffuse(w.b, g, toSun, toSun + away, 0.0, 1.0, sunLight.b, 1.0, 0.0, 0.0, 0.0, cs));
        light += sunLight * (0.25 * probeHg(g, dot(view, sun.xyz)) * exp(-min(toSun, 30.0)));
    }
    // the ground under the matter lit by the sun through the matter's whole depth along the sun (est.: heroLightDepths)
    vec3 bottom = sunLight * (PROBE_LAND * max(sun.y, 0.0)) * exp(-min(toSun + away, 30.0));
    float cv = g * -view.y;
    vec3 vertical = vec3(probeDiffuse(w.r, g, up, up + down, PROBE_LAND, 1.0, 0.0, 1.0, 0.0, sky.r, bottom.r, cv),
            probeDiffuse(w.g, g, up, up + down, PROBE_LAND, 1.0, 0.0, 1.0, 0.0, sky.g, bottom.g, cv),
            probeDiffuse(w.b, g, up, up + down, PROBE_LAND, 1.0, 0.0, 1.0, 0.0, sky.b, bottom.b, cv));
    light += max(vertical, vec3(0.0));
    return w * light;
}

// billows of one puff (the young cloud's matter rows, hero.glsl matterAt): the Gaussian profile g at u (offset in the
// puff's sigmas) eroded by the noise riding with the puff (tile 4 sigma: about eight billows across the cap, self-similar
// growth; its phase the puff's own, fixed for life), divided by the erosion's mean keep over a ball (keep, ProbeMath.keepBall),
// so the eroded puff carries its extinction. Returned as the factor on the smooth extinction; sharp (0..1) fades the
// billows in while the cells resolve them (presentation: billows; the matter and where it is are the ledger's)
float probeBillow(sampler3D noise, vec3 u, float phase, float sharp, float keep) {
    if (sharp <= 0.0) return 1.0;
    float g = exp(-min(0.5 * dot(u, u), 30.0));
    float n = texture(noise, u * 0.25 + phase * vec3(7.31, 3.17, 5.71)).r;
    float cut = 0.5 * (1.0 - n);
    float e = clamp((g - cut) / max(1.0 - cut, 1e-3), 0.0, 1.0);
    return mix(1.0, e / (max(g, 1e-6) * keep), sharp);
}

// ---- the cap's drawn kernel: the young cloud's (hero.glsl heroCapProfile, heroCapD, HERO_LOBES; ProbeMath.CAP_*). A
// strike's cap layers draw together in cap radii PROBE_CAP_R times their joint sigmas: a ring under a dome by the cap's torus
// share, a plateau with a smooth edge, its edge shifted by dome noise riding with the cap (presentation: billows; the matter
// is the ledger's). A cap instance's billow phase (times 0.999) and torus share (hundredths) ride on PROBE_CAP_TAG; its
// extinction and soot are per unit cap volume (ProbePass.place).
const float PROBE_CAP_R = 2.29;
const float PROBE_CAP_EDGE = 0.05;
const float PROBE_CAP_LOBES = 0.32;
const float PROBE_CAP_TAG = 2.0;
const float PROBE_CAP_RING = 0.5;
const float PROBE_CAP_DOME_Y = 0.35;
const float PROBE_CAP_DOME_R = 0.8;
const float PROBE_CAP_DOME_H = 0.65;

// billow phase (x) and torus share (y) of a cap instance's tag
vec2 probeCapTag(float w) {
    float k = w - PROBE_CAP_TAG;
    return vec2(fract(k) / 0.999, floor(k) / 100.0);
}

float probeCapProfile(float d) {
    return 1.0 - smoothstep(1.0 - PROBE_CAP_EDGE, 1.0, d);
}

float probeSmin(float a, float b, float k) {
    float h = max(k - abs(a - b), 0.0) / k;
    return min(a, b) - h * h * k * 0.25;
}

float probeCapD(float rho, float y, float torus) {
    float a = PROBE_CAP_RING * torus, b = 1.0 - a;
    float ring = length(vec2(rho - a, y)) / b;
    float dome = length(vec2(rho / PROBE_CAP_DOME_R, (y - PROBE_CAP_DOME_Y * torus) / PROBE_CAP_DOME_H));
    return probeSmin(ring, dome, 0.15 * torus + 1e-3);
}

// dome noise at un (offset in cap radii; two domes per cap radius) with a half-weight octave (hero.glsl heroDomes; the
// mean keep it gives is ProbeMath.capKeep)
float probeCapLobes(sampler3D noise, vec3 un, float phase) {
    vec3 c = un * 0.25 + phase * vec3(7.31, 3.17, 5.71);
    return texture(noise, c).r - 0.5 + 0.5 * (texture(noise, c * 2.0 + vec3(0.41, 0.17, 0.83)).r - 0.5);
}

// the ray's parameter interval inside the ellipsoid of radii (rh, rv, rh) about c, from o along d; empty: x > y
vec2 probeEllipsoid(vec3 o, vec3 d, vec3 c, float rh, float rv) {
    vec3 p = (o - c) / vec3(rh, rv, rh);
    vec3 q = d / vec3(rh, rv, rh);
    float a = dot(q, q), b = dot(p, q), cc = dot(p, p) - 1.0;
    float disc = b * b - a * cc;
    if (disc <= 0.0) return vec2(1.0, 0.0);
    float r = sqrt(disc);
    return vec2((-b - r) / a, (-b + r) / a);
}

// ---- display: pall.glsl pallShown with pallDisplay, shoulder, PALL_CROSS (ProbeShaderTest keeps them equal), the young
// cloud's way to the screen
const vec3 PROBE_LUMA = vec3(0.2126, 0.7152, 0.0722);
const float PROBE_CROSS = 0.15;

float probeDisplay(float v) {
    return pow(max(v, 0.0), 0.4545455);
}

vec3 probeShoulder(vec3 c) {
    float m = max(max(c.r, c.g), c.b);
    if (m <= 0.6) return c;
    return c * ((0.6 + 0.4 * (1.0 - exp(-(m - 0.6) / 0.4))) / m);
}

vec3 probeShown(vec3 light, float cover) {
    float shownCover = cover;
    vec3 medium = light / max(cover, 1e-4);
    float lum = dot(medium, PROBE_LUMA);
    if (lum > 1.0 && cover > 1e-4) {
        shownCover = min(cover * lum, 1.0);
        medium *= cover / shownCover;
    }
    medium += vec3(PROBE_CROSS * max(dot(medium, PROBE_LUMA) - 1.0, 0.0));
    return probeShoulder(vec3(probeDisplay(medium.r), probeDisplay(medium.g), probeDisplay(medium.b))) * shownCover;
}

// ---- air between the eye and the matter: pall.glsl pallAlong, pallAirDepth, pallAir, pallAirLightOf (ProbeShaderTest)
const float PROBE_AIR_HEIGHTS = 0.15;

float probeAlong(float x) {
    if (abs(x) < 1e-3) return 1.0 - 0.5 * x;
    float y = max(x, -80.0);
    return (1.0 - exp(-y)) / y;
}

float probeAirDepth(float t, float dy, float haze, float clean, float weather, float kh) {
    float d = max(t, 0.0), rise = dy * d * kh;
    return d * (haze * probeAlong(rise) + clean * probeAlong(rise * PROBE_AIR_HEIGHTS) + weather);
}

// share of a point's light at t m along a ray of vertical share dy that reaches the eye through the frame's air (haze,
// clean air, weather at the eye, 1/m; 1 / haze height scale, 1/m); the rest of its opacity shows the air's own light
float probeAir(vec4 air, float t, float dy) {
    return exp(-probeAirDepth(t, dy, air.x, air.y, air.z, air.w));
}

// the air's own light along dir, on screen: vanilla's sky without sun, moon and stars (pall.glsl pallAirLightOf)
vec3 probeAirLightOf(vec3 dir, vec3 sky, vec4 fog) {
    float across = length(dir.xz);
    if (dir.y <= 0.0 || across * 16.0 >= 512.0 * dir.y) return fog.rgb;
    float d = 16.0 + (512.0 - 16.0) * (16.0 * across / dir.y) / 512.0;
    return mix(sky, fog.rgb, d < fog.w ? smoothstep(0.0, fog.w, d) : 1.0);
}
