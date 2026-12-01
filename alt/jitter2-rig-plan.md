# jitter2: one rig session that names the flicker's cause

Branch `claude/project-thread-skwxs5-jitter2` (jar from the head this file is in). Default build = `08418585a`'s look:
the switches below are off unless set.

## What the jar can do

- `-Dincoming.smoke.off=<list>` (comma list, read once per frame): turns off one discrete step of the smoke frame plan.
  `merge` cross-source merge levels; `fit` the budget cut (the plan's `fit` and the drawn recording's `trim`);
  `conceal` occlusion of hidden puffs; `sort` far-to-near order of smoke quads (fixed order by identity, behind other
  effects); `light` per-quad shade and direct-sun share fixed at 1 (sky light in the colour and the shader's sun
  direction stay); `share` cluster share fixed at 1; `all` every one of them. Off, the frame may exceed the fill budget
  (slower frames; the export is not real time, so the clip is unaffected).
- `-Dincoming.smoke.flicklog=<path>`: per drawn frame one CSV row in `<path>` and the 50 largest smoke quads in
  `<path>.quads.csv` (columns in `SmokeFlickLog`'s comment): smoke clock, whether a new plan was drawn and its time,
  quads, level, share, fill, merges (joining / leaving / snapped / completed), fit (in / waiting / out / cut at once),
  trimmed, conceal (hidden / changed), adjacent order swaps among smoke quads, top-50 changes and hash.

## Rig change needed (rig branch, one line)

`raid_rig.py run` must pass JVM properties to the film client: e.g. `--prop KEY=VALUE` (repeatable) merged into
`client(d, None, jar, 2400, {"replayscan.film": plan_file, **props})`. The take itself needs no property: smoke is
drawn only by the client that exports.

## Runs (same take, same camera, same window)

One take, then each run re-films it (`--reuse`), only `day-angle-2` (`--only day-angle-2`), ~13 min each; after each run
copy `R/jit2/` aside as `R/jit2-<label>/` (the next run overwrites it). Every run also sets
`--prop incoming.smoke.flicklog=R/jit2-<label>.csv`. Measure each clip with
`uv run tools/raid_jitter.py day-angle-2.mp4 --from 130 --to 178` and also list the pop frames (frames whose share of
pixels over 24 levels exceeds 0.5 %) with their clip times.

| # | label | properties | purpose |
|---|---|---|---|
| 0 | take | `tools/raid_rig.py run --root R jit2 <jar> --only day-angle-2` | the take, and the first default film |
| 1 | base2 | `--reuse`, no switch | second default film of the same take: export-to-export noise |
| 2 | merge | `--reuse --prop incoming.smoke.off=merge` | |
| 3 | fit | `--prop incoming.smoke.off=fit` | |
| 4 | conceal | `--prop incoming.smoke.off=conceal` | |
| 5 | sort | `--prop incoming.smoke.off=sort` | |
| 6 | light | `--prop incoming.smoke.off=light` | |
| 7 | share | `--prop incoming.smoke.off=share` | |
| 8 | all | `--prop incoming.smoke.off=all` | everything this plan can switch |

About 2 h of GPU. If time is short, order: 0, 1, 8, 3, 2, 5, then the rest.

## Reading the results

Noise = |run 0 − run 1| in flicker and pops. A switch matters when its run moves the score by more than twice that.

- **all (8) at the flipbook level (≈ 0.24 / 2.4 %)**: the cause is among the six steps; the single switches name it.
  **all still high**: the cause is outside the plan's discrete steps: the snapshot replay and refresh of cloud sources
  (`SmokePreparation`), puff frame changes, or plans missing the frame. In the CSV, look at `new_plan` (a 0 row means the
  frame redrew the plan before: an uneven cadence is a second difference by itself) and at even steps of `smoke_s`.
- **merge**: membership changes still show. At the pop frames, `snapped` (a member's puff vanished: an instant change the
  crossfade cannot cover) and `completed`/`joining` peaks; level changes (`level` column).
- **fit**: the budget cut. `fit_cut` (leaving at once for lack of room), `fit_in`/`fit_waiting` swings, `trimmed` (the
  drawn recording's own instant cut on view change). Proxy prediction: this one (flicker 0.081 → 0.002 with fit off).
- **conceal**: `conceal_changed` at the pop frames.
- **sort**: compositing order flips between overlapping puffs (premultiplied alpha depends on order; our CPU proxy blends
  without order, which would explain why it does not predict the rig). `order_swaps` at the pop frames.
- **light**: per-frame shade or sun terms jump (a merged puff's shade from its members, the cloud envelope's sun share).
- **share**: the cluster share changes the number of quads per puff (`share` column steps at pop frames).

To match a pop frame to a CSV row: the export draws one frame per video frame at 30 fps; `smoke_s` advances by 1/30 s
a row within a shot and jumps back where each shot starts. Clip frame f of the shot is the row with
`smoke_s = smoke_s(first row of the shot) + f/30`. The top-50 rows of that frame (`.quads.csv`, same frame number)
show which quads changed identity, opacity or shade.

This file is a working note for the rig session: drop it before the branch's PR.
