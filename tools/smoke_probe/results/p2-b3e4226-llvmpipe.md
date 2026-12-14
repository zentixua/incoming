# P2 b3e4226, llvmpipe: gates 1 and 3 by the harness

Snapshot. Takes in `mod/run/smoke_probe/p2-b3e4226` (not in git); clips 3.15.2 / P2 on the branch
`claude/smoke-probe-clips` with the Russian legend `00-legend.ru.md`.

## Gate 1, old-smoke structure (P2 / 3.15.2)
Measured with P2's `structure.py` (band-pass energy G1.5 − G6 of the sky contrast; roughness = silhouette boundary over
the moment ellipse's, at a 3 px blur, 1 px in brackets) on the harness's `oldsmoke/km1` (1000 m, bearing 254, look 346).

| View | Energy | Roughness 3 px (1 px) | Result |
|---|---|---|---|
| 1 km, 60 s | 73.9 / 51.4 | 3.03 (0.96) / 2.83 (3.49) | pass at 3 px, P2 far smoother at 1 px |
| 1 km, 120 s | 47.7 / 45.9 | 0.97 (1.06) / 1.17 (1.42) | FAIL (roughness) |

P2's own numbers on its `old` scene (take p2j): energy 20.2/18.8, 11.0/11.4, 6.4/6.0, 3.6/3.6; roughness 3 px 1.03/1.08,
1.08/1.18, 0.93/0.94, 0.95/1.02; 1 px 1.16/1.45, 1.12/1.74, 0.97/1.06, 0.98/1.21 (90 m 60 s, 90 m 120 s, 1 km 60 s,
1 km 120 s). Both measurements agree: energy at or above 3.15.2, the outline smoother, most at 1 px.

The harness's own `oldsmoke/m90-*` views do not apply to P2: those cameras sit where 3.15.2's cloud drifted (282-290 m
up) and P2's cloud is elsewhere in the frame (area 3.9k px against 48k at 120 s). The harness metric (`metrics.py
structure`) on km1: high-pass ×3.29 and ×1.81, roughness ×0.27 and ×0.54 of 3.15.2.

## Gate 3, samples and reads per ray (stats lines during each take, frames with bricks; limit 72 samples, 7.5 reads)

| Take | reads/sample p50 (p95) | samples/ray mean p50, max |
|---|---|---|
| missile 1 km (clip-km1) | 3.63 (4.25) | 3.6, 60 |
| old smoke 1 km | 4.02 (5.02) | 4.9, 41 |
| old smoke 90 m, 60 / 120 s | 5.37 (7.07) / 6.18 (8.53) | 43.1 / 40.2, 60 |
| Grad 500 m ×4 | 6.97 (8.05) | 2.6, 60 |
| missile 90 m, 1-9 s | 6.0 (7.41) | 41.5, 60 |
| ridge 80 m | 6.76 (10.55) | 26.7, 60 |
| missile 25 m | 7.99 (9.48) | 46.7, 60 |
| crater 30 m | 8.25 (9.3) | 47.3, 60 |
| crater inside the dust (6 m) | 10.49 (11.07) | 37.7, 60 |

Within the limits in the gate's own views (1 km and old smoke); over 7.5 reads near young smoke and inside crater dust,
views the gate does not cover. Samples per ray never above 60. llvmpipe march time is not a frame cost.

## Not rendered here
Burst raid (300 Shahed-136 in 30 s) gave no frame in 25 min; the paced raid none in 30 min (P2's own run). Both need the
laptop GPU.
