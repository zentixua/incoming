# /// script
# dependencies = ["pyopengl", "numpy", "glfw"]
# ///
"""Shadows of the nuclear ball: the shipped ray (ball_shadow.glsl) on Mesa llvmpipe (EGL, GL 3.3 core), no game, display or GPU.

    uv run tools/ball_shadow_gl.py
    WINDOW=1 xvfb-run -a uv run tools/ball_shadow_gl.py     # a machine without libEGL (the cloud)

A town, trees and hills made of blocks go into the height maps and the block window as BallGround and Solids lay them out. Checks: the ray's answer against a plain
walk through the same blocks; the same world points from another eye (the head turns, the viewer walks) have the same shadow; a closed room is dark and a window lets in
a patch; every four by four texels hold all sixteen places of the disc. Prints what a ray costs: steps and block reads, mean and worst. Exit 1 on a failed check."""
import ctypes
import os
import re
import sys
from pathlib import Path

WINDOW = bool(os.environ.get("WINDOW"))
for k, v in {"__EGL_VENDOR_LIBRARY_FILENAMES": "/usr/share/glvnd/egl_vendor.d/50_mesa.json", "EGL_PLATFORM": "surfaceless", "PYOPENGL_PLATFORM": "egl",
             "LIBGL_ALWAYS_SOFTWARE": "1", "GALLIUM_DRIVER": "llvmpipe", "MESA_GL_VERSION_OVERRIDE": "3.3"}.items():
    if not WINDOW or not k.startswith(("__EGL", "EGL", "PYOPENGL")):
        os.environ[k] = v
import numpy as np
from OpenGL import GL as g
if WINDOW:
    import glfw
else:
    from OpenGL import EGL as e
from OpenGL.GL.shaders import compileProgram, compileShader

INCLUDE = Path(__file__).resolve().parents[1] / "mod/src/main/resources/assets/incoming/shaders/include"
FAILED = []
RNG = np.random.default_rng(7)
SIDE, HIGH, GROUND = 512, 96, 20      # blocks of the test land; its y 0 is the world's 44
BASE = 44
MAPS = [(1, 1024), (4, 512), (16, 512)]


def check(ok, what):
    print(("  ok      " if ok else "  FAILED  ") + what)
    if not ok:
        FAILED.append(what)


def context():
    if WINDOW:
        glfw.init()
        for hint, value in ((glfw.VISIBLE, 0), (glfw.CONTEXT_VERSION_MAJOR, 3), (glfw.CONTEXT_VERSION_MINOR, 3), (glfw.OPENGL_PROFILE, glfw.OPENGL_CORE_PROFILE)):
            glfw.window_hint(hint, value)
        glfw.make_context_current(glfw.create_window(8, 8, "rays", None, None))
        print(g.glGetString(g.GL_RENDERER).decode())
        return
    def attrs(*values):
        return (e.EGLint * len(values))(*values)
    d = e.eglGetDisplay(e.EGL_DEFAULT_DISPLAY)
    e.eglInitialize(d, e.EGLint(), e.EGLint())
    e.eglBindAPI(e.EGL_OPENGL_API)
    cfg, n = e.EGLConfig(), e.EGLint()
    e.eglChooseConfig(d, attrs(e.EGL_SURFACE_TYPE, e.EGL_PBUFFER_BIT, e.EGL_RENDERABLE_TYPE, e.EGL_OPENGL_BIT, e.EGL_NONE), ctypes.byref(cfg), 1, n)
    surface = e.eglCreatePbufferSurface(d, cfg, attrs(e.EGL_WIDTH, 8, e.EGL_HEIGHT, 8, e.EGL_NONE))
    ctx = e.eglCreateContext(d, cfg, e.EGL_NO_CONTEXT, attrs(0x3098, 3, 0x30FB, 3, 0x30FD, 1, e.EGL_NONE))
    e.eglMakeCurrent(d, surface, surface, ctx)
    print(g.glGetString(g.GL_RENDERER).decode())


