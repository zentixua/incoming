# /// script
# dependencies = ["pyopengl", "numpy"]
# ///
"""Review probe (PR #812 round 2): where the dust march's knot (dustwall.glsl dwKnot) lands on a ray through thin haze into a
long dense wall with no clear gap, and what a reader in the haze then sees, on Mesa llvmpipe, no game or GPU:

    uv run tools/dust_wall_knot_bias_probe.py

The scene is dust_wall_split_probe.py's (haze 2e-4/block from the eye to the haze's end, a wall 2e-3/block from 850 for 2000
blocks, a reader 700 blocks out). The chord deviation of a long wall falls slowly past its face, so a mean of the level
crossings weighted by that deviation lands deep inside the wall: the readers' first interval then holds wall opacity in
front of the haze reader, and the ray without a gap differs from its neighbour whose haze ended before the wall (the spires'
pair). Gates (exit 1): the knot within 60 blocks of the wall's face (the profile's bend), the reader within 0.1 of the exact
transmission, the no-gap ray within 0.1 of the gap ray (the bound dust-wave.md held before this PR loosened it to 0.15).
"""
import sys
from pathlib import Path

import numpy as np

ROOT = Path(__file__).resolve().parents[1]
harness = ROOT / "tools/see_through_gl.py"
gl = {"__file__": str(harness)}
exec(compile(harness.read_text().split("\ncontext()\n", 1)[0], str(harness), "exec"), gl)
g = gl["g"]
context, target, quad, read, loc, check, expand = (gl[n] for n in ("context", "target", "quad", "read", "loc", "check", "expand"))
CORE = gl["CORE"]
SHADERS = ROOT / "mod/src/main/resources/assets/incoming/shaders"

STUBS = """#version 150
float dwFloorEye(vec2 xz) { return 0.0; }
float dwOpenEye(vec3 p) { return 1.0; }
vec2 dwSoilAt(vec2 xz) { return vec2(0.0); }
float dwAirT(float t, float dy) { return 1.0; }
vec3 dwAirLight(vec3 rd) { return vec3(0.0); }
uniform vec4 DwEye; uniform vec4 DwRing; uniform vec4 DwLife; uniform vec4 DwBall; uniform vec3 DwBallLight; uniform float DwCut;
uniform vec3 DwFire; uniform vec2 DwRelief; uniform vec4 DwSurge;
#define DW_ANALYTIC
// thin haze (Haze.y 1/block) from the eye to Haze.z, a dense wall (Haze.x 1/block) from Haze.w for 2000 blocks
uniform vec4 Haze;
float dwAnalytic(vec3 g) {
    float x = g.x, h = g.y;
    if (h < 0.0 || h > 50.0 || x < 0.0) return 0.0;
    float s = x < Haze.z ? Haze.y : 0.0;
    if (x >= Haze.w && x < Haze.w + 2000.0) s += Haze.x;
    return s;
}
float dwAnalyticBound(vec3 g) { return 60.0; }
"""
LAYER = (SHADERS / "include/wall_layer.glsl").read_text()
PREFIX = LAYER[LAYER.index("float wallPrefixT("):LAYER.index("// Share of the dust's light")]
BODY = PREFIX + """
uniform float End, Steps, Foot, Jit, At;
out vec4 fragColor;
void main() {
    gDwKnotsOn = true;
    float j = fract(Jit + 0.618034 * gl_FragCoord.x);
    vec4 w = dwMarch(vec3(1.0, 0.0, 0.0), End, j, Foot, int(Steps));
    if (!gDwInB && gDwSplit.y == 0.0) gDwSplit = vec4(gDwLastEnd, gDwLastEnd, w.a, 0.0);
    fragColor = vec4(wallPrefixT(At, gDwDepth.x, gDwSplit.x, gDwSplit.z, gDwSplit.y, gDwDepth.y, w.a), gDwSplit.z, gDwSplit.x, gDwLastEnd);
}
"""
HAZE, WALL, WALL_FROM, AT = 2e-4, 2e-3, 850.0, 700.0


def exact(haze_end):
    return float(np.exp(-(HAZE * min(AT, haze_end) + WALL * max(0.0, min(AT, WALL_FROM + 2000) - WALL_FROM))))


context()
vs = (CORE / "fx_dustwall.vsh").read_text()
p = gl["compileProgram"](gl["compileShader"](vs, g.GL_VERTEX_SHADER),
                         gl["compileShader"](expand(STUBS + (SHADERS / "include/dustwall.glsl").read_text() + BODY), g.GL_FRAGMENT_SHADER),
                         validate=False)
g.glUseProgram(p)
g.glUniform4f(loc(p, "DwEye"), 0, 25, 0, 100)
g.glUniform4f(loc(p, "DwRing"), 1e6, 0, 100, 1e6)
g.glUniform4f(loc(p, "DwLife"), 1e4, 0.05, 0, 0)
g.glUniform2f(loc(p, "DwRelief"), 0, 0)
g.glUniform1f(loc(p, "End"), 4000)
g.glUniform1f(loc(p, "Steps"), 96)
g.glUniform1f(loc(p, "DwDetail"), 1.0)
g.glUniform1f(loc(p, "Foot"), 0.0027)
g.glUniform1f(loc(p, "At"), AT)
target(64, 1, [(g.GL_RGBA32F, g.GL_RGBA)])


def ray(haze_end):
    g.glUniform4f(loc(p, "Haze"), WALL, HAZE, haze_end, WALL_FROM)
    out = []
    for jit in (0.11, 0.37, 0.63, 0.89):
        g.glUniform1f(loc(p, "Jit"), jit)
        quad(p)
        out.append(read(64, 1)[0].astype(np.float64))
    return np.concatenate(out).mean(0)


print("knot on a ray through haze into a long wall (face 850), reader at 700:")
rows = {}
for end in (650.0, 750.0, 775.0, 850.0):
    r = ray(end)
    rows[end] = r
    print(f"  haze end {end:.0f}: reader T {r[0]:.3f} (exact {exact(end):.3f}), A ends at {r[2]:.0f} with T {r[1]:.3f}, last dust {r[3]:.0f}")
nogap, gap = rows[850.0], rows[650.0]
check(abs(nogap[2] - WALL_FROM) < 60, f"the knot sits at the profile's bend (face {WALL_FROM:.0f}): {nogap[2]:.0f}")
check(abs(nogap[0] - exact(850.0)) < 0.1, f"the haze reader sees the haze, not the wall: {nogap[0]:.3f} against {exact(850.0):.3f}")
check(abs(nogap[0] - gap[0]) < 0.1, f"the no-gap ray and the gap ray agree within 0.1 at the reader: {abs(nogap[0] - gap[0]):.3f}")
if gl["FAILED"]:
    sys.exit(f"knot bias probe failed: {len(gl['FAILED'])}")
