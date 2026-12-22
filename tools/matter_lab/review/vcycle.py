"""One V-cycle: how much of a blast's divergence is left in open air and in a town of hollow houses, and what the leftover does to
uniform matter. 'brick' stops at one cell a brick with 2 sweeps, as design section 4.5; 'full' is the lab's own bottom solve."""
import _path, numpy as np, lab, strike
def town(n, g=4, step=16, w=9):
    o = np.ones(n[::-1], bool); o[:, :g, :] = False; r = np.random.RandomState(1)
    for x in range(3, n[0] - w, step):
        for z in range(3, n[2] - w, step):
            h = r.randint(4, 14); o[z:z+w, g:g+h, x:x+w] = False; o[z+1:z+w-1, g:g+h-1, x+1:x+w-1] = True
            if r.rand() < .7: o[z+4, g:g+2, x] = True
    return o
def res(s):
    L = s.lv[0]; L['P'].use(0); L['F'].use(1); L['R'].use(2); s.img(L['E']); s.run('mg', L['m'], M=L['m'], OP=1)
    return np.frombuffer(L['E'].read(), 'f4')
if __name__ == '__main__':
    for name, n, houses in (('open air', (256, 128, 256), 0), ('town', (256, 128, 256), 1), ('town', (128, 64, 128), 1)):
        for kind in ('full', 'brick'):
            s = lab.Sim(n, 1., wind=(0, 0, 0), conf=0, open_cells=town(n) if houses else None)
            if kind == 'brick': s.lv = s.lv[:5]; sm = s.smooth; s.smooth = lambda L, k, sm=sm: sm(L, min(k, 2))
            x = np.arange(n[0]) - n[0] / 2 + .5; Z, Y, X = np.meshgrid(x, np.arange(n[1]) + .5, x, indexing='ij'); r = np.sqrt(X**2 + Y**2 + Z**2)
            k = 40 * np.exp(-(r / 12)**2); u = np.zeros((n[2]+1, n[1]+1, n[0]+1, 4), 'f4')
            for i, c in enumerate((X, Y, Z)): u[:-1, :-1, :-1, i] = k * c / r
            u[..., :3] *= s.rd(s.F)[..., :3] > 0; s.U.write(u.astype('f2').tobytes())
            s.U.use(0); s.F.use(1); s.S.use(2); s.img(s.D); s.run('div', s.nn); d0 = np.sqrt((np.frombuffer(s.D.read(), 'f4')**2).mean())
            out = []
            for _ in range(5): s.vcyc(); out.append(np.sqrt((res(s)**2).mean()) / d0)
            print(f'{name} {n}, {kind}, {len(s.lv)} levels: divergence left after 1-5 cycles', ' '.join(f'{v*100:.1f}%' for v in out), flush=True); s.c.release()
    n = (96, 48, 96)
    for cyc in (1, 2, 4): # live strike in the town, warm start as in the design
        s = lab.Sim(n, 1., wind=(5, 0, 0), conf=.25, open_cells=town(n)); pr = s.project; s.project = lambda c=cyc, pr=pr: pr(c); worst = []
        for i in range(24):
            so, w = strike.missile(s, (48, 4, 48), s.time, W=50); s.step(.05, so, wave=w)
            u = s.rd(s.U); q = u[..., :3] * s.rd(s.F)[..., :3]; d = q[:-1,:-1,1:,0]-q[:-1,:-1,:-1,0]+q[:-1,1:,:-1,1]-q[:-1,:-1,:-1,1]+q[1:,:-1,:-1,2]-q[:-1,:-1,:-1,2]
            worst.append((np.abs(d).max(), np.percentile(np.abs(d), 99.9)))
        w = np.array(worst); print(f'town strike, {cyc} cycle(s) a step: divergence max {w[:,0].max():.2f} 1/s, 99.9 % {w[:,1].max():.2f}; matter changes by up to {w[:,0].max()*5:.0f} % a step in the worst cell', flush=True); s.c.release()