def land(overhangs=True):
    """Blocks [x][y][z], 1 solid: low hills to the west, streets of hollow houses with windows, trees with crowns over bare trunks."""
    b = np.zeros((SIDE, HIGH, SIDE), np.uint8)
    x, z = np.meshgrid(np.arange(SIDE), np.arange(SIDE), indexing="ij")
    top = (GROUND + np.maximum(0, 9 * np.sin(x / 37.0) * np.sin(z / 29.0)) * (x < 180)).astype(int)
    for y in range(HIGH):
        b[:, y, :] = y < top
    for hx in range(200, 480, 22):
        for hz in range(20, 480, 26):
            h = int(RNG.integers(4, 30 if RNG.random() < .25 else 9))
            b[hx:hx + 11, GROUND:GROUND + h, hz:hz + 12] = 1
            if overhangs:
                b[hx + 1:hx + 10, GROUND:GROUND + h - 1, hz + 1:hz + 11] = 0
                b[hx + 3:hx + 8, GROUND + 1:GROUND + 3, hz] = 0
    for _ in range(160):
        tx, tz = RNG.integers(6, SIDE - 6, 2)
        y = int(np.argmax(b[tx, :, tz] == 0)) if b[tx, HIGH - 1, tz] == 0 else 0
        if y < 1 or b[tx, y:y + 9, tz].any():
            continue
        if overhangs:
            b[tx, y:y + 4, tz] = 1
            b[tx - 2:tx + 3, y + 4:y + 7, tz - 2:tz + 3] = 1
        else:
            b[tx - 1:tx + 2, y:y + 7, tz - 1:tz + 2] = 1
    return b


def tops(b):
    return np.where(b.any(1), HIGH - np.argmax(b[:, ::-1, :], axis=1), 0).astype(np.float32) + BASE


def texture(unit, data=None, levels=None):
    t = g.glGenTextures(1)
    g.glActiveTexture(g.GL_TEXTURE0 + unit)
    g.glPixelStorei(g.GL_UNPACK_ALIGNMENT, 1)
    if levels is not None:
        g.glBindTexture(g.GL_TEXTURE_2D, t)
        for i, m in enumerate(levels):
            g.glTexImage2D(g.GL_TEXTURE_2D, i, g.GL_R16F, m.shape[1], m.shape[0], 0, g.GL_RED, g.GL_FLOAT, m)
        g.glTexParameteri(g.GL_TEXTURE_2D, g.GL_TEXTURE_MAX_LEVEL, len(levels) - 1)
        g.glTexParameteri(g.GL_TEXTURE_2D, g.GL_TEXTURE_MIN_FILTER, g.GL_NEAREST_MIPMAP_NEAREST)
        g.glTexParameteri(g.GL_TEXTURE_2D, g.GL_TEXTURE_MAG_FILTER, g.GL_NEAREST)
    elif data.ndim == 3 and data.shape[2] != 4:
        g.glBindTexture(g.GL_TEXTURE_3D, t)
        g.glTexImage3D(g.GL_TEXTURE_3D, 0, g.GL_R8, data.shape[2], data.shape[1], data.shape[0], 0, g.GL_RED, g.GL_UNSIGNED_BYTE, data)
        for p in (g.GL_TEXTURE_MIN_FILTER, g.GL_TEXTURE_MAG_FILTER):
            g.glTexParameteri(g.GL_TEXTURE_3D, p, g.GL_NEAREST)
    else:
        g.glBindTexture(g.GL_TEXTURE_2D, t)
        g.glTexImage2D(g.GL_TEXTURE_2D, 0, g.GL_RGBA32F, data.shape[1], data.shape[0], 0, g.GL_RGBA, g.GL_FLOAT, data.astype(np.float32))
        for p in (g.GL_TEXTURE_MIN_FILTER, g.GL_TEXTURE_MAG_FILTER):
            g.glTexParameteri(g.GL_TEXTURE_2D, p, g.GL_NEAREST)
    return t


