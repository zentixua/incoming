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
