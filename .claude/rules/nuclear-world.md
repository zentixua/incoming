---
paths:
  - "mod/src/main/java/ua/zentix/incoming/nuclear/world/**"
  - "mod/src/main/java/ua/zentix/incoming/mixin/net/**"
---

# Nuclear strike ruins (`nuclear/world/`)

## Structure
- Detonation tick only snapshots (entities, loaded-chunk coordinates); all work runs in the nuclear lane of the common
  budget (`work.md`) via `WorkClock` (a unit starts only if estimated to end by the deadline). Lane order lives only in
  `NuclearWorld.afterFront`. `NuclearWorld`: front on entities and craft, queues; chunk mark: attachment `CHUNK_SCAR`.
- `PulseJob`: light and prompt radiation before the front, players and nearby first; players out to `FlashEyes.reach`.
- `ScarQueue`: chunks to `Detonation.ruinRadius` (~0.34 psi incident: reflected still breaks glass), by front arrival,
  applied one tick early (`EARLY`), one chunk per unit; player-visible first (incl. not yet sent; requested → visible).
  - Visible chunks and prechecks get 12 ms past the lane deadline on a busy server (`SEEN_BUSY_NANOS`,
    `WorkClock.canStartVisible`): a 2 ms lane leaves visible ruins 64 ticks behind, 6 ms 18–30 ticks (250 kt).
  - While ruins in view wait (`seenWaiting`) the zone behind the wave takes no new squares (their disk loads finish on
    the server thread between ticks).
  - `workSeen` (enqueue loaded chunks, visible ruins, prechecks) runs before craters, unseen ruins after (craters held
    the lane 4.5 s, view chunks 105–116 ticks late: `seenRuinsKeepUpWithCrater`). It walks only chunks loaded at
    detonation, in-view first, never the disk plans (26k keys delayed view chunks 70 ticks:
    `seenChunkEnqueuedPastDiskPlans`).
  - A chunk needing another unit (neighbor fracture, stale plan) goes to its queue's tail, not head (else ready visible
    chunks wait 38 ticks).
  - An unseen chunk reads its background-plan window only while the pool admits a plan and its detonation takes
    another task (`RuinContext.takesTask`), at most `RuinWorkers.capacity` windows assembling per dimension
    (`ScarQueue.assembling`); a detonation's refused submit retries after `ADMIT_RETRY` (20) ticks without its
    place. A window read per waiting chunk keeps 25 snapshots each in every detonation over a bot-held area (680–750
    windows in one detonation against a pool of 8), and ~500 pool-full re-inspections a tick take the lane: dozens of
    detonations close settlement admission for good (`nuke_settle_windows`, bench `nuke_settle_series`). A detonation
    jammed by uncollected plans holding places would stall every other detonation's unseen ruins
    (`nuke_settle_jammed`). Chunks refused by a full pool wait in `ScarQueue.poolWait` by wave arrival and take room
    earliest wave first (`releasePool`, all every `ADMIT_RETRY` ticks); retries on independent timers hand freed slots
    out of wave order and double the nearest chunk's wait on a two-thread pool (`detonationRunsBudgetedQueue`).
  - Planless visible chunks get a background plan `PLAN_AHEAD` (300) ticks before the wave, own stage after urgent flash
    layers, before craters, bounded by heap guard and view, not the preparation cap (precheck-only planning: 1 Mt
    flight-less, 2 FPS, ruins 58 ticks late; `seenChunkPlannedLongBeforeWave`). Windows still reading wait aside
    (`coldWindowsDoNotHoldPlanAhead`); finished plans are prechecked (`plannedAheadThenStaleReplannedBeforeWave`).
  - Precheck `LOOKAHEAD` (20) ticks before the wave replans stale/missing plans in background
    (`staleSeenPlanReplannedBeforeWave`); a plan stale at replacement is rebuilt on the server thread
    (`staleBackgroundPlanRebuiltOnServer`).
  - The world's own changes must not stale plans (else a visible city replans at once, 1 Mt ruins 2–7 s late):
    `RuinPlan.normal` ignores daylight detector power; `RuinPlan.unburnt` accepts flash fire/burned flammables only in
    layer-reached chunks no player broke a block in (`PLAYER_BROKE`; `PlanCurrentTest`,
    `minedPlankMakesPlanStaleBeforeTheFlash`). `-Dincoming.nukeDiag=true` logs stale-plan blocks and zone stalls
    ("DIAG").
  - Loads no neighbors except `RuinPlan.neighbourRadius`: world-path positions ≤ 2 blocks from the edge or near Sable
    craft need radius 1; non-vanilla block entities (Create belts remove chains up to 20 blocks) radius 2. Trunks
    falling into a neighbor wait for its ruins.
