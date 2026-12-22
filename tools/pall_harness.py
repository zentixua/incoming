"""Shared by the pall's llvmpipe checks (pall_froxel_tile_change_probe.py, nuclear_volume_warmup_gl.py): tools/see_through_gl.py's
GL functions on a GL 3.2 core context, plus the pall programs' JSON defaults and 3D textures."""
from functools import cache
import json
from pathlib import Path

import numpy as np

harness = Path(__file__).resolve().parent / "see_through_gl.py"
namespace = {"__file__": str(harness)}
source = harness.read_text().split("\ncontext()\n", 1)[0]
source = source.replace('"3.3"', '"3.2"').replace("0x30FB, 3", "0x30FB, 2")
exec(compile(source, str(harness), "exec"), namespace)
g = namespace["g"]
context, link, target, texture, bind, quad, read, loc, check = (
    namespace[name] for name in ("context", "link", "target", "texture", "bind", "quad", "read", "loc", "check")
)
link = cache(link)
projection = np.array([[100, 0, 0, 0], [0, 100, 0, 0], [0, 0, -1.02, -0.2], [0, 0, -1, 0]], dtype=np.float32)
rgba = (g.GL_RGBA32F, g.GL_RGBA)


def volume(p, unit, name, side):
    g.glActiveTexture(g.GL_TEXTURE0 + unit)
    made = g.glGenTextures(1)
    g.glBindTexture(g.GL_TEXTURE_3D, made)
    g.glTexParameteri(g.GL_TEXTURE_3D, g.GL_TEXTURE_MIN_FILTER, g.GL_LINEAR)
    data = np.random.default_rng(0xd057).integers(0, 256, side**3, dtype=np.uint8)
    g.glTexImage3D(g.GL_TEXTURE_3D, 0, g.GL_R8, side, side, side, 0, g.GL_RED, g.GL_UNSIGNED_BYTE, data)
    g.glUniform1i(loc(p, name), unit)
    return made


def defaults(program, name):
    setup = json.loads((namespace["CORE"] / (name + ".json")).read_text())
    for uniform in setup["uniforms"]:
        location = loc(program, uniform["name"])
        if location < 0:
            continue
        values = uniform["values"]
        if uniform["type"] == "matrix4x4":
            g.glUniformMatrix4fv(location, 1, False, np.array(values, np.float32))
        elif uniform["type"] == "int":
            g.glUniform1i(location, values[0])
        else:
            getattr(g, f"glUniform{len(values)}f")(location, *values)
