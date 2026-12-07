# Client FPS in Artem's game of 06.12 evening: diagnosis

Data: osdiag client session `20261206-181612` (JFR of the whole session, 388 MB, 302 k execution samples; per-second
`frames.csv` with position; `hitches.csv`; `latest.log`, configs), server log `2026-12-06-1.log` of 25565, three
Flashback replays of 21:39–22:23 (copied, not needed: `frames.csv` holds the position every second). All times are
Warsaw time. Method: render-thread ("Render thread" in this Prism launch) JFR samples. Each second is classed by its own
FPS from `frames.csv`. ms per frame = share of samples × render-thread CPU load (`jdk.ThreadCPULoad`) × frame time.
Scripts in `scripts/`; tables `minute-ms.csv`, `minute-ms-2.csv`, `timeline.md`, `analysis-*.txt`.

## Top 10 numbers

1. **Build:** the client and server both ran Incoming 3.15.0-rc.4+f16a21375a, jar sha256
   `c5c5ea7e6e711256cf7a75ccfbbe9ded8c22d7521d72fa839e23ba1433312d3a` on each side. The client ran pack 0.3.20: its
   `pack.toml` sha256 48cc01e4… matches commit a179b11.
2. **Shaders were off only from 21:24:45.** They were on (Complementary Unbound + Euphoria) from 19:20:26 to 21:24:45.
   Settings: render distance 12, simulation 12, Fancy, particles All, max FPS 240, vsync off. Voxy on, with section
   distance 16. Incoming effects at MEDIUM.
3. **The lows Artem saw (shaders off):**
   - 21:26–21:49: 23–33 FPS.
   - 21:46–21:47 and 21:50–21:53: 14–17 FPS.
   - 21:56–22:04: 32–57 FPS.
   - 22:12–22:16: 38–48 FPS.
   - Baseline with no strikes (21:24–21:25, 22:05–22:11): 69–124 FPS.
4. **The frames were CPU-bound on the render thread, not GPU-bound.** In the 1207 seconds under 30 FPS the render
   thread was 91 % busy (97–99 % per minute in the worst minutes). Only 0.2 % of its samples wait in the buffer swap
   (`RenderSystem.flipFrame`), and all GL calls together are 2 %.
5. **Incoming takes 32.9 ms of the 49.3 ms frame** in those seconds: 27.1 ms in the player's view and 5.8 ms inside Vista
   TV feeds. At 50+ FPS it takes 4.8 of 12.0 ms. Vanilla world rendering (`LevelRenderer.renderLevel`) takes 1.7 ms.
6. **Effects layer in the player's view: 14.8 ms per frame of CPU.**
   - `FarRenderer.collect` 9.8 ms, of which `FarFlightView.collectTrails` 6.9 ms (every trail ribbon rebuilt every
     frame).
   - Smoke preparation (`SmokeGrid.quads`, `SmokeFrame.frame`, `FarBlasts.heroes`) 1.9–2.8 ms.
   - `PallPass.draw` CPU 1.0 ms.
   - Per minute, collect reaches 15.5 ms and trails 11.2 ms (21:37).
7. **Client tick: 11.3 ms per frame, about 230 ms per second.**
   - `ClientNuclear.tick` 7.6 ms: `PallGround.survey` 3.7, `NukePall.tick` with `FireStorm.survey` 2.1,
     `NukeAfter.tick` 1.0.
   - `FarRenderer.tick` 1.6, `FxPool.tick` 1.4, `FarFlightView.tick` 1.2.
   - It grows with the number of live detonations: 22.5 ms per frame at 21:53, after 11 detonations. It stays at
     7–15 ms per frame from 21:56 to 22:04 with no flights in the air, and runs even 9 km away from them (21:54–21:55).
8. **Vista TV live feeds re-render the world 4 times, and our layer runs in full each time:** 6.8 ms per frame on
   average, up to 20.7 ms per frame (21:50). 86 % of it (5.8 ms) is Incoming code (`FarRenderer.collect` 3.6,
   `collectTrails` 2.4).
