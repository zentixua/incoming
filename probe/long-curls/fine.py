# How much motion of each size the air in the smoke of a saved strike holds: fine.py state... ; waves of about 2-4, 4-8, 8-16 cells of 2 m, m/s, where there is smoke
import sys, numpy as np
from scipy.ndimage import gaussian_filter as G
from spectrum import vols, grid
for f in sys.argv[1:]:
    u, m, br, t = vols(f); best = max(br, key=lambda k: m[br[k]//64*18+1:br[k]//64*18+17, br[k]//8 % 8*18+1:br[k]//8 % 8*18+17, br[k] % 8*18+1:br[k] % 8*18+17, :3].sum()*(8**k[0]) if k[0] < 4 else 0)
    xs, ys, zs, v, s, lev = grid(u, m, br, (-120, 120, 2, 200, -120, 120), 2.); on = s*2 > .05; e = []
    for lo, hi in ((.65, 1.3), (1.3, 2.6), (2.6, 5.2)): e.append(np.sqrt(sum(((G(v[..., a], lo)-G(v[..., a], hi))[on]**2).mean() for a in range(3))))
    print(f'{f.split("/")[-2]} {t:.1f} s: {on.sum()*8:.0f} m3 of smoke, its edge {np.sqrt(sum(np.gradient(G(s,1))[a]**2 for a in range(3)))[on].mean()/s[on].mean():.3f} a cell; air by size ' + ' '.join(f'{x:.2f}' for x in e))