def maps(top):
    """The three maps with their mips; texel [z][x], world block modulo the map; land outside the test's is unknown."""
    out = []
    for cell, side in MAPS:
        m = np.full((side, side), -10000, np.float32)
        t = top[cell // 2::cell, cell // 2::cell].T
        m[:t.shape[0], :t.shape[1]] = t
        levels = [m]
        while levels[-1].shape[0] > 1:
            a = levels[-1]
            levels.append(np.maximum(np.maximum(a[::2, ::2], a[1::2, ::2]), np.maximum(a[::2, 1::2], a[1::2, 1::2])))
        out.append(levels)
    return out


def program():
    source = re.sub(r"//[^\n]*", "", (INCLUDE / "ball_shadow.glsl").read_text())
    loop, read = "if (t >= far || t >= r2.y) return light;", "int code = int("
    assert source.count(loop) == 1 and source.count(read) == 1
    source = source.replace(loop, loop + " steps += 1.0;").replace(read, "reads += 1.0; " + read)
    global limit
    limit = int(re.search(r"BALL_STEPS = (\d+)", source)[1])
    vertex = "#version 150\nin vec3 Position; void main() { gl_Position = vec4(Position.xy, 0.0, 1.0); }"
    fragment = "#version 150\nfloat steps = 0.0, reads = 0.0;\n" + source + """
uniform sampler2D From; uniform sampler2D To; out vec4 o;
void main() {
    ivec2 c = ivec2(gl_FragCoord.xy);
    vec4 a = texelFetch(From, c, 0); vec3 d = texelFetch(To, c, 0).xyz - a.xyz; float far = length(d);
    o = vec4(ballRay(a.xyz, d / far, far, a.w), steps, reads, float(ballTurn(c)));
}"""
    return compileProgram(compileShader(vertex, g.GL_VERTEX_SHADER), compileShader(fragment, g.GL_FRAGMENT_SHADER), validate=False)


class World:
    def __init__(self, prog, b):
        self.prog, self.b, self.top = prog, b, tops(b)
        for unit, levels in zip((2, 5, 6), maps(self.top)):
            texture(unit, levels=levels)
        texture(7, np.zeros((128, 8, 4)))

    def rays(self, eye, p, q, u=0.0):
        """Shares, steps and block reads for rays from world points p to q as this eye's frame asks them."""
        n = len(p)
        w = 256
        h = (n + w - 1) // w
        low = (np.floor(np.array(eye) / 16).astype(int) - [6, 3, 6]) * 16
        window = np.zeros((192, 96, 192), np.uint8)  # z, y, x
        ix = [np.arange(low[a], low[a] + s) for a, s in ((0, 192), (1, 96), (2, 192))]
        ok = [(i >= o) & (i < o + s) for i, o, s in zip(ix, (0, BASE, 0), (SIDE, HIGH, SIDE))]
        part = self.b[np.ix_(ix[0][ok[0]], ix[1][ok[1]] - BASE, ix[2][ok[2]])]
        window[np.ix_(ix[2][ok[2]] % 192, ix[1][ok[1]] % 96, ix[0][ok[0]] % 192)] = part.transpose(2, 1, 0) * 255
        solids = texture(9, window)
        a, b = np.zeros((h * w, 4)), np.zeros((h * w, 4))
        a[:n, :3], b[:n, :3] = p - eye, q - eye
        a[:n, 3] = u
        a[n:, :3], b[n:, :3] = (0, 400, 0), (0, 401, 0)
        ta, tb = texture(10, a.reshape(h, w, 4)), texture(11, b.reshape(h, w, 4))
        out, fbo = g.glGenTextures(1), g.glGenFramebuffers(1)
        g.glActiveTexture(g.GL_TEXTURE12)
        g.glBindTexture(g.GL_TEXTURE_2D, out)
        g.glTexImage2D(g.GL_TEXTURE_2D, 0, g.GL_RGBA32F, w, h, 0, g.GL_RGBA, g.GL_FLOAT, None)
        g.glBindFramebuffer(g.GL_FRAMEBUFFER, fbo)
        g.glFramebufferTexture2D(g.GL_FRAMEBUFFER, g.GL_COLOR_ATTACHMENT0, g.GL_TEXTURE_2D, out, 0)
        g.glViewport(0, 0, w, h)
        g.glUseProgram(self.prog)
        at = lambda name: g.glGetUniformLocation(self.prog, name)
        for name, unit in {"Sampler2": 2, "Sampler5": 5, "Sampler6": 6, "Sampler7": 7, "HeatSolids": 9, "From": 10, "To": 11}.items():
            g.glUniform1i(at(name), unit)
        g.glUniform4f(at("HeatSolidsAt"), *(low - eye), 1)
        g.glUniform3f(at("HeatSolidsWrap"), low[0] % 192, low[1] % 96, low[2] % 192)
        g.glUniform4f(at("BallMapAt"), eye[0] % 8192, eye[1], eye[2] % 8192, self.top.max() - eye[1])
        g.glUniform4f(at("BallMapMid"), 0, 0, 0, 0)
        quad = np.array([-1, -1, 0, 3, -1, 0, -1, 3, 0], np.float32)
        vao, vbo = g.glGenVertexArrays(1), g.glGenBuffers(1)
        g.glBindVertexArray(vao)
        g.glBindBuffer(g.GL_ARRAY_BUFFER, vbo)
        g.glBufferData(g.GL_ARRAY_BUFFER, quad.nbytes, quad, g.GL_STATIC_DRAW)
        g.glEnableVertexAttribArray(0)
        g.glVertexAttribPointer(0, 3, g.GL_FLOAT, False, 0, ctypes.c_void_p(0))
        g.glDrawArrays(g.GL_TRIANGLES, 0, 3)
        r = np.frombuffer(g.glReadPixels(0, 0, w, h, g.GL_RGBA, g.GL_FLOAT), np.float32).reshape(-1, 4)[:n]
        g.glDeleteTextures([solids, ta, tb, out])
        g.glDeleteFramebuffers(1, [fbo])
        return r

    def walk(self, eye, p, q, step=.02):
        """The plain answer: a walk in small steps, blocks round the eye as they are, farther each column solid to its top."""
        d = q - p
        far = np.linalg.norm(d, axis=1)
        v = d / far[:, None]
        clear = np.ones(len(p), bool)
        for t in np.arange(step, 420, step):
            on = clear & (t < far)
            if not on.any():
                break
            a = p[on] + v[on] * t
            c = np.floor(a).astype(int)
            inside = (c[:, 0] >= 0) & (c[:, 0] < SIDE) & (c[:, 2] >= 0) & (c[:, 2] < SIDE) & (c[:, 1] >= BASE) & (c[:, 1] < BASE + HIGH)
            hit = np.zeros(len(a), bool)
            i = c[inside]
            near = (np.abs(a[inside][:, [0, 2]] - np.array(eye)[[0, 2]]) < 78).all(1) & (np.abs(a[inside][:, 1] - eye[1]) < 38)
            hit[inside] = np.where(near, self.b[i[:, 0], i[:, 1] - BASE, i[:, 2]] > 0, a[inside][:, 1] < self.top[i[:, 0], i[:, 2]])
            clear[np.flatnonzero(on)[hit]] = False
        return clear


def ground(world, eye, n, reach):
    """Points on open ground and roofs round the eye, just off their face."""
    x = np.array(eye)[[0, 2]] + RNG.uniform(-reach, reach, (n, 2))
    x = np.clip(x, 2, SIDE - 3)
    return np.stack([x[:, 0], world.top[x[:, 0].astype(int), x[:, 1].astype(int)] + .03, x[:, 1]], 1)


def main():
    context()
    prog = program()
    town = World(prog, land())
    eye = np.array([262.3, BASE + GROUND + 1.6, 250.7])
    ball = np.array([300.0, BASE + GROUND + 110, -760.0])

    print("the ray against a plain walk through the same blocks")
    p = ground(town, eye, 3000, 70)
    disc = ball + np.stack([RNG.uniform(-200, 200, len(p)), RNG.uniform(-90, 200, len(p)), np.zeros(len(p))], 1)
    r, plain = town.rays(eye, p, disc), town.walk(eye, p, disc)
    same = ((r[:, 0] > .5) == plain).mean()
    check(same > .995, f"{100 * same:.2f} % of {len(p)} rays agree (the walk itself passes corners thinner than its step); {100 * plain.mean():.0f} % of them are lit")

    print("indoors: hollow houses, half of them with a window toward the ball")
    rooms = land()
    for hx in range(200, 480, 44):
        rooms[hx + 3:hx + 8, GROUND + 1:GROUND + 3, :] |= (rooms[hx + 2:hx + 3, GROUND + 1:GROUND + 3, :] > 0)
    inside = World(prog, rooms)
    x, z = np.nonzero((rooms[:, GROUND, :] == 0) & (inside.top > BASE + GROUND + 3))
    at = RNG.integers(0, len(x), 6000)
    p = np.stack([x[at] + RNG.uniform(0, 1, 6000), np.full(6000, BASE + GROUND + .03), z[at] + RNG.uniform(0, 1, 6000)], 1)
    p = p[(np.abs(p[:, [0, 2]] - eye[[0, 2]]) < 60).all(1)]
    disc = p + np.array([.1, .3, -1]) * 900
    r, plain = inside.rays(eye, p, disc), inside.walk(eye, p, disc)
    closed = (p[:, 0].astype(int) - 200) % 44 < 11
    same = ((r[:, 0] > .5) == plain).mean()
    check(same > .99 and not r[closed, 0].any() and r[~closed, 0].mean() > .05,
          f"{100 * same:.2f} % of {len(p)} floor points agree; lit: closed {100 * (r[closed, 0] > .5).mean():.1f} %, with a window {100 * (r[~closed, 0] > .5).mean():.1f} %")

    print("points inside a solid: the blocks are the rubble's already, the picture still the wall's")
    heap = np.zeros((SIDE, HIGH, SIDE), np.uint8)
    heap[:, :GROUND, :] = 1
    heap[258:266, GROUND:GROUND + 4, 226:234] = 1        # rubble where a wall still stands in the picture
    heap[150:380, GROUND:GROUND + 40, 200:203] = 1       # and a wall behind it that hides the ball from low places
    buried = World(prog, heap)
    p = np.stack([RNG.uniform(258.2, 265.8, 4000), BASE + GROUND + RNG.uniform(.1, 3.9, 4000), RNG.uniform(226.2, 233.8, 4000)], 1)
    over, under = p + np.array([0, 1500, -500.0]), p + np.array([0, 60, -900.0])
    r, hidden = buried.rays(eye, p, over), buried.rays(eye, p, under)
    check((r[:, 0] > .99).all() and not hidden[:, 0].any(), f"lit where the way out is free: {100 * (r[:, 0] > .99).mean():.1f} %, behind the next wall: {100 * (hidden[:, 0] > 0).mean():.1f} %")

    print("land past the maps")
    wrapped = np.stack([RNG.uniform(200, 480, 2000) + 8192, np.full(2000, BASE + GROUND + .5), RNG.uniform(100, 480, 2000)], 1)
    r = town.rays(eye, wrapped, wrapped + np.array([0, 20, -900.0]))
    check((r[:, 0] == 1).all(), "a point 8192 blocks away is not shaded by what stands here")

    print("the same points from another eye")
    solid = World(prog, land(overhangs=False))
    p = ground(solid, eye, 40000, 60)
    disc = ball + np.stack([RNG.uniform(-200, 200, len(p)), RNG.uniform(-90, 200, len(p)), np.zeros(len(p))], 1)
    first = solid.rays(eye, p, disc)[:, 0]
    for move in ((.35, 0, .1), (0, 1.25, 0), (17, 3, -21)):
        other = solid.rays(eye + np.array(move), p, disc)[:, 0]
        off = (np.abs(other - first) > .02).mean()
        check(off < 2e-4, f"eye moved by {move}: {100 * off:.4f} % of {len(p)} rays differ")

    print("what a ray costs")
    town = World(prog, land())
    for name, low, high in (("ground burst, first second", -100, 200), ("risen to 500", 300, 700)):
        for reach in (60, 240):
            p = ground(town, eye, 60000, reach)
            disc = np.array([300.0, BASE + GROUND, -1760.0]) + np.stack([RNG.uniform(-300, 300, len(p)), np.abs(RNG.uniform(low, high, len(p))), np.zeros(len(p))], 1)
            r = town.rays(eye, p, disc, RNG.uniform(0, 1, len(p)))
            check((r[:, 1] >= limit).mean() < .015 and r[:, 1].mean() < 30, f"{name}, points within {reach}: steps mean {r[:, 1].mean():.1f}, 99 % {np.percentile(r[:, 1], 99):.0f}, worst {r[:, 1].max():.0f}; block reads mean {r[:, 2].mean():.1f}, "
                  f"worst {r[:, 2].max():.0f}; ran out of steps {100 * (r[:, 1] >= limit).mean():.3f} %")

    print("the sixteen places")
    turn = town.rays(eye, p[:256 * 8], disc[:256 * 8])[:, 3].reshape(8, 256).astype(int)
    check(all(len(set(turn[y:y + 4, x:x + 4].ravel())) == 16 for y in range(4) for x in range(40)), "every four by four texels hold all sixteen")
    if FAILED:
        sys.exit(f"{len(FAILED)} failed")


if __name__ == "__main__":
    main()