- `RuinPlanner`: ruins as section deltas from `Blast` and `Collapse` over the original 3×3 window (`RuinWindow`: old
  blocks at an applied neighbor's plan positions), so a plan is identical in advance, on-site and in any chunk order.
  `RuinContext` per detonation: fractures, applied set, `ChunkShot` snapshots (palettes, heightmaps, sky sources from
  the server thread or disk via `DiskShots`; valid while section fingerprints match, darkened lamp = same lamp; plans
  remember snapshot IDs). Background plans use a 5×5 window (`requestWindow`); a neighbor absent on disk is solid mass
  like the world edge (`readyPlanSameWithoutNeighbours`, `windowWithoutNeighboursOnDisk`; else view-edge chunks reach
  players intact). Ruins wait for ready chunks within `REACH` = 2. Randomness only from coordinate hashes.
- `RuinWorkers`: `Blast`, `Collapse`, `RuinPlanner.finish` run here and never call world or block code; block
  properties (`Blast.Props`) come from a table the server fills from palettes (`Blast.publish`).
  `backgroundSolversCallNoWorld` walks bytecode from background roots; `backgroundPlanMatchesServerPlan`,
  `diskPlanMatchesMemoryPlan`. A plan running > 600 ticks from start is abandoned and planned on the server thread.
  - `Priority`: visible queued chunks > other queued ruins and in-memory preparation > disk plans and far LODs; a
    priority's limit includes higher ones; queued far tasks are promoted (`queuedFarTaskPromoted`).
  - `ruin_threads` 0 = cores − 3 (server, own render, I/O). Active count follows server tick time without mod lanes
    (`WorkScheduler.ownNanos`): above `50 − work_ms_per_tick + 5` ms drop a quarter unless the game reserve is idle
    (`decide`: idle cores from own `/proc/stat` and JVM CPU deltas, never shared `getCpuLoad`, which spark also reads);
    below `… − 5` add one.
- `Blast`: pressure reaches only faces beside sky-connected air (above tops, 4 blocks into openings, past breaches
  through connected air in columns ± 9; bunkers, sealed caves, basements stay). Facing surfaces get `max(p, Pr·cos θ)`
  (walls horizontally, Mach stem). Thickness 1–3 (water at both ends is mass: aquarium glass breaks) fails at
  `P ≥ threshold·k(t)`, k = 1, 2, 3.5; face-breached elements fail through. Ground only if thin with sky both sides.
  Tall narrow elements (≤ 6 along the axis, ground ≤ 4; `H ≥ 4t`, H while air is behind) topple. Rounds: second behind
  first breaches (≤ 6 wide, ground 4), third through all neighbors' breaches (`remnants`).
  - Trees (log column with leaves, ≤ `MAX_TRUNK` 40) fall only whole, chance from `ForestBlowdown` (Glasstone fig.
    5.146; drag reaches past ∛W, conifers stronger; a fixed 5 psi kept trees standing where Glasstone has 30–90 % down:
    `ForestBlowdownTest`). Other logs are timber like planks, 5 psi (`houseOnLogStiltsFalls`, `trunksFallOnlyWhole`);
    a broken non-felled log (`Collapse.markFelled`) starts the support pass and lands as rubble (`timberDoesNotHang`).
- `Collapse`: 0-1 traversal (up 0, sideways/down +1, ≤ 8) from supports: bearing blocks at window bottom no higher than
  the lowest original surface and below every first/second-round break (`nothingHangsAfterTheWave`), plus fixed blocks
  (strength < 0 or ≥ 50, `Props.fixed`).
  - Holds within `Props.span`; ground in structures (masonry) only if support did not lengthen. Masonry that held as a
    row between supports and now does not becomes a cantilever and falls (`towerWithPoolFalls`). Its fall repairs
    distances only through it (`reroute`; a window rescan per cascade costs +40–50 %). Row ends support only with a
    span. Masonry cascades > two spans from their chunk do not cross chunk lines (rare).
  - Falls if the wave removed support (was within span or grew ≥ 3); falling blocks support nobody. Structures
    unsupported before the strike cascade only from broken blocks; natural arches stand (no unbounded connectivity pass:
    chunk seams, one more traversal of cost).
  - Leaves without trunks fall; water ≤ 4096 positions/16 wide with breached bottom drains; attached blocks follow;
    liquids beside a breach tick.
  - `Debris`: 0.12 of fallen blocks land as own-material rubble, drifted by the decaying blast wind (0.2 m fragments)
    and fall height; exact within 8 blocks, farther drift exported and each chunk imports `importFraction` of its own
    exports. Containers fall straight with contents (`RuinPlan.moves`; `SLOW` states go through the world). Rubble rests
    at the angle of repose (`repose`; `stackedChestsLandAsAHeap`); only piles roll, only onto open ground (air, plant,
    thin snow), else a container loses items (`DebrisTest`).
  - Conventional strikes reuse it (`StrikeSupport`, `warhead.md`): live snapshots with overlapping removals put back
    (`RuinWindow.restoring`), `Collapse.solve(w, blasts)` without `Detonation`: no third round, no cascade of
    pre-unsupported structures (one drone dropped 2150 platform roof blocks), no `land()`. Support-rule changes hit
    both.
- `RuinPlan`: delta only (4 bytes per position, fires; heightmaps, sky sources, light checks precomputed). Replacement
  writes into sections and installs heightmaps; if "before" values or blocks differ (`sameBlocks`: fingerprints, then
  positions; the mod does not listen for chunk changes) it rescans plan columns. `checkBlock` per changed column, one
  light task per chunk (AT). Delivery via `work/ChunkDelivery`; viewers also get ≤ 24 removed blocks as client debris
  (`ScarQueue.thrown`, `RuinPlan.thrown`); DH LODs via `compat/DhChunks`. Block entities and POIs go through the world
  after. Old-state hash mismatch means replan.
- `NuclearPrep`: prebuilt ruins during ICBM flight for in-memory chunks in ruin radius (plus those loaded in flight,
  every 40 ticks) with loaded `REACH` neighbors, snapshots under `WorkScheduler.PREP_SHARE`. Layout (`layout`, ~33k
  chunks for 15 kt, 50–65 ms) is background; a detonation first discards it unawaited (`handOff`). Preparation loads
  nothing into the world (13 ms/chunk: the server thread cannot plan 32k chunks in a 90 s flight).
  - Heavy zone outside memory: disk in wave order (`ChunkStorage.read`, upgrade/parse in background, `DiskShots`), only
    final-block chunks (`DiskStatus.State.blocksFinal`: whole and 1.17 `below_zero_retrogen` chunks, almost all of
    Zearth/Greenfield). Missing heightmaps (editor maps) are primed from blocks (`DiskShots.Read.primed`, ≤ 4 per
    window: `Read.cost`). Logs "Ruins for strike #N ready" (with unread reasons), "far rings: X of Y ready". Disk
    planning continues after detonation on half the pool.
  - Memory capped at `PLANS_CAP` 512 MB; front LOD copies (`FrontLods`, `dh.md`) use the rest after disk plans. One
    area, one preparation. A prepared detonation takes preparation's location, ground and visibility
    (`NuclearPrep.planned`; weather changing in flight would seam the trace).
  - `HeapWatch` (collector notifications): live heap = old gen after full/major GC, a freeing GC (mixed G1), or any GC
    over the limit; never ZGC's young "after GC" pool (includes in-cycle allocation: 9.3–10.1 GB for 6.4–6.8 live);
    no old-gen pools: post-GC sum. Two readings > 75 % stop prebuilding and the zone loads only planned chunks
    (`heapStopZoneLoadsOnlyPlanned`).
- Zone behind the wave: the ≥ 5 psi zone loads in 5×5 squares behind the front, ≤ 6 at once, tickets paced by
  `ChunkLoadPace` (unpaced: 150 disk loads in one gap). Each chunk whose 5×5 window is whole on disk
  (`DiskStatus.State.WHOLE`; 1.17 retrogen chunks need generation and wait for players/LODs) or in memory gets its own
  level-33 load-only non-ticking ticket (`ChunkGenerationTask.canLoadWithoutGeneration`); window edges come from disk
  (`REACH` margins = 81 chunks per 25 ruins; `zoneLoadsEveryChunkWithPlan`).
  - A square already in memory takes no slot, held only for ready plans (else it unloads and loses them); after a heap
    stop partly held squares take only planned chunks.
  - A chunk refused for a newer `CHUNK_SCAR` drops its plan (`refusedChunkDropsItsPreparedPlan`).
  - Release a square when ruins are applied or the rest wait only for neighbors, each then taking its own neighbor
    ticket (`ScarQueue.holdForTile`; else slots stall for thousands of ticks).
  - Queue and preparation are memory-only (non-persistent `NuclearWorld`); after a restart chunks without `CHUNK_SCAR`
    get ruins on load. Summary: ready-plan share, "sent to players before ruins".
- `ChunkSendGate` + `mixin/net/PlayerChunkSenderMixin`: a wave-reached chunk without ruins is withheld ≤ 200 ticks
  (no public path; `chunkSendGateApplied`, `chunkWithheldUntilRuins`).
- `ColumnScar` world-path replacement, fire counter; `BlockResponse` thresholds by `nuke_*` tags or strength.
- `CraterJob`: bowl from each column's ground, never its top ground-tagged block (terracotta floors, roof gardens).
  `CraterGround.fit` fits a plane through the low surface around the bowl; `base` walks up from 3 below it: non-ground
  under ground thinner than 6 (or, with a built block, thinner than tall, or within 3 of the plane) is a building;
  ground columns and hill interiors (ores, caves, mineshafts) keep their surface; rim per column
  (`groundBurstDigsCraterProfile`, `CraterGroundTest`). Plane saved once after the survey; a crater dug before it keeps
  per-column ground.

## Ground trace and light
- Trace (`RuinPlanner.finish`, highest supporting block): blast strips turf (`STRIP_PSI`); light (`Grid.lit`: fluence
  × visible ball share × `incidence`, slope ≤ ×2.5 for scorch/plants/biomes only, penumbra `LOW_SUN`, fade to zero at
  `ruinRadius`, `EDGE_FADE`) burns plant columns (`PLANT_Q`, `nuke_plants`), turf to dirt (`BURN_Q`), podzol (`CHAR_Q`);
  snow melts; `snowy` follows. Curves: lognormal `model/Fragility` (`possible` cuts the impossible tail); spatial noise
  `model/WorldNoise` (FastNoiseLite 1.1.1, MIT, `util/noise`, one layer per consequence, patches ≥ 12) + position hash,
  ±2.5σ. Noise depends only on seed and position (`NuclearWarhead.geometry`; `scorchSameForAnySeed`): every plan kind
  is equal.
- `RuinPlanner.scorch` (trace without ruins, one snapshot; ground: highest supporting non-log, ≥ 16 below the lowest
  support; none under deep water) for distant DH LODs (`FarLods.scorch`) to `scorchReach` (~7.5 km for 15 kt), nearest
  first; equals ruins where nothing broke (`scorchWithoutRuinsSameAsRuins`; detonate over the platform's own corner,
  else light crosses other CI shards). Glass and trees in LODs stand until load.
- `ThermalShadow` (DESIGN-nuke §3.4): source is the ball at maximum radius, never `d.burst()` (a surface burst grazes
  every ray). Plans take occluders only from their own window (`Grid.shadow`); terrain beyond is not an occluder
  (approximation, Artem 18.11.2026). Never use a detonation-wide height map: it depends on what was loaded (63 % vs 14 %
  burned turf at 4.5–5 km; `lightTraceIgnoresTerrainBeyondThePlanWindow`, `ThermalShadowTest`). Direction for
  incidence and silhouettes: `ThermalShadow.aim`. A body's line (`NuclearWarhead.seenShare` → `eyeLine`) projects every
  sample from the eye.
- Ignition (`RuinPlanner.land` → `fire`) compares facing exposure `min(q, lit)` with `ThermalModel.ignite(yield)`; never
  apply slope gain (×2.5 plus fixed 5 cal/cm² lit fires 12.7 km from 500 kt; `ThermalModelTest`).
- `FlashFaces` (DESIGN-nuke §3.7): scorch on open faces toward the sphere (`Props.flash`, `FlashChar`; under a full
  original neighbor clean; `Grid.sees`). Applied with the layer and again in `apply` (`FlashSync.chars` replaces the
  detonation layer). The layer belongs to the queue's detonation passed to `apply`, never `ctx.d` (prebuilt: ID −1,
  time 0). `RuinPlan.EMPTY` gets no scorch.
