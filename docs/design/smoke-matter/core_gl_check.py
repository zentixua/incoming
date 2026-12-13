# /// script
# dependencies = ["pyopengl", "numpy"]
# ///
"""Smoke matter probe, core function check on Mesa llvmpipe (EGL surfaceless, GL 3.2 core), no game, display or GPU:

    uv run docs/design/smoke-matter/core_gl_check.py

Runs the probe's own shaders (mod/src/main/resources/assets/incoming/shaders/probe) on synthetic puffs and checks them
against the closed form (ProbeMath): clipmap fill holds each puff's whole extinction; froxel slices add up to the exact
ray optical depth; the march's transmittance matches exp(-tau) for a near clipmap puff, a far froxel puff and a haze puff;
the far gate's shape test (a Grad cap at 20 s seen from 500 m: width and peak of the tau profile across the screen within
10 % of the exact). Exit 1 on any failure. Function only: llvmpipe never decides cost."""
import ctypes, math, os, sys
from pathlib import Path

os.environ.setdefault("__EGL_VENDOR_LIBRARY_FILENAMES", "/usr/share/glvnd/egl_vendor.d/50_mesa.json")
os.environ["EGL_PLATFORM"] = "surfaceless"
os.environ["PYOPENGL_PLATFORM"] = "egl"
import numpy as np
from OpenGL import EGL as e, GL as g

ROOT = Path(__file__).resolve().parents[3]
SH = ROOT / "mod/src/main/resources/assets/incoming/shaders/probe"


def context():
    def attrs(*v):
        return (e.EGLint * len(v))(*v)
    d = e.eglGetDisplay(e.EGL_DEFAULT_DISPLAY)
    e.eglInitialize(d, e.EGLint(), e.EGLint())
    e.eglBindAPI(e.EGL_OPENGL_API)
    cfg, n = e.EGLConfig(), e.EGLint()
    e.eglChooseConfig(d, attrs(e.EGL_SURFACE_TYPE, e.EGL_PBUFFER_BIT, e.EGL_RENDERABLE_TYPE, e.EGL_OPENGL_BIT, e.EGL_NONE), ctypes.byref(cfg), 1, n)
    s = e.eglCreatePbufferSurface(d, cfg, attrs(e.EGL_WIDTH, 8, e.EGL_HEIGHT, 8, e.EGL_NONE))
    ctx = e.eglCreateContext(d, cfg, e.EGL_NO_CONTEXT, attrs(0x3098, 3, 0x30FB, 2, 0x30FD, 1, e.EGL_NONE))
    e.eglMakeCurrent(d, s, s, ctx)


context()
print("GL", g.glGetString(g.GL_VERSION).decode(), "|", g.glGetString(g.GL_RENDERER).decode())
COMMON = (SH / "common.glsl").read_text()


def program(vsh, fsh):
    def sh(kind, name):
        x = g.glCreateShader(kind)
        g.glShaderSource(x, (SH / name).read_text().replace("#include common", COMMON))
        g.glCompileShader(x)
        if not g.glGetShaderiv(x, g.GL_COMPILE_STATUS):
            sys.exit(f"compile {name}: {g.glGetShaderInfoLog(x).decode()}")
        return x
    p = g.glCreateProgram()
    g.glAttachShader(p, sh(g.GL_VERTEX_SHADER, vsh))
    g.glAttachShader(p, sh(g.GL_FRAGMENT_SHADER, fsh))
    for i, a in enumerate(("Corner", "Puff", "Matter")):
        g.glBindAttribLocation(p, i, a)
    g.glBindFragDataLocation(p, 0, "fragColor")
    g.glBindFragDataLocation(p, 1, "fragStats")
    g.glLinkProgram(p)
    if not g.glGetProgramiv(p, g.GL_LINK_STATUS):
        sys.exit(f"link {fsh}: {g.glGetProgramInfoLog(p).decode()}")
    return p


progs = {n: program(v, f) for n, v, f in [("fill", "fill.vsh", "fill.fsh"), ("froxel", "froxel.vsh", "froxel.fsh"), ("march", "quad.vsh", "march.fsh"),
                                           ("resolve", "quad.vsh", "resolve.fsh"), ("composite", "quad.vsh", "composite.fsh"), ("reduce", "quad.vsh", "reduce.fsh")]}
print("all six probe programs compile and link")

vao = g.glGenVertexArrays(1)
g.glBindVertexArray(vao)
quad = g.glGenBuffers(1)
g.glBindBuffer(g.GL_ARRAY_BUFFER, quad)
g.glBufferData(g.GL_ARRAY_BUFFER, np.array([0, 0, 1, 0, 0, 1, 1, 1], np.float32), g.GL_STATIC_DRAW)
g.glEnableVertexAttribArray(0)
g.glVertexAttribPointer(0, 2, g.GL_FLOAT, False, 8, None)
inst = g.glGenBuffers(1)


def instances(rows):
    a = np.array(rows, np.float32).reshape(-1, 8)
    g.glBindBuffer(g.GL_ARRAY_BUFFER, inst)
    g.glBufferData(g.GL_ARRAY_BUFFER, a.nbytes, a, g.GL_STREAM_DRAW)
    for i in (1, 2):
        g.glEnableVertexAttribArray(i)
        g.glVertexAttribDivisor(i, 1)
    g.glVertexAttribPointer(1, 4, g.GL_FLOAT, False, 32, ctypes.c_void_p(0))
    g.glVertexAttribPointer(2, 4, g.GL_FLOAT, False, 32, ctypes.c_void_p(16))
    return len(a)


