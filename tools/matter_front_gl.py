# /// script
# dependencies = ["pyopengl", "numpy"]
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

args = sys.argv[1:]
root = Path(args[0]).resolve() if args else Path(__file__).resolve().parents[1]
harness = Path(__file__).resolve().parent / "see_through_gl.py"
namespace = {"__file__": str(harness)}
exec(compile(harness.read_text().split("\ncontext()\n", 1)[0], str(harness), "exec"), namespace)
namespace["INCLUDE"] = root / "mod/src/main/resources/assets/incoming/shaders/include"
g = namespace["g"]
context, target, quad, read, loc, check = (namespace[n] for n in ("context", "target", "quad", "read", "loc", "check"))

WIDTH, HEIGHT, SLICES, STEP_LOG2 = 64, 32, 37, 12 / 31
CLOUD_FROM, CLOUD_TO, CLOUD_TAU, CLOUD_LIGHT = 60.0, 120.0, 2.0, 0.4

VERTEX = """#version 150
in vec3 Position;
void main() { gl_Position = vec4(Position.xy, 0.0, 1.0); }
"""
FRAGMENT = """#version 150
#moj_import <incoming:matter_front.glsl>
uniform sampler3D MatterFront;
uniform sampler2D MatterSeen;
uniform sampler2D MatterOthers;
uniform vec4 Probe[11];
out vec4 fragColor;
void main() {
    // column i: screen place Probe[i].xy, distance Probe[i].z, world's distance Probe[i].w (0: without the picture)
    vec4 p = Probe[int(gl_FragCoord.x)];
    fragColor = matterFront(MatterFront, p.xy, p.z);
    if (p.w > 0.0) fragColor = matterFrontSeen(MatterFront, MatterSeen, MatterOthers, vec4(0.0), p.xy, p.z, p.w);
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
    program = namespace["compileProgram"](namespace["compileShader"](VERTEX, g.GL_VERTEX_SHADER),
                                          namespace["compileShader"](namespace["expand"](FRAGMENT), g.GL_FRAGMENT_SHADER),
                                          validate=False)
    volume = g.glGenTextures(1)
    g.glBindTexture(g.GL_TEXTURE_3D, volume)
    g.glTexImage3D(g.GL_TEXTURE_3D, 0, g.GL_RGBA16F, WIDTH, HEIGHT, SLICES, 0, g.GL_RGBA, g.GL_FLOAT, picture())
    for name, value in ((g.GL_TEXTURE_MIN_FILTER, g.GL_LINEAR), (g.GL_TEXTURE_MAG_FILTER, g.GL_LINEAR),
                        (g.GL_TEXTURE_WRAP_S, g.GL_CLAMP_TO_EDGE), (g.GL_TEXTURE_WRAP_T, g.GL_CLAMP_TO_EDGE),
                        (g.GL_TEXTURE_WRAP_R, g.GL_CLAMP_TO_EDGE)):
        g.glTexParameteri(g.GL_TEXTURE_3D, name, value)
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
        for name in (g.GL_TEXTURE_MIN_FILTER, g.GL_TEXTURE_MAG_FILTER):
            g.glTexParameteri(g.GL_TEXTURE_2D, name, g.GL_NEAREST)
    # name, place, distance, share passed, world distance (0: without the picture)
    cases = [("behind the cloud, 200 blocks", 0.25, 200, 1 - cover(200)), ("in front of the cloud, 30 blocks", 0.25, 30, 1.0),
             ("in the cloud's middle, 90 blocks", 0.25, 90, 1 - cover(90)), ("behind the clear right half, 200 blocks", 0.75, 200, 1.0),
             ("past the last slice behind the cloud", 0.25, 20000, 1 - cover(200)), ("at the eye", 0.25, 0, 1.0)]
    cases = [(*c, 0) for c in cases] + [("picture, behind the cloud", 0.25, 200, whole, 300), ("picture, before the cloud", 0.25, 30, 1.0, 300),
             ("picture, in the cloud's middle", 0.25, 90, 1 - cover(90), 300), ("picture, behind its hole", 0.05, 200, 1.0, 300),
             ("picture, no matter", 0.75, 200, 1.0, 300)]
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
    return bool(namespace["FAILED"])


if __name__ == "__main__":
    sys.exit(main())
