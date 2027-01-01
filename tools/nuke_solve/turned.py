# /// script
# requires-python = ">=3.10"
# dependencies = ["numpy", "warp-lang", "pillow"]
# ///
"""A slice of solve.py --round turned round its axis and drawn: turned.py <run folder> <out folder> <wide m> <pixels> <seconds…|all>"""
import glob
import os
import sys

import numpy as np
import warp as wp
from PIL import Image

from look import draw


@wp.kernel
def turn(s: wp.array2d(dtype=float), o: wp.array3d(dtype=float)):
    i, j, k = wp.tid()
    n = s.shape[0]
    x = float(i) + 0.5 - 0.5 * float(o.shape[0])
    y = float(j) + 0.5 - 0.5 * float(o.shape[1])
    r = wp.sqrt(x * x + y * y) - 0.5
    a = wp.max(int(r), 0)
    f = wp.clamp(r - float(a), 0.0, 1.0)
    if a + 1 < n:
        o[i, j, k] = s[a, k] * (1.0 - f) + s[a + 1, k] * f


if __name__ == "__main__":
    run, out, wide, px = sys.argv[1], sys.argv[2], float(sys.argv[3]), int(sys.argv[4])
    os.makedirs(out, exist_ok=True)
    wp.config.quiet = True
    files = sorted(glob.glob(run + "/slice-*.npz")) if sys.argv[5] == "all" else [f"{run}/slice-{float(t):05.1f}.npz" for t in sys.argv[5:]]
    for f in files:
        z = np.load(f)
        n = z["q"].shape[1]
        v = []
        for s in z["q"]:
            o = wp.zeros((2 * n, 2 * n, z["q"].shape[2]), dtype=float)
            wp.launch(turn, o.shape, [wp.array(np.ascontiguousarray(s), dtype=float), o])
            v.append(o)
        Image.fromarray(draw(*v, float(z["h"]), wide, 1.5 * wide, px)).save(f"{out}/{os.path.basename(f)[6:-4]}.png")
