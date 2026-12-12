---
paths:
  - "mod/src/main/java/ua/zentix/incoming/client/fx/smoke/SmokePreparation.java"
  - "mod/src/main/java/ua/zentix/incoming/client/fx/smoke/SmokeBounds.java"
  - "mod/src/main/java/ua/zentix/incoming/client/fx/smoke/SmokeFrame.java"
  - "mod/src/main/java/ua/zentix/incoming/client/fx/smoke/SmokeGrid.java"
  - "mod/src/main/java/ua/zentix/incoming/client/fx/smoke/History.java"
  - "mod/src/main/java/ua/zentix/incoming/client/fx/smoke/Matter.java"
  - "mod/src/main/java/ua/zentix/incoming/client/fx/smoke/Wisps.java"
  - "mod/src/main/java/ua/zentix/incoming/client/fx/smoke/LaunchCloud.java"
  - "mod/src/main/java/ua/zentix/incoming/client/fx/CountedJump.java"
  - "mod/src/main/java/ua/zentix/incoming/client/far/FarBlasts.java"
  - "mod/src/main/java/ua/zentix/incoming/client/far/ClientStrikeClouds.java"
  - "mod/src/main/java/ua/zentix/incoming/client/far/FarTerrain.java"
  - "mod/src/main/java/ua/zentix/incoming/client/far/SmokeVisibility.java"
  - "mod/src/test/java/ua/zentix/incoming/client/fx/smoke/Smoke*"
  - "mod/src/test/java/ua/zentix/incoming/client/fx/smoke/CloudBuildTest.java"
  - "mod/src/test/java/ua/zentix/incoming/client/fx/smoke/CloudLaterTest.java"
  - "mod/src/test/java/ua/zentix/incoming/client/fx/smoke/CloudReturnTest.java"
  - "mod/src/test/java/ua/zentix/incoming/client/fx/smoke/Wisps*"
  - "mod/src/test/java/ua/zentix/incoming/client/fx/smoke/LaunchCloud*"
  - "mod/src/test/java/ua/zentix/incoming/client/fx/smoke/PreparationAccess.java"
  - "mod/src/test/java/ua/zentix/incoming/client/far/FarBlastsTest.java"
  - "mod/src/test/java/ua/zentix/incoming/client/far/ClientStrikeClouds*"
  - "mod/src/test/java/ua/zentix/incoming/client/far/FarTerrain*"
  - "mod/src/test/java/ua/zentix/incoming/client/far/SmokeVisibility*"
  - "mod/src/test/java/ua/zentix/incoming/client/far/Scattered*"
  - "mod/src/test/java/ua/zentix/incoming/client/far/WaterReplayTest.java"
  - "mod/src/test/java/ua/zentix/incoming/client/far/WaterSmudgeTest.java"
  - "mod/src/test/java/ua/zentix/incoming/client/far/SmokeRaidTest.java"
  - "mod/src/test/java/ua/zentix/incoming/client/far/VolumeFallbackTest.java"
  - "mod/src/main/java/ua/zentix/incoming/client/far/DustHeightCache.java"
  - "mod/src/test/java/ua/zentix/incoming/client/far/DustHeightCacheTest.java"
---

# Blast smoke sources and preparation

How conventional smoke sources are prepared each frame. Cloud law: `client-blast-cloud.md`; ground dust:
`client-ground-dust.md`; other effects: `client-blast-fx.md`; the volume that draws them: `client-smoke-volume.md`;
ribbons and veil: `client-ribbons.md`.

## Sources
- A cloud source is a `SmokeGrid.Source`: explosion clouds (the `FarBlasts` event, with condensation) and launch
  clouds (`LaunchCloud`); fire smoke is a plume row, not a source. Every source goes to its matter rows
  (`SmokeRibbons.collect` → `MatterRows.sink`): clumps to the volume's rows, strips to the frame's ribbons. With the
  volume off (programs failed, the GPU watch turned it off, the first seconds before it is ready) the rows' capsules are
  ribbons (`MatterRows.ribbons`, `FALLBACK_ROWS` 32, ten capsules a whole source: five merged cap and skirt into one
  blob twice the cloud), each a tube piece with `RibbonNoise` ends; back on, they fade out over `FALLBACK_FADE` as the
  rows take the rest (`VolumeFallbackTest`). Limits: no billows, the ribbon's light (a dense core shows ±10/255 bands
  where capsules' end nodes meet); a capsule under the ribbons' visibility fade drops out; fire plume rows stay
  undrawn. `dw volume=0` (−1: no fallback) forces it.
