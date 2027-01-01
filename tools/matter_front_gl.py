# /// script
# dependencies = ["pyopengl", "numpy", "glfw"]
# ///
"""Strike smoke hides what lies behind it: the shipped front law of the layer's quads and source probes (matter_front.glsl
matterFront: fx.fsh, fx_probe.fsh) on Mesa llvmpipe, no game or GPU.

    uv run tools/matter_front_gl.py [checkout]

The matter engine gives the layer a picture of what lies before each distance (`Matter.seen`; MatterPass binds it, unit FRONT_UNIT): 37 slices of the
screen, slice k at 2^(12k/31) - 1 blocks, light and transmittance summed up to it. A synthetic one holds a cloud of optical
depth 2 between 60 and 120 blocks over the left half of the screen. A quad or source 200 blocks away behind the cloud must keep
e^-2 of its light, one at 30 blocks all of it, one in the cloud's middle about e^-1, one behind the right half all of it; the
cloud's own light comes with its cover, none before the cloud. With the matter's own picture the shape is the picture's: a hole of
it that the coarse volume has smeared over stays open, and all of the matter before a quad is the picture itself. Exit 1 on a failed check."""
from pathlib import Path
import math
import sys

import numpy as np

from llvmpipe import FAILED, ROOT, SHADERS, VERTEX, check, compiled, context, expand, filters, g, loc, quad, read, target

root = Path(sys.argv[1]).resolve() if sys.argv[1:] else ROOT
WIDTH, HEIGHT, SLICES, STEP_LOG2 = 64, 32, 37, 12 / 31
CLOUD_FROM, CLOUD_TO, CLOUD_TAU, CLOUD_LIGHT = 60.0, 120.0, 2.0, 0.4

FRAGMENT = """#version 150
#moj_import <incoming:matter_front.glsl>
uniform sampler3D MatterFront;
uniform sampler2D MatterSeen;
uniform sampler2D MatterOthers;
uniform vec4 Probe[12];
out vec4 fragColor;
void main() {
    // column i: screen place Probe[i].xy, distance Probe[i].z, world's distance Probe[i].w (0: without the picture; below 0: land that far off which the fog of its edge hides)
    vec4 p = Probe[int(gl_FragCoord.x)];
    fragColor = matterFront(MatterFront, p.xy, p.z);
    if (p.w != 0.0) fragColor = matterFrontSeen(MatterFront, MatterSeen, MatterOthers, vec4(0.0), p.xy, p.z, abs(p.w), p.w < 0.0 ? 1.0 : 0.0);
}
"""


def cover(distance):
    return 1 - math.exp(-CLOUD_TAU * min(max((distance - CLOUD_FROM) / (CLOUD_TO - CLOUD_FROM), 0.0), 1.0))


def picture():
    v = np.zeros((SLICES, HEIGHT, WIDTH, 4), np.float32)
    v[..., 3] = 1
    for k in range(SLICES):
        c = cover(2 ** (STEP_LOG2 * k) - 1)
        v[k, :, :WIDTH // 2, :3] = CLOUD_LIGHT * c
        v[k, :, :WIDTH // 2, 3] = 1 - c
    return v


def main():
    context()
    program = compiled(VERTEX, expand(FRAGMENT, root / SHADERS / "include"))
    volume = g.glGenTextures(1)
    g.glBindTexture(g.GL_TEXTURE_3D, volume)
    g.glTexImage3D(g.GL_TEXTURE_3D, 0, g.GL_RGBA16F, WIDTH, HEIGHT, SLICES, 0, g.GL_RGBA, g.GL_FLOAT, picture())
    filters(g.GL_TEXTURE_3D, g.GL_LINEAR, wrap=g.GL_CLAMP_TO_EDGE)
    # the picture: the same cloud, with a hole over the screen's left eighth
    seen, whole = np.zeros((HEIGHT, WIDTH, 4), np.float32), math.exp(-CLOUD_TAU)
    seen[..., 3] = 1
    seen[:, WIDTH // 8:WIDTH // 2] = (*[CLOUD_LIGHT * (1 - whole)] * 3, whole)
    # its light in itself, and laid with that of what stands among it (parted)
    flats = g.glGenTextures(4)
    dark, lights, none = seen * (0, 0, 0, 1), seen * (1, 1, 1, 0), np.zeros_like(seen)
    for texture, texels in zip(flats, (seen, none, dark, lights)):
        g.glBindTexture(g.GL_TEXTURE_2D, texture)
        g.glTexImage2D(g.GL_TEXTURE_2D, 0, g.GL_RGBA16F, WIDTH, HEIGHT, 0, g.GL_RGBA, g.GL_FLOAT, texels.astype(np.float32))
        filters(g.GL_TEXTURE_2D, g.GL_NEAREST)
    # name, place, distance, share passed, world distance (0: without the picture)
    cases = [("behind the cloud, 200 blocks", 0.25, 200, 1 - cover(200)), ("in front of the cloud, 30 blocks", 0.25, 30, 1.0),
             ("in the cloud's middle, 90 blocks", 0.25, 90, 1 - cover(90)), ("behind the clear right half, 200 blocks", 0.75, 200, 1.0),
             ("past the last slice behind the cloud", 0.25, 20000, 1 - cover(200)), ("at the eye", 0.25, 0, 1.0)]
    cases = [(*c, 0) for c in cases] + [("picture, behind the cloud", 0.25, 200, whole, 300), ("picture, before the cloud", 0.25, 30, 1.0, 300),
             ("picture, in the cloud's middle", 0.25, 90, 1 - cover(90), 300), ("picture, behind its hole", 0.05, 200, 1.0, 300),
             ("picture, no matter", 0.75, 200, 1.0, 300),
             ("picture, before land the fog hides, the cloud beyond it", 0.25, 30, 1.0, -50)]
    target(len(cases), 1, [(g.GL_RGBA32F, g.GL_RGBA)])
    g.glUseProgram(program)
    g.glActiveTexture(g.GL_TEXTURE0)
    g.glBindTexture(g.GL_TEXTURE_3D, volume)
    g.glUniform1i(loc(program, "MatterFront"), 0)
    g.glUniform1i(loc(program, "MatterSeen"), 1)
    g.glUniform1i(loc(program, "MatterOthers"), 2)
    for i, (_, x, d, _, world) in enumerate(cases):
        g.glUniform4f(loc(program, f"Probe[{i}]"), x, 0.5, d, world)
    for parted in (0, 2):
        for k in (0, 1):
            g.glActiveTexture(g.GL_TEXTURE1 + k)
            g.glBindTexture(g.GL_TEXTURE_2D, flats[parted + k])
        quad(program)
        out = read(len(cases), 1)
        for i, (what, _, _, want, _) in enumerate(cases):
            light, got = float(out[0, i, 0]), float(out[0, i, 3])
            print(f"{'parted: ' * (parted > 0)}{what}: passes {got:.3f} (want {want:.3f}), the cloud's light {light:.3f}")
            # slices stand 2^(12/31) apart: a sum between two of them is their mean, within 0.08 of this cloud's own curve
            check(abs(got - want) < 0.08, f"{what}: passes {got:.3f} of its light, want {want:.3f}")
            check(light <= 1 - got + 1e-3 and (light > 0.02) == (got < 0.98), f"{what}: light {light:.3f} for a cover of {1 - got:.3f}")
    return bool(FAILED)


if __name__ == "__main__":
    sys.exit(main())
