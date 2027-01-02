"""form of the cap and stem, after end.py (a24's fire part may come before or after: fire, soot and light are not touched)"""
import sys
s = open(sys.argv[1] if len(sys.argv) > 1 else 'end.py').read()
def r(a, b, n=1):
    global s
    assert s.count(a) == n, (s.count(a), a[:120]); s = s.replace(a, b)
K = dict(FL20=0., UPTO=.25, RAMP0=12., RAMP1=15., EARLYR=0., EARLYT=1., STRIP=.2, CLEAN=6., WST=1., FL150=.0, AIRH=.14, FILLB=.6, AIRUP=1., SPREAD=.08, BOT=.92, HOLL=.6, SPIN=1., CHURN=1., PACK=1., ROOM=.5, SHR=1., TIP=.4, ROUGH=1., EARLYB=1., TAPER=1.)
i = s.index("STEM = .15;"); s = s[:i] + ", ".join(K) + " = [float(os.environ.get(k, v)) for k, v in " + repr(K) + ".items()]; " + s[i:]
# 1 measured caps grow flatter as they go: .70 of the width at 20 s, .57 at 120 (law.md); each start a little its own. What the tropopause has pressed is left as it is
r("    b = a + (f(LAW.H) / 2 - a) * sm(3, 14, t)", "    hw = f(LAW.H) / 2; hw *= 1 - (1 - (1 - FL20 * sm(8, 22, t)) * (1 - FL150 * sm(25, 130, t)) * (1 + AIRH * LAW.lift * sm(20, 34, t) * (1 - .9 * sm(.72, .84, hw / a))) * (1 + SPREAD * getattr(LAW, 'own', 0.) * sm(8, 22, t))) * sm(.33, .58, hw / a)\n    b = a + (hw - a) * sm(3, 14, t)")
r("        c.o, c.t, c.n = o, t0, 0\n", "        c.o, c.t, c.n = o, t0, 0; LAW.own = 2 * float(np.random.default_rng(seed + 970).random()) - 1\n")
# the underside: no keel. Lumps keep out of the middle below, where the stem comes in, and the lower half is flatter than the upper: the rim hangs
r("lz = 1.0 - rel[i] * deep[i];", "lz = 1.0 - rel[i] * deep[i]; lz *= wp.lerp(1.0, wp.lerp(1.0, BOT, wp.smoothstep(0.05, -0.15, c[2]) if False else (1.0 - wp.smoothstep(-0.15, 0.05, c[2]))), s.roll);")
r("    rad[i] = rel[i] * s.a * here", "    # what comes in under the cap is thin there, torn by the inflow: the hem hangs about a hollow and nothing holds the lumps from going round\n    rad[i] = rel[i] * s.a * here * (1.0 - HOLL * s.roll * (1.0 - wp.smoothstep(-0.4, -0.05, c[2])) * (1.0 - wp.smoothstep(0.4, 0.75, wp.sqrt(c[0] * c[0] + c[1] * c[1]))))")
r("wp.smoothstep(0.05, -0.15, c[2]) if False else (1.0 - wp.smoothstep(-0.15, 0.05, c[2]))", "1.0 - wp.smoothstep(-0.15, 0.05, c[2])")
# 2 the roll
# a lump is wide, so its heart cannot come to the cap's skin: there, half way in, the ring's air goes across and not along, and the wall only held it. Each goes round in the room it has
r("    u = s.om * wp.vec3(c[2] * c[0], c[2] * c[1], 1.0 - 2.0 * r2 - c[2] * c[2])\n    R0 =", "    wx = wp.lerp(1.0, wp.max(0.3, 1.0 - rel[i] * s.flat * deep[i]), ROOM * wp.lerp(s.turn, s.roll, EARLYR)); wz = wp.lerp(1.0, wp.max(0.3, (1.0 - rel[i] * deep[i]) * (1.0 - (1.0 - BOT) * (1.0 - wp.smoothstep(-0.15, 0.05, c[2])))), ROOM * wp.lerp(s.turn, s.roll, EARLYR)); gx = c[0] / wx; gy = c[1] / wx; gz = c[2] / wz; gl = wp.max(1.0, wp.sqrt(gx * gx + gy * gy + gz * gz)); gx /= gl; gy /= gl; gz /= gl\n    u = s.om * wp.vec3(wx * gz * gx, wx * gz * gy, wz * (1.0 - 2.0 * (gx * gx + gy * gy) - gz * gz))\n    R0 =")
r("s.om = o.ring * 1.5 * s.V / s.b", "s.om = (1 + (SPIN - 1) * sm(8, 13, t)) * o.ring * 1.5 * s.V / s.b")
r("    ca = e.cap * s.V * s.gro", "    ca = e.cap * wp.lerp(1.0, CHURN, s.par) * s.V * s.gro")
r("u += d / l * (need - l) * s.om", "u += d / l * (need - l) * s.om * wp.lerp(1.0, PACK, s.roll)")
r("        if s.par < 1: wp.launch(stirs,", """        if int(c.t / 4) != int((c.t - dt) / 4) and c.t > 7: c.y9 = (C['x'].numpy()[:c.N0], c.t, s.om)
        if getattr(c, 'y9', None) and c.t - c.y9[1] >= .5:
                y0 = C['x'].numpy()[:c.N0]
                yy, tt, om_ = c.y9; v = (y0 - yy) / (c.t - tt); rr = np.maximum(np.hypot(yy[:, 0], yy[:, 1]), .05); vr = (v[:, 0] * yy[:, 0] + v[:, 1] * yy[:, 1]) / rr; hr, hz = om_ * yy[:, 2] * rr, om_ * (1 - 2 * rr ** 2 - yy[:, 2] ** 2)
                rc = rr.mean(); zc_ = yy[:, 2].mean(); qr = rr - rc; qz = yy[:, 2] - zc_; w_ = (qz * vr - qr * v[:, 2]).sum() / (qr ** 2 + qz ** 2).sum(); print(f"roll {c.t:5.1f}: the lumps go round the ring {w_ * 57.3:+.1f} degrees/s, {w_ / om_:+.2f} of its rate; ring {om_ * s.b:.0f} m/s, eddies {o.cap * CHURN * s.V:.0f}, rr {rc:.2f} z {zc_:+.2f}", flush=True)
                c.y9 = None
        if s.par < 1: wp.launch(stirs,""")
