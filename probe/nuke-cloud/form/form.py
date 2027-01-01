"""Cloud with a known outline, filled four ways: 0 noise on a figure (control), A parcels, B growing front, C live air about a known mean flow."""
import math, sys, time, argparse
import numpy as np, warp as wp
from PIL import Image
sys.path.insert(0, "/root/solve")
import look
wp.config.quiet = True
wp.init()
wp.set_module_options({"enable_backward": False})

# ---------- the known body: film and measured clouds ----------
T_ = np.log([14, 22, 60, 120, 150, 300]); W_ = np.log([855, 1038, 1900, 2900, 3250, 4850])   # film marks x the mod's rise law; then middles of the measured range
def rise(t):
    s = 160 + 91 * 15 ** .4
    return s + (10000 - s) * (1 - math.exp(-((t + 1) ** .9 - 1) / 127 ** .9))
def width(t):
    lt = math.log(t)
    if t < 14: return 855 * (t / 14) ** .43
    return math.exp(np.interp(lt, T_, W_))
def body(t):
    top, w = rise(t), width(t)
    a = w / 2
    b = a * float(np.interp(t, [8, 14, 22], [.85, .72, .80]))
    stem = .25 * 855 if t <= 14 else max(208., .18 * w) if t > 22 else float(np.interp(t, [14, 22], [214, 208]))
    return np.array([top, a, b, top - b, stem / 2])

NX, NZ = 160, 240
ZS = 1.06     # box height over the top

@wp.struct
class B:
    top: float; a: float; b: float; zc: float; rs: float
    dtop: float; da: float; db: float; U: float
    h: float; dt: float; t: float; buoy: float

def state(t, dt):
    p, q = body(t), body(t + .25)
    d = (q - p) / .25
    s = B()
    s.top, s.a, s.b, s.zc, s.rs = [float(v) for v in p]
    s.dtop, s.da, s.db, s.U = float(d[0]), float(d[1]), float(d[2]), float(d[3])
    s.h = s.top * ZS / NZ; s.dt = dt; s.t = t
    s.buoy = s.U ** 2 / (1.44 * s.a)        # a rising ball: speed 1.2 sqrt(buoyancy x radius)
    return s

@wp.func
def place(i: float, j: float, k: float, s: B):
    return wp.vec3((i - 79.5) * s.h, (j - 79.5) * s.h, (k + 0.5) * s.h)

@wp.func
def mean(p: wp.vec3, s: B):
    """the known flow in still air, m/s: a ball's ring flow (Hill 1894), its growth, the flow round it, the stem's draught"""
    x = p[0] / s.a; y = p[1] / s.a; z = (p[2] - s.zc) / s.b
    r2 = x * x + y * y; R2 = r2 + z * z
    u = wp.vec3(0.0, 0.0, 0.0)
    if R2 < 1.0:
        om = 1.5 * s.U
        g = om * z * s.a / s.b
        u = wp.vec3(g * x, g * y, s.U + om * (1.0 - 2.0 * r2 - z * z)) + wp.vec3(s.da * x, s.da * y, s.db * z)
    else:
        R = wp.sqrt(R2)
        q = 0.5 * s.U / (R2 * R)
        u = wp.vec3(3.0 * q * z * x / R2, 3.0 * q * z * y / R2, q * (3.0 * z * z / R2 - 1.0)) + wp.vec3(s.da * x, s.da * y, s.db * z) / (R2 * R)
    rho2 = (p[0] * p[0] + p[1] * p[1]) / (s.rs * s.rs)
    c = s.zc - 0.5 * s.b
    up = wp.smoothstep(0.0, 0.10 * s.top, p[2]) * (1.0 - wp.smoothstep(c - 0.4 * s.b, c + 0.4 * s.b, p[2]))
    e = 0.04 * s.top
    up2 = wp.smoothstep(0.0, 0.10 * s.top, p[2] + e) * (1.0 - wp.smoothstep(c - 0.4 * s.b, c + 0.4 * s.b, p[2] + e))
    W = 1.3 * s.U
    f = 0.0
    if rho2 > 1.0e-4:
        f = (1.0 - wp.exp(-rho2)) / rho2
    else:
        f = 1.0
    dw = W * (up2 - up) / e
    # under the cap its own down-draught and the draught of the stem add up
    return u + wp.vec3(-0.5 * p[0] * dw * f, -0.5 * p[1] * dw * f, W * up * wp.exp(-rho2))

@wp.func
def capd(p: wp.vec3, s: B):
    x = p[0] / s.a; y = p[1] / s.a; z = (p[2] - s.zc) / s.b
    return wp.sqrt(x * x + y * y + z * z)          # 1 at the outline

@wp.func
def stemr(z: float, s: B):
    f = z / s.top
    return s.rs * (1.0 + 0.9 * wp.exp(-f / 0.035) + 0.35 * wp.smoothstep(0.35, 0.62, f))

@wp.func
def stemd(p: wp.vec3, s: B):
    d = wp.sqrt(p[0] * p[0] + p[1] * p[1]) / stemr(p[2], s)
    if p[2] > s.zc:
        d += (p[2] - s.zc) / s.rs
    return d

@wp.func
def samp(v: wp.array3d(dtype=float), p: wp.vec3):
    return look.tap(v, p)

