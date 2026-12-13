#version 150
// Clipmap fill: the exact mean extinction of the puff in this cell (product of three erf differences), with the puff's
// billows at the cell's centre once the cells resolve them (probeBillow). A strike's cap: the plateau kernel's mean over
// the cell's eight sub-cell points, its edge shifted by the dome noise there.
#include common
in vec4 vPuff;
in vec4 vMatter;
uniform float Cell;
uniform float SliceY;   // the slice's lower y relative to the level origin, m
uniform sampler3D Noise;
uniform float Keep;
uniform float Billows;  // 1 drawn; 0 the exact Gaussians (core_gl_check)
uniform float CapVolume; // the unit plateau's volume (ProbeMath.capVolume)
uniform float CapKeep;   // the edge shift's mean keep (ProbeMath.capKeepBall; 1 without billows)
out vec4 fragColor;

void main() {
    vec2 cell = floor(gl_FragCoord.xy) * Cell;
    if (vMatter.w >= PROBE_CAP_TAG) {
        vec3 r = vec3(vPuff.w, vMatter.x, vPuff.w) * PROBE_CAP_R;
        float amp = PROBE_CAP_LOBES * Billows;
        vec3 at = vec3(cell.x, SliceY, cell.y) - vPuff.xyz;
        // cells beyond the farthest edge the noise can push hold nothing (the noise's reach: 0.75 of its range)
        vec3 mid = (at + 0.5 * Cell) / r;
        if (length(mid) - 0.87 * Cell / min(r.x, r.y) > 1.0 + 1.5 * amp) {
            fragColor = vec4(0.0);
            return;
        }
        float sum = 0.0;
        for (int i = 0; i < 8; i++) {
            vec3 un = (at + (vec3(float(i & 1), float((i >> 1) & 1), float((i >> 2) & 1)) * 0.5 + 0.25) * Cell) / r;
            float d = length(un);
            if (amp > 0.0) d -= 2.0 * amp * probeCapLobes(Noise, un, vMatter.w - PROBE_CAP_TAG);
            sum += probeCapProfile(d);
        }
        float k = 0.125 * sum / (r.x * r.y * r.z * CapVolume * CapKeep);
        fragColor = vec4(vMatter.y * k, vMatter.z * k, 0.0, 0.0);
        return;
    }
    float sx = probeShare(cell.x, cell.x + Cell, vPuff.x, vPuff.w);
    float sz = probeShare(cell.y, cell.y + Cell, vPuff.z, vPuff.w);
    float sy = probeShare(SliceY, SliceY + Cell, vPuff.y, vMatter.x);
    float k = sx * sy * sz / (Cell * Cell * Cell);
    vec3 c = vec3(cell.x + 0.5 * Cell - vPuff.x, SliceY + 0.5 * Cell - vPuff.y, cell.y + 0.5 * Cell - vPuff.z);
    vec3 u = c / vec3(vPuff.w, vMatter.x, vPuff.w);
    k *= probeBillow(Noise, u, vMatter.w, Billows * smoothstep(1.5, 3.0, min(vPuff.w, vMatter.x) / Cell), Keep);
    fragColor = vec4(vMatter.y * k, vMatter.z * k, 0.0, 0.0);
}
