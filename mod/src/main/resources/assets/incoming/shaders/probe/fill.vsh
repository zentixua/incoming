#version 150
// Clipmap fill: one quad per puff over its 4 sigma footprint (3 sigma left 0.8 % of the mass out) in the level's x-z cells, for one y slice.
in vec2 Corner;
in vec4 Puff;   // centre relative to the level origin (m), sigma_h
in vec4 Matter; // sigma_v, extinction (m^2), soot extinction (m^2), billow phase
uniform float Cell;
uniform float Cells;
uniform float SliceY;
out vec4 vPuff;
out vec4 vMatter;

void main() {
    vPuff = Puff;
    vMatter = Matter;
    vec2 lo = (Puff.xz - 4.0 * Puff.w) / Cell;
    vec2 hi = (Puff.xz + 4.0 * Puff.w) / Cell;
    lo = clamp(floor(lo), vec2(0.0), vec2(Cells));
    hi = clamp(ceil(hi), vec2(0.0), vec2(Cells));
    vec2 at = mix(lo, hi, Corner) / Cells;
    gl_Position = vec4(at * 2.0 - 1.0, 0.0, 1.0);
    // a puff of this slab that does not reach this slice draws nothing
    if (abs(SliceY + 0.5 * Cell - Puff.y) > 4.0 * Matter.x + Cell) gl_Position = vec4(2.0, 2.0, 2.0, 1.0);
}
