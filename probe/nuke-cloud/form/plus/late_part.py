# late_part.py IN OUT : goes on last. How the cloud ends, after about 2.5 minutes; what is before stays.
# Cause: the picture gave cap and stem one optical depth across for ever (kg ~ 1 / width, kd ~ 1 / stem), the draught never stopped feeding the stem, and the cap was sharpened and refilled for ever.
# Now: 1) after .7 of the time the rise takes (law's own 96 % of its height) the same smoke fills a growing room, so it thins as 1 / (width^2 x height), and it evaporates and falls out over the mod's life, 27 min x (kt/15)^.22 (68 min at 1 Mt);
# 2) the draught dies with the rise and the stem's dust falls out unevenly, so it breaks; 3) lumps are less and less refilled and sharpened, eddies of 60 m2/s spread the edge, and it dries unevenly, in holes that ride with the spreading;
# 4) below the tropopause the cap spreads half as quickly (43 kt: 11 m/s measured, 500 kt: 40, 1 Mt: 50 to 80), from 150 s on.
import sys
s = open(sys.argv[1]).read()
def r(a, b, n=1):
    global s
    if s.count(a) != n: print('MISS', s.count(a), repr(a[:170])); return
    s = s.replace(a, b)
r("HX = (NX - 1) / 2\n", "HX = (NX - 1) / 2\nSPLOW, AGE0, AGE1, GONE, FALL, LATEMIX, LATESOFT, HOLES = [float(os.environ.get(k, v)) for k, v in dict(SPLOW=.5, AGE0=.7, AGE1=1.5, GONE=5., FALL=.15, LATEMIX=60., LATESOFT=.8, HOLES=5.).items()]\n")
r("while t < 700 * l.T:", "while t < 2000 * l.T:")
r("W += dt * (.45 * max(u, 0.) + K['sp'] * N * H * s * s)", "W += dt * (.45 * max(u, 0.) + K['sp'] * (1 - (1 - SPLOW) * (1 - q) * sm(150, 260, t)) * N * H * s * s)")
r("        # the cell: as fine as the young ball asks", """        l.stop = float(l.t[np.argmax(l.z > .96 * l.z.max())]); l.life = 1620 * (Y / 15) ** .22 / l.T; l.old0 = max(AGE0 * l.stop, 150 / l.T); q0 = [float(np.interp(l.old0, l.t, v)) for v in (l.W, l.H)]
        l.thin = lambda t: q0[0] * q0[1] / float(np.interp(max(t, l.old0), l.t, l.W) * np.interp(max(t, l.old0), l.t, l.H)) * math.exp(-GONE * (max(0., t - l.old0) / max(1., l.life - l.old0)) ** 2)
        l.old = lambda t: sm(l.old0, AGE1 * l.stop, t)          # the draught: 1 while it lives by its rise, then none
        l.worn = lambda t: sm(l.old0, l.old0 + .35 * (l.life - l.old0), t)          # 1 when only the wind and the eddies have it
        # the cell: as fine as the young ball asks""")
r("    s.dirty = DIRTY * LAW.soil;", "    s.W = max(.3, s.W * (1 - LAW.old(t))); s.fall = LAW.old(t) / (FALL * (LAW.life - LAW.old0)); s.worn = LAW.worn(t); s.holes = HOLES * s.worn / (LAW.life - LAW.old0)\n    s.dirty = DIRTY * LAW.soil;")
r("    fade: float; soft: float;", "    fade: float; fall: float; worn: float; holes: float; soft: float;")
r("        D, Dz, Dt = [wp.array(v", "        s.soft = max(s.soft, LATESOFT * s.worn); k_ = min(.15, LATEMIX * s.worn * dt * LAW.T / (s.h * LAW.L) ** 2); s.mixc = max(s.mixc, k_); s.mixs = max(s.mixs, k_)\n        D, Dz, Dt = [wp.array(v")
r("    if g < 0.003: g = 0.0\n", "    if s.fall > 0.0: du *= wp.exp(-s.dt * s.fall * (1.0 - wp.smoothstep(-1.1, -0.7, zn)) * wp.max(0.1, 1.0 + 5.0 * (0.65 * tile(nz, p / (7.0 * s.rs)) + 0.35 * tile(nz, p / (2.3 * s.rs)) - 0.4)))\n    if s.holes > 0.0:\n        yb = wp.vec3(p[0] / s.a, p[1] / s.a, (p[2] - s.zc) / s.a); g0 = wp.exp(-s.dt * s.holes * wp.max(0.0, 1.0 + 9.0 * (0.4 - 0.6 * tile(nz, yb / 1.9 + wp.vec3(0.2, 0.7, 0.4)) - 0.4 * tile(nz, yb / 0.7 + wp.vec3(0.5, 0.1, 0.8))))); g *= g0; ht *= g0\n    if g < 0.003: g = 0.0\n")
r("return 300 * float(", "return 300 * (1 - LAW.old(c.t)) * float(")
r("s.e0 = .5 * kg * s.h;", "kg *= LAW.thin(c.t); kd *= LAW.thin(c.t); s.e0 = .5 * kg * s.h;")
open(sys.argv[2], 'w').write(s)
