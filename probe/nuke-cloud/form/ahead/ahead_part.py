# ahead_part.py IN OUT : q6.py -> REC=FILE writes the live air as tables while it runs; PLAY=FILE AIR=B|C plays them back in place of the solver, the smoke carried live as ever. CAM=m: one fixed view, m a pixel.
import sys
s = open(sys.argv[1]).read()
def r(a, b, n=1):
    global s
    assert s.count(a) == n, (s.count(a), a[:150]); s = s.replace(a, b)
K = r'''
# ---------- the air prepared ahead ----------
# The cloud's own measures: radius over its half width a, 0 to 2; height in two stretches, ground to zl = zc - 1.5 b and zl to zc + 2 b, half the table each. Speeds over the law's speed V.
REC, PLAY, AIRM = [os.environ.get(k, '') for k in ('REC', 'PLAY', 'AIRM')]; NR, NH, NA = 128, 256, 64; TG = float(os.environ.get('TG', .83)); KN = int(os.environ.get('KEYS', 60)); W3 = 1.7; SIDE = int(os.environ.get('SIDE', 0)); CAM = float(os.environ.get('CAM', 0))
KEYT = np.geomspace(6.5, 151., KN)
@wp.struct
class Mp:
    zl: float; zu: float; a: float; V: float; f: float; i0: int; h: float
def mapping(s):
    m = Mp(); m.zl = max(.1 * s.b, s.zc - 1.5 * s.b); m.zu = s.zc + 2. * s.b; m.a = s.a; m.V = s.V; m.h = s.h; return m
@wp.func
def zeta(z: float, m: Mp):
    if z < m.zl: return 0.5 * wp.max(z, 0.0) / m.zl
    return 0.5 + 0.5 * wp.min(1.0, (z - m.zl) / (m.zu - m.zl))
@wp.func
def unzeta(q: float, m: Mp):
    if q < 0.5: return 2.0 * q * m.zl
    return m.zl + (2.0 * q - 1.0) * (m.zu - m.zl)
@wp.func
def cellof(p: wp.vec3, U: V3, m: Mp): hc = 0.5 * float(U.shape[0] - 1); return wp.vec3(p[0] / (RF * m.h) + hc, p[1] / (RF * m.h) + hc, p[2] / (RF * m.h) - 0.5)
@wp.kernel
def ring(U: V3, m: Mp, o: wp.array2d(dtype=wp.vec4)):
    """round the axis: mean radial, upward, swirling speed and the mean square"""
    i, j = wp.tid(); r = (float(i) + 0.5) / float(NR) * 2.0 * m.a; z = unzeta((float(j) + 0.5) / float(NH), m); q = wp.vec4(0.0, 0.0, 0.0, 0.0)
    for n in range(NA):
        f = (float(n) + 0.5) * 6.2831853 / float(NA); x = wp.cos(f); y = wp.sin(f); u = solved(U, cellof(wp.vec3(r * x, r * y, z), U, m)) / m.V
        q += wp.vec4(u[0] * x + u[1] * y, u[2], u[1] * x - u[0] * y, wp.dot(u, u)) / float(NA)
    o[i, j] += q
@wp.kernel
def cube(U: V3, m: Mp, o: V3):
    i, j, k = wp.tid(); n = o.shape; v = wp.vec3(0.0, 0.0, 0.0)
    for t in range(8):
        x = (float(i) + 0.25 + 0.5 * float(t & 1)) / float(n[0]) * 2.0 - 1.0; y = (float(j) + 0.25 + 0.5 * float((t >> 1) & 1)) / float(n[1]) * 2.0 - 1.0; z = (float(k) + 0.25 + 0.5 * float(t >> 2)) / float(n[2])
        v += solved(U, cellof(wp.vec3(x * W3 * m.a, y * W3 * m.a, unzeta(z, m)), U, m)) * 0.125 / m.V
    o[i, j, k] = v
@wp.func
def tap3(A: V3, p: wp.vec3, m: Mp):
    n = wp.vec3(float(A.shape[0]), float(A.shape[1]), float(A.shape[2])); a = wp.clamp((p[0] / (W3 * m.a) + 1.0) * 0.5 * n[0] - 0.5, 0.0, n[0] - 1.001); b = wp.clamp((p[1] / (W3 * m.a) + 1.0) * 0.5 * n[1] - 0.5, 0.0, n[1] - 1.001); d = wp.clamp(zeta(p[2], m) * n[2] - 0.5, 0.0, n[2] - 1.001)
    i = int(a); j = int(b); k = int(d); a -= float(i); b -= float(j); d -= float(k)
    return ((A[i, j, k] * (1.0 - d) + A[i, j, k + 1] * d) * (1.0 - b) + (A[i, j + 1, k] * (1.0 - d) + A[i, j + 1, k + 1] * d) * b) * (1.0 - a) + ((A[i + 1, j, k] * (1.0 - d) + A[i + 1, j, k + 1] * d) * (1.0 - b) + (A[i + 1, j + 1, k] * (1.0 - d) + A[i + 1, j + 1, k + 1] * d) * b) * a
@wp.kernel
def lostby(U: V3, A: V3, m: Mp, o: wp.array2d(dtype=float)):
    i, j = wp.tid(); r = (float(i) + 0.5) / float(NR) * 2.0 * m.a; z = unzeta((float(j) + 0.5) / float(NH), m); q = float(0.0)
    for n in range(NA):
        f = (float(n) + 0.5) * 6.2831853 / float(NA); p = wp.vec3(r * wp.cos(f), r * wp.sin(f), z); u = solved(U, cellof(p, U, m)) / m.V - tap3(A, p, m); q += wp.dot(u, u) / float(NA)
    o[i, j] = q
@wp.kernel
def ringc(A: V3, m: Mp, o: wp.array2d(dtype=wp.vec4)):
    i, j = wp.tid(); r = (float(i) + 0.5) / float(NR) * 2.0 * m.a; z = unzeta((float(j) + 0.5) / float(NH), m); q = wp.vec4(0.0, 0.0, 0.0, 0.0)
    for n in range(NA):
        f = (float(n) + 0.5) * 6.2831853 / float(NA); x = wp.cos(f); y = wp.sin(f); u = tap3(A, wp.vec3(r * x, r * y, z), m)
        q += wp.vec4(u[0] * x + u[1] * y, u[2], u[1] * x - u[0] * y, wp.dot(u, u)) / float(NA)
    o[i, j] = q
@wp.func
def tab(A: wp.array2d(dtype=wp.vec2), r: float, z: float, m: Mp):
    a = wp.clamp(r / (2.0 * m.a) * float(NR) - 0.5, 0.0, float(NR) - 1.001); b = wp.clamp(zeta(z, m) * float(NH) - 0.5, 0.0, float(NH) - 1.001); i = int(a); j = int(b); a -= float(i); b -= float(j)
    return (A[i, j] * (1.0 - b) + A[i, j + 1] * b) * (1.0 - a) + (A[i + 1, j] * (1.0 - b) + A[i + 1, j + 1] * b) * a
@wp.kernel
def eddies_(on: ON, e: Ed, T: wp.array2d(dtype=wp.vec2), m: Mp, nc: float, m0: int, m1: int, gain: float, o: V3):
    """the curl of this is the given turbulence: free of sources whatever its strength does from place to place"""
    b, a = wp.tid(); w = cell_(on, b, a); hc = nc; c = wp.vec3(RF * float(w[0]), RF * float(w[1]), RF * float(w[2])) - wp.vec3(0.5, 0.5, 0.5); x = (c[0] - HX) * m.h; y = (c[1] - HX) * m.h; z = (c[2] + 0.5) * m.h
    k = wp.sqrt(wp.max(0.0, tab(T, wp.sqrt(x * x + y * y), z, m)[1])) * m.V * gain; u = wp.vec3(0.0, 0.0, 0.0)
    if k > 0.05 and w[2] > 0:
        for n in range(m0, m1):
            for t in range(2):
                q = 2 * n + t; l = e.l[q]; g = wp.pow(l / e.big, 0.3333) * l / 6.6 * wp.clamp(2.0 * z / (l * m.h), 0.0, 1.0)
                u += tilev(e.tile, (c + at4(e.x, q, c)) * (7.5 / (64.0 * l)) + e.off[q]) * (g * e.w[q])
    o[w[0], w[1], w[2]] = u * k
@wp.kernel
def playb(on: ON, T: wp.array2d(dtype=wp.vec2), A: V3, m: Mp, U: V3):
    b, a = wp.tid(); w = cell_(on, b, a); i = w[0]; j = w[1]; k = w[2]; hc = 0.5 * float(U.shape[0] - 1); H = RF * m.h; v = wp.vec3(0.0, 0.0, 0.0)
    for q in range(3):
        p = wp.vec3((float(i) - hc) * H, (float(j) - hc) * H, (float(k) + 0.5) * H); p[q] -= 0.5 * H; r = wp.sqrt(p[0] * p[0] + p[1] * p[1]); z = p[2]
        if q == 2: v[q] = m.V * (2.0 * tab(T, r, z, m)[0] + r * (tab(T, r + H, z, m)[0] - tab(T, wp.abs(r - H), z, m)[0]) / (r + H - wp.abs(r - H) + 1.0e-3)) if r > 0.01 * H else 2.0 * m.V * tab(T, r, z, m)[0]
        else: v[q] = -p[q] * m.V * (tab(T, r, z + H, m)[0] - tab(T, r, wp.max(0.0, z - H), m)[0]) / (z + H - wp.max(0.0, z - H))
    U[i, j, k] = v
@wp.kernel
def playc(on: ON, A0: V3, A1: V3, m: Mp, U: V3):
    b, a = wp.tid(); w = cell_(on, b, a); hc = 0.5 * float(U.shape[0] - 1); H = RF * m.h; v = wp.vec3(0.0, 0.0, 0.0)
    for q in range(3):
        p = wp.vec3((float(w[0]) - hc) * H, (float(w[1]) - hc) * H, (float(w[2]) + 0.5) * H); p[q] -= 0.5 * H; v[q] = wp.lerp(tap3(A0, p, m), tap3(A1, p, m), m.f)[q] * m.V
    U[w[0], w[1], w[2]] = v
@wp.kernel
def addcurl(on: ON, A: V3, U: V3):
    b, a = wp.tid(); w = cell_(on, b, a); i = w[0]; j = w[1]; k = w[2]; n = A.shape; x = A[i, j, k]; X = A[wp.min(i + 1, n[0] - 1), j, k]; Y = A[i, wp.min(j + 1, n[1] - 1), k]; Z = A[i, j, wp.min(k + 1, n[2] - 1)]
    v = U[i, j, k] + wp.vec3((Y[2] - x[2]) - (Z[1] - x[1]), (Z[0] - x[0]) - (X[2] - x[2]), (X[1] - x[1]) - (Y[0] - x[0])) / RF
    if k == 0: v[2] = 0.0
    U[i, j, k] = v
def record(c, s):
    m = mapping(s)
    if not hasattr(c, 'rec'): c.rec = []; c.rs = wp.zeros((NR, NH), dtype=wp.vec4); c.rk = []; c.edge = np.sqrt(KEYT[1:] * KEYT[:-1]); c.cu3 = None; c.b3 = []
    i = len(c.rec)
    if i >= KN: return
    if c.cu3 is None and c.t >= KEYT[i] - .05:
        c.cu3 = wp.zeros((NX // 4, NX // 4, NZ // 4 // 8 * 8 + 8), dtype=wp.vec3); wp.launch(cube, c.cu3.shape, [c.U, m, c.cu3]); ls = wp.zeros((NR, NH), dtype=float)
        u = c.cu3.numpy(); sc = np.abs(u).max((0, 1, 2)); q8 = np.round(np.sign(u) * np.sqrt(np.abs(u) / sc) * 127).astype(np.int8); c.b3.append((q8, sc.astype(np.float32))); c.cu3 = wp.array((np.sign(q8) * (q8 / 127.) ** 2 * sc).astype(np.float32), dtype=wp.vec3)
        wp.launch(lostby, ls.shape, [c.U, c.cu3, m, ls]); c.ls = ls.numpy()
    wp.launch(ring, c.rs.shape, [c.U, m, c.rs]); c.rk.append([s.kx - s.da / s.a * GROW, s.kz - s.db / s.b * GROW, (s.zm - s.zc) / s.b, s.hm])
    if c.cu3 is not None and (i == KN - 1 or c.t + s.dt > c.edge[i]):
        q = c.rs.numpy() / len(c.rk); r_ = (np.arange(NR) + .5) / NR * 2; dr = 2 / NR; uz = q[..., 1]; I = np.cumsum(uz * r_[:, None] * dr, 0) - .5 * uz * r_[:, None] * dr; phi = I / r_[:, None] ** 2; phi[0] = uz[0] / 2
        k = np.maximum(0, q[..., 3] - q[..., 0] ** 2 - q[..., 1] ** 2); c.rec.append((phi, k, c.ls, np.mean(c.rk, 0), q)); print(f"key {i} {c.t:.1f} s, steps {len(c.rk)}: mean {math.sqrt((q[..., 0] ** 2 + uz ** 2).mean()):.3f} V, away from it {math.sqrt(k.mean()):.3f}, lost by the quarter grid {math.sqrt(c.ls.mean()):.3f}", flush=True)
        c.rs.zero_(); c.rk = []; c.cu3 = None
        if len(c.rec) == KN: np.savez(REC, phi=np.array([v[0] for v in c.rec], np.float32), k=np.array([v[1] for v in c.rec], np.float32), lost=np.array([v[2] for v in c.rec], np.float32), sc=np.array([v[3] for v in c.rec]), mean=np.array([v[4] for v in c.rec], np.float32), u3=np.array([v[0] for v in c.b3]), s3=np.array([v[1] for v in c.b3]), t=KEYT); print('recorded', flush=True)
def play(c, s, e):
    if not hasattr(c, 'tb'):
        z = np.load(PLAY); c.tb = {k: z[k] for k in z.files if k != 'u3'}; c.u3 = z['u3'] if AIRM == 'C' else None; N = NX // RA; n = (N, N, (NZ // RA + 15) // 16 * 16); c.U = wp.zeros(n, dtype=wp.vec3); c.Ap = wp.zeros(n, dtype=wp.vec3)
        nb = tuple((q + 7) // 8 for q in n); c.fl = wp.zeros(nb, dtype=int); c.act = wp.zeros(nb, dtype=int); c.o2 = wp.zeros(nb[0] * nb[1] * nb[2], dtype=wp.vec3i); c.n2 = wp.zeros(1, dtype=int); c.g3 = {}
        y = c.tb['k'].copy(); c.w2 = c.tb['k']; g_ = wp.zeros((NR, NH), dtype=wp.vec4)
        for q in range(len(y) if AIRM == 'C' else 0):          # what of the unevenness the quarter grid still holds needs no giving
            u = c.u3[q].astype(np.float32); wp.launch(ringc, g_.shape, [wp.array(np.sign(u) * (u / 127) ** 2 * c.tb['s3'][q], dtype=wp.vec3), mapping(s), g_]); w = g_.numpy(); y[q] = np.maximum(0, y[q] - np.maximum(0, w[..., 3] - w[..., 0] ** 2 - w[..., 1] ** 2))
        c.y2 = y; c.gn = 1.; c.t2 = [wp.array(np.stack([p, q], -1).astype(np.float32), dtype=wp.vec2) for p, q in zip(c.tb['phi'], y)]; c.now = wp.zeros((NR, NH), dtype=wp.vec2)
    c.fl.zero_(); c.n2.zero_(); wp.launch(mark, c.nlive, [c.live, c.fl]); wp.launch(near_, c.fl.shape, [c.fl, c.o2, c.n2, c.act]); F = (int(c.n2.numpy()[0]), 512); on = c.o2; T = c.tb['t']; i = int(np.clip(np.searchsorted(T, c.t) - 1, 0, len(T) - 2)); f = float(np.clip((c.t - T[i]) / (T[i + 1] - T[i]), 0, 1))
    m = mapping(s); m.f = f; wp.launch(mixt, c.now.shape, [c.t2[i], c.t2[i + 1], f, c.now])
    k = (1 - f) * c.tb['sc'][i] + f * c.tb['sc'][i + 1]; s.kx, s.kz = float(k[0] + s.da / s.a * GROW), float(k[1] + s.db / s.b * GROW); s.kd = float(2 * k[0] + k[1]); s.zm = float(s.zc + k[2] * s.b); s.hm = float(k[3]); c.kept = (s.kx, s.kz, s.kd, s.zm, s.hm)
    if AIRM == 'B': wp.launch(playb, F, [on, c.now, c.Ap, m, c.U]); lo, hi = 0, 4
    else:
        for q in (i, i + 1):
            if q not in c.g3: c.g3 = {k_: v for k_, v in c.g3.items() if k_ >= i}; u = c.u3[q].astype(np.float32); c.g3[q] = wp.array(np.sign(u) * (u / 127) ** 2 * c.tb['s3'][q], dtype=wp.vec3)
        wp.launch(playc, F, [on, c.g3[i], c.g3[i + 1], m, c.U]); lo, hi = 2, 4
    L_ = [l for l in range(lo, hi) if c.el[2 * l] >= 4] or [lo]; G_ = c.gn * TG / math.sqrt(sum(.63 ** l for l in L_))
    wp.launch(eddies_, F, [on, e, c.now, m, 0., lo, L_[-1] + 1, G_, c.Ap]); wp.launch(addcurl, F, [on, c.Ap, c.U])
    if c.n % 48 == 0 and not TIMES:                                       # is it as strong as what the averaging took away
        a = wp.zeros((NR, NH), dtype=wp.vec4); wp.launch(ring, a.shape, [c.U, m, a]); q = a.numpy(); k_ = q[..., 3] - q[..., 0] ** 2 - q[..., 1] ** 2; w = (1 - f) * c.w2[i] + f * c.w2[i + 1]; z_ = (np.arange(NH) + .5) / NH; w_ = np.zeros((NR, NH)); w_[:NR // 2, int(.6 * NH):int(.85 * NH)] = 1; w_ *= ((np.arange(NR) + .5))[:, None]
        y_ = ((1 - f) * c.y2[i] + f * c.y2[i + 1]); has, want, give = [float((v * w_).sum() / w_.sum()) for v in (k_, w, y_)]; part = max(1e-6, has - (want - give) * (AIRM == 'C')); c.gn *= float(np.clip(math.sqrt(give / part), .8, 1.25))
        print(f"played {c.t:.1f}: gain {c.gn:.2f} speed away from the mean in the cap {math.sqrt(max(0, (k_ * w_).sum() / w_.sum())):.3f} V, wanted {math.sqrt((w * w_).sum() / w_.sum()):.3f}", flush=True)
@wp.kernel
def mixt(a: wp.array2d(dtype=wp.vec2), b: wp.array2d(dtype=wp.vec2), f: float, o: wp.array2d(dtype=wp.vec2)):
    i, j = wp.tid(); o[i, j] = wp.lerp(a[i, j], b[i, j], f)
'''
r("def waves(seed, n=64):", K + "\ndef waves(seed, n=64):")
r("            if not FAST: own_air(c, s, e)\n", "            if PLAY: play(c, s, e)\n            elif not FAST: own_air(c, s, e)\n")
r("        tick(c, 'air')\n        if s.par < 1 or", "        if REC and hasattr(c, 'kept'): record(c, s)\n        tick(c, 'air')\n        if s.par < 1 or")
r("for a_ in (14, 22, 40))", "for a_ in (12, 22, 40, 100))")
r("c.step(dt); wp.synchronize(); cost.append(time.perf_counter() - q)", "c.step(dt); wp.synchronize(); cost.append(time.perf_counter() - q); real.append(dt * l.T)")
r("x_[1] += r_.elapsed; real.append(dt * l.T)", "x_[1] += r_.elapsed")
# the fixed camera, and the same from the side
r("    if o.film:  ", "    if CAM:\n        os.makedirs(o.out + '-f', exist_ok=True); film = [(8 + k / 24, f'f-{k:04d}', CAM / LAW.L) for k in range(529)] + [(30 + k / 4, f'f-{528 + k:04d}', CAM / LAW.L) for k in range(1, 121)]\n    if o.film:  ")
r("            if o.same:\n                w = 480", """            if CAM:
                px = CAM / 1.; big = 2
                for side in ((0, 1) if SIDE else (0,)):
                    c.turned = side; im = Image.fromarray(c.picture(-240 * px + (0 if side else 120.), 480 * px, 720 * px, 480 * big, 40)); c.turned = 0; im.resize((480, 720), Image.BOX).save(f"{o.out}-f/{'s' if side else 'f'}{n_[1:]}.png", compress_level=1)
                continue
            if o.same:
                w = 480""")
