"""air_part.py IN OUT : goes on last. What makes an air burst's cap a bun and not a ball on a stick; all by LAW.lift, the ground (lift 0) does not change.
AFLAT, AWIDE: the grown cap is lower and wider, a hollow beneath (AHOLL). ASOFT, AMIX: clean gas has nothing thin round it: it is less refilled and cut, and eddies blur its edge.
AHEM: the underside sheds thin vapour that stays behind and hangs as a hem until it dries. ASPIN: the ring goes on rolling. AFADE: the stem's dust thins as it climbs; AROUGH: lumps in the stem."""
import sys; s=open(sys.argv[1]).read()
def r(a,b,n=1):
    global s; assert s.count(a)==n,(s.count(a),a[:100]); s=s.replace(a,b)
r("HX = (NX - 1) / 2\n","HX = (NX - 1) / 2\nAFLAT, AWIDE, AHOLL, ASOFT, AMIX, AHEM, AHEMT, ASPIN, AFADE, AROUGH, ATOP, AOPA, AFAINT, AMIXS = [float(os.environ.get(k, v)) for k, v in dict(AFLAT=.28, AWIDE=.13, AHOLL=.7, ASOFT=.7, AMIX=.0012, AHEM=.035, AHEMT=12., ASPIN=.5, AFADE=0., AROUGH=0., ATOP=0., AOPA=.7, AFAINT=0., AMIXS=0.).items()]\n")
# the form
r("    b = a + (hw - a) * sm(3, 14, t)","    w_ = LAW.lift * sm(7, 20, t) * sm(.33, .58, hw / a); hw *= 1 - AFLAT * w_; a *= 1 + AWIDE * w_\n    b = a + (hw - a) * sm(3, 14, t)")
r("a = l.W / 2; b = l.H / 2; cells","a = l.W / 2 * (1 + AWIDE * l.lift); b = l.H / 2; cells")
r("(FILLB + (FILLA - FILLB) * LAW.lift) * late_)","(FILLB + (FILLA - FILLB) * LAW.lift) * late_ * (1 - AHOLL * LAW.lift))")
# the ring
r("s.om = (1 + (SPIN - 1) * sm(8, 13, t))","s.om = (1 + (SPIN - 1) * sm(8, 13, t)) * (1 + ASPIN * LAW.lift * sm(11, 18, t))")
# the edge
r("        s.soft = max(s.soft, LATESOFT * s.worn);","        k_ = LAW.lift * sm(11, 24, c.t); s.soft = max(s.soft, ASOFT * k_); s.mixc = max(s.mixc, min(.15, AMIX * k_ * s.om * dt * (s.b / s.h) ** 2)); s.hem = AHEM * LAW.lift * sm(15, 26, c.t); s.hemt = 1 / AHEMT; s.tip = ATOP * s.plug; s.mixs = max(s.mixs, min(.15, AMIXS * LAW.lift * s.W / s.rs * dt * (s.rs / s.h) ** 2))\n        s.soft = max(s.soft, LATESOFT * s.worn);")
r("    fade: float; fall: float;","    fade: float; hem: float; hemt: float; tip: float; fall: float;")
r("s.soft = 0.; s.mixc = 0.;","s.soft = 0.; s.hem = 0.; s.hemt = 0.; s.tip = 0.; s.mixc = 0.;")
# the hem
r("    low0 = s.skirt * (1.0 - wp.smoothstep(-1.0, -0.8, zn)) * (1.0 - 0.25 * s.gone)\n","""    low0 = s.skirt * (1.0 - wp.smoothstep(-1.0, -0.8, zn)) * (1.0 - 0.25 * s.gone)
    hem = float(0.0)
    if s.hem > 0.0:
        hem = (1.0 - wp.smoothstep(-0.45, -0.15, zn)) * wp.smoothstep(-2.2, -1.2, zn); low0 = wp.max(low0, 0.95 * hem * wp.smoothstep(0.92, 1.05, R))
        yb = wp.vec3(p[0], p[1], p[2] - s.zc) / s.a; rr = wp.sqrt(yb[0] * yb[0] + yb[1] * yb[1])
        rag = wp.clamp(0.5 + 3.0 * (0.6 * tile(nz, yb / 1.7 + wp.vec3(0.4, 0.2, 0.9)) + 0.4 * tile(nz, yb / 0.7 + wp.vec3(0.1, 0.8, 0.3)) - 0.4), 0.0, 1.0)
        due = s.hem * 2.0 * rag * hem * (1.0 - wp.smoothstep(1.05, 1.3, R)) * wp.smoothstep(0.1, 0.4, rr) * (1.0 - wp.smoothstep(0.65, 0.95, rr))
        if g < due: g += (1.0 - wp.exp(-s.dt * 2.0 * s.om)) * (due - g)
        if g < 0.45: g *= wp.exp(-s.dt * s.hemt * wp.smoothstep(1.0, 1.2, R) * hem)
""")
r("wp.smoothstep(1.1, 1.5, R) * wp.lerp(1.0, LOOSEK * s.gone, low))","wp.smoothstep(1.1, 1.5, R) * wp.lerp(1.0, LOOSEK * s.gone, low) * (1.0 - 0.95 * hem * wp.smoothstep(0.0, 0.02, s.hem)))")
# the stem
r("    du *= wp.exp(-s.dt * s.fade * wp.smoothstep(100.0, 500.0, p[2]))","    du *= wp.exp(-s.dt * (s.fade * wp.smoothstep(100.0, 500.0, p[2]) + s.tip * wp.smoothstep(s.zf - 3.5 * s.rs, s.zf + 0.5 * s.rs, p[2])))")
r("(1 - WFAINT * LAW.gale * LAW.lift)","(1 - max(WFAINT * LAW.gale, AFAINT * sm(8, 20, c.t)) * LAW.lift)")
r("kg = min(kg, (OPA + (.8 - OPA) * s.roll) / s.h);","kg = min(kg, (OPA + (.8 - OPA) * s.roll) / s.h) * (1 - AOPA * LAW.lift * sm(11, 24, c.t));")
r("s.fade = WFADE * LAW.gale * LAW.lift;","s.fade = (WFADE * LAW.gale + AFADE * sm(18, 35, t) * (1 - .6 * sm(.6, .9, LAW.L / 2))) * LAW.lift;")
r("+ WROUGH * LAW.gale * sm(10, 25, t); s.blind","+ WROUGH * LAW.gale * sm(10, 25, t) + AROUGH * LAW.lift * sm(8, 14, t); s.blind")
open(sys.argv[2],"w").write(s)
