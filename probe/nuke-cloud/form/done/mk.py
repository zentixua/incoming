# Functions changed against joined3: new Law, given; state, outside (wind height), air (pull, blunt profile, head), stir (size per eddy), ride, settle (last lines: waking blocks), find, view (one colour), front/Ft/fpath/fsettle (foot), Cloud.__init__/give/source/step, main.
# """Makes j.py from joined3/j.py: the large form by yield and burst height. All of it runs in 15 kt measures: lengths / L, times / T, speeds / (L/T)."""
# import sys
s = open('base5.py').read()
def r(a, b, n=1):
    global s
    if s.count(a) != n: print('MISS', s.count(a), repr(a[:170])); return
    s = s.replace(a, b)
# --- 1 grid
r("STEM = .15; Y0 = 15.;", "STEM = .15; Y0 = 15.; SUCK, GUST = [float(os.environ.get(k, v)) for k, v in dict(SUCK=.25, GUST=2.5).items()];")
r("NX = NZ * 7 // 8 // 16 * 16", "NX = NZ * 10 // 9 // 16 * 16")
# --- 2 the law
i = s.index("def given(t):"); j = s.index("def core_k(t):")
s = s[:i] + open('law_part.py').read() + "\n" + s[j:]
r("    wind: int; w0: float; w5: float;", "    wind: int; w0: float; w5: float; zw: float; V: float; flat: float; pull: float; free: float; head: float; zf: float; clean: wp.vec3; pale: float;")
i = s.index("    s.grow = float("); j = s.index("    s.shed = o.shed")
s = s[:i] + '''    s.grow = float(max(0., (given(t + .05)[5] - p[5]) / .05) / p[5]); s.h = float(p[5] / NZ); s.dt = dt
    r = sm(.25 * ROLL, ROLL, t); s.roll = r
    up = max(s.U, 0.); s.V = math.hypot(up, 1.2 * max(s.da, 0.)); s.flat = min(1., 1.4 * s.b / s.a)     # what stirs: the rise, and when that ends the spreading
    s.om = o.ring * 1.5 * s.V / s.b * s.flat ** 2 * (.3 + .7 * sm(.9, 1.9, t)) * (RING + (1 - RING) * r); s.gro = 1.; s.lob = sm(*LOB, t); s.drops = sm(*DROPS, t); s.cooling = COOL * (1. if WAIT == 0 else sm(.5, WAIT, t))               # the ring's turning sets in as the ball rolls up
    s.W = max(up, 2. + 4. * sm(60, 120, t)) * (1.3 - .15 * sm(22, 60, t)) * (1 + SUCK * LAW.lift * (1 - sm(30, 80, t)))      # under a free ball the jet is narrow and quick, it overtakes the cap
    s.free = LAW.lift; s.head = 0.; s.zf = 0.
    s.late = sm(30, 80, t)          # the draught has weakened, the eddies it left have not: the stem loosens
    s.pull = 1 - LAW.lift * (1 - sm(.1 * ROLL, .9 * ROLL, t))          # the ground feels the draught of a high ball only when it has rolled up
    dirt = np.array([.66, .55, .45]); s.clean = wp.vec3(*[float(v) for v in np.array([.95, .93, .90]) * (1 - LAW.soil) + dirt * LAW.soil]); s.pale = .5 * LAW.soil * sm(40, 130, t)
''' + s[j:]
r("s.w0, s.w5 = o.wind", "s.w0, s.w5 = [w / LAW.L ** .5 for w in o.wind]; s.zw = 5000. / LAW.L")
r("wp.clamp(p[2] / 5000.0, 0.0, 1.0)", "wp.clamp(p[2] / s.zw, 0.0, 1.0)")
r("np.clip(z / 5000, 0, 1)", "np.clip(z / s.zw, 0, 1)")
# --- 3 the draught of a high ball
r("        W = s.W - s.wake * s.U if q == 0 else s.wake * s.U\n", "        W = (s.W - s.wake * s.U if q == 0 else s.wake * s.U) * s.pull\n")
r("        f = (1.0 - wp.exp(-k)) / wp.max(k, 1.0e-4)\n", "        e0 = wp.exp(-k); f = (1.0 - e0) / wp.max(k, 1.0e-4)\n        if q == 0 and s.free > 0.0:                          # a blunt head, not a needle\n            e0 = wp.lerp(e0, 1.0 / (1.0 + k * k), s.free); f = wp.lerp(f, wp.atan(k) / wp.max(k, 1.0e-4), s.free)\n")
r("W * g0 * wp.exp(-k))\n    return u", """W * g0 * e0)
    if s.head > 0.0:                                         # the dust's own head, rolling over as it climbs: stream function r^2 exp(-R^2)
        l = 1.8 * s.rs; q2 = (p[0] * p[0] + p[1] * p[1]) / (l * l); dz = (p[2] - s.zf) / l; E = s.head * wp.exp(-q2 - dz * dz)
        u += wp.vec3(p[0] * dz / l * E, p[1] * dz / l * E, (1.0 - q2) * E)
    return u""")
