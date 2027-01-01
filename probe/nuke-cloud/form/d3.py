"""D, second round: the body is made only of lumps that ride a known flow and read the outside air; they give gas, heat and dust to carried smoke."""
import math, sys, time, argparse
import numpy as np, warp as wp
sys.path.insert(0, "/root/solve")
import look, form, measure
from form import tile, tilev, lumps, eddies
from PIL import Image
wp.set_module_options({"enable_backward": False})
NX, NZ = 256, 240
STEM = .15
HX = (NX - 1) / 2
ROLL = 2.5 * math.sqrt(70 * 15 ** .4 / 9.81)             # s, the ball's roll-up (the mod's law)
sm = lambda a, b, x: (lambda q: q * q * (3 - 2 * q))(min(1, max(0, (x - a) / (b - a))))

def given(t):
    """top, half width, half height, stem radius: film marks, measured clouds, the mod's rise; at 2 s the law's ball, 207 m"""
    top = form.rise(t)
    w = math.exp(np.interp(math.log(max(t, 1e-3)), np.r_[math.log(2), form.T_], np.r_[math.log(414), form.W_]))
    a = w / 2
    b = a * float(np.interp(t, [4, 14, 22], [1, .72, .80]))
    rs = (107. if t <= 14 else max(104., .09 * w) if t > 22 else float(np.interp(t, [14, 22], [107, 104])))
    return np.array([top, a, b, top - 1.2 * b, rs, max(top, 1600.) * 1.14])

def core_k(t):
    f = lambda q: 288 + 7412 * (q / .16) ** -.35
    return f(t) if t < ROLL else 288 + (f(ROLL) - 288) * (t / ROLL) ** -.27

def uneven(seed, n=150, M=96):
    from scipy.spatial import cKDTree
    p = np.random.default_rng(seed).random((n, 3))
    q = np.stack(np.meshgrid(*[(np.arange(M) + .5) / M] * 3, indexing="ij"), -1).reshape(-1, 3)
    d, _ = cKDTree(p, boxsize=1.0).query(q)
    return np.clip(1 - (d / (.9 * n ** (-1 / 3))) ** 2, 0, 1).reshape(M, M, M).astype(np.float32)

@wp.struct
class S:
    a: float; b: float; zc: float; rs: float; top: float
    da: float; db: float; U: float; grow: float; h: float; dt: float; om: float; W: float; late: float; mix: float; roll: float
    shed: float; wake: float
    wind: int; w0: float; w5: float; vort: wp.vec3; vmax: float; rc: float; hv: float; wm: float; drift: float

def state(t, dt, o):
    p, q = given(t), given(t + .25); d = (q - p) / .25
    s = S()
    s.top, s.a, s.b, s.zc, s.rs = [float(v) for v in p[:5]]
    s.da, s.db, s.U = float(d[1]), float(d[2]), float(d[3])
    s.grow = float(max(0., (given(t + .05)[5] - p[5]) / .05) / p[5]); s.h = float(p[5] / NZ); s.dt = dt
    r = sm(.25 * ROLL, ROLL, t); s.roll = r
    s.om = 1.5 * s.U / s.b * (.3 + .7 * r)               # the ring's turning sets in as the ball rolls up
    s.W = s.U * (1.3 - .4 * sm(22, 60, t))
    s.late = sm(30, 80, t)          # the draught has weakened, the eddies it left have not: the stem loosens
    s.shed = o.shed * (1 - r); s.wake = .5
    s.wind = 1 if o.wind else 0; s.w0, s.w5 = o.wind
    s.vort = wp.vec3(*[float(v) for v in o.path(t)]) if o.tornado else wp.vec3(0., 0., 0.)
    s.vmax = o.vmax if o.tornado else 0.; s.rc = 60.; s.hv = 1300.
    s.wm = 0.; s.drift = 0.
    return s

@wp.func
def outside(p: wp.vec3, s: S):
    """the air of the world at a place, m/s: wind by height, a tornado (Rankine, with its inflow and draught)"""
    v = wp.vec3(0.0, 0.0, 0.0)
    if s.wind == 1:
        v = wp.vec3(s.w0 + (s.w5 - s.w0) * wp.clamp(p[2] / 5000.0, 0.0, 1.0), 0.0, 0.0)
    if s.vmax > 0.0:
        x = p[0] - s.vort[0]; y = p[1] - s.vort[1]
        r = wp.sqrt(x * x + y * y) + 1.0
        f = wp.min(r / s.rc, s.rc / r) * (1.0 - wp.smoothstep(0.7 * s.hv, s.hv, p[2]))
        low = 1.0 - wp.smoothstep(0.1 * s.hv, 0.4 * s.hv, p[2])
        v += s.vmax * f * wp.vec3(-y / r - 0.4 * low * x / r, x / r - 0.4 * low * y / r, 0.0)
        v += wp.vec3(0.0, 0.0, 0.4 * s.vmax * wp.exp(-r * r / (2.0 * s.rc * s.rc)) * (1.0 - wp.smoothstep(0.7 * s.hv, s.hv, p[2])))
    return v

@wp.func
def air(p: wp.vec3, s: S):
    """the known flow of the cloud itself"""
    x = p[0] / s.a; y = p[1] / s.a; z = (p[2] - s.zc) / s.b
    r2 = x * x + y * y; R2 = r2 + z * z
    u = wp.vec3(0.0, 0.0, 0.0)
    if R2 < 1.0:
        u = wp.vec3(s.om * z * x * s.a, s.om * z * y * s.a, s.U + s.om * s.b * (1.0 - 2.0 * r2 - z * z)) + wp.vec3(s.da * x, s.da * y, s.db * z)
    else:
        R = wp.sqrt(R2)
        q = 0.5 * s.U / (R2 * R)
        u = wp.vec3(3.0 * q * z * x / R2, 3.0 * q * z * y / R2, q * (3.0 * z * z / R2 - 1.0)) + wp.vec3(s.da * x, s.da * y, s.db * z) / (R2 * R)
    c = s.zc - 0.5 * s.b
    e = 20.0
    g0 = wp.smoothstep(0.0, 300.0, p[2]) * (1.0 - wp.smoothstep(c - 0.4 * s.b, c + 0.4 * s.b, p[2]))
    g1 = wp.smoothstep(0.0, 300.0, p[2] + e) * (1.0 - wp.smoothstep(c - 0.4 * s.b, c + 0.4 * s.b, p[2] + e))
    dg = (g1 - g0) / e
    # the stem's draught, and round it the wide wake that a risen body drags behind itself
    for q in range(2):
        rr = s.rs * 1.5 if q == 0 else 0.55 * s.a
        W = s.W - s.wake * s.U if q == 0 else s.wake * s.U
        k = (p[0] * p[0] + p[1] * p[1]) / (rr * rr)
        f = (1.0 - wp.exp(-k)) / wp.max(k, 1.0e-4)
        u += wp.vec3(-0.5 * p[0] * W * dg * f, -0.5 * p[1] * W * dg * f, W * g0 * wp.exp(-k))
    return u

