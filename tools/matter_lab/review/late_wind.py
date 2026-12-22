"""Why the air of the ten-minute run never calms: the same cloud in a smaller box with one term switched off at a time (150 s)."""
import _path, sys, numpy as np, lab, strike
h = 8.; n = (32, 48, 32); kind = sys.argv[1]; conf = 0. if kind == 'noconf' else .25; N2 = 0. if kind == 'neutral' else 1e-4
s = lab.Sim(n, h, wind=(0, 0, 0), conf=conf); out = []
while s.time < 150:
    so, w = strike.missile(s, (128, 0, 128), s.time); s.step(.25, so, wave=w, N2=N2, mac=kind != 'nomac')
    if round(s.time / .25) % 120 == 0:
        u = s.rd(s.U)[:-1, :-1, :-1, :3]; v = np.sqrt((u**2).sum(-1)); i = np.unravel_index(v.argmax(), v.shape); a = s.rd(s.S); m = a[..., 0]; b = a[..., 3]
        out.append(f'{s.time:.0f} s: max {v.max():.1f} m/s at cell x{i[2]} y{i[1]} z{i[0]}, where the matter is {(v*m).sum()/m.sum():.1f}, inner box rms {np.sqrt((v[6:-6, :-6, 6:-6]**2).mean()):.1f}, buoyancy {b.min():.2f}..{b.max():.2f}')
print(kind + '\n  ' + '\n  '.join(out))