def tex3d(w, h, d, internal, fmt, typ, data=None, filt=g.GL_LINEAR, wrap=g.GL_CLAMP_TO_EDGE):
    t = g.glGenTextures(1)
    g.glBindTexture(g.GL_TEXTURE_3D, t)
    for p in (g.GL_TEXTURE_MIN_FILTER, g.GL_TEXTURE_MAG_FILTER):
        g.glTexParameteri(g.GL_TEXTURE_3D, p, filt)
    for p in (g.GL_TEXTURE_WRAP_S, g.GL_TEXTURE_WRAP_T, g.GL_TEXTURE_WRAP_R):
        g.glTexParameteri(g.GL_TEXTURE_3D, p, wrap)
    g.glPixelStorei(g.GL_UNPACK_ALIGNMENT, 1)
    g.glTexImage3D(g.GL_TEXTURE_3D, 0, internal, w, h, d, 0, fmt, typ, data)
    return t


def tex2d(w, h, internal, filt=g.GL_NEAREST, data=None, fmt=g.GL_RGBA):
    t = g.glGenTextures(1)
    g.glBindTexture(g.GL_TEXTURE_2D, t)
    for p in (g.GL_TEXTURE_MIN_FILTER, g.GL_TEXTURE_MAG_FILTER):
        g.glTexParameteri(g.GL_TEXTURE_2D, p, filt)
    for p in (g.GL_TEXTURE_WRAP_S, g.GL_TEXTURE_WRAP_T):
        g.glTexParameteri(g.GL_TEXTURE_2D, p, g.GL_CLAMP_TO_EDGE)
    g.glTexImage2D(g.GL_TEXTURE_2D, 0, internal, w, h, 0, fmt, g.GL_FLOAT, data)
    return t


def u(p, name):
    return g.glGetUniformLocation(p, name)


def erf(x):
    return math.erf(x)


def ray_tau(ext, o, d, c, sh, sv, t0, t1):
    ih, iv = 1 / sh ** 2, 1 / sv ** 2
    p = np.subtract(o, c)
    a = (d[0] ** 2 + d[2] ** 2) * ih + d[1] ** 2 * iv
    b = -((p[0] * d[0] + p[2] * d[2]) * ih + p[1] * d[1] * iv)
    cc = (p[0] ** 2 + p[2] ** 2) * ih + p[1] ** 2 * iv
    tm, qmin, sa = b / a, max(0.0, cc - b * b / a), 1 / math.sqrt(a)
    norm = ext / ((2 * math.pi) ** 1.5 * sh * sh * sv)
    share = 0.5 * (erf((t1 - tm) / (math.sqrt(2) * sa)) - erf((t0 - tm) / (math.sqrt(2) * sa)))
    return norm * math.exp(-qmin / 2) * math.sqrt(2 * math.pi) * sa * share


fails = []


def check(name, ok, detail):
    print(("PASS " if ok else "FAIL ") + name + ": " + detail)
    if not ok:
        fails.append(name)


# ---------- 1. clipmap fill: each puff's whole extinction lands in the cells ----------
CELLS, STACK = 128, 390
clip = tex3d(CELLS, CELLS, STACK, g.GL_RG16F, g.GL_RG, g.GL_HALF_FLOAT)
fbo = g.glGenFramebuffers(1)
g.glBindFramebuffer(g.GL_FRAMEBUFFER, fbo)
g.glClearColor(0, 0, 0, 0)
for s in range(STACK):
    g.glFramebufferTextureLayer(g.GL_FRAMEBUFFER, g.GL_COLOR_ATTACHMENT0, clip, 0, s)
    g.glClear(g.GL_COLOR_BUFFER_BIT)
# level 0 (1 m) puffs relative to its origin: three sizes incl. a sub-cell one and one at the splat cap (8 cells)
puffs0 = [[64.3, 70.2, 63.7, 3.0, 2.0, 50.0, 10.0, 0], [40.5, 40.5, 90.1, 0.6, 0.5, 5.0, 0.0, 0], [80.0, 64.0, 40.0, 8.0, 6.0, 900.0, 300.0, 0]]


def fill_level(k, cell, rows):
    p = progs["fill"]
    g.glUseProgram(p)
    g.glViewport(0, 0, CELLS, CELLS)
    g.glEnable(g.GL_BLEND)
    g.glBlendFunc(g.GL_ONE, g.GL_ONE)
    g.glUniform1f(u(p, "Cells"), CELLS)
    g.glUniform1f(u(p, "Cell"), cell)
    n = instances(rows)
    for s in range(CELLS):
        g.glFramebufferTextureLayer(g.GL_FRAMEBUFFER, g.GL_COLOR_ATTACHMENT0, clip, 0, k * 130 + 1 + s)
        g.glClear(g.GL_COLOR_BUFFER_BIT)
        g.glUniform1f(u(p, "SliceY"), s * cell)
        g.glDrawArraysInstanced(g.GL_TRIANGLE_STRIP, 0, 4, n)
    g.glDisable(g.GL_BLEND)


fill_level(0, 1.0, puffs0)
vol = np.zeros((STACK, CELLS, CELLS, 2), np.float32)
g.glBindTexture(g.GL_TEXTURE_3D, clip)
g.glGetTexImage(g.GL_TEXTURE_3D, 0, g.GL_RG, g.GL_FLOAT, vol)
total = vol[1:129, :, :, 0].sum()
want = sum(r[5] for r in puffs0)
check("fill holds the extinction", abs(total - want) / want < 2e-3, f"sum {total:.3f} m^2 vs {want:.3f}")
check("fill holds the soot", abs(vol[1:129, :, :, 1].sum() - 310) / 310 < 2e-3, f"{vol[1:129, :, :, 1].sum():.3f} vs 310")
check("guard slices stay empty", vol[0].sum() == 0 and vol[129].sum() == 0, "slices 0 and 129")


