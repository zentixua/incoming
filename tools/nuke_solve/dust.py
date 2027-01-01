# /// script
# requires-python = ">=3.10"
# dependencies = ["numpy"]
# ///
"""The stem's dust by time: uv run tools/nuke_solve/dust.py <run folder> …

t of dust in the air, lifted in the last 10 s; in the stem (15 to 30 % of the cloud's height) per metre of height, and how many times over it hides the sky
through the stem's middle (1 is a veil one still sees through, 3 and more is solid)."""
import sys

import numpy as np

from measure import DUST, measure

for run in sys.argv[1:]:
    m = measure(run)
    print(run, "\n   t  in the air t   +10 s    stem t/km   depth, its thinnest   dust alone stem m")
    for t in (10, 14, 18, 22, 30, 40, 60, 90, 120, 150, 180, 210, 240):
        if t not in m:
            continue
        a, b = (np.load(f"{run}/side-{x:05.1f}.npz") for x in (t, t - 10))
        h, hb = float(a["h"]), float(b["h"])
        mass = a["arr_1"].sum() * h * h / 1000
        z = (np.arange(a["arr_1"].shape[1]) + .5) * h
        band = (z > .15 * m[t]["top"]) & (z < .30 * m[t]["top"])
        tau = DUST * a["arr_1"][:, band]
        wide = ((1 - np.exp(-tau)) > .5).sum(0) * h
        print(f"{t:4d}   {mass:8.0f}   {mass - b['arr_1'].sum() * hb * hb / 1000:+6.0f}   {a['arr_1'][:, band].sum() * h * h / 1000 / (band.sum() * h) * 1000:8.1f}"
              f"     {np.median(tau.max(0)):6.1f} {tau.max(0).min():6.1f}        {np.median(wide):6.0f}")
