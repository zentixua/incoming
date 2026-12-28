---
paths:
  - "mod/src/main/java/ua/zentix/incoming/nuclear/world/**"
  - "mod/src/main/java/ua/zentix/incoming/mixin/net/**"
  - "mod/src/test/java/ua/zentix/incoming/nuclear/world/**"
---

# Nuclear strike ruins (`nuclear/world/`)

The nuke itself (detonation, clocks, models): `nuclear.md`. Work budget and lanes: `work.md`. Ground fallout:
`fallout.md`. Claims: every world write of a detonation (layer, silhouettes, ruins, crater, trunks, LOD copies) follows
`NuclearClaims` per detonation and chunk; a denied chunk's ruins are `RuinPlan.EMPTY` (`claims.md`).

## Acceptance (Artem, 05.11 and 04.11)
- Destruction reaches every player in the zone with the wave. Ruins in view (any player's `ChunkTrackingView`) lag the
  front p99 ≤ 1 s, max ≤ 2 s; tick p95 ≤ 50 ms in the wave; preparation ≤ 60 s with progress shown; heap ≤ 8 GB at
  1 Mt; no save holds the world > 1 s. Late arrivals see ruins at once, never intact. One 1 Mt detonation at a time is
  guaranteed, salvos best-effort; the far zone settles on disk, only near-player state must be exact at the wave.
- What the wave breaks is the destruction library's law (`Break`), what a block is made of its shared facts; the nuke
  brings only the load (`nuclear/model/WaveLoad`). A wrong wall is fixed in the law, the load or the block's facts, never by a
  pressure per block here. The law may read only what every neighbour's planner sees too (`Blast.SEEN`), or chunk seams appear.
- Measure ruin cost on dense city chunks, never natural terrain; a map's pre-generated area is not the whole map.

## Scheduling (`NuclearWorld`, `ScarQueue`, `WorkClock`)
- The detonation tick only snapshots (entities, loaded-chunk coordinates); everything else runs in the nuclear lane via
  `WorkClock` (a unit starts only if estimated to end by the deadline). Lane order lives only in `NuclearWorld.afterFront`.
- Ruins reach `Detonation.ruinRadius` (~0.34 psi incident, just under the weakest window) and are applied one
  tick before the front (`ScarQueue.EARLY`), player-visible chunks first (incl. requested, not yet
  sent). Visible chunks and prechecks may run `SEEN_BUSY_NANOS` past the lane deadline on a busy server
  (`WorkClock.canStartVisible`): a 2 ms lane otherwise leaves visible ruins seconds behind.
- `workSeen` (enqueue loaded chunks, visible ruins, prechecks) runs before craters, unseen ruins after
  (`seenRuinsKeepUpWithCrater`); it walks only chunks loaded at detonation, in view first, never the disk plans
  (`seenChunkEnqueuedPastDiskPlans`). While ruins in view wait (`seenWaiting`) the zone behind the wave takes no new
  squares (their disk loads finish on the server thread between ticks).
- A chunk needing another unit (neighbour fracture, stale plan) goes to its queue's tail, never the head.
- Unseen chunks read a plan window only while the pool admits a plan and the detonation takes a task
  (`RuinContext.takesTask`, ≤ `RuinWorkers.capacity` assembling per dimension); refused ones wait in `ScarQueue.poolWait`
  and take room earliest wave first (`releasePool`; independent retry timers break wave order). A window per waiting
  chunk or a jammed detonation starves every other one (`nuke_settle_windows`, `_jammed`, `detonationRunsBudgetedQueue`).
  Visible ones: `poolWaitSeen` (3000 retries: half the lane).
- Planless visible chunks get a background plan `PLAN_AHEAD` before the wave (after urgent flash layers, before
  craters, bounded by heap guard and view, not the preparation cap); the `LOOKAHEAD` precheck replans stale plans in
  background, the first stale replacement too, the second on the server (`seenChunkPlannedLongBeforeWave`,
  `staleSeenPlanReplannedBeforeWave`, `staleBackgroundPlanRebuiltOnServer`).
- The world's own changes must not stale plans (a visible city would replan at once): `RuinPlan.normal` ignores daylight
  detector power; `RuinPlan.unburnt` accepts flash fire and burned flammables only in layer-reached chunks no player
  broke a block in (`PLAYER_BROKE`; `PlanCurrentTest`, `minedPlankMakesPlanStaleBeforeTheFlash`).
  `-Dincoming.nukeDiag=true` logs stale-plan blocks and zone stalls ("DIAG").
- Neighbours load only per `RuinPlan.neighbourRadius`: world-path positions ≤ 2 blocks from the edge or near Sable craft
  need radius 1; non-vanilla block entities (Create belts remove chains up to 20 blocks) radius 2. Trunks falling into a
  neighbour wait for its ruins.
- `ChunkMap.getPlayers(pos, false)` excludes players whose chunk is still queued; "player sees chunk" is
  `getChunkTrackingView().contains` (`ScarQueue.watched`), else teleport chunks get ruins late.
- `ChunkSendGate` + `mixin/net/PlayerChunkSenderMixin`: a wave-reached chunk without ruins is withheld ≤ 200 ticks
  (no public path; `chunkSendGateApplied`, `chunkWithheldUntilRuins`).
- Slow nuclear ticks log a breakdown (`WorkClock.overdue`, `spent`); `INCOMING_JFR=profile` profiles the JFR ring.

## Planning (`RuinPlanner`, `RuinContext`, `RuinWorkers`)
- Ruins are section deltas from `Blast` and `Collapse` over the original window (`RuinWindow`: old blocks at an applied
  neighbour's plan positions), so a plan is identical in advance, on site and in any chunk order. Randomness only from
  coordinate hashes. Background plans use a 5×5 window (`requestWindow`); a neighbour absent on disk is solid mass like
  the world edge, else view-edge chunks reach players intact (`readyPlanSameWithoutNeighbours`,
  `windowWithoutNeighboursOnDisk`). Ruins wait for ready chunks within `RuinPlanner.REACH`.
- `ChunkShot` snapshots stay valid while section fingerprints match (a darkened lamp is the same lamp). Ruins written into
  their own chunk keep them too (`ChunkShot.ruinedBy`): a new number there makes every neighbour solve its fractures
  again (`ruinsKeepNeighboursFractures`). Solvers read blocks from the flat window (`RuinWindow.spread`).
- Speed of a dense city: benches `-PgametestOnly=nuke_city_lag` (chunks in view still whole behind the front) and
  `nuke_city_cost` (ms a chunk of one thread; a faster solver keeps the digests). The log's "Ruin cost" has the plans
  by overpressure and the fractures solved.
- `RuinWorkers` code (`Blast`, `Collapse`, `RuinPlanner.finish`) never calls world or block code; block properties
  come from `Blast.Props`, filled by the server from palettes (`Blast.publish`). Guarded by
  `backgroundSolversCallNoWorld` (bytecode walk), `backgroundPlanMatchesServerPlan`, `diskPlanMatchesMemoryPlan`. A plan
  running > 600 ticks is abandoned and planned on the server thread.
- `Priority`: visible queued chunks > other queued ruins and in-memory preparation > disk plans and far LODs; a
  priority's limit includes higher ones; queued far tasks are promoted (`queuedFarTaskPromoted`).
- `ruin_threads` 0 = cores − 3; active workers follow server tick time without mod lanes (`decide`); idle cores come
  from our own `/proc/stat` and JVM CPU deltas, never the shared `getCpuLoad` (spark reads it too).
- Lifetime: config resizes the same executor; cancellation removes queued tasks and clears their callable at once; a
  running task counts until its run exits (not `Future.isDone`). `RuinInbox` keeps cancelled results charged until done
  and holds no world or preparation owner (`RuinWorkersTest`, `RuinInboxTest`, `nuke_lifecycle_*`).
- Never key a zone-sized `java.util` hash map by `ChunkPos.asLong` (`x ^ z` treeifies bins); use fastutil `Long2*` or
  `RuinContext.key` (`RuinContextKeyTest`).

## Blast, collapse, rubble, crater (laws: `docs/design/nuclear-ruins.md`)
- Trees fall only whole (`ForestBlowdown`: a fixed 5 psi kept trees standing where Glasstone has 30–90 % down;
  `trunksFallOnlyWhole`, `timberDoesNotHang`, `houseOnLogStiltsFalls`).
- `Collapse` has no unbounded connectivity pass (chunk seams, one more traversal of cost): structures unsupported before
  the strike cascade only from broken blocks (`nothingHangsAfterTheWave`, `towerWithPoolFalls`); a window rescan per
  cascade instead of `reroute` costs +40–50 %. A pier that falls (`alone`) takes along what hung on it alone (`scraps`,
  `fallenPierLeavesNoLintelsInTheAir`).
- `Collapse` serves only the nuke; conventional strikes fall by the destruction library (`destruction.md`).
- `CraterJob` never starts at a column's top ground-tagged block (terracotta floors, roof gardens). The crater plane is
  saved once after the survey; a crater dug before it keeps per-column ground. An unfinished crater keeps digging after
  `NuclearEvents.prune` (restored from `past`).

## Applying ruins (`RuinPlan`, `ColumnScar`)
- The mod does not listen for chunk changes: if "before" blocks differ (`sameBlocks`) `RuinPlan` rescans plan columns;
  an old-state hash mismatch means replan. One light task per chunk (AT). Delivery via `work/ChunkDelivery`, client
  debris `ScarQueue.thrown`, DH LODs `compat/DhChunks`; block entities and POIs go through the world after.
- Direct section writes skip `onRemove`, POI, Sable and block events. Near craft (`compat/SableTerrain`) `RuinPlan`
  calls `SableCommonEvents.handleBlockChange` per position (`sable.md`). `ColumnScar.replace` first registers POIs
  missing from world data (WorldEdit/schematic cities: `poiInRuinsStayConsistent`).
- Write in place with `setBlockState` (the light thread reads sections); never `PalettedContainer.read` into live
  sections (reuses its array) or edit `copy()` (resize handler points to the old container: `RuinPlan.copyOf`). Never
  store whole sections: blackout darkens lamps in the palette (`ChunkLights.applyInPlace`) and a copy would relight them.
- `RuinPlan.write` runs as `RuinPlan.Write` phases ≤ 600 bytecode bytes (`RuinWriteShapeTest`): one big method
  recompiles in C2 at every new branch and steals client cores. New steps get their own phase.
- Burial: ruins bypass `setBlock`, so vanilla sees burial only via suffocation. Snapshot living entities not inside
  blocks before replacement (`BlastBody.free`), test after (`ScarQueue.buried`), injure through `BlastFront.bury` under
  the budget, only with `Terrain.readyAround` (`getBlockCollisions` on a loading chunk waits).
- Ruins precede the front by a tick and hits come after the impulse when glass is gone: before `apply`, bodies within
  chunk + 5 blocks remember window ahead and wall behind (`BlastFront.remember` → `BlastBody.Before`); displacement is
  measured at front arrival (`Hit` snapshots in `advance`); walls on a thrown path use the current world.

## Preparation in flight (`NuclearPrep`)
- Prebuilds ruins during ICBM flight under `WorkScheduler.PREP_SHARE`; a detonation discards the background layout
  unawaited (`handOff`). Preparation loads nothing into the world (the server thread cannot plan a zone in a flight).
- Outside memory: disk in wave order (`DiskShots`), only final-block chunks (`DiskStatus.State.blocksFinal`); missing
  heightmaps (editor maps) are primed from blocks (`DiskShots.Read.primed`, `Read.cost`). Disk planning continues after
  detonation on half the pool.
- Chunks leave memory in flight (a player walks off, an earlier strike's settlement lets go). What a cursor passed as "in memory"
  is then read from disk (`far`: the window at the cursor; `Prep.left`: what the near preparation gave up or lost, in its place of the wave's
  order); without that one chunk stopped every later disk plan and its read-ahead held the memory cap (`PrepUnloadGameTests`).
- A chunk that gets no plan ahead, a failed one too, is marked so (`Prep.unplanned`): else its window's snapshots wait for it to the end.
- A chunk not whole on disk (`Prep.unreadable`) gets another read, and the windows skipped for it another turn, only when it is loaded or saved
  whole (`Prep.arrived`), never by time. A snapshot no plan will read is not kept; the window whose turn has come is pinned against
  `trimShots` (`Prep.await`): `PrepFarGameTests`, batches `nuke_prep_far_.*`.
- One area, one preparation; a prepared detonation takes preparation's location, ground and visibility
  (`NuclearPrep.planned`; changing weather would seam the trace). Plan memory capped at `PLANS_CAP`; front LOD copies
  (`FrontLods`, `dh.md`) use the rest.
- `HeapWatch`: live heap = old gen after full/major GC, a freeing GC (mixed G1) or any GC over the limit; never ZGC's
  young "after GC" pool (it includes in-cycle allocation); no old-gen pools: post-GC sum. Two readings > 75 % stop
  prebuilding and the zone loads only planned chunks (`heapStopZoneLoadsOnlyPlanned`).
- Memory accounting (`NuclearPrep.memory`, `RetainedPlans`) is not a heap bound: solver results, layout metadata, world
  chunks and network ownership need accounting before raising yields. Cancelled preparations keep reservations until
  completion; FarLods tags results by cancellation generation (late ones release slots, never publish).

## Zone behind the wave
- The ≥ 5 psi zone loads in 5×5 squares behind the front, tickets paced by `ChunkLoadPace` (unpaced, 150 disk loads land
  in one gap). A chunk whose 5×5 window is whole on disk (`DiskStatus.State.WHOLE`; 1.17 retrogen chunks need generation
  and wait for players or LODs) or in memory gets its own level-33 load-only non-ticking ticket
  (`zoneLoadsEveryChunkWithPlan`).
- A square already in memory takes no slot and is held only for ready plans (else it unloads and loses them); after a
  heap stop partly held squares take only planned chunks. A chunk
  refused for a newer `CHUNK_SCAR` drops its plan (`refusedChunkDropsItsPreparedPlan`). A square is released when its
  ruins are applied or the rest wait only for neighbours, each then taking its own neighbour ticket
  (`ScarQueue.holdForTile`; else slots stall).
- Queue and preparation are memory-only (non-persistent `NuclearWorld`); after a restart chunks without `CHUNK_SCAR` get
  ruins on load.

## Ground trace and light (laws: `docs/design/nuclear-ruins.md`)
- Slope gain (`incidence`, ≤ ×2.5) is for scorch, plants and biomes only, never ignition (with a fixed exposure it lit
  fires far beyond the law: `ThermalModelTest`). Noise depends only on seed and position (`NuclearWarhead.geometry`;
  `scorchSameForAnySeed`), so every plan kind is equal.
- `RuinPlanner.scorch` feeds distant DH LODs (`FarLods.scorch`) to `scorchReach`, nearest first; it equals ruins where
  nothing broke (`scorchWithoutRuinsSameAsRuins`: detonate over the platform's own corner, else light crosses other
  platforms). Glass and trees in LODs stand until load.
- `ThermalShadow` (DESIGN-nuke §3.4): source is the ball at maximum radius, never `d.burst()` (a surface burst grazes
  every ray). Plans take occluders only from their own window (`Grid.shadow`); terrain beyond is not an occluder
  (approximation, Artem 18.11.2026). Never use a detonation-wide height map: it depends on what was loaded
  (`lightTraceIgnoresTerrainBeyondThePlanWindow`). Direction: `ThermalShadow.aim`; a body's line
  (`NuclearWarhead.seenShare` → `eyeLine`) projects every sample from the eye.
- `FlashFaces`: the layer belongs to the queue's detonation passed to `apply`, never `ctx.d` (prebuilt: ID −1, time 0).
  `RuinPlan.EMPTY` gets no scorch.
- `ScorchedBiomes` keep `nuke_keeps_biome`, dry/cold climates and equal or worse own biomes; written like `/fillbiome`,
  in the plan (`RuinPlan.biomes`, in `differs`), sent after the blocks (`send`), LODs via `applyToCopy`.

## Flash layer (`FlashScorch`)
- Artem's decision: everything light does to the world happens with the flash; the wave only supplies pressure. One
  independent job per detonation (`NuclearWorld.scorches`); errors remove the job.
- Visible units run after seen ruins, before craters: those due within `URGENT_TICKS` first, earliest deadline first (deadline =
  tick before the ruin tick: player-distance order would put ground zero last; `urgentWritesEarliestDeadlineFirst`,
  `FlashScorchOrderTest`), then the rest of the view (`flashMarksTheWholeViewAtOnce`: else the ground burns in squares just before
  the dust wall); unseen layers after unseen ruins.
  The layer has its own clock kinds: on a shared estimate it starved (`flashLayerBeatsABusyLane`, `nuke_flash_busy`); a
  kind refused by its own estimate halves per tick (`WorkClock.STARVED_DECAY`, `starvedKindRecovers`).
- Per chunk the ruins' own 5×5 window (a 3×3 one disagreed with ruins: `flashScorchesBeforeTheWaveAndRuinsMatch`);
  writes (`applyFlash`) no earlier than ignition light at the chunk's nearest point (`Detonation.flashTicks`).
- Fires only on dry fuel (`Kindling`); live turf, grass, leaves and wood never burn (`flashIgnitesOnlyDryFuel`). Rain
  is not in the plan (vanilla rain puts out lit exposed blocks); `doFireTick` false means no flash fire
  (`Detonation.blockFire`). What the wave will blow out (`NukeFires.stays`, one roll by place) is marked `RuinPlan.BLOWN`: lit, not counted.
- No layer for ruined chunks, chunks loaded after detonation, new chunks over `PLANS_CAP` or under heap pressure, and
  chunks near Sable craft without loaded neighbours, checked before work and before write (`waitsNeighbours`). Layers
  over `TASK_AGE_LIMIT` are abandoned; a layer applied where a plan exists evicts the snapshot.
- A plan holds every struck plant burnt; the write leaves those it lights (`RuinPlan.standing`) to the fire. So with no fire (the rule, the
  cap, a late chunk, a copy for distant terrain) no green grass is left on scorched ground.
- Fires (`NukeFires`): plans hold the places that catch, never fire blocks; writes light them through `Fires.light` after the blocks stand, and
  `Fires.gust` drops the fire of what the ruins replaced and blows out what does not stay. What burnt away between flash and wave does not make a
  plan stale (`RuinPlan.current`: `Fires.touched` and no block broken by a player). Only fire the wave keeps counts.
- Ruins use the pre-flash world (`RuinPlan.unflash`); fingerprints compare the live chunk; the post-wave world equals ruins alone
  (`nuke_flash_scorch`, `nuke_flash_unflash`). Debris excludes layer positions (`ScarQueue.debris`); completing a 5×5 square forgets its layer
  (`RuinContext.applied`).
- Tests that need fire turn `doFireTick` on (`Burning.allow`): the GameTest server has it off and the library then lights nothing.

## Settlement of the saved zone
`RuinSettle` settles the whole ruin zone on disk after the wave, without players: `nuclear-settle.md`. Tests and the
sandbox reset with `NuclearStrikes.resetForTest`, else a cleanup clear ruins later platforms.

## Late exposure (`LateExposure`)
- `PulseJob` and `BlastFront` see only loaded entities, so a mob or player loaded from disk (`EntityJoinLevelEvent`) is
  queued for what it missed: `NuclearWarhead.expose` with `late` (burns, prompt dose, sickness via
  `RadiationTicker.addDose(…, at)`; no flash panic or clothes fire) and `BlastBody.late` (injury, no throw). `NUKE_SEEN`
  (`NukeSeen`) holds per-detonation pulse and wave numbers (a later pulse may precede an earlier queued one); pulse,
  front and late queue all check and set it, first wins. The join event only measures distances; the rest runs one per
  `LateExposure.work` unit. Detonations below `NuclearEvents.lateFrom` stay untouched. A late body reads the world as
  loaded (ruins may have replaced its shelter). `LateExposureGameTests`, `LateExposureOrderGameTests`; `MobFallout`:
  `fallout.md`.
- **Ruins ahead of the wave** (`AheadChunks`, one for each strike; `NuclearPrep` runs it in flight and hands it over, `NuclearWorld.sendAhead` after
  the burst, a sudden one too). Sends `S2C.RuinAhead` only to clients that said `C2S.BuildsAhead`, only chunks that would go whole. The copy must be
  what the client gets later, block for block: `RuinPlan.foresee` takes the chunk by the same rule as the ruins themselves (`current`: lamps out, flash, fire),
  and lamps are put out where the strike's blackout reaches (`AheadChunksGameTests`). A sudden burst sends only what the ruin workers planned before the
  wave: near the burst that is little, far from it most.