r("        s = state(c.t, .1, c.o)\n        kg = min(", "        if getattr(c, 'turned', 0):                       # a quarter turn: the smoke and the dust with their axis bent away from the eye\n            keep = c.m, c.F, c.D; c.m = wp.clone(c.m.transpose([1, 0, 2])); c.F = [wp.clone(c.F[0].transpose([1, 0, 2]))] + list(c.F[1:]); c.D = np.zeros(NZ); c.turned = 0\n            try: return c.picture(left, wide, tall, size, under)\n            finally: c.m, c.F, c.D = keep\n        s = state(c.t, .1, c.o)\n        kg = min(")
r("        if TIMES and c.t < 30: c.parts = {}; c.nt = 0\n        tick(c, 'end')\n", '''        tick(c, 'end')
        if TIMES:
            k_ = next((a_ for a_ in (12, 22, 40, 100) if a_ <= c.t < a_ + 2 + a_ // 20), 0)
            if k_ != getattr(c, 'kw', 0):
                if getattr(c, 'kw', 0): print(f"parts at {c.kw} s, {c.nt} steps, ms a step: " + ', '.join(f"{k} {1000 * v / c.nt:.2f}" for k, v in c.parts.items()) + f"; all {1000 * sum(c.parts.values()) / c.nt:.2f}; live {c.cells[-1] / 1e6:.2f} M", flush=True)
                c.parts = {}; c.nt = 0; c.kw = k_
''')
r('return e if f == 1 else zoom(e, (f, f, 1), order=1, mode="nearest", grid_mode=True)', 'return e if f == 1 else np.stack([np.asarray(Image.fromarray(e[..., q].astype(np.float32)).resize((em.shape[1], em.shape[0]), Image.BILINEAR)) for q in range(3)], -1)')
open(sys.argv[2], 'w').write(s)