@wp.func
def sampv(v: wp.array3d(dtype=wp.vec3), p: wp.vec3):
    x = wp.clamp(p[0], 0.0, float(v.shape[0]) - 1.001); y = wp.clamp(p[1], 0.0, float(v.shape[1]) - 1.001); z = wp.clamp(p[2], 0.0, float(v.shape[2]) - 1.001)
    i = int(x); j = int(y); k = int(z)
    x -= float(i); y -= float(j); z -= float(k)
    return ((v[i, j, k] * (1.0 - z) + v[i, j, k + 1] * z) * (1.0 - y) + (v[i, j + 1, k] * (1.0 - z) + v[i, j + 1, k + 1] * z) * y) * (1.0 - x) + (
        (v[i + 1, j, k] * (1.0 - z) + v[i + 1, j, k + 1] * z) * (1.0 - y) + (v[i + 1, j + 1, k] * (1.0 - z) + v[i + 1, j + 1, k + 1] * z) * y) * x

@wp.func
def grid_u(u: wp.vec3, k: float, i: float, j: float, s: B):
    """speed in cells a second in the box that grows with the cloud"""
    g = s.dtop / s.top
    return wp.vec3(u[0] / s.h - (i - 79.5) * g, u[1] / s.h - (j - 79.5) * g, u[2] / s.h - (k + 0.5) * g)

# ---------- tiled lumps noise (1 on a lump's top, 0 in a crease) and a tiled eddy field ----------
M = 96
def lumps(cells, seed):
    from scipy.spatial import cKDTree
    r = np.random.default_rng(seed); n = cells ** 3
    g = np.stack(np.meshgrid(*[np.arange(cells)] * 3, indexing="ij"), -1).reshape(-1, 3)
    p = (g + r.random((n, 3))) / cells
    t = cKDTree(p, boxsize=1.0)
    q = np.stack(np.meshgrid(*[(np.arange(M) + .5) / M] * 3, indexing="ij"), -1).reshape(-1, 3)
    d, _ = t.query(q)
    return np.clip(1 - (d * cells / .9) ** 2, 0, 1).reshape(M, M, M).astype(np.float32)
def eddies(seed, lo, hi):
    r = np.random.default_rng(seed)
    f = np.fft.fftfreq(64, 1 / 64); k = np.stack(np.meshgrid(f, f, f, indexing="ij"))
    kk = np.sqrt((k ** 2).sum(0)); kk[0, 0, 0] = 1
    A = np.fft.fftn(r.normal(size=(3, 64, 64, 64)), axes=(1, 2, 3))
    A -= k * (k * A).sum(0) / kk ** 2
    A *= ((kk >= lo) & (kk <= hi)) * kk ** (-11 / 6)        # Kolmogorov
    u = np.real(np.fft.ifftn(A, axes=(1, 2, 3)))
    return (u / np.sqrt((u ** 2).sum(0).mean())).transpose(1, 2, 3, 0).astype(np.float32)

@wp.func
def tile(v: wp.array3d(dtype=float), p: wp.vec3):
    n = v.shape[0]
    x = (p[0] - wp.floor(p[0])) * float(n); y = (p[1] - wp.floor(p[1])) * float(n); z = (p[2] - wp.floor(p[2])) * float(n)
    i = int(x) % n; j = int(y) % n; k = int(z) % n
    x -= wp.floor(x); y -= wp.floor(y); z -= wp.floor(z)
    i1 = (i + 1) % n; j1 = (j + 1) % n; k1 = (k + 1) % n
    return ((v[i, j, k] * (1.0 - z) + v[i, j, k1] * z) * (1.0 - y) + (v[i, j1, k] * (1.0 - z) + v[i, j1, k1] * z) * y) * (1.0 - x) + (
        (v[i1, j, k] * (1.0 - z) + v[i1, j, k1] * z) * (1.0 - y) + (v[i1, j1, k] * (1.0 - z) + v[i1, j1, k1] * z) * y) * x

@wp.func
def tilev(v: wp.array3d(dtype=wp.vec3), p: wp.vec3):
    n = v.shape[0]
    x = (p[0] - wp.floor(p[0])) * float(n); y = (p[1] - wp.floor(p[1])) * float(n); z = (p[2] - wp.floor(p[2])) * float(n)
    i = int(x) % n; j = int(y) % n; k = int(z) % n
    x -= wp.floor(x); y -= wp.floor(y); z -= wp.floor(z)
    i1 = (i + 1) % n; j1 = (j + 1) % n; k1 = (k + 1) % n
    return ((v[i, j, k] * (1.0 - z) + v[i, j, k1] * z) * (1.0 - y) + (v[i, j1, k] * (1.0 - z) + v[i, j1, k1] * z) * y) * (1.0 - x) + (
        (v[i1, j, k] * (1.0 - z) + v[i1, j, k1] * z) * (1.0 - y) + (v[i1, j1, k] * (1.0 - z) + v[i1, j1, k1] * z) * y) * x

