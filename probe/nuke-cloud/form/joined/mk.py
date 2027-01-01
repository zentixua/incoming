# builds j.py out of d3.py: given motion, light and picture stay; lumps of cap and stem go, smoke is carried by the flow and its eddies
d=open('../d3/d3.py').read()
def cut(a,b):
    global d
    i=d.index(a); j=d.index(b,i); d=d[:i]+d[j:]
def r(a,b,n=1):
    global d
    assert d.count(a)==n,(d.count(a),a)
    d=d.replace(a,b)
r('"""D, second round: the body is made only of lumps that ride a known flow and read the outside air; they give gas, heat and dust to carried smoke."""','"""Joined: the known flow (ring, rise, draught, wind) and eddies of five sizes carry the smoke; no lumps in the cap or the stem. Made by mk.py from d3.py."""')
r('import math, sys, time, argparse','import math, os, sys, time, argparse')
r('NX, NZ = 256, 240','NZ = int(os.environ.get("RES", 384)) // 24 * 24; NX = NZ * 7 // 8 // 16 * 16; B = 8; TIGHT = float(os.environ.get("TIGHT", 1.1)); APART = float(os.environ.get("APART", .8))')
r("max(top, 1600.) * 1.14","max(top * 1.14, 2100.)"); r("* 1.14","* 1.14",d.count("* 1.14"))
r("s.om = 1.5 * s.U","s.om = o.ring * 1.5 * s.U")
r("wp.cw_mul(l + L","wp.cw_mul(0.72 * l + L")
r("    if own == 9000.0:","    if own == 5000.0:\n        m = wp.clamp((TIGHT + 0.5 * (w - 0.5) - d) / 0.6, 0.0, 1.0)     # soft: the heart feeds, the rind belongs to the eddies\n    elif own == 9000.0:")
r("(t - 40.0) / 60.0" if "(t - 40.0) / 60.0" in d else "t - 40.0) / 60.0","t - 40.0) / 200.0" if "(t - 40.0) / 60.0" not in d else "(t - 40.0) / 200.0")
# ---- lumps out
cut("# ---------- lumps: where they are","@wp.kernel\ndef heave(")
cut("@wp.func\ndef stir(","@wp.kernel\ndef heave(")
cut("# ---------- carried smoke ----------","@wp.kernel\ndef fields(")
i=d.index("@wp.kernel\ndef fields("); j=d.index("@wp.func\ndef glow(",i)
d=d[:i]+'''# ---------- carried smoke, only in the blocks of 8 cells where there is some ----------
L8 = wp.types.vector(length=10, dtype=wp.float32)
@wp.struct
class Ed:
    tile: wp.array3d(dtype=wp.vec3); x: wp.array4d(dtype=wp.vec3); off: wp.array(dtype=wp.vec3); w: L8; big: float; cap: float; stem: float; crisp: float; edge: float; feed: float; cool: float; zs: float; clock: float; lumps: float; out: float

@wp.func
def main_air(c: wp.vec3, s: S, D: wp.array(dtype=float), Dz: wp.array(dtype=float), Dt: wp.array(dtype=float), e: wp.vec3):
    """all the air at a grid place with the eddies' e m/s, cells a second in the box that grows and leans with the cloud"""
    p = wp.vec3((c[0] - HX) * s.h, (c[1] - HX) * s.h, (c[2] + 0.5) * s.h)
    v = air(p, s) + e
    k = wp.clamp(int(c[2]), 0, D.shape[0] - 1)
    v += outside(p + wp.vec3(D[k], 0.0, 0.0), s)
    v -= wp.vec3(Dt[k] + v[2] * Dz[k], 0.0, 0.0)
    return wp.vec3(v[0] / s.h - (c[0] - HX) * s.grow, v[1] / s.h - (c[1] - HX) * s.grow, v[2] / s.h - (c[2] + 0.5) * s.grow)

@wp.func
def at4(x: wp.array4d(dtype=wp.vec3), q: int, c: wp.vec3):
    """eddies' drift, kept on every eighth cell"""
    a = wp.clamp((c[0] - 3.5) / 8.0, 0.0, float(x.shape[1]) - 1.001); b = wp.clamp((c[1] - 3.5) / 8.0, 0.0, float(x.shape[2]) - 1.001); d = wp.clamp((c[2] - 3.5) / 8.0, 0.0, float(x.shape[3]) - 1.001)
    i = int(a); j = int(b); k = int(d); a -= float(i); b -= float(j); d -= float(k)
    return ((x[q, i, j, k] * (1.0 - d) + x[q, i, j, k + 1] * d) * (1.0 - b) + (x[q, i, j + 1, k] * (1.0 - d) + x[q, i, j + 1, k + 1] * d) * b) * (1.0 - a) + (
        (x[q, i + 1, j, k] * (1.0 - d) + x[q, i + 1, j, k + 1] * d) * (1.0 - b) + (x[q, i + 1, j + 1, k] * (1.0 - d) + x[q, i + 1, j + 1, k + 1] * d) * b) * a

@wp.kernel
def ridex(s: S, D: wp.array(dtype=float), Dz: wp.array(dtype=float), Dt: wp.array(dtype=float), x: wp.array4d(dtype=wp.vec3), born: L8, o: wp.array4d(dtype=wp.vec3)):
    """where each eddy pattern came from: it rides the known flow from its birth on"""
    q, i, j, k = wp.tid()
    if born[q] > 0.0:
        o[q, i, j, k] = wp.vec3(0.0, 0.0, 0.0)
        return
    c = wp.vec3(float(i), float(j), float(k)) * 8.0 + wp.vec3(3.5, 3.5, 3.5)
    v = main_air(c, s, D, Dz, Dt, wp.vec3(0.0, 0.0, 0.0)) * s.dt
    o[q, i, j, k] = at4(x, q, c - v) - v

@wp.func
def stir(c: wp.vec3, s: S, e: Ed):
    """eddies of five sizes, each half of the one before, as quick as Kolmogorov's l^(1/3); the largest belongs to what makes it: the cap's ring, the stem's draught"""
    p = wp.vec3((c[0] - HX) * s.h, (c[1] - HX) * s.h, (c[2] + 0.5) * s.h)
    R = capr(p, s); z = (p[2] - s.zc) / s.b
    r2 = (p[0] * p[0] + p[1] * p[1]) / (s.rs * s.rs)
    # the wake under the cap is as restless as the cap
    wake = 1.0 - wp.smoothstep(-0.6, 0.2, z)
    ca = e.cap * s.U * (1.0 - wp.smoothstep(0.9 + 0.3 * wake, e.edge + 0.8 * wake, R))
    st = e.stem * (1.0 + 0.7 * s.late) * s.W * wp.exp(-r2 / 9.0) * (1.0 - wp.smoothstep(-1.1, -0.7, z)) * wp.smoothstep(0.0, 200.0, p[2])
    u = wp.vec3(0.0, 0.0, 0.0)
    if ca + st < 0.2:
        return u
    wide = 2.5 * s.rs / s.h                                  # the stem has no eddies wider than itself
    for m in range(5):
        l = e.big * wp.pow(0.5, float(m))
        if l < 4.0:                                          # smaller the grid does not hold
            break
        g = ca + st * wp.pow(e.big / wide, 0.3333) * (1.0 - wp.smoothstep(wide, 1.6 * wide, l))
        g *= wp.pow(l / e.big, 0.3333)
        for t in range(2):
            q = 2 * m + t
            u += tilev(e.tile, (c + at4(e.x, q, c)) * (7.5 / (64.0 * l)) + e.off[q]) * (g * e.w[q])
    return u

@wp.kernel
def ride(s: S, e: Ed, x: wp.array(dtype=wp.vec3), rel: wp.array(dtype=float), deep: wp.array(dtype=float), rot: wp.array(dtype=wp.quat), q: wp.array(dtype=float), at: wp.array(dtype=wp.vec3), rad: wp.array(dtype=float)):
    """the hot parcels: they go round with the ring and are pushed by its eddies"""
    i = wp.tid()
    c = x[i]
    r2 = c[0] * c[0] + c[1] * c[1]
    u = s.om * wp.vec3(c[2] * c[0], c[2] * c[1], 1.0 - 2.0 * r2 - c[2] * c[2])
    w = stir(wp.vec3(c[0] * s.a / s.h + HX, c[1] * s.a / s.h + HX, (s.zc + c[2] * s.b) / s.h - 0.5), s, e)
    # two parcels do not fill one place: each makes room at the ring's own rate
    for m in range(x.shape[0]):
        if m != i:
            d = c - x[m]; l = wp.length(d); need = APART * (rel[i] + rel[m])
            if l < need and l > 1.0e-3: u += d / l * (need - l) * s.om
    c = c + s.dt * (u + 0.6 * wp.vec3(w[0] / s.a, w[1] / s.a, w[2] / s.b))
    R = wp.length(c); lim = 1.0 - rel[i] * deep[i]
    if R > lim: c -= c / R * (R - lim) * (1.0 - wp.exp(-s.dt * 5.0 * s.om))
    x[i] = c
    r = wp.sqrt(r2)
    if r > 1.0e-3: rot[i] = wp.normalize(wp.mul(wp.quat_from_axis_angle(wp.vec3(-c[1] / r, c[0] / r, 0.0), 2.5 * s.om * r * s.dt), rot[i]))
    edge = wp.smoothstep(0.6, 0.95, R + 0.4 * rel[i])
    q[i] = q[i] + (1.0 - wp.exp(-s.dt * s.om * 2.0 * (1.0 - edge))) * (1.0 - q[i])
    q[i] = q[i] * wp.exp(-s.dt * s.om * e.cool * (1.0 + 0.6 * c[2]) * edge * (0.25 + s.roll))
    at[i] = wp.vec3(c[0] * s.a, c[1] * s.a, s.zc + c[2] * s.b)
    rad[i] = rel[i] * s.a

@wp.kernel
def paths(on: wp.array(dtype=wp.vec3i), s: S, D: wp.array(dtype=float), Dz: wp.array(dtype=float), Dt: wp.array(dtype=float), e: Ed, o: wp.array3d(dtype=wp.vec3)):
    b, a = wp.tid(); i = on[b][0] * B + a / 64; j = on[b][1] * B + (a / 8) % 8; k = on[b][2] * B + a % 8
    c = wp.vec3(float(i), float(j), float(k))
    o[i, j, k] = s.dt * main_air(c, s, D, Dz, Dt, stir(c, s, e))

@wp.func
def tap4(f: wp.array3d(dtype=wp.vec4), c: wp.vec3):
    c = wp.vec3(c[0], c[1], wp.max(c[2], 0.0))
    a = int(wp.floor(c[0])); b = int(wp.floor(c[1])); d = int(wp.floor(c[2]))
    if a < 0 or b < 0 or a + 1 >= f.shape[0] or b + 1 >= f.shape[1] or d + 1 >= f.shape[2]:
        return wp.vec4(0.0, 0.0, 0.0, 0.0)
    x = c[0] - float(a); y = c[1] - float(b); z = c[2] - float(d)
    return ((f[a, b, d] * (1.0 - z) + f[a, b, d + 1] * z) * (1.0 - y) + (f[a, b + 1, d] * (1.0 - z) + f[a, b + 1, d + 1] * z) * y) * (1.0 - x) + (
        (f[a + 1, b, d] * (1.0 - z) + f[a + 1, b, d + 1] * z) * (1.0 - y) + (f[a + 1, b + 1, d] * (1.0 - z) + f[a + 1, b + 1, d + 1] * z) * y) * x

@wp.kernel
def carry(on: wp.array(dtype=wp.vec3i), v: wp.array3d(dtype=wp.vec3), src: wp.array3d(dtype=wp.vec4), sign: float, dst: wp.array3d(dtype=wp.vec4)):
    b, a = wp.tid(); i = on[b][0] * B + a / 64; j = on[b][1] * B + (a / 8) % 8; k = on[b][2] * B + a % 8
    c = wp.vec3(float(i), float(j), float(k))
    dst[i, j, k] = tap4(src, c - sign * form.sampv(v, c - 0.5 * sign * v[i, j, k]))

@wp.kernel
def settle(on: wp.array(dtype=wp.vec3i), s: S, e: Ed, P: wp.array3d(dtype=float), Q: wp.array3d(dtype=float), nz: wp.array3d(dtype=float), v: wp.array3d(dtype=wp.vec3), src: wp.array3d(dtype=wp.vec4), fwd: wp.array3d(dtype=wp.vec4), back: wp.array3d(dtype=wp.vec4), dst: wp.array3d(dtype=wp.vec4), top: wp.array3d(dtype=float)):
    """MacCormack held by what stood about the place it came from; then the sources and losses. Channels: gas, heat x gas, -, dust"""
    b, a = wp.tid(); i = on[b][0] * B + a / 64; j = on[b][1] * B + (a / 8) % 8; k = on[b][2] * B + a % 8
    c = wp.vec3(float(i), float(j), float(k)); f = fwd[i, j, k]; q = f
    o = c - form.sampv(v, c - 0.5 * v[i, j, k]); o = wp.vec3(o[0], o[1], wp.max(o[2], 0.0))
    x = int(wp.floor(o[0])); y = int(wp.floor(o[1])); z = int(wp.floor(o[2]))
    if x >= 0 and y >= 0 and x + 1 < src.shape[0] and y + 1 < src.shape[1] and z + 1 < src.shape[2]:
        lo = src[x, y, z]; hi = lo
        for m in range(1, 8):
            t = src[x + (m & 1), y + ((m >> 1) & 1), z + (m >> 2)]; lo = wp.min(lo, t); hi = wp.max(hi, t)
        q = wp.min(wp.max(f + 0.5 * (src[i, j, k] - back[i, j, k]), lo), hi)
        # thin smoke is mixed by what is smaller than a cell: there the soft first step stands, so it fades and does not crumble
        w = wp.smoothstep(0.0, 0.12, f[0]); q = wp.vec4(f[0] + w * (q[0] - f[0]), f[1] + w * (q[1] - f[1]), 0.0, f[3] + wp.smoothstep(0.1, 0.6, f[3]) * (q[3] - f[3]))
    p = wp.vec3((c[0] - HX) * s.h, (c[1] - HX) * s.h, (c[2] + 0.5) * s.h)
    R = capr(p, s); zn = (p[2] - s.zc) / s.b
    g = q[0]; ht = q[1]; du = q[3]
    # the ring's heart is fed by what the cloud has not mixed yet
    if e.lumps > 0.0:
        w = (1.0 - wp.exp(-s.dt * e.lumps * s.om)) * wp.smoothstep(0.6, 1.0, P[i, j, k])
        g += w * (1.0 - g); ht += w * (Q[i, j, k] / wp.max(P[i, j, k], 0.01) - ht)
        g0 = wp.exp(-s.dt * e.lumps * s.om * (0.1 + 0.9 * s.roll) * (1.0 - wp.smoothstep(0.0, 0.4, P[i, j, k])) * wp.smoothstep(0.5, 0.8, R)); g *= g0; ht *= g0
    else:
        w = (1.0 - wp.exp(-s.dt * e.feed * s.om)) * (1.0 - wp.smoothstep(0.45, 0.7, R))
        g += w * (1.0 - g); ht += w * (1.0 - ht)
    g0 = wp.exp(-s.dt * s.om * e.out * wp.smoothstep(1.1, 1.5, R)); g *= g0; ht *= g0
    du *= wp.exp(-s.dt * s.W / (6.0 * s.rs) * wp.smoothstep(1.2, 3.0, wp.sqrt(p[0] * p[0] + p[1] * p[1]) / s.rs))
    # fresh air cools it from the top and the outside; drops dry up where little is left of them
    ht *= wp.exp(-s.dt * s.om * e.cool * wp.smoothstep(0.5, 0.95, R) * (1.0 + 0.6 * zn) * (0.25 + s.roll))
    ht *= wp.exp(-s.dt * s.om * 2.0 * wp.smoothstep(1.0, 1.2, R))
    dry = wp.exp(-s.dt * e.crisp * (1.0 - wp.smoothstep(0.0, 0.2, g)))
    g *= dry; ht *= dry
    # dust: the air that the draught takes from near the ground is full of it; in the cap it is mixed away
    du *= wp.exp(-s.dt * (e.crisp * (1.0 - wp.smoothstep(0.0, 0.2, du)) + 1.5 * s.om * (1.0 - wp.smoothstep(0.85, 1.15, R))))
    u = p / (5.0 * s.rs) + wp.vec3(0.0, 0.0, -e.clock)
    deep = e.zs * 2.2 * (0.6 * tile(nz, u) + 0.4 * tile(nz, u * 2.3)) * (1.0 - wp.smoothstep(1.5, 3.0, wp.sqrt(p[0] * p[0] + p[1] * p[1]) / s.rs))
    du = wp.max(du, wp.clamp((deep - p[2]) / (2.0 * s.h) + 0.5, 0.0, 1.0))
    if g < 0.003: g = 0.0
    if du < 0.003: du = 0.0
    dst[i, j, k] = wp.vec4(g, wp.min(ht, g), 0.0, du)
    if g + du > 0.0:
        top[on[b][0], on[b][1], on[b][2]] = 1.0

@wp.kernel
def wipe(on: wp.array(dtype=wp.vec3i), f: wp.array3d(dtype=wp.vec4)):
    b, a = wp.tid()
    f[on[b][0] * B + a / 64, on[b][1] * B + (a / 8) % 8, on[b][2] * B + a % 8] = wp.vec4(0.0, 0.0, 0.0, 0.0)

@wp.kernel
def find(t: wp.array3d(dtype=float), src: wp.array(dtype=wp.vec3i), zs: int, rs: float, n: wp.array(dtype=int)):
    """blocks with smoke and their neighbours"""
    i, j, k = wp.tid()
    y = float(0.0)
    for a in range(-1, 2):
        for b in range(-1, 2):
            for c in range(-1, 2):
                if i + a >= 0 and j + b >= 0 and k + c >= 0 and i + a < t.shape[0] and j + b < t.shape[1] and k + c < t.shape[2]:
                    y = wp.max(y, t[i + a, j + b, k + c])
    if k <= zs:
        x = float(i) * 8.0 + 3.5 - HX; z = float(j) * 8.0 + 3.5 - HX
        if x * x + z * z < rs * rs: y = 1.0
    if y > 0.0:
        src[wp.atomic_add(n, 0, 1)] = wp.vec3i(i, j, k)

@wp.kernel
def first(s: S, nz: wp.array3d(dtype=float), dst: wp.array3d(dtype=wp.vec4), t: wp.array3d(dtype=float)):
    i, j, k = wp.tid()
    p = wp.vec3((float(i) - HX) * s.h, (float(j) - HX) * s.h, (float(k) + 0.5) * s.h)
    u = p / (1.4 * s.a)
    R = capr(p, s) * (1.0 + 0.25 * (0.6 * tile(nz, u) + 0.4 * tile(nz, u * 2.3) - 0.4))
    g = wp.clamp((1.0 - R) * s.a / (2.0 * s.h), 0.0, 1.0)
    dst[i, j, k] = wp.vec4(g, g, 0.0, 0.0)
    if g > 0.0: t[i / 8, j / 8, k / 8] = 1.0

@wp.kernel
def fields(s: S, m: wp.array3d(dtype=wp.vec4), E: wp.array3d(dtype=float), kg: float, kd: float, og: wp.array3d(dtype=float), od: wp.array3d(dtype=float), v: wp.array3d(dtype=float), th: wp.array3d(dtype=float)):
    i, j, k = wp.tid()
    q = m[i, j, k]; d = q[3]
    if k < E.shape[2]: d = wp.max(d, E[i, j, k])
    og[i, j, k] = kg * q[0]
    od[i, j, k] = kd * d * (1.0 - 0.7 * q[0])
    v[i, j, k] = s.h * (og[i, j, k] + 113.0 * od[i, j, k])
    th[i, j, k] = wp.min(1.0, q[1] / wp.max(q[0], 0.02)) * wp.smoothstep(0.0, 0.6, q[0])

'''+d[j:]
# ---- the class
i=d.index("class Cloud:"); j=d.index("    def picture(",i)
old=d[i:j]; gv=old[old.index("    def give("):old.index("    def step(")]; ax=old[old.index("        Dz = np.zeros(NZ); Dt"):old.index("        D, Dz, Dt = [wp.array")]; ft=old[old.index("        G = 700;"):old.index("    def give(")]
d=d[:i]+'''def waves(seed, n=64):
    """swirls of 5 to 10 tile cells: one octave"""
    r = np.random.default_rng(seed); k = np.fft.fftfreq(n) * n; K = np.stack(np.meshgrid(k, k, k, indexing="ij")); m = np.sqrt((K ** 2).sum(0)); band = (m > n / 10.5) & (m < n / 5.25)
    a = np.stack([np.fft.fftn(r.standard_normal((n, n, n))) for _ in range(3)]) * band; w = np.cross(K, a, axis=0) * 1j; v = np.real(np.fft.ifftn(w, axes=(1, 2, 3)))
    return np.moveaxis(v / np.sqrt((v ** 2).sum(0).mean()), 0, -1).astype(np.float32)

class Cloud:
    def __init__(c, seed, o, t0=1.0):
        c.o, c.t, c.n = o, t0, 0
        r = np.random.default_rng(seed); c.r = np.random.default_rng(seed + 100)
        f32 = lambda v, ty=float: wp.array(np.asarray(v, np.float32), dtype=ty)
        c.noise = f32(uneven(seed)); c.tile = f32(waves(5), wp.vec3)
        z = lambda ty: wp.zeros((NX, NX, NZ), dtype=ty)
        c.m, c.m1, c.f, c.k = [z(wp.vec4) for _ in range(4)]; c.v = z(wp.vec3); c.E = wp.zeros((NX, NX, NZ // 6), dtype=float)
        c.T = wp.zeros((NX // 8, NX // 8, NZ // 8), dtype=float); c.cnt = wp.zeros(1, dtype=int); nb = NX * NX * NZ // 512
        c.on = [wp.zeros(nb, dtype=wp.vec3i) for _ in range(2)]; c.lm = c.lm1 = None; c.cells = []
        c.X = [wp.zeros((10, NX // 8, NX // 8, NZ // 8), dtype=wp.vec3) for _ in range(2)]; c.off = c.r.random((10, 3)); c.ph = np.array([0., .5] * 5)
        c.og, c.od, c.tau, c.th = [z(float) for _ in range(4)]
        c.no1 = wp.zeros(1, dtype=float); c.none = wp.zeros((1, 1, 1), dtype=float); c.D = np.zeros(NZ)
        quat = lambda n: (lambda q: q / np.linalg.norm(q, axis=1)[:, None])(r.normal(size=(n, 4)))
        N = int(o.n); c.rel = np.sort(r.uniform(o.r0, o.r1, N))
        x = r.normal(size=(N, 3)); x *= ((1 - c.rel) * r.random(N) ** (1 / 3) / np.linalg.norm(x, axis=1))[:, None]
        c.cap = dict(x=f32(x, wp.vec3), rel=f32(c.rel), rot=f32(quat(N), wp.quat), q=f32(np.ones(N)), at=wp.zeros(N, dtype=wp.vec3), rad=wp.zeros(N, dtype=float), deep=f32(r.uniform(.85, 1.25, N)), lng=f32(np.ones(N)))
        c.P, c.Q = [z(float) if o.lumps else c.none for _ in range(2)]
'''+ft+'''        c.s = state(c.t, 1 / 12, o); wp.launch(first, c.m.shape, [c.s, c.noise, c.m, c.T])
'''+gv+'''    def source(c, s):
        o_ = c.o
        """how deep the layer is that the draught takes up whole: its flow is that through the stem's own circle higher up"""
        k = lambda R, rr: 1 - math.exp(-(R / rr) ** 2)
        A = [((s.W - s.wake * s.U), 1.5 * s.rs), (s.wake * s.U, .55 * s.a)]
        g = sum(W * rr ** 2 * k(o_.thin * s.rs, rr) for W, rr in A) / sum(W * rr ** 2 * k(3 * s.rs, rr) for W, rr in A)
        x = np.linspace(0, 1, 400); return 300 * float(np.interp(g, x * x * (3 - 2 * x), x))
    def step(c, dt):
        o = c.o; s = state(c.t, dt, o); c.n += 1
'''+ax+'''        D, Dz, Dt = [wp.array(v.astype(np.float32), dtype=float) for v in (c.D, Dz, Dt)]
        big = NZ / 6 * o.big; born = np.zeros(10)
        for q in range(10):                                  # an eddy lives while it turns once: its size over its speed
            l = big * .5 ** (q // 2); c.ph[q] += dt * o.cap * s.U / s.h * (l / big) ** (1 / 3) / l * o.life
            if c.ph[q] >= 1: c.ph[q] %= 1; born[q] = 1; c.off[q] = c.r.random(3)
        wp.launch(ridex, c.X[0].shape, [s, D, Dz, Dt, c.X[0], L8(*born), c.X[1]]); c.X.reverse()
        e = Ed(); e.tile = c.tile; e.x = c.X[0]; e.off = wp.array(c.off.astype(np.float32), dtype=wp.vec3); e.w = L8(*np.abs(np.sin(np.pi * c.ph))); e.big = big; e.cap = o.cap; e.stem = o.stem
        e.crisp = o.crisp; e.edge = o.edge; e.lumps = o.lumps; e.out = o.fade; e.feed = o.feed; e.cool = o.cool; e.zs = c.source(s); c.up = getattr(c, 'up', 0.) + s.W * dt / (5 * s.rs); e.clock = c.up % 1000
        c.cnt.zero_(); wp.launch(find, c.T.shape, [c.T, c.on[1], int(1.6 * e.zs / s.h / 8), 3 * s.rs / s.h + 8, c.cnt]); n = int(c.cnt.numpy()[0]); on = c.on[1]; c.cells.append(n * 512)
        # the buffer to write in holds the step before the last: its blocks are emptied first
        if c.lm1 is not None: wp.launch(wipe, (c.lm1.shape[0], 512), [c.lm1, c.m1])
        full = (n, 512); c.T.zero_()
        C = c.cap; wp.launch(ride, C['x'].shape, [s, e, C['x'], C['rel'], C['deep'], C['rot'], C['q'], C['at'], C['rad']])
        wp.launch(paths, full, [on, s, D, Dz, Dt, e, c.v]); wp.launch(carry, full, [on, c.v, c.m, 1., c.f]); wp.launch(carry, full, [on, c.v, c.f, -1., c.k])
        if o.lumps: c.P.zero_(); c.Q.zero_(); c.give(s, c.cap, s.a, 5000., c.P, c.Q)
        wp.launch(settle, full, [on, s, e, c.P, c.Q, c.noise, c.v, c.m, c.f, c.k, c.m1, c.T])
        # blocks left behind are emptied in the scratch arrays too, or old smoke would be read at the edge
        wp.launch(wipe, full, [on, c.f]); wp.launch(wipe, full, [on, c.k])
        F = c.foot; wp.launch(heave, F["x"].shape, [s, c.t, F["x"], F["rel"], D, F["at"], F["rad"]]); c.E.zero_(); c.give(s, F, 2.0, 9000., c.E, c.none)
        if c.lm is None: c.m.zero_()
        c.lm, c.lm1 = wp.clone(on[:n]), c.lm; c.m, c.m1 = c.m1, c.m
        c.t += dt; c.s = s
'''+d[j:]
r("[s, c.m, kg, .35 * kg, kd, c.og, c.od, c.tau, c.th]","[s, c.m, c.E, kg, kd, c.og, c.od, c.tau, c.th]")
r('default=24); a.add_argument("--show"','default=12); a.add_argument("--show"')
r('a.add_argument("--size", type=int, default=520)','a.add_argument("--size", type=int, default=520); [a.add_argument("--" + k, type=float, default=v) for k, v in dict(cap=.35, stem=.13, big=1., life=1., crisp=0., thin=.55, edge=1.4, lumps=4., fade=1.5, ring=1., n=14, r0=.3, r1=.5, feed=2., cool=.35).items()]')
r('c.step(1 / 24); c.n = 0;','c.step(1e-3); c.t = 1.; c.n = 0;')
r("c.n % 2 == 0 and na < 348","na < 348"); r("(c.n - 696) % 5","(c.n - 348) % 5")
r("; frames {fr};","; live cells {np.median(c.cells)/1e6:.2f} M, most {max(c.cells)/1e6:.2f} of {NX*NX*NZ/1e6:.1f}; frames {fr};")

# ---- the neck: a stem slower than its cap is left behind and torn off
r("s.W = s.U * (1.3 - .4 * sm(22, 60, t))","s.W = s.U * (1.3 - .15 * sm(22, 60, t))")
r("e.edge + 0.8 * wake, R","e.edge + 0.3 * wake, R")
r("1.5 * s.om * (1.0 - wp.smoothstep(0.85, 1.15, R))","1.5 * s.om * (1.0 - wp.smoothstep(0.65, 0.95, R))")
open('j.py','w').write(d)
