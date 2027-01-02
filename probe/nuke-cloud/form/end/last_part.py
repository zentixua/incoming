# last_part.py IN OUT : done/j.py (or last-stem's) -> with the last pass of the fire, the soot and the light. The stem is not touched
import sys
s = open(sys.argv[1]).read()
def r(a, b, n=1):
    global s
    if s.count(a) != n: print('MISS', s.count(a), repr(a[:170])); return
    s = s.replace(a, b)
r("NZ = int(os.environ.get(\"RES\"", "os.environ.setdefault('LIFE', '1.45'); os.environ.setdefault('POLE', '4'); NZ = int(os.environ.get(\"RES\"")
r("LOB = [float", "BLIND, BLIND0, BLIND1, WB, EYE, LOBE, LMIX, LGAIN, FINE4, DRY0, DRY1, CROWN, CROWN0, CROWN1, UNE0, UNE1, SKY, FILL, SUNW, MANY, GLOW, SUNY, SIDE0, SIDE1, ACT, LEFT, SDEEP, TOPUP = [float(os.environ.get(k, v)) for k, v in dict(BLIND=1.2, BLIND0=.46, BLIND1=.67, WB=4., EYE=.6, LOBE=.9, LMIX=.6, LGAIN=3., FINE4=0., DRY0=1.1, DRY1=3.2, CROWN=1.6, CROWN0=5., CROWN1=10., UNE0=.2, UNE1=1.8, SKY=.75, FILL=.3, SUNW=1.25, MANY=.2, GLOW=2., SUNY=-.15, SIDE0=1.8, SIDE1=3.2, ACT=1.3, LEFT=.2, SDEEP=.25, TOPUP=1.6).items()]; LOB = [float")
r(" dim: float; skirt: float;", " dim: float; blind: float; side: float; skirt: float;")
# 1 the young ball blinds: no soot before its time, and the eye is still set for the day
r("s.lc = LC / LAW.L;", "s.lc = LC / LAW.L; s.blind = 1 - sm(BLIND0, BLIND1, q); s.side = sm(SIDE0, SIDE1, q);")
r("wp.smoothstep(HV0, HV1, have)); q1 =", "wp.smoothstep(HV0, HV1, have)) - BLIND * s.blind; q1 =")
r("    s.tone = TONE *", "    s.tone = (1 + WB * s.blind) * TONE *")
r("Yw * wp.vec3(1.0, 0.96, 0.85)", "Yw * wp.lerp(wp.vec3(1.0, 0.96, 0.85), wp.vec3(1.0, 0.99, 0.96), s.blind)")
r("im = (im - em) * (1 - DIM * c.seen) + em", "im = (im - em) * (1 - (DIM + (EYE - DIM) * s.blind) * c.seen) + em")
# 2 what a lump has to burn is unlike from lobe to lobe: a field laid in the gas at the start and carried with it, never born anew
r("off: wp.array(dtype=wp.vec3); w: L6;", "off: wp.array(dtype=wp.vec3); far: wp.array4d(dtype=wp.vec3); hf: float; of: wp.vec3; lean: wp.vec4; w: L6;")
r("                if a1 == 0: st = ow2 / ww\n", "                if a1 == 0: st = wp.lerp(ow2 / ww, tile(sk.nz, (c + at4(sk.far, 0, c)) * sk.hf + sk.of) - sk.lean[0] - sk.lean[1] * to[0] - sk.lean[2] * to[1] - sk.lean[3] * to[2], LMIX)\n")
r("wp.clamp(0.5 + 2.5 * (st - MEAN), 0.0, 1.0)", "wp.clamp(0.5 + LGAIN * (st - MEAN), 0.0, 1.0)")
r("0.7 * tile(sk.nz, x * 4.0 + wp.vec3(0.83, 0.29, 0.11)) - 1.7 * MEAN)", "FINE4 * tile(sk.nz, x * 4.0 + wp.vec3(0.83, 0.29, 0.11)) - (1.0 + FINE4) * MEAN)")
r("        sk = Sk(); sk.nz = c.noise;", "        if c.t < 4.5 * TR: wp.launch(ridex, c.far[0].shape, [s, D, Dz, Dt, c.far[0], L8(*[0.] * 10), c.far[1]]); c.far.reverse()\n        sk = Sk(); sk.far = c.far[0]; sk.hf = c.lobe_h; c.lean = lean(c) if c.lean is None or (c.n % 4 == 0 and c.t < 4.5 * TR) else c.lean; sk.lean = wp.vec4(*[float(v) for v in c.lean]); sk.of = wp.vec3(*[float(v) for v in c.lobe_o]); sk.nz = c.noise;")
r("        c.X = [wp.zeros((10,", "        c.far = [wp.zeros((1, NX // 8, NX // 8, NZ // 8), dtype=wp.vec3) for _ in range(2)]; c.lobe_o = np.random.default_rng(seed + 950).random(3); c.lobe_n = nz_; c.lobe_d = np.random.default_rng(1).normal(size=(4000, 3)); c.lobe_d /= np.linalg.norm(c.lobe_d, axis=1)[:, None]; c.lobe_h = float(given(1.)[5] / NZ * .188 / (LOBE * R_)); c.lean = None; c.X = [wp.zeros((10,")
r("def core_k(t):", """def lean(c):
    \"\"\"what the lobes' field has more of on one side of the ball than of the other, and its mean: taken off, so that no view finds only soot or only fire\"\"\"
    g = given(c.t); h = g[5] / NZ; x = c.far[0].numpy()[0]; d = c.lobe_d; p = np.column_stack([d[:, :2] * .85 * g[1] / h + NX / 2, (d[:, 2] * .85 * g[2] + g[3]) / h]); ok = p[:, 2] > 0
    u = np.clip((p - 3.5) / 8, 0, np.array(x.shape[:3]) - 1).round().astype(int); q = ((p + x[u[:, 0], u[:, 1], u[:, 2]]) * c.lobe_h + c.lobe_o) * c.lobe_n.shape[0]
    v = c.lobe_n[tuple((np.floor(q).astype(int) % c.lobe_n.shape[0]).T)]; A = np.column_stack([np.ones(len(d)), d])[ok]; return np.linalg.lstsq(A, v[ok] - c.lobe_n.mean(), rcond=None)[0]

def core_k(t):""")
# 3 soot thins out sooner; the billows go on upon the crown while the ring winds up
r("s.dry = sm(2., 6., q)", "s.dry = sm(DRY0, DRY1, q)")
r("sk.amp = SWELL * (1 - s.par)", "sk.amp = SWELL * (1 - s.par + s.par * CROWN * (1 - sm(CROWN0, CROWN1, c.t / TR)))")
r("* sk.amp * (f if f > 0.0 else SINK * f)", "* sk.amp * wp.lerp(1.0, wp.lerp(UNE0, UNE1, wp.clamp(0.5 + 2.5 * (ol - MEAN), 0.0, 1.0)) * wp.smoothstep(-0.3, 0.4, ((c[2] + 0.5) * s.h - s.zc) / s.b), s.par) * (f if f > 0.0 else SINK * f)")
r("                if a1 == 0: st =", "                if a1 == 0: ol = own / ww; to = wp.vec3((c[0] - HX) * s.h / s.a, (c[1] - HX) * s.h / s.a, ((c[2] + 0.5) * s.h - s.zc) / s.b); to /= wp.max(wp.length(to), 0.2)\n                if a1 == 0: st =")
r("st = float(0.0); ow2", "to = wp.vec3(0.0, 0.0, 0.0); ol = float(0.0); st = float(0.0); ow2")
# on top the flow parts and draws every pattern out flat: there the eddies turn harder, and a parcel on the axis tips over sooner (POLE)
r("    for m in range(5):\n        for t in range(2):\n            q = 2 * m + t; l = e.l[q]\n            if l < 4.0: continue ", "    top = s.par * wp.smoothstep(0.2, 0.7, z) * (1.0 - wp.smoothstep(0.35, 1.2, r2)); act = wp.lerp(act, wp.max(act, 1.0), top); ca *= 1.0 + (TOPUP - 1.0) * top\n    for m in range(5):\n        for t in range(2):\n            q = 2 * m + t; l = e.l[q]\n            if l < 4.0: continue ")
# 4 small eddies are strong in some lobes and asleep in others
r("    wide = 2.5 * s.rs / s.h ", """    act = float(0.0)
    if s.par > 0.0:
        for t in range(2): act += e.w[t] * e.w[t] * tilev(e.tile, (c + at4(e.x, t, c)) * (4.5 / (64.0 * e.l[t])) + e.off[t] + wp.vec3(0.3, 0.6, 0.1))[0]
    act = wp.lerp(1.0, wp.lerp(UNE0, UNE1, wp.clamp(0.5 + ACT * act, 0.0, 1.0)), s.par)
    wide = 2.5 * s.rs / s.h """)
