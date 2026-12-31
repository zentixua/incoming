# /// script
# requires-python = ">=3.10"
# dependencies = ["numpy", "pillow"]
# ///
"""Whether smoke is renewed instead of flowing on, where the gas itself is steady: a stream out of a hole (`run.sh fire <out> scene=vent heat=.1 from=8 seconds=6 fps=20`), a still camera, grey smoke before coloured ground and sky.
Steady gas covers as much from second to second. Lumps that are exchanged make it more and less: a puff over the hole is gone and another stands there.

uv run tools/matter_lab/beat.py [hold=6] [fps=20] DIR...   frames f000.png on
sways: how far the whole cover goes from its slow course, a share of itself; places: the same for each square of 16 pixels, and what of it changes in .15 s.
hold=   fails when the cover sways by more than that, %. 11.7 with two patterns that took turns every 1.5 s, 3.2 with lumps that belong to the gas, 2.8 with a pattern that is never begun again and is drawn out into strands.
"""
import glob
import sys

import numpy as np
from PIL import Image

opt = {"hold": 0.0, "fps": 20.0}
dirs = []
for a in sys.argv[1:]:
    k, _, v = a.partition("=")
    if v and k in opt:
        opt[k] = float(v)
    else:
        dirs.append(a)


def rest(x, t):
    """x less its slow course, along the first axis."""
    p = np.polynomial.polynomial.polyfit(t, x, 3)
    return x - np.polynomial.polynomial.polyval(t, p).T


bad = 0
for d in dirs:
    f = np.stack([np.asarray(Image.open(p).convert("RGB"), np.float32) for p in sorted(glob.glob(d + "/f[0-9]*.png"))])[4:]
    colour = f.max(3) - f.min(3)
    clear = np.percentile(colour, 98, axis=0)  # the clearest a place was
    cover = np.clip(1 - colour / np.maximum(clear, 8), 0, 1) * (clear > 12)
    n, h, w = cover.shape[0], cover.shape[1] // 16, cover.shape[2] // 16
    t = np.arange(n) / opt["fps"]
    whole = cover[:, cover.mean(0) > 0.08].mean(1)
    boxes = cover[:, : h * 16, : w * 16].reshape(n, h, 16, w, 16).mean((2, 4))
    boxes = boxes[:, boxes.mean(0) > 0.1]
    sways = 100 * rest(whole, t).std() / whole.mean()
    late = max(round(0.15 * opt["fps"]), 1)
    print(f"{d}: {n} frames, cover {whole.mean():.2f}, sways by {sways:.1f} %; places by {100 * rest(boxes, t).std(0).mean() / boxes.mean():.0f} %, {100 * np.abs(boxes[late:] - boxes[:-late]).mean() / boxes.mean():.0f} % in .15 s")
    if opt["hold"]:
        bad += sways > opt["hold"]
        print(f"  {'OK' if sways <= opt['hold'] else 'BEATS'}: {sways:.1f} % (up to {opt['hold']:g})")
sys.exit(1 if bad else 0)