# ---------- 0: noise on a figure, turned with the ring in two layers that are begun again (as v3.15.2) ----------
@wp.kernel
def fig(s: B, n: wp.array3d(dtype=float), phase: float, turn: float, seed: float, rose: float, g: wp.array3d(dtype=float), d: wp.array3d(dtype=float)):
    i, j, k = wp.tid()
    p = place(float(i), float(j), float(k), s)
    R = capd(p, s)
    sd = stemd(p, s)
    g[i, j, k] = 0.0
    d[i, j, k] = 0.0
    if R < 1.15:
        v = float(0.0)
        for q in range(2):
            age = phase + 0.5 * float(q)
            age -= wp.floor(age)
            c = wp.vec3(p[0] / s.a, p[1] / s.a, (p[2] - s.zc) / s.b)
            for m in range(6):                   # back along the ring flow by the layer's age
                st = age * turn / 6.0
                r2 = c[0] * c[0] + c[1] * c[1]
                c = c - st * wp.vec3(c[2] * c[0], c[2] * c[1], 1.0 - 2.0 * r2 - c[2] * c[2])
            o = wp.vec3(0.37, 0.71, 0.13) * (seed + float(q))
            v += (1.0 - wp.abs(2.0 * age - 1.0)) * (0.7 * tile(n, c * 0.55 + o) + 0.3 * tile(n, c * 1.3 + o))
        g[i, j, k] = wp.clamp((1.0 + 0.20 * (v - 0.5) - R) * s.a / (1.5 * s.h), 0.0, 1.0)
    if sd < 1.4 and p[2] < s.zc:
        c = wp.vec3(p[0], p[1], (p[2] - rose) * 0.5) / (s.rs * 4.0)
        v = 0.7 * tile(n, c) + 0.3 * tile(n, c * 2.3)
        d[i, j, k] = wp.clamp((1.0 + 0.5 * (v - 0.5) - sd) * s.rs / (1.5 * s.h), 0.0, 1.0)

# ---------- A: parcels ----------
@wp.kernel
def ride(s: B, x: wp.array(dtype=wp.vec3), rot: wp.array(dtype=wp.quat), v: wp.array(dtype=wp.vec3), step: int, e0: wp.array3d(dtype=wp.vec3), e1: wp.array3d(dtype=wp.vec3), mix: float, spin: float):
    """cap parcels: place in the body's own measure"""
    i = wp.tid()
    c = x[i]
    om = 1.5 * s.U / s.b
    r2 = c[0] * c[0] + c[1] * c[1]
    u = om * wp.vec3(c[2] * c[0], c[2] * c[1], 1.0 - 2.0 * r2 - c[2] * c[2])
    t = wp.vec3(c[0], c[1], c[2] * s.b / s.a) * 0.5        # the same eddies as the carried smoke: neighbours go together
    e = 0.45 * s.U * (tilev(e0, t) * wp.cos(1.5708 * mix) + tilev(e1, t) * wp.sin(1.5708 * mix))
    v[i] = wp.vec3(e[0] / s.a, e[1] / s.a, e[2] / s.b)
    c = c + s.dt * (u + v[i])
    R = wp.length(c)
    if R > 0.845:                                # the outline less a parcel's mean radius
        n = c / R
        c = n * 0.845
        v[i] = v[i] - n * wp.max(0.0, wp.dot(v[i], n))
    x[i] = c
    # a ball in the ring flow turns with half its vorticity: about the axis round the cap
    r = wp.sqrt(r2)
    if r > 1.0e-3:
        ax = wp.vec3(-c[1] / r, c[0] / r, 0.0)
        rot[i] = wp.normalize(wp.mul(wp.quat_from_axis_angle(ax, spin * 2.5 * om * r * s.dt), rot[i]))

@wp.kernel
def climb(s: B, x: wp.array(dtype=wp.vec3), rot: wp.array(dtype=wp.quat)):
    """stem parcels: place over the stem's radius, height over the top"""
    i = wp.tid()
    c = x[i]
    w = 1.3 * s.U * wp.smoothstep(-0.05, 0.10, c[2]) + 0.1 * s.U
    z = c[2] + s.dt * (w / s.top - c[2] * s.dtop / s.top)
    if z * s.top > s.zc - 0.3 * s.b:
        z = -0.02                                # inside the cap it is gone, and a new one comes from the ground
    x[i] = wp.vec3(c[0], c[1], z)

@wp.kernel
def put(s: B, x: wp.array(dtype=wp.vec3), rot: wp.array(dtype=wp.quat), rad: wp.array(dtype=float), n: wp.array3d(dtype=float), stem: int, K: int, o: wp.array3d(dtype=float)):
    q, a, b, c = wp.tid()
    p = x[q]
    r = float(0.0)
    at = wp.vec3(0.0, 0.0, 0.0)
    lng = float(1.0)
    if stem == 0:
        if wp.length(p) < 0.5:
            return
        r = rad[q] * s.a
        at = wp.vec3(p[0] * s.a, p[1] * s.a, s.zc + p[2] * s.b)
    else:
        rr = stemr(wp.max(p[2], 0.0) * s.top, s)
        r = rad[q] * rr
        at = wp.vec3(p[0] * rr, p[1] * rr, p[2] * s.top)
        lng = 2.0
    f = 2.6 * r * lng / (float(K) * s.h)          # big parcels: every cell still met when f <= 1
    i = int(wp.floor(at[0] / s.h + 79.5)) + a - K / 2
    j = int(wp.floor(at[1] / s.h + 79.5)) + b - K / 2
    k = int(wp.floor(at[2] / s.h - 0.5)) + c - K / 2
    if i < 0 or j < 0 or k < 0 or i >= o.shape[0] or j >= o.shape[1] or k >= o.shape[2]:
        return
    e = place(float(i), float(j), float(k), s) - at
    e = wp.vec3(e[0], e[1], e[2] / lng) / r
    d = wp.length(e)
    if d > 1.35:
        return
    l = wp.quat_rotate_inv(rot[q], e)
    own = wp.vec3(0.137, 0.291, 0.533) * float(q)
    w = 0.65 * tile(n, l * 0.22 + own) + 0.35 * tile(n, l * 0.5 + own)
    m = wp.clamp((1.0 + 0.55 * (w - 0.5) - d) * r / (1.5 * s.h), 0.0, 1.0)
    if m > 0.0:
        wp.atomic_max(o, i, j, k, m)

