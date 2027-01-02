"""loose_part.py IN OUT : gas that the ball left behind round the stem mixed away at a quarter of the cap's rate: a piece hung there loose. LOOSEK: its share of the rate"""
import sys; s=open(sys.argv[1]).read()
def r(a,b,n=1):
    global s; assert s.count(a)==n,(s.count(a),a); s=s.replace(a,b)
r("wp.lerp(1.0, 0.25 * s.gone, low)","wp.lerp(1.0, LOOSEK * s.gone, low)")
r("HX = (NX - 1) / 2\n","HX = (NX - 1) / 2\nLOOSEK = float(os.environ.get('LOOSEK', 3.))\n")
open(sys.argv[2],"w").write(s)