r("        Dz = np.zeros(NZ); Dt = np.zeros(NZ)\n", """        Dz = np.zeros(NZ); Dt = np.zeros(NZ)
        if s.free > 0:                                       # where the head of the free stem stands
            base = s.zc - .9 * s.b; c.zf = getattr(c, 'zf', 60.); c.zf = min(base, c.zf + dt * s.W * s.pull * max(.15, sm(0, 300, c.zf))); s.zf = c.zf - .5 * s.rs
            s.head = .8 * s.free * s.W * s.pull * sm(60, 250, c.zf) * sm(0, 1.2 * s.b, base - c.zf)
""")
# --- 3b weather: layers of air, each with its own small wind, another for every start
r("            cap = (z > s.zc - s.b) & (z < s.top); above = z > s.zc - s.b\n            s.wm = float(w[cap].mean()); w = np.where(above, s.wm, w)\n", """            cap = (z > s.zc - s.b) & (z < s.top); above = z > s.zc - s.b; zr = z * LAW.L
            lay = GUST / LAW.L ** .5 * sum(k_ * math.exp(-(6 * s.rs * LAW.L / l_) ** 2) * np.sin(6.283 * (zr / l_ + f_)) for k_, l_, f_ in zip((1., .8, .6), (9000., 4300., 2000.), c.air)) * np.clip(zr / 500., 0, 1); lay = np.where(above, lay[cap].mean(), lay)
            s.wm = float(w[cap].mean()); w = np.where(above, s.wm, w)
""")
r("new = new + dt / n * (w - np.where", "new = new + dt / n * (w + lay - np.where")
r("        c.cap = dict(x=f32(x, wp.vec3)", "        c.air = np.random.default_rng(seed + 800).random(3)\n        c.cap = dict(x=f32(x, wp.vec3)", 1)
# --- 4 eddies: the largest as deep as the cap, size kept from birth to death
r("zs: float; clock: float;", "zs: float; clock: float; l: L8;")
r("    ca = e.cap * s.U * s.gro", "    ca = e.cap * s.V * s.gro")
r("        l = e.big * wp.pow(0.5, float(m))\n        if l < 4.0:                                          # smaller the grid does not hold\n            break\n        g = ca + st * wp.pow(e.big / wide, 0.3333) * (1.0 - wp.smoothstep(wide, 1.6 * wide, l))\n        g *= wp.pow(l / e.big, SLOPE)\n        if s.par < 1.0 and g * s.dt < 0.05 * s.h: continue\n        for t in range(2):\n            q = 2 * m + t\n",
  "        for t in range(2):\n            q = 2 * m + t; l = e.l[q]\n            if l < 4.0: continue                             # smaller the grid does not hold\n            g = ca + st * wp.pow(e.big / wide, 0.3333) * (1.0 - wp.smoothstep(wide, 1.6 * wide, l))\n            g *= wp.pow(l / e.big, SLOPE)\n            if s.par < 1.0 and g * s.dt < 0.05 * s.h: continue\n")
