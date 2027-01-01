"""joined4 from joined3: crisp billows on the skin that ride the ring, bright bulges and dark creases, soot that is either fire or smoke, a bell left in the wake"""
d=open('base.py').read()
def r(a,b,n=1):
    global d
    assert d.count(a)==n,(d.count(a),a[:90]); d=d.replace(a,b)
new=dict(FLOOR=900.,SWELL=.55,SZ0=.30,COLD=2.2,ALL=.25,BELL=1.,DIM=.45,WARM=1.2,LC=1150.,WET=9.,CUT=.5)
r("KG=1.4).items()]","KG=1.4, "+", ".join(f"{k}={v}" for k,v in new.items())+").items()]"); r("FURROW, KG =","FURROW, KG, "+", ".join(new)+" =")
r("GAMMA=.3, TONE=1.5","GAMMA=.5, TONE=.8")
# the box is as tall as the young cloud needs: 3 m a cell in place of 7
r("max(top * 1.14, 2100.)","max(top * 1.14, FLOOR)")
# ---- billows: cells of the skin in coordinates that ride the known flow, two phases each of three sizes; where gas is hot its skin swells in the cells and sinks between them
r("@wp.kernel\ndef paths(on: wp.array(dtype=wp.vec3i), s: S, D: wp.array(dtype=float), Dz: wp.array(dtype=float), Dt: wp.array(dtype=float), e: Ed, o: wp.array3d(dtype=wp.vec3)):","""L6 = wp.types.vector(length=6, dtype=wp.float32)
@wp.struct
class Sk:
    nz: wp.array3d(dtype=float); x: wp.array4d(dtype=wp.vec3); off: wp.array(dtype=wp.vec3); w: L6; h0: L6; l: L6; amp: float

@wp.func
def at3(f: wp.array3d(dtype=wp.vec4), i: int, j: int, k: int):
    return f[wp.clamp(i, 0, NX - 1), wp.clamp(j, 0, NX - 1), wp.clamp(k, 0, NZ - 1)]

@wp.kernel
def paths(on: wp.array(dtype=wp.vec3i), s: S, D: wp.array(dtype=float), Dz: wp.array(dtype=float), Dt: wp.array(dtype=float), e: Ed, sk: Sk, m: wp.array3d(dtype=wp.vec4), cell: wp.array3d(dtype=float), o: wp.array3d(dtype=wp.vec3)):""")
r("    o[i, j, k] = s.dt * main_air(c, s, D, Dz, Dt, stir(c, s, e))","""    u = stir(c, s, e); cr = float(1.0)
    if sk.amp > 0.0:
        gx = at3(m, i - 3, j, k)[0] - at3(m, i + 3, j, k)[0]; gy = at3(m, i, j - 3, k)[0] - at3(m, i, j + 3, k)[0]; gz = at3(m, i, j, k - 3)[0] - at3(m, i, j, k + 3)[0]
        n = wp.vec3(gx, gy, gz); q = wp.length(n)
        if q > 0.05:
            f = float(0.0); cr = 1.0
            for a1 in range(3):
                b1 = float(0.0)
                for t in range(2):
                    y = 2 * a1 + t; x = (c + at4(sk.x, y, c)) * (sk.h0[y] * 0.188 / sk.l[y]) + sk.off[y]
                    b1 += sk.w[y] * sk.w[y] * tile(sk.nz, x)
                lm = sk.l[2 * a1]
                f += wp.sqrt(9.81 * lm) * (b1 - MEAN); cr = wp.min(cr, b1 + 0.12 * float(a1))
            u += n / q * wp.smoothstep(0.05, 0.5, q) * sk.amp * f
    cell[i, j, k] = cr
    o[i, j, k] = s.dt * main_air(c, s, D, Dz, Dt, u)""")
