"""The first 1.5 s of a Grad-sized strike in the design's own cells (0.5 m, 1/20 s): is the split's air mass still positive?"""
import _path, sys, numpy as np, lab, strike
h = .5; n = (112, 48, 112); s = lab.Sim(n, h, wind=(3, 0, 1), conf=.25); at = (28, 0, 28); W = 20
for i in range(30):
    so, w = strike.missile(s, at, s.time, W=W); u = s.rd(s.U); q = u[..., :3] * s.rd(s.F)[..., :3]; k = .05 / h
    a = 1 - (q[:-1,:-1,1:,0]-q[:-1,:-1,:-1,0]) * k; b = a - (q[:-1,1:,:-1,1]-q[:-1,:-1,:-1,1]) * k; m = np.minimum(a, b); occ = s.rd(s.S)[..., :3].sum(-1) > 1e-2
    print(f't {s.time:.2f}: umax {np.abs(u).max():5.1f} m/s CFL {np.abs(u).max()*k:4.1f}, least air mass {m.min():6.2f}, cells with matter under the 0.05 clamp {(m[occ] < .05).sum() if occ.any() else 0:5d}', flush=True)
    s.step(.05, so, wave=w)
