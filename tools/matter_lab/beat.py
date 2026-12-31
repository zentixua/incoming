# /// script
# requires-python = ">=3.10"
# dependencies = ["numpy", "pillow"]
# ///
"""Whether smoke is renewed instead of flowing on. A change that flow makes is a shift: a patch of the picture is found again beside its place a moment later. What cannot be found anywhere near is new: the pattern was changed in place.

uv run tools/matter_lab/beat.py [fps=20] [hold=2.0] DIR...   frames f000.png on, a still camera
New: the mean and the course of what is not found again after `after` s, levels of 255. Beat: the strongest period of it from .3 to 5 s, by how many times it stands out of the periods round it and how much of the mean it is.
hold=   fails when a period stands out by more than that and is over a tenth of the mean.
"""
import glob
import sys

import numpy as np
from PIL import Image

opt = {"fps": 20.0, "hold": 0.0, "after": 0.15, "from": 4.0}
dirs = []
for a in sys.argv[1:]:
    k, _, v = a.partition("=")
    if v and k in opt:
        opt[k] = float(v)
    else:
        dirs.append(a)
fps, P, R = opt["fps"], 12, 5


def boxed(d):
    """Mean over every patch of P by P that lies on the grid."""
    h, w = d.shape[0] // P, d.shape[1] // P
    return d[: h * P, : w * P].reshape(h, P, w, P).mean((1, 3))


def new(a, b, smoke):
    """What of b no shift of a by up to R pixels explains, for each patch of smoke."""
    best = np.full((a.shape[0] // P, a.shape[1] // P), np.inf, np.float32)
    for y in range(-R, R + 1):
        for x in range(-R, R + 1):
            best = np.minimum(best, boxed(np.abs(b - np.roll(a, (y, x), (0, 1)))))
    return best[smoke]


bad = 0
for d in dirs:
    f = np.stack([np.asarray(Image.open(p).convert("L"), np.float32) for p in sorted(glob.glob(d + "/f[0-9]*.png"))])[int(opt["from"]) :]
    smoke = boxed((f.std(0) > 3).astype(np.float32)) > 0.5
    n = max(round(opt["after"] * fps), 1)
    every = np.array([new(f[i], f[i + n], smoke) for i in range(len(f) - n)])  # frames by patches
    s = every.mean(1)
    t = np.arange(len(s)) / fps
    q = every - np.stack([np.polyval(np.polyfit(t, every[:, k], 4), t) for k in range(every.shape[1])], 1)
    periods = np.geomspace(0.3, min(5, t[-1] / 2.5), 160)
    wave = np.hanning(len(t))[None] * np.exp(-2j * np.pi * t[None] / periods[:, None])
    power = np.sqrt((np.abs(wave @ q / len(t) * 4) ** 2).mean(1))  # each patch in its own time: lumps that change one after another beat too
    near = np.array([np.median(power[np.abs(np.log(periods / p)) < 0.8]) for p in periods])
    k = int((power / near).argmax())
    high = np.percentile(every, 99)
    print(f"{d}: {len(f)} frames, {smoke.sum()} patches, new {s.mean():.2f} levels, the worst hundredth over {high:.1f}; beat {periods[k]:.2f} s: {power[k] / near[k]:.2f} times what is round it, {power[k] / s.mean():.0%} of the mean")
    print("  by period: " + ", ".join(f"{p:.2f} s {np.interp(p, periods, power):.2f}" for p in (0.4, 0.6, 0.8, 1, 1.2, 1.5, 1.8, 2.2, 3)))
    print("  course: " + " ".join(f"{x:.1f}" for x in s[:: max(round(fps / 5), 1)]))
    if opt["hold"]:
        beats = power[k] / near[k] > opt["hold"] and power[k] > 0.1 * s.mean()
        bad += beats
        print("  BEATS" if beats else "  OK")
sys.exit(1 if bad else 0)
