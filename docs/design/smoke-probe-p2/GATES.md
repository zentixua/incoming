# Smoke probe P2: kill gates (docs/design/smoke-options.md section 9)

Branch `claude/smoke-probe-p2`, switch `-Dincoming.smokeProbe=true`. Frames come from the sandbox on Mesa llvmpipe in a
cloud container, scene `old` (`tools/smoke_probe/scenes.json`: one cruise missile on grass, vanilla clouds off). Takes
are compared with 3.15.2 (main) at the same camera and second. Sheet: `gate1-old-smoke.jpg` (rows: main, P2, P2 with
erosion off as a diagnostic).

## Gate 1: old-smoke structure (FAIL)
Measured with `tools/smoke_probe/structure.py`. Band-pass energy is G1.5 - G6 of the sky contrast. Roughness is the
silhouette perimeter over the perimeter of its moment ellipse.

| View | P2 energy | main energy | P2 roughness | main roughness | Result |
|---|---|---|---|---|---|
| 90 m, 60 s | 14.9 | 18.8 | | | FAIL |
| 90 m, 120 s | 11.6 | 11.4 | 2.69 | 1.74 | pass |
| 1 km, 60 s | 6.3 | 6.0 | | | pass |
| 1 km, 120 s | 2.9 | 3.6 | | | FAIL (visible area 2.6k px against 13k) |

The honest fix took two steps:
1. Read the level from the pixel footprint instead of the step. Reading by step gave 32 m cells at 1 km, so the
   silhouette came out an ellipse with roughness 0.98.
2. Compensate drift by re-finding the brick. Clamping to the brick edge drew vertical streaks at 120 s.

Measured cause of what still fails. Diagnostic take `p2d-noerode` turns erosion off; sum|c| is the summed sky contrast:

| View | main sum&#124;c&#124; | P2 sum&#124;c&#124; | P2 sum&#124;c&#124;, erosion off | main area | P2 area | P2 area, erosion off |
|---|---|---|---|---|---|---|
| 90 m, 60 s | 24,490 | 16,677 | 18,237 | 135k | 95k | 113k |
| 1 km, 120 s | 6,429 | 5,418 | 6,288 | 19.9k | 9.3k | 17.5k |

- **90 m, 60 s: less matter on screen.** Without erosion the probe's cloud has only 74 % of main's contrast at the same
  second. That second is still in the guided phase, so main draws the young cloud's own volume, with billow reach past
  its clumps. The ledger's Gaussian puffs, splatted exactly, cover less sky. Erosion adds structure but cannot add matter
  that is not there.
- **1 km, 120 s: erosion's opacity loss.** Without erosion the contrast (98 % of main's) and the area (88 %) match. With
  erosion they drop to 84 % and 47 %. The keep table conserves the mean extinction of each sample, but a speckled medium
  with the same mean extinction transmits more light (Jensen: the mean of exp(-tau) is at least exp(-mean tau)). The
  thin old edge breaks into sparse specks (row 2, last frame).
- Without erosion every silhouette is an ellipse (roughness 0.93-1.17), so dropping erosion trades one half of the gate
  for the other.

## Gate 2: worker CPU in the burst raid (PASS)
`BurstRaidBench` (`INCOMING_BENCH=1`): 300 strikes over 300 m within 10 s, followed for 180 s, on this container's Xeon
2.1 GHz.
- Ledger worker: max 177 ms/s, mean 77 ms/s, against the limit of 250 (a quarter core).
- Per-tick advance: p95 6.9 ms, max 11.8 ms. Peak 76,651 puffs.
- Not inside the gate, but it matters: the client-thread guide sampling peaks at 106 ms/s, about 5.3 ms per tick. The
  game caps it at 1.5 ms per tick (`SAMPLE_NANOS`), so in such a raid the guided phase falls behind.
- The brick build was not measured in the raid; for one strike it costs 1-16 ms/s.

## Gate 3: samples per ray and reads per sample (FAIL on reads)
Limits: section 2 table + 50 %, so 72 samples per ray (48 for one strike from 90 m) and 7.5 reads per sample (about 5).

| View | samples/ray mean | samples/ray max | reads/sample |
|---|---|---|---|
| 90 m, 60 s | 16.1 | 20 | 9.15 (FAIL) |
| 90 m, 120 s | 11.3 | 17 | 8.3 (FAIL) |
| 1 km, 60 s | 3.6 | 5 | 7.0 |
| 1 km, 120 s | 4.1 | 7 | 7.0 |

The extra reads over the design's five:
- the coarse read for the relative erosion profile (level k+3);
- two noise fetches instead of one packed RGBA8;
- three light taps instead of one shadow read and the powder tap;
- the brick re-find for drift.