r("        big = NZ / 6 * o.big; born = np.zeros(10)\n", "        big = o.big * 1.05 * max(s.b, 333.) / s.h; born = np.zeros(10)\n        if not hasattr(c, 'el'): c.el = np.array([big * .5 ** (q // 2) for q in range(10)])\n")
r("            l = big * .5 ** (q // 2); c.ph[q] += dt * o.cap * s.U", "            l = c.el[q]; c.ph[q] += dt * o.cap * s.V")
r("born[q] = 1; c.off[q] = c.r.random(3)", "born[q] = 1; c.off[q] = c.r.random(3); c.el[q] = big * .5 ** (q // 2)")
r("e.big = big;", "e.big = big; e.l = L8(*c.el);")
r("st = e.stem * (1.0 + 0.7 * s.late)", "st = e.stem * (1.0 + 0.7 * s.late + 0.9 * s.free)")
# --- 5 parcels: as deep as the cap, more of them when it goes flat
r("rad: wp.array(dtype=float)):\n    \"\"\"the hot parcels", "rad: wp.array(dtype=float), many: float):\n    \"\"\"the hot parcels")
r("    c = x[i]\n    r2 = c[0] * c[0] + c[1] * c[1]\n    u = s.om", "    c = x[i]; here = s.flat * wp.clamp(many - float(i), 0.0, 1.0); thin = wp.min(1.0, 1.33 * s.b / s.a)\n    r2 = c[0] * c[0] + c[1] * c[1]\n    u = s.om")
r("d = c - x[m]; l = wp.length(d); need = APART * (LOOSE + (1.0 - LOOSE) * s.roll) * (rel[i] + rel[m])", "d = c - x[m]; l = wp.length(wp.vec3(d[0], d[1], d[2] * thin)); need = APART * (LOOSE + (1.0 - LOOSE) * s.roll) * (rel[i] * here + rel[m] * s.flat * wp.clamp(many - float(m), 0.0, 1.0))")
r("    R = wp.length(c); lim = 1.0 - rel[i] * deep[i]\n    if R > lim: c -= c / R * (R - lim) * (1.0 - wp.exp(-s.dt * 5.0 * s.om))\n",
  "    lz = 1.0 - rel[i] * deep[i]; lx = 1.0 - rel[i] * s.flat * deep[i]; R = wp.length(wp.vec3(c[0] / lx, c[1] / lx, c[2] / lz))\n    if R > 1.0: c -= c * (1.0 - 1.0 / R) * (1.0 - wp.exp(-s.dt * 5.0 * s.om))\n    R = wp.length(c)\n")
r("    rad[i] = rel[i] * s.a\n", "    rad[i] = rel[i] * s.a * here\n")
r("        c.cap = dict(x=f32(x, wp.vec3)", '''        # more places for a flat cap: they wait with no size
        r2 = np.random.default_rng(seed + 700); M_ = 9 * N; x2 = r2.normal(size=(M_, 3)); x2 *= (.9 * r2.random(M_) ** (1 / 3) / np.linalg.norm(x2, axis=1))[:, None]; x2[:, 2] *= .6
        c.N0 = N; x = np.r_[x, x2]; c.rel = np.r_[c.rel, r2.uniform(o.r0, o.r1, M_)]; N += M_
        c.air = np.random.default_rng(seed + 800).random(3)
        c.cap = dict(x=f32(x, wp.vec3)''')
r("        edges = [0, len(rel) * 6 // 10, len(rel) * 9 // 10, len(rel)]\n        for a, b in zip(edges[:-1], edges[1:]):\n            K = int(2 * reach * rel[b - 1] / s.h) + 2",
  "        N = c.N0; edges = [0, N * 6 // 10, N * 9 // 10, N] + [N + (e_ + 1) * N for e_ in range(9)]\n        for a, b in zip(edges[:-1], edges[1:]):\n            if a >= c.many: break\n            K = int(2 * reach * rel[a:b].max() / s.h) + 2")
