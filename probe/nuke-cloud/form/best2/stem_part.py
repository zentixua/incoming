"""stem_part.py IN OUT : the free stem's thickness wave. It was doubled (ROPE) and its long wave, 16 stem radii, is as long as a big burst's whole stem: one bulge took the dust in and stood when the draught died.
LONG: what is left of the long wave on a free stem; RIMC: 1/s, how soon thin dust that stands beside a free stem under the cap mixes away: its old rate died with the draught, and a collar hung there"""
import sys; s=open(sys.argv[1]).read()
def r(a,b,n=1):
    global s; assert s.count(a)==n,(s.count(a),a); s=s.replace(a,b)
r("b = 1.0 + s.w1[0] * wp.sin(q / 2.6 + s.w1[1])","b = 1.0 + s.w1[0] * s.w2[0] * wp.sin(q / 2.6 + s.w1[1])")
r("s.w2 = wp.vec4(0., 0., low_","s.w2 = wp.vec4(1 - (1 - LONG) * s.free, 0., low_")
a="    hot0 = ht / wp.max(g, 1.0e-3)\n"
r(a,"    if s.free > 0.0: du *= wp.exp(-s.dt * RIMC * s.free * s.roll * wp.smoothstep(-2.4, -1.5, zn) * (1.0 - wp.smoothstep(0.2, 0.6, g)) * wp.smoothstep(1.2, 2.2, wp.sqrt(p[0] * p[0] + p[1] * p[1]) / s.rs))\n"+a)
r("HX = (NX - 1) / 2\n","HX = (NX - 1) / 2\nLONG, RIMC = [float(os.environ.get(k, v)) for k, v in dict(LONG=0., RIMC=.3).items()]\n")
r("dict(PLUG=1., TILT=.35, RAGH=2., ROPE=1.","dict(PLUG=1., TILT=.35, RAGH=2., ROPE=.3")
# the torn hollow under a free cap stood over the stem's narrow end: late on a gap showed there. It fills more
r("* (1 - FILLB * late_)","* (1 - (FILLB + (FILLA - FILLB) * LAW.lift) * late_)")
r("LONG, RIMC = ","LONG, RIMC, FILLA = "); r("dict(LONG=0., RIMC=.3)","dict(LONG=0., RIMC=.3, FILLA=1.)")
r("'AIRH': 0.14","'AIRH': 0.0")   # the height that the filled hollow gives takes its place
open(sys.argv[2],"w").write(s)