# ---------- 1b. billows: each puff eroded by the noise at its own size carries its extinction on average ----------
def java_noise():
    """ProbeMath.noise: java.util.Random(0x5EED5EED) lattice, the same value noise."""
    seed = [(0x5EED5EED ^ 0x5DEECE66D) & ((1 << 48) - 1)]

    def next_float():
        seed[0] = (seed[0] * 0x5DEECE66D + 0xB) & ((1 << 48) - 1)
        return (seed[0] >> 24) / float(1 << 24)

    lat = np.array([next_float() for _ in range(512)], np.float32).reshape(8, 8, 8)  # [z][y][x]

    def sm(t):
        return t * t * (3 - 2 * t)

    def value(x, y, z):
        ix, iy, iz = np.floor(x).astype(int), np.floor(y).astype(int), np.floor(z).astype(int)
        fx, fy, fz = sm(x - ix), sm(y - iy), sm(z - iz)
        v = 0
        for c in range(8):
            dx, dy, dz = c & 1, (c >> 1) & 1, (c >> 2) & 1
            w = (fx if dx else 1 - fx) * (fy if dy else 1 - fy) * (fz if dz else 1 - fz)
            v = v + w * lat[(iz + dz) % 8, (iy + dy) % 8, (ix + dx) % 8]
        return v

    z, y, x = np.meshgrid(np.arange(32, dtype=np.float32), np.arange(32, dtype=np.float32), np.arange(32, dtype=np.float32), indexing="ij")
    v = 0.65 * value(x / 4, y / 4, z / 4) + 0.35 * value(x / 2, y / 2, z / 2)
    return np.round(np.clip(v, 0, 1) * 255).astype(np.uint8)


def keep_ball(nz, dims=3):
    rng = np.random.default_rng(7)
    q = rng.random((4096, 3)) * 32 - 0.5
    i = np.floor(q).astype(int)
    f = q - i
    vals = np.zeros(4096)
    for c in range(8):
        d = np.array([c & 1, (c >> 1) & 1, (c >> 2) & 1])
        w = np.prod(np.where(d == 1, f, 1 - f), axis=1)
        j = (i + d) % 32
        vals += w * nz[j[:, 2], j[:, 1], j[:, 0]] / 255.0
    r = np.arange(0.01, 6, 0.02)
    gg = np.exp(-0.5 * r * r)
    cut = 0.5 * (1 - vals)
    e = np.clip((gg[:, None] - cut[None, :]) / np.maximum(1 - cut[None, :], 1e-3), 0, 1).mean(axis=1)
    w = r ** (dims - 1)
    return float((e * w).sum() / (gg * w).sum())


real_noise_data = java_noise()
real_noise = tex3d(32, 32, 32, g.GL_R8, g.GL_RED, g.GL_UNSIGNED_BYTE, real_noise_data.tobytes(), wrap=g.GL_REPEAT)
KEEP = keep_ball(real_noise_data)
KEEP_DISC = keep_ball(real_noise_data, 2)


def billows(p, on):
    g.glUseProgram(p)
    g.glUniform1f(u(p, "Billows"), 1.0 if on else 0.0)
    g.glUniform1f(u(p, "Keep"), KEEP_DISC if p == progs["froxel"] else KEEP)
    g.glActiveTexture(g.GL_TEXTURE14)
    g.glBindTexture(g.GL_TEXTURE_3D, real_noise)
    g.glUniform1i(u(p, "Noise"), 14)
    g.glActiveTexture(g.GL_TEXTURE0)


