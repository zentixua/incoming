# /// script
# dependencies = ["numpy", "scipy", "soundfile"]
# ///
"""sound.py <events.csv> <mod sounds dir> <vanilla objects dir> <vanilla index.json> <out.wav>: the film's sound, mixed after it from the
events it logged. Each comes late by its distance at the speed of sound, weaker and duller with it. The recordings are the mod's and the game's."""
import csv, json, sys, random
import numpy as np, soundfile as sf
from pathlib import Path
from scipy.signal import resample_poly, butter, sosfilt

events, mod, objects, index, out = sys.argv[1:]
R = 48000; random.seed(3)
names = json.load(open(index))["objects"]
def read(p):
    x, r = sf.read(p, dtype="float32"); x = x.mean(1) if x.ndim > 1 else x
    if r != R: g = np.gcd(r, R); x = resample_poly(x, R // g, r // g)
    return x / max(1e-6, np.abs(x).max())
def ours(prefix): return [read(p) for p in sorted(Path(mod).glob(prefix + "_*.ogg"))]
def game(path): return [read(Path(objects) / names[k]["hash"][:2] / names[k]["hash"]) for k in sorted(names) if k.startswith("minecraft/sounds/" + path)]
rows = [(float(t), w, float(d), float(m), float(p)) for t, w, d, m, p in csv.reader(open(events))]
end = max(r[0] for r in rows); N = int((end + .4) * R); mix = np.zeros((N + 12 * R, 2), "float32")
def put(x, t, gain, pan=0., rate=1., dist=0.):
    if rate != 1: x = np.interp(np.arange(0, len(x) - 1, rate), np.arange(len(x)), x)
    if dist > 12: x = sosfilt(butter(1, min(16000, 160000 / dist), fs=R, output="sos"), x)
    i = int((t + dist / 343) * R); x = x[:max(0, len(mix) - i)]
    a = (pan * .7 + 1) * np.pi / 4; mix[i:i + len(x), 0] += x * gain * np.cos(a); mix[i:i + len(x), 1] += x * gain * np.sin(a)

wood, plank = game("dig/wood"), game("step/wood"); fuse = game("random/fuse")
boom = next(r for r in rows if r[1] == "blast")
if fuse: put(fuse[0][:int(boom[0] * R)], 0, .10, boom[4])
near = ours("blast_near"); put(near[0], boom[0], .85, boom[4] * .4, 1.06, boom[2])
for name, g, late in (("blast_mid", .35, .04), ("blast_sub", .5, 0)):
    s = ours(name)
    if s: put(s[0], boom[0] + late, g, 0, 1.1, boom[2])
glass = game("random/glass"); [put(random.choice(glass), boom[0] + random.uniform(0, .5), .10, random.uniform(-.6, .6), random.uniform(.8, 1.2), 26) for _ in range(14) if glass]
fall, land = ours("debris_fall"), ours("debris_land")
# many blocks at one moment are one sound, louder by their number
step = .07
for kind, bank, gain in (("break", wood, .11), ("land", wood, .13), ("blow", plank + wood, .13)):
    group = {}
    for t, w, d, m, p in rows:
        if w == kind: group.setdefault(int(t / step), []).append((t, d, m, p))
    for g in group.values():
        n = sum(x[2] for x in g); t, d, _, p = g[0]
        put(random.choice(bank), t + random.uniform(0, step), gain * min(4, n ** .5) * 24 / max(8, d), p, random.uniform(.62, .95), d)
        if n >= 6: put(random.choice(fall if kind != "land" else land), t, .10 * min(4, (n / 6) ** .5), p, random.uniform(.8, 1.05), d)
fire = [x for r in rows if (x := r)[1] == "fire"]
if fire:
    level = np.zeros(len(mix), "float32"); by = {}
    for t, _, d, m, _ in fire: by[t] = by.get(t, 0) + m
    ts = sorted(by); level = np.interp(np.arange(len(mix)) / R, ts, [min(1, (by[t] / 5e7) ** .5) for t in ts]).astype("float32")
    for i, x in enumerate(ours("nuke_fire") + game("fire/fire")[:1]):
        fade = min(len(x) // 4, R); y = x.copy(); y[:fade] *= np.linspace(0, 1, fade); y[-fade:] *= np.linspace(1, 0, fade); hop = len(y) - fade; bed = np.zeros(len(mix), "float32")
        for k in range(0, len(mix), hop): z = y[:len(mix) - k]; bed[k:k + len(z)] += z
        mix[:, 0] += bed * level * (.30, .22, .3)[i]; mix[:, 1] += np.roll(bed, 7001) * level * (.30, .22, .3)[i]
mix = mix[:N]; mix[-int(.4 * R):] *= np.linspace(1, 0, int(.4 * R))[:, None]
mix = np.tanh(mix * 1.15) * .93
sf.write(out, mix, R); print(f"{end:.1f} s, peak {np.abs(mix).max():.2f}, rms {20 * np.log10(np.sqrt((mix ** 2).mean())):.1f} dB")