@wp.kernel
def core(s: B, n: wp.array3d(dtype=float), rose: float, g: wp.array3d(dtype=float), d: wp.array3d(dtype=float)):
    i, j, k = wp.tid()
    p = place(float(i), float(j), float(k), s)
    g[i, j, k] = wp.clamp((0.80 - capd(p, s)) * s.a / (2.0 * s.h), 0.0, 1.0)
    d[i, j, k] = 0.0
    if p[2] < s.zc:
        q = wp.vec3(p[0], p[1], (p[2] - rose) * 0.5) / (s.rs * 4.0)
        b = tile(n, q * 0.3) - 0.5              # the column's own bends
        v = 0.7 * tile(n, q) + 0.3 * tile(n, q * 2.3)
        sd = stemd(p + wp.vec3(0.9 * b, 0.9 * (tile(n, q * 0.3 + wp.vec3(0.5, 0.2, 0.0)) - 0.5), 0.0) * s.rs, s)
        d[i, j, k] = wp.clamp((1.0 + 0.7 * (v - 0.5) - sd) * s.rs / (1.5 * s.h), 0.0, 1.0)

# ---------- B and C: matter on the grid that grows with the cloud ----------
@wp.kernel
def first(s: B, e0: wp.array3d(dtype=wp.vec3), g: wp.array3d(dtype=float), d: wp.array3d(dtype=float)):
    i, j, k = wp.tid()
    p = place(float(i), float(j), float(k), s)
    w = tilev(e0, p / (2.0 * s.a))
    g[i, j, k] = wp.clamp((1.0 + 0.04 * w[0] - capd(p, s)) * s.a / (2.0 * s.h), 0.0, 1.0)
    d[i, j, k] = wp.clamp((1.0 + 0.10 * w[1] - stemd(p, s)) * s.rs / (2.0 * s.h), 0.0, 1.0)

@wp.kernel
def carry(s: B, live: int, u: wp.array3d(dtype=wp.vec3), e0: wp.array3d(dtype=wp.vec3), e1: wp.array3d(dtype=wp.vec3), mix: float, rms: float,
          src: wp.array3d(dtype=float), dst: wp.array3d(dtype=float), sign: float):
    i, j, k = wp.tid()
    x = float(i); y = float(j); z = float(k)
    c = wp.vec3(x, y, z)
    for q in range(2):                           # midpoint
        m = c if q == 0 else wp.vec3(x, y, z) + 0.5 * (c - wp.vec3(x, y, z))
        p = place(m[0], m[1], m[2], s)
        v = mean(p, s)
        if live == 1:
            v += sampv(u, m)
        else:
            t = (p - wp.vec3(0.0, 0.0, s.zc)) / (2.0 * s.a)
            v += rms * s.U * (tilev(e0, t) * wp.cos(1.5708 * mix) + tilev(e1, t) * wp.sin(1.5708 * mix))
        c = wp.vec3(x, y, z) - sign * s.dt * grid_u(v, m[2], m[0], m[1], s)
    c = wp.vec3(c[0], c[1], wp.max(c[2], 0.0))
    dst[i, j, k] = samp(src, c)

@wp.kernel
def mend(s: B, src: wp.array3d(dtype=float), fwd: wp.array3d(dtype=float), back: wp.array3d(dtype=float), dst: wp.array3d(dtype=float)):
    """MacCormack, held between the neighbours"""
    i, j, k = wp.tid()
    v = fwd[i, j, k] + 0.5 * (src[i, j, k] - back[i, j, k])
    if i > 0 and j > 0 and k > 0 and i < src.shape[0] - 1 and j < src.shape[1] - 1 and k < src.shape[2] - 1:
        lo = wp.min(wp.min(wp.min(fwd[i - 1, j, k], fwd[i + 1, j, k]), wp.min(fwd[i, j - 1, k], fwd[i, j + 1, k])), wp.min(fwd[i, j, k - 1], wp.min(fwd[i, j, k + 1], fwd[i, j, k])))
        hi = wp.max(wp.max(wp.max(fwd[i - 1, j, k], fwd[i + 1, j, k]), wp.max(fwd[i, j - 1, k], fwd[i, j + 1, k])), wp.max(fwd[i, j, k - 1], wp.max(fwd[i, j, k + 1], fwd[i, j, k])))
        v = wp.clamp(v, lo, hi)
    else:
        v = fwd[i, j, k]                         # unheld at the box's side it grew out of nothing and was carried in
    dst[i, j, k] = wp.clamp(v, 0.0, 1.0)

