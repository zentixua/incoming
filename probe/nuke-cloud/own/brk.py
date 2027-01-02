"""brk.py KT T levels: what it costs to write the step's smoke into the engine's bricks: of its own level one tap a cell, of those above eight"""
import sys, math, numpy as np, argparse, inspect, j, own
T, L0 = float(sys.argv[1]), int(sys.argv[2]); a = argparse.ArgumentParser(); src = inspect.getsource(j); [exec(l.strip(), dict(a=a, float=float)) for l in src[src.index('a.add_argument("out")'):src.index('o = a.parse_args()')].split('\n') if l.strip()]
o = a.parse_args(['x']); o.kt = 15; o.hob = 0; o.tornado = 0; o.vmax = 0; own.LAW = j.LAW = j.Law(15, 0); c = own.Own(1, o); c.step(1e-3); c.t = 1.; c.n = 0
while c.t < T - 1e-3: s = c.s; dt = 1 / 12 if c.t < 30 else min(.6, max(1 / 12, 1.3 * s.h / (2.3 * s.V + 5))); c.step(min(dt, max(1e-3, T - c.t)))
A = [.5, 1, 2, 4, 8, 16, 32, 64, 128, 256, 512]; U = [.5, 1, 2, 4, 8, 8, 8, 16, 32, 64, 128]; h = c.s.h; c.picture(-100, 200, 200, 16, 0); E = c.dense[..., 0] + c.dense[..., 3]; F = c.F[0].numpy(); want = [set() for _ in A]
def need(l, p): want[l].update(map(tuple, np.unique(np.floor(p / np.array([A[l] * 16, U[l] * 16, A[l] * 16])).astype(int), axis=0)))
i = np.argwhere(E > .02); z = (i[:, 2] + .5) * h; need(L0, np.stack([(i[:, 0] - j.HX) * h + np.interp(z, (np.arange(j.NZ) + .5) * h, c.D), z, (i[:, 1] - j.HX) * h], 1)); i = np.argwhere(F > .004); need(max(5, L0), np.stack([(i[:, 0] - 127.5) * 12, (i[:, 2] + .5) * 12., (i[:, 1] - 127.5) * 12], 1))
for l in range(10):
    r = 2 if U[l + 1] > U[l] else 1
    for (x, y, q) in list(want[l]): want[l + 1].add((x >> 1, y // r, q >> 1))
al = [(l, *b) for l in range(11) for b in want[l]]; g = c.g; b = np.array([[[x * A[l] * 16, y * U[l] * 16, q * A[l] * 16, A[l]], [U[l], 1 if l <= L0 else 2, 0, 0]] for l, x, y, q in al], 'f4'); g.buffer(b.tobytes()).bind_to_storage_buffer(7); n = len(al); c.now = []; import moderngl
O = [g.texture3d((288, 288, 18 * -(-n // 256)), 4, dtype='f2') for _ in range(2)]; c.bind(); c.old.bind_to_storage_buffer(1); c.G[0].use(1)
for _ in range(20): c.go('bricks', (27 * n, 1, 1), O, [c.M[0], c.G[0]])
t = [q.elapsed / 1e6 for _, q in c.now]; m = np.frombuffer(O[0].read(), 'f2').reshape(-1, 4); print(f'{T:g} s: {n} bricks {[len(w) for w in want]}: {np.median(t):.2f} ms, worst {max(t):.2f}; cells with smoke {int((m[:, 1] > 1e-4).sum())}')
