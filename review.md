# fxgrid review: origin/claude/a1cost-a4..origin/claude/fxgrid (head 06d5ba8)

**Verdict: do not merge yet.** CI is red on the head, and two serious findings are open.

Probes are on branch `claude/fxgrid-review-probes` (commit 73d4291). The new file is `mod/src/test/java/ua/zentix/incoming/client/far/ScreenGridReviewProbeTest.java`; `RaidTilesTest.raid` gains an overload that takes an eye position. All three probe tests fail on the head. I ran them locally with `./gradlew test`.

## Serious

**1. CI is red on every grid commit, so it cannot merge.**
- **Sampler limit (job "Компилятор AMD").** The sampler check fails on `core/fx_pall_hero`: it declares 17 samplers in the fragment stage against a limit of 16. The new `uniform sampler2D HeroGrid` pushes it over. This has failed since 31e4588.
  - On a driver that counts declared samplers, the program fails to link. `heroMarch` then becomes null, which also turns the grid off (`gridAllowed` needs `heroMarch`). Every heroes-only frame then falls back to the general `fx_pall` ray, which costs about 2.3× (rules).
  - Fix: reuse a declared sampler slot that this program never reads, rather than adding one.
- **Unit test (job "Юнит-тесты (rest)").** `NuclearVolumeBudgetTest.preparationAndTheFirstBurstUseTheSamePassesAndBudget` fails at line 122. It expects `[…, froxelSum, heroLight]` but gets `[…, froxelSum]`. The new warm-up stage for `heroFroxel` (`BASE_STAGES` 12) is neither mocked nor listed in the test (lines 220 and 236).
- **VGPRs.** `fx_pall_hero` went from 156 VGPRs (a1cost-a4) to 167. That is no occupancy cliff, but the budget file has no entry for `fx_hero_froxel` and still lists `fx_pall_hero` at 98 KB, while it now measures 47 KB.

**2. The window/water split cannot see grid volumes.**
- **What happens.** In heroes-only frames the composite sets `volumes = rays` (`fx_pall_composite.fsh:628`), so the volumes' output now includes all grid matter (`heroGridTo`). But `heroBoxesTo` (`hero_list.glsl:51`) measures the share in front of the surface only from the ray's tile lists. Those now hold just the near 4–10 volumes.
- **Measured** (probe `theSurfaceSplitSeesEveryVolumeTheRayDraws`, 150 strikes):
  - Seen from inside: 43,699 of 52,339 volume-tile pairs the ray draws are invisible to the split (83%), on all 576 tiles.
  - From 2 km: 2,230 of 2,933 (76%).
- **Consequence.** Grid matter takes the near volumes' front share. When the near volume on the pixel's ray lies behind the water or glass, grid clouds in front of it are laid behind the surface and tinted. This is the same class of bug `Review852CompositeSplitTest` caught.
- **Caveat.** In these two views no tile was entirely without a near box (the worst case, where the share becomes 0). How often players see this was not measured.
- **Fix direction.** Have the ray write the grid's share in front of the surface itself, or walk the grid clusters in `surfaceTerms`.

**3. The carve erases thin grid volumes** (`hero.glsl` `heroCarve` / `heroGridTo`).
- **What happens.** A volume counts as "found" only if its depth on the ray is above `GRID_VISIBLE` (0.03; the envelope test is effectively 0.01). When the walk ends without hitting `GRID_FOUND` or `GRID_CARVE`, `gCarveAll` sets the rest of the stretch to 0. Every grid volume under 0.03 on that ray then disappears.
- **Measured** (probe `theCarveKeepsThinVolumesMatter`, a mirror of the shader math with the cells holding matter exactly):
  - 12 thin volumes at 0.025 each: should let through 0.741, draw 1.000. The haze vanishes.
  - One volume at 0.5 plus 12 thin ones: 0.449 drawn as 0.607.
- **Where it bites.** This hits exactly the spread-out haze of an old raid. It applies wherever the carve runs, which is every pixel where the grid lets through between 0.02 and 0.999.
- **Fix direction.** Keep the cells' matter for volumes not found, or carve only the found volumes' own blur.

