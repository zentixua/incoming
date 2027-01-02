# /// script
# requires-python = ">=3.10"
# dependencies = ["numpy", "scipy"]
# ///
"""The marks of a solved cloud by its outline from the side: uv run tools/nuke_solve/measure.py <run folder> … [--k 1]

The rulers were fixed before the first burst was solved (task of stage 1). Stem: the middle width between 15 and 30 % of the height, where the film has
the bare stem at 14, 18 and 22 s alike; the task's 20 to 45 % takes the torn skirt under the cap too at 14 s, it is printed beside.
"""
import argparse
import glob
import math

import numpy as np

# what a metre of 1 kg/m3 hides: brown gas of a once hot air, some 1 % of nitrogen dioxide, cross-section 1e-23 m2 over the visible; dust of 5 um, 3/(2 rho r)
GAS, DUST = 1.0, 113.0
FILM = {14: (.25, 1.9, None), 18: (.21, 2.0, None), 22: (.20, 2.1, .8)}


def rise(t, hob=160.0, kt=15.0):
    """CloudModel.top of the mod for 15 kt."""
    start = hob + 1.3 * 70 * kt ** .4
    way = ((t + 1) ** .9 - 1) / 127 ** .9
    return start + (hob + 9840 - start) * (1 - math.exp(-way))


def outline(gas, dust, h, k=1.0):
    tau = k * (GAS * gas + DUST * dust)
    hid = 1 - np.exp(-tau) > .5
    wide = hid.sum(0) * h
    # the tallest body joined to the ground or to itself: single cells of haze do not count
    rows = np.nonzero(wide >= 2 * h)[0]
    if len(rows) == 0:
        return None
    top = (rows.max() + 1) * h
    z = (np.arange(len(wide)) + .5) * h
    up = np.nonzero(z > .45 * top)[0]
    c = up[np.argmax(wide[up])]
    cap = wide[c]
    low = c
    while low > 0 and wide[low] > .6 * cap:
        low -= 1
    band = lambda a, b: np.median(wide[(z > a * top) & (z < b * top)])
    tall = top - z[low]
    near = lambda s: wide[min(len(wide) - 1, max(0, int((top - s * tall) / h)))]
    return dict(top=top, cap=cap, stem=band(.15, .30), stem2=band(.20, .45), tall=tall, point=near(.1) / cap, half=near(.3) / cap)


def measure(run, k=1.0):
    out = {}
    for f in sorted(glob.glob(run + "/side-*.npz")):
        z = np.load(f)
        two = [outline(z["arr_0"], z["arr_1"], float(z["h"]), k), outline(z["arr_2"], z["arr_3"], float(z["h"]), k)]
        if None in two:
            continue
        out[round(float(f[-9:-4]), 1)] = {m: (two[0][m] + two[1][m]) / 2 for m in two[0]} | {"two": two}
    return out


if __name__ == "__main__":
    p = argparse.ArgumentParser()
    p.add_argument("runs", nargs="+")
    p.add_argument("--k", type=float, default=1)
    a = p.parse_args()
    for run in a.runs:
        print(run)
        print("   t    top  law   %   radius stem/cap (20-45)  top/cap  tall/wide  10%-width 30%-width stem m")
        m = measure(run, a.k)
        for t in (6, 8, 10, 12, 14, 18, 22, 26, 30, 40, 50, 60, 75, 90, 105, 120, 135, 150):
            if t in m:
                s = m[t]
                print(f"{t:4d} {s['top']:6.0f} {rise(t):5.0f} {100 * (s['top'] / rise(t) - 1):+4.0f} {s['cap'] / 2:7.0f}  {s['stem'] / s['cap']:5.2f}   {s['stem2'] / s['cap']:5.2f}   "
                      f"{s['top'] / s['cap']:6.2f}   {s['tall'] / s['cap']:6.2f}    {s['point']:6.2f}   {s['half']:6.2f}   {s['stem']:6.0f}")