# sixteen cap clumps (sigma 4 m horizontal, 3 m vertical: fully eroded on the 1 m cells) at different phases
clumps = [[20 + 12 * (i % 8), 60.0 + 14 * (i // 8), 30 + 9 * i % 70, 4.0, 3.0, 100.0, 20.0, (i * 0.6180339887) % 1] for i in range(16)]
billows(progs["fill"], True)
fill_level(0, 1.0, clumps)
vb = np.zeros((STACK, CELLS, CELLS, 2), np.float32)
g.glBindTexture(g.GL_TEXTURE_3D, clip)
g.glGetTexImage(g.GL_TEXTURE_3D, 0, g.GL_RG, g.GL_FLOAT, vb)
billows(progs["fill"], False)
fill_level(0, 1.0, clumps)
vs = np.zeros((STACK, CELLS, CELLS, 2), np.float32)
g.glGetTexImage(g.GL_TEXTURE_3D, 0, g.GL_RG, g.GL_FLOAT, vs)
tb, ts_ = vb[1:129, :, :, 0].sum(), vs[1:129, :, :, 0].sum()
check("billows: sixteen eroded clumps keep their extinction", abs(tb - ts_) / ts_ < 0.03, f"{tb:.1f} vs smooth {ts_:.1f} m^2 (keep {KEEP:.4f})")
dense = vs[1:129, :, :, 0] > 0.5 * vs[1:129, :, :, 0].max()
rough = float(np.std(vb[1:129, :, :, 0][dense] / vs[1:129, :, :, 0][dense]))
holes = float((vb[1:129, :, :, 0][vs[1:129, :, :, 0] > 0.05 * vs[1:129, :, :, 0].max()] == 0).mean())
check("billows: clumps are carved, not smooth", rough > 0.2 and holes > 0.1, f"core contrast {rough:.2f}, cut share of the outer body {holes:.2f}")
one = [[64.0, 64.0, 64.0, 0.8, 0.8, 50.0, 0.0, 0.3]]
billows(progs["fill"], True)
fill_level(0, 1.0, one)
g.glGetTexImage(g.GL_TEXTURE_3D, 0, g.GL_RG, g.GL_FLOAT, vb)
billows(progs["fill"], False)
check("billows: a clump the cells do not resolve stays exact", abs(vb[1:129, :, :, 0].sum() - 50) / 50 < 2e-3, f"sum {vb[1:129, :, :, 0].sum():.3f} vs 50")

# ---------- 2. froxel injection: slices add to the exact ray depth ----------
FX, FY, FZ, NEAR, FAR = 512, 288, 64, 1.0, 4096.0
fov = math.radians(70)
aspect = 16 / 9
f_ = 1 / math.tan(fov / 2)
proj = np.array([[f_ / aspect, 0, 0, 0], [0, f_, 0, 0], [0, 0, -(1000 + 0.05) / (1000 - 0.05), -2 * 1000 * 0.05 / (1000 - 0.05)], [0, 0, -1, 0]], np.float64)
# view: eye at origin looking +z (world), y up: camera -z = world +z
view = np.array([[-1, 0, 0, 0], [0, 1, 0, 0], [0, 0, -1, 0], [0, 0, 0, 1]], np.float64)
vp = proj @ view
inv = np.linalg.inv(vp)
fwd = np.array([0, 0, 1.0])
froxels = tex3d(FX, FY, FZ, g.GL_RGBA16F, g.GL_RGBA, g.GL_HALF_FLOAT)


def edge(s):
    return NEAR * math.exp(s / FZ * math.log(FAR / NEAR))


SUN = (0.3 / 0.9539, 0.9 / 0.9539, 0.0)  # toward the sun (NukePall: x, y, z = 0)


def inject(rows, sun=SUN, vp=vp, fwd=fwd):
    p = progs["froxel"]
    inv = np.linalg.inv(vp)
    g.glUseProgram(p)
    g.glViewport(0, 0, FX, FY)
    g.glEnable(g.GL_BLEND)
    g.glBlendFunc(g.GL_ONE, g.GL_ONE)
    g.glUniformMatrix4fv(u(p, "ViewProj"), 1, True, vp.astype(np.float32))
    g.glUniformMatrix4fv(u(p, "InvViewProj"), 1, True, inv.astype(np.float32))
    g.glUniform3f(u(p, "Forward"), *fwd)
    g.glUniform2f(u(p, "Size"), FX, FY)
    # projection scales from the rows of the rotated view-projection, as ProbePass does
    sx, sy = np.linalg.norm(vp[0, :3]), np.linalg.norm(vp[1, :3])
    g.glUniform2f(u(p, "ProjScale"), sx, sy)
    g.glUniform1f(u(p, "PixelAngle"), 2 / (sy * FY))
    sn = np.array(sun) / np.linalg.norm(sun)
    g.glUniform3f(u(p, "SunDir"), *sn)
    n = instances(rows)
    for s in range(FZ):
        g.glFramebufferTextureLayer(g.GL_FRAMEBUFFER, g.GL_COLOR_ATTACHMENT0, froxels, 0, s)
        g.glClear(g.GL_COLOR_BUFFER_BIT)
        g.glUniform2f(u(p, "Depths"), edge(s), edge(s + 1))
        g.glDrawArraysInstanced(g.GL_TRIANGLE_STRIP, 0, 4, n)
    g.glDisable(g.GL_BLEND)
    out = np.zeros((FZ, FY, FX, 4), np.float32)
    g.glBindTexture(g.GL_TEXTURE_3D, froxels)
    g.glGetTexImage(g.GL_TEXTURE_3D, 0, g.GL_RGBA, g.GL_FLOAT, out)
    return out


def froxel_dir(ix, iy):
    ndc = np.array([(ix + 0.5) / FX * 2 - 1, (iy + 0.5) / FY * 2 - 1, 1, 1])
    w = inv @ ndc
    d = w[:3] / w[3]
    return d / np.linalg.norm(d)


grad = [0.0, 0.0, 500.0, 18.0, 12.0, 3.0e3, 5.0e2, 0]  # a Grad cap at 20 s seen from 500 m (est. size)
fr = inject([grad])
ix, iy = FX // 2, FY // 2
d = froxel_dir(ix, iy)
along = d @ fwd
# exact with the injection's lateral widening per slice
exact = 0.0
for s in range(FZ):
    mid = 0.5 * (edge(s) + edge(s + 1))
    wl = mid * 2 / (vp[1, 1] * FY)
    exact += ray_tau(grad[5], (0, 0, 0), d, grad[:3], math.sqrt(grad[3] ** 2 + wl * wl / 12), math.sqrt(grad[4] ** 2 + wl * wl / 12), edge(s) / along, edge(s + 1) / along)
got = fr[:, iy, ix, 0].sum()
check("froxel slices add to the exact depth", abs(got - exact) / exact < 5e-3, f"{got:.4f} vs {exact:.4f}")
whole = ray_tau(grad[5], (0, 0, 0), d, grad[:3], grad[3], grad[4], 0, 1e5)
check("froxel widening changes the centre depth little at 500 m", abs(got - whole) / whole < 0.05, f"{got:.4f} vs unwidened {whole:.4f}")
# the same cap with the view turned to face east (+x) and pitched up 30 degrees: the diagonal of the rotated
# view-projection is near zero there, the injection must not depend on it
yaw, pitch = math.radians(90), math.radians(30)
ry = np.array([[math.cos(yaw), 0, math.sin(yaw), 0], [0, 1, 0, 0], [-math.sin(yaw), 0, math.cos(yaw), 0], [0, 0, 0, 1]])
rx = np.array([[1, 0, 0, 0], [0, math.cos(pitch), -math.sin(pitch), 0], [0, math.sin(pitch), math.cos(pitch), 0], [0, 0, 0, 1]])
turn = ry @ rx  # world from the old world frame
fwd_t = (turn @ np.array([0, 0, 1.0, 0]))[:3]
vp_t = proj @ view @ np.linalg.inv(turn)
ball = [0.0, 0.0, 500.0, 15.0, 15.0, 3.0e3, 5.0e2, 0]  # isotropic: the ray through it does not depend on the tilt
got_b = inject([ball])[:, iy, ix, 0].sum()
ball_t = list((turn @ np.array([0, 0, 500.0, 1]))[:3]) + ball[3:]
got_t = inject([ball_t], vp=vp_t, fwd=fwd_t)[:, iy, ix, 0].sum()
check("froxel injection does not depend on the view's heading and pitch", abs(got_t - got_b) / got_b < 5e-3, f"facing east, 30 deg up {got_t:.4f} vs {got_b:.4f}")
# the same cap's billows in the froxels: carved on screen, the column's extinction kept over the cap within 5 %
caps = [[(-60 + 40 * i), 0.0, 500.0, 6.0, 5.0, 3.0e3, 5.0e2, (i * 0.6180339887) % 1] for i in range(4)]
smooth_sum = inject(caps)[..., 0].sum()
billows(progs["froxel"], True)
carved = inject(caps)
billows(progs["froxel"], False)
check("billows: froxel clumps keep their extinction", abs(carved[..., 0].sum() - smooth_sum) / smooth_sum < 0.05, f"{carved[..., 0].sum():.1f} vs smooth {smooth_sum:.1f}")
# ---------- 2b. a strike's cap: the young cloud's cap kernel (ProbeMath.CAP_*, capDistance, capVolume, capKeep) ----------
CAP_R, CAP_EDGE, CAP_LOBES, CAP_TAG = 2.29, 0.05, 0.32, 2.0
CAP_RING, CAP_DOME_Y, CAP_DOME_R, CAP_DOME_H = 0.5, 0.35, 0.8, 0.65
TORUS = 0.8  # SmokeProbe.TORUS_ROLLED


def cap_profile(d):
    t = np.clip((d - (1 - CAP_EDGE)) / CAP_EDGE, 0, 1)
    return 1 - t * t * (3 - 2 * t)


def cap_d(rho, y, torus):
    a = CAP_RING * torus
    ring = np.hypot(rho - a, y) / (1 - a)
    dome = np.hypot(rho / CAP_DOME_R, (y - CAP_DOME_Y * torus) / CAP_DOME_H)
    k = 0.15 * torus + 1e-3
    h = np.maximum(k - np.abs(ring - dome), 0) / k
    return np.minimum(ring, dome) - h * h * k * 0.25


def cap_tag(phase, torus):
    return CAP_TAG + round(torus * 100) + 0.999 * phase


cg_ = (np.arange(160) + 0.5) / 160 * 3.2 - 1.6
CX, CY, CZ = np.meshgrid(cg_, cg_, cg_, indexing="ij")
CRHO = np.hypot(CX, CZ)


def cap_volume(torus, prof=cap_profile):
    return float(prof(cap_d(CRHO, CY, torus)).sum() * (3.2 / 160) ** 3)


def trilinear(nz, q):
    q = q - 0.5
    i = np.floor(q).astype(int)
    f = q - i
    v = np.zeros(len(q))
    for c in range(8):
        d = np.array([c & 1, (c >> 1) & 1, (c >> 2) & 1])
        w = np.prod(np.where(d == 1, f, 1 - f), axis=1)
        j = (i + d) % 32
        v += w * nz[j[:, 2], j[:, 1], j[:, 0]] / 255.0
    return v


def cap_lobes(nz):
    q = np.random.default_rng(11).random((4096, 3)) * 32
    return trilinear(nz, q) - 0.5 + 0.5 * (trilinear(nz, 2 * q + np.array([0.41, 0.17, 0.83]) * 32) - 0.5)


LOBES = cap_lobes(real_noise_data)
dk_ = np.linspace(0, 2.4, 1201)
mean_ = cap_profile(dk_[:, None] - 2 * CAP_LOBES * LOBES[None, :]).mean(axis=1)
VOL = cap_volume(TORUS)
CAP_KEEP = cap_volume(TORUS, lambda d: np.interp(d, dk_, mean_)) / VOL


def cap_uniforms(p, on):
    billows(p, on)
    g.glUniform1f(u(p, "CapKeep"), CAP_KEEP if on else 1.0)


# matter is per unit cap volume (ProbePass.place): 2000 m^2 of extinction over the unit ring and dome
cap0 = [[64.2, 60.7, 63.9, 6.0, 5.0, 2000.0 / VOL, 400.0 / VOL, cap_tag(0.37, TORUS)]]
cap_uniforms(progs["fill"], False)
fill_level(0, 1.0, cap0)
g.glBindTexture(g.GL_TEXTURE_3D, clip)
g.glGetTexImage(g.GL_TEXTURE_3D, 0, g.GL_RG, g.GL_FLOAT, vs)
smooth_cap = vs[1:129, :, :, 0].sum()
check("cap: the ring and dome hold their extinction in the cells", abs(smooth_cap - 2000) / 2000 < 0.02, f"sum {smooth_cap:.1f} vs 2000 m^2")
inside_ = vs[1:129, :, :, 0][vs[1:129, :, :, 0] > 0.05 * vs[1:129, :, :, 0].max()]
flat = float(np.percentile(inside_, 75) / max(inside_.max(), 1e-9))
check("cap: a plateau, not a Gaussian (even matter inside)", flat > 0.9, f"75th percentile {flat:.2f} of the peak")
caps3 = [[24 + 40 * i, 60.0, 64.0, 5.0, 4.0, 1000.0 / VOL, 0.0, cap_tag((i * 0.6180339887) % 1, TORUS)] for i in range(3)]
cap_uniforms(progs["fill"], False)
fill_level(0, 1.0, caps3)
g.glGetTexImage(g.GL_TEXTURE_3D, 0, g.GL_RG, g.GL_FLOAT, vs)
cap_uniforms(progs["fill"], True)
fill_level(0, 1.0, caps3)
g.glGetTexImage(g.GL_TEXTURE_3D, 0, g.GL_RG, g.GL_FLOAT, vb)
cap_uniforms(progs["fill"], False)
check("cap: billows shift its edge and keep its extinction", abs(vb[1:129, :, :, 0].sum() - vs[1:129, :, :, 0].sum()) / vs[1:129, :, :, 0].sum() < 0.03,
      f"{vb[1:129, :, :, 0].sum():.1f} vs smooth {vs[1:129, :, :, 0].sum():.1f} (keep {CAP_KEEP:.4f})")
# froxels: the centre column is the kernel's integral along the ray, the columns over the screen hold the matter with
# billows on
capf = [0.0, 0.0, 500.0, 15.0, 12.0, 3.0e3 / VOL, 5.0e2 / VOL, cap_tag(0.21, TORUS)]
cap_uniforms(progs["froxel"], False)
got_c = inject([capf])[:, iy, ix, 0].sum()
dc_ = froxel_dir(ix, iy)
rr3 = np.array([capf[3], capf[4], capf[3]]) * CAP_R
ts_ = np.linspace(400, 600, 40001)
un_ = (ts_[:, None] * dc_[None, :] - np.array(capf[:3])[None, :]) / rr3[None, :]
want_c = float(cap_profile(cap_d(np.hypot(un_[:, 0], un_[:, 2]), un_[:, 1], TORUS)).sum() * (ts_[1] - ts_[0])) * capf[5] / rr3.prod()
check("cap: froxel column is the kernel's integral along the ray", abs(got_c - want_c) / want_c < 0.02, f"{got_c:.4f} vs {want_c:.4f}")
capsf = [[(-60 + 40 * i), 0.0, 500.0, 6.0, 5.0, 3.0e3 / VOL, 5.0e2 / VOL, cap_tag((i * 0.6180339887) % 1, TORUS)] for i in range(4)]
smooth_f = inject(capsf)[..., 0].sum()
cap_uniforms(progs["froxel"], True)
carved_f = inject(capsf)[..., 0].sum()
cap_uniforms(progs["froxel"], False)
check("cap: froxel billows keep the columns' matter", abs(carved_f - smooth_f) / smooth_f < 0.05, f"{carved_f:.1f} vs smooth {smooth_f:.1f} (keep {CAP_KEEP:.4f})")
fr = inject([grad])  # the far march below reads the Grad cap

# ---------- 3. march: transmittance against exp(-tau) ----------
MW, MH = 640, 360
depth = tex2d(MW, MH, g.GL_R32F, data=np.full((MH, MW), 1e9, np.float32), fmt=g.GL_RED)
color = tex2d(MW, MH, g.GL_RGBA16F)
stats = tex2d(MW, MH, g.GL_RGBA16F)
mfbo = g.glGenFramebuffers(1)
g.glBindFramebuffer(g.GL_FRAMEBUFFER, mfbo)
g.glFramebufferTexture2D(g.GL_FRAMEBUFFER, g.GL_COLOR_ATTACHMENT0, g.GL_TEXTURE_2D, color, 0)
g.glFramebufferTexture2D(g.GL_FRAMEBUFFER, g.GL_COLOR_ATTACHMENT1, g.GL_TEXTURE_2D, stats, 0)
g.glDrawBuffers(2, [g.GL_COLOR_ATTACHMENT0, g.GL_COLOR_ATTACHMENT1])
occ = tex3d(128, 128, 128, g.GL_R8, g.GL_RED, g.GL_UNSIGNED_BYTE, np.full(128 ** 3, 255, np.uint8), wrap=g.GL_REPEAT)
rooms = tex3d(64, 32, 64, g.GL_R8, g.GL_RED, g.GL_UNSIGNED_BYTE, np.zeros(64 * 32 * 64, np.uint8), filt=g.GL_NEAREST)
noise = tex3d(32, 32, 32, g.GL_R8, g.GL_RED, g.GL_UNSIGNED_BYTE, np.full(32 ** 3, 128, np.uint8), wrap=g.GL_REPEAT)
origins = [(-64.0, -64.0, -64.0), (-128.0, -128.0, -128.0), (-256.0, -256.0, -256.0)]


def march(haze=(), clip_on=True, froxel_on=True):
    p = progs["march"]
    g.glUseProgram(p)
    g.glBindFramebuffer(g.GL_FRAMEBUFFER, mfbo)
    g.glViewport(0, 0, MW, MH)
    for unit, (t, name, kind) in enumerate([(depth, "Depth", g.GL_TEXTURE_2D), (clip, "Clip", g.GL_TEXTURE_3D), (froxels, "Froxel", g.GL_TEXTURE_3D),
                                            (occ, "Occ", g.GL_TEXTURE_3D), (rooms, "RoomIds", g.GL_TEXTURE_3D)]):
        g.glActiveTexture(g.GL_TEXTURE0 + unit)
        g.glBindTexture(kind, t)
        g.glUniform1i(u(p, name), unit)
    g.glActiveTexture(g.GL_TEXTURE0)
    g.glUniformMatrix4fv(u(p, "InvViewProj"), 1, True, inv.astype(np.float32))
    g.glUniform3f(u(p, "Forward"), *fwd)
    for k, (o, c) in enumerate(zip(origins, (1, 2, 4))):
        g.glUniform4f(u(p, f"Level{k}"), *o, c)
    g.glUniform3f(u(p, "OccEye"), 0, 0, 0)
    g.glUniform3f(u(p, "OccMin"), -64, -64, -64)
    g.glUniform3f(u(p, "OccMax"), 64, 64, 64)
    g.glUniform3f(u(p, "RoomOrigin"), -32, -16, -32)
    g.glUniform3f(u(p, "RoomSize"), 64, 32, 64)
    g.glUniform3f(u(p, "FroxelSize"), FX, FY, FZ)
    g.glUniform3f(u(p, "FroxelDepth"), NEAR, FAR, math.log(FAR / NEAR))
    ha = np.zeros(128, np.float32)
    hb = np.zeros(128, np.float32)
    for i, h in enumerate(haze):
        ha[i * 4:i * 4 + 4] = h[:4]
        hb[i * 4:i * 4 + 4] = h[4:]
    g.glUniform1i(u(p, "HazeCount"), len(haze))
    g.glUniform4fv(u(p, "HazeA"), 32, ha)
    g.glUniform4fv(u(p, "HazeB"), 32, hb)
    g.glUniform4f(u(p, "SunDir"), *SUN, 1.0)
    g.glUniform3f(u(p, "SunLight"), 0.8, 0.78, 0.74)
    g.glUniform3f(u(p, "SkyLight"), 0.2, 0.22, 0.26)
    g.glUniform3f(u(p, "DustAlbedo"), 0.93, 0.93, 0.93)
    g.glUniform1f(u(p, "Mode"), 0)
    # empty-space skipping: the whole level-2 box by default (as ProbePass with matter in level 2)
    g.glUniform4f(u(p, "ClipOuter"), *origins[2], 4)
    g.glUniform1f(u(p, "ClipOn"), 1 if clip_on else 0)
    g.glUniform1f(u(p, "FroxelOn"), 1 if froxel_on else 0)
    g.glDisableVertexAttribArray(1)
    g.glDisableVertexAttribArray(2)
    g.glDrawArrays(g.GL_TRIANGLE_STRIP, 0, 4)
    c = np.zeros((MH, MW, 4), np.float32)
    s = np.zeros((MH, MW, 4), np.float32)
    g.glBindTexture(g.GL_TEXTURE_2D, color)
    g.glGetTexImage(g.GL_TEXTURE_2D, 0, g.GL_RGBA, g.GL_FLOAT, c)
    g.glBindTexture(g.GL_TEXTURE_2D, stats)
    g.glGetTexImage(g.GL_TEXTURE_2D, 0, g.GL_RGBA, g.GL_FLOAT, s)
    return c, s


def pixel_dir(ix, iy):
    ndc = np.array([(ix + 0.5) / MW * 2 - 1, (iy + 0.5) / MH * 2 - 1, 1, 1])
    w = inv @ ndc
    v = w[:3] / w[3]
    return v / np.linalg.norm(v)


# (a) far froxel puff only (clipmap empty)
g.glBindFramebuffer(g.GL_FRAMEBUFFER, fbo)
for s in range(STACK):
    g.glFramebufferTextureLayer(g.GL_FRAMEBUFFER, g.GL_COLOR_ATTACHMENT0, clip, 0, s)
    g.glClear(g.GL_COLOR_BUFFER_BIT)
c, s = march()
tau_px = -np.log(np.clip(c[..., 3], 1e-6, 1))
py = MH // 2
row = tau_px[py]
exact_row = np.array([ray_tau(grad[5], (0, 0, 0), pixel_dir(x, py), grad[:3], grad[3], grad[4], 0, 1e5) for x in range(MW)])


def width(r):
    peak = r.max()
    above = np.where(r >= peak / 2)[0]
    return (above[-1] - above[0] + 1) if len(above) else 0, peak


wg, pg = width(row)
we, pe = width(exact_row)
check("far: Grad cap at 500 m, width within 10 %", abs(wg - we) / max(we, 1) <= 0.10, f"{wg} px vs exact {we} px")
check("far: Grad cap at 500 m, peak depth within 10 %", abs(pg - pe) / pe <= 0.10, f"tau {pg:.3f} vs exact {pe:.3f}")
check("far: froxel puff is not in the near grid", s[..., 0].max() == 0, f"max near tau {s[..., 0].max()}")
# light: the young cloud's law (hero.glsl heroShade, pall.glsl pallDiffuse, ported below), evaluated where each pixel's ray
# meets the cap's centre plane with exact depths toward and across the sun: the march's froxel light within 15 %, and its
# sunlit top over shaded underside within 15 % of the law's contrast (the dark grey of single scattering failed both)
import math
def law_beam(k,mu):
    d=k*k*mu*mu-1
    if abs(d)>=0.05: return mu
    return 0.9746794/k if d<0 else 1.0246951/k
def law_diffuse(w,g,tau,tc,ground,mu1,f1,mu2,f2,top,bottom,c):
    q=1-w*g;k=math.sqrt(max(3*(1-w)*q,1e-6));p=0.6666667*k/q;e=math.exp(-k*tc)
    m1=law_beam(k,mu1);m2=law_beam(k,mu2)
    a1=0.75*w*m1*m1*f1*(1+g*(1-w))/(k*k*m1*m1-1);b1=0.75*w*m1*f1-3*m1*(1-w)*a1
    a2=0.75*w*m2*m2*f2*(1+g*(1-w))/(k*k*m2*m2-1);b2=0.75*w*m2*f2-3*m2*(1-w)*a2
    e1=math.exp(-tc/m1);e2=math.exp(-tc/m2)
    r1=top-a1-a2+0.6666667*(b1+b2)
    r2=bottom+ground*(m1*f1*e1+m2*f2*e2)-((1-ground)*a1+0.6666667*(1+ground)*b1)*e1-((1-ground)*a2+0.6666667*(1+ground)*b2)*e2
    m11=1+p;m12=e*(1-p);m21=e*(1-ground-(1+ground)*p);m22=1-ground+(1+ground)*p
    det=m11*m22-m12*m21;c1=(r1*m22-m12*r2)/det;c2=(m11*r2-m21*r1)/det
    x=math.exp(-k*tau);y=math.exp(-k*(tc-tau));t1=math.exp(-tau/m1);t2=math.exp(-tau/m2)
    i0=c1*x+c2*y+a1*t1+a2*t2;i1=k/q*(c2*y-c1*x)+b1*t1+b2*t2
    return i0+c*i1
def law_hg(g,c):
    k=1+g*g-2*g*c; return (1-g*g)/(k*math.sqrt(k))
def law_light(w,g,toSun,away,up,down,view,sun,sl,sky):
    cs=g*-(view[0]*sun[0]+view[1]*sun[1]+view[2]*sun[2])
    L=law_diffuse(w,g,toSun,toSun+away,0,1,sl,1,0,0,0,cs)+sl*0.25*law_hg(g,sum(a*b for a,b in zip(view,sun)))*math.exp(-min(toSun,30))
    bottom=sl*0.2*max(sun[1],0)*math.exp(-min(toSun+away,30))
    L+=max(law_diffuse(w,g,up,up+down,0.2,1,0,1,0,sky,bottom,g*-view[1]),0)
    return w*L


cx = MW // 2
col = tau_px[:, cx]
inside = np.where(col >= 0.5 * col.max())[0]
own = c[:, cx, :3].mean(axis=1) / np.clip(1 - c[:, cx, 3], 1e-6, 1)
want = []
for iy in inside:
    d = pixel_dir(cx, iy)
    q = d * (grad[2] / d[2])
    to_sun = ray_tau(grad[5], q, SUN, grad[:3], grad[3], grad[4], 0, 1e5)
    across = ray_tau(grad[5], q - np.array(SUN) * 1e4, SUN, grad[:3], grad[3], grad[4], 0, 2e4)
    away = max(across - to_sun, 0)
    soot = grad[6] / grad[5]
    want.append(np.mean([law_light(0.93 + (0.31034483 - 0.93) * soot, 0.375 + (0.33333334 - 0.375) * soot, to_sun, away, to_sun, away, d, SUN, sl, sk) for sl, sk in ((0.8, 0.2), (0.78, 0.22), (0.74, 0.26))]))
want = np.array(want)
got = own[inside]
q4 = max(1, len(inside) // 4)
check("light: the cap is lit by the young cloud's law", abs(got.mean() - want.mean()) <= 0.15 * want.mean(),
      f"mean radiance {got.mean():.3f} vs law {want.mean():.3f} (linear)")
rg, rw = got[-q4:].mean() / got[:q4].mean(), want[-q4:].mean() / want[:q4].mean()
check("light: sunlit top over shaded underside as the law", abs(rg - rw) <= 0.15 * rw, f"{rg:.2f} vs law {rw:.2f}")

# (b) a near clipmap puff 40 m ahead (level 0), froxels empty
g.glBindFramebuffer(g.GL_FRAMEBUFFER, fbo)
for s_ in range(FZ):
    g.glFramebufferTextureLayer(g.GL_FRAMEBUFFER, g.GL_COLOR_ATTACHMENT0, froxels, 0, s_)
    g.glClear(g.GL_COLOR_BUFFER_BIT)
near = [64.0, 64.0, 104.0, 3.0, 2.0, 80.0, 0.0, 0]
fill_level(0, 1.0, [near])
c, s = march()
cx, cy = MW // 2, MH // 2
dc = pixel_dir(cx, cy)
ex_near = ray_tau(near[5], (0, 0, 0), dc, (0.0, 0.0, 40.0), 3.0, 2.0, 0, 1e5)
gt = -math.log(max(c[cy, cx, 3], 1e-6))
check("near: clipmap puff transmittance", abs(gt - ex_near) / ex_near < 0.08, f"tau {gt:.4f} vs exact {ex_near:.4f}")
share = s[cy, cx, 0] / max(s[cy, cx, 1], 1e-9)
check("near: the near grid carries the near puff", share > 0.99, f"share {share:.3f}")

# (c) haze: a wide puff 2 km off, closed form; clipmap and froxels empty
g.glBindFramebuffer(g.GL_FRAMEBUFFER, fbo)
for s_ in range(STACK):
    g.glFramebufferTextureLayer(g.GL_FRAMEBUFFER, g.GL_COLOR_ATTACHMENT0, clip, 0, s_)
    g.glClear(g.GL_COLOR_BUFFER_BIT)
hz = [0.0, 50.0, 2000.0, 300.0, 0, 120.0, 4.0e6, -60.0]
hz = [hz[0], hz[1], hz[2], hz[3], 120.0, 4.0e5, -60.0, 0.1]
c, s = march(haze=[hz])
ex_h = ray_tau(hz[5], (0, 0, 0), dc, hz[:3], hz[3], hz[4], 0, 1e6) + ray_tau(hz[5], (0, 0, 0), dc, (hz[0], 2 * hz[6] - hz[1], hz[2]), hz[3], hz[4], 0, 1e6)
gh = -math.log(max(c[cy, cx, 3], 1e-6))
check("haze: closed form with its ground image", abs(gh - ex_h) / ex_h < 0.01, f"tau {gh:.4f} vs exact {ex_h:.4f}")
# noiseless: a still haze gives the same value every frame (no jitter in the closed form)
c2, _ = march(haze=[hz])
check("haze: no frame-to-frame change", np.abs(c2[..., 3] - c[..., 3]).max() == 0, "two frames identical")
# empty-space skipping: with the clipmap and froxels empty, skipping both loops leaves the haze-only frame unchanged
c3, _ = march(haze=[hz], clip_on=False, froxel_on=False)
check("skipping empty clipmap and froxels changes nothing", np.abs(c3[..., 3] - c[..., 3]).max() < 1e-3, f"max diff {np.abs(c3[..., 3] - c[..., 3]).max():.2e}")

print("FAILED: " + ", ".join(fails) if fails else "all checks pass")
sys.exit(1 if fails else 0)