@wp.func
def capr(p: wp.vec3, s: S):
    z = (p[2] - s.zc) / s.b
    return wp.sqrt((p[0] * p[0] + p[1] * p[1]) / (s.a * s.a) + z * z)

@wp.func
def stir(p: wp.vec3, s: S, e0: wp.array3d(dtype=wp.vec3), e1: wp.array3d(dtype=wp.vec3)):
    """eddies as wide and as quick as what makes them: the ring's in the cap, the stem's in the stem"""
    c0 = wp.cos(1.5708 * s.mix); c1 = wp.sin(1.5708 * s.mix)
    t = (p - wp.vec3(0.0, 0.0, s.zc)) / (2.0 * s.a)
    cap = 0.45 * s.U * (0.3 + 0.7 * s.roll) * (tilev(e0, t) * c0 + tilev(e1, t) * c1)
    q = (p - wp.vec3(0.0, 0.0, s.zc)) / (6.0 * s.rs)
    stem = STEM * (1.0 + 1.5 * s.late) * s.W * (tilev(e1, q) * c0 + tilev(e0, q) * c1)
    k = wp.smoothstep(-1.3, -0.8, (p[2] - s.zc) / s.b)
    k = wp.max(k, wp.smoothstep(1.5, 2.5, wp.sqrt(p[0] * p[0] + p[1] * p[1]) / s.rs) * wp.smoothstep(100.0, 400.0, p[2]))
    return stem * (1.0 - k) + cap * k

# ---------- lumps: where they are; `at`, `rad`, `lng` are what is put on the grid ----------
@wp.kernel
def ride(s: S, x: wp.array(dtype=wp.vec3), rel: wp.array(dtype=float), rot: wp.array(dtype=wp.quat), q: wp.array(dtype=float), off: wp.array(dtype=wp.vec3), D: wp.array(dtype=float),
         e0: wp.array3d(dtype=wp.vec3), e1: wp.array3d(dtype=wp.vec3), at: wp.array(dtype=wp.vec3), rad: wp.array(dtype=float), left: wp.array(dtype=float), deep: wp.array(dtype=float), n: int, give: wp.array(dtype=float), fresh: wp.array(dtype=float), Dz: wp.array(dtype=float), Dt: wp.array(dtype=float)):
    i = wp.tid()
    st = wp.rand_init(n, i)
    if left[i] > 0.0:
        # it did not go round with the ring: it has cooled, rises with the air of the wake alone, widens as it takes that in, thins
        left[i] = left[i] + s.dt
        p = at[i]
        k = wp.clamp(int(p[2] / s.h), 0, D.shape[0] - 1)
        v = air(p, s)
        if capr(p, s) < 1.0:
            v = wp.vec3(0.0, 0.0, 0.0)
        # without the heat it lags behind the cap: .28 of the cap's speed on film, 14 to 22 s; then the air stops it
        v = wp.vec3(0.5 * v[0], 0.5 * v[1], 0.72 * s.U * wp.exp(-left[i] / 60.0)) + 0.6 * stir(p, s, e0, e1)
        v += outside(p + wp.vec3(D[k], 0.0, 0.0), s) - wp.vec3(Dt[k] + v[2] * Dz[k], 0.0, 0.0)
        at[i] = p + s.dt * v
        rad[i] = wp.min(rad[i] + s.dt * 0.12 * wp.abs(s.U - v[2]), 1.55 * rel[i] * s.a)
        give[i] = wp.exp(-left[i] / 70.0)
        if left[i] > 200.0:                       # gone; its like is made anew deep within the cap
            left[i] = 0.0
            give[i] = 0.0
            rad[i] = 0.0
            x[i] = wp.vec3(wp.randn(st), wp.randn(st), wp.randn(st)) * 0.2
            off[i] = wp.vec3(0.0, 0.0, 0.0)
        return
    c = x[i]
    if c[2] < -0.2 and wp.length(c) > 0.7 * (1.0 - rel[i] * deep[i]) and wp.randf(st) < s.dt * s.om * s.shed:
        left[i] = 0.01
        give[i] = 1.0
        return
    r2 = c[0] * c[0] + c[1] * c[1]
    u = s.om * wp.vec3(c[2] * c[0], c[2] * c[1], 1.0 - 2.0 * r2 - c[2] * c[2])
    p = wp.vec3(c[0] * s.a, c[1] * s.a, s.zc + c[2] * s.b)
    e = stir(p, s, e0, e1)
    c = c + s.dt * (u + wp.vec3(e[0] / s.a, e[1] / s.a, e[2] / s.b))
    R = wp.length(c)
    lim = 1.0 - rel[i] * deep[i]
    if R > lim:                                  # drawn back at the ring's own rate, not stopped: so the outline is uneven
        c -= c / R * (R - lim) * (1.0 - wp.exp(-s.dt * 5.0 * s.om))
    x[i] = c
    r = wp.sqrt(r2)
    if r > 1.0e-3:
        rot[i] = wp.normalize(wp.mul(wp.quat_from_axis_angle(wp.vec3(-c[1] / r, c[0] / r, 0.0), 2.5 * s.om * r * s.dt), rot[i]))
    fresh[i] = fresh[i] + (1.0 - wp.exp(-s.dt * s.om * 3.0 * (1.0 - wp.smoothstep(0.45, 0.65, R)))) * (1.0 - fresh[i])
    fresh[i] = fresh[i] * wp.exp(-s.dt * s.om * 0.2 * wp.smoothstep(0.6, 0.8, R))
    # heat: inside it is the core's, at the edge it goes with the air taken in
    edge = wp.smoothstep(0.6, 0.95, R + 0.4 * rel[i])
    q[i] = q[i] + (1.0 - wp.exp(-s.dt * s.om * 2.0 * (1.0 - edge))) * (1.0 - q[i])
    q[i] = q[i] * wp.exp(-s.dt * s.om * 0.35 * (1.0 + 0.6 * c[2]) * edge * (0.25 + s.roll))
    # the world's air: what differs from the way of the frame moves the lump; the ring draws it back
    p = wp.vec3(c[0] * s.a, c[1] * s.a, s.zc + c[2] * s.b)
    k = wp.clamp(int(p[2] / s.h), 0, D.shape[0] - 1)
    w = outside(p + off[i] + wp.vec3(D[k], 0.0, 0.0), s) - wp.vec3(s.wm, 0.0, 0.0)
    off[i] = (off[i] + s.dt * w) * wp.exp(-s.dt * s.om)
    at[i] = p + off[i]
    rad[i] = rel[i] * s.a