- Construction never integrates future wind or walks future terrain. `Thermal` shares bounded immutable rise tables
  keyed by buoyancy, initial acceleration, minimum radius and stratification; drift is per cloud and advances only to
  the asked age; `CloudModel.shear` and `GroundDust.support` advance their grids on demand. Dust extinction and life
  need mass and widths, not street paths or clump places. Settling is common to an annulus at an age: compute it once.
  `CloudBuildTest`: terrain-free life probes, independent wind histories, out-of-order age queries, frozen eager
  samples.
- `Source.bounds` comes before `emit`: absolute age, growth and wind, no clumps or terrain reads; include young ejecta,
  condensation and water. `SmokeVisibility` uses the real layer matrix (bob, zoom), side planes (distant effects fold in
  front of the far plane) and haze at the nearest/highest bound edge. Selection uses distance to the bound centre, so
  broad empty margins do not outrank near clouds. `GroundDust.support` bounds from displayed-ring mass moments,
  monotone lofted fractions and entrainment survival (common ring settling cancels); positive/negative wind sums cover terrain delays.
- Sources compare grid seconds only as differences.

## Preparation budget
- `SmokePreparation` selects at most 128 near/large sources (20 % retention hysteresis) and refreshes at most 16 within
  a cooperative 2 ms frame budget, at most 0.5 ms per source; priority by snapshot age in seconds including hidden time,
  young first; reserve the measured cost plus margin before the next emit. Never replay a partial snapshot or one from
  the future.
- Returning from exclusion, a snapshot older than 0.25 s is discarded until the first fresh update; continuously
  visible clouds keep their last complete snapshot even when the round is long at low FPS.
- Between refreshes a snapshot replays moved on at each entry's rate from the sample before (matched by identity,
  `Sink.slot`: every group whose count changes takes its own numbers, `WaterReplayTest`), no farther ahead than that
  interval: held still, a 100-strike round stepped every 0.1 s
  (`SmokePreparationTest.matterMovesEveryFrameBetweenRefreshes`). Keep source order: rows bin clumps in emission order.
- The frame after a gap over `GAP` (0.5 s undrawn while the grid clock ran: a hidden window) refreshes every selected
  source past the 16 and the budget (each within 0.5 ms), with no rate over the gap
  (`aFrameAfterAGapDrawsNoSampleFromBeforeIt`).
- Dust keeps its fine `PATH` nodes and sampling density: coarse hidden steps skip walls and put street dust on roofs.
  `Source.maintain` advances only hidden terrain paths, no emission, in a rotating 0.5 ms share of the 2 ms (0.125 ms
  slices); completed nodes survive a yield and a
  completed path bracket is reused until the next node. Terrain access stays on the client thread; a return never bypasses the
  budget to catch up or publishes a partial or pre-hide snapshot.
- `FarTerrain.dust` shares one weakly world-owned cell cache across strikes, before every `TerrainTiles` backend (LSS,
  Voxy, DH): loaded columns for a tick, distant for a second, absent heights included; loading chunks or a rewind
  invalidates at once. Cache values must not hold the weak world key.

## Ground dust off the client thread
- `CloudModel.later` (from `FarBlasts.add`/`airburst`; 7–9 ms Java per blast): the client thread builds all but the
  ground dust (ball, flash, light, rise, fuel: all near effects need), "Incoming Dust" daemon threads build a twin from
  the same inputs, and `FarBlasts.adopt` takes its `CloudModel.Dust` (one immutable holder, `ready` once set) at the
  next frame before the volume slots (`SmokeFrame.build` → `FarBlasts.frame`) or client tick, never between slots and
  emission. Threads: one below eight cores, two from eight, below normal priority. The twin keeps the shared lazily
  advanced tables (drift, shear) on the client thread.
- Terrain stays on the client thread: `GroundDust.sample` reads ahead exactly the points `channel`/`floor` ask for
  (shared helpers `arc`, `around`, `radii`, `reachStep`, `floorOf`; reach points only where a ring point stands a
  `WALL` above the wall base); a missing point fails the worker and the client builds it (`CloudModel.builtHere`). The
  snapshot is sized once and released only when the task has ended (`CloudModel.Build`).
