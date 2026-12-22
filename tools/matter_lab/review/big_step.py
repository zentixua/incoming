"""Uniform matter in a projected (divergence-free) flow round houses must stay uniform at any step. One step at growing CFL,
and one second in many short or few long steps. 'born' and 'lost' count matter against the flux through the box's sides."""
import _path, sys, numpy as np, lab
if len(sys.argv) > 1: # walk of more than the lab's 5 cells, to tell its cap from the method
    raw = lab.src; lab.src = lambda n: raw(n).replace('i<5&&', f'i<{int(sys.argv[1])}&&')
n = (96, 48, 96); g = 6; o = np.ones(n[::-1], bool); o[:, :g, :] = False
for x in range(12, 84, 24):
    for z in range(12, 84, 24): o[z:z+9, g:g+6+(x+z) % 5, x:x+11] = False
s = lab.Sim(n, 1., wind=(10, 0, 4), conf=0, open_cells=o)
for _ in range(8): s.step(.05)
s.project(12); st = s.stats(); s.U.use(0); U0 = s.U.read()
print('flow: umax', st['umax'], 'divergence left', st['div'])
op = o.copy(); m = 24; inner = np.zeros_like(op); inner[m:-m, :-m, m:-m] = True; sel = op & inner
def uniform():
    a = np.zeros(n[::-1] + (4,), 'f4'); a[..., :3] = op[..., None]; s.S.write(a.astype('f2').tobytes())
def scal(dt):
    s.dt = dt
    for a in range(3):
        s.U.use(0); s.F.use(1); s.S.use(2); s.img(s.S2); s.run('adv_s', s.nn, AX=a, N2=0., VC=0., COOL=0., SEED=a + int(s.time * 1000)); s.S, s.S2 = s.S2, s.S
    s.time += dt
for dt in (.05, .1, .25, .5, 1.):
    uniform(); scal(dt); q = s.rd(s.S)[..., 1][sel]
    print(f'one step dt {dt:4.2f} CFL {st["umax"]*dt:5.1f}: min {q.min():.3f} max {q.max():.3f} mean {q.mean():.4f} cells off by >10 %: {(abs(q-1) > .1).mean()*100:.1f} %')
# a blob upwind of the houses, 3 s with different steps
for dt in (.05, .25, 1.):
    a = np.zeros(n[::-1] + (4,), 'f4'); a[30:60, g:g+10, 24:34, :3] = 1; a[~op] = 0; s.S.write(a.astype('f2').tobytes()); m0 = a[..., 1].sum()
    for _ in range(round(2 / dt)): scal(dt)
    q = s.rd(s.S)[..., 1]; print(f'blob, 2 s at dt {dt:4.2f}: total {q.sum()/m0:.4f} of start, max {q.max():.2f}')

# the split's intermediate air mass: 1 minus the first axes' net outflow, clamped at 0.05 in the shader; at or below 0 the split has no answer
u = s.rd(s.U); F = s.rd(s.F); q = u[..., :3] * F[..., :3]; dx = q[:-1, :-1, 1:, 0] - q[:-1, :-1, :-1, 0]; dy = q[:-1, 1:, :-1, 1] - q[:-1, :-1, :-1, 1]
for dt in (.1, .25, .5, 1.):
    a = 1 - dx[sel] * dt; b = a - dy[sel] * dt; print(f'dt {dt:4.2f}: least intermediate air mass {min(a.min(), b.min()):.2f}, cells under the 0.05 clamp {((a < .05) | (b < .05)).mean()*100:.2f} %')
