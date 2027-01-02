# plus_part.py IN OUT : end/j.py -> light out of the depth: one glow field from the heat grid; fire that dies lobe by lobe, last in the folds; sun against shade sooner
import sys
s = open(sys.argv[1]).read()
def r(a, b, n=1):
    global s
    if s.count(a) != n: print('MISS', s.count(a), repr(a[:170])); return
    s = s.replace(a, b)
r("PLUG, TILT,", "SEEP, GAS, AIR, SEE0, SEE1, KEEPIN, LASTS, SOFTA, SOFTB, CALMH, LA0, LA1, DEEPR, EMB, EM0, EM1, EF0, EF1, EZ, PALE, FO0, FO1 = [float(os.environ.get(k, v)) for k, v in dict(SEEP=16., GAS=.5, AIR=.15, SEE0=.1, SEE1=2., KEEPIN=.03, LASTS=.9, SOFTA=.7, SOFTB=2., CALMH=.5, LA0=2.5, LA1=3.4, DEEPR=.3, EMB=.75, EM0=.25, EM1=.5, EF0=.9, EF1=1.6, EZ=.1, PALE=.6, FO0=1., FO1=6.).items()]; PLUG, TILT,")
r("    lc: float;", "    lc: float; q: float;"); r("q = t / TR; s.lc =", "q = t / TR; s.q = q; s.lc =")
# the fire's edge is soft in the rich lobes and crisp in the poor ones; the young ball has no dark seam round each billow
r("due = wp.lerp(COLDEST, 1.0, wp.clamp((hgt[i, j, k][0] + 0.15 * bell - cut) / SPAN, 0.0, 1.0))",
  "hh = wp.lerp(hgt[i, j, k][0], 0.5 + CALMH * (hgt[i, j, k][0] - 0.5), 1.0 - wp.smoothstep(0.75, 1.15, s.q)); sp = SPAN * wp.lerp(SOFTA, SOFTB, wp.clamp(own, 0.0, 1.0)); due = wp.lerp(COLDEST, 1.0, wp.clamp((hh + 0.15 * bell - cut) / sp + 0.5 * (1.0 - SPAN / sp), 0.0, 1.0))")
