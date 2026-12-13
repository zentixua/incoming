#version 150
// Froxel injection: the slice's optical depth along the froxel's centre ray, exact in depth (erf), the lateral Gaussian
// widened by the froxel's footprint; plus that depth times the puff's own sun transmittance, times its soot share and times
// its whole optical depth along the sun's line through the slice (the slab the sun crosses: the light's "away" part); the
// puff's billows where it is densest on the ray. A strike's cap: the plateau's chord in the slice, its radius shifted by the
// dome noise where the ray passes nearest the centre (one shift per ray, the same in every slice), lit by its chords
// toward and across the sun.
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
uniform float CapVolume; // the unit plateau's volume (ProbeMath.capVolume)
uniform float CapKeep;   // the edge shift's mean keep on the screen (ProbeMath.capKeepDisc; 1 without billows)
out vec4 fragColor;

void cap(vec3 dir, float t0, float t1) {
    vec3 r = vec3(vPuff.w, vMatter.x, vPuff.w) * PROBE_CAP_R;
    vec3 q = dir / r;
    float tm = dot(vPuff.xyz / r, q) / dot(q, q);
    float s = 1.0;
    if (Billows > 0.0) s = max(1.0 + 2.0 * PROBE_CAP_LOBES * probeCapLobes(Noise, (dir * tm - vPuff.xyz) / r, vMatter.w - PROBE_CAP_TAG), 0.0);
    // the hard ellipsoid of the plateau's volume, its radius shifted
    float req = pow(CapVolume / 4.18879, 1.0 / 3.0) * s;
    vec2 ch = probeCapChord(vec3(0.0), dir, vPuff.xyz, r.x * req, r.y * req);
    float a = max(ch.x, t0), b = min(ch.y, t1);
    if (b <= a) {
        fragColor = vec4(0.0);
        return;
    }
    float rho = vMatter.y / (r.x * r.x * r.y * CapVolume * CapKeep);
    float tau = rho * (b - a);
    vec3 mid = dir * clamp(tm, a, b);
    vec2 sun = probeCapChord(mid, SunDir, vPuff.xyz, r.x * req, r.y * req);
    float toSun = rho * max(sun.y, 0.0);
    float across = rho * max(sun.y - sun.x, 0.0);
    float soot = vMatter.y > 0.0 ? vMatter.z / vMatter.y : 0.0;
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