r("class S:\n","class S:\n    bell: float; zbell: float; cold: float\n")
r("    s.wm = 0.; s.drift = 0.\n","    s.wm = 0.; s.drift = 0.; s.bell = BELL * sm(.9, 1.3, t) * (1 - sm(2.2, 3.4, t)); s.zbell = s.zc - 1.25 * s.b; s.cold = COLD * sm(1., 2.6, t)\n")
r("c.T = wp.zeros((NX // 8,","c.sx = [wp.zeros((6, NX // 8, NX // 8, NZ // 8), dtype=wp.vec3) for _ in range(2)]; c.cell = z(float); c.sp = np.array([0., .5] * 3); c.so = np.random.default_rng(seed + 90).random((6, 3)); c.sh = np.full(6, float(given(1.)[5] / NZ)); c.sl = np.array([v for m in range(3) for v in (SZ0 * 207 * .58 ** m,) * 2]); c.fld = [wp.zeros((NX // 4, NX // 4, NZ // 4), dtype=float) for _ in range(2)]\n        c.T = wp.zeros((NX // 8,")
r("c.noise = f32(uneven(seed));","nz_ = uneven(seed); globals()['MEAN'] = float(nz_.mean()); c.noise = f32(nz_);")
r("c.X.reverse()\n","""c.X.reverse()
        sb = np.zeros(10)
        for q in range(6):                                # a billow lives as long as it takes to rise by its own size
            l = c.sl[q]; c.sp[q] += dt * SWELL * math.sqrt(9.81 * l) / l * .8
            if c.sp[q] >= 1: c.sp[q] %= 1; sb[q] = 1; c.so[q] = c.r2.random(3); c.sl[q] = SZ0 * s.a * .58 ** (q // 2); c.sh[q] = s.h
        wp.launch(ridex, c.sx[0].shape, [s, D, Dz, Dt, c.sx[0], L8(*sb), c.sx[1]]); c.sx.reverse()
        sk = Sk(); sk.nz = c.noise; sk.x = c.sx[0]; sk.off = wp.array(c.so.astype(np.float32), dtype=wp.vec3); sk.w = L6(*np.abs(np.sin(np.pi * c.sp))); sk.h0 = L6(*c.sh); sk.l = L6(*c.sl); sk.amp = SWELL * (1 - s.roll)
""")
r("        c.s = state(c.t, 1 / 12, o);","        c.r2 = np.random.default_rng(seed + 91); c.s = state(c.t, 1 / 12, o);")
r("[on, s, D, Dz, Dt, e, c.v]","[on, s, D, Dz, Dt, e, sk, c.m, c.cell, c.v]")
# ---- heat as sharp as the gas
r("q = wp.vec4(q0, f[1] / wp.max(f[0], 1.0e-4) * q0, 0.0,","ra = f[1] / wp.max(f[0], 1.0e-4); ra = wp.lerp(ra, wp.clamp(q[1] / wp.max(q[0], 0.05), 0.0, 1.0), wp.smoothstep(0.2, 0.6, f[0])); q = wp.vec4(q0, ra * q0, f[2] / wp.max(f[0], 1.0e-4) * q0,")
r("g = q[0]; ht = q[1]; du = q[3]","g = q[0]; ht = q[1]; du = q[3]; wet = wp.clamp(q[2] / wp.max(q[0], 1.0e-3), 0.0, 1.0)")
# ---- cold comes in by the folds
a=d.index("    bare = float(0.0)\n"); b=d.index("    # a cloud of drops ends sharply")
d=d[:a]+"""    if ht > 0.01:
        bare = (6.0 - at3(src, i - 4, j, k)[0] - at3(src, i + 4, j, k)[0] - at3(src, i, j - 4, k)[0] - at3(src, i, j + 4, k)[0] - at3(src, i, j, k - 4)[0] - at3(src, i, j, k + 4)[0]) / 6.0
        fold = 1.0 - wp.smoothstep(CUT - 0.22, CUT + 0.12, cell[i, j, k])
        big = (1.0 - wp.smoothstep(0.3, 0.9, P[i, j, k])) * wp.smoothstep(0.6, 0.8, R)
        own = wp.lerp(1.0, wp.exp(VAR * (1.0 - 2.0 * Q[i, j, k] / wp.max(P[i, j, k], 0.01))), wp.smoothstep(0.05, 0.3, P[i, j, k]))
        ht *= wp.exp(-s.dt * s.cold * own * (ALL + fold + 0.6 * big) * wp.smoothstep(0.02, 0.3, bare))
    # water condenses where the cold gas has climbed above its level, a patch here and a patch there
    lev = LC + 450.0 * (0.5 - tile(nz, p / 1400.0)) + 250.0 * (0.5 - tile(nz, p / 500.0))
    wet = 1.0 - (1.0 - wet) * wp.exp(-s.dt / WET * wp.smoothstep(0.0, 250.0, p[2] - lev) * (1.0 - wp.smoothstep(0.1, 0.35, ht / wp.max(g, 1.0e-3))))
"""+d[b:]
r("dst[i, j, k] = wp.vec4(g, wp.min(ht, g), 0.0, du)","dst[i, j, k] = wp.vec4(g, wp.min(ht, g), wet * g, du)")
r("Q: wp.array3d(dtype=float), nz:","Q: wp.array3d(dtype=float), cell: wp.array3d(dtype=float), nz:"); r("[on, s, e, c.P, c.Q, c.noise,","[on, s, e, c.P, c.Q, c.cell, c.noise,")
# ---- the bell: hot gas that the ball leaves behind in its wake
r("    g0 = wp.exp(-s.dt * s.om * e.out * wp.smoothstep(1.1, 1.5, R)); g *= g0; ht *= g0","""    low = 1.0 - wp.smoothstep(-0.7, -0.4, zn)
    g0 = wp.exp(-s.dt * s.om * e.out * wp.smoothstep(1.1, 1.5, R) * wp.lerp(1.0, s.roll, low)); g *= g0; ht *= g0
    if s.bell > 0.0:
        rr = wp.sqrt(p[0] * p[0] + p[1] * p[1]) / s.a; zz = (p[2] - s.zbell) / (0.6 * s.b); rag = 0.5 * (tile(nz, p / (2.2 * s.a) + wp.vec3(0.3, 0.1, 0.7)) - 0.4)
        w = (1.0 - wp.exp(-s.dt * 4.0 * s.bell)) * wp.clamp((0.95 + rag - wp.sqrt(rr * rr / 0.62 + zz * zz)) * 6.0, 0.0, 1.0)
        g += w * (1.0 - g); ht += w * (1.0 - ht)""")
