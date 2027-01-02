"""last pass on stem, neck, cap colour and foot lid: run after stem_part.py (and after a24's part). Paths of dust, two colours and the ground box only; fire, folds and light are not touched"""
s = open('j.py').read()
def r(a, b):
    global s
    assert s.count(a) == 1, (s.count(a), a[:110]); s = s.replace(a, b)
r("@wp.struct\nclass Ft:", "@wp.struct\nclass Ft:")
i = s.index("STEM = .15;"); s = s[:i] + "PLUG, TILT, RAGH, ROPE, WMIX, NECK, LID0, LIDN, LIDK, WAISTL, BLUNT, KEEP, EAT, RIM, CALM = [float(os.environ.get(k, v)) for k, v in dict(PLUG=1., TILT=.35, RAGH=2., ROPE=1., WMIX=1., NECK=.35, LID0=.7, LIDN=.5, LIDK=5., WAISTL=1., BLUNT=1., KEEP=.3, EAT=1., RIM=1., CALM=.7).items()]; " + s[i:]
r("    lc: float;", "    lc: float; plug: float; tx: float; ty: float;")
# 1. the needle: the jet's axis outran its edge because the jet blew all the way up before the dust was there. It blows as far as its head has come, there it opens; the head leans and rolls over on one side
r("    # the stem's draught, and round it the wide wake", """    ph = p[2] - s.tx * p[0] - s.ty * p[1]; hl = 2.1 * s.rs
    h0 = 1.0 - s.plug * wp.smoothstep(s.zf - 0.5 * hl, s.zf + 0.9 * hl, ph); h1 = 1.0 - s.plug * wp.smoothstep(s.zf - 0.5 * hl, s.zf + 0.9 * hl, ph + e)
    # the stem's draught, and round it the wide wake""")
r("        gi = girth(p[2], s) if q == 0 else 1.0;", "        ga = g0 * (h0 if q == 0 else 1.0); dh = (g1 * (h1 if q == 0 else 1.0) - ga) / e\n        gi = girth(p[2], s) if q == 0 else 1.0;")
r("* W * g0 * e0; u += wp.vec3(p[0] * lean", "* W * ga * e0; u += wp.vec3(p[0] * lean")
r("u += wp.vec3(-0.5 * p[0] * W * dg * f, -0.5 * p[1] * W * dg * f, W * g0 * e0)", "u += wp.vec3(-0.5 * p[0] * W * dh * f, -0.5 * p[1] * W * dh * f, W * ga * e0)")
r("    dg = (g1 - g0) / e\n", "")
r("l = 1.8 * s.rs; q2 =", "l = 2.1 * s.rs; q2 ="); r("dz = (p[2] - s.zf) / l;", "dz = (ph - s.zf) / l;")
r("            s.head = .8 * s.free", "            s.plug = PLUG * s.free * sm(0, .7 * s.b, base - c.zf); az = 6.283 * rg[4] + c.t / 9; s.tx, s.ty = TILT * math.cos(az) * s.plug, TILT * math.sin(az) * s.plug\n            s.head = 1. * s.free")
r("s.lc = LC / LAW.L;", "s.lc = LC / LAW.L; s.plug = 0.; s.tx = 0.; s.ty = 0.;")
i = s.index("    u = wp.vec3(0.0, 0.0, 0.0)\n    if ca + st < 0.2:"); s = s[:i] + "    if s.plug > 0.0: hd = (p[2] - s.zf) / (3.0 * s.rs); st *= 1.0 + RAGH * s.plug * wp.exp(-hd * hd)\n" + s[i:]
# the rope: the waves of its girth are stronger where no soil column holds it
r("wp.vec4(.13 * on_,", "wp.vec4(.13 * on_ * (1 + ROPE * s.free),")
# 2. the neck
# 3. a clean cloud turns white where air gets in: edges and top first, lump by lump; its own measure of time makes the small one quick
r("    # a cloud of drops ends sharply:", """    if s.free > 0.0 and s.par > 0.0:
        ow = Q[i, j, k] / wp.max(P[i, j, k], 0.01)
        wet = 1.0 - (1.0 - wet) * wp.exp(-s.dt * WMIX * s.free * s.par * s.om * (0.15 + 1.85 * ow * ow) * wp.smoothstep(0.5, 0.95, R) * (0.4 + 0.6 * wp.smoothstep(-0.7, 0.7, zn)) * (1.0 - wp.smoothstep(0.1, 0.35, ht / wp.max(g, 1.0e-3))))
    # a cloud of drops ends sharply:""")
