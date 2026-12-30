# /// script
# dependencies = ["pyopengl", "numpy", "pillow"]
# ///
"""The flames' shaders as shipped (effects/.../flame) on Mesa llvmpipe, no game, display or card: burning ground in one box, solved as Flow.java does, then seen.

    uv run tools/flame_gl.py [<commit>]          the picture and its price against the shaders of a commit (HEAD), on the same gas
    uv run tools/flame_gl.py --shots <folder> …  and both pictures of every view

A line a view: how far the two pictures are apart (8 bits a colour) and the reads of a volume a pixel in each. The gas is always solved by the shaders of the working tree. A card is no part of it: reads say what
grew or shrank, milliseconds are measured in the game (-Dzentix.flames.cost=true). Exit 1 where a picture differs."""
import re
import subprocess
import sys
from pathlib import Path

import numpy as np

HERE = Path(__file__).resolve()
exec(compile(HERE.with_name("see_through_gl.py").read_text().split("\ncontext()\n", 1)[0].replace('OVERRIDE"] = "3.3"', 'OVERRIDE"] = "4.5"'), "see_through_gl.py", "exec"))
from OpenGL import GL as g  # noqa: E402
from OpenGL.GL.shaders import compileShader  # noqa: E402
context()

ROOT = HERE.parent.parent
FLAME = "mod/effects/src/fire/resources/assets/zentix_effects/flame/"
FINE, SIZE, STEP, W, H = 6, (16, 8, 16), 1 / 30, 480, 270
N = tuple(FINE * s for s in SIZE)
KIND = {g.GL_RGBA16F: g.GL_RGBA, g.GL_RG16F: g.GL_RG, g.GL_R16F: g.GL_RED, g.GL_RG8: g.GL_RG, g.GL_R8: g.GL_RED}


def text(name, commit=None):
    return subprocess.check_output(["git", "show", f"{commit}:{FLAME}{name}"], cwd=ROOT, text=True) if commit else (ROOT / FLAME / name).read_text()


def listed(commit):
    return subprocess.check_output(["git", "ls-tree", "--name-only", commit, FLAME], cwd=ROOT, text=True) if commit else " ".join(p.name for p in (ROOT / FLAME).iterdir())


def program(*parts):
    p = g.glCreateProgram()
    for kind, code in parts:
        g.glAttachShader(p, compileShader(code, kind))
    g.glLinkProgram(p)
    assert g.glGetProgramiv(p, g.GL_LINK_STATUS), g.glGetProgramInfoLog(p)
    return p


def volume(size, kind, data=None, wrap=g.GL_CLAMP_TO_EDGE, levels=1, how=g.GL_LINEAR):
    t = g.glGenTextures(1)
    g.glBindTexture(g.GL_TEXTURE_3D, t)
    g.glTexStorage3D(g.GL_TEXTURE_3D, levels, kind, *size)
    for i in range(levels):
        g.glClearTexImage(t, i, KIND[kind], g.GL_FLOAT, None)
    if data is not None:
        g.glPixelStorei(g.GL_UNPACK_ALIGNMENT, 1)
        g.glTexSubImage3D(g.GL_TEXTURE_3D, 0, 0, 0, 0, *size, KIND[kind], g.GL_UNSIGNED_BYTE, data)
    g.glTexParameteri(g.GL_TEXTURE_3D, g.GL_TEXTURE_MIN_FILTER, how if levels == 1 else g.GL_NEAREST_MIPMAP_NEAREST)
    g.glTexParameteri(g.GL_TEXTURE_3D, g.GL_TEXTURE_MAG_FILTER, how)
    for way in (g.GL_TEXTURE_WRAP_S, g.GL_TEXTURE_WRAP_T, g.GL_TEXTURE_WRAP_R):
        g.glTexParameteri(g.GL_TEXTURE_3D, way, wrap)
    return t


def give(p, **values):
    g.glUseProgram(p)
    for k, v in values.items():
        at = g.glGetUniformLocation(p, k)
        if isinstance(v, np.ndarray):
            g.glUniformMatrix4fv(at, 1, True, v.astype(np.float32))
        elif isinstance(v, tuple):
            (g.glUniform3i if isinstance(v[0], int) else g.glUniform3f)(at, *v)
        else:
            g.glUniform1f(at, v)