@wp.kernel
def hang(per: int, sink: float, own: wp.array(dtype=wp.vec3), axis: wp.array(dtype=wp.vec3), share: wp.array(dtype=float), clock: float,
         pat: wp.array(dtype=wp.vec3), prad: wp.array(dtype=float), prot: wp.array(dtype=wp.quat), pq: wp.array(dtype=float), pleft: wp.array(dtype=float), pgive: wp.array(dtype=float), pfresh: wp.array(dtype=float),
         at: wp.array(dtype=wp.vec3), rad: wp.array(dtype=float), rot: wp.array(dtype=wp.quat), q: wp.array(dtype=float), left: wp.array(dtype=float), give: wp.array(dtype=float), fresh: wp.array(dtype=float)):
    """small lumps sit on a larger one, are carried and turned by it, and roll over it by themselves the quicker the smaller they are"""
    i = wp.tid()
    p = i / per
    rot[i] = wp.mul(prot[p], wp.quat_from_axis_angle(axis[i], clock))
    at[i] = pat[p] + wp.quat_rotate(rot[i], own[i]) * prad[p] * sink
    rad[i] = prad[p] * share[i]
    q[i] = pq[p]
    left[i] = pleft[p]
    give[i] = pgive[p]
    fresh[i] = pfresh[p]

@wp.kernel
def climb(s: S, x: wp.array(dtype=wp.vec3), rel: wp.array(dtype=float), rot: wp.array(dtype=wp.quat), sway: wp.array(dtype=wp.vec3), fresh: wp.array(dtype=float), off: wp.array(dtype=wp.vec3), D: wp.array(dtype=float),
          Dz: wp.array(dtype=float), Dt: wp.array(dtype=float), e0: wp.array3d(dtype=wp.vec3), e1: wp.array3d(dtype=wp.vec3), at: wp.array(dtype=wp.vec3), rad: wp.array(dtype=float), seed: int):
    """stem lumps: x is place over the stem's radius, and height in metres (below 0: not yet up)"""
    i = wp.tid()
    c = x[i]
    w = s.W * (0.25 + 0.75 * wp.smoothstep(0.0, 300.0, c[2]))
    z = c[2] + s.dt * w
    if z > s.zc - 0.45 * s.b:
        st = wp.rand_init(seed, i)
        f = 6.2832 * wp.randf(st); m = (1.0 - 0.7 * rel[i]) * wp.sqrt(wp.randf(st))
        c = wp.vec3(m * wp.cos(f), m * wp.sin(f), 0.0)
        z = -60.0 * wp.randf(st)
        sway[i] = wp.vec3(0.0, 0.0, 0.0)
        fresh[i] = 1.0
        off[i] = wp.vec3(0.0, 0.0, 0.0)
    x[i] = wp.vec3(c[0], c[1], z)
    wide = s.rs * (1.0 + 0.30 * wp.exp(-wp.max(z, 0.0) / 90.0) + 0.25 * wp.smoothstep(0.35, 0.62, z / s.top))
    p = wp.vec3(c[0] * wide, c[1] * wide, z)
    if z > 0.0:
        fresh[i] = fresh[i] * wp.exp(-s.dt / wp.max(14.0, (0.5 - 0.2 * s.late) * 6.0 * s.rs / (0.15 * s.W)))
        e = stir(p + sway[i], s, e0, e1)
        sway[i] = (sway[i] + s.dt * e) * wp.exp(-s.dt * s.W / (6.0 * s.rs))
        k = wp.clamp(int(p[2] / s.h), 0, D.shape[0] - 1)
        v = outside(p + off[i] + wp.vec3(D[k], 0.0, 0.0), s)
        off[i] = off[i] + s.dt * (v - wp.vec3(Dt[k] + w * Dz[k], 0.0, 0.0))        # nothing draws it back
    at[i] = p + sway[i] + off[i]
    rad[i] = rel[i] * s.rs if z > -rel[i] * s.rs else 0.0

@wp.kernel
def heave(s: S, t: float, x: wp.array(dtype=wp.vec3), size: wp.array(dtype=float), D: wp.array(dtype=float), at: wp.array(dtype=wp.vec3), rad: wp.array(dtype=float)):
    """dust that the wave lifted: grows as turbulent mounds do, with the root of time, and goes with the air along the ground"""
    i = wp.tid()
    c = x[i]
    r = wp.sqrt(c[0] * c[0] + c[1] * c[1])
    age = t - r / 380.0
    if age > 0.0:
        u = 0.15 * air(wp.vec3(c[0], c[1], 0.5 * size[i]), s) + outside(wp.vec3(c[0] + D[0], c[1], 20.0), s) - wp.vec3(s.drift, 0.0, 0.0)
        c += s.dt * wp.vec3(u[0], u[1], 0.0)
        x[i] = c
    g = size[i] * wp.sqrt(wp.clamp(age / 12.0, 0.0, 4.0))
    fade = wp.exp(-wp.max(0.0, t - 40.0) / 60.0)
    far = wp.pow(wp.max(1.0, t / 22.0), 0.2)
    at[i] = wp.vec3(c[0] * far, c[1] * far, 0.35 * g)
    rad[i] = g * fade if age > 0.0 else 0.0