# ---- picture: fire or smoke by temperature; hot gas is clear-ish, soot is not
r("v: wp.array3d(dtype=float), th: wp.array3d(dtype=float)):\n    i, j, k = wp.tid()\n    q = m[i, j, k]; d = q[3]","v: wp.array3d(dtype=float), th: wp.array3d(dtype=float), T0: float, wt: wp.array3d(dtype=float)):\n    i, j, k = wp.tid()\n    q = m[i, j, k]; d = q[3]; wt[i, j, k] = wp.clamp(q[2] / wp.max(q[0], 0.02), 0.0, 1.0)")
r("    og[i, j, k] = kg * q[0]","    og[i, j, k] = kg * q[0] * wp.lerp(1.0, 0.45, wp.smoothstep(1300.0, 2000.0, 288.0 + (T0 - 288.0) * q[1] / wp.max(q[0], 0.02)))")
r("c.tau, c.th])\n        sun","c.tau, c.th, core_k(c.t), c.wt])\n        wp.launch(lamps, c.fld[0].shape, [c.m, core_k(c.t), c.fld[0]])\n        for st_ in (1, 1, 2, 2): wp.launch(spread, c.fld[0].shape, [c.fld[0], st_, c.fld[1]]); c.fld.reverse()\n        sun")
r("c.cell = z(float);","c.cell = z(float); c.wt = z(float);")
r("@wp.kernel\ndef view(","""@wp.kernel
def lamps(m: wp.array3d(dtype=wp.vec4), T0: float, o: wp.array3d(dtype=float)):
    # the fire that shows: glowing gas that lies open, by blocks of four
    i, j, k = wp.tid(); y = float(0.0)
    for a in range(8):
        x = 4 * i + 1 + 2 * (a & 1); z = 4 * j + 1 + 2 * ((a >> 1) & 1); q = 4 * k + 1 + 2 * (a >> 2)
        f = at3(m, x, z, q)
        if f[1] > 0.02:
            open = 1.0 - (at3(m, x - 6, z, q)[0] + at3(m, x + 6, z, q)[0] + at3(m, x, z - 6, q)[0] + at3(m, x, z + 6, q)[0] + at3(m, x, z, q - 6)[0] + at3(m, x, z, q + 6)[0]) / 6.0
            y += tone(glow(288.0 + (T0 - 288.0) * f[1] / f[0]))[0] * f[0] * open
    o[i, j, k] = y / 8.0

@wp.kernel
def spread(f: wp.array3d(dtype=float), n: int, o: wp.array3d(dtype=float)):
    i, j, k = wp.tid(); y = float(0.0)
    for a in range(-1, 2):
        for b in range(-1, 2):
            for c in range(-1, 2):
                y += f[wp.clamp(i + a * n, 0, f.shape[0] - 1), wp.clamp(j + b * n, 0, f.shape[1] - 1), wp.clamp(k + c * n, 0, f.shape[2] - 1)]
    o[i, j, k] = y / 27.0

@wp.kernel
def view(wt: wp.array3d(dtype=float), fl: wp.array3d(dtype=float), """)
r("wp.launch(view, img.shape, [s,","wp.launch(view, img.shape, [c.wt, c.fld[0], s,")
r("wp.lerp(wp.vec3(0.24, 0.185, 0.165), wp.vec3(0.95, 0.93, 0.90), s.drops)","wp.lerp(wp.vec3(0.20, 0.165, 0.15), wp.vec3(0.95, 0.93, 0.90), look.tap(wt, p))")
r("(look.tap(lit, p) + m *","(WARM * 8.0 * look.tap(fl, wp.vec3((p[0] - 1.5) / 4.0, (p[1] - 1.5) / 4.0, (p[2] - 1.5) / 4.0)) * (1.0 - 0.0 * m) + look.tap(lit, p) + m *")
# ---- the eye adapts to the fire in sight
r("im = img.numpy(); em = hot.numpy()\n","im = img.numpy(); em = hot.numpy(); c.seen = min(1., float((em[..., 0] > .5).sum()) * px * px / (math.pi * s.a * s.b) * 1.3); im = (im - em) * (1 - DIM * c.seen) + em\n")
# ---- close frames
r('a.add_argument("--show", default="");','a.add_argument("--show", default=""); a.add_argument("--close", default="");')
r("        dt = 1 / o.sps if","""        if o.close and c.t < 14.3:
            import os; os.makedirs(o.close, exist_ok=True); W_ = max(620., form.rise(c.t) * 1.12); Image.fromarray(c.picture(-W_ / 2, W_, W_, 560, 8)).save(f"{o.close}/c-{round((c.t - 1) * 12):04d}.jpg", quality=92)
        dt = 1 / o.sps if""")
