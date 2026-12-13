#version 150
// Froxel injection: the slice's optical depth along the froxel's centre ray, exact in depth (erf), the lateral Gaussian
// widened by the froxel's footprint; plus that depth times the puff's own sun transmittance and times its soot share.
#include common
in vec4 vPuff;
in vec4 vMatter;
uniform mat4 InvViewProj;
uniform vec3 Forward;
uniform vec2 Size;       // froxels across and down
uniform vec2 Depths;     // this slice's view depths, m
uniform float PixelAngle;// froxel lateral size per metre of depth
uniform vec3 SunDir;
out vec4 fragColor;

void main() {
    vec2 ndc = gl_FragCoord.xy / Size * 2.0 - 1.0;
    vec4 far = InvViewProj * vec4(ndc, 1.0, 1.0);
    vec3 dir = normalize(far.xyz / far.w);
    float along = max(dot(dir, Forward), 0.05);
    float t0 = Depths.x / along;
    float t1 = Depths.y / along;
    float w = 0.5 * (Depths.x + Depths.y) * PixelAngle;
    float sh = sqrt(vPuff.w * vPuff.w + w * w / 12.0);
    float sv = sqrt(vMatter.x * vMatter.x + w * w / 12.0);
    float tau = probeRayTau(vMatter.y, vec3(0.0), dir, vPuff.xyz, sh, sv, t0, t1);
    vec3 mid = dir * 0.5 * (t0 + t1);
    float toSun = probeRayTau(vMatter.y, mid, SunDir, vPuff.xyz, vPuff.w, vMatter.x, 0.0, 1.0e5);
    float soot = vMatter.y > 0.0 ? vMatter.z / vMatter.y : 0.0;
    fragColor = vec4(tau, tau * exp(-toSun), tau * soot, 0.0);
}