# a lump goes out at its own time, and from outside: its heart stays hot, longest in the rich ones and under the cap
r("have = s.last * wp.exp(", "late = LASTS * (wp.clamp(own, 0.0, 1.0) - 0.5) + DEEPR * (1.0 - wp.smoothstep(-0.6, 0.3, zn)); have = (1.0 - wp.smoothstep(LA0 + late, LA1 + late, s.q)) * wp.exp(")
r("(out + big) * (0.3 + 0.7 * open)", "(out + big) * (wp.lerp(KEEPIN, 0.3, wp.smoothstep(LA0 + late, LA1 + late, s.q)) + 0.7 * open)")
# sun against shade as soon as the fire fades
for a, b in (("FILL=.3,", "FILL=.34,"), ("MANY=.2,", "MANY=.15,"), ("SUNW=1.25,", "SUNW=1.45,"), ("SIDE0=1.8, SIDE1=3.2,", "SIDE0=1.4, SIDE1=2.4,")): r(a, b)
# the last light: what the folds under the cap keep from the air, in the rich lumps
r("    # fresh air cools it from the top and the outside;", "    hot0 = ht / wp.max(g, 1.0e-3)\n    # fresh air cools it from the top and the outside;")
r("        ht = q1 * g\n", """        q1 = wp.max(q1, wp.min(hot0, EMB * (1.0 - 0.18 * wp.smoothstep(2.1, 2.7, s.q)) * wp.smoothstep(EM0, EM1, own) * (1.0 - wp.smoothstep(LA0 + late, LA1 + late, s.q)) * (1.0 - wp.smoothstep(EZ - 0.5, EZ, zn)) * (1.0 - wp.smoothstep(EF0, EF1, bare))))
        ht = q1 * g
""")
# the glow field: fire as it shines within, carried out through soot, folds and dust, each block of four cells dimmer by what stands in it
i = s.index("@wp.kernel\ndef lamps("); j = s.index("@wp.kernel\ndef view(")
s = s[:i] + '''@wp.kernel
def lamps(m: wp.array3d(dtype=wp.vec4), T0: float, kt: float, o: wp.array3d(dtype=float), w: wp.array3d(dtype=float)):
    """a block of four cells: how bright its gas is (0 to 1 after the tone curve), and what part of light gets through it"""
    i, j, k = wp.tid(); y = float(0.0); t = float(0.0)
    for a in range(8):
        f = at3(m, 4 * i + 1 + 2 * (a & 1), 4 * j + 1 + 2 * ((a >> 1) & 1), 4 * k + 1 + 2 * (a >> 2))
        if f[1] > 0.02: y += tone(glow(288.0 + (T0 - 288.0) * burn(wp.min(1.0, f[1] / f[0]))), kt)[0] * f[0]
        t += f[0] + 0.5 * f[3]
    o[i, j, k] = y / 8.0; w[i, j, k] = wp.exp(-AIR - GAS * t / 8.0)

@wp.kernel
def seep(y: wp.array3d(dtype=float), w: wp.array3d(dtype=float), f: wp.array3d(dtype=float), o: wp.array3d(dtype=float)):
    """light goes on from block to block: half of what the brightest neighbour has, half of their mean"""
    i, j, k = wp.tid(); I = f.shape[0] - 1; J = f.shape[1] - 1; K = f.shape[2] - 1
    a = f[wp.max(i - 1, 0), j, k]; b = f[wp.min(i + 1, I), j, k]; c = f[i, wp.max(j - 1, 0), k]; d = f[i, wp.min(j + 1, J), k]; e = f[i, j, wp.max(k - 1, 0)]; g = f[i, j, wp.min(k + 1, K)]
    o[i, j, k] = wp.max(y[i, j, k], w[i, j, k] * (0.5 * wp.max(wp.max(wp.max(a, b), wp.max(c, d)), wp.max(e, g)) + (a + b + c + d + e + g) / 12.0))

@wp.kernel
def spread(f: wp.array3d(dtype=float), n: int, o: wp.array3d(dtype=float)):
    i, j, k = wp.tid(); y = float(0.0)
    for a in range(-1, 2):
        for b in range(-1, 2):
            for c in range(-1, 2):
                y += f[wp.clamp(i + a * n, 0, f.shape[0] - 1), wp.clamp(j + b * n, 0, f.shape[1] - 1), wp.clamp(k + c * n, 0, f.shape[2] - 1)]
    o[i, j, k] = y / 27.0

''' + s[j:]
r("        wp.launch(lamps, c.fld[0].shape, [c.m, core_k(c.t), s.tone, c.fld[0]])\n        for st_ in (1, 1, 2, 2): wp.launch(spread, c.fld[0].shape, [c.fld[0], st_, c.fld[1]]); c.fld.reverse()\n", "        c.glowfield(s)\n")
r("    def picture(c, left,", '''    def glowfield(c, s):
        """light out of the depth on every fourth cell, 0 to 1: ten passes"""
        y, w = wp.zeros_like(c.fld[0]), wp.zeros_like(c.fld[0]); N = y.shape
        wp.launch(lamps, N, [c.m, core_k(c.t), s.tone, y, w]); wp.copy(c.fld[0], y)
        for _ in range(8): wp.launch(seep, N, [y, w, c.fld[0], c.fld[1]]); c.fld.reverse()
        wp.launch(spread, N, [c.fld[0], 1, c.fld[1]]); c.fld.reverse()
    def picture(c, left,''')
r("            full = wp.max(g[0], 0.0)\n", "            full = wp.max(g[0], 0.0); fi = look.tap(fl, wp.vec3((p[0] - 1.5) / 4.0, (p[1] - 1.5) / 4.0, (p[2] - 1.5) / 4.0)); se = wp.pow(fi, SEE1) * wp.smoothstep(0.0, SEE0, fi); ember = wp.vec3(1.0, 0.16 + 0.42 * fi, 0.03 + 0.16 * fi * fi) * (SEEP * se * wp.lerp(1.0, PALE * wp.smoothstep(FO0, FO1, k), wp.smoothstep(1.7, 2.5, s.q)))\n")
r("wp.vec3(1.0, 0.55, 0.22) * (WARM * 12.0 * look.tap(fl, wp.vec3((p[0] - 1.5) / 4.0, (p[1] - 1.5) / 4.0, (p[2] - 1.5) / 4.0)))", "ember")
open(sys.argv[2], 'w').write(s)
