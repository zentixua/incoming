"""Haze over hills when calm bricks skip the pressure and take the wind (design sections 4 and 11): 64 x 16 m cells in the design;
here cells of 16 m, a ridge of 48 m and 1:4 slopes, wind 6 m/s, haze 32 m deep over the ground."""
import _path, numpy as np, lab
n = (96, 16, 32); h = 16.; X, Z = np.meshgrid(np.arange(n[0]) + .5, np.arange(n[2]) + .5); gr = 1 + np.round(3 * np.exp(-((X-48)/10)**2 - ((Z-16)/14)**2)).astype(int)
o = np.zeros(n[::-1], bool)
for y in range(n[1]): o[:, y, :] = y >= gr
for pressure in (False, True):
    s = lab.Sim(n, h, wind=(6, 0, 0), conf=0, open_cells=o)
    if pressure: s.project(20)
    a = np.zeros(n[::-1] + (4,), 'f4')
    for y in range(n[1]): a[:, y, :, 1] = ((y >= gr) & (y < gr + 2)) * .01
    s.S.write(a.astype('f2').tobytes()); m0 = a[..., 1].sum(); s.dt = 1.; col0 = .02 * h; out = []
    for t in range(1, 121):
        for ax in range(3):
            s.U.use(0); s.F.use(1); s.S.use(2); s.img(s.S2); s.run('adv_s', s.nn, AX=ax, N2=0., VC=0., COOL=0., SEED=t*3+ax); s.S, s.S2 = s.S2, s.S
        if t % 30 == 0:
            q = s.rd(s.S)[..., 1]; out.append(f'{t} s: x{q.max()/.01:.1f}')
    print('with pressure   ' if pressure else 'takes the wind  ', 'densest cell against the start:', ', '.join(out), flush=True)