@wp.kernel
def hold(s: B, front: int, E: float, soft: float, g: wp.array3d(dtype=float), d: wp.array3d(dtype=float), g1: wp.array3d(dtype=float), d1: wp.array3d(dtype=float)):
    """the outline: filled from inside, thinned outside, by rates of the ring's own turning; B: the front grows outwards"""
    i, j, k = wp.tid()
    p = place(float(i), float(j), float(k), s)
    R = capd(p, s); S = stemd(p, s)
    om = 1.5 * s.U / s.b
    a = g[i, j, k]; b = d[i, j, k]
    if front == 1 and i > 0 and j > 0 and k > 0 and i < g.shape[0] - 1 and j < g.shape[1] - 1 and k < g.shape[2] - 1:
        gx = wp.max(wp.max(g[i + 1, j, k], g[i - 1, j, k]) - a, 0.0); gy = wp.max(wp.max(g[i, j + 1, k], g[i, j - 1, k]) - a, 0.0); gz = wp.max(wp.max(g[i, j, k + 1], g[i, j, k - 1]) - a, 0.0)
        sp = E * s.U * wp.clamp((1.0 - R) / soft, -1.0, 1.5)
        if sp > 0.0:
            a += s.dt * sp / s.h * wp.sqrt(gx * gx + gy * gy + gz * gz)
        else:
            lx = wp.max(a - wp.min(g[i + 1, j, k], g[i - 1, j, k]), 0.0); ly = wp.max(a - wp.min(g[i, j + 1, k], g[i, j - 1, k]), 0.0); lz = wp.max(a - wp.min(g[i, j, k + 1], g[i, j, k - 1]), 0.0)
            a += s.dt * sp / s.h * wp.sqrt(lx * lx + ly * ly + lz * lz)
        a += s.dt * 6.0 * a * (1.0 - a) * (a - 0.5)
    fill = 1.0 - wp.smoothstep(0.70, 0.92, R)
    thin = wp.smoothstep(1.0, 1.0 + 2.0 * soft, R)
    if front == 2:
        thin = wp.smoothstep(0.78, 0.85, R)      # cold air drawn into the creases between the parcels
        fill = 1.0 - wp.smoothstep(0.60, 0.80, R)
    if front == 0:
        fill = 1.0 - wp.smoothstep(0.50, 0.75, R)
        thin = wp.smoothstep(1.05, 1.35, R)
    a += (1.0 - wp.exp(-s.dt * om * 3.0 * fill)) * (1.0 - a)
    a *= wp.exp(-s.dt * om * (8.0 if front == 2 else 3.0) * thin)
    sw = 1.3 * s.U / (4.0 * s.rs)
    fs = 1.0 - wp.smoothstep(0.5, 0.8, S)
    ts = wp.smoothstep(0.8, 1.2, S)
    b += (1.0 - wp.exp(-s.dt * sw * 2.0 * fs)) * (1.0 - b)
    b *= wp.exp(-s.dt * sw * 2.0 * ts)
    g1[i, j, k] = wp.clamp(a, 0.0, 1.0)
    d1[i, j, k] = wp.clamp(b, 0.0, 1.0)

@wp.kernel
def move(s: B, e0: wp.array3d(dtype=wp.vec3), e1: wp.array3d(dtype=wp.vec3), mix: float, u: wp.array3d(dtype=wp.vec3), g: wp.array3d(dtype=float), d: wp.array3d(dtype=float), eps: float, o: wp.array3d(dtype=wp.vec3)):
    """the live part of the air: carried by all the flow, drawn out by the mean one, lifted where gas is more or less than the body has"""
    i, j, k = wp.tid()
    m = wp.vec3(float(i), float(j), float(k))
    p = place(m[0], m[1], m[2], s)
    v = mean(p, s) + u[i, j, k]
    c = m - s.dt * grid_u(v, m[2], m[0], m[1], s)
    w = sampv(u, c)
    # -(u'.grad) of the mean flow
    l = wp.length(w)
    if l > 1.0e-3:
        e = s.h * w / l
        w -= s.dt * l * (mean(p + e, s) - mean(p - e, s)) / (2.0 * s.h)
    R = capd(p, s)
    if g[i, j, k] + d[i, j, k] > 0.05:
        t = (p - wp.vec3(0.0, 0.0, s.zc)) / (2.0 * s.a)
        w += s.dt * 1.5 * s.U / s.b * 0.45 * s.U * (tilev(e0, t) * wp.cos(1.5708 * mix) + tilev(e1, t) * wp.sin(1.5708 * mix))
    want = wp.clamp((1.0 - R) / 0.1 + 0.5, 0.0, 1.0)
    w += wp.vec3(0.0, 0.0, s.dt * s.buoy * 1.0 * (g[i, j, k] - want))
    # eddies lost to the grid, given back (vorticity confinement, Steinhoff; Fedkiw 2001)
    if i > 1 and j > 1 and k > 1 and i < u.shape[0] - 2 and j < u.shape[1] - 2 and k < u.shape[2] - 2 and g[i, j, k] + d[i, j, k] > 0.02:
        cu = curl(u, i, j, k)
        gr = wp.vec3(wp.length(curl(u, i + 1, j, k)) - wp.length(curl(u, i - 1, j, k)), wp.length(curl(u, i, j + 1, k)) - wp.length(curl(u, i, j - 1, k)),
                     wp.length(curl(u, i, j, k + 1)) - wp.length(curl(u, i, j, k - 1)))
        q = wp.length(gr)
        if q > 1.0e-6:
            w += s.dt * eps * wp.cross(gr / q, cu) / s.h
    far = wp.smoothstep(1.1, 1.5, wp.min(R, 0.75 * stemd(p, s)))
    o[i, j, k] = w * wp.exp(-s.dt * far * 2.0)

