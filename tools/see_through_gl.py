# /// script
# dependencies = ["pyopengl", "numpy", "glfw"]
# ///
"""Effects behind see-through blocks: the shipped shaders on Mesa llvmpipe (EGL, GL 3.3 core), no game, display or GPU.

    uv run tools/see_through_gl.py

Links every program the see-through path touches and counts its samplers (at most 16, the GL minimum); runs scene_depth on synthetic captures (a pane is looked through, an opaque or depth-only surface and what is
drawn later hide the layer as before) and the half-resolution distance reduction (a pair from one frame pixel). Exit 1 on a failed check. Known limit printed, not checked:
two coplanar panes of different transmittance mix across half a half-resolution pixel."""
import sys

import numpy as np

from llvmpipe import FAILED, bind, check, context, g, link, loc, quad, read, target, texture


def depth_cases(see, program):
    """scene_see after translucent terrain, then scene_depth at the layer: which pixels are looked through and which hide it."""
    # frame after translucent terrain (alpha: its coverage) and before it: a 50% pane; an opaque particle drawn before the
    # pane (coverage 1); a depth-only boat mask (coverage 0); the opaque world; a pane with a vanilla particle drawn later
    after = [(0.7, 0.7, 0.7, 0.5), (0.4, 0.4, 0.4, 1.0), (0.8, 0.8, 0.8, 0.0), (0.8, 0.8, 0.8, 0.0), (0.7, 0.7, 0.7, 0.5)]
    before = [(0.8, 0.8, 0.8, 0.0)] * 5
    target(5, 1, [(g.GL_RGBA8, g.GL_RGBA)])
    g.glClearColor(0, 0, 0, 0)
    g.glClear(g.GL_COLOR_BUFFER_BIT)
    g.glUseProgram(see)
    bind(see, 0, texture(g.GL_RGBA8, g.GL_RGBA, 5, 1, after))
    bind(see, 1, texture(g.GL_RGBA8, g.GL_RGBA, 5, 1, before))
    g.glUniform4f(loc(see, "See"), 1, 0, 0, 0)
    query = int(np.ravel(g.glGenQueries(1))[0])
    g.glBeginQuery(g.GL_SAMPLES_PASSED, query)
    quad(see)
    g.glEndQuery(g.GL_SAMPLES_PASSED)
    glass = read(5, 1)[0]
    samples = int(np.ravel(g.glGetQueryObjectuiv(query, g.GL_QUERY_RESULT))[0])
    glass_tex = g.glGetFramebufferAttachmentParameteriv(g.GL_FRAMEBUFFER, g.GL_COLOR_ATTACHMENT0, g.GL_FRAMEBUFFER_ATTACHMENT_OBJECT_NAME)
    check(samples == 2 and abs(glass[0, 3] - 0.5) < 0.01 and abs(glass[0, 0] - 0.3) < 0.01,
          f"scene_see writes only partly covered pixels, X = after - T*before ({samples} samples, X {glass[0, 0]:.3f}, T {glass[0, 3]:.3f})")

    target(5, 1, [(g.GL_RG32F, g.GL_RG)], depth=True)
    g.glUseProgram(program)
    bind(program, 0, texture(g.GL_R32F, g.GL_RED, 5, 1, [.9] * 5))
    bind(program, 2, texture(g.GL_R32F, g.GL_RED, 5, 1, [.2, .2, .2, .9, .1]))
    bind(program, 3, glass_tex)
    # Synthetic inverse projection with output depth in 0..100.
    inv = np.array([[1, 0, 0, 0], [0, 1, 0, 0], [0, 0, -50, -50], [0, 0, 0, 1]], dtype=np.float32)
    g.glUniformMatrix4fv(loc(program, "InvProj"), 1, True, inv)
    g.glUniform4f(loc(program, "See"), 1, 0, 0, 0)
    g.glEnable(g.GL_DEPTH_TEST)
    g.glDepthFunc(g.GL_ALWAYS)
    quad(program)
    distances = read(5, 1)[0, :, :2]
    hard = np.frombuffer(g.glReadPixels(0, 0, 5, 1, g.GL_DEPTH_COMPONENT, g.GL_FLOAT), dtype=np.float32)
    labels = ["pane", "opaque particle before translucent terrain", "depth-only mask", "opaque world",
              "pane with a particle drawn later"]
    for i, label in enumerate(labels):
        print(f"{label}: r/g={distances[i].round(2)} hard={hard[i]:.3f}")
    check(np.isclose(hard[0], .9) and distances[0, 1] < distances[0, 0], "a pane is looked through")
    check(np.isclose(hard[1], .2), "a fully covered pixel hides the layer at the surface, as on main")
    check(np.isclose(hard[2], .2), "a depth-only surface (boat water mask) hides the layer, as on main")
    check(np.isclose(hard[3], .9), "the opaque world hides the layer")
    print(f"limit: a particle drawn after translucent terrain in front of a pane is looked through with the pane's tint (hard {hard[4]:.3f})")
    g.glDisable(g.GL_DEPTH_TEST)


