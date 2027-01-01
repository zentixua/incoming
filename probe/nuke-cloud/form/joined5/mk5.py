"""j.py (joined5) from joined4's: lengths I chose in units of R = 70 m Y^.4, times in t_R = sqrt(R/g)"""
s = open('base.py').read()
def r(a, b, n=1):
    global s
    assert s.count(a) == n, (s.count(a), a[:90]); s = s.replace(a, b)
# units
r("STEM = .15\n", "STEM = .15; Y0 = 15.; R_ = 70 * Y0 ** .4; TR = math.sqrt(R_ / 9.81); AIRL = 1.   # AIRL: real metres in one of the program's, for the level where air's water condenses\nB0, B1, WHITE, EDGE0, QUICK, SINK, RAGS, SOOT, BTOP, BLOW, BHOT, CREASE, HILL, BLOOM = [float(os.environ.get(k, v)) for k, v in dict(B0=.52, B1=.72, WHITE=.6, EDGE0=1.5, QUICK=1.2, SINK=0., RAGS=.8, SOOT=1.2, BTOP=.5, BLOW=1.3, BHOT=.78, CREASE=1.5, HILL=.65, BLOOM=1.).items()]\n")
r("LIFE=6.,", "LIFE=1.4,"); r("VAR=1.6", "VAR=2."); r("FLOOR=900.0", "FLOOR=3.83"); r("CUT=.45", "CUT=.45"); r("SZ0=.25", "SZ0=.36"); r("COLD=2.2", "COLD=10."); r("WET=9.0", "WET=1.96"); r("FRESH=4.", "FRESH=18.")
r("max(top * 1.14, FLOOR)", "max(top * 1.14, FLOOR * R_)")
i = s.index("s.bell = BELL * sm(.9"); j = s.index("    return s\n\n@wp.func\ndef outside")
s = s[:i] + '''q = t / TR; s.bell = BELL * sm(.2, .28, q) * (1 - sm(.9, 1.6, q)); s.zbell = s.zc - BTOP * s.b; s.cold = COLD / TR * sm(.15, .4, q); s.age = max(0., q - .44); s.gone = sm(1.3, 5., q); s.edge0 = EDGE0 * (1 - sm(.65, 1.3, q))
    s.par = sm(2.2, 3.6, q); s.white = WHITE * (1 - sm(.3, .62, q)); s.fresh = FRESH / TR; s.wet = WET * TR; s.sec = 1 / TR
    s.tone = TONE * (math.expm1(23587 / core_k(t)) / math.expm1(23587 / 2400)) ** (.35 + .45 * max(0., .65 - q) / .435)
''' + s[j:]
r("    bell: float; zbell: float;", "    par: float; white: float; fresh: float; wet: float; sec: float; bell: float; zbell: float;")
# a lump's own store of heat rides with the gas: noise twice as wide as the largest billow, in the same riding coordinates
r("cell: wp.array3d(dtype=float), o: wp.array3d(dtype=wp.vec3)):\n    b, a = wp.tid()", "cell: wp.array3d(dtype=float), lab: wp.array3d(dtype=float), o: wp.array3d(dtype=wp.vec3)):\n    b, a = wp.tid()")
r("u = stir(c, s, e); cr = float(1.0)\n", "u = stir(c, s, e); cr = float(1.0); own = float(0.0)\n")
r("                    b1 += sk.w[y] * sk.w[y] * tile(sk.nz, x)\n", "                    b1 += sk.w[y] * sk.w[y] * tile(sk.nz, x)\n                    if a1 == 0: own += sk.w[y] * sk.w[y] * tile(sk.nz, x * 0.5 + wp.vec3(0.37, 0.11, 0.73))\n")
r("    cell[i, j, k] = cr\n", "    cell[i, j, k] = cr; lab[i, j, k] = wp.clamp(0.5 + 2.5 * (own - MEAN), 0.0, 1.0) if own > 0.0 else 0.5\n")
r("sk.amp = SWELL * (1 - s.roll)", "sk.amp = SWELL * (1 - s.par)"); r("SWELL=.9", "SWELL=1.7"); r("/ l * .8\n", "/ l * QUICK\n")
r("SZ0 * 207 * .58 ** m", "SZ0 * R_ * .55 ** m"); r("SZ0 * s.a * .58 ** (q // 2)", "SZ0 * s.a * .55 ** (q // 2)")
r("b1 + 0.12 * float(a1)", "b1 + 0.07 * float(a1)")
r("sk.amp * f\n", "sk.amp * (f if f > 0.0 else SINK * f)\n")
# gas: parcels shape the cap only later; before that the heart is full and the riding billows make the relief
r("cell: wp.array3d(dtype=float), nz: wp.array3d(dtype=float), v:", "cell: wp.array3d(dtype=float), lab: wp.array3d(dtype=float), nz: wp.array3d(dtype=float), v:")
r("w = (1.0 - wp.exp(-s.dt * e.lumps * s.om)) * wp.smoothstep(0.6, 1.0, P[i, j, k])", "w = (1.0 - wp.exp(-s.dt * e.lumps * s.om)) * wp.smoothstep(0.6, 1.0, P[i, j, k]) * s.par")
r("g0 = wp.exp(-s.dt * e.lumps * s.om * (0.1 + 0.9 * s.lob)", "g0 = wp.exp(-s.dt * e.lumps * s.om * s.par * (0.1 + 0.9 * s.lob)")
r("g *= g0; ht *= g0\n    else:\n", """g *= g0; ht *= g0
        if s.par < 1.0:
            # how far out the smoke stands: hills and hollows that ride with the gas, 1.5 and .36 of the ball's radius
            hill = HILL * (0.55 * lab[i, j, k] + 0.45 * wp.clamp(0.5 + 1.6 * (cell[i, j, k] - MEAN), 0.0, 1.0)); own = ht / wp.max(g, 1.0e-3); w = (1.0 - wp.exp(-s.dt * e.lumps * s.om)) * (1.0 - wp.smoothstep(0.3 + hill, 0.45 + hill, R)) * (1.0 - s.par); g += w * (1.0 - g)
            g *= wp.exp(-s.dt * s.om * (1.0 - s.par) * (CREASE * (1.0 - wp.smoothstep(0.2, 0.4, cell[i, j, k])) * wp.smoothstep(0.75, 0.95, R) + 10.0 * wp.smoothstep(0.72 + hill, 0.86 + hill, R)) * (1.0 - low0)); ht = own * g
    else:
""")
# bell: hangs from the ball's underside, rounded, narrows to the stem, ragged
i = s.index("    if s.bell > 0.0:\n"); j = s.index("    du *= wp.exp(-s.dt * s.W / (6.0 * s.rs)")
s = s[:i] + '''    if s.bell > 0.0 and p[2] < s.zbell + 0.5 * s.b:
        rr = wp.sqrt(p[0] * p[0] + p[1] * p[1]); yb = wp.vec3(p[0], p[1], p[2] - s.zbell) / s.a
        rag = 0.9 * (tile(nz, yb / 2.2 + wp.vec3(0.3, 0.1, 0.7)) - 0.4) + 0.6 * (tile(nz, yb / 0.9 + wp.vec3(0.6, 0.2, 0.1)) - 0.4)
        uu = (s.zbell - p[2]) / (BLOW * s.b) - 0.35 * rag
        rb = s.a * (0.40 + 0.42 * wp.sin(3.1416 * wp.clamp(0.05 + 0.95 * uu, 0.0, 1.0)) + 0.35 * rag) * wp.sqrt(wp.clamp((1.12 - uu) / 0.3, 0.0, 1.0))
        inn = wp.clamp((rb - rr) / (0.06 * s.a), 0.0, 1.0) * wp.smoothstep(0.0, 0.08, uu)
        w = (1.0 - wp.exp(-s.dt * 18.0 * s.sec * s.bell)) * inn
        push = s.bell * wp.smoothstep(1.0, 1.5, rr / s.rs) * (1.0 - wp.smoothstep(1.2, 1.5, rr / s.a)) * wp.smoothstep(0.0, 0.1, uu); du *= wp.exp(-s.dt * 6.0 * push)
        g += w * (1.0 - g); ht += w * (wp.max(ht, BHOT * g) - ht)
        g0 = wp.exp(-s.dt * 9.0 * s.sec * push * (1.0 - inn) * wp.smoothstep(1.02, 1.1, R)); g *= g0; ht *= g0
''' + s[j:]
# heat
i = s.index("        own = Q[i, j, k] / wp.max(P[i, j, k], 0.01); lump"); j = s.index("        ht = q1 * g\n")
s = s[:i] + '''        own = wp.lerp(lab[i, j, k], Q[i, j, k] / wp.max(P[i, j, k], 0.01), s.par); lump = wp.max(1.0 - s.par, wp.smoothstep(0.1, 0.5, P[i, j, k])); bell = (1.0 - wp.smoothstep(-1.1, -0.9, zn)) * (1.0 - wp.smoothstep(0.4, 1.0, s.age))
        have = wp.exp(-s.age / (LIFE * wp.exp(VAR * (own - 0.5)))); out = 1.0 - wp.smoothstep(0.2, 0.4, have)   # a lump whose store is spent goes out whole and soon
        cut = wp.lerp(1.0, CUT, wp.smoothstep(0.2, 0.8, have))
        fold = (1.0 - wp.smoothstep(cut - 0.2, cut + 0.08, cell[i, j, k])) * (1.0 - 0.6 * bell)
        big = s.par * (1.0 - wp.smoothstep(0.1, 0.6, P[i, j, k])) * wp.smoothstep(0.6, 0.8, R) * (1.0 - wp.smoothstep(1.0, 1.1, R))
        open = wp.smoothstep(0.0, 0.15, bare); q1 = ht / wp.max(g, 1.0e-3)
        q1 *= wp.exp(-s.dt * s.cold * ((DEAD + fold + big) * open + out * (0.3 + 0.7 * open)))
        q1 += (1.0 - wp.exp(-s.dt * s.fresh * lump * (1.0 - fold) * (1.0 - big) * (1.0 - out) * (1.0 - 0.7 * s.roll))) * (wp.max(q1, (0.64 + 0.36 * have) * wp.lerp(1.0, BHOT, bell)) - q1)
''' + s[j:]
r("lev = LC + 450.0 * (0.5 - tile(nz, p / 1400.0)) + 250.0 * (0.5 - tile(nz, p / 500.0))", "lev = LC / AIRL + R_ * (2.18 * (0.5 - tile(nz, p / (6.8 * R_))) + 1.21 * (0.5 - tile(nz, p / (2.4 * R_))))")
r("-s.dt / WET * wp.smoothstep(0.0, 250.0, p[2] - lev)", "-s.dt / s.wet * wp.smoothstep(0.0, 1.21 * R_, p[2] - lev)")
# blocks woken only when smoke is five cells from them
r("        top[on[b][0], on[b][1], on[b][2]] = 1.0\n", "        for m in range(8):\n            top[wp.clamp(i - 5 + 10 * (m & 1), 0, NX - 1) / 8, wp.clamp(j - 5 + 10 * ((m >> 1) & 1), 0, NX - 1) / 8, wp.clamp(k - 5 + 10 * (m >> 2), 0, NZ - 1) / 8] = 1.0\n        top[on[b][0], on[b][1], on[b][2]] = 1.0\n")
i = s.index("    for a in range(-1, 2):\n        for b in range(-1, 2):\n            for c in range(-1, 2):\n                if i + a >= 0"); j = s.index("    if k <= zs:\n"); s = s[:i] + "    y = t[i, j, k]\n" + s[j:]
r("    if g > 0.0: t[i / 8, j / 8, k / 8] = 1.0\n", "    if g > 0.0:\n        for m in range(8): t[wp.clamp(i - 5 + 10 * (m & 1), 0, NX - 1) / 8, wp.clamp(j - 5 + 10 * ((m >> 1) & 1), 0, NX - 1) / 8, wp.clamp(k - 5 + 10 * (m >> 2), 0, NZ - 1) / 8] = 1.0\n")
r("        bare = (6.0", "        bare = (9.0 - at3(src, i, j, k + (8 if zn > 0.0 else -8))[0] - at3(src, i, j + (8 if p[1] > 0.0 else -8), k)[0] - at3(src, i + (8 if p[0] > 0.0 else -8), j, k)[0]")
# light: gas either burns or is smoke; what is mixed half does not glow
r("@wp.kernel\ndef fields(", "@wp.func\ndef burn(q: float):\n    return q * wp.smoothstep(B0, B1, q)\n\n@wp.kernel\ndef fields(")
r("(T0 - 288.0) * q[1] / wp.max(q[0], 0.02)))", "(T0 - 288.0) * burn(wp.min(1.0, q[1] / wp.max(q[0], 0.02)))))")
r("th[i, j, k] = wp.min(1.0, q[1] / wp.max(q[0], 0.02)) *", "sg = 2.0 * q; sg += at3(m, i - 1, j, k); sg += at3(m, i + 1, j, k); sg += at3(m, i, j - 1, k); sg += at3(m, i, j + 1, k); sg += at3(m, i, j, k - 1); sg += at3(m, i, j, k + 1); th[i, j, k] = burn(wp.min(1.0, sg[1] / wp.max(sg[0], 0.02))) *")
r("for a in range(8):\n        x = 4 * i", "for a in range(8):\n        x = 4 * i")
# no parcels are laid while they have no say; eddies slower than a fiftieth of a cell a step are left out
r("if o.lumps: c.P.zero_(); c.Q.zero_(); c.give(", "if o.lumps and s.par > 0: c.P.zero_(); c.Q.zero_(); c.give(")
r("        for t in range(2):\n            q = 2 * m + t\n            u += tilev", "        if s.par < 1.0 and g * s.dt < 0.05 * s.h: continue\n        for t in range(2):\n            q = 2 * m + t\n            u += tilev")
r("(T0 - 288.0) * f[1] / f[0])", "(T0 - 288.0) * burn(wp.min(1.0, f[1] / f[0])))")
r("wp.vec3(T, wp.pow(T, 1.23), wp.pow(T, 1.72))", "wp.vec3(T, wp.pow(T, 1.1), wp.pow(T, 1.3))")
r("    em = tone(em, s.tone)\n", "    Yw = wp.max(em[0], wp.max(em[1], em[2])); em = tone(wp.lerp(em, Yw * wp.vec3(1.0, 0.96, 0.85), s.white), s.tone)\n")
r("    for w, k in ((.14, .06)" if False else "for w, k in ((.14, .06), (.14, .22), (.16, .7)))", "for w, k in ((.14, .06), (.14 * BLOOM * (.2 + .8 * c.seen), .22), (.16 * BLOOM * (.2 + .8 * c.seen), .7)))")
# glow is cut at the middle of a cell's fill, not at its last trace: no steps of the grid on the white edge
r("            if full > 0.01: em += a *", "            if full > 0.01: em += a * wp.smoothstep(0.05, 0.5, e / s.e0) *")
r("    par: float; white", "    e0: float; par: float; white"); r("kd = 40 / (2 * s.rs) / 113\n", "kd = 40 / (2 * s.rs) / 113; s.e0 = .5 * kg * s.h\n")
# plumbing
r("c.cell = z(float);", "c.cell = z(float); c.lab = z(float);")
r("c.m, c.cell, c.v])", "c.m, c.cell, c.lab, c.v])"); r("c.P, c.Q, c.cell, c.noise,", "c.P, c.Q, c.cell, c.lab, c.noise,")
# price: eddies on every other cell, and no noise where its answer is not asked
r("    u = stir(c, s, e); cr = float(1.0); own", "    u = stir(c, s, e) if s.par >= 1.0 else form.sampv(ue, (c - wp.vec3(0.5, 0.5, 0.5)) * 0.5); cr = float(1.0); own")
r("lab: wp.array3d(dtype=float), o: wp.array3d(dtype=wp.vec3)):\n    b, a = wp.tid()", "lab: wp.array3d(dtype=float), ue: wp.array3d(dtype=wp.vec3), o: wp.array3d(dtype=wp.vec3)):\n    b, a = wp.tid()")
r("@wp.kernel\ndef paths(", """@wp.kernel
def stirs(on: wp.array(dtype=wp.vec3i), s: S, e: Ed, o: wp.array3d(dtype=wp.vec3)):
    b, a = wp.tid(); i = on[b][0] * 4 + a / 16; j = on[b][1] * 4 + (a / 4) % 4; k = on[b][2] * 4 + a % 4
    o[i, j, k] = stir(wp.vec3(float(2 * i) + 0.5, float(2 * j) + 0.5, float(2 * k) + 0.5), s, e)

@wp.kernel
def paths(""")
r("c.lab = z(float);", "c.lab = z(float); c.ue = wp.zeros((NX // 2, NX // 2, NZ // 2), dtype=wp.vec3);")
r("        wp.launch(paths, full,", "        if s.par < 1: wp.launch(stirs, (n, 64), [on, s, e, c.ue])\n        wp.launch(paths, full,"); r("c.cell, c.lab, c.v])", "c.cell, c.lab, c.ue, c.v])")
r("wp.launch(wipe, full, [on, c.f]); wp.launch(wipe, full, [on, c.k])", "wp.launch(wipe, full, [on, c.f])")
r("    lev = LC", "    lev = float(1.0e9)\n    if p[2] > LC / AIRL - 1.7 * R_: lev = LC")
i = s.index("    deep = e.zs * 2.2"); j = s.index("    du = wp.max(du, (1.0 - push)")
s = s[:i] + "    deep = float(0.0)\n    if p[2] < 2.2 * e.zs + 2.0 * s.h:\n    " + s[i:j].replace("deep = e.zs", "    deep = e.zs") + s[j:]
# the skirt goes in rags, hole by hole, not as a veil
r("wp.lerp(1.0, s.gone, low)); g *= g0; ht *= g0\n", """wp.lerp(1.0, 0.25 * s.gone, low)); g *= g0; ht *= g0
    if s.gone > 0.0 and low > 0.0 and g > 0.0:
        rr = wp.sqrt(p[0] * p[0] + p[1] * p[1]); yb = wp.vec3(p[0], p[1], p[2] - s.zc) / R_
        g0 = wp.max(0.0, g - s.dt * s.sec * 4.5 * RAGS * s.gone * low * wp.smoothstep(1.0, 1.25, R) * (0.4 + 0.6 * wp.smoothstep(0.8, 1.8, rr / s.rs)) * wp.max(0.0, 3.0 * (0.6 * tile(nz, yb / 2.0) + 0.4 * tile(nz, yb / 0.8) - 0.3))) / g; g *= g0; ht *= g0
""")
r("have = wp.exp(-s.age / (LIFE * wp.exp(VAR * (own - 0.5))));", "have = s.last * wp.exp(-s.age / (LIFE * wp.exp(VAR * (own - 0.5))));")
r("e0: float; par: float; white", "e0: float; last: float; par: float; white"); r("s.par = sm(2.2, 3.6, q);", "s.par = sm(2.2, 3.6, q); s.last = 1 - sm(2.3, 3., q);")
# soot hides what burns behind it
r("og[i, j, k] = kg * q[0] * wp.lerp(1.0, 0.7,", "og[i, j, k] = kg * q[0] * wp.lerp(wp.lerp(SOOT, 1.0, s.roll), 0.7,")
# the eye gets used to the light within a quarter of t_R, never at once
r("c.seen = min(1., float((em[..., 0] > .5).sum()) * px * px / (math.pi * s.a * s.b) * 1.3)", "now = min(1., float(np.minimum(1, em[..., 0] / .7).sum()) * px * px / (math.pi * s.a * s.b) * 1.2); c.seen = now + (getattr(c, 'seen', now) - now) * math.exp(-(c.t - getattr(c, 'ts', c.t)) / (.25 * TR)); c.ts = c.t")
def diag(s):
    a = "                x = c.tr.numpy(); v = c.tv.numpy();"
    assert s.count(a) == 1
    return s.replace(a, "                y_ = c.cap['x'].numpy(); print('parcels move', f\"{np.linalg.norm(y_ - getattr(c, 'y_', y_), axis=1).mean() / max(1e-3, c.t + dt - getattr(c, 'ty', 0)) * s.a:.0f} m/s\"); c.y_ = y_; c.ty = c.t + dt\n" + a)
skip = lambda s: s.replace('        wp.synchronize(); q = time.perf_counter(); c.step(dt)', '''        if 'PROF' in os.environ and 47 <= c.n <= 84:
            if c.n == 48: wp.timing_begin(cuda_filter=wp.TIMING_KERNEL)
            if c.n == 84:
                T_ = {}
                for e_ in wp.timing_end(): T_[e_.name[:40]] = T_.get(e_.name[:40], 0) + e_.elapsed / 36
                print('PROF', ' | '.join(f'{k.split(" ")[-1][:24]} {v:.2f}' for k, v in sorted(T_.items(), key=lambda q: -q[1])[:12]), flush=True)
        wp.synchronize(); q = time.perf_counter(); c.step(dt)''').replace('if o.close and c.t < 14.3:', 'if o.close and c.t < 17.3 and c.n % CSKIP == 0:').replace('    SPARSE = int(os.environ', '    CSKIP = int(os.environ.get("CSKIP", 1)); SPARSE = int(os.environ')
open('j.py', 'w').write(skip(diag(s))); open('base2.py', 'w').write(skip(diag(open('base.py').read())))
