# /// script
# requires-python = ">=3.10"
# dependencies = ["numpy", "pillow"]
# ///
"""Whether the pattern of a film changes all at once: the difference of neighbouring frames over the smoke against the median of the 11 frames round it,
and frames that show another pattern and go back: pixels over 8 levels from both neighbours, to one side, while those agree within 4. A pulse (the pattern changes in beats, no single frame far out) shows in `uneven`: by how much the difference
goes from frame to frame, a share of its mean; .03 in smoke whose pattern keeps to itself, .14 with a jerk 4 times a second.

uv run tools/matter_lab/jumps.py DIR...   frames f000.png on; the peak and the frames over 1.35.
hold=.115   first: fails when a film is less even than that, or a frame is over 1.35; the first four frames, before the picture has a past, are left out.
patch=10    first: fails instead when the mean of some patch of 24 pixels changes by more levels in ten frames: a part of a slow cloud that goes or comes at once and stays so, which no frame by itself shows. By the scene: a plume's own way moves patches too.
"""
import glob
import sys

import numpy as np
from PIL import Image

dirs = sys.argv[1:]
hold = float(dirs.pop(0)[5:]) if dirs and dirs[0].startswith("hold=") else 0
patch = float(dirs.pop(0)[6:]) if dirs and dirs[0].startswith("patch=") else 0
bad = 0
for d in dirs:
    f = np.stack([np.asarray(Image.open(p).convert("L"), np.float32) for p in sorted(glob.glob(d + "/f[0-9]*.png"))])
    smoke = f.std(0) > 3
    a = np.abs(np.diff(f, axis=0))[:, smoke].mean(1)
    r = np.array([a[i] / np.median(a[max(i - 5, 0) : i + 6]) for i in range(len(a))])
    print(f"{d}: {len(f)} frames, smoke on {smoke.mean():.0%}, median {np.median(a):.2f}, uneven {np.abs(np.diff(a)).mean() / a.mean():.3f}, peak {r.max():.2f}, over 1.35: {[int(i) + 1 for i in np.where(r > 1.35)[0]]}")
    p, q, back = f[1:-1] - f[:-2], f[1:-1] - f[2:], np.abs(f[2:] - f[:-2])
    b = ((np.abs(p) > 8) & (np.abs(q) > 8) & (p * q > 0) & (back < 4))[:, smoke].mean(1) * 100
    print(f"  there and back: median {np.median(b):.3f} % of the smoke, highest " + ", ".join(f"{b[i]:.2f} at {i + 1}" for i in np.argsort(-b)[:6]))
    n, h, w = f.shape[0], f.shape[1] // 24, f.shape[2] // 24
    m = f[4:, : h * 24, : w * 24].reshape(n - 4, h, 24, w, 24).mean((2, 4))
    went = np.abs(m[10:] - m[:-10]).max((1, 2)) if n > 14 else np.zeros(1)
    print(f"  a patch in ten frames: median {np.median(went):.1f} levels, most {went.max():.1f} from {int(went.argmax()) + 4}")
    if patch:
        bad += went.max() > patch
        print(f"  {'OK' if went.max() <= patch else 'JUMPS'}: a patch by {went.max():.1f} (up to {patch})")
    if hold:
        q = a[4:]
        even, high = np.abs(np.diff(q)).mean() / q.mean(), r[4:].max()
        ok = even <= hold and high <= 1.35
        bad += not ok
        print(f"  {'OK' if ok else 'JUMPS'}: uneven {even:.3f} (up to {hold}), peak {high:.2f} (up to 1.35)")
sys.exit(1 if bad else 0)