@wp.func
def curl(u: wp.array3d(dtype=wp.vec3), i: int, j: int, k: int):
    x = u[i + 1, j, k] - u[i - 1, j, k]; y = u[i, j + 1, k] - u[i, j - 1, k]; z = u[i, j, k + 1] - u[i, j, k - 1]
    return 0.5 * wp.vec3(y[2] - z[1], z[0] - x[2], x[1] - y[0])      # m/s a cell

@wp.kernel
def dive(u: wp.array3d(dtype=wp.vec3), o: wp.array3d(dtype=float)):
    i, j, k = wp.tid()
    n = u.shape
    o[i, j, k] = 0.5 * (u[wp.min(i + 1, n[0] - 1), j, k][0] - u[wp.max(i - 1, 0), j, k][0] + u[i, wp.min(j + 1, n[1] - 1), k][1] - u[i, wp.max(j - 1, 0), k][1]
                        + u[i, j, wp.min(k + 1, n[2] - 1)][2] - u[i, j, wp.max(k - 1, 0)][2])

@wp.kernel
def jac(p: wp.array3d(dtype=float), b: wp.array3d(dtype=float), w: float, o: wp.array3d(dtype=float)):
    i, j, k = wp.tid()
    n = p.shape
    if i == 0 or j == 0 or k == n[2] - 1 or i == n[0] - 1 or j == n[1] - 1:
        o[i, j, k] = 0.0
        return
    v = (p[i - 1, j, k] + p[i + 1, j, k] + p[i, j - 1, k] + p[i, j + 1, k] + p[i, j, wp.max(k - 1, 0)] + p[i, j, k + 1] - b[i, j, k]) / 6.0
    o[i, j, k] = p[i, j, k] + w * (v - p[i, j, k])

@wp.kernel
def resid(p: wp.array3d(dtype=float), b: wp.array3d(dtype=float), o: wp.array3d(dtype=float)):
    i, j, k = wp.tid()          # coarse cell: mean of the eight residuals x 4 (cells twice as wide)
    n = p.shape
    s = float(0.0)
    for q in range(8):
        x = wp.clamp(2 * i + (q & 1), 1, n[0] - 2); y = wp.clamp(2 * j + ((q >> 1) & 1), 1, n[1] - 2); z = wp.clamp(2 * k + (q >> 2), 0, n[2] - 2)
        s += b[x, y, z] - (p[x - 1, y, z] + p[x + 1, y, z] + p[x, y - 1, z] + p[x, y + 1, z] + p[x, y, wp.max(z - 1, 0)] + p[x, y, z + 1] - 6.0 * p[x, y, z])
    o[i, j, k] = 0.5 * s

@wp.kernel
def addup(c: wp.array3d(dtype=float), p: wp.array3d(dtype=float)):
    i, j, k = wp.tid()
    q = wp.vec3((float(i) - 0.5) * 0.5, (float(j) - 0.5) * 0.5, (float(k) - 0.5) * 0.5)
    q = wp.vec3(wp.clamp(q[0], 0.0, float(c.shape[0]) - 1.01), wp.clamp(q[1], 0.0, float(c.shape[1]) - 1.01), wp.clamp(q[2], 0.0, float(c.shape[2]) - 1.01))
    p[i, j, k] += look.tap(c, q)

@wp.kernel
def push(u: wp.array3d(dtype=wp.vec3), p: wp.array3d(dtype=float)):
    i, j, k = wp.tid()
    n = p.shape
    u[i, j, k] = u[i, j, k] - 0.5 * wp.vec3(p[wp.min(i + 1, n[0] - 1), j, k] - p[wp.max(i - 1, 0), j, k], p[i, wp.min(j + 1, n[1] - 1), k] - p[i, wp.max(j - 1, 0), k],
                                            p[i, j, wp.min(k + 1, n[2] - 1)] - p[i, j, wp.max(k - 1, 0)])

@wp.kernel
def dens(g: wp.array3d(dtype=float), d: wp.array3d(dtype=float), kg: float, kd: float, s: B, og: wp.array3d(dtype=float), od: wp.array3d(dtype=float)):
    i, j, k = wp.tid()
    og[i, j, k] = kg * g[i, j, k]
    f = (float(k) + 0.5) * s.h / s.top
    low = 1.0 - wp.smoothstep(0.03, 0.06, f)
    od[i, j, k] = kd * d[i, j, k] * (1.0 - g[i, j, k] * 0.7)

@wp.kernel
def bend(v: wp.array3d(dtype=float), D: wp.array(dtype=float), h: float, x0: float, o: wp.array3d(dtype=float)):
    i, j, k = wp.tid()
    o[i, j, k] = look.tap(v, wp.vec3(float(i) + x0 - D[k] / h, float(j), float(k)))