@wp.kernel
def put(s: S, left: wp.array(dtype=float), side: int, give: wp.array(dtype=float), fresh: wp.array(dtype=float), first: int, K: int, x: wp.array(dtype=wp.vec3), rad: wp.array(dtype=float), lng: wp.array(dtype=float), rot: wp.array(dtype=wp.quat), heat: wp.array(dtype=float),
        n: wp.array3d(dtype=float), own: float, o: wp.array3d(dtype=float), oq: wp.array3d(dtype=float)):
    q0, a, b, c = wp.tid()
    q = first + q0
    r = rad[q]
    if r < 0.5 * s.h:
        return
    if left.shape[0] > 1 and (left[q] > 0.0) != (side == 1):
        return
    at = x[q]
    i = int(wp.floor(at[0] / s.h + HX)) + a - K / 2
    j = int(wp.floor(at[1] / s.h + HX)) + b - K / 2
    k = int(wp.floor(at[2] / s.h - 0.5)) + c - K / 2
    if i < 0 or j < 0 or k < 0 or i >= o.shape[0] or j >= o.shape[1] or k >= o.shape[2]:
        return
    e = (wp.vec3((float(i) - HX) * s.h, (float(j) - HX) * s.h, (float(k) + 0.5) * s.h) - at) / r
    if wp.length(e) > 1.35 * wp.max(1.0, lng[q]):
        return
    l = wp.quat_rotate_inv(rot[q], e)
    l = wp.vec3(l[0], l[1], l[2] / lng[q])
    d = wp.length(l)
    if d > 1.35:
        return
    t = l * 0.24 + wp.vec3(0.137, 0.291, 0.533) * (float(q) + own)
    w = 0.6 * tile(n, t) + 0.4 * tile(n, t * 2.3)
    m = wp.clamp((1.0 + 0.6 * (w - 0.5) - d) * r / (1.5 * s.h), 0.0, 1.0)
    if side == 1:
        m *= give[q]
    if own == 9000.0:
        m = 0.30 * wp.clamp((1.0 + 0.8 * (w - 0.5) - d) * 3.0, 0.0, 1.0)     # the wave's dust: thin, without an edge
    elif side == 0 and fresh.shape[0] > 1:
        m *= wp.smoothstep(0.15, 0.6, fresh[q])
    if m > 0.0:
        wp.atomic_max(o, i, j, k, m)
        if oq.shape[0] > 1:
            wp.atomic_max(oq, i, j, k, m * heat[q])

# ---------- carried smoke ----------
@wp.func
def whole(c: wp.vec3, s: S, D: wp.array(dtype=float), Dz: wp.array(dtype=float), Dt: wp.array(dtype=float), e0: wp.array3d(dtype=wp.vec3), e1: wp.array3d(dtype=wp.vec3)):
    """all the air at a grid place, cells a second in the box that grows and leans with the cloud"""
    p = wp.vec3((c[0] - HX) * s.h, (c[1] - HX) * s.h, (c[2] + 0.5) * s.h)
    v = air(p, s) + stir(p, s, e0, e1)
    k = wp.clamp(int(c[2]), 0, D.shape[0] - 1)
    v += outside(p + wp.vec3(D[k], 0.0, 0.0), s)
    v -= wp.vec3(Dt[k] + v[2] * Dz[k], 0.0, 0.0)
    return wp.vec3(v[0] / s.h - (c[0] - HX) * s.grow, v[1] / s.h - (c[1] - HX) * s.grow, v[2] / s.h - (c[2] + 0.5) * s.grow)

@wp.kernel
def paths(s: S, D: wp.array(dtype=float), Dz: wp.array(dtype=float), Dt: wp.array(dtype=float), e0: wp.array3d(dtype=wp.vec3), e1: wp.array3d(dtype=wp.vec3), o: wp.array3d(dtype=wp.vec3)):
    i, j, k = wp.tid()
    o[i, j, k] = s.dt * whole(wp.vec3(float(i), float(j), float(k)), s, D, Dz, Dt, e0, e1)

@wp.kernel
def carry(v: wp.array3d(dtype=wp.vec3), src: wp.array3d(dtype=wp.vec4), sign: float, dst: wp.array3d(dtype=wp.vec4)):
    i, j, k = wp.tid()
    c = wp.vec3(float(i), float(j), float(k))
    m = c - 0.5 * sign * v[i, j, k]
    m = wp.vec3(wp.clamp(m[0], 0.0, float(v.shape[0]) - 1.01), wp.clamp(m[1], 0.0, float(v.shape[1]) - 1.01), wp.clamp(m[2], 0.0, float(v.shape[2]) - 1.01))
    c = c - sign * form.sampv(v, m)
    c = wp.vec3(c[0], c[1], wp.max(c[2], 0.0))
    a = int(wp.floor(c[0])); b = int(wp.floor(c[1])); d = int(wp.floor(c[2]))
    if a < 0 or b < 0 or a + 1 >= src.shape[0] or b + 1 >= src.shape[1] or d + 1 >= src.shape[2]:
        dst[i, j, k] = wp.vec4(0.0, 0.0, 0.0, 0.0)
        return
    x = c[0] - float(a); y = c[1] - float(b); z = c[2] - float(d)
    dst[i, j, k] = ((src[a, b, d] * (1.0 - z) + src[a, b, d + 1] * z) * (1.0 - y) + (src[a, b + 1, d] * (1.0 - z) + src[a, b + 1, d + 1] * z) * y) * (1.0 - x) + (
        (src[a + 1, b, d] * (1.0 - z) + src[a + 1, b, d + 1] * z) * (1.0 - y) + (src[a + 1, b + 1, d] * (1.0 - z) + src[a + 1, b + 1, d + 1] * z) * y) * x

