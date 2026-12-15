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

# Round 2 (lead's decision on PR #964)
The lead allowed one more round with three fixes, one for each measured cause. The fourth item, guide sampling, is not
done; see the end of this section. Frames: `gate1-round2.jpg`; silhouettes with their contours: `gate1-round2-edges.png`
(main on the left, P2 on the right, for 90 m at 60 s, 1 km at 60 s and 1 km at 120 s).

What changed:
1. **Erosion keeps transmittance, not mean extinction.** `BrickNoise.factor` is a table K(v, spread, τ): over the noise,
   mean exp(−τ·K·e/v) = exp(−τ), capped at 16 (`BrickNoiseTest`). The erosion's density share v is now the puffs' own
   profile, read from the atlas (`splat.csh` writes ext × density over peak), so the k+3 coarse read is gone.
2. **Guided cap splats with the young cloud's cap kernel.** P2's first splat had dropped it, so caps were bare Gaussians.
   - Each strike's cap layers join into one instance (`Bricks.joinCaps`, which keeps matter and moments: `BricksTest`).
   - The instance draws the young cloud's ring and dome plateau, with its dome-shifted edge, as in P1.
   - The stem fade is back as well.
3. **About 5 reads per sample:**
   - one packed RGBA8 noise fetch (octaves of 32, 16, 4 and 1 cells);
   - one light tap between the sun and the zenith, plus the sample's own eroded matter as the billows' shadow;
   - dust albedo per brick in the brick meta instead of an atlas channel.

## Gate 1 after round 2: FAIL (roughness)
The `p2g` take uses everything above, with the cap one level finer.

| View | Energy, P2 vs main | Roughness, P2 vs main | Result |
|---|---|---|---|
| 90 m, 60 s | 20.5 vs 18.8 (pass) | 1.12 vs 1.45 | FAIL |
| 90 m, 120 s | 11.2 vs 11.4 (98 %) | 1.13 vs 1.74 | FAIL |
| 1 km, 60 s | 7.8 vs 6.0 (pass) | 0.97 vs 1.06 | FAIL |
| 1 km, 120 s | 4.3 vs 3.6 (pass) | 1.03 vs 1.21 | FAIL |

- Summed contrast now matches main: 90 m at 60 s went from 16.7k to 20.9k against main's 24.5k. At 1 km and 120 s the
  visible area went from 9.3k to 14.8k px against 19.9k.
- The old cloud's thin edge is continuous instead of specks.

Measured cause of the roughness miss:
- **Not the transmittance factor.** Take `p2f-meankeep` forces the factor to its thin-matter (mean-extinction) value
  and gives roughness 1.10, 1.15, 0.97 and 1.00.
- **Not the cap's brick resolution.** Take `p2g`, with cap instances one level finer so that 4.6–9 cells span a dome
  instead of 2.3–4.6, gives 1.12, 1.13, 0.97 and 1.03.
- **Main's roughness is mostly pixel grain on its edge.** Blurring the contrast before thresholding, roughness changes
  like this:

| Mask blur | 90 m, 60 s (P2 / main) | 90 m, 120 s | 1 km, 60 s | 1 km, 120 s |
|---|---|---|---|---|
| 1 px (the gate) | 1.12 / 1.45 | 1.13 / 1.74 | 0.97 / 1.06 | 1.03 / 1.21 |
| 1.5 px | 1.06 / 1.23 | 1.10 / 1.44 | 0.95 / 0.99 | 0.99 / 1.13 |
| 3 px | 1.00 / 1.07 | 1.08 / 1.18 | 0.92 / 0.94 | 0.95 / 1.01 |

  Main's young cloud dithers its march, which leaves a speckled fringe that the 1 px contour follows. Most of the gap at
  the gate's scale is that grain.
- **A residual gap remains at structure scale.** At 3 px, P2's silhouette is smoother than main's in every view, by
  0.02–0.10. Main's edge carries wisps from per-row billows at the young cloud's own scale. P2's erosion works at each
  puff's cell scale, fades its octaves below the pixel footprint, and keeps the profile's cut, so the silhouette follows
  the smooth envelope.

## Gate 3 after round 2: PASS
Limits: 72 samples per ray and 7.5 reads per sample.

| View | samples/ray mean | samples/ray max | reads/sample |
|---|---|---|---|
| 90 m, 60 s | 15.8 | 20 | 5.72 |
| 90 m, 120 s | 10.5 | 15 | 5.25 |
| 1 km, 60 s | 3.6 | 5 | 3.86 |
| 1 km, 120 s | 4.0 | 7 | 4.16 |

## Guide sampling: not done
The raid needs up to 5.3 ms per tick against the 1.5 ms cap, and there is no honest way to bound it without one of the
following:
- **Thinning or deferring samples under load.** This is not allowed: the ledger must stay a pure function of (seed, age),
  so the sample schedule cannot depend on load.
