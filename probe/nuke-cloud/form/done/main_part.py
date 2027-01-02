if __name__ == "__main__":
    a = argparse.ArgumentParser()
    a.add_argument("out"); a.add_argument("--kt", type=float, default=15, help="yield, kt"); a.add_argument("--hob", type=float, default=0, help="burst height, m"); a.add_argument("--seed", type=int, default=1)
    a.add_argument("--wind", type=lambda v: [float(q) for q in v.split(",")], default=[2., 5.]); a.add_argument("--shed", type=float, default=.45)
    a.add_argument("--marks", default="6,10,22,60,120,260", help="in 15 kt seconds: real ones are (kt/15)^.2 times as long"); a.add_argument("--one", type=float, default=0, help="metres a pixel of the picture to one scale")
    a.add_argument("--size", type=int, default=420); [a.add_argument("--" + k, type=float, default=v) for k, v in dict(cap=.95, stem=.13, big=1., life=1., crisp=0., thin=.55, edge=1.4, lumps=20., fade=1.5, ring=1., n=20, r0=.35, r1=.55, feed=2., cool=.35).items()]
    a.add_argument("--show", default=""); a.add_argument("--skip", type=int, default=1); a.add_argument("--film", default=""); a.add_argument("--till", type=float, default=150)
    o = a.parse_args(); o.tornado = 0; o.vmax = 0
    LAW = Law(o.kt, o.hob); l = LAW
    print(f"{o.kt:g} kt at {o.hob:.0f} m: R {l.R:.0f} m, {l.hr:.2f} R high, soil {l.soil:.3f}, free {l.lift:.2f}")
    c = Cloud(o.seed, o); c.step(1e-3); c.t = 1.; c.n = 0; marks = [float(v) for v in o.marks.split(",") if v]; end = marks[-1]; cost = []; real = []; film = []
    if o.show:                                               # a: 1..30 at 12 a second, b: then one a half second, in 15 kt time; each film to its own scale, fixed through each half
        os.makedirs(o.show, exist_ok=True); A, B = [max(q, given(t_)[0] * 1.06 / 690, given(t_)[1] * 2.5 / 480) for q, t_ in ((7., 30.), (12., o.till))]
        film = [(1 + k / 12, f"a-{k:04d}", A) for k in range(0, 348, o.skip)] + [(30 + k / 2, f"b-{k:04d}", B) for k in range(0, int(2 * (o.till - 30)), o.skip)]
        print(f"film: a {A * LAW.L:.1f} m a pixel, b {B * LAW.L:.1f}; real seconds = t x {LAW.T:.3f}", flush=True)
    if o.film:                                               # one picture a 1/24 s to 30 s, then one a 1/4 s: six times as quick. One camera, it draws back by the law's own height and width, smoothed, never forward
        os.makedirs(o.film, exist_ok=True); g_ = np.geomspace(.5, 200, 400); w_ = np.log([max(1.16 * q[0], 1.3 * 2 * q[1]) for q in map(given, g_)])
        w_ = np.maximum.accumulate(np.convolve(np.pad(w_, 30, "edge"), np.hanning(61) / np.hanning(61).sum(), "valid")); wide = lambda t: 1.03 * float(np.exp(np.interp(math.log(t), np.log(g_), w_)))
        film = [(1 + k / 24, f"f-{k:04d}", 0) for k in range(696)] + [(30 + k / 4, f"f-{696 + k:04d}", 0) for k in range(481)]
        print(f"film: one clock, real seconds = t x {LAW.T:.3f}; the picture {wide(1) * LAW.L / 1e3:.2f} km wide at 1 s, {wide(30) * LAW.L / 1e3:.2f} at 30, {wide(150) * LAW.L / 1e3:.2f} at 150", flush=True)
    while marks or film:
        while film and c.t >= film[0][0] - 1e-3:
            t_, n_, px = film.pop(0)
            if o.film:
                w = wide(t_); x = .5 * float(np.interp(.6 * given(t_)[0], (np.arange(NZ) + .5) * given(t_)[5] / NZ, c.D))
                Image.fromarray(c.picture(x - w / 2, w, w, 1440, 48)).resize((720, 720), Image.BOX).save(f"{o.film}/{n_}.png", compress_level=3); continue
            big = 2 if t_ < 17 else 1; im = Image.fromarray(c.picture(-240 * px, 480 * px, 720 * px, 480 * big, 20 * big))
            (im.resize((480, 720), Image.BOX) if big == 2 else im).save(f"{o.show}/{n_}.png", compress_level=1)
        if marks and c.t >= marks[0] - 1e-3:
            t = marks.pop(0); p = given(t); w = max(.95 * p[0], 1.25 * 2 * p[1], 1900.); x = float(np.interp(.6 * p[0], (np.arange(NZ) + .5) * p[5] / NZ, c.D))
            Image.fromarray(c.picture(x - w / 2, w, w * 1.15, o.size, 6)).save(f"{o.out}-{t:g}.png")
            if t <= 30:                                      # close: the ball and what is under it
                top = p[0]
                if LAW.hr < 1: W_ = 1.12 * top; im = c.picture(x - W_ / 2, W_, W_, 560, 8)
                else:
                    W_ = 4.4 * p[1]; px = W_ / 560; wf = max(1.1 * top + .3 * W_, W_); im = c.picture(x - wf / 2, wf, wf, int(wf / px), 8); n_ = im.shape[0]; zc = n_ - 8 - int((p[3] - .25 * p[2]) / px); y0 = min(max(0, zc - 280), n_ - 560); x0 = im.shape[1] // 2 - 280; im = im[y0:y0 + 560, x0:x0 + 560]
                Image.fromarray(im).save(f"{o.out}-{t:g}-close.png")
            if o.one:
                w1 = max(2.4 * p[1], .5 * p[0]) ; n = int(w1 * l.L / o.one) // 2 * 2; Image.fromarray(c.picture(x - w1 / 2, w1, 1.06 * p[0], n, 2)).save(f"{o.out}-{t:g}-one.png")
            G, Q = c.og.numpy(), c.od.numpy(); h = p[5] / NZ; m = [measure.outline(G.sum(x) * h, Q.sum(x) * h, h) for x in (0, 1)]
            # how high the dust stands under the cap, on the axis
            d = Q[NX // 2 - 3:NX // 2 + 4].max((0, 1)) * 113 * h; z = (np.arange(NZ) + .5) * h; lo = np.nonzero(d < .05)[0]; gap = (p[0] - 2.2 * p[2] - (z[lo[0]] if len(lo) else 1e9)) * l.L
            if None not in m: print(f"{t:4.0f} -> {t * l.T:4.0f} s real: " + " ".join(f"{k} {np.mean([q[k] for q in m]) * l.L / 1000:.2f}" for k in ("top", "cap", "tall", "stem")) + f" km | law top {p[0] * l.L / 1e3:.2f} W {2 * p[1] * l.L / 1e3:.2f} H {2 * p[2] * l.L / 1e3:.2f} | gap {gap / 1e3:.2f} km | cell {h * l.L:.0f} m, live {c.cells[-1] / 1e6:.2f} M, U {p[0] and state(t, .1, o).U:.0f}", flush=True)
        s = c.s; dt = 1 / 12 if c.t < 30 else min(.6, max(1 / 12, 1.3 * s.h / (2.3 * s.V + 5)))      # a step carries the quickest smoke by a cell or so
        dt = min([dt] + [max(1e-3, q - c.t) for q in marks[:1] + [f[0] for f in film[:1]]])
        wp.synchronize(); q = time.perf_counter(); c.step(dt); wp.synchronize(); cost.append(time.perf_counter() - q); real.append(dt * l.T)
    k = np.array(c.cells[1:]) / 1e6; rt = np.cumsum(real)
    for lo, hi in ((0, 29), (29, 1e9)):
        q = [i for i in range(30, len(cost)) if lo <= rt[i] / l.T < hi]
        if q: print(f"{'young' if lo == 0 else 'grown'}: {1000 * np.median(np.array(cost)[q]):.1f} ms a step, {1 / np.mean(np.array(real)[q]):.1f} steps a real second, live cells {np.median(k[q]):.2f} M, most {k[q].max():.2f}")
    print(f"MB on the card {(wp.get_device().total_memory - wp.get_device().free_memory) / 1e6:.0f}; {NX}x{NX}x{NZ}")
