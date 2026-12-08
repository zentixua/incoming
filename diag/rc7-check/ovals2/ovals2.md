# ICBM column ovals: PR #908 (b1ae1ee7e) against main cf6095b62

08.12.2026, laptop (RTX 4060).
- No code changed, nothing merged, no PR opened.
- Artem's instance was only read: `client_scenario.sh shaders` copied his pack, `ComplementaryUnbound_r5.10 + EuphoriaPatches_1.11.2`.
- GPU lease released, no sandbox running.
- Worktrees: `incoming-wt-o2-pr` (b1ae1ee7e) and `incoming-wt-o2-main` (cf6095b62).

## 1. Noon ICBM column, 22 s and 37 s (the rebench/ scene, `tools/icbm.txt`, 1280x720)

White pixels, counted exactly as in rebench/ (`tools/white.py`, box x 560-1000; "white" = min channel > 215 and
saturation < 18):

| Frame | Vanilla main → PR | Shaders main → PR | (62a6d7df5, rebench/: vanilla / shaders) |
|---|---|---|---|
| 22 s | 768 → 0 | 685 → 12 | 0 / 13 |
| 37 s | 184 → 59 | 1471 → 62 | 67 / 55 |

**These counts miss what remains.** In this light the ovals saturate at luma ~212, below the 215 threshold. Measured
directly:

| | main | PR #908 | 62a6d7df5 |
|---|---|---|---|
| Bright smoke px (min channel > 200, sat < 30), vanilla 22 s / 37 s | 8029 / 8556 | 2317 / 2460 | 329 / 1744 |
| Same, shaders 22 s / 37 s | 17360 / 11430 | 12593 / 4166 | 9805 / 3103 |
| Lower oval at 22 s (frame x 847-887, y 460-500): peak luma (p95) against the ring around it, vanilla | 212 vs 120 | **212 vs 125** | 152 vs 131 |
| Same, shaders | 213 vs 112 | **213 vs 128** | 150 vs 128 |
| Foot patch at 22 s (x 897-937, y 575-650): p95 luma, vanilla / shaders | 212 / 212 | **212 / 213** | 171 / 170 |

Crops (`tri_<mode>_<time>.png`: main | PR | 62a6d7df5, ×2):
- The PR removes the upper ovals.
- At 22 s it keeps two flat, hard-edged white spots at main's brightness, in both modes: the lower oval and the patch at the
  column's foot.
- At 37 s main's large white patch near the foot becomes thin hard-edged white streaks.
- 62a6d7df5 shows none of these.

**Verdict for item 1:** PR #908 reduces the ovals but does not remove them: one oval and the foot patch remain at 22 s, and
streaks at 37 s, in vanilla and under shaders. Likely cause, not verified because this task allows no code change:
- At these spots the column (tilted by wind lower down, and the jet column at the foot) lies more than 20° from the noon
  sun.
- The PR keeps the old single-sample relief there. In 62a6d7df5's diagnostic frame (rebench/frames/d4_foot_08s.png),
  exactly this relief drives the beam depth to its clamp at 0, which draws the spot fully lit.
- To confirm: the same tint diagnostic (magenta where the depth clamps, a colour for "outside 20°") on b1ae1ee7e, frame
  `icbm_near_22s`.

## 2. Side-lit trails (sun across the trail): the lit side keeps its lumps

Scene `tools/sidelit.txt`, time 1000: the sun is 15° up in the east (`FxLayer.sunLight`), across a northbound Grad trail
and 75° off the vertical ICBM column, far outside the PR's 20° zone.
- Grad salvo from -296 4 toward -296 -9000, camera 80 m east, sun behind it: the lit side faces the camera.
- ICBM column from the rebench camera (150 m south): the lit side is the column's right (east) half.
- Vanilla.

Metric (`tools/lumps.py`): on the sunlit half of each row's smoke, lump contrast = std(luma − 15 px box blur) / mean luma.
Plus mean |main − PR| over all smoke pixels.

| Frame | Lit-side lump contrast main → PR | Lit-side mean luma main → PR | Mean abs difference, /255 |
|---|---|---|---|
| ICBM side-lit 22 s | 0.0786 → 0.0786 | 173.7 → 173.9 | 0.72 |
| ICBM side-lit 37 s | 0.0374 → 0.0378 | 178.0 → 177.5 | 1.15 |
| Grad side-lit 9 s | 0.0467 → 0.0465 | 189.7 → 189.7 | 1.11 |

The lit side keeps its lumps as on main, with the same contrast to within 1 % and frames within ~1/255.
- Crops: `c_icbm_side_22s.png`, `c_icbm_side_37s.png`, `c_grad_side_09s.png` (main left, PR right).
- Full frames: `p_*.png`.
- The Grad trail is thin and faint at this range; its box also holds vanilla clouds, which are the same in both frames. The
  ICBM rows are the clean measure.
- A SAM trail was not used: a SAM needs a placed launcher, a target and its setup, not one command.

## Files

- `tri_*.png`, `p_noon_*.png`: item 1.
- `c_*.png`, `p_icbm_side_*.png`, `p_grad_side_09s.png`: item 2.
- `tools/`: `icbm.txt`, `sidelit.txt`, `run.sh <worktree> <commands> <out> [shaders]`, `white.py`, `lumps.py`, `tri.py`,
  `pair.py`.
