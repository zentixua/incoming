# /// script
# dependencies = ["pyopengl", "numpy"]
# ///
"""Strike smoke hides what lies behind it: the shipped layer quads' front law (fx.vsh pall and heroClip, fx.fsh hero_front.glsl
heroFrontAt per fragment)
on Mesa llvmpipe, no game or GPU.

    uv run tools/hero_front_gl.py [checkout]

A frame of strike smoke alone keeps its volumes in the screen grid (PallPass, HeroTiles); the layer's quads behind them (a
fireball sprite, sparks, flames, trails, far models) take the grid's sums at their own pixel and depth, as the volumes' ray reads
them. A synthetic grid (320 × 180 frame, cells 20 pixels, slices from 1 to 256 blocks as PallPass lays them) holds a cloud of
optical depth 2 between 60 and 120 blocks over the left half of the screen. A point straight ahead at 200 blocks behind it must
pass e^-2 of its light, one at 30 blocks in front all of it, one in the cloud's middle about e^-1, and one behind the right half
(no cloud there) all of it; without a grid this frame (HeroFrontF.w 0) every point passes all. Exit 1 on a failed check."""
from pathlib import Path
import math
import sys

import numpy as np

args = sys.argv[1:]
root = Path(args[0]).resolve() if args else Path(__file__).resolve().parents[1]
harness = Path(__file__).resolve().parent / "see_through_gl.py"
namespace = {"__file__": str(harness)}
exec(compile(harness.read_text().split("\ncontext()\n", 1)[0], str(harness), "exec"), namespace)
namespace["INCLUDE"] = root / "mod/src/main/resources/assets/incoming/shaders/include"
g = namespace["g"]
context, target, texture, quad, read, loc, check = (
    namespace[n] for n in ("context", "target", "texture", "quad", "read", "loc", "check"))

FRAME_W, FRAME_H, CELL = 320, 180, 20
NEAR, FAR, SLICES, COLUMNS = 1.0, 256.0, 64, 8
CLOUD_FROM, CLOUD_TO, CLOUD_TAU = 60.0, 120.0, 2.0

VERTEX = """#version 150
in vec3 Position;
void main() { gl_Position = vec4(Position.xy, 0.0, 1.0); }
"""
FRAGMENT = """#version 150
#moj_import <incoming:pall.glsl>
#moj_import <incoming:mushroom.glsl>
#moj_import <incoming:pall_front.glsl>
uniform sampler2D Sampler1;
uniform vec4 Probe[8];
out vec4 fragColor;
%s
void main() {
    // column i: the eye-relative point Probe[i].xyz
    vec3 p = Probe[int(gl_FragCoord.x)].xyz;
    fragColor = vec4(pall(p) * heroFrontAt(%s), 0.0, 0.0, 1.0);
}
"""


def shipped(path, name):
    """A function's whole text (its signature to its closing brace) from a shipped shader."""
    text = path.read_text()
    start = text.index(name)
    depth, i = 0, text.index("{", start)
    while True:
        depth += {"{": 1, "}": -1}.get(text[i], 0)
        i += 1
        if depth == 0:
            return text[start:i]


def boundary(k):
    return 0.0 if k <= 0 else NEAR * math.exp(k * math.log(FAR / NEAR) / SLICES)


