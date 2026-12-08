# Incoming 3.15.0-rc.7: release candidate check

Night of 08.12.2026, laptop (RTX 4060). Head `92bfd8d73` (origin/main: #901 ICBM trail, #902 ear ringing, #903 mushroom
slots, #904 bunker-buster crater dust and fog inside the cloud, #905 ruin settlement, #906 coastal haze edge). Worktree
`incoming-wt-rc7`, branch `check/rc7-3150`. No code changed, nothing pushed, nothing merged, no server touched. Artem's
instance was only read (shader pack copied into the scenario folder, configs read).

## Summary

| Item | Verdict |
|---|---|
| Test jar | built, unit tests pass, no compiler warnings |
| Scene bench (frame cost, 100 strikes) | **FAIL**: render-thread CPU p95, outside camera, +35 % and +54 % over main in two tries (gate 25 %). Cause traced to #901: twice as many ribbon trail pieces |
| (a) ICBM launch trail | passes, with a defect: one continuous column close and far, much better than main; hard-edged white ovals inside the close-up column (vanilla and shaders) |
| (b) Several nukes, mushroom 4 km ahead | passes: the cloud ahead is drawn without zoom, same under shaders |
| (c) 10 kt at a coast, haze edge at 2 and 10 min | passes: soft edge, no grid steps, no shimmer at 1280x720 or 2560x1572. The reported shimmer did not reproduce. Shader-only layering issue: the haze is drawn over the shader pack's clouds below a high camera |
| (d) Six bunker-busters, camera down into the crater | passes for the fog: smooth from inside, no speckle, at least as good under shaders. Dust never goes down a deep shaft (crater shape varies between runs) |

## 1. Test jar

- `./gradlew build -Pmod_version=3.15.0-rc.7` on `92bfd8d73`: BUILD SUCCESSFUL (10 min 25 s), unit tests pass, 0 warnings.
- `/home/artem/Incoming-3.15.0/build/incoming-3.15.0-rc.7+92bfd8d732.jar`
- sha256 `3cf255974ee6106e6abd63bcf6356bcfd5760cd22791100cfe8bbdccd1ac515c` (also in the `.sha256` file beside the jar).
- The older `incoming-3.15.0-rc.3+d9319a8274.jar` was moved to `build/old/`.

## 2. Scene bench (frame cost)

`tools/stand/run.sh rc7 ci:92bfd8d73 --against ci:85f50b20d --packs none --scenes 100`. That is the CI jars of the rc.7 head
and of main before these PRs, at 2560x1600 with no shader pack, A1/B/A2 in one GPU session. The bench retried the pair
once on its own. Results: `/mnt/data/projects/incoming/mod/run/stand/out/rc7/` (`verdict.json`, `*/results.json`).

**Gate verdict: fail** (`100/outside thread.p95`, tolerance 25 %):

| Window | Metric | main A1 | rc.7 B | main A1-2 | rc.7 B-2 | Change |
|---|---|---|---|---|---|---|
| 100/outside | render-thread CPU p95, ms | 3.95 | 6.09 | 4.11 | 5.55 | **+54 % / +35 %** (gated, fails) |
| 100/outside | GPU p50, ms | 11.91 | 12.83 | 11.79 | 13.34 | +8 % / +13 % (gated, passes) |
| 100/edge | GPU p50 / thread p95 | 18.34 / 4.18 | 19.47 / 4.86 | 18.84 / 4.23 | 19.63 / 4.78 | +4..6 % / +13..16 % (pass) |
| 100/inside | GPU p50 / thread p95 | 19.26 / 5.62 | 21.28 / 5.33 | 18.97 / 4.69 | 21.28 / 5.26 | +10..12 % / -5..+12 % (pass) |
| 100-hit (not gated) | GPU p50 / thread p95 | - | - | 23.31 / 26.78 | 26.34 / 34.11 | +13 % / +27 % |

**Cause** (bench probes `FxLayer.describeTiming` and `FarRenderer.describeSmoke`, A1-2 against B-2):

- Outside camera, the effects layer draws 782 quads on main and 1485 on rc.7, and its CPU time goes from 2.68 to 3.91 ms per frame.
- Ribbon trail pieces: 543 on main, 1020 on rc.7. At the impact window: 4082 → 4549, with layer quads 4859 → 9554.
- Smoke quads in the pall pass: 970 → 2009. Pall pass GPU time: 9.37 → 10.10 ms outside, 20.49 → 22.12 ms at the impact window.

The doubled ribbon pieces come from #901. It changed every ribbon trail, the Shahed trails in this scene included:
end-on capsules (`FarSprites.blob`) and curved sub-pieces (`FarFlightView.curve`, up to 8 per piece). #901 itself
says the bench was "needed on the final head before merge" and was not run. #904 (fog inside the cloud) may add part of
the inside-window GPU time. By the project rules this blocks the release until the trail cost is brought back under
the gate, or recorded as an explicit limit by the owner.

**Bench validity note:** the second baseline run (A2, the same main jar later in the session) was invalid in both tries.
The 100-salvo hit only 99/100 and then 98/100 times and timed out, so its windows were measured about 250 s late (bases 1.39 to 4.3 ms).
The gate therefore compares rc.7 only against A1. Both valid pairs (A1/B, A1-2/B-2) agree on the direction and size.
Look flags: none in the verdict.

## 3. Shader check

**Setup.** Headless client `tools/client_scenario.sh commands` (fresh scenario world, seed 20260927, noon). Vanilla runs
used a shared GPU slot. Shader runs used `tools/laptop_job.sh --gpu --wait … commands shaders`: Iris with Artem's pack
`ComplementaryUnbound_r5.10 + EuphoriaPatches_1.11.2`, copied with its settings folder. There is no separate preset
file in his `shaderpacks/`. Window 1280x720 (frames 1280x692), 70° view, render distance 12, effects quality MEDIUM, clouds on.
These match Artem's options and client config. Each scene ran with the same commands, camera and times in both modes.
Command lists, logs and every frame: `/mnt/data/projects/incoming-wt-rc7/mod/run/check-rc7/` (`*.txt`, `*_vanilla/`, `*_shaders/`).
Final frames here: vanilla left, shaders right.

### (a) ICBM launch trail, close (150 m) and far (1.5 km). Passes, with a defect

Pad on the beach at -296 4, target 40 km north, camera 150 m south at y 110 and 1350 m further at y 200.
Frames at 8, 22, 37, 57 s (close) and 10, 39, 90 s (far) after the order.
Files: `a_icbm_near_*.png`, `a_icbm_far_*.png`, `a_icbm_near_*_main85f_vs_rc7.png`.

- Close and far, the trail is one continuous column from the launch cloud upward. Far away it meanders smoothly. Under shaders it is lit like the vanilla frame and blends with the shader sky. At least as good.
- Against main `85f50b20d` (same commands; vanilla on the CPU because the GPU was leased): main drew the close trail as separate round puffs, rc.7 draws one column. A clear improvement.
- **Defect, both modes:** the close-up column at 8 s and 22 s carries flat, hard-edged bright white ovals, one to three per frame. At 8 s the lower end of the column shows black-and-white blotches. Crop: `a_icbm_near_white_ovals_crop.png`.
  - This matches the limit #901 lists ("round lumps where the trail turns toward the camera … reads as beads"), but on screen they read as white holes rather than denser smoke.
  - Not a regression: main is worse there.
  - Reproduce: `INCOMING_COMMANDS="$(cat a_icbm.txt)" tools/client_scenario.sh commands`, frames `icbm_near_08s`, `icbm_near_22s`.
- Minor, both modes: in far view the root of the column ends in a small hook (a known #901 limit). At 90 s the upper column reads as a chain of puffs.

### (b) Several nukes around the camera, mushroom 4 km ahead. Passes

Six 5 kt ground bursts at 2-2.2 km to the sides and behind, and one 2 kt burst 4 km ahead. Camera at 0 700 0 facing the
2 kt burst, then at y 250. Frames 100, 120, 123 s. Files: `b_mush_*.png`.

- The mushroom ahead is drawn without zoom in every frame and both modes. The slot line is identical in both modes: `mushrooms 4 [#14 0.044 → 0.054 → 0.059, #4 shadow, #6 shadow, #8 shadow]`. The cloud ahead holds the first slot, and the side clouds only cast shadows.
- Shaders: same shape, lit naturally against the shader sky. No flicker, holes or boxes. At least as good.

### (c) 10 kt at a coast, haze edge over water at 2 and 10 min. Passes; shimmer not reproduced

Burst on the beach at -296 64 4, camera 1.7 km south at y 581 (518 above ground). Frames in four directions at 120 s and
600 s, plus 24 consecutive still-camera frames at 120 s, 600 s and 600 s level. Files: `c_coast_*.png`, change maps `c_coast_*change_map.jpg`.

- The haze over land ends in a soft, wide band; no 64-block steps at 120 s. At 600 s little haze remains, with soft edges.
- **Shimmer:** frame-to-frame change with a still camera, in the top third of the frame (far field):

  | Run | 120 s | 600 s | 600 s level |
  |---|---|---|---|
  | Vanilla 1280x692 | mean 0.09/255, pixels > 2/255: 0.16 % | 0.27, 0.99 % | 0.26, 1.07 % |
  | Shaders 1280x692 | 0.11, 0.14 % | 0.28, 1.00 % | 0.27, 1.08 % |
  | Shaders 2560x1572 (18-19 fps) | 0.12, 0.16 % | 0.31, 1.10 % | 0.31, 1.20 % |

  The change maps put nearly all of the change on the rising cloud, plus the shader pack's drifting clouds. The haze and its edge do not change between frames.
  The shimmer seen in play did not reproduce. What this check cannot rebuild:
  - a reconnect: single-player has no disconnect;
  - Artem's 40 fps: this ran at 18-19 fps at 2560x1572;
  - distant terrain from Voxy: here the ground beyond 12 chunks is fog.

  The next step is the same scene on a dedicated server with a disconnect and reconnect between 2 and 10 min. Voxy should be on, and the run recorded (`tools/stand` observe mode) at 2561x1601.
- **Shader-only layering issue:** with the camera above the shader pack's volumetric clouds (around y 190), the land haze is painted on top of those clouds as a flat yellow sheet. The clouds lie between the camera and the haze, so they should cover it.
  - Crop: `c_coast_haze_over_shader_clouds_crop.png`.
  - It shows only above cloud height (aircraft, high spectator) and most likely predates #906: shader-pack clouds write no depth our layer can test against.
  - Next-update item, not a release blocker.
  - Reproduce: `c_coast.txt` with `shaders`, frame `coast_120s_n`.

### (d) Six bunker-busters at one spot, camera down into the crater. Passes for the fog; one observation

Plain ground at 200 100 (ground y 77), `incoming salvo bunker 6 0 at 200 65 100 from 200 4100`. Frames 20 s after the
first blast, when all six have landed: from 30 m south, then down from floor+20 to floor+2, at floor level looking
forward, back and up, and 40 s from the side. Two takes per mode, because bomb scatter changes the crater from run to run:

- vanilla take 1 and shaders take 2 left the surface whole at the aim point (ground stays at 77). Files: `d_bomb_surface_*.png`;
- vanilla take 2 and shaders take 1 opened a shaft 51-57 blocks deep into a cave (floor y 20 and 26). Files: `d_bomb_shaft_*.png`.

Findings:

- **Inside the cloud** the dust is a smooth fog in both modes. Fine-detail noise (|frame - 5x5 blur|) at 2 m: 0.02/255 vanilla and 0.00 shaders. From the side: 1.4-2.5. No speckle, no holes, no boxes, no hard edges. Shaders: at least as good.
- **Going down** at the surface, brightness by camera height 20 → 2 m: vanilla 90, 102, 108, 111, 118, 107; shaders 100, 108, 108, 109, 113, 123. That is no jump of the kind #904 removed (dark-bright-dark), though not strictly darker either.
- **Observation:** in both shaft takes no dust goes down the shaft. From 20 m above the floor down to 2 m the shaft is clear air, while dust lies over the surface above. #904 promises dust "down to its floor" for a crater; a narrow 3-5 block shaft into a cave may lie outside what the client counts as the crater. Worth a look, not a release blocker.
  - Reproduce: `d_bunker.txt` (`tools/client_scenario.sh commands`); repeat until the teleport lines show the floor at y 20-30, then look at frames `bomb_down_*`.
- The pale-blue patches on the cave floor in the shader shaft frames are the shader pack's water reflections in an underground pool (dark in vanilla), not a mod effect.

## Not done / limits

- No dedicated-server run: the task excluded server work. #901's packet-timing part (trail under server stalls) is therefore checked only in single-player.
- The shimmer case (reconnect, 40 fps, Voxy) could not be reproduced headless; see (c).
- No shader-pack frame-cost run: the bench gate is defined for `--packs none`.
- GPU lease released (`tools/gpu_lease.sh release`, `GPU is free`), no sandbox running.