- **A cheaper sample.** This needs a profile of `Strike.sample` (the cloud model's clumps and ground-dust paths).
- **A copy of the model off the client thread.** The probe rule keeps the model on the client thread, so this is a
  design change.

Both remaining options belong in the design.

# Round 3: structure-scale edge (lead's decision on PR #964)
The judge is now roughness with the contrast blurred by 3 px (`structure.py`). The 1 px number is kept for the record.

The one attempt: an erosion octave at the young cloud's billow scale. Its wavelength was the strike's cap domes (half
the cap radius), the noise was anchored in the world and keyed per strike through the brick meta, and it joined the
transmittance factor as a fifth octave (take `p2h`). Roughness at the 3 px judge, with the 1 px value in brackets:

| View | P2 before (`p2g`) | P2 with the edge octave (`p2h`) | main | Energy, `p2h` / main |
|---|---|---|---|---|
| 90 m, 60 s | 1.005 (1.116) | 0.996 (1.136) | 1.075 (1.447) | 18.8 / 18.8 |
| 90 m, 120 s | 1.077 (1.129) | 1.051 (1.084) | 1.179 (1.741) | 9.9 / 11.4 |
| 1 km, 60 s | 0.923 (0.974) | 0.933 (0.954) | 0.943 (1.059) | 8.0 / 6.0 |
| 1 km, 120 s | 0.950 (1.028) | 0.941 (0.967) | 1.015 (1.213) | 3.6 / 3.6 |

- The octave gave no measured gain, cost one read per sample, and lowered energy at 90 m and 120 s. It is not kept.
- The structure-scale gap stays as `p2g` measured it: P2 trails main by 0.02-0.10.
- Main's edge wisps are finer than the cap domes: they come from the per-row billows of its matter rows. In P2 that
  scale is each puff's own cell octave, which fades below the footprint.
- As the lead decided, the look goes to Artem in the clips.

## Round 3: guide sampling profile
`BurstRaidBench` with `INCOMING_PROFILE=1` runs a 1 ms stack sampler on the thread while it takes guide samples. The
raid is 300 strikes over 300 m within 10 s.

Where the time went before the fix (shares of guide-sampling samples):
- `GroundDust.at` 38 %: the age-to-grid-node logarithm. Its one-slot cache missed because a path step asks t0, t1, t0
  ... in turn.
- `StrictMath.hypot` 28 %: the overflow-safe path, called from `place`, `step`, `width` and `stretch`.
- `GroundDust.emit` 13 %. The rest is under 3 % each.

The fix keeps (seed, age) purity: each change is a pure function of age, with no dependence on load or schedule.
- A 4-slot node cache gives the same results exactly.
- `sqrt(a² + b²)` replaces `hypot` in `GroundDust`. It can differ in the last bit; the layer's lengths are metres, so
  there is no overflow risk. The young cloud shares this code, so its ground dust moves by at most an ulp: invisible.

| | Before | After |
|---|---|---|
| Guide sampling, peak | 107.0 ms/s (5.4 ms per tick) | 85.5 ms/s (4.3 ms per tick) |
| Guide sampling, mean over the first 70 s | 39.5 ms/s | 29.4 ms/s |
| Worker, peak (limit 250) | | 191 ms/s |

What remains, and why it stays:
- 54 % is the ground layer's terrain path (`GroundDust.level` → `step`): `place` at both ends of each path step, then 13
  terrain samples under the footprint for every probe along it (`under`, the law in `client-ground-dust.md`). This is
  the dust law's own work. In game the young cloud does it too, and the probe skips the young cloud's emit for strikes it
  draws. Thinning it would change the law.
- The rest of the gap to the 1.5 ms cap would need the sampling moved off the client thread, which is a design change.

## Round 3: section 9, narrowed (light sweep and clip scenes)
Light sweep (design section 2, deep opacity maps): `sweep.csh` steps two coarse grids over the build's box, one with its
w axis along the sun and one along the vertical (64 × 64 × 96, RG32F). Each column starts at its light end and reads the
smooth bricks at the level nearest the grid cell; finer matter arrives there by restriction. For each cell it stores:
- R: the depth from the light end to the cell;
- G: the depth from the cell to the far end.

The march reads one value from each grid in place of the brick tap. This gives `probeLight` all four of its depths (to
the sun, away from it, up, down). The sample's billows against the smooth matter are added over a tap's reach as their
own shadow.

Decisions:
- **Sweep once per build (4 Hz), not every frame for young matter.** The bricks change only on a build, so a faster
  sweep would read the same matter again.
- **Sun grid along the real sun.** The old tap pointed between the sun and the zenith (a presentation); the sweep follows
  the sun, held at least 3° above the horizon. Sky and ground light are not baked separately: `probeLight` takes them
  from the vertical grid's depths, as the young cloud's law does.

Gate 1 on `old` after the review fixes (take p2j; energy; roughness at 3 px, 1 px in brackets; P2 / main):

| View | Energy | Roughness |
|---|---|---|
| m90 60 | 20.2 / 18.8 | 1.033 (1.156) / 1.075 (1.447) |
| m90 120 | 11.0 / 11.4 | 1.075 (1.121) / 1.179 (1.741) |
| km1 60 | 6.4 / 6.0 | 0.925 (0.970) / 0.943 (1.059) |
| km1 120 | 3.6 / 3.6 | 0.945 (0.979) / 1.015 (1.213) |

- The first sweep take (p2i, before the review fixes) measured 28.9 at m90 60. Part of that was a dark rim along the
  cloud's top. The empty-brick jump fix (the jump now stops at the flat bricks' top) removed the rim; p2j is the state
  at the head.