- `ScorchedBiomes` (`singed|scorched|charred`): average light per 4×4 cell from 8 below its lower ground quartile up;
  kept: `nuke_keeps_biome`, dry/cold climates, equal or worse own biomes. In plan (`RuinPlan.biomes`, in `differs`),
  written like `/fillbiome`, sent via `resendBiomesForChunks`, LODs via `applyToCopy`.

## Flash layer (`FlashScorch`)
- Artem's decision: everything light does to the world happens with the flash; the wave only supplies pressure. One job
  per detonation (`NuclearWorld.scorches`), independent; errors remove the job; own time in slow-tick logs.
- Order: visible units due within `URGENT_TICKS` (20) after seen ruins, before craters (`workUrgent`, earliest deadline
  first; `seenRuinsKeepUpWithCrater`); unseen layers after unseen ruins (`ruinsPreparedDuringFlightFallWithFront`). Own
  clock kinds (`KIND`, `COLLECT`); a kind refused by its own estimate with time left halves per tick
  (`WorkClock.STARVED_DECAY`, else one 5 ms unit blocks its kind forever: `WorkClockTest.starvedKindRecovers`). On a
  shared estimate the layer starved (904 of 915 late: `flashLayerBeatsABusyLane`, `nuke_flash_busy`).
- Collection: in-memory chunks within `reach` and `ScarQueue.inRange`; visible by player distance, others by epicenter.
  Urgent pass and writes go by deadline = tick before the ruin tick (`urgentWritesEarliestDeadlineFirst`,
  `FlashScorchOrderTest`): player-distance order puts ground zero last, whole-view deadline order the player's chunks.
