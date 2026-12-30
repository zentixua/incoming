# /// script
# dependencies = ["pyopengl", "numpy"]
# ///
"""Condensation rings before and behind a fireball: the shipped fx_rings.fsh on Mesa llvmpipe, no game or GPU.

    uv run tools/rings_gl.py [checkout]

A white ball 600 blocks wide, 3000 off, seen from the ground, with a sheet of mist round it at a third of its height, whose far side the ray meets
behind the ball. While the ball gives way to the engine's smoke it is there by a half: whole behind it stands white smoke, or nothing. What stands behind a ball never
dims the light of the ball itself: the frame there, white, keeps it; and half a ball lets the mist behind it through by half. Beside the ball the ring is as it was: some light is added. Exit 1 on a failed check."""
from pathlib import Path
import math
import sys

import numpy as np

args = sys.argv[1:]
root = Path(args[0]).resolve() if args else Path(__file__).resolve().parents[1]
harness = Path(__file__).resolve().parent / "see_through_gl.py"
namespace = {"__file__": str(root / "tools/see_through_gl.py")}
exec(compile(harness.read_text().split("\ncontext()\n", 1)[0], str(harness), "exec"), namespace)
g = namespace["g"]
context, target, quad, read, loc, check = (namespace[n] for n in ("context", "target", "quad", "read", "loc", "check"))

SIDE, WIDE, ROWS, SLICES, STEP_LOG2 = 256, 100, 29, 37, 12 / 31
VERTEX = "#version 150\nin vec3 Position;\nvoid main() { gl_Position = vec4(Position.xy, 0.0, 1.0); }\n"
FAR, RADIUS, UP, VIEW = 3000.0, 600.0, 200.0, 0.35      # distance and radius of the ball, height of the sheet, half of the view's angle (tangent)


def flat(unit, texels, inside=g.GL_RGBA32F, kind=g.GL_RGBA):
    g.glActiveTexture(g.GL_TEXTURE0 + unit)
    g.glBindTexture(g.GL_TEXTURE_2D, g.glGenTextures(1))
    g.glTexImage2D(g.GL_TEXTURE_2D, 0, inside, texels.shape[1], texels.shape[0], 0, kind, g.GL_FLOAT, texels.astype(np.float32))
    for name in (g.GL_TEXTURE_MIN_FILTER, g.GL_TEXTURE_MAG_FILTER):
        g.glTexParameteri(g.GL_TEXTURE_2D, name, g.GL_LINEAR if unit in (0, 2) else g.GL_NEAREST)


def table(left, matter):
    t = np.zeros((ROWS, WIDE, 4), np.float32)
    head = t[0]
    head[0] = 1, 1, 1, 1                                        # exposure, a glowing body's, balls are drawn, rows of mist
    head[1] = 1e-5, 1e-6, 0, 1e-3                               # the air
    head[2], head[3] = (.6, .75, 1, 0), (.7, .8, 1, 512)        # the sky and the fog as shown
    head[4], head[5], head[6] = (.7, .7, 0, 0), (1, 1, .9, 0), (.2, .25, .35, 0)
    head[9], head[13] = (0, 0, -FAR, RADIUS), (5, 4, 3, 1)      # the glowing body, its light and how bright it is shown
    head[17], head[21] = (0, 0, -FAR, RADIUS), (left, .9, 0, 0)     # the frame's ball: how much of it is left, how much it blinds
    head[25:29] = np.linalg.inv(np.array([[1 / VIEW, 0, 0, 0], [0, 1 / VIEW, 0, 0], [0, 0, -1.001, -2], [0, 0, -1, 0]])).T      # the view, columns
    head[29], head[30] = (0, 0, -1, 0), (matter, 0, 0, 0)
    row = t[1]
    row[0], row[1] = (0, UP, -FAR, 1), (12, 0, 1500, 0)         # a sheet: its middle; half-thickness, sway, reach, column
    row[2], row[3] = (0, 0, 1 / 800, -2), (0, 1450, 0, 1400)
    row[4:, 0] = 1.5e-3
    return t