# 4. the lid of the ground box showed as a line: dust thins out below it. Stem dust that has got into the cap takes the cap's own dust colour
r("2.0 * wp.smoothstep(0.7, 0.95, p[2] / FTOP)", "LIDK * wp.smoothstep(LID0, 0.95, p[2] / FTOP + LIDN * (0.65 * tile(nz, p / 420.0) + 0.35 * tile(nz, p / 150.0) - 0.5))")
r("            m = wp.clamp(0.5 * h * 113.0 * look.tap(dust, p) / e, 0.0, 1.0)\n", "            m = wp.clamp(0.5 * h * 113.0 * look.tap(dust, p) / e, 0.0, 1.0)\n            mc = m * (1.0 - (1.0 - look.tap(soilg, p)) * (1.0 - wp.smoothstep(0.95, 1.2, capr(wp.vec3((p[0] - HX) * h, (p[1] - HX) * h, Z), s))) * wp.smoothstep(-0.9, -0.5, (Z - s.zc) / s.b))\n")
i = s.index("            body = wp.lerp("); j = s.index("\n", i); q = s[i:j]; assert q.count("* (1.0 - m) +") == 1 and q.endswith("* m"), q[-60:]
q = q.replace("look.tap(wt, p)) * (1.0 - m)", "wp.max(look.tap(wt, p), s.dry * wp.smoothstep(1.0, 4.0, (Z - s.lc) / R_) * (m - mc) / wp.max(m, 1.0e-3))) * (1.0 - m)"); assert q.count("(m - mc)") == 1
s = s[:i] + q.replace("* (1.0 - m) +", "* (1.0 - mc) +")[:-1] + "mc" + s[j:]
# the neck: what clears dust from round the cap also ate the stem's top when the draught had slackened. With age it begins higher, inside the cap, and leaves a wider core
r("(1.0 - wp.smoothstep(0.35, 0.85, g)) * wp.smoothstep(-1.25, -0.95, zn) * (1.0 - wp.exp(-(p[0] * p[0] + p[1] * p[1]) / (3.0 * s.rs * s.rs)))", "(1.0 - wp.smoothstep(0.35, 0.85, g)) * wp.smoothstep(-1.25 + NECK * s.late, -0.95 + NECK * s.late, zn) * (1.0 - wp.exp(-(p[0] * p[0] + p[1] * p[1]) / ((3.0 + 4.0 * s.late) * s.rs * s.rs)))")
r("wp.vec3(0.62, 0.56, 0.50), s.dry)", "wp.lerp(wp.vec3(0.62, 0.56, 0.50), wp.vec3(0.72, 0.69, 0.66), s.free), s.dry)")
# under a cap that hung free the waist lets go with age, else it cuts the neck
r(".3 * on_)", ".3 * on_ * (1 - s.late * (s.free if WAISTL < .5 else 1)))")
# at the stem's own radius the old draught had but .74 of the cap's speed: only a thread kept up. With age it is as blunt as under a free ball
r("if q == 0 and s.free > 0.0: ", "bl = wp.max(s.free, BLUNT * s.late)\n        if q == 0 and bl > 0.0: ")
r("1.0 / (1.0 + k * k), s.free)", "1.0 / (1.0 + k * k), bl)"); r("wp.max(k, 1.0e-4), s.free)", "wp.max(k, 1.0e-4), bl)")
r("(1.3 - .15 * sm(22, 60, t))", "(1.3 - .15 * sm(22, 60, t) + KEEP * sm(30, 80, t))")
# the cap's lumps that hang down into the neck have no vapour there, yet drew the stem's dust to their own share of none: a clean cut. They take it only where vapour stands
r("* wp.smoothstep(0.5, 1.0, P[i, j, k]) * wp.smoothstep(0.5, 1.0, s.roll)\n", "* wp.smoothstep(0.5, 1.0, P[i, j, k]) * wp.smoothstep(0.5, 1.0, s.roll) * (1.0 - EAT * s.late * (1.0 - wp.smoothstep(0.1, 0.5, g)))\n")
r("s.dt * s.W / (6.0 * s.rs) *", "s.dt * RIM * s.W / (6.0 * s.rs) *")
# the neck still broke in one start of four. Weaker eddies there with age help a little, a quicker late draught (KEEP) more; why that start breaks is not settled
r("* (1.0 - wp.smoothstep(-1.1, -0.7, z)) * wp.smoothstep(0.0, 200.0, p[2])", "* (1.0 - wp.smoothstep(-1.1, -0.7, z)) * wp.smoothstep(0.0, 200.0, p[2]) * (1.0 - CALM * s.late * wp.smoothstep(-2.6, -1.4, z))")
open('j.py', 'w').write(s)
