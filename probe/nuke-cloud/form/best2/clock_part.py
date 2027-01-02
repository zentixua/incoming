# clock_part.py IN OUT : after end_part.py. The fire has a clock of its own: real seconds ~ yield^FCLK, 1/3, where the cloud's shape goes by yield^.2; 15 kt is its measure and does not change.
# Cooling, the store of heat, soot's lightening, the light on the smoke and the heart's own temperature all read it. Grounds: a great ball is thicker and mixes slower for its size;
# Glasstone 1977, 2.05 and 2.32: 1 Mt is no longer seen after 50 s to a little over a minute; films of 15 kt: 12 to 15 s.
import sys
s = open(sys.argv[1]).read()
def r(a, b, n=1):
    global s
    if s.count(a) != n: print('MISS', s.count(a), repr(a[:170])); return
    s = s.replace(a, b)
r("LAW = None\n", "LAW = None; FCLK = float(os.environ.get('FCLK', 1 / 3)); fire_rate = lambda: (LAW.Y / 15) ** (.2 - FCLK)     # the fire's seconds in one of the cloud's\n")
r("def core_k(t):\n", "def core_k(t):\n    t = t * fire_rate()\n")
r("q = t / TR; s.q = q;", "q = t / TR; fr = fire_rate(); qf = q * fr; s.q = qf;")
r("s.side = sm(SIDE0, SIDE1, q)", "s.side = sm(SIDE0, SIDE1, qf)")
r("s.dry = sm(DRY0, DRY1, q)", "s.dry = sm(DRY0, DRY1, qf)")
r("s.cold = COLD / TR * sm(.15, .4, q)", "s.cold = COLD * fr / TR * sm(.15, .4, qf)")
r("s.age = max(0., q - .44)", "s.age = max(0., qf - .44)")
r("s.fresh = FRESH / TR", "s.fresh = FRESH * fr / TR")
r("max(0., .65 - q) / .435", "max(0., .65 - qf) / .435")
r("e.cool = o.cool;", "e.cool = o.cool * fire_rate();")
r("ht *= wp.exp(-s.dt * s.om * 2.0 * s.par * s.roll * s.roll", "ht *= wp.exp(-s.dt * s.om * 5.714286 * e.cool * s.par * s.roll * s.roll")
# the lumps of the ring take the smoke over by the cloud's clock, but its heat only by the fire's: else a great cloud goes dark when its shape changes hands, not when it has cooled
r(" last: float; par: float;", " last: float; par: float; parh: float;")
r("s.par = sm(2.2, 3.6, q);", "s.par = sm(2.2, 3.6, q); s.parh = min(s.par, sm(2.2, 3.6, qf)) if PARH else s.par;")
r("FCLK = float(os.environ.get('FCLK', 1 / 3));", "FCLK = float(os.environ.get('FCLK', 1 / 3)); PARH = int(os.environ.get('PARH', 1));")
r("wp.max(P[i, j, k], 0.01), w * HOT) * g", "wp.max(P[i, j, k], 0.01), w * HOT * s.parh / wp.max(s.par, 1.0e-6)) * g")
r("* s.roll * s.par)\n", "* s.roll * s.parh)\n")
r("5.714286 * e.cool * s.par *", "5.714286 * e.cool * s.parh *")
r("s.par * wp.smoothstep(0.0, LUMPP, P[i, j, k])", "s.parh * wp.smoothstep(0.0, LUMPP, P[i, j, k])")
r("lump = wp.max(1.0 - s.par,", "lump = wp.max(1.0 - s.parh,")
r("big = s.par *", "big = s.parh *")
# by then the ring has turned its hot underside outward and up: by how far the shape is ahead of the fire, nought at 15 kt
r("PARH = int(os.environ.get('PARH', 1));", "PARH = int(os.environ.get('PARH', 1)); EZL = float(os.environ.get('EZL', .8));")
r("(1.0 - wp.smoothstep(EZ - 0.5, EZ, zn))", "(1.0 - wp.smoothstep(EZ - 0.5 + EZL * (s.par - s.parh), EZ + EZL * (s.par - s.parh), zn))")
# drops come to a free cap as it cools, not as it turns
r("s.dt * WMIX * s.free * s.par * s.om", "s.dt * WMIX * s.free * s.parh * s.om")
open(sys.argv[2], 'w').write(s)