def main():
    context()
    compiled = namespace["compileShader"]
    fragment = (root / "mod/src/main/resources/assets/incoming/shaders/core/fx_rings.fsh").read_text()
    program = namespace["compileProgram"](compiled(VERTEX, g.GL_VERTEX_SHADER), compiled(namespace["expand"](fragment), g.GL_FRAGMENT_SHADER), validate=False)
    for unit, name in enumerate(("Sampler0", "Sampler1", "Sampler2", "Sampler3", "FxGlass", "MatterFront", "MatterSeen", "MatterOthers")):
        g.glUseProgram(program)
        g.glUniform1i(loc(program, name), unit)
    y, x = np.mgrid[0:SIDE, 0:SIDE]
    way = np.stack([((x + .5) / SIDE * 2 - 1) * VIEW, ((y + .5) / SIDE * 2 - 1) * VIEW, -np.ones((SIDE, SIDE))], -1)
    way /= np.linalg.norm(way, axis=-1, keepdims=True)
    along = -way[..., 2] * FAR
    ball = FAR * FAR - along * along < RADIUS * RADIUS
    flat(1, np.full((SIDE, SIDE, 4), 1e10))                     # the open sky behind all
    flat(2, np.full((64, 64, 4), .5))
    flat(4, np.zeros((SIDE, SIDE, 4)) + (0, 0, 0, 1))
    for left in (1.0, .5, .2):
        for smoke in (0, 1):
            light = np.zeros((SIDE, SIDE, 4)) + (0, 0, 0, 1)
            light[ball] = (left, left, left, 1 - left)          # white, premultiplied, and what it lets through
            # the engine's smoke in the ball's place: white, opaque, its light parted from the ball's as composite.csh does (`others`; alpha: how much of the ball's light is in it)
            seen, others = np.zeros((SIDE, SIDE, 4)) + (0, 0, 0, 1), np.zeros((SIDE, SIDE, 4))
            volume = np.zeros((SLICES, 16, 16, 4), np.float32) + (0, 0, 0, 1)
            inner = FAR * FAR - along * along < (.8 * RADIUS) ** 2
            if smoke:
                seen[inner] = 0, 0, 0, 0
                others[inner] = 1, 1, 1, 1
                small = inner.reshape(16, SIDE // 16, 16, SIDE // 16).mean((1, 3)) > .5
                for k in range(SLICES):
                    if 2 ** (STEP_LOG2 * k) - 1 > FAR:
                        volume[k][small] = 1, 1, 1, 0
            flat(0, table(left, smoke))
            flat(3, light)
            flat(6, seen)
            flat(7, others)
            g.glActiveTexture(g.GL_TEXTURE5)
            g.glBindTexture(g.GL_TEXTURE_3D, g.glGenTextures(1))
            g.glTexImage3D(g.GL_TEXTURE_3D, 0, g.GL_RGBA16F, 16, 16, SLICES, 0, g.GL_RGBA, g.GL_FLOAT, volume)
            for name, value in ((g.GL_TEXTURE_MIN_FILTER, g.GL_LINEAR), (g.GL_TEXTURE_MAG_FILTER, g.GL_LINEAR), (g.GL_TEXTURE_WRAP_S, g.GL_CLAMP_TO_EDGE), (g.GL_TEXTURE_WRAP_T, g.GL_CLAMP_TO_EDGE), (g.GL_TEXTURE_WRAP_R, g.GL_CLAMP_TO_EDGE)):
                g.glTexParameteri(g.GL_TEXTURE_3D, name, value)
            target(SIDE, SIDE, [(g.GL_RGBA32F, g.GL_RGBA)])
            g.glUseProgram(program)
            quad(program)
            out = read(SIDE, SIDE)
            sky = np.array([.6, .75, 1.])
            frame = np.where(inner[..., None] & bool(smoke), 1., left * ball[..., None] + (1 - left * ball[..., None]) * sky)      # what the rings are laid over
            change = (out[..., :3] + out[..., 3:] * frame - frame)[..., 0]
            # the sheet by its plane: the far side beyond the axis, the near one before it; seen from under it the far one is the lower
            at = UP / np.maximum(way[..., 1], 1e-6) * np.hypot(way[..., 0], way[..., 2])
            behind = (at > FAR + 200) & (at < FAR + 1300) & (inner if smoke else ball)
            before = (at < FAR - 200) & (at > FAR - 1300) & (inner if smoke else ball)
            beside = (at > FAR - 1300) & (at < FAR + 1300) & ~ball
            what = f"{left:.0%} of the ball left, {'white smoke in it' if smoke else 'nothing else'}"
            print(f"{what}: mist behind it changes the frame by {change[behind].min():+.3f} to {change[behind].max():+.3f}, mist before it by {change[before].min():+.3f}, beside it {change[beside].max():+.3f}")
            check(change[behind].min() > -.012, f"{what}: the mist behind dims it by at most 3 levels of 255")
            # half a ball is seen through: the mist behind it is lit as much as it lets through, once
            if left < 1 and not smoke:
                check(np.median(change[behind]) > .16 * (1 - left), f"{what}: the mist behind shows through it (by {np.median(change[behind]):.3f}, whole {change[beside].max():.3f})")
            check(change[before].min() > -.03, f"{what}: the mist before it dims it by at most 8 levels")
            check(change[beside].max() > .02, f"{what}: the ring is seen beside it")
    return bool(namespace["FAILED"])


if __name__ == "__main__":
    sys.exit(main())
