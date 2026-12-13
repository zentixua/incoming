#version 150
// Clipmap fill: the exact mean extinction of the puff in this cell (product of three erf differences), with the puff's
// billows at the cell's centre once the cells resolve them (probeBillow).
#include common
in vec4 vPuff;
in vec4 vMatter;
uniform float Cell;
uniform float SliceY;   // the slice's lower y relative to the level origin, m
uniform sampler3D Noise;
uniform float Keep;
uniform float Billows;  // 1 drawn; 0 the exact Gaussians (core_gl_check)
out vec4 fragColor;

void main() {
    vec2 cell = floor(gl_FragCoord.xy) * Cell;
    float sx = probeShare(cell.x, cell.x + Cell, vPuff.x, vPuff.w);
    float sz = probeShare(cell.y, cell.y + Cell, vPuff.z, vPuff.w);
    float sy = probeShare(SliceY, SliceY + Cell, vPuff.y, vMatter.x);
    float k = sx * sy * sz / (Cell * Cell * Cell);
    vec3 c = vec3(cell.x + 0.5 * Cell - vPuff.x, SliceY + 0.5 * Cell - vPuff.y, cell.y + 0.5 * Cell - vPuff.z);
    vec3 u = c / vec3(vPuff.w, vMatter.x, vPuff.w);
    k *= probeBillow(Noise, u, vMatter.w, Billows * smoothstep(1.5, 3.0, min(vPuff.w, vMatter.x) / Cell), Keep);
    fragColor = vec4(vMatter.y * k, vMatter.z * k, 0.0, 0.0);
}
