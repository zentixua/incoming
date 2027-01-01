"""stem and foot, over final's or final2's mk.py: put before the last writing of j.py
    from stemfoot import stemfoot; s = stemfoot(s)"""
def stemfoot(s):
    def r(a, b):
        nonlocal s
        assert s.count(a) == 1, (s.count(a), a[:90]); s = s.replace(a, b)
    # the onion on the stem was the girth law's collar, a round thickening at a fixed share of the cap's height: gone, the climbing waves and the eddies shape the stem
    r("two waves that climb, a collar in two starts of three, a waist under the cap", "two waves that climb, a waist under the cap")
    r("    c = (z - s.w2[0]) / (0.9 * s.rs); w = (z", "    w = (z")
    r("b + s.w2[1] * wp.exp(-c * c) - s.w2[3]", "b - s.w2[3]")
    r("s.w2 = wp.vec4(low_ * (.72 + .2 * rg[3]), (.75 if rg[2] < .67 else 0.) * on_, low_", "s.w2 = wp.vec4(0., 0., low_")
    # the foot ran out into a plate's rim: what lies far out is thin and low, so it settles first
    r("    dst[i, j, k] = q if q > 0.002 else 0.0", "    far = r / R + 0.25 * (tile(nz, p / 240.0 + wp.vec3(0.7, 0.2, 0.0)) - 0.5)\n"
      "    q *= wp.exp(-f.dt * wp.smoothstep(10.0, 30.0, f.t) * (RIMF * wp.smoothstep(0.45, 1.05, far) + RIMH * wp.smoothstep(0.7, 1.5, p[2] / (f.H * wp.max(0.08, 1.05 - far)))))\n    dst[i, j, k] = q if q > 0.002 else 0.0")
    r("class Ft:", "class Ft:") if False else None
    i = s.index("@wp.struct\nclass Ft:"); s = s[:i] + "RIMF, RIMH = [float(os.environ.get(k, v)) for k, v in dict(RIMF=.04, RIMH=.04).items()]          # a second, at the rim; above the wedge\n" + s[i:]
    return s
