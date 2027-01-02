"""wind_part.py IN OUT : a small burst is its own kind. The same wind is stronger beside a slower rise: the rise goes as L^.5, so LAW.gale = L^-.5 - 1 over 15 kt's own (1 kt .72, 5 kt .25, 15 kt and more 0).
By it the stem and the cap are bent by short layers of wind, torn at the edge; on the ground more dust for the size and it stays brown; in the air a smaller cap and a thin faint thread that is mixed away as it climbs."""
import sys; s=open(sys.argv[1]).read()
def r(a,b,n=1):
    global s; assert s.count(a)==n,(s.count(a),a); s=s.replace(a,b)
r("HX = (NX - 1) / 2\n","HX = (NX - 1) / 2\nWLAY, WCAP, WROUGH, WWAVE, WTHICK, WBROWN, WSMALL, WTHIN, WFAINT, WFADE, WTORN = [float(os.environ.get(k, v)) for k, v in dict(WLAY=3.5, WCAP=1.4, WROUGH=1.5, WWAVE=1., WTHICK=.5, WBROWN=1., WSMALL=.25, WTHIN=.3, WFAINT=.7, WFADE=.03, WTORN=.7).items()]\n")
r("l.hr = h / l.R\n","l.hr = h / l.R; l.gale = max(0., l.L ** -.5 - 1)\n")
r("    rs = min(max(104., .18 * a), 207.) * (1 - .5 * sm(1.2, 3.4, LAW.hr))\n","""    k = 1 - WSMALL * LAW.gale * LAW.lift * sm(6, 25, t); rs = min(max(104., .18 * a), 207.) * (1 - .5 * sm(1.2, 3.4, LAW.hr)) * (1 + LAW.gale * (WTHICK * (1 - LAW.lift) * sm(8, 20, t) - WTHIN * LAW.lift)); a *= k; b *= k
""")
r("* (1 - sm(24, 40, t)); s.blind","* (1 - sm(24, 40, t)) + WROUGH * LAW.gale * sm(10, 25, t); s.blind")
r("s.pale = .5 * LAW.soil * sm(40, 130, t)","s.pale = .5 * LAW.soil * sm(40, 130, t) * max(0., 1 - WBROWN * LAW.gale)")
r("lay = np.where(above, lay[cap].mean(), lay)","""lay = lay + WLAY * LAW.gale * GUST / LAW.L ** .5 * sum(k_ * math.exp(-(4 * s.rs * LAW.L / l_) ** 2) * np.sin(6.283 * (zr / l_ + f_)) for k_, l_, f_ in zip((1., .7), (1100., 480.), c.air[::-1])) * np.clip(zr / 250., 0, 1) * sm(8, 20, c.t); lm_ = lay[cap].mean(); lay = np.where(above, lm_ + min(1., WCAP * LAW.gale) * np.where(z < s.top, lay - lm_, 0), lay)""")
r("s.w1 = wp.vec4(.13 * on_ * (1 + ROPE * s.free)","s.w1 = wp.vec4(.13 * on_ * (1 + ROPE * s.free) * (1 + WWAVE * LAW.gale * (1 - s.free))")
r("    hot0 = ht / wp.max(g, 1.0e-3)\n","    du *= wp.exp(-s.dt * s.fade * wp.smoothstep(100.0, 500.0, p[2]))\n    hot0 = ht / wp.max(g, 1.0e-3)\n")
r("    gro: float; lob: float;","    fade: float; gro: float; lob: float;")
r("s.lc = LC / LAW.L;","s.lc = LC / LAW.L; s.fade = WFADE * LAW.gale * LAW.lift;")
r("kd = 40 / (2 * s.rs) / 113","kd = 40 / (2 * s.rs) / 113 * (1 - WFAINT * LAW.gale * LAW.lift)")
r("e.cap = o.cap; e.stem","e.cap = o.cap * (1 + WTORN * LAW.gale * sm(16, 35, c.t)); e.stem")
r("    dirt = np.array([.90, .84, .77]);","    dirt = np.array([.90, .84, .77]) - min(1., WBROWN * LAW.gale) * np.array([.12, .17, .21]);")
open(sys.argv[2],"w").write(s)