r("            g *= wp.pow(l / e.big, SLOPE)\n", "            g *= wp.pow(l / e.big, SLOPE)\n            if m >= 2: g = g * wp.lerp(1.0, act, ca / (ca + st))\n")
# and the light comes from the sun's side: less from all round, next to none from beneath
r("(0.85 * wp.exp(-so) + 0.25 * (1.0 - 0.5 * m * s.dirty) * wp.exp(-0.12 * so)) + wp.vec3(0.40, 0.47, 0.66) * (0.35 - 0.10 * s.dirty * s.drops + 0.65 * wp.exp(-0.25 * k))",
  "(0.85 * wp.lerp(1.0, SUNW, s.side) * wp.exp(-so) + wp.lerp(0.25, MANY, s.side) * (1.0 - 0.5 * m * s.dirty) * wp.exp(-0.12 * so)) + wp.vec3(0.40, 0.47, 0.66) * (wp.lerp(0.35 - 0.10 * s.dirty * s.drops, FILL, s.side) + 0.65 * wp.lerp(1.0, SKY, s.side) * wp.exp(-wp.lerp(0.25, SDEEP, s.side) * k))")
# the glow of what blinds
r("im = 1 - (1 - np.clip(im, 0, 1)) * (1 - np.clip(b, 0, 1))", "b = b * (1 + GLOW * s.blind); im = 1 - (1 - np.clip(im, 0, 1)) * (1 - np.clip(b, 0, 1))")
r("[.72, -.35, .60]", "[.72, SUNY, .60]")
r("def both(a: wp.array3d(dtype=float), o:", "def both(a: wp.array3d(dtype=float), part: float, o:"); r("0.6 * wp.exp(-0.25 * o[i, j, k]) + 0.4 * wp.exp(", "(1.0 - part) * wp.exp(-0.25 * o[i, j, k]) + part * wp.exp("); r("[side, sky])", "[side, .4 + (LEFT - .4) * s.side, sky])")
open(sys.argv[2], 'w').write(s)