r("C = c.cap; wp.launch(ride, C['x'].shape, [s, e, C['x'], C['rel'], C['deep'], C['rot'], C['q'], C['at'], C['rad']])", "C = c.cap; c.many = min(10. * c.N0, c.N0 * s.flat ** -1.6); wp.launch(ride, C['x'].shape, [s, e, C['x'], C['rel'], C['deep'], C['rot'], C['q'], C['at'], C['rad'], c.many])")
r("c.give(s, c.cap, s.a, 5000., c.P, c.Q)", "c.give(s, c.cap, s.a * s.flat, 5000., c.P, c.Q)")
# --- 6 dust from the ground: none to take before the draught is there; the wave comes later and weaker from a height
r("return 300 * float(np.interp(g, x * x * (3 - 2 * x), x))", "return 300 * float(np.interp(g, x * x * (3 - 2 * x), x)) * s.pull")
i = s.index("def front(t):"); j = s.index("@wp.struct\nclass Ft:")
s = s[:i] + '''def front(t):
    """how far the dust has run, how quick, how deep it is: chosen numbers; from a height the wave comes later and starts at the point below"""
    q = max(0., t - 1 - LAW.late); near = 380 * (1 - LAW.lift) + 120 * LAW.lift; far = 1020
    return near + (far - near) * (1 - math.exp(-q / 8)), (far - near) / 8 * math.exp(-q / 8) * (t > 1 + LAW.late or LAW.lift == 0), FDEEP * (.55 + .45 * (1 - math.exp(-t / 12))) * (1 - .55 * LAW.lift)

''' + s[j:]
r("o1: wp.vec3; loss: float", "o1: wp.vec3; loss: float; bare: float; draw: float")
r("u += FDRAW * air(", "u += FDRAW * f.draw * air(")
r("0.7 + 3.0 * wp.smoothstep(0.55, 1.05, r / R)", "0.35 + 0.9 * wp.smoothstep(0.55, 1.05, r / R)")
r("wp.smoothstep(0.28, 0.5, w)\n", "wp.smoothstep(0.28 + f.bare, 0.5 + f.bare, w)\n")
r("f.loss = float(np.interp(c.t, [8, 30], [0, 1 / 26]))", "f.loss = float(np.interp(c.t, [8, 30], [0, 1 / 90])) * (1 + LAW.lift); f.bare = .12 * LAW.lift; f.draw = 1 - .7 * sm(18, 45, c.t)")
# --- 7 colour: soil in the cap
r("wp.vec3(0.95, 0.93, 0.90), look.tap(wt, p)) * (1.0 - m)", "wp.lerp(s.clean, wp.vec3(0.95, 0.93, 0.90), s.pale * wp.smoothstep(-0.6, 0.9, (Z - s.zc) / s.b)), look.tap(wt, p)) * (1.0 - m)")
# --- 8 run
i = s.index('if __name__ == "__main__":'); s = s[:i] + open('main_part.py').read()
open('j.py', 'w').write(s)
# ---------- round A ----------
s = open('j.py').read()
# the crown by numbers: height of the smoke on the axis over that half way out, in half heights; a smooth cap has .13
r("            G, Q = c.og.numpy(), c.od.numpy(); h = p[5] / NZ;", """            G, Q = c.og.numpy(), c.od.numpy(); h = p[5] / NZ
            zz = (G * h > .15); hm = np.where(zz.any(2), NZ - np.argmax(zz[:, :, ::-1], 2), 0) * h; xy = (np.arange(NX) - HX) * h; rr_ = np.hypot(*np.meshgrid(xy, xy, indexing='ij')) / p[1]
            x_ = c.cap['x'].numpy()[:c.N0]; print(f"crown {t:g}: {(np.median(hm[rr_ < .15]) - np.median(hm[(rr_ > .45) & (rr_ < .55)])) / p[2]:+.2f} top over law {(hm.max() - p[0]) / p[2]:+.2f}; parcels at the pole {int(((np.hypot(x_[:, 0], x_[:, 1]) < .25) & (x_[:, 2] > .3)).sum())}", flush=True)
            h = p[5] / NZ;""")
r("    w = stir(wp.vec3(c[0] * s.a / s.h + HX, c[1] * s.a / s.h + HX, (s.zc + c[2] * s.b) / s.h - 0.5), s, e)\n    # two", """    w = stir(wp.vec3(c[0] * s.a / s.h + HX, c[1] * s.a / s.h + HX, (s.zc + c[2] * s.b) / s.h - 0.5), s, e)
    if POLE > 0.0:                                           # the stagnation point on top holds nothing for long: what comes up the axis tips over to its own side
        f0 = float(i) * 2.39996; u += s.om * POLE * wp.smoothstep(0.1, 0.5, c[2]) * (1.0 - wp.smoothstep(0.25, 0.6, r0)) * wp.vec3(wp.cos(f0), wp.sin(f0), -0.3)
    # two""")
r("SUCK, GUST = [", "SUCK, GUST, POLE, DIRTY, BULGE, EDGE = [").__class__ if False else None
s = s.replace("SUCK, GUST = [", "SUCK, GUST, POLE, DIRTY, BULGE, EDGE = [").replace("dict(SUCK=.25, GUST=2.5)", "dict(SUCK=.25, GUST=2.5, POLE=2., DIRTY=1., BULGE=1., EDGE=.12)")

