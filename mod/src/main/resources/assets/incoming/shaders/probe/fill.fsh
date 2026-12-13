#version 150
// Clipmap fill: the exact mean extinction of the puff in this cell (product of three erf differences).
#include common
in vec4 vPuff;
in vec4 vMatter;
uniform float Cell;
uniform float SliceY;   // the slice's lower y relative to the level origin, m
out vec4 fragColor;

void main() {
    vec2 cell = floor(gl_FragCoord.xy) * Cell;
    float sx = probeShare(cell.x, cell.x + Cell, vPuff.x, vPuff.w);
    float sz = probeShare(cell.y, cell.y + Cell, vPuff.z, vPuff.w);
    float sy = probeShare(SliceY, SliceY + Cell, vPuff.y, vMatter.x);
    float k = sx * sy * sz / (Cell * Cell * Cell);
    fragColor = vec4(vMatter.y * k, vMatter.z * k, 0.0, 0.0);
}