- Per chunk the ruins' own 5×5 window (`flashGrid` = `grid`, waits in `reading`; a 3×3 window disagreed with ruins:
  `flashScorchesBeforeTheWaveAndRuinsMatch`), then background `RuinPlanner.flash`: `land` without pressure, biomes,
  `FlashFaces`, fires.
  - Fires only on dry fuel (`Kindling`: `pulse_paper`/`pulse_fabric`/`pulse_dry`; ray to the ball through air, glass
    (`GlassPath` ×0.8 once per window), no-collision cells; turf only in cured cells, downfall ≤ `DRY_DOWNFALL`), chance
    `PulseIgnition.share`. Live turf, grass, leaves, wood never burn (`flashIgnitesOnlyDryFuel`). Rain is not in the
    plan (vanilla rain puts lit exposed blocks out); `doFireTick` false: no flash fire (`Detonation.blockFire`).
    Wave-blown fires (`Blowout.keep(psi)`) in `RuinPlan.blown`.
- Writes (`applyFlash`) no earlier than ignition light at the chunk's nearest point (`Detonation.flashTicks`,
  `FireballModel.thermalFraction`; pulse 10·t_max, 1.24 s at 15 kt).
- No layer for: ruined chunks; chunks loaded after detonation; chunks near Sable craft without loaded neighbors, checked
  before work and before write (`waitsNeighbours`; `flashLayerWaitsNeighboursAtCraft`,
  `flashLayerRechecksNeighboursBeforeWrite`); new chunks over `PLANS_CAP` (`shotBytes`) or under heap pressure. Layers
  over `TASK_AGE_LIMIT` are abandoned; a layer applied where a plan exists evicts the snapshot.