9. **Load that hour (21:24–22:27), all launched by the Almighty GM:** 1,737 Shahed-136, 518 cruise missiles, 356 Lancet,
   112 Grad, 17 B-2 bunker-busters and 23 nuclear ICBMs. 19 nuclear detonations landed 1.4–4.4 km from the player:
   3 × 15 kt at 21:42, 8 × 300 kt at 21:50–21:51 and 8 × 1 Mt at 22:11–22:15. At 21:26–21:27 the GM launched about
   360 weapons a minute.
10. **The draft fixes cover almost nothing of this evening:**
    - #890 (blast dust off the render thread) removes `FarBlasts.add`: 0.11 ms per frame on average, 0.9 ms in the
      worst minute (21:37). That is 0.2–2 % of the frame.
    - #891 (wrecks sleep) removes 0.0 ms: no lying wrecks ticked on the client, which had 210–350 entities against
      5,600 on 05.12.

## Which number is the "20–25 ms" in F3

The F3 lines were not recorded. Our F3 line (`Incoming FX GPU … ms`, `LayerTimes`) is GL timestamps from
`LayerTimes.begin()` to `end()`. That span covers the layer's passes, but the frame's collection (`FarRenderer.collect`,
`FxPool.collect`, `SmokeFrame`) runs before `begin()` and is not in it.

What was recorded:
- The layer's render-thread CPU is 14.8 ms in the view plus 5.6 ms in the TV feeds, 20.4 ms per frame. That is the size
  Artem reports.
- The pall's own GPU time, logged at each detail-rung change after 21:24:45 (375 changes), has a median of 6.3 ms, p90
  11.4 ms and max 21.6 ms. These samples lean toward over-budget moments.

Either way, the GPU was not the limit. The render thread spent 0.2 % waiting on the swap while its frames took
33–72 ms of CPU, so a 20–25 ms GPU pass ran in the shadow of the CPU work and did not set the FPS.

## Timeline (shaders off), ms per frame of render-thread CPU

Full table with launches, interceptions and detonation distances: `timeline.md`. Selected minutes:

| min | FPS | frame ms | Incoming, view | Incoming, TV feeds | layer | collect | trails | client tick | what happened |
|---|---|---|---|---|---|---|---|---|---|
| 21:25 | 123 | 8.1 | 0.8 | 0.2 | 0.4 | 0.0 | 0.0 | 0.0 | first launches (58) |
| 21:27 | 29 | 34.4 | 16.1 | 7.8 | 12.0 | 8.8 | 5.2 | 3.3 | 346 launches, 144 removed by air defence |
| 21:33 | 31 | 32.3 | 24.7 | 0.0 | 21.1 | 15.4 | 10.2 | 2.1 | steady drone/missile stream |
| 21:37 | 25 | 39.3 | 28.4 | 1.1 | 22.0 | 15.5 | 11.2 | 4.8 | after 354 launches at 21:36 |
| 21:42 | 49 | 20.3 | 13.0 | 1.3 | 10.1 | 6.8 | 4.5 | 2.0 | 3 × 15 kt at 1.4–2.5 km |
| 21:46 | 16 | 64.5 | 29.5 | 18.2 | 14.4 | 9.8 | 6.8 | 14.3 | raid + 3 live nukes |
| 21:50 | 14 | 71.6 | 33.6 | 20.7 | 18.3 | 12.6 | 9.8 | 14.4 | 6 × 300 kt at 1.8–3.2 km |
| 21:53 | 17 | 58.9 | 44.8 | 0.0 | 20.9 | 13.3 | 10.2 | 22.5 | 11 live detonations |
| 21:58 | 32 | 30.9 | 20.6 | 0.3 | 4.5 | 0.5 | 0.0 | 14.9 | no flights; nuclear aftermath only |
| 22:03 | 57 | 17.5 | 9.9 | 0.0 | 2.2 | 0.2 | 0.0 | 6.9 | aftermath |
| 22:08 | 84 | 11.9 | 0.8 | 0.0 | 0.5 | 0.0 | 0.0 | 0.0 | player far away at (550, −1066) |
| 22:13 | 41 | 24.6 | 13.8 | 0.7 | 7.0 | 2.9 | 2.1 | 6.5 | 4 × 1 Mt at 2.9–4.4 km |
| 22:18 | 15 | 65.2 | 7.8 | 0.0 | 0.0 | 0.0 | 0.0 | 7.8 | Dynamic FPS cap: render thread 22 % busy, player still |

