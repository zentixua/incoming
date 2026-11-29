# /// script
# dependencies = ["pyopengl", "numpy"]
# ///
"""The mushroom stem stands on the ground under it, not on a plane through ground zero's ground: the shipped mushroom.glsl
(mushLoad, mushLine, mushGap, mushMean) on Mesa llvmpipe, no game or GPU.

    uv run tools/mushroom_stem_floor_gl.py [checkout]

A 300 kt surface burst's stem four minutes on (MushroomModel numbers: cap bottom 8639 blocks, stem optical depth 411 across
a base radius of 1671 blocks; no cap, skirt or inflow, so only the stem is read), its ground zero on high ground. An eye
1.5 km out, at several depths under ground zero's ground (a valley), integrates the stem's extinction over 60 blocks along
rays 5° up and 5° down, the way a ray step reads it: inside the mushroom's bounds (mushLine), past its empty space (mushGap),
its noise-free density (mushMean). The two rays cross the same stem: they must take the same optical depth, the stem's own
(its extinction × 60), at every depth. The light's paths through the mushroom (fx_pall.glsl mushTauOf, as shipped) take the
same stem: a path down from a point under ground zero's ground counts what a ray marched there counts, and a long path
down (the view ray's beyond) has no step as its start crosses the plane its samples end at. A cut at a fixed height under ground zero (main: 0.02 of the cap's bottom height,
173 blocks) gives one ray the stem and the other none where the eye stands at that height, and none to both under it: a
boundary at eye level, clear below the horizon and dust above it, that turns into dust everywhere once the eye rises through
that height. Exit 1 on a failed check."""
from pathlib import Path
import sys

import numpy as np

args = sys.argv[1:]
root = Path(args[0]).resolve() if args else Path(__file__).resolve().parents[1]
harness = Path(__file__).resolve().parent / "see_through_gl.py"
namespace = {"__file__": str(harness)}
exec(compile(harness.read_text().split("\ncontext()\n", 1)[0], str(harness), "exec"), namespace)
namespace["INCLUDE"] = root / "mod/src/main/resources/assets/incoming/shaders/include"
g = namespace["g"]
context, target, texture, bind, quad, read, loc, check = (
    namespace[n] for n in ("context", "target", "texture", "bind", "quad", "read", "loc", "check"))

VERTEX = """#version 150
in vec3 Position;
void main() { gl_Position = vec4(Position.xy * 2.0 - 1.0, 0.0, 1.0); }
"""
FRAGMENT = """#version 150
#moj_import <incoming:pall.glsl>
#moj_import <incoming:mushroom.glsl>
uniform sampler2D Table;
// x: eye height relative to ground zero's ground (blocks), y: elevation of the ray (degrees)
uniform vec2 Probe;
out vec4 fragColor;
void main() {
    // pixel column 0: 5° up, column 1: 5° down; row r: the eye's depth under ground zero's ground
    int column = int(gl_FragCoord.x), row = int(gl_FragCoord.y);
    float depth = texelFetch(Table, ivec2(64 + row, 1), 0).r;
    float elevation = radians(column == 0 ? 5.0 : -5.0);
    Mush m = mushLoad(Table, 0);
    // the eye 1500 blocks from ground zero along x, depth under its ground, looking toward it
    m.base = vec3(1500.0, depth, 0.0);
    vec3 dir = vec3(cos(elevation), sin(elevation), 0.0);
    vec2 span = mushLine(m, vec3(0.0), dir);
    float tau = 0.0, ds = 0.25;
    for (int i = 0; i < 240; i++) {
        float t = (float(i) + 0.5) * ds;
        if (t < span.x || t > span.y) continue;
        vec3 q = mushLocal(m, dir * t);
        if (mushGap(m, q) > 0.0) continue;
        tau += mushMean(m, q).y * ds;
    }
    fragColor = vec4(tau, span.x, span.y, 1.0);
}
"""