- Layer fire has no ticks until ruins (keeps the pre-flash plan valid); ruins schedule it (30–39 ticks). Only fire the
  wave keeps counts; ruins return extinguished counted fire and add kept wave-blown fire.
- `FLASH_LAYER` mark (saved, cleared by ruins): ruins without a layer plan (after `RUINS_IDLE`, restart) read chunk fire
  as air, memory and disk alike (`DiskShots.Read.flashLayer`, `RuinPlan.unfire`; `diskPlanMatchesMemoryPlan`), remove
  layer fire per `ColumnScar.Budget.layer` and add their own (`ruinsOverFlashWithoutShots`). Mark without an active or
  past detonation: fire ticks start, mark cleared (`FlashScorch.forgotten`, `burnOut`).
- Ruins use the pre-flash world (`RuinPlan.unflash`: fire → air, old states, `copyStates`, `rescanCopy`: layer-plan
  heights ignore fire and would keep a burning roof); fingerprints compare the live chunk; `ChunkShot.relive`,
  `RuinContext.beforeFlash`, `RuinPlan.current`. `apply` keeps layer fire only where ruins have own fire, so the
  post-wave world equals ruins alone (`nuke_flash_scorch`, `nuke_flash_unflash`). Debris excludes layer positions and is
  chosen before replacement (`ScarQueue.debris`); completing a 5×5 square forgets its layer (`RuinContext.applied`).

## Pitfalls
- Claims (`claims.md`): every world write of a detonation (layer, silhouettes, ruins, crater, trunks, LOD copies)
  follows `NuclearClaims` per detonation and chunk; a denied chunk's ruins are `RuinPlan.EMPTY`.
