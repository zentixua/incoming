# fire_part.py : j.py of mk.py -> j.py with the mended fire. Run after mk.py (and after any patch of the stem: it touches paths, settle's heat, burn, state and two lines of Cloud only)
s = open('j.py').read()
def r(a, b, n=1):
    global s
    if s.count(a) != n: print('MISS', s.count(a), repr(a[:170])); return
    s = s.replace(a, b)
r("LOB = [float", "SPAN, FINE, COLDEST, CHI, CLO, HMIN, HV0, HV1, RATE = [float(os.environ.get(k, v)) for k, v in dict(SPAN=.45, FINE=.7, COLDEST=.25, CHI=1.05, CLO=.05, HMIN=.8, HV0=.35, HV1=1., RATE=1.).items()]; LOB = [float")
# the billows' height, two sizes finer than those that move the gas: 1/2 and 1/4 of the smallest, riding with it
r("lab: wp.array3d(dtype=float), ue: wp.array3d(dtype=wp.vec3), o: wp.array3d(dtype=wp.vec3)):", "lab: wp.array3d(dtype=float), hgt: wp.array3d(dtype=wp.vec2), ue: wp.array3d(dtype=wp.vec3), o: wp.array3d(dtype=wp.vec3)):")
r("cr = float(1.0); own = float(0.0)\n", "cr = float(1.0); own = float(0.0); fi = float(0.0); hi = float(1.0)\n")
r("                    if a1 == 0: own +=", "                    if a1 == 2: fi += sk.w[y] * sk.w[y] * (tile(sk.nz, x * 2.0 + wp.vec3(0.21, 0.63, 0.47)) + 0.7 * tile(sk.nz, x * 4.0 + wp.vec3(0.83, 0.29, 0.11)) - 1.7 * MEAN)\n                    if a1 == 0: ow2 += sk.w[y] * sk.w[y] * tile(sk.nz, x * LUMP + wp.vec3(0.37, 0.11, 0.73))\n                    if a1 == 0: own +=")
# each size is two layers that fade in and out of step: for the height and the store their sum is brought back to one, or the whole fire dims and flares as they drift
r("                lm = sk.l[2 * a1]\n", "                ww = wp.max(0.2, sk.w[2 * a1] * sk.w[2 * a1] + sk.w[2 * a1 + 1] * sk.w[2 * a1 + 1]); hi = wp.min(hi, b1 / ww + 0.07 * float(a1)); lm = sk.l[2 * a1]\n                if a1 == 0: st = ow2 / ww\n                if a1 == 2: hi += FINE * fi / ww\n")
r("fi = float(0.0); hi = float(1.0)\n", "fi = float(0.0); hi = float(1.0); st = float(0.0); ow2 = float(0.0)\n")
r("    cell[i, j, k] = cr; lab", "    hgt[i, j, k] = wp.vec2(hi, wp.clamp(0.5 + 2.5 * (st - MEAN), 0.0, 1.0) if own > 0.0 else 0.5); cell[i, j, k] = cr; lab")
r("e, sk, c.m, c.cell, c.lab, c.ue, c.v]", "e, sk, c.m, c.cell, c.lab, c.hgt, c.ue, c.v]")
r("cell: wp.array3d(dtype=float), lab: wp.array3d(dtype=float), nz:", "cell: wp.array3d(dtype=float), lab: wp.array3d(dtype=float), hgt: wp.array3d(dtype=wp.vec2), nz:")
r("c.P, c.Q, c.cell, c.lab, c.noise", "c.P, c.Q, c.cell, c.lab, c.hgt, c.noise")
r("c.ue = ", "c.hgt = wp.zeros((NX, NX, NZ), dtype=wp.vec2); c.ue = ")
r('own = wp.lerp(lab[i, j, k], Q[', 'own = wp.lerp(hgt[i, j, k][1], Q['); i = s.index("        cut = wp.lerp(1.0, CUT,"); j = s.index("        ht = q1 * g\n    # water")
s = s[:i] + '''        # the skin is as hot as its billow stands high: what has just come up glows pale, what slides down the flank has shone its heat away, the crease is soot. No step between them.
        # the level under which it is soot rises as the lump's store is spent, so the last light is the highest crests of the fullest lumps
        cut = wp.lerp(CHI, CLO, wp.smoothstep(HV0, HV1, have)); q1 = ht / wp.max(g, 1.0e-3)
        big = s.par * (1.0 - wp.smoothstep(0.1, 0.6, P[i, j, k])) * wp.smoothstep(0.6, 0.8, R) * (1.0 - wp.smoothstep(1.0, 1.1, R))
        open = wp.smoothstep(0.0, 0.15, bare); due = wp.lerp(COLDEST, 1.0, wp.clamp((hgt[i, j, k][0] + 0.15 * bell - cut) / SPAN, 0.0, 1.0)) * (HMIN + (1.0 - HMIN) * have) * wp.lerp(1.0, BHOT, bell) * (1.0 - out) * (1.0 - big)
        if due < q1: q1 += (1.0 - wp.exp(-s.dt * RATE * s.cold * open)) * (due - q1)
        else: q1 += (1.0 - wp.exp(-s.dt * RATE * s.fresh * lump * (1.0 - DULL * s.roll))) * (due - q1)
        q1 *= wp.exp(-s.dt * s.cold * (DEAD * open + (out + big) * (0.3 + 0.7 * open)))
''' + s[j:]
# heat is shown as it is carried
i = s.index("def burn(q: float):"); j = s.index("@wp.func\ndef shut("); s = s[:i] + "def burn(q: float):\n    return q\n\n" + s[j:]
r("s.dim = DIM *", "s.dim = 0. *")
open('j.py', 'w').write(s)
# light from deeper comes redder through the soot over it: joined4's numbers
s = open('j.py').read()
r("wp.vec3(T, wp.pow(T, 1.1), wp.pow(T, 1.3))", "wp.vec3(T, wp.pow(T, RED1), wp.pow(T, RED2))")
r("HV1, RATE = [", "HV1, RATE, RED1, RED2, DULL, LUMP = ["); r("RATE=1.)", "RATE=1., RED1=1.4, RED2=2.2, DULL=0., LUMP=.8)")
open('j.py', 'w').write(s)
s = open("j.py").read(); r("TONE=.5,", "TONE=.4,"); open("j.py", "w").write(s)
# while the billows lead, their own law cools the skin; the ring's two coolings come in with the parcels
s = open('j.py').read()
r("* (1.0 + 0.6 * zn) * s.roll)\n", "* (1.0 + 0.6 * zn) * s.roll * s.par)\n")
r("ht *= wp.exp(-s.dt * s.om * 2.0 * s.roll * s.roll * wp", "ht *= wp.exp(-s.dt * s.om * 2.0 * s.par * s.roll * s.roll * wp")
open('j.py', 'w').write(s)
s = open("j.py").read(); r("VAR=2.,", "VAR=3.,"); open("j.py", "w").write(s)
s = open("j.py").read(); r("LIFE=1.4,", "LIFE=1.6,"); r("s.last = 1 - sm(2.3, 3., q)", "s.last = 1 - sm(2.5, 3.5, q)"); open("j.py", "w").write(s)
# the eye's white balance takes the brightest only: what has cooled keeps its colour
s = open("j.py").read(); r("em = tone(wp.lerp(em, Yw * wp.vec3(1.0, 0.96, 0.85), s.white), s.tone)", "em = tone(wp.lerp(em, Yw * wp.vec3(1.0, 0.96, 0.85), s.white * wp.smoothstep(WH0, WH1, tone(em, s.tone)[0])), s.tone)"); r("DULL, LUMP = [", "DULL, LUMP, WH0, WH1, LATE = ["); r("LUMP=.8)", "LUMP=.8, WH0=.6, WH1=.97, LATE=1.7)"); open("j.py", "w").write(s)
# a lump keeps its store at first and loses it faster as air gets in
s = open("j.py").read(); r("s.last * wp.exp(-s.age / (LIFE * wp.exp(VAR * (own - 0.5))))", "s.last * wp.exp(-wp.pow(s.age / (LIFE * wp.exp(VAR * (own - 0.5))), LATE))"); open("j.py", "w").write(s)
s = open("j.py").read(); r("VAR=3.,", "VAR=2.,"); r("LIFE=1.6,", "LIFE=1.5,"); r("LUMP=.8,", "LUMP=1.2,"); open("j.py", "w").write(s)