LIGHT = """#version 150
#moj_import <incoming:pall.glsl>
#moj_import <incoming:mushroom.glsl>
uniform sampler2D Table;
out vec4 fragColor;
%s
%s
void main() {
    // row r: the start's height under ground zero's ground (Table row 1, texels 64..); x 0: a 60-block path 5° down, its
    // matter marched (as the first program) beside mushTauOf's depth; x 1: a 12 000-block path 30° down (the beyond)
    int column = int(gl_FragCoord.x), row = int(gl_FragCoord.y);
    float depth = texelFetch(Table, ivec2(64 + row, 1), 0).r;
    Mush m = mushLoad(Table, 0);
    m.base = vec3(1500.0, depth, 0.0);
    float e = radians(column == 0 ? -5.0 : column == 1 ? -30.0 : -20.0), len = column == 0 ? 60.0 : 12000.0;
    float yaw = radians(column == 2 ? 45.0 : 0.0);
    vec3 v = vec3(cos(e) * cos(yaw), sin(e), cos(e) * sin(yaw));
    if (column == 2) {
        // a long path sideways from the eye: what a ray marched along it gathers, in 4-block steps to 2400 blocks (the column's
        // far side; its density beyond, under the plane, is none)
        float sideways = 0.0;
        for (int i = 0; i < 600; i++) {
            vec3 q = mushLocal(m, v * ((float(i) + 0.5) * 4.0));
            if (mushGap(m, q) <= 0.0) sideways += mushMean(m, q).y * 4.0;
        }
        fragColor = vec4(mushTauOf(m, vec3(0.0), v, len, vec4(0.0, 1.0, 0.0, 0.0)), sideways, 0.0, 1.0);
        return;
    }
    float marched = 0.0;
    for (int i = 0; i < 240; i++) {
        vec3 q = mushLocal(m, v * ((float(i) + 0.5) * 0.25));
        if (mushGap(m, q) <= 0.0) marched += mushMean(m, q).y * 0.25;
    }
    fragColor = vec4(mushTauOf(m, vec3(0.0), v, len, vec4(0.0, 1.0, 0.0, 0.0)), marched, 0.0, 1.0);
}
"""


def shipped(name):
    """A function's whole text (its signature to its closing brace) from the checkout's fx_pall.glsl."""
    text = (namespace["INCLUDE"] / "fx_pall.glsl").read_text()
    start = text.index(name)
    depth, i = 0, text.index("{", start)
    while True:
        depth += {"{": 1, "}": -1}.get(text[i], 0)
        i += 1
        if depth == 0:
            return text[start:i]


def light_paths(table, cap_bottom):
    """mushTauOf against the stem the rays draw, around the plane its samples end at (0.02 cap bottom heights under ground zero)."""
    consts = "\n".join(line for line in (namespace["INCLUDE"] / "fx_pall.glsl").read_text().splitlines()
                       if line.startswith("const vec4 MUSH_AT") or line.startswith("const vec4 MUSH_PART"))
    program = namespace["compileProgram"](namespace["compileShader"](VERTEX, g.GL_VERTEX_SHADER),
                                          namespace["compileShader"](namespace["expand"](LIGHT % (consts, shipped("float mushTauOf("))),
                                                                     g.GL_FRAGMENT_SHADER), validate=False)
    plane = 0.02 * cap_bottom
    depths = [100.0, plane - 4, plane - 1, plane - 0.25, plane + 0.25, plane + 1, plane + 4, 300.0]
    row = np.zeros((2, 80, 4), np.float32)
    row[0] = table
    row[1, 64:64 + len(depths), 0] = depths
    target(3, len(depths), [(g.GL_RGBA32F, g.GL_RGBA)])
    g.glUseProgram(program)
    bind(program, 0, texture(g.GL_RGBA32F, g.GL_RGBA, 80, 2, row.reshape(-1, 4)))
    g.glUniform1i(loc(program, "Table"), 0)
    quad(program)
    out = read(3, len(depths))
    for r, depth in enumerate(depths):
        path, marched = out[r, 0, 0], out[r, 0, 1]
        print(f"start {depth:6.1f} under ground zero's ground: 60 blocks 5° down, light path τ {path:.3f}, marched {marched:.3f}; "
              f"12 km 30° down τ {out[r, 1, 0]:.3f}")
        check(abs(path - marched) < 0.15 * marched,
              f"start {depth:.1f} under ground zero's ground: the light's path down counts the stem the rays draw ({path:.3f} / {marched:.3f})")
        side, side_marched = out[r, 2, 0], out[r, 2, 1]
        if depth > 0.02 * cap_bottom + 2:
            check(abs(side - side_marched) < 0.15 * side_marched,
                  f"start {depth:.1f} under ground zero's ground: a long path sideways counts the column it crosses ({side:.2f} / {side_marched:.2f})")
    beyond = out[1:7, 1, 0]
    steps = np.abs(np.diff(beyond))
    check(steps.max() < 0.05 * beyond.max(),
          f"a long path down has no step where its start crosses the plane its samples end at (largest {steps.max():.3f} of {beyond.max():.3f})")


