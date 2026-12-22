# /// script
# dependencies = ["pyopengl", "numpy"]
# ///
"""Measure a batch ('batch'), individual loading frames (default), or an unprepared first burst ('cold').
Each run starts in a fresh llvmpipe process with the driver cache disabled.

The Java submission order, allocation, reload and watchdog checks live in NuclearVolumeBudgetTest.
This timing fixture uses a 3x3 empty foot atlas region, 3x3 ray targets and a 12x12 display.
Linking and resource allocation are outside the measured interval. No game or hardware GPU.
"""
from dataclasses import dataclass
import os
import sys
from time import perf_counter

if __name__ == "__main__":
    os.environ["MESA_SHADER_CACHE_DISABLE"] = "true"
    os.environ["LP_NUM_THREADS"] = "2"

import numpy as np
import pall_harness as h

g = h.g
size, low = 12, 3


@dataclass
class Target:
    fbo: int
    textures: list
    width: int
    height: int

    def bind(self):
        g.glBindFramebuffer(g.GL_FRAMEBUFFER, self.fbo)
        g.glViewport(0, 0, self.width, self.height)


def framebuffer(width, height, fmt, count=1):
    h.target(width, height, [(fmt, g.GL_RGBA)] * count)
    fbo = g.glGetIntegerv(g.GL_DRAW_FRAMEBUFFER_BINDING)
    textures = [g.glGetFramebufferAttachmentParameteriv(g.GL_FRAMEBUFFER, g.GL_COLOR_ATTACHMENT0 + i,
                g.GL_FRAMEBUFFER_ATTACHMENT_OBJECT_NAME) for i in range(count)]
    return Target(fbo, textures, width, height)


STAGES = ("fx_mush_shadow", "fx_pall_foot", "fx_mush_taus", "fx_pall_froxel", "fx_pall_froxel_sum",
        "fx_pall", "fx_pall_resolve", "fx_pall_mix", "fx_pall_composite")
BURST = tuple(name for name in STAGES if name != "fx_mush_shadow")
DISPLAY = STAGES[-1]


def scene_at(distance):
    return h.texture(g.GL_RG32F, g.GL_RG, size, size, np.full((size, size, 2), distance, np.float32))


def main(mode):
    h.context()
    programs = {name: h.link(name) for name in STAGES}
    scene = scene_at(100)
    empty = h.texture(*h.rgba, 4, 4, np.zeros((4, 4, 4), np.float32))
    screen = framebuffer(size, size, g.GL_RGBA8)
    targets = {name: framebuffer(low, low, g.GL_RGBA32F if name == "fx_pall_foot" else g.GL_RGBA16F) for name in STAGES[:-1]}
    targets[DISPLAY] = screen
    # The same offscreen pipeline and formats in every schedule. The matrices and sizes are explicit
    # so that the froxels and the empty mushroom execute a valid, bounded first draw.
    g.glUseProgram(programs["fx_pall"])
    for unit, sampler in zip((12, 13, 15), ("PallNoise", "PallOpen", "PallBall")):
        texture = h.volume(programs["fx_pall"], unit, sampler, 1)
        if unit == 12:
            pall_noise = texture
    for name, program in programs.items():
        g.glUseProgram(program)
        h.defaults(program, name)
        for unit, sampler in zip((12, 13, 15), ("PallNoise", "PallOpen", "PallBall")):
            g.glUniform1i(h.loc(program, sampler), unit)
        g.glUniform1i(h.loc(program, "FxGlass"), 16)
        g.glUniform4f(h.loc(program, "PallFroxel"), 8, 1, 256, 0)
        g.glUniform4f(h.loc(program, "PallFroxelFrame"), size, size, .1, 0)
    g.glActiveTexture(g.GL_TEXTURE0 + 16)
    g.glBindTexture(g.GL_TEXTURE_2D, empty)

    def draw(name):
        program = programs[name]
        g.glUseProgram(program)
        targets[name].bind()
        if targets[name] is screen:
            g.glEnable(g.GL_BLEND)
            g.glBlendFuncSeparate(g.GL_ONE, g.GL_SRC_ALPHA, g.GL_ZERO, g.GL_ONE)
        else:
            g.glDisable(g.GL_BLEND)
        g.glActiveTexture(g.GL_TEXTURE0 + 12)
        g.glBindTexture(g.GL_TEXTURE_3D, pall_noise)
        for unit in range(12):
            h.bind(program, unit, empty)
        if name in ("fx_pall", "fx_pall_froxel", "fx_pall_foot"):
            h.bind(program, 0, scene)
        if name in ("fx_pall", "fx_pall_froxel"):
            h.bind(program, 9, targets["fx_pall_foot"].textures[0])
            h.bind(program, 10, targets["fx_mush_taus"].textures[0])
        source = {"fx_pall_froxel_sum": "fx_pall_froxel", "fx_pall_resolve": "fx_pall",
                  "fx_pall_mix": "fx_pall_resolve", DISPLAY: "fx_pall_resolve"}.get(name)
        if source:
            h.bind(program, 0, targets[source].textures[0])
        if name == DISPLAY:
            h.bind(program, 1, scene)
            h.bind(program, 11, targets["fx_pall_froxel_sum"].textures[0])
        h.quad(program)

    def frame(names):
        start = perf_counter()
        for name in names:
            draw(name)
        g.glFinish()
        return (perf_counter() - start) * 1000

    g.glFinish()
    preparation = []
    if mode == "batch":
        preparation.append(frame(STAGES))
    elif mode != "cold":
        for name in STAGES:
            preparation.append(frame((name,)))
            print(f"  loading frame {name}: {preparation[-1]:.2f} ms", flush=True)
    first = frame(BURST)
    print(f"{mode}: longest preparation frame {max(preparation, default=0):.2f} ms, "
          f"first eligible volume frame {first:.2f} ms", flush=True)
    assert g.glGetError() == g.GL_NO_ERROR
    if preparation:
        # Compare to cold first use of the ray march in this process.
        limit = preparation[STAGES.index("fx_pall")] if mode == "staged" else preparation[0]
        assert first < limit / 2, f"first eligible frame still pays cold first-use cost: {first:.2f} ms"

    for label, distance in (("world", 100), ("sky", 0), ("near", .5)):
        scene = scene_at(distance)
        screen.bind()
        g.glClearColor(.3, .5, .7, .8)
        g.glClear(g.GL_COLOR_BUFFER_BIT)
        before = h.read(size, size).copy()
        frame(STAGES)
        screen.bind()
        assert np.array_equal(before, h.read(size, size)), label
        print(f"  empty warm-up over {label}: RGBA8 unchanged")
    assert g.glGetError() == g.GL_NO_ERROR


if __name__ == "__main__":
    main(next((arg for arg in sys.argv[1:] if arg in ("cold", "batch")), "staged"))