r("Image.fromarray(c.picture(-1680., 3360., 5040., 480, 20)).save(","(Image.fromarray(c.picture(-1680., 3360., 5040., 480, 20)) if c.t > 17 else Image.fromarray(c.picture(-1680., 3360., 5040., 960, 40)).resize((480, 720), Image.BOX)).save(")
open('j.py','w').write(d)
d=open('j.py').read()
r("FLOOR=900.","FRESH=2.5, LIFE=6., DEAD=.06, FLOOR=900."); r("KG, FLOOR,","KG, FRESH, LIFE, DEAD, FLOOR,")
# ---- a lump brings its own hot gas out to its skin; each has its own store, the poor ones go dark first, and as the store runs out the cold folds widen until only the hearts of cells glow
a=d.index("        fold = 1.0 - wp.smoothstep(CUT"); b=d.index("    # water condenses where")
d=d[:a]+"""        own = Q[i, j, k] / wp.max(P[i, j, k], 0.01); lump = wp.smoothstep(0.1, 0.5, P[i, j, k])
        have = wp.lerp(0.75, wp.exp(-s.age / (LIFE * wp.exp(VAR * (own - 0.5)))), lump)
        cut = wp.lerp(1.0, CUT, wp.smoothstep(0.1, 0.8, have))
        fold = 1.0 - wp.smoothstep(cut - 0.2, cut + 0.08, cell[i, j, k])
        big = (1.0 - wp.smoothstep(0.1, 0.6, P[i, j, k])) * wp.smoothstep(0.6, 0.8, R) * (1.0 - wp.smoothstep(1.0, 1.1, R))
        open = wp.smoothstep(0.02, 0.3, bare); q1 = ht / wp.max(g, 1.0e-3)
        q1 *= wp.exp(-s.dt * s.cold * (DEAD + fold + big) * open)
        q1 += (1.0 - wp.exp(-s.dt * FRESH * lump * (1.0 - fold) * (1.0 - big) * (1.0 - s.roll))) * (wp.max(q1, 0.45 + 0.55 * have if have > 0.15 else 0.0) - q1)
        ht = q1 * g
"""+d[b:]
r("zbell: float; cold: float","zbell: float; cold: float; age: float; tone: float")
r("s.cold = COLD * sm(1., 2.6, t)","s.cold = COLD * sm(1., 2.6, t); s.age = max(0., t - 2.); s.tone = TONE * (math.expm1(23587 / core_k(t)) / math.expm1(23587 / 2400)) ** .35")
r("(1 - sm(2.2, 3.4, t))","(1 - sm(3., 6., t))")
r("ht += w * (1.0 - ht)\"\"\"","") if 0 else None
r("g += w * (1.0 - g); ht += w * (1.0 - ht)\n    du","g += w * (1.0 - g); ht += w * (wp.max(ht, 0.85 * g) - ht)\n    du")
r("def tone(g: wp.vec3):","def tone(g: wp.vec3, kt: float):"); r("k = TONE * wp.pow(Y","k = kt * wp.pow(Y")
r("(1.0 - m * (1.0 - b)))","(1.0 - m * (1.0 - b)), s.tone)"); r("f[1] / f[0]))[0]","f[1] / f[0]), kt)[0]"); r("def lamps(m: wp.array3d(dtype=wp.vec4), T0: float,","def lamps(m: wp.array3d(dtype=wp.vec4), T0: float, kt: float,"); r("[c.m, core_k(c.t), c.fld[0]]","[c.m, core_k(c.t), s.tone, c.fld[0]]")
r("wp.lerp(1.0, 0.45, wp.smoothstep(1300","wp.lerp(1.0, 0.7, wp.smoothstep(1300")
open('j.py','w').write(d)
d=open('j.py').read()
# ---- the light of the fire is summed as light and pressed to the screen's range once, at the end; soot lets red through more than blue (absorption as 1/wavelength^2), so a thin veil over fire is orange and red, not grey
r("* wp.smoothstep(1200.0, 2000.0, 288.0 + (T0 - 288.0) * b)) + g)","* wp.smoothstep(1200.0, 2000.0, 288.0 + (T0 - 288.0) * b)))")
r("            em += T * a * g\n","            if full > 0.01: em += a * wp.cw_mul(glow(288.0 + (T0 - 288.0) * b) * (1.0 - m * (1.0 - b)), wp.vec3(T, wp.pow(T, 1.23), wp.pow(T, 1.72)))\n")
r("    img[r, c] = col + T *","    em = tone(em, s.tone)\n    img[r, c] = em + col + T *")
r("0.72 * l + L * (WARM * 8.0 * look.tap(fl, wp.vec3((p[0] - 1.5) / 4.0, (p[1] - 1.5) / 4.0, (p[2] - 1.5) / 4.0)) * (1.0 - 0.0 * m) +","0.72 * l + wp.vec3(1.0, 0.55, 0.22) * (WARM * 12.0 * look.tap(fl, wp.vec3((p[0] - 1.5) / 4.0, (p[1] - 1.5) / 4.0, (p[2] - 1.5) / 4.0))) + L * (")
r("LIFE=6.","LIFE=8."); r("CUT=0.5","CUT=.45")
# ---- the bell has its own store too
r("lump = wp.smoothstep(0.1, 0.5, P[i, j, k])","lump = wp.smoothstep(0.1, 0.5, P[i, j, k]); bell = (1.0 - wp.smoothstep(-1.1, -0.9, zn)) * (1.0 - wp.smoothstep(3.0, 7.0, s.age))")
r("have = wp.lerp(0.75, wp.exp(-s.age / (LIFE * wp.exp(VAR * (own - 0.5)))), lump)","have = wp.lerp(wp.exp(-s.age / 5.0), wp.exp(-s.age / (LIFE * wp.exp(VAR * (own - 0.5)))), lump); lump = wp.max(lump, bell)")
r("* (1.0 - s.roll))) * (wp.max(q1","* (1.0 - 0.7 * s.roll))) * (wp.max(q1")
open('j.py','w').write(d)
d=open('j.py').read()
r("FURROW * (1.0 - wp.smoothstep(0.0, 0.4, P[i, j, k])) * wp.smoothstep(0.5, 0.8, R));","FURROW * (1.0 - wp.smoothstep(0.0, 0.4, P[i, j, k])) * wp.smoothstep(0.5, 0.8, R) * (1.0 - low0));"); r("    # the ring's heart is fed","    low0 = (1.0 - wp.smoothstep(-1.0, -0.8, zn)) * (1.0 - s.roll)\n    # the ring's heart is fed")
open('j.py','w').write(d)
d=open('j.py').read()
# ---- where the bell's hot gas stands there is no dust: it pushes the raised layer aside (a 50 m coat of cold dust hid the whole bell)
r("rag = 0.5 * (tile(nz, p / (2.2 * s.a) + wp.vec3(0.3, 0.1, 0.7)) - 0.4)","rag = 0.5 * (tile(nz, p / (2.2 * s.a) + wp.vec3(0.3, 0.1, 0.7)) - 0.4) + 0.35 * (tile(nz, p / (0.9 * s.a) + wp.vec3(0.6, 0.2, 0.1)) - 0.4)")
r("rr * rr / 0.62 + zz * zz)) * 6.0, 0.0, 1.0)","rr * rr / 0.75 + zz * zz)) * 6.0, 0.0, 1.0); push = s.bell * wp.clamp((1.45 - wp.sqrt(rr * rr / 0.75 + zz * zz)) * 3.0, 0.0, 1.0); du *= wp.exp(-s.dt * 6.0 * push)")
r("    w = (1.0 - wp.exp(-s.dt * 4.0 * s.bell))","    w = (1.0 - wp.exp(-s.dt * 4.0 * s.bell))") 
r("    if s.bell > 0.0:\n        rr","    push = float(0.0)\n    if s.bell > 0.0:\n        rr")
r("    du = wp.max(du, wp.clamp((deep","    du = wp.max(du, (1.0 - push) * wp.clamp((deep")
r("VAR=1.","VAR=1.6"); r("LIFE=8.","LIFE=6."); r("FRESH=2.5","FRESH=4."); r("SWELL=0.55","SWELL=.9")
open('j.py','w').write(d)
d=open('j.py').read()
# ---- the draught's own core of dust stays inside the bell, and the bell is not torn off at once: it goes up with the stem as a torn skirt
r("push = s.bell * wp.clamp(","push = s.bell * wp.smoothstep(0.35, 0.6, rr) * wp.clamp(")
r("wp.lerp(1.0, s.roll, low)","wp.lerp(1.0, s.roll * s.roll * s.roll, low)"); r("* (1.0 - s.roll)\n    # the ring's","* (1.0 - s.roll * s.roll)\n    # the ring's")
open('j.py','w').write(d)
d=open('j.py').read()
r("wp.lerp(1.0, s.roll * s.roll * s.roll, low)","wp.lerp(1.0, wp.pow(s.roll, 8.0), low)"); r("* (1.0 - s.roll * s.roll)\n    # the ring's","* (1.0 - wp.pow(s.roll, 8.0))\n    # the ring's")
# ---- a young ball has an edge: what lies thin about it is gone at once, no glass shell
r("s.om * CRISP * s.roll * 4.0","(s.om * CRISP * s.roll + s.edge0) * 4.0"); r("s.age = max(0., t - 2.)","s.age = max(0., t - 2.); s.edge0 = 6. * (1 - sm(3., 6., t))"); r("age: float; tone: float","age: float; tone: float; edge0: float")
r("SZ0=0.3","SZ0=.25")
open('j.py','w').write(d)
d=open('j.py').read()
# ---- the torn bell thins out over some ten seconds, not in one
r("wp.lerp(1.0, wp.pow(s.roll, 8.0), low)","wp.lerp(1.0, s.gone, low)"); r("* (1.0 - wp.pow(s.roll, 8.0))\n    # the ring's","* (1.0 - s.gone)\n    # the ring's")
r("s.edge0 = 6.","s.gone = sm(9., 24., t) ** 1.5; s.edge0 = 6."); r("tone: float; edge0","tone: float; gone: float; edge0")
r("math.expm1(23587 / 2400)) ** .35","math.expm1(23587 / 2400)) ** (.35 if t > 3 else .35 + .2 * (3 - t) / 2)"); r("COLD * sm(1., 2.6, t)","COLD * sm(.7, 1.8, t)")
open('j.py','w').write(d)
d=open('j.py').read()
# ---- no raised layer where its depth is nothing (a film one cell thick lay on all the ground and showed as a dotted line)
r("wp.clamp((deep - p[2]) / (2.0 * s.h) + 0.5, 0.0, 1.0)","wp.smoothstep(0.0, s.h, deep) * wp.clamp((deep - p[2]) / (2.0 * s.h) + 0.5, 0.0, 1.0)")
r("* (1.0 - s.gone)\n    # the ring's","* (1.0 - 0.25 * s.gone)\n    # the ring's")
r("* (g - 0.4) *","* (g - 0.4 - 0.04 * s.edge0) *")
open('j.py','w').write(d)
d=open('j.py').read()
# ---- a leftover read outside a one-cell array put a film of rubbish on the lowest layer
r("    if k < E.shape[2]: d = wp.max(d, E[i, j, k])\n","")
r("            if c.t < 29.99 and na < 348: ","            if c.t < 29.99 and na % SPARSE: na += 1\n            elif c.t < 29.99 and na < 348: ")
r("            elif c.t > 29.99 and (c.n - 348) % 5 == 0 and nb < 240:","            elif c.t > 29.99 and (c.n - 348) % 5 == 0 and nb < 240 and SPARSE == 1:")
r("    WIDE = float(","    SPARSE = int(os.environ.get('SPARSE', 1)); WIDE = float(")
open('j.py','w').write(d)
