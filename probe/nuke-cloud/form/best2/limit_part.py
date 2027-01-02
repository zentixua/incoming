"""limit_part.py IN OUT : after mix_part.py (any place later). The same limit for the great layers of wind, all yields: where the axis stands stretched by more than about GMAX the eddies of that shear mix it along the height: K = 2 x (rms of the layers) x size / GMAX x (strain / GMAX)^2.
Small strain is left alone, so the first minutes do not change; a kink in the stem and the step under the cap cannot grow without end."""
import sys; s=open(sys.argv[1]).read()
def r(a,b,n=1):
    global s; assert s.count(a)==n,(s.count(a),a[:90]); s=s.replace(a,b)
r("            if LAW.gale > 0:                                 # what its own","""            if LIMIT > 0:
                sm_ = lambda v: np.convolve(np.pad(v, 2, 'edge'), np.ones(5) / 5, 'valid'); ga = sm_(np.abs(np.gradient(new) / s.h)); ua = w + lay; on_z = (z < s.top) & (z > 2 * s.h)
                Kb = LIMIT * 2 * float(ua[on_z].std()) / GMAX * np.interp(z, [s.zc - 1.5 * s.b, s.zc - .5 * s.b], [min(2 * s.rs, .5 * s.b), .5 * s.b]) * np.minimum(4., (ga / GMAX) ** 2) / s.h ** 2; Kb = np.minimum(Kb[1:], Kb[:-1]) * .5 + np.maximum(Kb[1:], Kb[:-1]) * .5
                nb = max(1, math.ceil(float(Kb.max()) * dt / .2))
                for _ in range(nb): fl = Kb * np.diff(new); new = new + dt / nb * (np.append(fl, 0.) - np.insert(fl, 0, Kb[0] * new[0] * 0.))
                if c.n % 60 == 0: print(f"limit {c.t:.0f}: strain of the axis {float(ga[on_z].max()):.2f}, K {float(Kb.max()) * s.h ** 2:.0f}", flush=True)
            if LAW.gale > 0:                                 # what its own""")
r("GMAX, MIX, SOFT0","LIMIT = float(os.environ.get('LIMIT', 4))\nGMAX, MIX, SOFT0")
open(sys.argv[2],"w").write(s)
