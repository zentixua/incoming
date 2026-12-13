Snapshot from commit 146228c of the core, written by that commit's gates.py: row labels and columns differ from the current gates.py.

| Gate | probe | main | limit | pass |
|---|---|---|---|---|
| Far: cap width h / v (x exact), density (x 3.15.2) | 1.331 / 0.838, 0.999 | 1.336 / 0.817 | ±10 % | FAIL |
| Flicker, missile 300 m, far band | 0.007 | 0.007 | < 0.005 | FAIL |
| Flicker, raid 1 km outside, far band | 0.000 | 0.001 | < 0.005 | pass |
| Flicker, missile cloud after the handover (66-70 s, 600 m), far band | 0.000 | not run | < 0.005 | pass |
| 180° turn: share > 8 levels at +0.25 s | 0.012 | 0.013 | ≤ max(0.005, 2× +1 s) | pass |
| Live = live again at +0.5 s (floor of the next two) | 0.161 | 0.158 | - | - |
| Seek = live at +0.5 s (share > 8) | 0.274 | 0.197 | ≤ max(0.005, 2× floor) | pass |
| Late join = live at +0.5 s (share > 8) | 0.213 | 0.264 | ≤ max(0.005, 2× floor) | pass |
| Handoff at the seed (60-65 s): level jump of the column | 1.121 | not run | ±0.05 | FAIL |
| Handoff at the seed (60-65 s): worst off-trend step | 0.028 | not run | ≤ 0.05 | pass |
| Closed door: indoor τ at 60 s | 0.003 | 0.003 | < 0.02 | pass |
| Glass: indoor τ at 60 s | 0.003 | 0.003 | < 0.02 | pass |
| Open door: half outdoor level (s) | - | - | box model ±25 % | FAIL |
| Crater dust below 10 % of peak (s), 30 m | 40.000 | 40.000 | claim 15-30 s | - |
| Crater dust below 10 % of peak (s), 90 m | 90.000 | 50.000 | claim 15-30 s | - |

| Take | nearShare mean | GPU p95 ms (sum) | cpu p95 ms | upload p95 KB | VRAM MB |
|---|---|---|---|---|---|
| missile/in | nan | 0.00 | 1.08 | 204 | 41 |
| missile/near | nan | 0.00 | 0.91 | 192 | 41 |
| missile/m90 | nan | 0.00 | 1.05 | 263 | 41 |
| missile/m300 | nan | 0.00 | 1.18 | 352 | 41 |
| missile/km1 | 0.000 | 101.16 | 1.02 | 352 | 41 |
| missile/handoff | 0.000 | 0.00 | 0.77 | 208 | 41 |
| missile/flicker | 0.000 | 0.00 | 1.44 | 455 | 41 |
| missile/turn | 0.000 | 0.00 | 1.49 | 718 | 41 |
| missile/turn-static | 0.000 | 0.00 | 1.09 | 208 | 41 |
| late/handover | 0.000 | 124.83 | 1.30 | 342 | 41 |
| house-open/room | 0.000 | 39.92 | 0.95 | 208 | 41 |
| house-open/near | nan | 0.00 | 1.51 | 219 | 41 |
| house-open/m90 | nan | 0.00 | 1.33 | 352 | 41 |
| house-open/clean | nan | 98.48 | 0.32 | 65 | 41 |
| house-door/room | 0.000 | 40.44 | 1.17 | 310 | 41 |
| house-door/near | nan | 30.64 | 1.21 | 336 | 41 |
| house-door/clean | nan | 108.88 | 0.66 | 100 | 41 |
| house-glass/room | 0.000 | 40.16 | 1.15 | 218 | 41 |
| house-glass/clean | nan | 36.39 | 0.24 | 46 | 41 |
| house-broken/room | nan | 40.14 | 1.00 | 208 | 41 |
| house-broken/near | nan | 0.00 | 1.05 | 248 | 41 |
| house-broken/clean | nan | 105.65 | 0.47 | 102 | 41 |
| crater/near | 0.000 | 135.49 | 0.94 | 208 | 41 |
| crater/m90 | 0.000 | 151.99 | 0.93 | 208 | 41 |
| crater/m300 | 0.000 | 121.71 | 1.21 | 336 | 41 |
| crater/km1 | 0.000 | 119.34 | 1.27 | 336 | 41 |
| crater/seek | 0.000 | 0.00 | 1.88 | 394 | 41 |
| crater/join | 0.000 | 207.23 | 1.90 | 456 | 41 |
| crater/live | 0.000 | 176.65 | 1.58 | 434 | 41 |
| crater/live2 | 0.000 | 192.35 | 1.87 | 474 | 41 |
| crater/seek-late | 0.000 | 208.35 | 1.83 | 320 | 41 |
| crater/join-late | 0.000 | 202.22 | 1.65 | 336 | 41 |
| crater/live-late | 0.000 | 212.95 | 1.78 | 334 | 41 |
| crater/live2-late | 0.000 | 224.95 | 1.95 | 320 | 41 |
| fuel/near | 0.000 | 291.89 | 2.01 | 304 | 41 |
| fuel/m300 | 0.000 | 186.84 | 1.99 | 286 | 41 |
| fuel/km1 | 0.000 | 170.06 | 2.17 | 272 | 41 |
| raid/in | 0.000 | 4933.71 | 82.53 | 943 | 41 |
| raid/m500 | 0.000 | 1409.95 | 40.31 | 952 | 41 |
| raid/km1 | 0.000 | 792.35 | 34.82 | 759 | 41 |
| raid/flicker | 0.000 | 772.19 | 21.72 | 754 | 41 |
