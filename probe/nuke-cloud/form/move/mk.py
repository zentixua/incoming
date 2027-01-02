"""mk.py A.py j.py : the test of motion. MODE 0 as now; 1 from 7-9 s nothing pours smoke in or cuts it; 2 the same, and in the cap the air is solved: the smoke's buoyancy moves it, the law holds only the mean rise, width and height."""
import sys; s=open(sys.argv[1]).read()
def r(a,b,n=1):
    global s; assert s.count(a)==n,(s.count(a),a[:110]); s=s.replace(a,b)
r("HX = (NX - 1) / 2\n","HX = (NX - 1) / 2\nMODE = int(os.environ.get('MODE', 0)); SUB, GK, PULL, OFF0, OFF1, CG, STST, UNEV, RS, CONF, PW, KMAX = [float(os.environ.get(k, v)) for k, v in dict(SUB=.3, GK=1., PULL=3., OFF0=7., OFF1=9., CG=0., STST=1., UNEV=1., RS=.3, CONF=.5, PW=.4, KMAX=.3).items()]\n")
r("    fade: float; fall: float;","    fade: float; keep: float; own: float; kx: float; kz: float; zm: float; fall: float;")
r("s.soft = 0.; s.mixc = 0.;","s.soft = 0.; s.keep = 1 - (MODE > 0) * sm(OFF0, OFF1, t); s.own = (MODE > 1) * sm(OFF0, OFF1, t); s.kx = 0.; s.kz = 0.; s.zm = s.zc; s.W += s.own * (min(s.W, PW * up) - s.W) * (PW > 0); s.mixc = 0.;")
# nothing poured, nothing cut
r("e.lumps = o.lumps * (1 - s.soft); e.out = o.fade;","e.lumps = max(1e-6, o.lumps * (1 - s.soft) * s.keep); e.out = o.fade * s.keep;")
r("+ EDGE * (1.0 - s.flat) * s.roll) *","+ EDGE * (1.0 - s.flat) * s.roll) * s.keep *")
r("s.sec * 4.5 * RAGS","s.keep * s.sec * 4.5 * RAGS")
r("s.zbell = s.zc - BTOP * s.b;","s.bell *= s.keep; s.zbell = s.zc - BTOP * s.b;")
r("-s.dt * 1.5 * s.om * (1.0 - 0.7 * s.late)","-s.dt * s.keep * 1.5 * s.om * (1.0 - 0.7 * s.late)")
r("-s.dt * 6.0 * CLEAN","-s.dt * s.keep * 6.0 * CLEAN"); r("-s.dt * 6.0 * STRIP","-s.dt * s.keep * 6.0 * STRIP")
r("-s.dt * s.om * (1.0 - s.par) * (CREASE","-s.dt * s.keep * s.om * (1.0 - s.par) * (CREASE")
# the heat of the law's body, real m/s2, the same in 15 kt measures
r("o.append((t, z, W, H));","o.append((t, z, W, H, gb));"); r("l.z, l.W, l.H = o[:, 1:].T / l.L;","l.z, l.W, l.H = o[:, 1:4].T / l.L; l.gb = o[:, 4];")
r('top * 1.14 / NZ','top * (1.14 + .32 * (MODE > 1)) / NZ')
# the air that is solved
r("@wp.func\ndef main_air(",'''V3 = wp.array3d(dtype=wp.vec3); F3 = wp.array3d(dtype=float)
@wp.func
def tapq(U: V3, c: wp.vec3, q: int):
    """one component; it stands on the lower face of its cell"""
    a = wp.clamp(c[0] + (0.5 if q == 0 else 0.0), 0.0, float(U.shape[0]) - 1.001); b = wp.clamp(c[1] + (0.5 if q == 1 else 0.0), 0.0, float(U.shape[1]) - 1.001); d = wp.clamp(c[2] + (0.5 if q == 2 else 0.0), 0.0, float(U.shape[2]) - 1.001)
    i = int(a); j = int(b); k = int(d); a -= float(i); b -= float(j); d -= float(k)
    return ((U[i, j, k][q] * (1.0 - d) + U[i, j, k + 1][q] * d) * (1.0 - b) + (U[i, j + 1, k][q] * (1.0 - d) + U[i, j + 1, k + 1][q] * d) * b) * (1.0 - a) + ((U[i + 1, j, k][q] * (1.0 - d) + U[i + 1, j, k + 1][q] * d) * (1.0 - b) + (U[i + 1, j + 1, k][q] * (1.0 - d) + U[i + 1, j + 1, k + 1][q] * d) * b) * a

@wp.func
def solved(U: V3, c: wp.vec3): return wp.vec3(tapq(U, c, 0), tapq(U, c, 1), tapq(U, c, 2))

@wp.func
def cloud_air(c: wp.vec3, p: wp.vec3, s: S, U: V3):
    """the law's air, and from the cap's foot up the solved one; kx, kz: the whole drawn to the law's width and height"""
    u = air(p, s)
    if s.own > 0.0:
        m = s.own * wp.smoothstep(-1.7, -1.2, (p[2] - s.zc) / s.b)
        if m > 0.0:
            w = solved(U, (c - wp.vec3(0.5, 0.5, 0.5)) * 0.5); f = 1.0 - wp.smoothstep(1.2, 1.8, capr(p, s))
            u = wp.lerp(u, w + f * wp.vec3(s.kx * p[0], s.kx * p[1], s.kz * (p[2] - s.zm)), m)
    return u

@wp.func
def main_air(''')
r("def main_air(c: wp.vec3, s: S, D:","def main_air(U: V3, c: wp.vec3, s: S, D:"); r("    v = air(p, s) + e\n","    v = cloud_air(c, p, s, U) + e\n")
r("def ridex(s: S,","def ridex(U: V3, s: S,"); r("def paths(on: wp.array(dtype=wp.vec3i), s: S,","def paths(U: V3, on: wp.array(dtype=wp.vec3i), s: S,")
r("s.dt * main_air(c, s,","s.dt * main_air(U, c, s,"); i=s.index("def ridex"); j=s.index("@wp.func",i); k=s[i:j]; n=k.count("main_air("); print("ridex calls",n); s=s[:i]+k.replace("main_air(","main_air(U, ")+s[j:]
r(".shape, [s, D, Dz, Dt,",".shape, [c.U, s, D, Dz, Dt,",3); r("wp.launch(paths, full, [on,","wp.launch(paths, full, [c.U, on,")
# of the given eddies only those that the solver's grid does not hold stay in the cap
r("            g = ca + st * wp.pow(e.big / wide","            g = ca * wp.lerp(1.0, 0.0 if m < 2 else SUB, s.own) + st * wp.pow(e.big / wide")
r("* (1 - s.par + s.par * CROWN * (1 - sm(CROWN0, CROWN1, c.t / TR)))","* (1 - s.par + s.par * CROWN * (1 - sm(CROWN0, CROWN1, c.t / TR))) * max(1e-3, 1 - s.own)")
r("def trace(s: S,",'''def begin(s: S, e: Ed, U: V3):
    i, j, k = wp.tid(); v = wp.vec3(0.0, 0.0, 0.0)
    for q in range(3):
        c = wp.vec3(2.0 * float(i) + (-0.5 if q == 0 else 0.5), 2.0 * float(j) + (-0.5 if q == 1 else 0.5), 2.0 * float(k) + (-0.5 if q == 2 else 0.5))
        v[q] = (air(wp.vec3((c[0] - HX) * s.h, (c[1] - HX) * s.h, (c[2] + 0.5) * s.h), s) + stir(c, s, e))[q]
    U[i, j, k] = v

@wp.kernel
def coarse(m: wp.array3d(dtype=wp.vec4), cell: F3, s: S, U: V3, g: F3, o: wp.array(dtype=float)):
    i, j, k = wp.tid(); x = float(0.0)
    if 2 * k + 1 < NZ:
        for a in range(8): x += 0.125 * m[2 * i + (a & 1), 2 * j + ((a >> 1) & 1), 2 * k + (a >> 2)][0]
    g[i, j, k] = x * wp.lerp(1.0, wp.clamp(1.0 + 3.0 * (cell[wp.min(2 * i + 1, NX - 1), wp.min(2 * j + 1, NX - 1), wp.min(2 * k + 1, NZ - 1)] - 0.35), 0.0, 2.0), UNEV)
    p = wp.vec3((2.0 * float(i) + 0.5 - HX) * s.h, (2.0 * float(j) + 0.5 - HX) * s.h, (2.0 * float(k) + 1.0) * s.h)
    if x > 0.02 and (p[2] - s.zc) / s.b > -1.1:
        z = p[2] - s.zc; wp.atomic_add(o, 0, x); wp.atomic_add(o, 1, x * z); wp.atomic_add(o, 2, x * tapq(U, wp.vec3(float(i), float(j), float(k)), 2)); wp.atomic_add(o, 3, x * (p[0] * p[0] + p[1] * p[1])); wp.atomic_add(o, 4, x * z * z)

@wp.kernel
def blow(s: S, U: V3, A: V3, sign: float, o: V3):
    """the air carried by itself, in the box that grows"""
    i, j, k = wp.tid(); v = wp.vec3(0.0, 0.0, 0.0); n = wp.vec3(float(i), float(j), float(k)); hc = 0.5 * float(U.shape[0] - 1)
    for q in range(3):
        c = n; c[q] -= 0.5; d = c
        for it in range(2):
            b = (c + d) * 0.5; u = solved(U, b); d = c - sign * s.dt * wp.vec3(u[0] / (2.0 * s.h) - (b[0] - hc) * s.grow, u[1] / (2.0 * s.h) - (b[1] - hc) * s.grow, u[2] / (2.0 * s.h) - (b[2] + 0.5) * s.grow)
        v[q] = tapq(A, d, q)
    o[i, j, k] = v

@wp.kernel
def drive(s: S, e: Ed, U: V3, f: V3, b: V3, g: F3, G: float, o: V3):
    i, j, k = wp.tid(); v = f[i, j, k] + 0.5 * (U[i, j, k] - b[i, j, k]); hc = 0.5 * float(U.shape[0] - 1); lo = f[i, j, k]; hi = lo
    for a in range(6):                                       # held by what was carried round it
        d = wp.vec3i(0, 0, 0); d[a / 2] = 2 * (a % 2) - 1; x = f[wp.clamp(i + d[0], 0, U.shape[0] - 1), wp.clamp(j + d[1], 0, U.shape[1] - 1), wp.clamp(k + d[2], 0, U.shape[2] - 1)]; lo = wp.min(lo, x); hi = wp.max(hi, x)
    v = wp.min(wp.max(v, lo), hi)
    if k > 0: v[2] += s.dt * G * 0.5 * (g[i, j, k] + g[i, j, k - 1])
    for q in range(3):                                       # the stem's air stays the law's
        c = wp.vec3(2.0 * float(i) + (-0.5 if q == 0 else 0.5), 2.0 * float(j) + (-0.5 if q == 1 else 0.5), 2.0 * float(k) + (-0.5 if q == 2 else 0.5)); p = wp.vec3((c[0] - HX) * s.h, (c[1] - HX) * s.h, (c[2] + 0.5) * s.h)
        w = (1.0 - wp.exp(-3.0 * s.dt)) * (1.0 - wp.smoothstep(-1.7, -1.2, (p[2] - s.zc) / s.b))
        if w > 0.0: v[q] = wp.lerp(v[q], (air(p, s) + STST * stir(c, s, e))[q], w)
    if k == 0: v[2] = 0.0
    o[i, j, k] = v

@wp.func
def pr(p: F3, i: int, j: int, k: int, x: float):
    """open at the sides and the top, shut at the ground"""
    if k < 0: return x
    if i < 0 or j < 0 or i >= p.shape[0] or j >= p.shape[1] or k >= p.shape[2]: return -x
    return p[i, j, k]

@wp.func
def six(p: F3, i: int, j: int, k: int):
    x = p[i, j, k]; return pr(p, i - 1, j, k, x) + pr(p, i + 1, j, k, x) + pr(p, i, j - 1, k, x) + pr(p, i, j + 1, k, x) + pr(p, i, j, k - 1, x) + pr(p, i, j, k + 1, x)

@wp.kernel
def diverge(U: V3, o: F3):
    i, j, k = wp.tid(); n = U.shape[0]; a = U[i, j, k]; x = a[0]; y = a[1]; z = a[2]; d = -(x + y + z)
    d += U[wp.min(i + 1, n - 1), j, k][0] + U[i, wp.min(j + 1, n - 1), k][1] + U[i, j, wp.min(k + 1, U.shape[2] - 1)][2]; o[i, j, k] = d

@wp.kernel
def relax(p: F3, b: F3, red: int):
    i, j, k = wp.tid()
    if (i + j + k) % 2 == red: p[i, j, k] += 1.1 * (six(p, i, j, k) - 6.0 * p[i, j, k] - b[i, j, k]) / 6.0

@wp.kernel
def rest(p: F3, b: F3, o: F3):
    i, j, k = wp.tid(); x = float(0.0)
    for a in range(8): l = 2 * i + (a & 1); m = 2 * j + ((a >> 1) & 1); n = 2 * k + (a >> 2); x += b[l, m, n] - (six(p, l, m, n) - 6.0 * p[l, m, n])
    o[i, j, k] = 0.5 * x

@wp.kernel
def up(e: F3, p: F3):
    i, j, k = wp.tid(); c = wp.vec3((float(i) - 0.5) * 0.5, (float(j) - 0.5) * 0.5, (float(k) - 0.5) * 0.5); n = wp.vec3i(int(wp.floor(c[0])), int(wp.floor(c[1])), int(wp.floor(c[2]))); x = float(0.0); q = e[i / 2, j / 2, k / 2]
    for a in range(8):
        d = wp.vec3i(a & 1, (a >> 1) & 1, a >> 2); w = float(1.0)
        for t in range(3): f = c[t] - float(n[t]); w *= f if d[t] == 1 else 1.0 - f
        x += w * pr(e, n[0] + d[0], n[1] + d[1], n[2] + d[2], q)
    p[i, j, k] += x

@wp.kernel
def press(p: F3, U: V3):
    i, j, k = wp.tid(); x = p[i, j, k]; v = U[i, j, k]
    U[i, j, k] = wp.vec3(v[0] - x + pr(p, i - 1, j, k, x), v[1] - x + pr(p, i, j - 1, k, x), 0.0 if k == 0 else v[2] - x + p[i, j, k - 1])

@wp.func
def at_(f: V3, i: int, j: int, k: int): return f[wp.clamp(i, 0, f.shape[0] - 1), wp.clamp(j, 0, f.shape[1] - 1), wp.clamp(k, 0, f.shape[2] - 1)]

@wp.func
def mid(f: V3, i: int, j: int, k: int): return 0.5 * wp.vec3(at_(f, i, j, k)[0] + at_(f, i + 1, j, k)[0], at_(f, i, j, k)[1] + at_(f, i, j + 1, k)[1], at_(f, i, j, k)[2] + at_(f, i, j, k + 1)[2])

@wp.kernel
def curl(U: V3, o: V3):
    i, j, k = wp.tid(); x = mid(U, i + 1, j, k) - mid(U, i - 1, j, k); y = mid(U, i, j + 1, k) - mid(U, i, j - 1, k); z = mid(U, i, j, k + 1) - mid(U, i, j, k - 1)
    o[i, j, k] = 0.5 * wp.vec3(y[2] - z[1], z[0] - x[2], x[1] - y[0])

@wp.kernel
def sharpen(w: V3, o: V3):
    i, j, k = wp.tid(); n = wp.vec3(wp.length(at_(w, i + 1, j, k)) - wp.length(at_(w, i - 1, j, k)), wp.length(at_(w, i, j + 1, k)) - wp.length(at_(w, i, j - 1, k)), wp.length(at_(w, i, j, k + 1)) - wp.length(at_(w, i, j, k - 1)))
    o[i, j, k] = wp.cross(n / (wp.length(n) + 1.0e-3), w[i, j, k])

@wp.kernel
def addf(F: V3, a: float, U: V3):
    i, j, k = wp.tid(); f = F[i, j, k]; U[i, j, k] += 0.5 * a * wp.vec3(f[0] + at_(F, i - 1, j, k)[0], f[1] + at_(F, i, j - 1, k)[1], (f[2] + at_(F, i, j, k - 1)[2]) if k > 0 else 0.0)

@wp.kernel
def most(b: F3, o: wp.array(dtype=float)):
    i, j, k = wp.tid(); wp.atomic_add(o, 0, wp.abs(b[i, j, k])); wp.atomic_max(o, 1, wp.abs(b[i, j, k]))

def dt_(s): return s.dt

def solve(c, cyc=3):
    def v(l):
        p, b = c.ps[l], c.bs[l]; n = p.shape; end = l == len(c.ps) - 1
        for _ in range(20 if end else 2): wp.launch(relax, n, [p, b, 0]); wp.launch(relax, n, [p, b, 1])
        if end: return
        wp.launch(rest, c.ps[l + 1].shape, [p, b, c.bs[l + 1]]); c.ps[l + 1].zero_(); v(l + 1); wp.launch(up, n, [c.ps[l + 1], p])
        for _ in range(2): wp.launch(relax, n, [p, b, 1]); wp.launch(relax, n, [p, b, 0])
    for _ in range(cyc): v(0)

def own_air(c, s, e):
    """one step of the cap's own air; sets what draws the whole to the law"""
    n = c.U.shape
    if n[0] < 9:
        N = NX // 2; K = (NZ // 2 + 15) // 16 * 16; n = (N, N, K); c.U, c.U1, c.Uf, c.Ub = [wp.zeros(n, dtype=wp.vec3) for _ in range(4)]; c.gc_ = wp.zeros(n, dtype=float); c.ps = []; c.bs = []; d = n
        while True:
            c.ps.append(wp.zeros(d, dtype=float)); c.bs.append(wp.zeros(d, dtype=float))
            if min(d) <= 9 or any(q % 2 for q in d): break
            d = tuple(q // 2 for q in d)
        e0 = s.own, s.om; s.own = 0.; s.om *= RS; wp.launch(begin, n, [s, e, c.U]); s.own, s.om = e0; c.cu, c.cf = [wp.zeros(n, dtype=wp.vec3) for _ in range(2)]; wp.launch(diverge, n, [c.U, c.bs[0]]); solve(c); wp.launch(press, n, [c.ps[0], c.U]); print("solver", n, "levels", [q.shape for q in c.ps], flush=True)
    a = wp.zeros(5, dtype=float); wp.launch(coarse, n, [c.m, c.cell, s, c.U, c.gc_, a]); q = a.numpy(); M = max(q[0], 1e-6); zm, wm, rr = q[1] / M, q[2] / M, math.sqrt(q[3] / M); hh = math.sqrt(max(1., q[4] / M - zm * zm))
    if not hasattr(c, 'ref'): c.ref = (zm / s.b, rr / s.a, hh / s.b)
    dz = c.ref[0] * s.b - zm; gb = float(np.interp(c.t, LAW.t, LAW.gb)); G = max(0., GK * gb + (s.U - wm) / (PULL / 3) + dz / (PULL / 2) ** 2)
    s.kx = float(np.clip((c.ref[1] * s.a / rr - 1) / PULL * 2 + s.da / s.a * .5, -KMAX, KMAX)); s.kz = float(np.clip((c.ref[2] * s.b / hh - 1) / PULL * 2 + s.db / s.b * .5, -KMAX, KMAX)); s.zm = s.zc + zm
    wp.launch(blow, n, [s, c.U, c.U, 1., c.Uf]); wp.launch(blow, n, [s, c.U, c.Uf, -1., c.Ub]); wp.launch(drive, n, [s, e, c.U, c.Uf, c.Ub, c.gc_, G, c.U1])
    if CONF > 0: wp.launch(curl, n, [c.U1, c.cu]); wp.launch(sharpen, n, [c.cu, c.cf]); wp.launch(addf, n, [c.cf, CONF * dt_(s) / (2 * s.h) * 10., c.U1])
    wp.launch(diverge, n, [c.U1, c.bs[0]])
    say = c.n % 24 == 0
    if say: a = wp.zeros(2, dtype=float); wp.launch(most, n, [c.bs[0], a]); d0 = a.numpy()
    solve(c); wp.launch(press, n, [c.ps[0], c.U1]); c.U, c.U1 = c.U1, c.U
    if say:
        wp.launch(diverge, n, [c.U, c.gc_]); a = wp.zeros(2, dtype=float); wp.launch(most, n, [c.gc_, a]); d1 = a.numpy(); print(f"own {c.t:.1f}: G {G:.2f} (law {gb:.2f}) rise {wm:.0f} of {s.U:.0f} m/s, off {dz:+.0f} m, width {rr / c.ref[1] / s.a:.2f} height {hh / c.ref[2] / s.b:.2f} of the law, draws {s.kx:+.3f} {s.kz:+.3f}, fastest {np.linalg.norm(c.U.numpy(), axis=-1).max():.0f}; div {d0[0]:.0f}/{d0[1]:.1f} -> {d1[0]:.0f}/{d1[1]:.2f}; smoke {M:.0f}", flush=True)

@wp.kernel
def trace(s: S,''')
r("        c.sx = [wp.zeros(","        c.U = wp.zeros((2, 2, 2), dtype=wp.vec3)\n        c.sx = [wp.zeros(")
r("        if s.par < 1: wp.launch(stirs,","        if MODE > 1 and c.t > OFF0 - .5: own_air(c, s, e)\n        if s.par < 1: wp.launch(stirs,")
# the film: 24 a second, one camera
r("        film = [(1 + k / 12, f\"a-{k:04d}\", A) for k in range(0, 348, o.skip)] + [(30 + k / 2, f\"b-{k:04d}\", B) for k in range(0, int(2 * (o.till - 30)), o.skip)]","        A = 2 * given(30.)[1] / 328; film = [((7 + k / 24) / LAW.T, f\"f-{k:04d}\", A) for k in range(0, 24 * 24 + 1, o.skip)]")
open(sys.argv[2],"w").write(s)
