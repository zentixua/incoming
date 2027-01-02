# end_part.py IN OUT : best/j.py -> how the fire ends: smoke lightens slowly, last deep red in folds and stem, no veil on the crown
import sys
s = open(sys.argv[1]).read()
def r(a, b, n=1):
    global s
    if s.count(a) != n: print('MISS', s.count(a), repr(a[:170])); return
    s = s.replace(a, b)
r("SEEP, GAS,", "FRL, FR0, FR1, FQ0, FQ1, COOLED, LUMPP = [float(os.environ.get(k, v)) for k, v in dict(FRL=.5, FR0=.75, FR1=.75, FQ0=2.2, FQ1=3.4, COOLED=.28, LUMPP=.3).items()]; SEEP, GAS,")
for a, b in (("DRY0=1.1, DRY1=3.2", "DRY0=1.3, DRY1=5.3"), ("LA0=2.5, LA1=3.4", "LA0=3., LA1=4."), ("DEEPR=.3", "DEEPR=.5"), ("LASTS=.9", "LASTS=1.1"), ("EF0=.9, EF1=1.6", "EF0=1.8, EF1=2.8"), ("PALE=.6", "PALE=1.")): r(a, b)
# where no lump of the ring stands (the stem, the cap's foot) the gas keeps its own store
r("own = wp.lerp(hgt[i, j, k][1], Q[i, j, k] / wp.max(P[i, j, k], 0.01), s.par); lump", "own = wp.lerp(hgt[i, j, k][1], Q[i, j, k] / wp.max(P[i, j, k], 0.01), s.par * wp.smoothstep(0.0, LUMPP, P[i, j, k])); lump")
# what lingers grows redder, slowly
r("(1.0 - 0.18 * wp.smoothstep(2.1, 2.7, s.q))", "(1.0 - COOLED * wp.smoothstep(2.1, 3.5, s.q))")
# the ring's lumps took over from the billows by a weak feed against a strong loss: gas of a third to two thirds stood outside the crown as a veil.
# now they come out from beneath: full feed and no loss inside a front that runs outward, each lump at its own time
r("* wp.smoothstep(0.6, 1.0, P[i, j, k]) * s.par\n", "* wp.smoothstep(0.6, 1.0, P[i, j, k]); front = wp.max(1.0 - wp.smoothstep(0.0, 0.05, R - s.front - FRL * (Q[i, j, k] / wp.max(P[i, j, k], 0.01) - 0.5)), wp.smoothstep(0.9, 1.0, s.par)); w *= front * wp.smoothstep(0.0, 0.05, s.par)\n")
r("10.0 * wp.smoothstep(0.72 + hill, 0.86 + hill, R))", "10.0 * wp.smoothstep(0.72 + hill, 0.86 + hill, R) * (1.0 - front * wp.smoothstep(0.3, 0.8, P[i, j, k])))")
r("    lc: float; q: float;", "    lc: float; front: float; q: float;") if "    lc: float; q: float;" in s else r(" lc: float; q: float;", " lc: float; front: float; q: float;")
r("s.lc = LC / LAW.L;", "s.lc = LC / LAW.L; s.front = FR0 + FR1 * sm(FQ0, FQ1, q);")
open(sys.argv[2], 'w').write(s)
