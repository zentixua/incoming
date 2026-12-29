# /// script
# requires-python = ">=3.10"
# dependencies = ["numpy", "pillow"]
# ///
"""Whether the pattern of a film changes all at once: the difference of neighbouring frames over the smoke against the median of the 11 frames round it,
and frames that show another pattern and go back: pixels over 8 levels from both neighbours, to one side, while those agree within 4. A pulse (the pattern changes in beats, no single frame far out) shows in `uneven`: by how much the difference
goes from frame to frame, a share of its mean; .03 in smoke whose pattern keeps to itself, .14 with a jerk 4 times a second.

uv run tools/matter_lab/jumps.py DIR...   frames f000.png on; the peak and the frames over 1.35.
hold=.115   first: fails when a film is less even than that, or a frame is over 1.35; the first four frames, before the picture has a past, are left out.
patch=.25   first: fails instead when more than this share, %, of the picture's patches of 24 pixels changes by over 6 levels in ten frames: parts of a slow cloud that go or come at once and stay so, which no frame by itself shows. By the
scene: a plume's own way moves patches too.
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
    went = np.abs(m[10:] - m[:-10]) if n > 14 else np.full((1, 1, 1), np.inf)  # too short to tell: no pass
    share = (went > 6).mean() * 100
    print(f"  patches in ten frames: {share:.2f} % by over 6 levels, most {went.max():.1f} from {int(went.max((1, 2)).argmax()) + 4}")
    if patch:
        bad += share > patch
        print(f"  {'OK' if share <= patch else 'JUMPS'}: {share:.2f} % of the patches (up to {patch})")
    if hold:
        q = a[4:]
        even, high = np.abs(np.diff(q)).mean() / q.mean(), r[4:].max()
        ok = even <= hold and high <= 1.35
        bad += not ok
        print(f"  {'OK' if ok else 'JUMPS'}: uneven {even:.3f} (up to {hold}), peak {high:.2f} (up to 1.35)")
sys.exit(1 if bad else 0)
