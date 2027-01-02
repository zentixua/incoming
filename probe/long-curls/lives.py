# How much of a curl laid into a cloud's air (curl= of run.sh mushroom) is left: the run with it less the run without, state by state. lives.py <with folder> <without folder> <radius m> <x y z of its first place> second...
import sys, numpy as np
from spectrum import vols, AC, UP
def energy(a, b, at, r):
    u, _, br, t = vols(a); w, _, bw, _ = vols(b); e = 0.; lost = 0
    for k, s in br.items():
        h, v = AC[k[0]], UP[k[0]]; c = np.array([k[1]*16*h+8*h, k[2]*16*v+8*v, k[3]*16*h+8*h])
        if np.abs(c-at).max() > 6*r+8*h: continue
        if k not in bw: lost += 1; continue
        o = lambda s: (slice(s//64*18+1, s//64*18+17), slice(s//8 % 8*18+1, s//8 % 8*18+17), slice(s % 8*18+1, s % 8*18+17))
        d = ((u[o(s)][..., :3]-w[o(bw[k])][..., :3])**2).sum(-1)*h*h*v
        if k[0]:                                            # not where finer bricks hold the place
            tall = UP[k[0]]/UP[k[0]-1] > 1.5
            for i in (0, 1):
                for j in ((0, 1) if tall else (0,)):
                    for l in (0, 1):
                        if (k[0]-1, 2*k[1]+i, 2*k[2]+j if tall else k[2], 2*k[3]+l) in br: d[8*l:8*l+8, (slice(8*j, 8*j+8) if tall else slice(None)), 8*i:8*i+8] = 0
        e += d.sum()
    return t, e, lost
if __name__ == '__main__':
    a, b, r = sys.argv[1], sys.argv[2], float(sys.argv[3]); at = np.array([float(x) for x in sys.argv[4:7]]); first = None
    for s in sys.argv[7:]:
        t, e, lost = energy(f'{a}/mushroom-{s}.state', f'{b}/mushroom-{s}.state', at, r); first = first or e; print(f'{t:.2f} s: {e/first:.3f} of its energy left (bricks of one run alone: {lost})')