Two regimes:
1. **21:26–21:55, flights in the air:** the layer's collection (collect plus trails) is the largest part.
2. **21:43 onward, after detonations:** the client nuclear tick grows with the number of detonations. It alone holds
   the client at 32–43 FPS from 21:56 to 22:01 with nothing in flight.

## Seconds under 30 FPS (1207 s, mean 20.3 FPS, 49.3 ms/frame, render thread 91 % busy)

| part | ms/frame |
|---|---|
| Incoming, everything (view + TV feeds) | 32.9 |
| `FxLayer.draw` (layer, view + feeds) | 20.4 (14.8 + 5.6) |
| `FarRenderer.collect` (view + feeds) | 13.4 (9.8 + 3.6) |
| `FarFlightView.collectTrails` (view + feeds) | 9.4 (6.9 + 2.4) |
| `IncomingClient.tick` | 11.3 |
| `ClientNuclear.tick` | 7.6 |
| `PallGround.survey` | 3.7 |
| `NukePall.tick` / `FireStorm.survey` | 2.1 / 2.0 |
| `SmokeGrid.quads` / `SmokeFrame.frame` / `FarBlasts.heroes` | 2.8 / 2.8 / 2.2 (overlapping) |
| `PallPass.draw` (CPU) | 1.3 |
| `FarBlasts.add` (#890's target) | 0.25 |
| `DebrisEntity.tick` (#891's target) | 0.00 |
| Vista feeds, all (`LiveFeedTexture.refresh`) | 6.8 |
| Xaero World Map (`MapProcessor.onRenderProcess`) | 3.2 |
| Subtle Effects (fireflies, biome effects, waterfalls) | 1.7 |
| LOD Server Support | 0.85 |
| Sodium on the render thread | 0.8 |
| vanilla `LevelRenderer.renderLevel` | 1.7 |
| client light engine | 0.04 |
| GL native calls, buffer swap | 0.9, of which swap 0.1 |

## Against the known causes

| known cause (05.12) | 06.12 evening |
|---|---|
| `FarRenderer.collect` 47–50 % and `collectTrails` 30–34 % of the render thread during long flights | still the largest single cost: 30 % and 21 % of all render-thread samples under 30 FPS (13.4 and 9.4 ms per frame, view + feeds); unfixed |
| blast arrival `FarBlasts.add` → `CloudModel` → `GroundDust` 7.6–9.5 ms per blast (#890) | 0.11 ms per frame on average, 0.9 ms in the worst minute: not a cause this evening |
| lying wrecks 4–7 ms/s (#891) | 0.0: no client wreck ticks |
| entities 458 → 5600 after impacts | 210–350 entities all evening (peak 734 at 21:44) |
| section rebuilds from block changes | Sodium on the render thread 0.8 ms per frame; rebuilds run on its worker threads |
| client light engine 37 ms/s | 0.04 ms per frame (about 1 ms/s) |
| new: client nuclear tick | 7.6 ms per frame (up to 18.1 at 21:53); `PallGround.survey` re-reads 128 cells × up to 4 maps × 4 columns per detonation every tick forever (`PallGround.survey`, `next` cycles through `ORDER` without a stop), so its cost grows with live detonations |
| new: Vista TV feeds re-running the whole layer | 5.8 ms per frame on average, up to about 18 ms per frame |

**What #890 + #891 would remove:** 0.11 ms per frame on average and at most 0.9 ms. Everything in the table above is
still uncovered.

## Ranked fix proposal (by measured gain in the low seconds)

1. **Trail and far-flight collection (`FarRenderer.collect`, `FarFlightView.collectTrails`): up to 13.4 ms per frame**
   (9.8 in the view, 3.6 in feeds; 15.5 ms in the worst minute in the view alone). This is the same cause as 05.12,
   still unfixed. Each frame rebuilds every live trail's ribbon geometry. Keep each trail's built pieces and append only
   its new head points per tick, and drop or merge pieces below a pixel by distance. A worker build with the same
   inputs, as #890 did for dust, is the fallback.
2. **Client nuclear tick: 7.6 ms per frame, up to 18 ms with 11 detonations.** `PallGround.survey` should stop
   re-reading cells it already knows and resurvey only on a growth step or a changed chunk: 3.7 ms. `FireStorm.survey`
   and `NukePall.tick` scale per detonation the same way: 2.1 ms. The rule (`client-fx.md`, "once seen, a value stays")
   already says the map does not need the rereads.
3. **TV feeds re-running the layer: 5.8 ms per frame on average, up to about 18 ms.** A secondary view reruns the full
   collection. It could reuse the primary frame's collected trails and sprites, or take a cheaper collection with
   per-feed budgets like its existing ray budgets. The look in the feeds must stay as agreed.
4. **Smoke preparation (`SmokeGrid.quads`, `SmokeFrame.frame`, `FarBlasts.heroes`): about 2.8 ms.** Measure after 1–3.

Rough upper bound: if 1–3 were all removed, the under-30-FPS seconds would drop from 49 ms to about 23–26 ms of
render-thread CPU, roughly 38–43 FPS. This estimate is from sample shares, not a measured run.

## The pack's share (not the mod)

- **Xaero World Map:** 3.2 ms per frame redrawing changed map regions on the render thread, and one 5.1 s frame at
  21:54:31 (`MapProcessor.onRenderProcess` → `MapTileChunk.updateBuffers`).
- **Subtle Effects:** 1.7 ms per frame (fireflies and biome ambience reading biomes every tick).
- **Vista:** its own cost beyond our code is 1.0 ms per frame. The 4 TVs drive the 5.8 ms of our code in feeds (item 3).
- **Dynamic FPS** (`dynamic_fps.json` = `{}`, defaults): 22:17–22:20 held exactly 15 FPS while the render thread was
  22–32 % busy and the player stood still. That is the idle or unfocused cap, not lag. Those minutes are excluded from
  the "low" class.
- **Hitches over 1 s:** 11 in the shaders-off hour, all at reconnects (21:39–21:40, 21:55, 22:23), at the teleport to
  (2724, 10832) at 21:54–21:55, and the Xaero frame above.

## Side findings

- At 21:51:58 one pall frame took 407.7 ms on the GPU (parts `6.3 0.5 1.0 12.4 223.0 47.3 80.9 25.6 10.8`; the render
  thread took 0.7 ms between the stamps). `GpuWatch` then held the pall detail at its floor (1/2 × 12 steps) for the rest
  of the session, so the evening's last nukes (22:11–22:15) drew at the lowest pall detail. This is a look cost, not an
  FPS cost. Its cause (which pass, 223 ms in part 5) is not answered by this data.
- The server was slow too: over 109 thirty-second windows the tick averaged 31.3 ms (worst window 77.1 ms, max tick
  2448 ms). 27.5 % of tick intervals were over 60 ms, with 74 "Can't keep up". That affects the world's smoothness, not
  the client FPS measured here.

## What the recorder misses (one line each)

- F3 values: log the `LayerTimes` line (`Incoming FX GPU` by pass) every 5 s, so the F3 number Artem reads is in the data.
- GPU load: `nvidia-smi` utilisation and clocks every second beside the frame log, to prove CPU- or GPU-bound without
  inferring it from the swap share.
- What is in the air: count live flight tracks, trail points, live nuclear slots and active secondary views (Vista feeds)
  per second (the `FarRenderer.describe` numbers), so "how many in flight" is a number.
- Per-frame render-thread time by phase (the `incoming.hitch` frame log), so frame ms come from a clock, not from JFR
  sample shares.