def grid_sums():
    """The grid's sum atlas (fx_pall_froxel_sum layout): slice k's tile holds, per cell, the share still seen at boundary k + 1."""
    cx, cy = FRAME_W // CELL, FRAME_H // CELL
    atlas = np.zeros((cy * SLICES // COLUMNS, cx * COLUMNS, 4), np.float32)
    for k in range(SLICES):
        z = boundary(k + 1)
        depth = CLOUD_TAU * min(max((z - CLOUD_FROM) / (CLOUD_TO - CLOUD_FROM), 0.0), 1.0)
        x0, y0 = (k % COLUMNS) * cx, (k // COLUMNS) * cy
        atlas[y0:y0 + cy, x0:x0 + cx, 3] = 1.0
        # the cloud over the left half of the screen
        atlas[y0:y0 + cy, x0:x0 + cx // 2, 3] = math.exp(-depth)
    return atlas


def view_projection():
    """A 70° perspective looking down −z (column-major for GL)."""
    f, aspect, n, fa = 1 / math.tan(math.radians(35)), FRAME_W / FRAME_H, 0.05, 4000.0
    m = np.zeros((4, 4), np.float32)
    m[0, 0], m[1, 1] = f / aspect, f
    m[2, 2], m[2, 3] = (fa + n) / (n - fa), 2 * fa * n / (n - fa)
    m[3, 2] = -1
    return m


def main():
    context()
    pall = shipped(root / "mod/src/main/resources/assets/incoming/shaders/core/fx.vsh", "float pall(vec3 p)")
    # the quad's place as fx.vsh hands it to the fragment (heroClip), with its point as p
    vsh = (root / "mod/src/main/resources/assets/incoming/shaders/core/fx.vsh").read_text()
    clip = vsh[vsh.index("heroClip = (DwViewProj"):].split("=", 1)[1].split(";", 1)[0].replace("Position / unfold", "p").strip()
    program = namespace["compileProgram"](namespace["compileShader"](VERTEX, g.GL_VERTEX_SHADER),
                                          namespace["compileShader"](namespace["expand"](FRAGMENT % (pall, clip)), g.GL_FRAGMENT_SHADER),
                                          validate=False)
    vp = view_projection()
    # a point at the screen's left-half centre (x −0.5 in NDC) or right-half centre (+0.5) at view depth d
    def point(ndc_x, d):
        return (ndc_x * d * vp[0, 0] ** -1, 0.0, -d)
    cases = [("straight through the cloud, 200 blocks", point(-0.5, 200), math.exp(-CLOUD_TAU)),
             ("in front of the cloud, 30 blocks", point(-0.5, 30), 1.0),
             ("in the cloud's middle, 90 blocks", point(-0.5, 90), math.exp(-CLOUD_TAU / 2)),
             ("behind the clear right half, 200 blocks", point(0.5, 200), 1.0)]
    atlas = grid_sums()
    sums = texture(g.GL_RGBA32F, g.GL_RGBA, atlas.shape[1], atlas.shape[0], atlas.reshape(-1, 4))
    g.glBindTexture(g.GL_TEXTURE_2D, sums)
    g.glTexParameteri(g.GL_TEXTURE_2D, g.GL_TEXTURE_MIN_FILTER, g.GL_LINEAR)
    g.glTexParameteri(g.GL_TEXTURE_2D, g.GL_TEXTURE_MAG_FILTER, g.GL_LINEAR)
    empty = texture(g.GL_RGBA32F, g.GL_RGBA, 4, 4, np.zeros((16, 4), np.float32))
    for grid in (True, False):
        target(len(cases), 1, [(g.GL_RGBA32F, g.GL_RGBA)])
        g.glUseProgram(program)
        for unit, name in ((0, "Sampler1"), (1, "Sampler5"), (2, "Sampler9"), (3, "Sampler10"), (4, "Sampler11")):
            g.glActiveTexture(g.GL_TEXTURE0 + unit)
            g.glBindTexture(g.GL_TEXTURE_2D, empty)
            g.glUniform1i(loc(program, name), unit)
        g.glActiveTexture(g.GL_TEXTURE0 + 14)
        g.glBindTexture(g.GL_TEXTURE_2D, sums)
        g.glUniform1i(loc(program, "HeroFront"), 14)
        g.glActiveTexture(g.GL_TEXTURE0 + 13)
        g.glBindTexture(g.GL_TEXTURE_3D, 0)
        g.glUniform1i(loc(program, "PallOpen"), 13)
        # a frame of strike smoke alone: the light frame's ambient (w 1), no pall, mushrooms or dust pass
        g.glUniform4f(loc(program, "PallAmbient"), 0.5, 0.5, 0.5, 1.0)
        g.glUniformMatrix4fv(loc(program, "DwViewProj"), 1, True, vp)
        g.glUniform4f(loc(program, "HeroFrontF"), CELL, NEAR, FAR, 1.0 if grid else 0.0)
        g.glUniform2f(loc(program, "HeroFrontFrame"), FRAME_W, FRAME_H)
        for i, (_, p, _) in enumerate(cases):
            g.glUniform4f(loc(program, f"Probe[{i}]"), p[0], p[1], p[2], 0.0)
        quad(program)
        out = read(len(cases), 1)
        for i, (what, _, want) in enumerate(cases):
            got = float(out[0, i, 0])
            if not grid:
                want = 1.0
            print(f"{'grid' if grid else 'no grid'}: {what}: passes {got:.3f} (want {want:.3f})")
            check(abs(got - want) < 0.03 + 0.05 * want, f"{'grid' if grid else 'no grid'}: {what} passes {got:.3f} of its light, want {want:.3f}")
    return bool(namespace["FAILED"])


if __name__ == "__main__":
    sys.exit(main())
