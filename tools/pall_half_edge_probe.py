# /// script
# dependencies = ["pyopengl", "numpy"]
# ///
"""The display's dust read from the layer frame (fx_pall_composite DwHalf) at the dust's edge, against its own full-resolution
read (independent review of #824, round 1):

    uv run tools/pall_half_edge_probe.py

A dark opaque pall ray (a mushroom cap at 200 blocks in front, the rays ending at it) and a dust slab at 300-600 blocks in the left march
column only. Each display pixel takes the four nearest layer-frame taps; a tap without dust writes its entry (the medium in
front of the dust) as (0, 0, 0, 1), and wallFromHalf averages it with the taps that have dust, so at the dust's edge the
medium in front of the dust thins: the dust shows through the cap brighter than its own read gives. Prints the display's
red and alpha per column both ways; exit 1 when a pixel differs by more than 0.02 in red."""
import sys

import numpy as np

import dust_wall_contract_gl as h

g = h.g
h.context()
program = h.link("fx_pall_composite")
scene = h.make_scene(4000)
# a dark opaque cap in front of the dust (night pall): the rays end at it
rays = np.broadcast_to((.05, .05, .05, 0), (h.low, h.low, 4))
cap = np.zeros((4, 20, 4), dtype=np.float32)
cap[0, 1] = (0, 0, 5, 3)
cap[0, 2] = (2, 2, 1, 5)
cap[0, 3] = (1, 1, 2, 2)
cap[0, 4] = (2, 20, 1, 1)
cap[0, 0] = (0, -200, -2, 1)
light, depth = h.slab(300, 600, .2)
light[:, 1:], depth[:, 1:] = h.slab(300, 600, 1.0)[0][:, 1:], h.slab(300, 600, 1.0)[1][:, 1:]
# the dust's light: a bright face (premultiplied: 0.8 of white over its opacity)
light[:, 0, :3] = 0.8 * (1 - light[:, 0, 3:4])
rows = {}
for on in (False, True):
    h.HALF["on"] = on
    rows[on] = h.composite(program, scene, (light, depth), rays=rays, mushroom=cap)[6]
h.HALF["on"] = False
worst = 0.0
for x in range(h.size):
    full, half = rows[False][x], rows[True][x]
    worst = max(worst, abs(full[0] - half[0]))
    print(f"column {x:2d}: own read red {full[0]:.4f} T {full[3]:.4f} | layer-frame read red {half[0]:.4f} T {half[3]:.4f}")
print(f"largest red difference {worst:.4f}")
sys.exit(1 if worst > 0.02 else 0)