@wp.kernel
def settle(s: S, src: wp.array3d(dtype=wp.vec4), fwd: wp.array3d(dtype=wp.vec4), back: wp.array3d(dtype=wp.vec4), P: wp.array3d(dtype=float), Q: wp.array3d(dtype=float), E: wp.array3d(dtype=float), L: wp.array3d(dtype=float),
           dst: wp.array3d(dtype=wp.vec4)):
    """MacCormack held by its neighbours; then lumps give, air drawn in takes. Channels: gas, heat x gas, shed gas, dust"""
    i, j, k = wp.tid()
    f = fwd[i, j, k]
    v = f
    if i > 0 and j > 0 and k > 0 and i < src.shape[0] - 1 and j < src.shape[1] - 1 and k < src.shape[2] - 1:
        lo = wp.min(wp.min(wp.min(fwd[i - 1, j, k], fwd[i + 1, j, k]), wp.min(fwd[i, j - 1, k], fwd[i, j + 1, k])), wp.min(f, wp.min(fwd[i, j, k - 1], fwd[i, j, k + 1])))
        hi = wp.max(wp.max(wp.max(fwd[i - 1, j, k], fwd[i + 1, j, k]), wp.max(fwd[i, j - 1, k], fwd[i, j + 1, k])), wp.max(f, wp.max(fwd[i, j, k - 1], fwd[i, j, k + 1])))
        v = wp.min(wp.max(f + 0.5 * (src[i, j, k] - back[i, j, k]), lo), hi)
    p = wp.vec3((float(i) - HX) * s.h, (float(j) - HX) * s.h, (float(k) + 0.5) * s.h)
    z = (p[2] - s.zc) / s.b
    R = wp.sqrt((p[0] * p[0] + p[1] * p[1]) / (s.a * s.a) + z * z)
    r = s.om * (10.0 + 20.0 * wp.smoothstep(0.92, 1.08, R)) * (0.1 + 0.9 * s.roll)
    lost = v[0] * (1.0 - wp.exp(-s.dt * r * (1.0 - P[i, j, k])))
    g = v[0] - lost
    hq = v[1] * (g / wp.max(v[0], 1.0e-6)) * wp.exp(-s.dt * s.om * 0.8)
    # what comes off the cap's underside before the ring has closed is not taken round again: it stays behind, cooled
    rear = 1.0 - wp.smoothstep(-0.55, -0.15, z)
    w = wp.max((v[2] + s.shed * rear * lost) * wp.exp(-s.dt / 40.0), L[i, j, k])
    w *= wp.exp(-s.dt * 0.25 * (1.0 - L[i, j, k]))
    S1 = wp.sqrt(p[0] * p[0] + p[1] * p[1]) / s.rs
    d = v[3] * wp.exp(-s.dt * 2.0 * s.om * (1.0 - wp.smoothstep(1.1, 1.4, R)) * wp.smoothstep(1.0, 1.5, S1)) * wp.exp(-s.dt * s.W / (6.0 * s.rs) * (0.15 + (4.0 - 2.5 * s.late) * wp.smoothstep(1.0, 1.5, S1)) * (1.0 - E[i, j, k]))
    dst[i, j, k] = wp.vec4(wp.max(g, P[i, j, k]), wp.max(hq, Q[i, j, k]), wp.min(w, 1.0), wp.max(d, E[i, j, k]))

@wp.kernel
def fields(s: S, m: wp.array3d(dtype=wp.vec4), kg: float, kw: float, kd: float, og: wp.array3d(dtype=float), od: wp.array3d(dtype=float), v: wp.array3d(dtype=float), th: wp.array3d(dtype=float)):
    i, j, k = wp.tid()
    q = m[i, j, k]
    og[i, j, k] = kg * q[0] + kw * q[2] * (1.0 - q[0])
    od[i, j, k] = kd * q[3] * (1.0 - 0.7 * q[0])
    v[i, j, k] = s.h * (og[i, j, k] + 113.0 * od[i, j, k])
    th[i, j, k] = wp.min(1.0, q[1] / wp.max(q[0], 0.02))

@wp.func
def glow(T: float):
    """a black body's light over that of a white wall at noon (sun 5800 K, 46 000 times a white wall), at 610, 550, 465 nm"""
    T1 = wp.max(T, 300.0)
    a = 46000.0 * (wp.exp(23587.0 / 5800.0) - 1.0) / (wp.exp(23587.0 / T1) - 1.0)
    b = 46000.0 * (wp.exp(26160.0 / 5800.0) - 1.0) / (wp.exp(26160.0 / T1) - 1.0)
    c = 46000.0 * (wp.exp(30942.0 / 5800.0) - 1.0) / (wp.exp(30942.0 / T1) - 1.0)
    return wp.vec3(a, b, c)

@wp.kernel
def view(v: wp.array3d(dtype=float), dust: wp.array3d(dtype=float), th: wp.array3d(dtype=float), sun: wp.array3d(dtype=float), sky: wp.array3d(dtype=float), lit: wp.array3d(dtype=float), L: wp.vec3, T0: float, h: float, px: float, left: float, under: int,
         D: wp.array(dtype=float), img: wp.array2d(dtype=wp.vec3)):
    """look.py's picture, with the gas's own glow and the cloud leaned by D"""
    r, c = wp.tid()
    hi = img.shape[0]
    if r >= hi - under:
        img[r, c] = wp.vec3(0.42, 0.39, 0.33)
        return
    z = (float(hi - under - r) - 0.5) * px / h - 0.5
    k0 = wp.clamp(int(z), 0, D.shape[0] - 2)
    f = wp.clamp(z - float(k0), 0.0, 1.0)
    x = (left + (float(c) + 0.5) * px - D[k0] * (1.0 - f) - D[k0 + 1] * f) / h + 0.5 * float(v.shape[0]) - 0.5
    T = float(1.0)
    col = wp.vec3(0.0, 0.0, 0.0)
    for y in range(2 * v.shape[1]):
        p = wp.vec3(x, 0.5 * float(y), wp.max(z, 0.0))
        e = 0.5 * look.tap(v, p)
        if e > 1.0e-5:
            a = 1.0 - wp.exp(-e)
            m = wp.clamp(0.5 * h * 113.0 * look.tap(dust, p) / e, 0.0, 1.0)
            body = wp.vec3(0.95, 0.93, 0.90) * (1.0 - m) + wp.vec3(0.74, 0.66, 0.57) * m
            s = look.tap(sun, p); k = look.tap(sky, p)
            l = wp.vec3(1.0, 0.95, 0.85) * (0.85 * wp.exp(-s) + 0.25 * wp.exp(-0.12 * s)) + wp.vec3(0.40, 0.47, 0.66) * (0.35 + 0.65 * wp.exp(-0.25 * k))
            g = glow(288.0 + (T0 - 288.0) * look.tap(th, p)) * (1.0 - m)
            col += T * a * (wp.cw_mul(l + L * look.tap(lit, p), body) + g)
            T *= 1.0 - a
            if T < 0.004:
                break
    q = wp.clamp(float(hi - r) / float(hi), 0.0, 1.0)
    img[r, c] = col + T * (wp.vec3(0.80, 0.86, 0.88) * (1.0 - q) + wp.vec3(0.50, 0.66, 0.84) * q)