class Cloud:
    def __init__(c, mode, seed=1, t0=8.0):
        c.mode, c.t = mode, t0
        z = lambda ty=float, n=(NX, NX, NZ): wp.zeros(n, dtype=ty)
        c.g, c.d, c.g1, c.d1, c.og, c.od = z(), z(), z(), z(), z(), z()
        c.step_no = 0
        c.turned = 0.0; c.rose = 0.0
        c.D = np.zeros(NZ)
        s = state(c.t, .1)
        r = np.random.default_rng(seed)
        if mode in "0AD":
            c.noise = wp.array(lumps(6, seed), dtype=float)
        if mode in "AD":
            N, K = 1100, 320
            x = r.normal(size=(N, 3)); x *= (.845 * r.random(N) ** (1 / 3) / np.linalg.norm(x, axis=1))[:, None]
            q = r.normal(size=(N, 4)); q /= np.linalg.norm(q, axis=1)[:, None]
            c.x, c.q = wp.array(x.astype(np.float32), dtype=wp.vec3), wp.array(q.astype(np.float32), dtype=wp.quat)
            c.v = wp.zeros(N, dtype=wp.vec3); c.r = wp.array(r.uniform(.11, .20, N).astype(np.float32), dtype=float)
            f = r.uniform(0, 2 * np.pi, K); m = np.sqrt(r.random(K)) * .75
            x = np.stack([m * np.cos(f), m * np.sin(f), r.uniform(-.02, .7, K)], 1)
            q = r.normal(size=(K, 4)); q /= np.linalg.norm(q, axis=1)[:, None]
            c.sx, c.sq = wp.array(x.astype(np.float32), dtype=wp.vec3), wp.array(q.astype(np.float32), dtype=wp.quat)
            c.sr = wp.array(r.uniform(.25, .5, K).astype(np.float32), dtype=float)
        if mode in "ABCD":
            c.eclock = 0.0; c.e = [wp.array(eddies(seed + i, 2, 16), dtype=wp.vec3) for i in range(4)]
        if mode in "BCD":
            c.a1, c.a2 = z(), z()
            c.e = [wp.array(eddies(seed + i, 2, 16), dtype=wp.vec3) for i in range(4)]
            wp.launch(first, c.g.shape, [s, c.e[0], c.g, c.d])
            c.u, c.u1 = z(wp.vec3), z(wp.vec3)
        if mode == "C":
            c.p = []; n = (NX, NX, NZ)
            for l in range(4):
                c.p.append((z(float, n), z(float, n), z(float, n))); n = tuple(v // 2 for v in n)
    def pressure(c):
        L = c.p
        wp.launch(dive, c.u.shape, [c.u, L[0][1]])
        for cyc in range(2):
            for l in range(4):
                p, b, t = L[l]
                if l: p.zero_()
                for _ in range(1 if l < 3 else 10):
                    wp.launch(jac, p.shape, [p, b, .85, t]); wp.launch(jac, p.shape, [t, b, .85, p])
                if l < 3: wp.launch(resid, L[l + 1][0].shape, [p, b, L[l + 1][1]])
            for l in (2, 1, 0):
                p, b, t = L[l]
                wp.launch(addup, p.shape, [L[l + 1][0], p])
                wp.launch(jac, p.shape, [p, b, .85, t]); wp.launch(jac, p.shape, [t, b, .85, p])
        wp.launch(push, c.u.shape, [c.u, L[0][0]])
    def adv(c, s, f, mix, e0, e1, rms):
        live = 1 if c.mode == "C" else 0
        wp.launch(carry, f.shape, [s, live, c.u, e0, e1, mix, rms, f, c.a1, 1.0])
        wp.launch(carry, f.shape, [s, live, c.u, e0, e1, mix, rms, c.a1, c.a2, -1.0])
        wp.launch(mend, f.shape, [s, f, c.a1, c.a2, f])
    def step(c, dt, wind=None):
        s = state(c.t, dt); c.s = s; c.step_no += 1
        om = 1.5 * s.U / s.b
        if c.mode in "0A":
            if c.mode == "A": c.eclock += om * dt
            c.turned += om * dt; c.rose += 1.3 * s.U * dt
        if c.mode in "AD":
            wp.launch(ride, len(c.x), [s, c.x, c.q, c.v, c.step_no, c.e[int(c.eclock) % 4], c.e[(int(c.eclock) + 1) % 4], c.eclock % 1, SPIN]); pass
        if c.mode in "BCD":
            c.eclock += om * dt; i = int(c.eclock); mix = c.eclock - i
            e0, e1 = c.e[i % 4], c.e[(i + 1) % 4]
            if c.mode == "C":
                wp.launch(move, c.u.shape, [s, e0, e1, mix, c.u, c.g, c.d, EPS * s.U, c.u1]); c.u, c.u1 = c.u1, c.u
                c.pressure()
            c.adv(s, c.g, mix, e0, e1, .45); c.adv(s, c.d, mix, e0, e1, .45)
            wp.launch(hold, c.g.shape, [s, {"B": 1, "C": 0, "D": 2}[c.mode], .5, .08, c.g, c.d, c.g1, c.d1])
            c.g, c.g1, c.d, c.d1 = c.g1, c.g, c.d1, c.d
            if c.mode == "D":                     # the parcels give their gas to the carried smoke
                K = int(2 * 1.35 * .20 * s.a / s.h) + 2
                wp.launch(put, (len(c.x), K, K, K), [s, c.x, c.q, c.r, c.noise, 0, K, c.g])
        if wind:
            z = (np.arange(NZ) + .5) * s.h; w = wind(z)
            x = np.clip((z - s.zc) / s.b, -1, 1)
            W = np.where(z < s.zc - s.b, 1.0 * s.U * np.clip(z / (.1 * s.top), 0, 1), s.U)          # matter's climb at a height
            grow = z * s.dtop / s.top
            rel = (W - grow) / s.h
            up = np.diff(c.D, prepend=0.0); dn = np.diff(c.D, append=c.D[-1])
            # the cap is one turning body: its wind is mixed over its height within a turn
            cap = z > s.zc - s.b
            wm = w[cap & (z < s.top)].mean(); w = np.where(cap, wm + .3 * (w - wm), w)
            c.D += dt * (w - np.where(rel > 0, rel * up, rel * dn))
        c.t += dt
    def matter(c):
        s = state(c.t, .1)
        if c.mode == "0":
            ph = c.turned / 1.26
            wp.launch(fig, c.g.shape, [s, c.noise, ph - math.floor(ph), 1.26, 0.0, c.rose, c.g, c.d])
        if c.mode == "A":
            wp.launch(core, c.g.shape, [s, c.noise, c.rose, c.g, c.d])
            K = int(2 * 1.35 * .20 * s.a / s.h) + 2
            wp.launch(put, (len(c.x), K, K, K), [s, c.x, c.q, c.r, c.noise, 0, K, c.g])
        # droplets of a cumulus .075 1/m at 22 s, then the same depth across the cap; the stem's depth across 15
        kg = .075 * 519 / s.a; kd = 15 / (2 * s.rs) / 113
        wp.launch(dens, c.g.shape, [c.g, c.d, kg, kd, s, c.og, c.od])
        return s

EPS = .15; SPIN = 1.0
if __name__ == "__main__":
    ap = argparse.ArgumentParser(); ap.add_argument("mode"); ap.add_argument("out"); ap.add_argument("--clip", type=int, default=0); ap.add_argument("--wind", type=int, default=0)
    ap.add_argument("--eps", type=float, default=.15); ap.add_argument("--end", type=float, default=150)
    ap.add_argument("--spin", type=float, default=1); a = ap.parse_args(); EPS = a.eps; SPIN = a.spin
    sys.path.insert(0, "/root/solve")
    import measure
    c = Cloud(a.mode); dt = .1; pics = []; frames = []; cost = []
    wind = (lambda z: 10 + 20 * np.clip(z / 5000, 0, 1)) if a.wind else None
    marks = [150] if a.wind else [14, 22, 60, 150]
    nextf = 14.0
    while c.t < a.end + .05:
        t = round(c.t, 2)
        if t in marks:
            s = c.matter(); og, od = c.og, c.od
            if wind:
                x0 = -c.D[0] / s.h; n = int(NX + c.D.max() / s.h + 20)
                n = n + n % 2
                D = wp.array(c.D.astype(np.float32), dtype=float)
                og, od = (wp.zeros((n, NX, NZ), dtype=float) for _ in range(2))
                wp.launch(bend, og.shape, [c.og, D, s.h, 0.0, og]); wp.launch(bend, od.shape, [c.od, D, s.h, 0.0, od])
                wide = n * s.h
                im = look.draw(og, od, s.h, wide, 1.1 * s.top, 1400)
            else:
                wide = 1.05 * s.top
                im = look.draw(og, od, s.h, wide, 1.08 * s.top, 620)
                G, Dd = og.numpy(), od.numpy()
                m = [measure.outline(G.sum(x) * s.h, Dd.sum(x) * s.h, s.h) for x in (0, 1)]
                print(a.mode, t, " ".join(f"{k}={np.mean([q[k] for q in m]):.2f}" for k in ("top", "cap", "stem", "tall")),
                      f"| stem/cap {np.mean([q['stem']/q['cap'] for q in m]):.3f} top/cap {np.mean([q['top']/q['cap'] for q in m]):.2f} tall/cap {np.mean([q['tall']/q['cap'] for q in m]):.2f}", flush=True)
            pics.append(im)
        if a.clip and t >= nextf - 1e-3 and t <= 40.01 and not wind:
            s = c.matter(); frames.append(look.draw(c.og, c.od, s.h, 1700, 3400, 380)); nextf += 26 / 104
        wp.synchronize(); q = time.perf_counter(); c.step(dt, wind)
        if a.mode in "0A": c.matter()
        wp.synchronize(); cost.append(time.perf_counter() - q)
    print("ms a step", 1000 * np.median(cost[30:]), "p95", 1000 * np.percentile(cost[30:], 95), "device MB", wp.get_device().total_memory / 1e6 - wp.get_device().free_memory / 1e6)
    H = min(p.shape[0] for p in pics)
    Image.fromarray(np.concatenate([p[:H] for p in pics], 1)).save(a.out + ("-wind" if wind else "-sheet") + ".png")
    if frames: np.save(a.out + "-clip.npy", np.stack(frames))
