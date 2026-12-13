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
