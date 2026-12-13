# Smoke probe harness

Measurement for the smoke and dust matter probe (design v3, stages 0-2): fixed scenes and cameras, gate metrics, the
3.15.2 baseline on the same scenes, the gas-occupancy reference. The probe itself (the renderer) lives on its own branch
behind the client switch `-Dincoming.smokeProbe=true`; with the switch off the game is main.

## Files
- `scenes.json`: scenes × camera classes (inside the dust / 2-30 m, 90 m, 300 m, 1 km, 180° turn with its static pair),
  the frames of each take, dense frame runs for flicker and handoff, seek / late-join takes.
- `run.py <label>`: plays them in the running sandbox, files takes under `mod/run/smoke_probe/<label>/<scene>/<take>/`.
- `metrics.py`: every gate number from the takes and logs (its header lists the commands and their gates).
- `gates.py <label> [--base main]`: runs the metrics over a label's takes (and the baseline's), writes `gates.jsonl` and
  the gate table `gates.md` beside them.
- `reference/grad_cap_20s_500m.json`: exact closed-form Grad cap at 20 s from 500 m (`GradCapReferenceTest`, re-record
  with `INCOMING_RECORD=1 ./gradlew test --tests '*GradCapReferenceTest'` and the reason in the PR).

## Running
```sh
tools/fetch_runtime_mods.py                                   # cloud: mods for runs
export ORG_GRADLE_PROJECT_mcModsDir=run/ci-mods INCOMING_SOFT_HEAP=3g
tools/sandbox.sh start                                        # baseline (switch off)
uv run tools/smoke_probe/run.py main
tools/sandbox.sh stop
JAVA_TOOL_OPTIONS="$JAVA_TOOL_OPTIONS -Dincoming.smokeProbe=true" tools/sandbox.sh start   # the probe tree
uv run tools/smoke_probe/run.py probe
uv run tools/smoke_probe/gates.py probe --base main
```
The switch reaches the client JVM through `JAVA_TOOL_OPTIONS` (every JVM the run starts inherits it; only the client
reads the property). Nuclear scenes are `heavy`: one per sandbox start with `INCOMING_SOFT_HEAP=4g`.

## Sandbox commands added for the probe
- `air <standard|light|tick> real`: `real` server strikes also take that air (world game time set when the strike
  goes off), so a seek or late-join take compares with a live take of another run.
- `scenery house open|door|glass|broken`: the house beside the point with an open double door and glass windows, the door
  closed (sealed room), the doorway walled up (glass only), or the door closed plus a 3 × 3 breach toward the point. Room
  10 × 7 × 4 blocks = 280 m³, doorway 2 × 2 = 4 m². Room camera `cam 19.5 1.6 270 1.6` (east wall, looking at the doorway
  wall across the room).
- `rejoin seek|join <s>`: at that second of every following effect the client loses its live state like a Flashback seek
  (`IncomingClient.rewound`) or a late joiner (`IncomingClient.resetSession`, then the server's cloud list sent again);
  only server strikes (`real`) are on that list. `rejoin off` ends it.
- `occupancy <name> house|crater`: the reference occupancy of the house block or of the last `real` strike's crater
  (`GasOccupancyReference`) into `fx/out/<name>/occupancy.json`.

## Fixed choices
- **Share in grid ≥ 0.5** of the visible optical depth in every near take (3 m inside the dust, 25 m, 90 m, the B-2
  crater from 30 m, 40 m inside the raid, the house from 25 m, the near clips): the mean of the probe's `nearShare` over
  the take's log lines where the nearest drawn smoke (`dMin`) is within 90 m of the eye, without its -1 rows (no
  readback yet); later lines measure how far the wind carried the smoke, not the grid. The whole-take mean is shown beside. The 25.10 grid carried
  about none and was deleted unseen; below one half the near picture is still decided by the per-pixel puffs, so walls and
  rooms would not come from the grid and the gate would not test the architecture. 300 m and beyond: reported only.
- **Flicker**: share of pixels whose luma (Rec. 709, 0-255) changes by more than 8 levels between frames 1 s apart, static
  camera on smoke older than 40 s; far band = rows 0.30-0.50 of a level camera (the distant smoke above the horizon). Gate
  < 0.5 % far band; the 07.12 numbers (1.4 % whole, 3.9-4.8 % far band) were the same measure.
- **Turn**: frames 0.1 / 0.25 / 0.5 / 1 s after a 180° turn (360°/s for 0.5 s) stops, against a take whose camera stood at
  the final yaw; clean = share > 8 levels at +0.25 s ≤ max(0.5 %, twice the share at +1 s).
- **Seek / late join**: the rejoin take against the live take 0.5 s after the rejoin second, ≤ max(0.5 %, twice the
  live-vs-live floor). Each `real` strike lands at a fresh place with its own random dust, so two live takes already
  differ by 10-16 % of pixels; the gate catches a lost or misplaced cloud, not small detail. Taken at 20 s and again at
  80 s.
- **Far (shown):** the Grad cap's opacity FWHM at 20 s from 500 m (zoom 4, 1280 × 720, 70°), horizontal and full
  vertical, and the cap box's integrated contrast, against the 3.15.2 frame of the same instant, exact closed form
  beside. Round 3 judges the look by footage, not by 3.15.2's shapes: shown, not gated.
