"""run.py OUT own|warp marks seed: 15 kt on the ground by either step, the same picture code"""
import sys, time, json, numpy as np, warp as wp
from PIL import Image
out, who, marks, seed = sys.argv[1], sys.argv[2], [float(v) for v in sys.argv[3].split(',')], int(sys.argv[4]) if len(sys.argv) > 4 else 1
import j, argparse, inspect, re
a = argparse.ArgumentParser(); src = inspect.getsource(j); [exec(l.strip(), dict(a=a, float=float)) for l in src[src.index('a.add_argument("out")'):src.index('o = a.parse_args()')].split('\n') if l.strip()]
o = a.parse_args([out, '--seed', str(seed)]); o.kt = float(j.os.environ.get('KT', 15)); o.hob = float(j.os.environ.get('HOB', 0)); o.tornado = 0; o.vmax = 0; j.LAW = j.Law(o.kt, o.hob)
if who == 'own': import own; own.LAW = j.LAW; C = own.Own
else: C = j.Cloud
c = C(o.seed, o)
if 'pert' in sys.argv: c.cap['x'] = wp.array(c.cap['x'].numpy() * (1 + .02 * np.random.default_rng(7).standard_normal((len(c.rel), 1)).astype('f4')), dtype=wp.vec3)
c.step(1e-3); c.t = 1.; c.n = 0; wall = []; end = marks[-1]; res = {}
if who == 'own': print('own memory MB', round(c.mem / 1e6), flush=True)
while True:
    if c.t >= marks[0] - 1e-3:
        t = marks.pop(0); p = j.given(t); w = max(.95 * p[0], 1.25 * 2 * p[1], 1900.); x = float(np.interp(.6 * p[0], (np.arange(j.NZ) + .5) * p[5] / j.NZ, c.D)); Image.fromarray(c.picture(x - w / 2, w, w * 1.15, 840, 6)).save(f"{out}-{t:g}.png")
        if t <= 30: W = 1.12 * p[0]; Image.fromarray(c.picture(x - W / 2, W, W, 840, 8)).save(f"{out}-{t:g}-close.png")
        m = c.m.numpy(); res[t] = [float(v) for v in m.reshape(-1, 4).sum(0)] + [float(np.nonzero((m[..., 0] > .15).any((0, 1)))[0].max() * p[5] / j.NZ)]; print(t, 'live', c.cells[-1], 'sums', [round(v) for v in res[t]], flush=True)
        if 'dense' in sys.argv: np.save(f"{out}-{t:g}.npy", m.astype('f2')); np.save(f"{out}-{t:g}-p.npy", np.frombuffer(c.bp.read(), 'f4').reshape(5, -1, 4)[0, :, :3] if who == 'own' else c.cap['x'].numpy())
        if not marks: break
    s = c.s; dt = 1 / 12 if c.t < 30 else min(.6, max(1 / 12, 1.3 * s.h / (2.3 * s.V + 5))); dt = min(dt, max(1e-3, marks[0] - c.t)); wp.synchronize(); q = time.perf_counter(); c.step(dt); wp.synchronize(); wall.append((c.t, dt, 1e3 * (time.perf_counter() - q)))
json.dump(dict(wall=wall, cost=getattr(c, 'cost', None), sums=res, mem=getattr(c, 'mem', 0)), open(f"{out}.json", 'w'))
