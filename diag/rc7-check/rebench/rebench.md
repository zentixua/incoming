# Incoming 3.15.0: frame-cost re-bench of #907 and the ICBM column's white ovals

08.12.2026, laptop (RTX 4060). Follow-up to the rc.7 check (`report.md`). Nothing merged, no PR opened, no server
touched. Artem's instance was only read (shader pack copied into the scenario folder by `client_scenario.sh shaders`).
GPU lease released, no sandbox running.

## Summary

| Item | Verdict |
|---|---|
| Scene bench, #907 (`fix/trail-cost-1208` 6ad030cf3) against 85f50b20d | **Every gated metric passes** in the valid pair. Render-thread CPU p95 outside camera **+3 %** (rc.7: +54 % / +35 %). GPU p50 +5..+10 % (rc.7: +4..+13 %). No look flags. The bench's formal state is still "fail": both A2 baseline runs were invalid (see "Bench validity") |
| ICBM column white ovals | **Fixed** on `fix/icbm-ovals-1208`, commit `62a6d7df5` (pushed, no PR). Cause: the ribbon's direct-light law, where the sun runs nearly along the trail (noon sun, near-vertical column). The suspected end-on capsule lighting was wrong too, but it did not draw these ovals |
| Render cost of the ovals fix | No measurable change: effects quads pass 0.409 vs 0.411 ms. AMD `fx` program 98 KB code and 72 VGPR, before and after |

## 1. Scene bench

Command (as check-rc7): `tools/stand/run.sh rc7fix <jar> --against ci:85f50b20d --packs none --scenes 100`, at 2560x1600, no
shader pack, A1/B/A2 in one GPU session, plus the bench's own retry of the pair (A1-2/B-2/A2-2).

Jar: the CI `incoming-jar` artifact of #907's run 48012142873 (`incoming-3.14.3-dev+de981fedbc.jar`, the PR merge of
6ad030cf3 into 92bfd8d73, sha256 `5b864496…3c877`). I passed it by path rather than `ci:fix/trail-cost-1208`: `ci:` takes
only a fully successful run, and that run's first attempt failed GameTest 4/6. Its second attempt has since passed. The
build job and the jar are the same in both attempts.

Results: `mod/run/stand/out/rc7fix/` (main copy). Summaries are committed under `diag/rc7-check/rebench/bench/`.

### Gate (valid pair A1-2 = 85f50b20d, B-2 = #907), beside rc.7

| Window | Metric | rc.7: main A1 → rc.7 B | rc.7: A1-2 → B-2 | #907: A1-2 → B-2 | #907 change | Gate (25 %) |
|---|---|---|---|---|---|---|
| 100/outside | render-thread CPU p95, ms | 3.95 → 6.09 (+54 %) | 4.11 → 5.55 (+35 %) | 4.23 → 4.36 | **+3 %** | pass |
| 100/outside | GPU p50, ms | 11.91 → 12.83 (+8 %) | 11.79 → 13.34 (+13 %) | 11.91 → 12.62 | +6 % | pass |
| 100/edge | GPU p50, ms | 18.34 → 19.47 | 18.84 → 19.63 | 18.92 → 20.81 | +10 % | pass |
| 100/edge | thread p95, ms | 4.18 → 4.86 | 4.23 → 4.78 | 4.14 → 4.20 | +2 % | pass |
| 100/inside | GPU p50, ms | 19.26 → 21.28 | 18.97 → 21.28 | 20.18 → 21.14 | +5 % | pass |
| 100/inside | thread p95, ms | 5.62 → 5.33 | 4.69 → 5.26 | 5.69 → 4.84 | -15 % | pass |
| 100-hit (not gated) | GPU p50 / thread p95, ms | - | 23.31 / 26.78 → 26.34 / 34.11 | 24.82 / 33.61 → 25.43 / 25.68 | +2 % / -24 % | - |

Look flags: none (`verdict.json` notes empty).