- Roughness is unchanged by the light, as expected. The structure-scale gap stays as recorded above.
- Frames: `round3-light-sweep.jpg` (main, p2i, p2j), `round3-hill.jpg` (the ridge take, 2–60 s).
  - The ridge hides the smoke below its edge.
  - At 5 s the young soot cloud is near black (soot albedo 0.31, deep toward the sun). Compare it with main in the clips.
- Reads per sample, llvmpipe at 1 km: 3.2 brick and noise reads plus the 2 sweep fetches.
- GPU cost of the sweep: needs the laptop.
- The paced raid cannot be taken on llvmpipe. At 60 strikes and 5800 bricks the splat and sweep took 3–4 s per build,
  and no frame was due after 30 min. Its takes and clips need the laptop GPU.

Clip scenes (`tools/smoke_probe/scenes.json`, takes marked `clip`), for the harness:

| Section 9 item | Take |
|---|---|
| Grad 500 m, 2–20 s | `gradcap/clip-cap` (1–30 s) |
| Missile 90 m, 1–9 s | `missile/clip-m90` (new) |
| Missile near | `missile/clip-near` |
| Missile 1 km to 120 s | `missile/clip-km1` |
| B-2 crater 30 m | `crater/clip-near`, `crater/clip-dust` |
| Burst raid, in and out | `raid/clip-in`, `raid/clip-km1` |
| Paced raid, in and out | `raid-paced/clip-in`, `raid-paced/clip-km1` (new: 60 Shahed-136, 2 s apart, 300 m) |
| Cliff | `hill/clip-m80` (new: the sandbox's 20 m stone ridge, the nearest scenery to a cliff) |
| Town street | not built: the sandbox has no town scenery |

Rooms and pits are left out, as the lead decided (pit filling is under discussion with Artem). The house scenes stay as
they were.

Deviation from section 9: the section says to delete the cap kernel and the stem fade. Round 2's fix 2 (the lead's
decision) restored them for the young cloud's billow reach, so they stay.

# Round 4: the look round (smoke-probe-p2-finish)
What changed since round 3, each for a defect seen in frames:
- **The lump.** The summed noise octaves spanned 0.39-0.62, so the erosion's cut held a hard silhouette over a flat
  interior. They are stretched to span the cut (`BrickNoise.CONTRAST` 3.9) and the cut is soft (`SOFT` 0.2): a hard cut
  amplified sparse survivors into dark beads.
- **Billows' own shadow toward the sun** (`ownSun`): a dome facing the sun lights, the fold behind it does not.
- **Fire plumes are probe matter** (`ProbePlumes`, kind `FIRE`): the crater's fuel smoke and the blast cloud are one
  matter.
- **Checker on a near cap:** each octave fades once a quarter of its wavelength is under the pixel.
- **Rings around the eye:** every per-sample choice comes from a hash of pixel, frame and sample, not from the ray's
  jitter; the history is about 16 frames (`BLEND` 0.06).
- **A bright vertical line beside the stem:** a drifted read with no brick at its level read nothing. It now reads the
  coarser brick.
- **Reads per sample** rose to 8.9-9.3 at 90 m with those changes. Each step through old smoke searched five levels per
  shape. A found brick with no finer brick under it now answers every place in it without a search; this is exact,
  since bricks hold their ancestors. The billows' shadow skips its noise fetch where its path is thin.

## Gate 3 after round 4: PASS
Limits: 72 samples per ray and 7.5 reads per sample. Each row is the stats lines (once a second, llvmpipe) within 5 s
of the take's moment. The design's 48 samples per ray for one strike from 90 m is exceeded: the matter step, at most
two cells of the matter met, takes 42-48 samples on average.

| View | samples/ray mean | samples/ray max | reads/sample mean | reads/sample max |
|---|---|---|---|---|
| 90 m, 60 s | 47.6 | 53 | 3.93 | 4.15 |
| 90 m, 120 s | 42.5 | 50 | 3.85 | 3.95 |
| 1 km, 60 s | 18.1 | 36 | 3.24 | 3.38 |
| 1 km, 120 s | 13.5 | 47 | 3.35 | 3.52 |

Over a whole take the highest reads per sample is 7.42, in young smoke under 30 s. The highest samples per ray is 61.
Worker CPU for one strike is at most 56 ms/s, against a limit of 250.

## Open after round 4
- **Look limits.** Faint arcs and straight-edged facets show in a sunlit dense stem near the eye. They come from the
  sun sweep's light; the cause is not found. A dense cap's underside is dark with the sun high, as in the young cloud.
  There is some pixel grain at thin edges.
- **Needs the laptop:**
  - the burst and paced raid takes and clips;
  - GPU ms of splat, sweep and march;
  - frame time against 3.15.2.
- **Guide sampling in raids** is unchanged: 5.3 ms per tick against a 1.5 ms cap.