def half_cases(depth, composite):
    g.glUseProgram(depth)
    target(1, 1, [(g.GL_RG32F, g.GL_RG)])
    # Stained glass in front of far terrain on the left, near opaque wall on the right.
    bind(depth, 1, texture(g.GL_RG32F, g.GL_RG, 2, 2, [(100, 2), (4, 4)] * 2))
    quad(depth)
    pair = read(1, 1)[0, 0, :2]
    print(f"half checkerboard: (100, 2) and (4, 4) -> {tuple(pair)}")
    check(np.allclose(pair, [4, 4]), "the half-resolution pair comes from one frame pixel")

    g.glUseProgram(composite)
    target(4, 2, [(g.GL_RGBA32F, g.GL_RGBA)])
    # Red-only light behind two coplanar surfaces with T=0.1 and T=0.9.
    # A constant surface depth makes all four taps compatible.
    bind(composite, 0, texture(g.GL_RGBA32F, g.GL_RGBA, 2, 1, [(0.1, 0, 0, 1), (0.9, 0, 0, 1)]))
    bind(composite, 1, texture(g.GL_RG32F, g.GL_RG, 2, 1, [(100, 2)]*2))
    bind(composite, 2, texture(g.GL_RG32F, g.GL_RG, 4, 2, [(100, 2)]*8))
    bind(composite, 3, texture(g.GL_R32F, g.GL_RED, 1, 1, [0]))
    g.glUniform1f(loc(composite, "HalfTile"), 64)
    quad(composite)
    out = read(4, 2)[0, :, 0]
    print(f"limit: half composite across a coplanar T edge {out.round(3)}, exact [0.1 0.1 0.9 0.9]")


def half_edges():
    """Half-resolution smoke at a window's edges: the reduced distances and the surface come from one frame pixel."""
    depth, composite = programs["fx_half_depth"], programs["fx_half_composite"]

    def draw(full, t):
        h, w, _ = full.shape
        hw, hh = w // 2, h // 2
        scene = texture(g.GL_RG32F, g.GL_RG, w, h, full)
        glass = texture(g.GL_RGBA32F, g.GL_RGBA, w, h, [(0, 0, 0, v) for v in t.flatten()])
        target(hw, hh, [(g.GL_RG32F, g.GL_RG), (g.GL_RGBA32F, g.GL_RGBA)])
        g.glUseProgram(depth)
        bind(depth, 1, scene)
        g.glUniform1i(loc(depth, "FxGlass"), 16)
        g.glActiveTexture(g.GL_TEXTURE0 + 16)
        g.glBindTexture(g.GL_TEXTURE_2D, glass)
        quad(depth)
        pair = read(hw, hh)[..., :2]
        low_t = read(hw, hh, attachment=1)[..., 3]
        low_depth = g.glGetFramebufferAttachmentParameteriv(g.GL_FRAMEBUFFER, g.GL_COLOR_ATTACHMENT0,
                                                            g.GL_FRAMEBUFFER_ATTACHMENT_OBJECT_NAME)
        # fx.fsh in the half pass: unit smoke light at 10 m, hidden by r, tinted by the half pixel's own surface
        low = np.where(pair[..., 0] > 10, np.where(pair[..., 1] < 10, low_t, 1.0), 0.0)
        light = np.stack((low, low * 0, low * 0, low * 0 + 1), axis=-1)
        target(w, h, [(g.GL_RGBA32F, g.GL_RGBA)])
        g.glUseProgram(composite)
        bind(composite, 0, texture(g.GL_RGBA32F, g.GL_RGBA, hw, hh, light))
        bind(composite, 1, low_depth)
        bind(composite, 2, scene)
        bind(composite, 3, texture(g.GL_R32F, g.GL_RED, 1, 1, [0]))
        g.glUniform1f(loc(composite, "HalfTile"), 64)
        quad(composite)
        return read(w, h)[..., 0]

    # stained glass (T 0.1 at 2 m) with a one-pixel slit onto open ground at 100 m
    full = np.tile([(100, 2), (100, 2), (100, 2), (100, 100), (100, 2), (100, 2)], (4, 1, 1)).astype(np.float32)
    light = draw(full, np.where(full[..., 1] == 2, 0.1, 1.0))
    print(f"half-resolution smoke through a one-pixel slit in glass: {light[1].round(3)}, exact [0.1 0.1 0.1 1 0.1 0.1]")
    # rows inside the frame (the last row has only one checkerboard parity below it, a frame-edge case)
    inner = light[:-1]
    check(np.abs(inner[:, [0, 1, 2, 4, 5]] - 0.1).max() < 0.05 and np.abs(inner[:, 3] - 1).max() < 0.05,
          "smoke behind glass beside a one-pixel slit keeps its tint, the slit none")
    # the same glass beside a wall at 4 m, smoke at 10 m behind both
    full = np.tile([(100, 2), (100, 2), (100, 2), (4, 4), (4, 4), (4, 4)], (4, 1, 1)).astype(np.float32)
    light = draw(full, np.where(full[..., 1] == 2, 0.1, 1.0))
    print(f"half-resolution smoke behind glass beside a wall: {light[1].round(3)}, exact [0.1 0.1 0.1 0 0 0]")
    check(np.abs(light[:, :3] - 0.1).max() < 0.05 and light[:, 3:].max() < 0.05,
          "smoke at a window's edge beside a wall takes the window's tint and stays hidden by the wall")


if __name__ == "__main__":
    context()
    programs = {}
    for name in ("scene_see", "scene_depth", "fx_half_depth", "fx_half_composite", "fx", "fx_plain", "fx_heat", "fx_probe", "fx_water"):
        p = link(name)
        programs[name] = p
        active = [g.glGetActiveUniform(p, i)[0].decode()
                  for i in range(g.glGetProgramiv(p, g.GL_ACTIVE_UNIFORMS))
                  if g.glGetActiveUniform(p, i)[2] in (g.GL_SAMPLER_2D, g.GL_SAMPLER_3D, g.GL_SAMPLER_2D_ARRAY)]
        print(f"{name}: {len(active)} active samplers")
        check(len(active) <= 16, f"{name} stays within 16 fragment samplers")
    depth_cases(programs["scene_see"], programs["scene_depth"])
    half_cases(programs["fx_half_depth"], programs["fx_half_composite"])
    half_edges()
    if FAILED:
        sys.exit(f"see-through GL check failed: {len(FAILED)}")