# A1 soil is carried, not painted: the stem brings it up the middle, some parcels are full of it, others clean
r("head: float; zf: float;", "head: float; zf: float; dirty: float; w1: wp.vec4; w2: wp.vec4;")
r("    s.free = LAW.lift;", "    s.dirty = DIRTY * LAW.soil; s.w1 = wp.vec4(0., 0., 0., 0.); s.w2 = wp.vec4(0., 0., 0., 0.); s.free = LAW.lift;")
r("dirt = np.array([.66, .55, .45])", "dirt = np.array([.90, .84, .77])")
r("s.om * (1.5 * (1.0 - wp.smoothstep(0.65, 0.95, R)) + 3.0", "s.om * (1.5 * (1.0 - wp.smoothstep(0.65, 0.95, R)) * (1.0 - (0.97 - 0.12 * wp.smoothstep(-0.5, 0.8, zn) * s.late) * s.dirty) + 3.0")
r("    u = p / (5.0 * s.rs) + wp.vec3(0.0, 0.0, -e.clock)\n", """    if s.dirty > 0.0 and e.lumps > 0.0:
        own = wp.smoothstep(0.35, 0.8, Q[i, j, k] / wp.max(P[i, j, k], 0.01)) * (0.55 + 0.45 * (1.0 - wp.smoothstep(-0.5, 0.7, zn)))      # low ones carry more
        w = (1.0 - wp.exp(-s.dt * 1.5 * s.om * (1.0 - 0.7 * s.late))) * wp.smoothstep(0.5, 1.0, P[i, j, k]) * wp.smoothstep(0.5, 1.0, s.roll)
        du += w * (s.dirty * own * g - du)
        # round the cap only what rides in its vapour stays; the stem goes on beneath
        du *= wp.exp(-s.dt * 6.0 * s.om * s.roll * (1.0 - wp.smoothstep(0.35, 0.85, g)) * wp.smoothstep(-1.25, -0.95, zn) * (1.0 - wp.exp(-(p[0] * p[0] + p[1] * p[1]) / (3.0 * s.rs * s.rs))))
    u = p / (5.0 * s.rs) + wp.vec3(0.0, 0.0, -e.clock)
""")
r("    od[i, j, k] = kd * d * (1.0 - 0.7 * q[0])\n", "    od[i, j, k] = kd * d * (1.0 - 0.7 * q[0] * (1.0 - 0.8 * s.dirty))\n")
# soil in the cap is darker than the thin dust outside, and light does not wander far in it
r("+ wp.vec3(0.74, 0.66, 0.57) * m\n", "+ wp.lerp(wp.vec3(0.74, 0.66, 0.57), wp.lerp(wp.vec3(0.34, 0.285, 0.24), wp.vec3(0.75, 0.635, 0.52), look.tap(wt, p)), s.dirty * look.tap(soilg, p)) * m\n")
r("dust: wp.array3d(dtype=float), th: wp.array3d(dtype=float), sun: wp.array3d(dtype=float), sky: wp.array3d(dtype=float), lit:", "dust: wp.array3d(dtype=float), th: wp.array3d(dtype=float), soilg: wp.array3d(dtype=float), sun: wp.array3d(dtype=float), sky: wp.array3d(dtype=float), lit:")
r("s, c.tau, c.od, c.th, sun, sky, lit,", "s, c.tau, c.od, c.th, c.inc, sun, sky, lit,")
r("v: wp.array3d(dtype=float), th: wp.array3d(dtype=float), T0: float, wt: wp.array3d(dtype=float)):\n    i, j, k = wp.tid()\n    q = m[i, j, k]; d = q[3];", "v: wp.array3d(dtype=float), th: wp.array3d(dtype=float), inc: wp.array3d(dtype=float), T0: float, wt: wp.array3d(dtype=float)):\n    i, j, k = wp.tid()\n    q = m[i, j, k]; d = q[3]; inc[i, j, k] = wp.min(1.0, q[0]);")
r("c.og, c.od, c.tau, c.th, core_k", "c.og, c.od, c.tau, c.th, c.inc, core_k")
r("c.og, c.od, c.tau, c.th = [z(float) for _ in range(4)]", "c.og, c.od, c.tau, c.th, c.inc = [z(float) for _ in range(5)]")
r("(0.85 * wp.exp(-so) + 0.25 * wp.exp(-0.12 * so)) + wp.vec3(0.40, 0.47, 0.66) * (0.35 + 0.65 * wp.exp(-0.25 * k))\n            b = ", "(0.85 * wp.exp(-so) + 0.25 * (1.0 - 0.5 * m * s.dirty) * wp.exp(-0.12 * so)) + wp.vec3(0.40, 0.47, 0.66) * (0.35 - 0.10 * s.dirty * s.drops + 0.65 * wp.exp(-0.25 * k))\n            b = ")
# A3 the stem is thick here and thin there: the draught widens and narrows along its way, and what follows the streamlines with it
r("@wp.func\ndef air(p: wp.vec3, s: S):", """@wp.func
def girth(z: float, s: S):
    """ + '"""the stem\'s thickness along its way: two waves that climb, a collar in two starts of three, a waist under the cap"""' + """
    q = (z - s.w1[3]) / s.rs; b = 1.0 + s.w1[0] * wp.sin(q / 2.6 + s.w1[1]) + s.w1[0] * wp.sin(q / 1.13 + s.w1[2]) * wp.sin(q / 4.1 + 2.0 * s.w1[1])
    c = (z - s.w2[0]) / (0.9 * s.rs); w = (z - s.w2[2]) / (0.45 * s.b)
    return wp.max(0.5, b + s.w2[1] * wp.exp(-c * c) - s.w2[3] * wp.exp(-w * w))

@wp.func
def air(p: wp.vec3, s: S):""")
r("        rr = s.rs * 1.5 if q == 0 else 0.55 * s.a\n", "        gi = girth(p[2], s) if q == 0 else 1.0; rr = s.rs * 1.5 * gi if q == 0 else 0.55 * s.a\n")
r("        u += wp.vec3(-0.5 * p[0] * W * dg * f,", "        if q == 0:                                           # along the streamlines r / girth stays\n            lean = (girth(p[2] + e, s) - gi) / (e * gi) * W * g0 * e0; u += wp.vec3(p[0] * lean, p[1] * lean, 0.0)\n        u += wp.vec3(-0.5 * p[0] * W * dg * f,")
r("        Dz = np.zeros(NZ); Dt = np.zeros(NZ)\n", """        Dz = np.zeros(NZ); Dt = np.zeros(NZ)
        rg = np.random.default_rng(o.seed + 900).random(5); on_ = BULGE * sm(.9 * ROLL, 2.5 * ROLL, c.t); c.zg = getattr(c, 'zg', 0.) + .55 * s.W * dt       # the waves climb slower than the dust
        s.w1 = wp.vec4(.13 * on_, 6.283 * rg[0], 6.283 * rg[1], c.zg); low_ = s.zc - 1.05 * s.b
        s.w2 = wp.vec4(low_ * (.72 + .2 * rg[3]), (.75 if rg[2] < .67 else 0.) * on_, low_ + .1 * s.b, .3 * on_)
""")
# A4 foot in heaps; a flat cap keeps its edge
r("deep = (1.5 * wp.smoothstep(0.25, 0.8, w) + 0.1) * f.H", "deep = (2.5 * wp.smoothstep(0.42, 0.75, w) + 0.12) * f.H")
r("[0, 1 / 90])) * (1 + LAW.lift)", "[0, 1 / 160])) * (1 + 1.8 * LAW.lift)")
r("(s.om * CRISP * s.roll + s.edge0) * 4.0", "(s.om * CRISP * s.roll + s.edge0 + EDGE * (1.0 - s.flat) * s.roll) * 4.0")
# ---------- joining ----------
r("s.bell = BELL * sm(", "s.lc = LC / LAW.L; s.bell = BELL * (1 - sm(.4, 1.1, LAW.hr)) * sm(")     # a ball that hangs free has no skirt from the ground
r("    e0: float; last: float;", "    lc: float; e0: float; last: float;")
r("if p[2] > LC / AIRL - 1.7 * R_: lev = LC / AIRL + R_", "if p[2] > s.lc - 1.7 * R_: lev = s.lc + R_")
# soot comes later: till about a t_R only the sharpest folds go dark
r("LIFE * wp.exp(VAR * (own - 0.5)))); out =", "LIFE * wp.exp(VAR * (own - 0.5)))); out =")
r("cut = wp.lerp(1.0, CUT, wp.smoothstep(0.2, 0.8, have))", "cut = wp.lerp(1.0, CUT, wp.smoothstep(0.2, 0.8, have)) - s.young")
r("s.lc = LC / LAW.L;", "s.lc = LC / LAW.L; s.young = EARLY * (1 - sm(EARLY0, EARLY1, q));"); r("    lc: float;", "    lc: float; young: float;")
r("BULGE, EDGE = [", "BULGE, EDGE, EARLY, EARLY0, EARLY1 = ["); r("EDGE=.12)", "EDGE=.12, EARLY=.1, EARLY0=.9, EARLY1=1.7)")
# a free ball leaves no skirt: what hangs beneath is eaten like everywhere else
r("low0 = (1.0 - wp.smoothstep(-1.0, -0.8, zn))", "low0 = s.skirt * (1.0 - wp.smoothstep(-1.0, -0.8, zn))")
r("low = 1.0 - wp.smoothstep(-0.7, -0.4, zn)\n", "low = s.skirt * (1.0 - wp.smoothstep(-0.7, -0.4, zn))\n")
r("s.lc = LC / LAW.L;", "s.lc = LC / LAW.L; s.skirt = 1 - sm(.4, 1.1, LAW.hr); s.dry = sm(2., 6., q);"); r("    lc: float;", "    lc: float; skirt: float; dry: float;")
# brown gas and soot thin out as air is mixed in, drops or none
r("body = wp.lerp(wp.vec3(0.20, 0.165, 0.15),", "body = wp.lerp(wp.lerp(wp.vec3(0.20, 0.165, 0.15), wp.vec3(0.62, 0.56, 0.50), s.dry),")
r("wp.lerp(wp.vec3(0.34, 0.285, 0.24), wp.vec3(0.75, 0.635, 0.52), look.tap(wt, p))", "wp.lerp(wp.vec3(0.34, 0.285, 0.24), wp.vec3(0.75, 0.625, 0.50), wp.max(s.dry, look.tap(wt, p)))")
# colour of fire: the temperature carried is spread from pale crest to a red edge (colour only: what burns and when is settled elsewhere)
r("def burn(q: float):\n    return q * wp.smoothstep(B0, B1, q)", "def burn(q: float):\n    return q * wp.smoothstep(C0, C1, q)")
r("EARLY, EARLY0, EARLY1 = [", "EARLY, EARLY0, EARLY1, C0, C1 = ["); r("EARLY1=1.7)", "EARLY1=1.7, C0=.45, C1=.95)")
# presentation: gas shut in a crease has given its heat to the soot around it, a crest has not: 12 looks round tell which (flat .5, crest less, crease more)
r("th[i, j, k] = burn(wp.min(1.0, sg[1] / wp.max(sg[0], 0.02)))", "th[i, j, k] = burn(wp.min(1.0, sg[1] / wp.max(sg[0], 0.02)) * shut(m, i, j, k, s.dim))")
r("@wp.kernel\ndef fields(", """@wp.func
def shut(m: wp.array3d(dtype=wp.vec4), i: int, j: int, k: int, dim: float):
    if dim <= 0.0 or m[i, j, k][1] < 0.02: return 1.0
    o = float(0.0)
    for n in range(2):
        d = 4 + 5 * n
        o += wp.min(1.0, at3(m, i - d, j, k)[0]) + wp.min(1.0, at3(m, i + d, j, k)[0]) + wp.min(1.0, at3(m, i, j - d, k)[0]) + wp.min(1.0, at3(m, i, j + d, k)[0]) + wp.min(1.0, at3(m, i, j, k - d)[0]) + wp.min(1.0, at3(m, i, j, k + d)[0])
    return 1.0 - dim * wp.smoothstep(DLO, DHI, o / 12.0)

@wp.kernel
def fields(""")
r("s.lc = LC / LAW.L;", "s.lc = LC / LAW.L; s.dim = DIM * (1 - sm(6., 9., t));"); r("    lc: float;", "    lc: float; dim: float;")
r("C0, C1 = [", "C0, C1, DIM, DLO, DHI = ["); r("C0=.45, C1=.95)", "C0=.5, C1=.75, DIM=.3, DLO=.4, DHI=.85)")
r("TONE=.8", "TONE=.5")
open('j.py', 'w').write(s)