Layer probes, medians over each window (A1-2 → B-2): the effects layer's frame time stays the same, though quads and
ribbon pieces are still about twice base (as #907 says):

| Window | Layer quads | Ribbon pieces | Layer time, ms | Layer GPU, ms | Pall pass GPU, ms |
|---|---|---|---|---|---|
| 100/outside | 792 → 1504 | 551 → 1099 | 2.99 → 2.96 | 11.40 → 12.10 | 10.18 → 10.26 |
| 100/edge | 275 → 432 | 139 → 115 | 2.88 → 2.83 | 18.39 → 20.14 | 16.46 → 17.24 |
| 100/inside | 573 → 1198 | 509 → 824 | 3.36 → 3.42 | 19.53 → 20.60 | 17.19 → 18.04 |
| 100-hit | 4814 → 9389 | 3743 → 4657 | 19.12 → 18.08 | 15.27 → 12.05 | 12.60 → 9.70 |

The GPU growth in the edge and inside windows (+5..+10 %) is in the pall pass, not in the ribbons. It was already in
the rc.7 numbers (#904's fog inside the cloud is the likely source). It is within the gate.

### Bench validity (open, affects the gate's formal state)

Four of six runs were invalid, on both jars: A1 98/100, B 98/100, A2 99/100, A2-2 99/100 hits. The salvo then waits
its 300 s timeout, and the later windows are measured about 250 s late. Only A1-2 and B-2 reached 100/100.

From the runs' `events.jsonl`: in every invalid run, the missing one or two Shaheds left the loaded chunks
(`leave … DISCARDED`). They flew on (re-entered and left again 2-6 times at y 112-116, x 780-1165) and then vanished,
with no impact and no blast, 91-109 s into the run. The server counts 0 projectiles in flight from about 111 s.
Examples: A1 `937a8bd8…`, `b9f60c8d…`; B `f9d93d9a…`, `a4e530ae…`.

This is a flight or bench defect present in the base jar 85f50b20d too, so #907 does not cause it. The rc.7 check's A2
runs failed the same way. It is a next-update item for the flight model or the bench scene. Reproduce: any
`tools/stand/run.sh … --scenes 100`, then match `leave` events without an `impact` per `uuid` in
`out/<name>/<run>/none/events.jsonl`.

**Verdict:** #907 brings the frame cost back under the gate. The render-thread CPU regression is gone (+3 % against
+35..54 %), every gated metric passes in the valid pair, and there are no look flags. The bench prints "fail" only
because both A2 baselines are invalid, from the defect above.

## 2. ICBM column white ovals

Scene: the rc.7 commands (`tools/icbm.txt`: noon, ICBM from -296 4, camera 150 m south at y 110), frames at 8, 22 and
37 s close and 10 s far. Each frame pair is a before and after with the same commands. Before = 6ad030cf3, after =
62a6d7df5. Vanilla frames ran on a shared GPU slot; shader frames used `laptop_job.sh --gpu --wait` with
`ComplementaryUnbound_r5.10 + EuphoriaPatches_1.11.2`, copied. Both at 1280x720.

### Cause, by frame A/B with diagnostic tints (frames in `frames/`)

1. **End-on capsules (the suspect).** A unit probe showed the capsule's light word reading "sun fully toward the eye"
   (byte -127) and flipping to +127 mid-capsule. With the piece's direction along the view ray, the "away from the
   eye" axis lay on screen. Fixed (the capsule takes its own screen axis as tangent, `CapsuleLightTest`), but the frame
   did not change. Tinting capsules green showed they cover only the column's far top, not the ovals.
2. **Ovals are strip fragments lit to ~100 %.** Every ribbon fragment tinted red: the ovals came out bright red.
3. **The sun nearly along the trail.** At noon the sun is overhead (`FxLayer.sunLight`: x 0, y 1) and the column is
   near vertical, so the sun's part across the tube, f, is tiny. The law divides the beam's depth by f capped at 0.2,
   but picks the sunlit side from the sign of that vanishing part. For centre depth 4 the matter shown gets a beam
   depth of 1.7 on one side and 8.3 on the other, so a sub-degree tilt switches a patch between lit through and grey.
   A finite beam path (`SUN_PATH` 7σ) removed the large upper ovals.
4. **The remaining spots were the depth clamp.** Magenta where the beam depth is clamped at 0 (`d3_near_22s.png`, an
   intermediate state) covered every remaining white spot exactly. The lumps' relief, one clump sample half a cell
   sunward, cleared the whole beam. Its spread about the mean now shrinks as √f, because a beam along the trail crosses
   1/f as many clumps.
5. **The foot's blotches were the same clamp on the dense jet column's sunlit face** (`d4_foot_08s.png`: magenta =
   clamp, green = sun within 17° of the axis). The relief subtracted a thin sunward lump even where no tube matter lies
   between the shown matter and the sun. It now covers only the share of the tube the beam crosses.

### Fix (branch `fix/icbm-ovals-1208`, commit `62a6d7df5`, from `fix/trail-cost-1208`)

- `RibbonNoise.sunShare` and its shader twin `fx.fsh ribbonSun`:
  - The beam path is `SUN_PATH` 7σ, marked not physical. For a sun more than 30° off the axis the depth is the endless
    tube's within 7 % (1 % past 45°). Along the axis it is the same on both sides.
  - The clumps' and the relief's spread is √f, and the relief covers only the crossed share.
  - The "f ≈ 0 → fully lit" branch in `main()` is gone.
  - 7σ keeps the column's mean light. Along the axis it matches the mean of the lit and shaded sides 6° off the axis,
    within 0.04 at τ₀ 1-8.
- `FarSprites.blob`: the capsule's light tangent is its screen axis.
- Tests:
  - `RibbonLookTest.theSunAlongTheTrailLightsBothSidesAlike`: the old law fails it, 0.25 against 0.87 across the flip.
  - `RibbonLookTest.aBeamAlongTheTrailIsNotClearedByOneClump`: fails with the single-sample spread.
  - `CapsuleLightTest`: fails before, passes after.
  - The GLSL twin test now also samples f ≈ 0. The side-lit lump tests are unchanged and pass.
- Rule `client-fx.md` updated. `./gradlew build`: BUILD SUCCESSFUL (8 min 22 s), no warnings.

### Frames, before → after (box x 560-1000 over the column; "white" = smoke pixels drawn white)

| Frame | Vanilla white px | Vanilla column grey (mean) | Shaders white px | Shaders column grey |
|---|---|---|---|---|
| near 08 s | 1860 → 1860 (launch-cloud dust, unchanged) | 120 → 118 | 40 → 42 | 168 → 168 |
| near 22 s | 792 → 0 | 143 → 129 | 686 → 13 | 168 → 164 |
| near 37 s | 396 → 67 | 157 → 141 | 1543 → 55 | 164 → 156 |

- `v_near_*.png` / `s_near_*.png`: full frames, vanilla / shaders.
- `crop_*.png` / `scrop_*.png`: column crops at 2x, before left, after right.
- Result: no flat or hard-edged white ovals, and the foot's black-and-white blotches are gone, in both modes. The column
  is one smooth grey body with soft relief. Under shaders it is lit like the vanilla frame and blends with the pack's
  sky: at least as good.
- The column's mean grey drops 0-16 levels. This is mostly the removed white patches and the relief they carried.
  Elsewhere it is the old mean.
- Far view (`*_far_10s.png`): the bright beads along the far column are gone. In the vanilla far frame the trees at the
  bottom are missing because of chunk-loading timing in that run, not the fix.

### Render cost

- Effects quads pass (where ribbons draw), scenario logs at 1280x720: mean 0.409 ms before, 0.411 ms after.
- AMD offline compiler (`tools/amd_shader_check.py --only '^fx$'`): 98 KB code, 72 VGPR, 0 scratch, before and after.
- No change worth a scene bench of its own. If the branch is merged into #907, the scene bench on that final head
  covers it.

### Open / observations

- A thin horizontal seam is visible across the jet column near its foot at 8 s, in both modes. It is a piece joint,
  likely between the ground jet column and the trail. The blotches hid it before; it is not new from this fix. Next
  update.
  - Reproduce: `INCOMING_COMMANDS="$(cat tools/icbm.txt)" tools/client_scenario.sh commands`, frame `icbm_near_08s`,
    around x 700 y 520.
- The bench validity defect above.

## Files (branch `diag/rc7-check`, folder `diag/rc7-check/rebench/`)

- `bench/`: `verdict.json`, `pair.json`, and `meta.json` plus `results.json` for each run (no raw captures).
- `frames/`: the before/after pairs and crops listed above, plus diagnostic frames `d3_near_22s.png` and
  `d4_foot_08s.png`.
- `tools/`:
  - `icbm.txt`: scene commands.
  - `run.sh <worktree> <out> [shaders]`: one scenario run.
  - `pair.py`: side-by-side frames.
  - `white.py`: white-pixel and grey numbers, and crops.
