#version 150
// Froxel injection: the slice's optical depth along the froxel's centre ray, exact in depth (erf), the lateral Gaussian
// widened by the froxel's footprint; plus that depth times the puff's own sun transmittance, times its soot share and times
// its whole optical depth along the sun's line through the slice (the slab the sun crosses: the light's "away" part); the
// puff's billows where it is densest on the ray. A strike's cap: the young cloud's cap kernel along the ray in the slice
// (sixteen samples), its edge shifted by the dome noise at every sample, lit by its depths toward and across the sun from
// the matter's centre on the ray.
#include common
in vec4 vPuff;
in vec4 vMatter;
uniform mat4 InvViewProj;
uniform vec3 Forward;
uniform vec2 Size;       // froxels across and down
uniform vec2 Depths;     // this slice's view depths, m
uniform float PixelAngle;// froxel lateral size per metre of depth
uniform vec3 SunDir;
uniform sampler3D Noise;
uniform float Keep;     // the erosion's mean keep over a Gaussian disc (ProbeMath.keepDisc)
uniform float Billows;  // 1 drawn; 0 the exact Gaussians (core_gl_check)
uniform float CapKeep;   // the edge shift's mean keep (ProbeMath.capKeep; 1 without billows)
out vec4 fragColor;

// the cap's shape at eye-relative p: its torus share, billow phase, shift amplitude (cap radii, 0: smooth) and fine octave
// weight; cap radii r, matter per unit volume rho
struct Cap { vec3 r; float torus, phase, amp, fine, rho; };

// the cap's extinction at eye-relative p (1/m): its edge shifted by the dome noise there (the young cloud's law: every point
// its own shift, hero.glsl heroCapAt), with the fine octave while the froxel resolves a 32nd of the cap
float capAt(vec3 p, Cap c) {
    vec3 un = (p - vPuff.xyz) / c.r;
    float d = probeCapD(length(un.xz), un.y, c.torus);
    if (d > 1.0 + 1.5 * c.amp) return 0.0;
    if (c.amp > 0.0) {
        float lobes = probeCapLobes(Noise, un, c.phase);
        if (c.fine > 0.0) lobes += 0.2 * c.fine * (texture(Noise, un + c.phase * vec3(7.31, 3.17, 5.71) + vec3(0.53, 0.29, 0.17)).r - 0.5);
        d -= 2.0 * c.amp * lobes;
    }
    return c.rho * probeCapProfile(d);
}

// optical depth of the cap from p along d over [a, b]: midpoint samples
float capDepth(vec3 p, vec3 d, float a, float b, Cap c) {
    float sum = 0.0, h = (b - a) / 8.0;
    for (int i = 0; i < 8; i++) sum += capAt(p + d * (a + (float(i) + 0.5) * h), c);
    return sum * max(h, 0.0);
}

void cap(vec3 dir, float t0, float t1) {
    Cap c;
    c.r = vec3(vPuff.w, vMatter.x, vPuff.w) * PROBE_CAP_R;
    vec2 tag = probeCapTag(vMatter.w);
    c.torus = tag.y;
    c.phase = tag.x;
    c.amp = PROBE_CAP_LOBES * Billows;
    c.fine = 1.0 - smoothstep(0.5, 1.0, 0.5 * (Depths.x + Depths.y) * PixelAngle * 32.0 / max(c.r.x, 1e-3));
    c.rho = vMatter.y / (c.r.x * c.r.y * c.r.z * CapKeep);
    // the cap's reach: its edge pushed out by the largest shift
    float reach = 1.05 + 1.5 * c.amp;
    vec2 ch = probeEllipsoid(vec3(0.0), dir, vPuff.xyz, c.r.x * reach, c.r.y * reach);
    float a = max(ch.x, t0), b = min(ch.y, t1);
    if (b <= a) {
        fragColor = vec4(0.0);
        return;
    }
    // sixteen samples over the slice's chord, and the matter's centre along it
    float tau = 0.0, tc = 0.0, h = (b - a) / 16.0;
    for (int i = 0; i < 16; i++) {
        float t = a + (float(i) + 0.5) * h, k = capAt(dir * t, c);
        tau += k;
        tc += k * t;
    }
    if (tau <= 0.0) {
        fragColor = vec4(0.0);
        return;
    }
    tc /= tau;
    tau *= h;
    float soot = vMatter.y > 0.0 ? vMatter.z / vMatter.y : 0.0;
    // a faint slice is lit as open air (its light depths cost 16 samples more)
    if (tau < 1e-4) {
        fragColor = vec4(tau, tau, tau * soot, 0.0);
        return;
    }
    // light depths toward and across the sun from the matter's centre on the ray within the slice
    vec3 mid = dir * tc;
    vec2 sun = probeEllipsoid(mid, SunDir, vPuff.xyz, c.r.x * reach, c.r.y * reach);
    float toSun = capDepth(mid, SunDir, 0.0, max(sun.y, 0.0), c);
    float across = toSun + capDepth(mid, SunDir, min(sun.x, 0.0), 0.0, c);
    fragColor = vec4(tau, tau * exp(-toSun), tau * soot, tau * across);
}

void main() {
    vec2 ndc = gl_FragCoord.xy / Size * 2.0 - 1.0;
    vec4 far = InvViewProj * vec4(ndc, 1.0, 1.0);
    vec3 dir = normalize(far.xyz / far.w);
    float along = max(dot(dir, Forward), 0.05);
    float t0 = Depths.x / along;
    float t1 = Depths.y / along;
    if (vMatter.w >= PROBE_CAP_TAG) {
        cap(dir, t0, t1);
        return;
    }
    float w = 0.5 * (Depths.x + Depths.y) * PixelAngle;
    float sh = sqrt(vPuff.w * vPuff.w + w * w / 12.0);
    float sv = sqrt(vMatter.x * vMatter.x + w * w / 12.0);
    float tau = probeRayTau(vMatter.y, vec3(0.0), dir, vPuff.xyz, sh, sv, t0, t1);
    // light depths where this puff is densest on the ray within the slice (the slice's middle can miss the puff)
    vec3 rel = -vPuff.xyz;
    float ih = 1.0 / (vPuff.w * vPuff.w), iv = 1.0 / (vMatter.x * vMatter.x);
    float qa = (dir.x * dir.x + dir.z * dir.z) * ih + dir.y * dir.y * iv;
    float qb = -((rel.x * dir.x + rel.z * dir.z) * ih + rel.y * dir.y * iv);
    vec3 mid = dir * clamp(qb / qa, t0, t1);
    float toSun = probeRayTau(vMatter.y, mid, SunDir, vPuff.xyz, vPuff.w, vMatter.x, 0.0, 1.0e5);
    float across = probeRayTau(vMatter.y, mid - SunDir * 1.0e4, SunDir, vPuff.xyz, vPuff.w, vMatter.x, 0.0, 2.0e4);
    // the puff's billows where it is densest on the ray, once the froxels resolve them (probeBillow)
    vec3 u = (mid - vPuff.xyz) / vec3(vPuff.w, vMatter.x, vPuff.w);
    tau *= probeBillow(Noise, u, vMatter.w, Billows * smoothstep(1.5, 3.0, min(vPuff.w, vMatter.x) / max(w, 1e-3)), Keep);
    float soot = vMatter.y > 0.0 ? vMatter.z / vMatter.y : 0.0;
    fragColor = vec4(tau, tau * exp(-toSun), tau * soot, tau * across);
}
