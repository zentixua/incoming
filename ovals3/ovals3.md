# ovals3: noon ICBM column ovals on PR #908, cause and fix

PR #908 branch `fix/icbm-ovals-1208b`. Measured head 47e8f997c, new head dc1bdaa99; main cf6095b62; first version
62a6d7df5. Frames 1280×692, `tools/client_scenario.sh commands` (vanilla) and `… shaders` (Artem's shader-pack copy),
same commands as ovals2 (`time 6000`, camera -296 110 154).

## Cause (47e8f997c, 22 s, shader diagnostic)
Temporary tints in `fx.fsh`, never committed: raw depth below zero split by sign of the relief, and per-fragment values
written after every multiplier (`diag_clamp_22s.png`: magenta = depth clamped with relief negative).
- Both spots (lower oval and foot patch) are depth clamped to 0 with the relief negative: 686 of 1600 oval pixels and
  1079 of 3000 foot pixels. No clamp has a positive relief, and none lies past `SUN_ALONG`.
- The sun is 10.0° off the column's axis at the oval and 8.6° at the foot (f/`SUN_ALONG` 0.51 and 0.45). That is
  inside the PR's averaging range, so the 20° switch is not the cause.
- At the clamped pixels: clump `lump` 0.91, `rise` −0.33 (a mild relief), and view-ray density τ_y ≥ 10. The matter
  shown lies on the thick column's near skin. The beam toward a near-axis sun runs along that skin through little
  matter, but the relief is sized by the view ray's whole depth τ_y. One thin lump sunward takes off more than the beam
  holds, and the depth clamps to 0, which draws flat white.

## Fix (dc1bdaa99)
`depth = SUN_DEPTH · max(column·(1 − share), column + relief)`, with `share = along·(SUN_ALONG + (1 − SUN_ALONG)·along)`.
One thin lump takes off at most its own cell's share of the beam's matter. Across the trail that share is 1 (the old
`max(0, …)`; side-lit look unchanged). Along the axis it is `SUN_ALONG` ≈ ⅓, one clump cell of the 7σ path. The
share is continuous in the sun angle. Java and `fx.fsh` are identical (twin test).

Variants tried and dropped, all 22 s vanilla oval/foot spot peaks:
- e^(relief/column) thinning: broke `SunlitReliefProbeTest` (sunlit relief 0.756 → 0.524).
- Floor with share = along: 175 / 183.
- Floor on the mean column: 181 / 195.
- Lump weighted by share: 171 / 189.
- Relief weighted by share: 172 / 186.
- One-share law with spread √share: 168 / 184.
- Chosen (floor with the geometric share): 166 / 176.

The remainder is the floor itself. About 70 % of the oval's pixels still sit at `column·(1 − share)`, a third less
depth than the column around it.

## Spot peak against the surrounding column
`tools/spotpeak.py`: inside the grey column, the 30 px spot whose mean most exceeds the median of the column 30–60 px
around it; spot p95 vs that median. Foot: fixed box x897–937 y575–650 (`tools/spot.py`).

| frame | main | PR 47e8f997c | new dc1bdaa99 | 62a6d7df5 |
|---|---|---|---|---|
| vanilla 22 s spot | 212 vs 104 (2.04) | 212 vs 114 (1.86) | 167 vs 112 (1.49) | 152 vs 123 (1.23) |
| vanilla 22 s foot | 212 vs 155 | 212 vs 159 | 177 vs 159 | 171 vs 159 |
| vanilla 37 s spot | 217 vs 151 (1.44) | 197 vs 150 (1.31) | 153 vs 124 (1.24) | 146 vs 124 (1.18) |
| shaders 22 s spot | 226 vs 117 (1.93) | 213 vs 124 (1.72) | 205 vs 134 (1.53) | 204 vs 137 (1.49) |
| shaders 22 s lower oval box | 213 vs 112 | 213 vs 128 | 169 vs 121 | 150 vs 128 |
| shaders 22 s foot | 212 vs 161 | 213 vs 179 | 186 vs 147 | 170 vs 160 |
| shaders 37 s spot | 219 vs 157 (1.39) | 180 vs 127 (1.42) | 178 vs 126 (1.41) | 179 vs 124 (1.44) |

In shaders at 22 s, the finder's top spot on the new head and on 62a6d7df5 is the column's lit right edge (x 925–929),
not an oval.

Bright smoke pixels (min > 200, saturation < 30, box x560–1000), main / PR / new / 62a6d7df5:
- vanilla 22 s: 8029 / 2317 / 605 / 329
- vanilla 37 s: 8556 / 2460 / 1691 / 1744
- shaders 22 s: 17360 / 12593 / 10056 / 9805
- shaders 37 s: 11430 / 4166 / 3257 / 3103

Crops: `tri_{vanilla,shaders}_{22s,37s}.png` (main | new | 62a6d7df5).

## Side-lit pair (time 1000, sun 15° up in the east), main → new
Lump contrast on the sunlit half (`lumps.py`, as in ovals2):
- ICBM 22 s: 0.0786 → 0.0789; mean |a−b| 0.99/255
- ICBM 37 s: 0.0374 → 0.0377; mean |a−b| 1.78/255
- Grad 9 s: 0.0467 → 0.0468; mean |a−b| 3.28/255

Crops: `p_*.png`. The first side-lit run of the new head missed the salvo's trails in its 9 s frame; the rerun
(`side_new2_vanilla`) has them and is the one measured.

## Tests (new head)
`./gradlew build` passes with no warnings.
- `RibbonLookTest.aColumnUnderTheNoonSunHasNoBrightSpots` replaces the white-pixel count. It requires a spot no more than
  0.25 of full light above the column around it, for thick columns (τ₀ 4–32), the sun 0–14° off the axis, clumps
  0.8–1.2 and rise ±0.5. Measured: PR head 0.556 (fails), new 0.231.
- `theLightHasNoStepAtAnySunAngle`: f in 10⁴ steps, no step ≥ 0.005 (new: largest 0.0028).
- `SunlitReliefProbeTest` (both cases), the twin test, `CapsuleLightTest` and the other `RibbonLookTest` cases pass.

## Open
- The lower oval at 22 s is softer but still visible (167 against 62a6d7df5's 152). Removing it needs a smaller
  sampled-cell share near the axis than one cell of the 7σ path. With `SUN_PATH` fixed and the look past 20° fixed,
  this law has no physical reason for that.