- **Footage proportions** (`reference/footage.json`, each number with its source; `footage measure`, a cruise missile
  from 400 m at zoom 2): the silhouette at contrast ≥ 0.05 against each row's median, traced up from the ground through
  the strike's column; stem ratio (width at 0.1 of the top over the widest row above 0.2 of the top) 0.50-0.70 at 2 s
  and 0.38-0.55 at 10 s (Mk-82 footage 0.60, 0.45-0.48), skirt radius 2 m over the ground, full width at half the
  row's peak contrast (the thin wave layer is its own law), 3.8·W^⅓ ± 25 %. Top and widest width per age are shown:
  the reports' cap and stem numbers by age are not in the repository. Frames from 25 m, 90 m, 500 m and 1 km at
  2/5/10/20/60/120 s beside 3.15.2 as still sheets (`clips.py --sheet`; any number of takes side by side, e.g. 3.15.2 / P2 / P1).
- **Life**: a Grad rocket (6.4 kg, no fuel at the ground, so no crater fire outlives its cloud) drifting away along the
  view in light air; the last frame with 20 or more pixels at contrast ≥ 0.05 in the middle columns, against the
  footage's 56-119·W^⅓ s (104-221 s; footage charges are 50-450 kg, so the scaling is est.).
- **Distance switch**: light air carries a cruise missile cloud east, away from a camera 40 m (and 150 m) west of it,
  across the grid's reach; the column level per frame as for the handoff, the crossing window where the probe's own
  `nearShare` falls from 0.9 to 0.1 of its peak. Worst off-trend step and level jump each ±5 %. 3.15.2 has no grid:
  its step is shown.
- **Walls**: indoor τ from the far wall's relative luma change against the same camera without the strike, < 0.02.
  Open door: indoor contrast reaches half the outdoor contrast at the doorway within ±25 % of the box-model
  t½ = ln 2 · V / Q, Q = max(0.025 · A · U, 0.05 · A) (Warren & Parkins 1985 single-opening wind-driven exchange, the law the probe design uses), U at the room mid-height 3.5 m from 6.6 m/s at 10 m by the neutral profile (exponent 0.15): 280 m³, 4 m², 5.64 m/s → 344 s.
- **Handoff**: the cloud box's integrated contrast per frame as the column-depth proxy. Two numbers: the worst
  frame-to-frame step off the local trend, and the level jump across the handover window (lines fitted before and
  after, compared at its middle): a crossfade spreads any change over small steps, so the step alone passed a doubled
  cloud. At 90 m (2-4.5 s) the fireball's own growth moves 3.15.2's level too (+19.5 %), so the gate is the probe's
  jump minus 3.15.2's, ±5 %; the 60-65 s take from 600 m checks continuity long after (3.15.2: -1.1 %).
- **Two probes** (`docs/design/smoke-options.md` §9, PR #962): P2 on `claude/smoke-probe-core`, P1 on
  `claude/smoke-probe-grid`; the same scenes run on both heads, `gates.py <P1 label> --peer <P2 label>` adds P1's
  young-cap edge gate against P2.
- **One method:** the distance sweep (`sweep`, 10 m to 5 km at 20 s) and the binocular zoom sweep (×1 to ×8 from 1 km):
  per frame the cloud's integrated contrast scaled by distance² (or ÷ zoom²), worst residual against its neighbours'
  line in log-log, ≤ 2 %; across a grid level change, `switch`. A frame proxy of the pixel transmittance the design
  names: each probe's own counters may show more.
- **Old smoke** (`oldsmoke`, P2's first kill gate): at 60 and 120 s from 90 m (the camera at the drifted cloud's height,
  90 m south of it, turned to face it) and from 1 km, the high-pass energy inside the silhouette and its roughness
  (perimeter² / 4π·area; an ellipse ~1.1) at least 3.15.2's; aspect shown.
- **Sync** (`sync`, absolute): mean |Δ| ≤ 4 levels and column optical depth RMS ≤ 5 % for seek and late join (P1: GPU
  fast-forward) at 20 and 120 s. Each `real` strike lands at a fresh place with its own dust, so live2 shows the floor;
  a Flashback export is not in the sandbox (needs the dev client).
- **Pit** (`pit`, `dig 20 22 -1 3 3`): a 3 × 3 × 3 pit opened at 20 s 22 m downwind under a cruise missile's ground
  dust, seen from above: the pit's |Δ| over the rim's right after (≤ 0.1: nothing at once) and rising later (filling);
  "never above outdoor" needs the layer's thickness, the largest excess is shown.
- **Upwind wall** (`wallpile`, P1's second kill gate): a Shahed-136 10 m upwind of the house's west wall, the air
  0.5-3 m in front of the wall against the same strike with no house, ≤ 1.5×.
- **Town street** (`scenery street`, 9 m between 8 m blocks, along the wind): the dust down the street within ±10 % of
  the same strike over open ground. Cliff base: shown frames.
- **Counters:** every field of each probe's stats line, p95 per take (cells, puffs, samples per ray, reads per sample,
  bytes per frame, CPU render and worker, VRAM), whatever names each probe uses; GPU ms only on the laptop.
- **Cost**: only the `[smoke-probe]` stats line on a real GPU (RTX 4060 laptop); cloud llvmpipe runs give function and
  look numbers only. Per take, the lines between the take's start and end (`run.jsonl`, log time); -1 rows dropped.
- **llvmpipe clock:** client stalls on llvmpipe jump the effect clock, so a near take can show a cloud a little older than
  its label; each frame's real age is in `capture.json`.
- **Clips** go to the branch `claude/smoke-probe-clips` (clips and the legend only, no shared history, never merged): this
  session type may not create releases, so the draft release the brief names could not be made.