@wp.kernel
def skin(s: S, v: wp.array3d(dtype=float), th: wp.array3d(dtype=float), T0: float, o: wp.array(dtype=wp.vec4)):
    i, j, k = wp.tid()
    p = wp.vec3((float(i) - HX) * s.h, (float(j) - HX) * s.h, (float(k) + 0.5) * s.h)
    # where a look from below and outside goes half deep into the gas
    R = capr(p, s)
    if R > 0.85 and R < 1.0 and p[2] < s.zc + 0.3 * s.b and v[i, j, k] > 0.2:
        g = glow(288.0 + (T0 - 288.0) * th[i, j, k])
        wp.atomic_add(o, 0, wp.vec4(g[0], g[1], g[2], 1.0))

@wp.kernel
def firelit(s: S, v: wp.array3d(dtype=float), o: wp.array3d(dtype=float)):
    i, j, k = wp.tid()
    o[i, j, k] = 0.0
    if v[i, j, k] < 1.0e-4:
        return
    p = wp.vec3((float(i) - HX) * s.h, (float(j) - HX) * s.h, (float(k) + 0.5) * s.h)
    near = wp.smoothstep(1.0, 1.35, capr(p, s))     # the cap itself is the lamp, it is not lit by itself
    if near <= 0.0:
        return
    c = wp.vec3(0.0, 0.0, s.zc) - p
    d = wp.length(c)
    n = c / d
    t = float(0.0)
    q = p
    for m in range(24):
        q = q + n * s.h * 1.5
        if capr(q, s) < 1.0:
            break
        t += 1.5 * look.tap(v, wp.vec3(q[0] / s.h + HX, q[1] / s.h + HX, q[2] / s.h - 0.5))
    o[i, j, k] = near * s.a * s.a / (d * d) * (0.75 * wp.exp(-t) + 0.25 * wp.exp(-0.12 * t))