## Minor / plausible

4. **Crossfade is not conservative** (probe `theCrossfadeKeepsAVolumeWhole`).
   - The ray scales a volume's opacity by w (`1 − w(1 − T)`) while the grid scales its density by 1 − w.
   - At w = 0.5: depth 1 draws 0.415 instead of 0.368; depth 3 draws 0.117 instead of 0.050 (0.136 at w = 0.75). A cloud crossing the size threshold visibly thins.
   - The hard cut above 1.5× the near count (`HeroTiles.near`) drops a volume's weight straight to 0, which pops.
5. **Possible flicker in `heroGridTo`.**
   - `light *= (1 − carved) / max(1 − seen, 1e-5)`, with `seen` computed from differences of RGBA16F sums.
   - When the stretch's own grid depth is near 0 but the carve finds matter (cells still converging at 10% a frame, or `GRID_MOST` subsampling), the result can be black or a firefly up to 10⁵ × the 16F error.
   - Clamp the ratio, or light that matter from the volume.
6. **No exact per-view state for the threshold.** `HeroTiles.theta` is one static. Secondary views pass `settle=false`, so they get no smoothing and are hard-cut. Not a bug for the main view.
7. **Volumes beyond `GRID_FAR_MAX` (16,384 blocks) in the grid are drawn by nothing.** Weight 0, and the cells end at the far boundary. Whether that range is reachable was not verified.
8. **Client-thread binning cost** (probe `binningCost`):
   - 300 strikes: 1.99 ms with the grid vs 1.04 ms without. 150 strikes: 0.99 vs 0.52 ms.
   - It grows with boxes × depth bins and runs again for each secondary view.
   - Each pixel's carve walk also box-tests every cluster entry up to the scene's slice, with no cap before `taken`.
9. **A regression test was deleted without a replacement.** `Review856HazeTest` (a Shahed-136 cloud seen from 3 km vanishing) went with `HazeField`; no grid-era test covers a far cloud staying whole. The rules require new models to inherit these.
10. **Comments and rules don't match the code.**
    - `client-smoke.md` still describes one grid list per screen tile with the 52,000 / 106,000 numbers. The code uses 16 × 9 × 16 clusters, and the rule doesn't mention `GRID_MOST` subsampling or the "take it in its first bin" rule.
    - The `HeroTiles.packed` doc says "slices … in the cluster's tile"; the code uses the whole box's depth range.
    - The `heroGridCell` doc says "one sample" and an inner comment says "three places"; the code takes `GRID_ENVELOPE` = 6.
    - The `score` doc says "a third behind the eye"; the code multiplies by 0.3.
    - `ShaderSourceTest` has a stray `|| u.equals("HeroGrid") )`.
11. **Leftover diagnostics.** `DustWallDiag.heroNear` and `rays` now read environment variables (`INCOMING_DIAG_NEAR`, `INCOMING_DIAG_RAYS`) in the shipped client. Harmless, but these are developer hooks in the shipped mod.

## Checked and fine
- **Packed entries.** Number + 1024·first + 65536·last stays under 2²⁴ in an RGBA32F texture. The water filling and the join of a volume's boxes in one cluster are exact. Java and the shader agree on the pool offsets (header 2,304 texels) and the slicing (`slice` matches `froxelBoundary`).
- **History between grid and pall frames.** Covered by `volumeGrid == gridVolume`, by `sumsGrid` being reset on empty frames, on resize and after pall frames, and by `reset()`/`history`.
- **Per-view GL state.** `gridSum`/`gridSumFbo` are swapped and freed in `ViewState`, and the -2 failure sentinel is guarded.
- **No read/write feedback loop.** The pass-2 unit-3 binding never feeds back: the sums program has only `Sampler0`/`1` active, which CI's sampler list confirms.
- **World exit.** `leaveWorld` resets the threshold.
- **Threads.** All binning runs on the client thread.