def noise(n=64):
    r, a, c = np.random.default_rng(3), np.zeros((n, n, n)), np.arange(n)
    for o, share in ((8, .5), (16, .3), (32, .2)):
        grid, x = r.random((o, o, o)), c * o / n
        i, f = x.astype(int), x % 1
        f = f * f * (3 - 2 * f)
        for q in range(8):
            up = [q >> k & 1 for k in range(3)]
            w = [f if u else 1 - f for u in up]
            at = [(i + u) % o for u in up]
            a += share * grid[np.ix_(*at)] * w[0][:, None, None] * w[1][None, :, None] * w[2][None, None, :]
    return (np.argsort(np.argsort(a.ravel())) * 255 // a.size).astype(np.uint8)


class Gas:
    """Flow.java's step, all tiles of the box solved."""

    def __init__(self):
        self.v, self.s = ([volume(N, k) for _ in range(2)] for k in (g.GL_RGBA16F, g.GL_RG16F))
        self.x, self.round, self.curl = [volume(N, g.GL_R16F) for _ in range(2)], volume(N, g.GL_RG16F), volume(N, g.GL_RGBA16F)
        blocks = np.zeros((N[2], N[1], N[0], 2), np.uint8)
        blocks[2 * FINE:-2 * FINE, :FINE, 2 * FINE:-2 * FINE] = 255     # burning ground
        blocks[7 * FINE:8 * FINE, FINE:4 * FINE, 5 * FINE:9 * FINE] = 255     # and a wall on it
        self.blocks, self.noise = volume(N, g.GL_RG8, blocks), volume((64,) * 3, g.GL_R8, noise(), g.GL_REPEAT)
        self.tiles = [(n + 7) // 8 for n in N]
        tx, ty, tz = self.tiles
        names = np.array([x | y << 10 | z << 20 for z in range(tz) for y in range(ty) for x in range(tx)], np.uint32)
        g.glBindBufferBase(g.GL_SHADER_STORAGE_BUFFER, 0, g.glGenBuffers(1))
        g.glBufferData(g.GL_SHADER_STORAGE_BUFFER, names.nbytes, names, g.GL_STATIC_DRAW)
        self.many, self.time = len(names), 0.
        self.part = {n: program((g.GL_COMPUTE_SHADER, text("common.glsl") + text(n + ".glsl"))) for n in ("curl", "advect", "div", "jacobi", "project")}

    def run(self, p, reads, out, dt=STEP, **more):
        give(p, N=N, dt=dt, t=self.time, h=1 / FINE, org=(0., 0., 0.), **more)
        for unit, t in enumerate(reads):
            g.glActiveTexture(g.GL_TEXTURE0 + unit)
            g.glBindTexture(g.GL_TEXTURE_3D, t)
        for unit, (t, level, kind) in enumerate(out):
            g.glBindImageTexture(unit, t, level, True, 0, g.GL_READ_WRITE, kind)
        g.glDispatchCompute(self.many, 1, 1)
        g.glMemoryBarrier(g.GL_ALL_BARRIER_BITS)

    def step(self):
        self.time += STEP
        v, s, x, b, no = self.v, self.s, self.x, self.blocks, self.noise
        rgba, rg, r = g.GL_RGBA16F, g.GL_RG16F, g.GL_R16F
        self.run(self.part["curl"], (v[0], s[0], b, 0, no, 0), [(self.curl, 0, rgba)])
        self.run(self.part["advect"], (v[0], s[0], b, self.curl, no, 0), [(v[1], 0, rgba), (s[1], 0, rg)], wind=(2., 0., .7), LIFE=.85, COOL=1.5, LIFT=17, SWIRL=5, GUSH=30)
        v.reverse(), s.reverse()
        self.run(self.part["div"], (v[0], s[0], b, 0, no, 0), [(self.round, 0, rg), (x[0], 0, r)], SWELL=2.5)
        on = 1.
        for i in range(5):
            if i:
                on = 1 / (1 - .81 * (.5 if i == 1 else on * .25))
            self.run(self.part["jacobi"], (v[0], s[0], b, x[0], no, self.round), [(x[1], 0, r)], on=on)
            x.reverse()
        self.run(self.part["project"], (v[0], s[0], b, x[0], no, self.round), [(v[1], 0, rgba), (s[0], 0, rg)])
        v.reverse()


VERT = "#version 330\nvoid main(){vec2 p=vec2(gl_VertexID==1?3.:-1.,gl_VertexID==2?3.:-1.);gl_Position=vec4(p,0.,1.);}"
SAMPLERS = {"V": 0, "S": 1, "S0": 1, "A": 2, "NO": 3}


def counted(code):
    """The same shader, but it gives how often it read: speed, gas, the map, noise."""
    for s, k in SAMPLERS.items():
        code = re.sub(rf"\b(texture|texelFetch)\({s},", rf"tick({k})*\1({s},", code)
    code = code.replace("out vec4 o;", "vec4 o;").replace("\n", "\nlayout(location=0) out vec4 told; vec4 reads=vec4(0); float tick(int k){ reads[k]++; return 1.; }\n", 1)
    code = code.replace("discard;", "{ told=reads; return; }")
    return code[:code.rindex("}")] + " told=reads; }\n"


class Look:
    """Map and picture by the shaders of a commit, or of the working tree."""

    def __init__(self, gas, commit=None):
        self.gas, code = gas, text("draw.fsh", commit)
        self.look = program((g.GL_COMPUTE_SHADER, text("common.glsl", commit) + text("look.glsl", commit)))
        self.lay = program((g.GL_VERTEX_SHADER, VERT), (g.GL_FRAGMENT_SHADER, text("lay.fsh", commit))) if "lay.fsh" in listed(commit) else None
        self.draw, self.count = (program((g.GL_VERTEX_SHADER, VERT), (g.GL_FRAGMENT_SHADER, c)) for c in (code, counted(code)))
        self.levels = 2 if "O1" in text("look.glsl", commit) else 1     # the map of #1375 had a level for tiles
        self.map = volume([(4 if self.levels == 1 else 2) * n for n in gas.tiles], g.GL_R8, levels=self.levels, how=g.GL_NEAREST)

    def see(self):
        for i in range(self.levels):
            g.glClearTexImage(self.map, i, g.GL_RED, g.GL_FLOAT, None)
        q = self.gas
        q.run(self.look, (q.v[0], q.s[0], q.blocks, q.s[1], q.noise, 0), [(self.map, i, g.GL_R8) for i in range(self.levels)])

    def frame(self, eye, to, since, count=False):
        """The picture, colour and depth; or the reads of each pixel."""
        d = np.subtract(to, eye) / np.linalg.norm(np.subtract(to, eye))
        side = np.cross(d, (0, 1, 0)) / np.linalg.norm(np.cross(d, (0, 1, 0)))
        turn, near, far, f = np.eye(4), .05, 500., 1 / np.tan(np.radians(35))
        turn[:3, :3] = side, np.cross(side, d), -d
        m = np.array([[f * H / W, 0, 0, 0], [0, f, 0, 0], [0, 0, (far + near) / (near - far), 2 * far * near / (near - far)], [0, 0, -1, 0]]) @ turn
        q, p, whole = self.gas, self.count if count else self.draw, tuple(map(float, SIZE))
        g.glBindFramebuffer(g.GL_FRAMEBUFFER, TARGET[count])
        for unit, t in ((0, q.v[0]), (1, q.s[0]), (3, self.map), (4, q.noise), (5, q.s[1])):
            g.glActiveTexture(g.GL_TEXTURE0 + unit)
            g.glBindTexture(g.GL_TEXTURE_3D, t)
        g.glActiveTexture(g.GL_TEXTURE2)
        g.glBindTexture(g.GL_TEXTURE_2D, WALL)
        for i, t in enumerate(LAYERS):
            g.glClearTexImage(t, 0, g.GL_RGBA, g.GL_FLOAT, None)
            g.glBindImageTexture(i, t, 0, False, 0, g.GL_READ_WRITE, g.GL_RGBA16F if i == 2 else g.GL_RGBA8)
        g.glClearColor(*((0, 0, 0, 0) if count else (.35, .45, .6, 1)))
        g.glClear(g.GL_COLOR_BUFFER_BIT | g.GL_DEPTH_BUFFER_BIT)
        g.glEnable(g.GL_BLEND)
        g.glBlendFuncSeparate(g.GL_ONE, g.GL_ONE if count else g.GL_ONE_MINUS_SRC_ALPHA, g.GL_ONE if count else g.GL_ZERO, g.GL_ONE)
        (g.glDisable if count else g.glEnable)(g.GL_DEPTH_TEST)
        g.glDepthFunc(g.GL_LEQUAL if self.lay else g.GL_ALWAYS)
        # as Flames.paint does: the near ones first; the far ones first up to #1375
        away = lambda at: sum(max(a - e, e - a - s, 0) ** 2 for a, e, s in zip(at, eye, SIZE))
        for at in sorted(BOXES, key=away, reverse=not self.lay):
            give(p, M=m, I=np.linalg.inv(m), lo=tuple(float(a - e) for a, e in zip(at, eye)), size=whole, org=tuple(map(float, at)), upto=whole, h=1 / FINE,
                 t=q.time - STEP + since, since=since, left=STEP - since, **{"from": (0., 0., 0.)})
            colour = count or not self.lay
            g.glColorMask(colour, colour, colour, colour)
            g.glDrawArrays(g.GL_TRIANGLES, 0, 3)
            g.glMemoryBarrier(g.GL_ALL_BARRIER_BITS)
        g.glColorMask(True, True, True, True)
        if self.lay and not count:
            g.glDepthMask(False)
            g.glDepthFunc(g.GL_ALWAYS)
            g.glUseProgram(self.lay)
            g.glDrawArrays(g.GL_TRIANGLES, 0, 3)
            g.glDepthMask(True)
        rgba = np.frombuffer(g.glReadPixels(0, 0, W, H, g.GL_RGBA, g.GL_FLOAT), np.float32).reshape(H, W, 4)[::-1].copy()
        return rgba if count else (rgba[..., :3], np.frombuffer(g.glReadPixels(0, 0, W, H, g.GL_DEPTH_COMPONENT, g.GL_FLOAT), np.float32).reshape(H, W)[::-1].copy())


def flat(kind, w=W, h=H):
    t = g.glGenTextures(1)
    g.glBindTexture(g.GL_TEXTURE_2D, t)
    g.glTexStorage2D(g.GL_TEXTURE_2D, 1, kind, w, h)
    g.glTexParameteri(g.GL_TEXTURE_2D, g.GL_TEXTURE_MIN_FILTER, g.GL_NEAREST)
    return t


args = sys.argv[1:]
shots = Path(args.pop(args.index("--shots") + 1)) if "--shots" in args else None
commit = next((a for a in args if not a.startswith("--")), "HEAD")
LAYERS = [flat(g.GL_RGBA8), flat(g.GL_RGBA8), flat(g.GL_RGBA16F)]
BOXES = [(SIZE[0] * x, 0, SIZE[2] * z) for x in range(-1, 3) for z in range(-1, 3)]     # one fire, the same gas in each box of it
TARGET = []
for kind in (g.GL_RGBA8, g.GL_RGBA32F):
    TARGET.append(g.glGenFramebuffers(1))
    g.glBindFramebuffer(g.GL_FRAMEBUFFER, TARGET[-1])
    g.glFramebufferTexture2D(g.GL_FRAMEBUFFER, g.GL_COLOR_ATTACHMENT0, g.GL_TEXTURE_2D, flat(kind), 0)
    g.glFramebufferTexture2D(g.GL_FRAMEBUFFER, g.GL_DEPTH_ATTACHMENT, g.GL_TEXTURE_2D, flat(g.GL_DEPTH_COMPONENT24), 0)
WALL = flat(g.GL_R32F)      # depth of the world: nothing there but sky
g.glClearTexImage(WALL, 0, g.GL_RED, g.GL_FLOAT, np.ones(1, np.float32))
g.glViewport(0, 0, W, H)
g.glBindVertexArray(g.glGenVertexArrays(1))
gas, differs = Gas(), False
views = {"in it": ((8.3, 4.2, 8.1), (40, 1, 40)), "stands": ((8.3, 2.62, 8.1), (40, 2, 40)), "at foot": ((8.3, 1.4, 8.1), (40, 1, 40)), "beside": ((-26, 3, 5), (8, 2, 8)), "over": ((-22, 18, -24), (8, 1, 8)), "far": ((-80, 8, 40), (8, 2, 8))}
for n in range(48):
    gas.step()
was, now = Look(gas, commit), Look(gas)
for since in (0., .3, .7):
    gas.step()
    was.see(), now.see()
    for name, (eye, to) in views.items():
        (a, za), (b, zb) = (look.frame(eye, to, since * STEP) for look in (was, now))
        ra, rb = (look.frame(eye, to, since * STEP, True).mean((0, 1)) for look in (was, now))
        off = np.abs(a - b).max(-1) * 255
        differs |= (off > 3).mean() > 1e-3
        print(f"{name:7} {since:.1f}: apart {off.mean():.3f} of 255 on the mean, {off.max():.0f} at most, {(off > 3).mean():.3%} of pixels by over 3, depth in {(np.abs(za - zb) > 1e-5).mean():.3%};"
              f" reads a pixel {ra.sum():.0f} -> {rb.sum():.0f}: speed {ra[0]:.1f} -> {rb[0]:.1f}, gas {ra[1]:.1f} -> {rb[1]:.1f}, map {ra[2]:.1f} -> {rb[2]:.1f}, noise {ra[3]:.1f} -> {rb[3]:.1f}")
        if shots:
            from PIL import Image
            shots.mkdir(parents=True, exist_ok=True)
            for tag, i in (("was", a), ("now", b)):
                Image.fromarray((i * 255 + .5).astype(np.uint8)).save(shots / f"{name.replace(' ', '-')}-{since}-{tag}.png")
sys.exit(bool(differs))