class Cloud:
    def __init__(c, seed, o, t0=1.0):
        c.o, c.t, c.n, c.fresh = o, t0 - 1 / 24, 0, True
        r = np.random.default_rng(seed)
        f32 = lambda v, ty=float: wp.array(np.asarray(v, np.float32), dtype=ty)
        quat = lambda n: (lambda q: q / np.linalg.norm(q, axis=1)[:, None])(r.normal(size=(n, 4)))
        c.noise = f32(uneven(seed))
        c.e = [f32(eddies(100 * seed + i, 1, 16), wp.vec3) for i in range(4)]
        z = lambda ty: wp.zeros((NX, NX, NZ), dtype=ty)
        c.m, c.m1, c.m2 = z(wp.vec4), z(wp.vec4), z(wp.vec4); c.v = z(wp.vec3)
        c.P, c.Q, c.E, c.L, c.og, c.od, c.tau, c.th = [z(float) for _ in range(8)]
        c.no1 = wp.zeros(1, dtype=float); c.none = wp.zeros((1, 1, 1), dtype=float)
        c.D = np.zeros(NZ); c.clock = 0.
        # cap lumps: as many per octave as cover one and the same area, from .08 to .40 of the cap's radius
        N = 60; c.rel = np.sort(r.uniform(.26, .48, N))
        x = r.normal(size=(N, 3)); x *= ((1 - c.rel) * r.random(N) ** (1 / 3) / np.linalg.norm(x, axis=1))[:, None]
        c.cap = dict(x=f32(x, wp.vec3), rel=f32(c.rel), rot=f32(quat(N), wp.quat), q=f32(np.ones(N)), off=wp.zeros(N, dtype=wp.vec3), at=wp.zeros(N, dtype=wp.vec3), rad=wp.zeros(N, dtype=float), left=wp.zeros(N, dtype=float), give=wp.zeros(N, dtype=float), fresh=f32(np.ones(N)), deep=f32(r.uniform(.85, 1.25, N)), lng=f32(np.ones(N)))
        c.kids = []; n = N
        for per in (14, 7):                       # a chain of sizes: each step .42 of the one before
            n *= per; d = r.normal(size=(n, 3)); d /= np.linalg.norm(d, axis=1)[:, None]; w = r.normal(size=(n, 3)); w /= np.linalg.norm(w, axis=1)[:, None]
            z1 = lambda ty=float: wp.zeros(n, dtype=ty)
            c.kids.append(dict(per=per, own=f32(d, wp.vec3), axis=f32(w, wp.vec3), share=f32(r.uniform(.28, .56, n)), at=z1(wp.vec3), rad=z1(), rot=z1(wp.quat), q=z1(), left=z1(), give=z1(), fresh=z1(), lng=f32(np.ones(n))))
        c.kids[0]["np"] = np.full(N * 14, .42 * .56); c.kids[1]["np"] = np.full(n, .42 * .56 ** 2)
        K = 900; f = r.uniform(0, 2 * np.pi, K); m = np.sqrt(r.random(K)); u = np.sort(r.random(K))
        sr = .22 / np.sqrt(1 - u * (1 - (.22 / .6) ** 2))
        m = m * (1 - .7 * sr)
        tilt = np.stack([r.normal(0, .12, K), r.normal(0, .12, K), r.uniform(-1, 1, K), np.ones(K)], 1); tilt /= np.linalg.norm(tilt, axis=1)[:, None]
        # the column leaves the ground from the first second on, evenly: 1500 m of it are waiting below
        c.stem = dict(x=f32(np.stack([m * np.cos(f), m * np.sin(f), -r.random(K) * 1100 + 60], 1), wp.vec3), rel=f32(sr), rot=f32(tilt, wp.quat), q=wp.zeros(K, dtype=float), sway=wp.zeros(K, dtype=wp.vec3), fresh=f32(np.ones(K)),
                      off=wp.zeros(K, dtype=wp.vec3), at=wp.zeros(K, dtype=wp.vec3), rad=wp.zeros(K, dtype=float), lng=f32(r.uniform(1.6, 3.2, K)))
        G = 700; f = r.uniform(0, 2 * np.pi, G); m = 930 * np.sqrt(r.uniform(.06, 1, G)); u = np.sort(r.random(G))
        gr = 22 / np.sqrt(1 - u * (1 - (22 / 95) ** 2)); m = m * (1 - gr / 1000)
        c.foot = dict(x=f32(np.stack([m * np.cos(f), m * np.sin(f), 0 * m], 1), wp.vec3), rel=f32(gr), rot=f32(np.stack([r.normal(0, .2, G), r.normal(0, .2, G), 0 * gr, np.ones(G)], 1) / np.sqrt(1.08), wp.quat), q=wp.zeros(G, dtype=float), at=wp.zeros(G, dtype=wp.vec3),
                      rad=wp.zeros(G, dtype=float), lng=f32(r.uniform(.7, 1.1, G)))
    def give(c, s, L, hi, own, o, oq, side=0):
        """lumps by size, each size in a box of its own"""
        rel = L["rel"].numpy() if "np" not in L else L["np"]; L["np"] = rel
        reach = 1.35 * hi
        edges = [0, len(rel) * 6 // 10, len(rel) * 9 // 10, len(rel)]
        for a, b in zip(edges[:-1], edges[1:]):
            K = int(2 * reach * rel[b - 1] / s.h) + 2
            wp.launch(put, (b - a, K, K, K), [s, L.get("left", c.no1), side, L.get("give", c.no1), L.get("fresh", c.no1), a, K, L["at"], L["rad"], L["lng"], L["rot"], L["q"], c.noise, own, o, oq])
    def step(c, dt):
        o = c.o; s = state(c.t, dt, o); c.n += 1
        c.clock += s.om * dt; i = int(c.clock); s.mix = c.clock - i
        e0, e1 = c.e[i % 4], c.e[(i + 1) % 4]
        Dz = np.zeros(NZ); Dt = np.zeros(NZ)
        if o.wind:                                       # the axis: where the wind has taken what now stands at a height
            z = (np.arange(NZ) + .5) * s.h; w = s.w0 + (s.w5 - s.w0) * np.clip(z / 5000, 0, 1)
            cap = (z > s.zc - s.b) & (z < s.top); above = z > s.zc - s.b
            s.wm = float(w[cap].mean()); w = np.where(above, s.wm, w)
            W = np.where(above, s.U, s.W * np.clip(.25 + .75 * z / 300, 0, 1))
            rel = (W - z * s.grow) / s.h
            new = c.D; n = max(1, math.ceil(float(np.abs(rel).max()) * dt / .8))       # less than a cell a step, or the axis blows up
            for _ in range(n): new = new + dt / n * (w - np.where(rel > 0, rel * np.diff(new, prepend=0.), rel * np.diff(new, append=new[-1])))
            Dz = np.gradient(c.D) / s.h; Dt = np.where(above, s.wm - s.U * Dz, w - W * Dz)
            c.D = new; s.drift = float(Dt[0])
        D, Dz, Dt = [wp.array(v.astype(np.float32), dtype=float) for v in (c.D, Dz, Dt)]
        C, T, F = c.cap, c.stem, c.foot
        wp.launch(ride, len(c.rel), [s, C["x"], C["rel"], C["rot"], C["q"], C["off"], D, e0, e1, C["at"], C["rad"], C["left"], C["deep"], c.n, C["give"], C["fresh"], Dz, Dt])
        wp.launch(climb, T["x"].shape, [s, T["x"], T["rel"], T["rot"], T["sway"], T["fresh"], T["off"], D, Dz, Dt, e0, e1, T["at"], T["rad"], c.n])
        wp.launch(heave, F["x"].shape, [s, c.t, F["x"], F["rel"], D, F["at"], F["rad"]])
        for v in (c.P, c.Q, c.E, c.L): v.zero_()
        c.give(s, C, s.a, 0., c.P, c.Q)
        up = C
        for l, Kd in enumerate(c.kids):
            wp.launch(hang, Kd["at"].shape, [Kd["per"], .88, Kd["own"], Kd["axis"], Kd["share"], c.clock * .5 * (l + 1), up["at"], up["rad"], up["rot"], up["q"], up["left"], up["give"], up["fresh"],
                                             Kd["at"], Kd["rad"], Kd["rot"], Kd["q"], Kd["left"], Kd["give"], Kd["fresh"]])
            c.give(s, Kd, s.a, 11. * (l + 1), c.P, c.Q)
            if c.t < 190: c.give(s, Kd, 1.6 * s.a, 11. * (l + 1), c.L, c.none, 1)
            up = Kd
        if c.t < 190: c.give(s, C, 1.6 * s.a, 0., c.L, c.none, 1)
        c.give(s, T, s.rs * 3.2, 7000., c.E, c.none)
        if c.t < 200: c.give(s, F, 2.0, 9000., c.E, c.none)
        if c.fresh:
            c.fresh = False
            wp.launch(settle, c.m.shape, [s, c.m, c.m, c.m, c.P, c.Q, c.E, c.L, c.m1])
        else:
            wp.launch(paths, c.m.shape, [s, D, Dz, Dt, e0, e1, c.v])
            wp.launch(carry, c.m.shape, [c.v, c.m, 1., c.m2]); wp.launch(carry, c.m.shape, [c.v, c.m2, -1., c.P2 if hasattr(c, "P2") else c.__dict__.setdefault("P2", wp.zeros_like(c.m))])
            wp.launch(settle, c.m.shape, [s, c.m, c.m2, c.P2, c.P, c.Q, c.E, c.L, c.m1])
        c.m, c.m1 = c.m1, c.m
        c.t += dt; c.s = s
    def picture(c, left, wide, tall, size, under=0):
        s = state(c.t, .1, c.o)
        kg = .075 * 519 / s.a; kd = 40 / (2 * s.rs) / 113
        wp.launch(fields, c.m.shape, [s, c.m, kg, .35 * kg, kd, c.og, c.od, c.tau, c.th])
        sun, sky = wp.zeros_like(c.tau), wp.zeros_like(c.tau)
        d = np.array([.72, -.35, .60]); d /= np.linalg.norm(d)
        wp.launch(look.shade, sun.shape, [c.tau, wp.vec3(*d), 110, sun]); wp.launch(look.shade, sky.shape, [c.tau, wp.vec3(0., 0., 1.), 40, sky])
        acc = wp.zeros(1, dtype=wp.vec4); wp.launch(skin, c.tau.shape, [s, c.tau, c.th, core_k(c.t), acc]); q = acc.numpy()[0]; L = q[:3] / max(1., q[3])
        lit = wp.zeros_like(c.tau); wp.launch(firelit, c.tau.shape, [s, c.tau, lit])
        px = wide / size; img = wp.zeros((int(round(tall / px)) // 2 * 2, size), dtype=wp.vec3)
        wp.launch(view, img.shape, [c.tau, c.od, c.th, sun, sky, lit, wp.vec3(*[float(v) for v in L]), core_k(c.t), s.h, px, left, under, wp.array(c.D.astype(np.float32), dtype=float), img])
        return (np.clip(img.numpy(), 0, 1) ** (1 / 1.25) * 255).astype(np.uint8)

if __name__ == "__main__":
    a = argparse.ArgumentParser()
    a.add_argument("out"); a.add_argument("--seed", type=int, default=1); a.add_argument("--end", type=float, default=150); a.add_argument("--clip", default=""); a.add_argument("--frame", default="-1050,2100,2900")
    a.add_argument("--wind", type=lambda v: [float(q) for q in v.split(",")], default=[2., 5.]); a.add_argument("--tornado", type=int, default=0); a.add_argument("--vmax", type=float, default=90); a.add_argument("--shed", type=float, default=.45); a.add_argument("--marks", default="3,6,10,14,22,60,150")
    a.add_argument("--sps", type=float, default=24); a.add_argument("--show", default=""); a.add_argument("--size", type=int, default=520)
    o = a.parse_args()
    o.path = lambda t: (-450 + 30 * (t - 14), -20., 0.)
    c = Cloud(o.seed, o); c.step(1 / 24); c.n = 0; marks = [float(v) for v in o.marks.split(",") if v]; pics, cost = [], []
    pipe = None; na = nb = 0
    if o.show:
        import os; os.makedirs(o.show, exist_ok=True)
    if o.clip:
        import subprocess, imageio_ffmpeg
        c0, c1 = [float(v) for v in o.clip.split(",")]; L, Wd, Ta = [float(v) for v in o.frame.split(",")]
    fr = 0
    while c.t < o.end + .03:
        if marks and c.t >= marks[0] - 1e-3:
            t = marks.pop(0); w = max(1900., 1.08 * form.rise(t) * .88); x = float(np.interp(.5 * form.rise(t), (np.arange(NZ) + .5) * given(t)[5] / NZ, c.D))
            wd = w * (1.9 if o.wind[1] > 15 else 1); im = c.picture(x - wd / 2, wd, w * 1.15, int(420 * wd / w)); pics.append(im)
            G, Q = c.og.numpy(), c.od.numpy(); h = given(t)[5] / NZ
            # leaned clouds are not measured
            m = [measure.outline(G.sum(x) * h, Q.sum(x) * h, h) for x in (0, 1)]
            if None not in m: print(f"seed {o.seed} {t:5.0f} s " + " ".join(f"{k} {np.mean([q[k] for q in m]):.0f}" for k in ("top", "cap", "stem", "tall")) + f" | stem/cap {np.mean([q['stem']/q['cap'] for q in m]):.3f} top/cap {np.mean([q['top']/q['cap'] for q in m]):.2f} tall/cap {np.mean([q['tall']/q['cap'] for q in m]):.2f}", flush=True)
        if o.clip and c0 - 1e-3 <= c.t <= c1:
            im = c.picture(L, Wd, Ta, o.size)
            if pipe is None: pipe = subprocess.Popen([imageio_ffmpeg.get_ffmpeg_exe(), "-y", "-loglevel", "error", "-f", "rawvideo", "-pix_fmt", "rgb24", "-s", f"{im.shape[1]}x{im.shape[0]}", "-r", str(o.sps), "-i", "-", "-pix_fmt", "yuv420p", "-crf", "17", o.out + ".mp4"], stdin=subprocess.PIPE)
            pipe.stdin.write(im.tobytes()); fr += 1
        if o.show:
            if c.t < 29.99 and c.n % 2 == 0 and na < 348: Image.fromarray(c.picture(-1680., 3360., 5040., 480, 20)).save(f"{o.show}/a-{na:04d}.png", compress_level=1); na += 1
            elif c.t > 29.99 and (c.n - 696) % 5 == 0 and nb < 240: Image.fromarray(c.picture(-2880., 5760., 8640., 480, 20)).save(f"{o.show}/b-{nb:04d}.png", compress_level=1); nb += 1
        dt = 1 / o.sps if c.t < 29.99 or (o.clip and c.t < c1) else .1
        wp.synchronize(); q = time.perf_counter(); c.step(dt); wp.synchronize(); cost.append(time.perf_counter() - q)
    if pipe: pipe.stdin.close(); pipe.wait()
    print(f"ms a step {1000*np.median(cost[30:]):.1f} p95 {1000*np.percentile(cost[30:],95):.1f}; frames {fr}; MB on the card {(wp.get_device().total_memory-wp.get_device().free_memory)/1e6:.0f}")
    if pics:
        H = min(p.shape[0] for p in pics); Image.fromarray(np.concatenate([p[-H:] for p in pics], 1)).save(o.out + "-sheet.png")