- Until adopted (`CloudModel.ready`) the event emits condensation, curtain and water only, holds no volume slot, and
  `life()`/`capLife()`/`groundLife()` are NaN: every `FarBlasts` read of dust or lives checks `ready`. Past
  `FarBlasts.DUST_DEADLINE_NANOS` (inside the 0.6 s slot fade-in) the client builds it, one a frame, oldest first
  (`CloudModel.settleHere`). Inline with `-Dincoming.dust.inline=true` and in a Flashback export.
- `CloudLaterTest`: bit-identical lives and clumps against the eager build, no off-thread terrain read, refused,
  cancelled and overdue builds. `FarBlasts.buildDescribe` reports ms per part, worst frame, worker ms, adoption wait,
  overdue. About 7 ms per blast stays on the client thread with no dominant part (relief read-ahead, air, handoff,
  event, cloud, surroundings): the reads are terrain.

## Scattered sources and wisps
- `Source.scattered` (nuclear `BlastDust` breach streaks, `Puffs.spread`, collar and canister `Wisps`): each part (one
  `Sink.part` to the next; snapshot kind 3, no identity) is one moment-matched capsule, five a row in Z-order of 16 m
  cells (`MatterRows.morton`), within `SCATTERED_ROWS` of the rows, past it the parts nearest the eye. Ten capsules in
  emission order smeared 256 streaks into 304–660 m blobs (`ScatteredMatterTest`). Grouping and clump identities are
  separate calls: `slot` numbers matter for replay rates.
- Near the eye each row of five competes for near slots (`HeroTiles`): a Shahed-136's torn-turf ring as a capsule per
  four patches pushed its own cloud into the screen grid, so `FrontDust` and `NearLitter`'s site dust are ordinary
  sources (ten capsules; front dust emits by angle, ten ring sectors).
- `Wisps`: small short billows a thing throws (site dust `NearLitter.dust`, vapour collars, SAM canister puff), moving
  like effect particles (per tick push, move, drag; closed form `Wisps.moved`), half-size two σ, opacity the Gaussian's
  centre depth (`WispsTest`); one shared source per use (`Wisps.shared`, new after a world change), scattered except
  site dust. Solids stay particles (`Fx.flake`, `Fx.drop`); there is no smoke particle.

## Strikes the client did not see
- `ClientStrikeClouds` (late join, dimension change, replay seek) builds by the same paths with `FarBlasts.Resent`:
  born its motion age ago, silent, in the server's world air of its moment (wind, stability, humidity; local site under
  that wind), over the ground the server measured before the crater (`StrikeClouds.surface`, `overSurface` columns,
  `Terrain.dustTop`); dust sectors read today's ground. A model costs ~2.5–3 ms, so resent builds share `BUILD_NANOS`
  a tick, nearest first, each waiting up to `CHUNK_WAIT` for its chunk.

## Soot on water
- A burst on water without a fuel ball (`CloudModel.capless`) hands its detonation soot (`heldSoot`, open-air amount,
  est.) to the column by the land cloud's `handoff` (`waterSoot`); the column's water holds the ball's heat (a Grad's
  12.7 t warm 0.16 K), so no cap rises. Jets carry soot by their water, the surge ring the landed share in its drops
  (`mistTau`). A fuel ball keeps its cap. Pure soot caps or dry soot in the surge drew a flat dark waterline band
  (`WaterSmudgeTest`).

## Time
- Every conventional cloud, ground dust, smoke source and trail ages on motion age M (`docs/design/time.md` §8.3 rule 2):
  `BlastTime`, the grid clock and trail births (`TrailPoints.age`) move by an unseen jump once, when `ClientClock.set`
  reports it (`fx/CountedJump`), with no crossfade; a counted jump is at least an hour, past `CloudModel.LIFE_MAX` and
  every trail's life. Crater fuel ages alike on both sides: server cells (`warhead/FuelFires.follow`), the smoke source
  (`FireSmoke.jump`: ends where its law ran out) and its roar (`BlastSounds.jump`); crater fuel burns within its
  show, where S is M; an oil fire burns on while its substation is out, its plume at its present strength (the history
  interpolates across the jump). A new source must not hold its own clock that skips jumps.

## Look reference
- Conventional strike (Artem, 25.10, real strike footage): flash → fireball → debris → a light, see-through dust haze
  over the site that settles soon; a smallish beige dust mushroom; tall black columns only later, from fires.