- `RuinSettle` settles the whole saved ruin zone after its wave (also `NuclearEvents.past`) without players or LODs; no
  settings. An operator's clear keeps each burst detonation as `NuclearEvents.Cleared` (saved, read only by ruin code:
  chunk load, settlement, flash mark, claims, crater; never late exposure, fallout or the air) and settles it to the
  wave's reach at the clear (`ScarQueue.reached`; `nuke_clear_settle`, `_restart`), lighting fires as without the
  clear (`Cleared.fires`: live at the clear; a no-fire budget quenches the flash layer's fire in reached chunks). The
  fronts stop at the clear (`BlastFront.stopFronts`); hits they already queued on bodies and craft are still worked
  under the budget (`nuke_clear_hits`). A pass starts only after its wave crossed the whole zone, so a clear never shortens a started pass's layout (cursor
  stays valid). Tests and the sandbox reset with `NuclearStrikes.resetForTest`, else a cleanup clear ruins later
  platforms (or a reused detonation number shares a `Cleared` entry).
  - Only final-block disk chunks (`DiskStatus.blocksFinal`; skip absent/PARTIAL; old FINAL/retrogen ones may need
    vanilla's async upgrade generation). Load via `AreaLoader` with non-ticking level-33 tickets, reuse `ScarQueue`, let
    vanilla save; every plan, even empty, saves `CHUNK_SCAR`; no direct region edits.
  - Layout off-thread in circular order (1/16-block keys, as far LOD rings), consumed by a durable index; never row by
    row (north-south seam, near chunks late). `radial` names the cursor format; an older cursor restarts at zero keeping
    pending positions; never overwrite a pending entry/ticket on revisit.
  - Ready entries load in `SETTLE_ORDER` (8×8 tiles, rows inside) so held loads share light neighbours: 7.9 vs 8.7
    decodes per load in ready order (`RuinSettleOrderTest`). Keeping settled chunks 100 ticks longer (1.4–2.5) cost
    `ChunkMap.processUnloads` ~3 ms a tick, collapsed the window and halved progress: not kept.
  - Window starts at 8, grows a quarter per second with spare lane time and external MSPT (mod lanes excluded) under `50
    − work budget − 5` ms, shrinks a quarter under pressure; no fixed ticket ceiling. Each non-memory admission also
    waits `ChunkLoadPace`. Plan memory limits roots (two uncompressed snapshots, ≥ 1 MiB, per root; held work drains
    when it falls). ≤ 128 reads, 2048 unconfirmed positions. Entries are filed by what they wait for (held/reading, load
    slot, read) and only movable ones visited (visiting all 2048 per tick: window 5–16, server 40–47 % idle,
    `nuke_settle_visits`).
  - Runs on the common nuclear clock after player ruins, preparation and fallout. Blocked while any dimension prepares a
    strike in flight (`NuclearPrep.preparing`), never by a detonation's own zone behind the wave (that stops it for the
    10-minute hold: `settlementRunsBesideZoneBehindTheWave`). Heap pressure and retained ruin data plus live-worker
    buffers at half `PLANS_CAP` limit admission (the rest is for player windows). Durable marks
    (`RuinContext.durableBytes`, ~1.8 KB a chunk) are left to the heap guard and kept old blocks to `KEPT_CAP`; both are
    excluded from `PLANS_CAP` checks (`NuclearWorld.workingRuinBytes`), else a whole-map pass stops for good and starves
    later preparation (`durableMarksLeaveSettlementRoom`, `nuke_settle_kept`). Count live pool threads, not cores (idle
    threads expire after 30 s; a 46-thread estimate alone exceeds 256 MiB and stops a 48-core server forever).
  - Under 64 MiB headroom evict cold re-readable snapshots and their fractures (LRU, ≤ 64 MiB per context and pass,
    every context; active and awaiting windows protected), keeping changed-block deltas and pre-wave shadow heights:
    they rebuild the original world from ruined disk chunks (`nuke_settle_cache`); else the frontier fills the cache and
    admission stays at zero. Editor maps prime four missing-heightmap snapshots per request (dropping partial batches
    livelocks: `nuke_settle_window`). Preparation gating is separate from headroom: a launch must not evict a healthy
    cache. An idle context is evicted normally; a long pass resumes. Held and reading entries advance before the trim,
    which visits ≤ `TRIM_VISITS` (1024) snapshots a tick across contexts in rotation (visiting every detonation's
    snapshots takes the lane each tick and held chunks outstay the hold limit).
  - An applied chunk keeps only its old blocks (`RuinPlan.oldBlocks`, ~0.9 of a dense-city plan's bytes) for neighbors'
    windows until every chunk of its 5×5 square stands or is one settlement will not visit again
    (`RuinContext.finished`; `never`: out of the ruin radius, or `RuinContext.settledBefore`: behind the durable cursor
    and not pending, region absent, or past a clear's reach). Header-skipped chunks call `neverPlanned`: neighbors only,
    not recorded in `stood` (one entry per confirmed position of a whole-map pass), none while the chunk has a window or
    plan in progress (the zone behind the wave may be planning an unfinished chunk). A chunk planned later anyway (region
    created during the pass, unfinished chunk completed by a player) reads ruined neighbors as their original world, as
    after a restart. Kept blocks form a band ~3× the ring's circumference that grows with radius and frees only with
    progress (1000 kt dense city resumed at radius 63 chunks: 1100–1360 chunks, ~180 KB each), so they are not working
    memory: counted against admission they shrink the window to 1 and stop the pass for good. `NuclearWorld.trimKept`
    holds them ≤ `KEPT_CAP` (256 MiB, half `PLANS_CAP` like settlement's room) per level every tick, oldest first,
    finished detonations before live ones, with their pre-flash plans (a later neighbor then reads the ruined chunk as
    its original world, as after a restart). Holes in `stood` (empty plans, absent chunks, restart ring, zone edge)
    otherwise pin neighbors' blocks forever (`nuke_settle_empty`, `nuke_settle_resume`).
  - Overlapping zones load each chunk once per pass. Holding a loaded chunk until every detonation's ruins stand, so
    later passes confirm it from disk, made holds ~4× longer in a memory-bound window: four 1000 kt zones over one map
    ran the first pass at 9 instead of 22 loads/s, about twice the total time for a quarter of the loads; not held.
  - The report line gives memory room, kept old blocks against the cap (here, dropped early), snapshots, working memory
    by holder (`NuclearWorld.workingReport`: preparation, dust surveys, the three largest detonations with windows and
    tasks) and how often admission waited for memory, heap or a strike's preparation: a stall names its limit.
  - A held chunk waiting for neighbors takes `ScarQueue.holdForTile` within `tileHoldsLeft`; a job born under another
    scar's ticket has `mayHold=false` (`nuke_settle_neighbours`: finishes without timeout, incl. a Create plan needing
    radius 2).
  - `RuinProgress` saves cursor and unconfirmed positions; confirm a chunk only after an async storage read sees its
    scar (reads observe pending saves); a restart retries them even behind the cursor. Shutdown releases settlement
    tickets before `StopDrain`; storage reads return only detached headers.
  - Regressions `nuke_settle_disk`, `_restart`, `_budget`, `_visits`, `_load`, `_many`, `_kept`, `_overlap`,
    `_resume`, `_windows`, `_jammed`; `RuinSettleTest` (order, cursor restore/migration, admission growth/backoff).
    Benches (log `SETTLESCALE`, run alone, dedicated-server tick loop `gametest/RealTicks`): `nuke_settle_scale`,
    `_dense`, `_scale4`, `_resume_dense`, `_series` (47 bursts over held bot areas after one 3 kt zone; log
    `SETTLESERIES`); measure dense city (`_dense`, `_resume_dense`: towers 40–240 blocks), where plans are largest.
  - Progress per detonation (`NuclearWorld.settling`: state, settled of `RuinProgress.Pass.total`) feeds `/incoming
    status` and the clear report; completion posts `NuclearRuinsSettledEvent`.
- `LateExposure`: `PulseJob`/`BlastFront` see only loaded entities, so on `EntityJoinLevelEvent` a mob or player loaded
  from disk is queued for what it missed: `NuclearWarhead.expose` with `late` (burns, prompt dose, sickness via
  `RadiationTicker.addDose(…, at)`; no flash panic or clothes fire) and `BlastBody.late` (injury, no throw). `NUKE_SEEN`
  (`NukeSeen`: per-detonation pulse and wave numbers, since a later pulse may precede an earlier queued one; `born`;
  fallout account time); pulse, front and late queue all check and set it, first wins. The join event only measures
  distances; past reaches, body sorting and each body's detonations run one per `LateExposure.work` unit. `MobFallout`:
  `fallout.md`. An unfinished crater keeps digging after `NuclearEvents.prune` (restored from `past`). Detonations below
  `NuclearEvents.lateFrom` stay untouched. Estimate: a late body reads the world as loaded (ruins may have replaced its
  shelter). `LateExposureGameTests`, `LateExposureOrderGameTests`.
- Burial: ruins bypass `setBlock`, so vanilla sees burial only via suffocation. Snapshot living entities not inside
  blocks before replacement (`BlastBody.free`), test bounds after (`ScarQueue.buried`), injure through `BlastFront.bury`
  (crush injury to the buried mob or player; vanilla suffocation follows) under the budget; only with
  `Terrain.readyAround` (`getBlockCollisions` on a loading chunk waits).
- Ruins precede the front by a tick, hits come after the impulse when glass is gone: before `apply`, bodies within chunk
  + 5 blocks remember window ahead and wall behind (`BlastFront.remember` → `BlastBody.Before`); displacement is
  measured at front arrival (`Hit` snapshots in `advance`), not hit time; walls on a thrown path use the current world.
- Direct section writes skip `onRemove`, POI, Sable and block events. Near craft (`compat/SableTerrain`) `RuinPlan`
  calls `SableCommonEvents.handleBlockChange` per position. Block entities and POIs change via `ColumnScar.replace`,
  which first registers POIs missing from world data (WorldEdit/schematic cities; else PoiSection "never registered":
  `poiInRuinsStayConsistent`). Write in place with `setBlockState` (the light thread reads sections); never
  `PalettedContainer.read` into live sections (reuses its array) or edit `copy()` (resize handler points to the old
  container: `RuinPlan.copyOf`). Never store whole sections: blackout darkens lamps in the palette
  (`ChunkLights.applyInPlace`) and a copy would relight them; only plan positions are written.
- `RuinPlan.write` runs as `RuinPlan.Write` phases ≤ 600 bytecode bytes (`RuinWriteShapeTest`): one method compiles to
  100–135 kB and recompiles at each new branch at the front (1 Mt: 3.85 CPU-s of C2 in 4 s, stealing client cores). New
  steps get their own phase.
- Slow nuclear ticks (> 50 ms) log a breakdown (waiting-job checks run to the tick deadline and count:
  `WorkClock.overdue`, `spent`); `INCOMING_JFR=profile` switches the JFR ring to profile settings.
- `ChunkMap.getPlayers(pos, false)` excludes players whose chunk is still queued (where `ChunkSendGate` holds it):
  "player sees chunk" is `getChunkTrackingView().contains` (`ScarQueue.watched`), else teleport chunks get ruins late.
- Memory estimates: preparation sums retained preparation/context estimates over dimensions, worker buffers once
  (`NuclearPrep.memory`); disk reads check shared headroom per reservation; near snapshots leave room for their 5×5
  window; front copies count others' copies, not their own. Cancelled preparations keep disk/front-copy reservations
  until completion; results release at collection or invalidation; `RetainedPlans` follows put/remove/clear. Not a heap
  bound: solver results, layout metadata, world chunks and network ownership need accounting before raising yields.
  FarLods tags results by cancellation generation (late ones release slots, never publish).
- `RuinWorkers` lifetime: config resizes the same executor, never an old pool beside a new; cancellation removes queued
  tasks and clears their callable at once; a running task counts until its run exits (not `Future.isDone`); promotion
  terminates the removed future; executors held by I/O callbacks keep their accounting. `RuinInbox` drops cancelled
  results but keeps them charged until done and holds no world/preparation owner. `RuinWorkersTest`, `RuinInboxTest`,
  `nuke_lifecycle_*`.
- Never key a zone-sized `java.util` hash map by `ChunkPos.asLong` (`x ^ z`: bins treeify, 250 kt settlement spent 54 %
  of allocation there); use fastutil `Long2*` or `RuinContext.key` (`RuinContextKeyTest`).
- Acceptance (Artem, 05.11): destruction reaches every player in the zone with the wave. Ruins in view (any player's
  `ChunkTrackingView`) lag the front p99 ≤ 1 s, max ≤ 2 s; tick p95 ≤ 50 ms in the wave; preparation ≤ 60 s with
  progress shown; heap ≤ 8 GB at 1 Mt; no save holds the world > 1 s. Late arrivals see ruins at once, never intact. One
  1 Mt detonation at a time guaranteed, salvos best-effort; the far zone settles on disk, only near-player state must be
  exact at the wave.
- Measure ruin cost on dense city chunks, never natural terrain; a map's pre-generated area is not the whole map
  (Artem, 04.11).

## Surface samples for dust
- `MaterialSurveys` refresh four surface columns per ready chunk and pin a copy-on-write snapshot at birth; ready
  observations supersede disk votes; `DiskShots` extracts the same columns, and reads entering `RuinContext.putDisk`
  feed open surveys. Beyond the heavy window one representative chunk per fine/coarse cell, reads ordered by cell
  deadline off-thread; restarted surveys skip expired requests; a completed read enters this tick's inbox fence before
  the next I/O window. A strike called off before burst forgets its birth (`NuclearEvents.cancel`,
  `NuclearCancelledMaterialTest`); a survey whose strike is gone closes.
- Each preparation has a 64-read window; while surveys want reads, each preparation admits 32 and surveys share 32
  across dimensions. Reads reserve 96 KiB until collection or cancellation, inside the 512 MiB estimate. Survey work
  runs in the nuclear `WorkClock` (0.5 ms server-wide); reduction, packing and packets on a worker. The coast fixture
  records coverage, sea classes and post-burst reads.