# 3 the ground stem is rough from the start, not from 20 s on
r("on_ = BULGE * sm(.9 * ROLL, 2.5 * ROLL, c.t)", "on_ = BULGE * sm(.9 * ROLL, 2.5 * ROLL, c.t) + EARLYB * (1 - s.free) * sm(.5 * ROLL, 1. * ROLL, c.t) * (1 - sm(.9 * ROLL, 2.5 * ROLL, c.t))")
r("    st = e.stem * (1.0 + 0.7 * s.late + 0.9 * s.free)", "    st = e.stem * (1.0 + 0.7 * s.late + 0.9 * s.free + s.rough)")
r("    lc: float;", "    rough: float; turn: float; tear: float; lc: float;")
r("s.lc = LC / LAW.L;", "s.lc = LC / LAW.L; s.turn = sm(RAMP0, RAMP1, t); late_ = LAW.lift * sm(22, 36, t) + (1 - LAW.lift) * sm(60, 100, t); s.tear = (EARLYT * s.roll + (1 - EARLYT) * s.turn) * (1 - FILLB * late_); s.rough = ROUGH * (1 - LAW.lift) * sm(8, 12, t) * (1 - sm(24, 40, t));")
# the free stem tapers as it nears the cap and goes on into it: the jet's heart runs ahead of its head, its rim is left behind
r("sm(0, .7 * s.b, base - c.zf)", "sm(0, (.7 + 1.3 * TAPER) * s.b, base - c.zf)")
r("base = s.zc - .9 * s.b;", "base = s.zc - (.9 - .35 * TAPER) * s.b;")
# a lump that the inflow has torn thin takes no more room than it has: else the full ones stood jammed under the cap, and the whole ring with them
r("@wp.kernel\ndef ride(", """@wp.func
def torn(c: wp.vec3, roll: float):
    return 1.0 - HOLL * roll * (1.0 - wp.smoothstep(-0.4, -0.05, c[2])) * (1.0 - wp.smoothstep(0.4, 0.75, wp.sqrt(c[0] * c[0] + c[1] * c[1])))

@wp.kernel
def ride(""")
r("(rel[i] * here + rel[m] * s.flat *", "(rel[i] * here * wp.lerp(1.0, torn(c, s.tear), SHR) + rel[m] * wp.lerp(1.0, torn(x[m], s.tear), SHR) * s.flat *")
r("* (1.0 - HOLL * s.roll * (1.0 - wp.smoothstep(-0.4, -0.05, c[2])) * (1.0 - wp.smoothstep(0.4, 0.75, wp.sqrt(c[0] * c[0] + c[1] * c[1]))))", "* torn(c, s.tear)")
# the free stem's head runs out to a torn point
r("    return wp.max(0.5, b - s.w2[3] * wp.exp(-w * w))", "    g = wp.max(0.5, b - s.w2[3] * wp.exp(-w * w))\n    if s.plug > 0.0: g *= 1.0 - TIP * s.plug * wp.smoothstep(s.zf - 4.0 * s.rs, s.zf + 1.5 * s.rs, z)\n    return g")
# the stem's draught goes up into the hollow and spreads there, not under it
r("    c = s.zc - 0.5 * s.b\n    e = 20.0", "    c = s.zc - (0.5 - UPTO * s.roll * wp.lerp(1.0, AIRUP, s.free)) * s.b\n    e = 20.0")
# what the ring tears off the stem under the cap: less, now that it is hollow there and the stem goes in
r("du *= wp.exp(-s.dt * 6.0 * s.om * s.roll *", "du *= wp.exp(-s.dt * 6.0 * STRIP * s.om * s.roll *")
# the stem's dust goes round inside the lumps; what the draught blew out over the crown between them is mixed away there, or it stands as a smooth hat
r("        du *= wp.exp(-s.dt * 6.0 * STRIP", "        du *= wp.exp(-s.dt * 6.0 * CLEAN * s.om * s.roll * (1.0 - wp.smoothstep(0.35, 0.85, g)) * wp.smoothstep(0.1, 0.5, zn))\n        du *= wp.exp(-s.dt * 6.0 * STRIP")
r("b - s.w2[3] * wp.exp(-w * w))", "b - WST * s.w2[3] * wp.exp(-w * w))")
r("1.0 - wp.smoothstep(-0.15, 0.05, c[2])), s.roll)", "1.0 - wp.smoothstep(-0.15, 0.05, c[2])), s.tear)")
open('j.py', 'w').write(s)
