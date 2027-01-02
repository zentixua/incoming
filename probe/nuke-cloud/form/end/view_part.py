"""pictures only: one sky for eight clouds (light and glow are kept apart, the eye is set once for all), and clouds without their sky for one wide still"""
s = open('j.py').read()
def r(a, b):
    global s
    assert s.count(a) == 1, (s.count(a), a[:90]); s = s.replace(a, b)
r("    lc: float;", "    lc: float; bare: float;")
r("col + T * (wp.vec3(0.80, 0.86, 0.88)", "col + (1.0 - s.bare) * T * (wp.vec3(0.80, 0.86, 0.88)")
r("s.e0 = .5 * kg * s.h\n", "s.e0 = .5 * kg * s.h; s.bare = getattr(c, 'bare', 0.)\n")
i = s.index("im = (im - em) * (1 - (DIM +"); j = s.index(" + em", i); k = s[i:j].replace("im = (im - em) * (1 - ", "c.dim = ")[:-1]
s = s[:i] + k + "; c.cold = im - em; c.glow = em; c.halo = np.zeros_like(im); " + s[i:]
r("b = b * (1 + GLOW * s.blind); im =", "b = b * (1 + GLOW * s.blind); c.halo = b; im =")
r("""Image.fromarray(c.picture(x - w / 2, w, w * 1.125, 960, 40)).resize((480, 540), Image.BOX).save(f"{o.film}/{n_}.png", compress_level=3); continue""",
"""c.picture(x - w / 2, w, w * 1.125, 960, 40); gl = 1 - (1 - np.clip(c.glow, 0, 1)) * (1 - np.clip(c.halo, 0, 1)); pair = []
                for q in (c.cold, c.glow, c.halo): q = np.clip(q, 0, 1); pair.append(np.sqrt(q.reshape(540, 2, 480, 2, 3).mean((1, 3))) * 255)
                Image.fromarray(np.concatenate(pair).round().astype(np.uint8)).save(f"{o.film}/{n_}.png", compress_level=3); open(f"{o.film}/dim.txt", "a").write(f"{n_} {c.dim:.4f}\\n")
                if not film:                                 # the last one, 150 s true: once with its sky and once without, 17.5 m a pixel, twice as fine
                    px = 17.5 / 2 / LAW.L; n = 1600; raw = []
                    for c.bare in (0., 1.): c.picture(x - n * px / 2, n * px, 2200 * px, n, 60); raw.append(c.cold + c.glow)
                    c.bare = 0.; np.savez_compressed(f"{o.film}/wide.npz", sky=raw[0].astype(np.float16), bare=raw[1].astype(np.float16))
                continue""")
s = s.replace("gl = 1 - (1 - np.clip(c.glow, 0, 1)) * (1 - np.clip(c.halo, 0, 1)); ", "")
open('j.py', 'w').write(s)
