"""Ten minutes of one missile cloud at 8 m cells and 1/4 s steps, no wind: height, darkness, what is left of its structure."""
import _path, sys, numpy as np, lab, strike
h = 8.; n = (48, 48, 48); N2 = float(sys.argv[1]) if len(sys.argv) > 1 else 1e-4; s = lab.Sim(n, h, wind=(0, 0, 0), conf=.25); T = [30, 60, 120, 240, 360, 480, 600]; k = 0
import moderngl
while k < len(T):
    so, w = strike.missile(s, (192, 0, 192), s.time); s.step(.25, so, wave=w, N2=N2)
    if s.time >= T[k] - 1e-6:
        S = s.rd(s.S); a = S[..., 0]; y = (np.arange(n[1]) + .5) * h; p = a.sum((0, 2)); cy = (p * y).sum() / p.sum(); tau = a.sum(0) * h
        m = tau > tau.max() * .1; b = (tau[:-1, :-1] + tau[1:, :-1] + tau[:-1, 1:] + tau[1:, 1:]) / 4; lap = np.abs(tau[1:-1, 1:-1] - (tau[:-2, 1:-1] + tau[2:, 1:-1] + tau[1:-1, :-2] + tau[1:-1, 2:]) / 4)[m[1:-1, 1:-1]].mean() / tau[m].mean()
        print(f't {T[k]}: soot total {a.sum()*h**3:.0f}, centre {cy:.0f} m, spread up {np.sqrt((p*(y-cy)**2).sum()/p.sum()):.0f} m, side tau max {tau.max():.2f}, cell-to-cell structure {lap*100:.1f} %, umax {np.abs(s.rd(s.U)).max():.1f} m/s, sum of buoyancy {S[..., 3].sum()*h**3:.0f}', flush=True); k += 1
