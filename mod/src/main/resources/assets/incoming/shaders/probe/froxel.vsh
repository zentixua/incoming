#version 150
// Froxel injection: one quad per puff over its screen footprint, for one depth slice.
in vec2 Corner;
in vec4 Puff;   // centre relative to the eye (m), sigma_h
in vec4 Matter; // sigma_v, extinction, soot extinction, billow phase
uniform mat4 ViewProj;
uniform vec3 Forward;
uniform vec2 ProjScale; // projection x and y scales (cot of the half angles)
out vec4 vPuff;
out vec4 vMatter;

void main() {
    vPuff = Puff;
    vMatter = Matter;
    // a cap's plateau reaches 2.29 sigma, 3.4 with its billows pushed out (common.glsl)
    float r = mix(3.0, 3.5, step(2.0, Matter.w)) * max(Puff.w, Matter.x);
    float depth = dot(Puff.xyz, Forward);
    vec2 lo = vec2(-1.0);
    vec2 hi = vec2(1.0);
    if (length(Puff.xyz) > 1.2 * r && depth > r) {
        vec4 c = ViewProj * vec4(Puff.xyz, 1.0);
        vec2 ndc = c.xy / c.w;
        // conservative radius: the sphere seen at its nearest depth, padded for the view's edges
        vec2 rad = 1.3 * r * ProjScale / max(depth - r, 0.05);
        lo = max(ndc - abs(rad), vec2(-1.0));
        hi = min(ndc + abs(rad), vec2(1.0));
    }
    gl_Position = vec4(mix(lo, hi, Corner), 0.0, 1.0);
}