def main():
    context()
    program = namespace["compileProgram"](namespace["compileShader"](VERTEX, g.GL_VERTEX_SHADER),
                                          namespace["compileShader"](namespace["expand"](FRAGMENT), g.GL_FRAGMENT_SHADER),
                                          validate=False)
    cap_bottom, stem_tau, stem_r, wall = 8639.0, 411.3, 1606.0, 1671.0
    flare = wall - 0.85 * stem_r
    row = np.zeros((2, 80, 4), np.float32)
    t = row[0]
    t[0] = (0, 0, 0, 1)
    t[1] = (0, 0, 12000, 6000)
    t[2] = (9000, 3000, 2500, 12000)
    t[3] = (500, 500, 9000, 3000)
    t[4] = (1000, 0, 1000, 240)
    t[6] = (10367, stem_r, flare, stem_tau)
    t[10] = (288, 0, cap_bottom, 3 * stem_r)
    # (the first: 50 blocks above ground zero's ground, where every version draws the stem: the reference)
    depths = [-50.0, 20.0, 150.0, 170.0, 173.0, 176.0, 200.0, 400.0]
    row[1, 64:64 + len(depths), 0] = depths
    table = texture(g.GL_RGBA32F, g.GL_RGBA, 80, 2, row.reshape(-1, 4))
    target(2, len(depths), [(g.GL_RGBA32F, g.GL_RGBA)])
    g.glUseProgram(program)
    bind(program, 0, table)
    g.glUniform1i(loc(program, "Table"), 0)
    quad(program)
    out = read(2, len(depths))
    # the stem's own optical depth over 60 blocks there (its extinction τ/2r × the edge share 340 blocks inside the wall)
    stem = out[0, 0, 0]
    check(stem > 0.5 * 60 * stem_tau / (2 * wall), f"the stem 50 blocks above ground zero's ground: τ {stem:.3f} over 60 blocks")
    for r, depth in enumerate(depths[1:], 1):
        up, down = out[r, 0, 0], out[r, 1, 0]
        print(f"eye {depth:5.0f} under ground zero's ground: 5° up τ {up:.3f}, 5° down τ {down:.3f} (the stem's {stem:.3f})")
        check(abs(up - down) < 0.02 * stem,
              f"eye {depth:.0f} blocks under ground zero's ground: the rays up and down cross the same stem ({up:.3f} / {down:.3f})")
        check(abs(down - stem) < 0.02 * stem and abs(up - stem) < 0.02 * stem,
              f"eye {depth:.0f} blocks under ground zero's ground: the stem's matter down to the ground under it ({up:.3f} / {down:.3f})")
    light_paths(row[0], cap_bottom)
    return bool(namespace["FAILED"])


if __name__ == "__main__":
    sys.exit(main())
