"""The same missile strike at 1.25, 2.5 and 5 m cells (the levels a budget or a late joiner would use): height, width, darkness."""
import _path, sys, numpy as np, lab, strike
h, dt = float(sys.argv[1]), float(sys.argv[2]); conf = float(sys.argv[3]) if len(sys.argv) > 3 else .25; T = [2, 4, 6, 9]; B = (140, 160, 140); m = 2 ** round(np.log2(h / 1.25))
n = tuple(int(b / h) for b in B); s = lab.Sim(n, h, wind=(3, 0, 1), conf=conf); k = 0
while k < len(T):
    so, w = strike.missile(s, (62, 0, 60), s.time); s.step(dt, so, wave=w)
    if s.time >= T[k] - 1e-6:
        a = s.rd(s.S)[..., :3].sum(-1); y = (np.arange(n[1]) + .5) * h; tau = a.sum(0) * h  # side optical depth [y,x]
        seen = tau > .2; yy = y[seen.any(1)]; top = yy.max() if len(yy) else 0; up = y > 20
        wid = seen[up].sum(1).max() * h if up.any() else 0
        occ = a > 1e-3; b = [max(1, x // 16) for x in n]
        bricks = sum(occ[z:z+16, yb:yb+16, x:x+16].any() for z in range(0, n[2], 16) for yb in range(0, n[1], 16) for x in range(0, n[0], 16))
        aloft = a[:, up, :].sum() * h**3; pk = a[:, up, :].max()
        cy = (a[:, up, :].sum((0, 2)) * y[up]).sum() / max(a[:, up, :].sum(), 1e-9)
        u = s.rd(s.U)[:-1, :-1, :-1, :3]; g = np.stack([np.diff(u[..., i], axis=2 - j, append=0) / h for i in range(3) for j in range(3)], -1)[1:-1, 1:-1, 1:-1]
        st = np.sqrt(((g + g[..., [0, 3, 6, 1, 4, 7, 2, 5, 8]])**2).sum(-1) / 2); w = a[1:-1, 1:-1, 1:-1]; o = np.argsort(st.ravel()); cw = np.cumsum(w.ravel()[o]); q50, q90 = (st.ravel()[o][np.searchsorted(cw, f * cw[-1])] for f in (.5, .9))
        print(f'strain where the matter is: median {q50:.2f} 1/s, 90 % {q90:.2f} 1/s;', end=' ')
        print(f'h {h} dt {dt} t {T[k]}: top {top:.1f} m, width above 20 m {wid:.1f} m, matter above 20 m {aloft:.0f} centred at {cy:.1f} m, peak {pk:.2f} 1/m, side tau {tau[up].max():.1f}; bricks with matter {bricks} = {bricks*4096/1e6:.2f} M cells, umax {s.stats()["umax"]:.0f}', flush=True)
        k += 1
