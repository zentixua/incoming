"""tape.py OUT KT HOB END [MAXDT] [marks]: all numbers the processor gives the own step, step by step, with what it starts from, for the lab to run the same step beside the engine (LabOwnStep). marks: states kept for a check (npz as state.py's)"""
import sys, numpy as np, argparse, inspect, j, struct
out, kt, hob, end = sys.argv[1], *[float(v) for v in sys.argv[2:5]]; most = float(sys.argv[5]) if len(sys.argv) > 5 else .6; marks = [float(v) for v in sys.argv[6].split(',')] if len(sys.argv) > 6 else []
a = argparse.ArgumentParser(); src = inspect.getsource(j); [exec(l.strip(), dict(a=a, float=float)) for l in src[src.index('a.add_argument("out")'):src.index('o = a.parse_args()')].split('\n') if l.strip()]
o = a.parse_args([out]); o.kt = kt; o.hob = hob; o.tornado = 0; o.vmax = 0; l = j.LAW = j.Law(kt, hob); end /= l.T; import own; own.LAW = l
f = open(out, 'wb'); blob = lambda b: f.write(struct.pack('<i', len(b)) + b); first = []
find = own.Own.find
def bind(c):
    if not first: first.append([c.bp.read(), c.marks.read(), c.ub.read()])
    return bind_(c)
bind_ = own.Own.bind; own.Own.bind = bind
c = own.Own(o.seed, o); no = c.noise.numpy(); ti = c.tile.numpy(); ti = np.concatenate([ti, 0 * ti[..., :1]], -1)
f.write(struct.pack('<10i', own.NX, own.NZ, own.NB, own.NBZ, len(c.cap['rel']), own.FX, own.FZ, own.CAP, no.shape[0], ti.shape[0])); blob(no.transpose(2, 1, 0).astype('<f2').tobytes()); blob(ti.transpose(2, 1, 0, 3).astype('<f2').tobytes()); [blob(b) for b in first[0]]
names = ('find', 'cap', 'first', 'drift', 'drift6', 'parcels', 'keep', 'speed', 'eddies', 'there', 'back', 'lumps', 'settle', 'driftf', 'lamps', 'seep', 'spread', 'g speed', 'g there', 'g back', 'g settle'); src = own.build(c)[0]; f.write(struct.pack('<i', len(names)))
for n in names: blob(n.encode()); blob(src[n].encode())
eye = dict(acc=None, L=[0., 0., 0.], dim=0., seen=0.); _launch = own.wp.launch
def launch(k, dim, inputs=(), **kw):
    q = _launch(k, dim, inputs, **kw)
    if k is j.skin: eye['acc'] = inputs[-1].numpy()[0]
    return q
j.wp.launch = launch
def sees(c, size=240):
    """how the picture code's eye takes this moment: light of the ball on all round it, how far the day is dimmed"""
    p = j.given(c.t); w = max(2.6 * p[1], 1.15 * p[0]); im = c.picture(-w / 2, w, w, size, 0); q = eye['acc']; L = q[:3] / max(1., q[3]); Y = max(1e-6, float(L.max())); eye['L'] = 1.8 * (1 - np.exp(-.3 * Y ** (j.GAMMA - 1) * L)); eye['dim'] = c.dim; eye['seen'] = c.seen; return im
def look(c, dt):
    t = c.t; p = j.given(t); s = j.state(t, .1, o); h = p[5] / j.NZ; kg = min(j.KG * .075 * 519 / s.a, .8 / s.h); kg = min(kg, (j.OPA + (.8 - j.OPA) * s.roll) / s.h); kd = 40 / (2 * s.rs)
    return [t * l.T, dt * l.T, h * l.L, c.s.h * l.L, c.s.grow / l.T, l.L, l.T, float(c.s.par), kg / l.L, kd / l.L, .05 / l.L, j.FH * l.L, j.FC, j.core_k(t), s.tone, j.GAMMA, s.roll, s.dry, s.pale, s.dirty, j.SOOT, s.zc * l.L, s.b * l.L, s.a * l.L, p[0] * l.L, *[float(v) for v in s.clean], float(s.white), s.rs * l.L, float(s.blind), float(s.side), float(s.q), float(c.lumpy), float(c.far_on), eye['dim'], eye['seen'], *[float(v) for v in eye['L']], float(s.free), s.dirty * s.drops, s.lc * l.L, j.R_ * l.L, c.D[0] * l.L]
n = 0; f.flush(); steps = []
def put(c, dt): f.write(struct.pack('<i', 1)); v = look(c, dt); blob(np.array(v, '<f4').tobytes()); [blob(b.read()) for b in (c.ub, c.ua, c.bd)]
c.step(1e-3); sees(c); put(c, 1e-3); c.t = 1.; c.n = 0
while c.t < end:
    s = c.s; dt = 1 / 12 if c.t < 30 else min(most, max(1 / 12, 1.3 * s.h / (2.3 * s.V + 5))); m = [x / l.T for x in marks if x / l.T > c.t + 1e-3]; dt = min(dt, max(1e-3, m[0] - c.t)) if m else dt; c.step(dt); n += 1
    if c.t < 7 * j.TR: sees(c)
    put(c, dt)
    if any(abs(c.t - x / l.T) < 2e-3 for x in marks):
        from PIL import Image; w = (2551 if c.t * l.T < 30 else 6652) / l.L; x = float(np.interp(1150 / l.L, (np.arange(j.NZ) + .5) * j.given(c.t)[5] / j.NZ, c.D)) * .0; Image.fromarray(c.picture(x - w / 2, w, w, 1080, 0)).save(f'{out}-{c.t * l.T:g}.png'); c.shines(c.s); t = c.t; p = j.given(t); s = j.state(t, .1, o); v = look(c, dt); L = l.L
        np.savez_compressed(f'{out}-{t * l.T:g}.npz', m=c.m.numpy().astype('f2'), F=c.F[0].numpy().astype('f2'), D=c.D * L, th=c.th.numpy().astype('f2'), h=v[2], L=L, T=l.T, kg=v[8], kd=v[9], kf=v[10], FH=v[11], FC=j.FC, T0=v[13], tone=s.tone, white=s.white, roll=s.roll, dry=s.dry, clean=np.array(s.clean), pale=s.pale, dirty=s.dirty, SOOT=j.SOOT, a=s.a * L, b=s.b * L, zc=s.zc * L, rs=s.rs * L, top=p[0] * L, w=1000., GAMMA=j.GAMMA, og=c.og.numpy().astype('f2') / L, od=c.od.numpy().astype('f2') * 113 / L, e0=s.e0, glow=c.fld[0].numpy().astype('f2'), glow_=np.frombuffer(c.GF[1].read(), 'f2').reshape(own.NZ // 4, own.NX // 4, own.NX // 4, 2)[..., 0].transpose(2, 1, 0))
f.write(struct.pack('<i', 0)); f.close(); print(out, n, 'steps, last', c.t * l.T, 's; cells', h if (h := c.s.h * l.L) else 0, 'L', l.L, 'T', l.T)
