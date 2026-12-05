---
paths:
  - "mod/src/main/java/ua/zentix/incoming/{strike,entity,guidance,target,work,warhead,nuclear,grid,util,compat,mixin,command}/**"
  - "mod/src/main/java/ua/zentix/incoming/Incoming.java"
  - "mod/src/main/resources/META-INF/accesstransformer.cfg"
  - "mod/src/devtest/java/ua/zentix/incoming/**"
---

# Chunks, tickets and server tick

## Ground and terrain (`util/Terrain`, `util/TerrainSurvey`)
- `Terrain.estimate` returns height + source (`CHUNK`/`CEILING`/`DISK`/`CLIENT_MAP`/`GENERATOR`/`SEA`/`UNKNOWN`); the
  caller picks allowed sources: `Allowed.CHUNK` in world, `FLIGHT` outside, `ORDER` for orders, `RELIEF` for a whole
  flight path, `VIRTUAL_RELIEF` beyond ready chunks (no Nether ceiling). `Terrain.height` gives `CHUNK` without
  selection to callers that know readiness (`LaunchSite`, `Warheads`, `nuclear/world`, ICBM site in `NuclearStrikes`).
- Corridors: `Terrain.relief` returns a `util.Relief.Survey` for one synchronous measurement (readiness/source once per
  chunk, each column read once; geometry and climb correction in `Corridor.highest`; `Terrain.choose` shared with
  single-column estimates). Never keep views or heights between measurements, even within a tick. `Craft.reliefSurvey`
  is built in the sensor refresh (every 4 ticks).
- `RELIEF` takes `DISK`/`GENERATOR` only from `TerrainSurvey` (non-persistent world attachment):
  - In-memory unready chunk (`Terrain.inMemory`) answers with its heightmap at once; else the first query returns null
    and requests chunk-file `Heightmaps` on the chunk I/O thread (`chunkScanner`, like `DiskStatus.scan`; sees unsaved
    data, writes queue before later reads). The same queue serves player chunks: ≤ `MAX_READS` (64) in flight, the rest
    queued (sensor queries before lookahead preorders, each FIFO by first ask; a repeat query promotes a waiting
    preorder). Live orders incl. generator ≤ 8192, preorders ≤ half; within the limit admission drops nothing, else
    neighbouring flights and disk speed would decide it. An order lives while asked: every repeat renews it, and one
    unasked for `LEASE_TICKS` (60 = 3 × `RENEW_TICKS`, the 20-tick preorder period) is dropped before its read or
    generation (sweep every `RENEW_TICKS`); without it the `cpu-raid` client scenario fills the queue to the 8192 cap
    and keeps generating 33 s after the last impact. Requesters must re-ask within `RENEW_TICKS` while they still need
    the chunk.
  - Answers publish only at world-tick end (`publish`): mid-tick answers make one corridor column see data its neighbour
    lacks, so flight depends on disk speed.
  - Absent/partial disk chunk: generator on one background thread (shared Minecraft pool, one order at a time), nodes
    every 8 blocks. Final blocks with unreadable maps (pre-1.18 or wrong length) are unknown terrain, not generator.
    `below_zero_retrogen` alone is fine (1.18 `ChunkHeightAndBiomeFix` already shifted heights; `TerrainSurvey.decode`
    reads when blocks are final and packing fits the world height). A disk read creates an empty 0-byte region file if
    absent, as vanilla does.
  - On `ChunkEvent.Unload` (before save) keep the heightmap sent to disk, else the chunk is unknown for a tick or two at
    run-varying times. Always keep `MOTION_BLOCKING`; ≤ 8192 maps per kind, LRU-evicted. Cancel all orders for a chunk
    on load/unload (late answers never replace new data). Keep only full `LevelChunk`/primed maps
    (`hasPrimedHeightmap`): a partial chunk's `getHeight` would prime and write an empty map.
  - Generator/read failure: `UNKNOWN` for 200 ticks then retry (queries never extend it), no WARN/new job per tick; an
    I/O error does not mean an absent chunk. Scenarios settle orders at tick end (`TerrainSurvey.settle` from
    `InstantChunks`).
- Sea level is `Terrain.sea(level)`: server reads the generator (flat −63, pack noise settings); client uses
  `S2C.SeaLevel` for its current level (login, dimension change, respawn, every `Terrain.SEA_RESEND` 600 ticks for
  mid-session Flashback recordings; 63 before, never another level's). A Flashback replay server sends none. Every
  height above sea starts there (`Air.sea`, wind profile, contrails, client water plane, haze, pall sun height, flame
  and re-entry glow, interceptor ceiling). `Air.SEA` (63) only for level-free laws (spec tables, `Ballistics.Drag`,
  tests): a flat world's offset changes density 1.2 %; `SeaLevelTest` counts its uses.
- World wind (`util/Wind`) changes every `Wind.DAY` = 24 000 game ticks, not on the world's day (72 winds per 24-h day,
  not physical, guide `not-physical.md`): a sleep or `/time` jump would swing smoke, plumes, drift and fallout at once
  (`WindTest.windStaysOnGameTicks`).
- Long server `Level.clip` (aim to 1024 blocks, projectile nose, thermal shadow) only up to the first unready chunk:
  `Terrain.readyUntil`/`readyAlong`.

## Tickets and areas (`AreaLoader`, `ArrivalTickets`)
- `addRegionTicket` enables ticking by level, not neighbour readiness: an edge beehive/trial spawner then reads a
  generating neighbour synchronously (`UNKNOWN` level 33, `managedBlock`) behind the generation queue, 2–12 s stall.
  `AreaLoader` places a load-only ticket (`DistanceManager.addTicket`, value = the area, unique per area) at `33 − d` at
  once and grows the region ticket over ready squares (`targetAreasTickOnlyNextToReadyChunks`). Generation runs by
  ticket level, lower first; levels > 33 start none. Rejected on rig: capping loading chunks, waiting for the whole
  area, level-33 rings (miss projectile deadlines), lower priority (level-32 nuclear site unready after a 90 s ICBM
  flight beside level-29 salvo areas). Sync loads share the queue (a mid-salvo joiner waits 0.55–0.8 s).
- `AreaLoader` applies tickets at once (`apply` → `DistanceManager.runAllUpdates`), not `runDistanceManagerUpdates`
  (copies the chunk map per new holder; dozens of areas per tick), so ticking never depends on others' recalculation.
- `ArrivalTickets` (load level 26, below any area centre: Lancet 27; 28 would wait a whole Lancet salvo), non-ticking,
  run only while the dimension has active non-arrival area requests; arrival tickets and queued releases are not
  competing work; releasing the last area removes live and queued arrival tickets; idle players allocate nothing
  (`ArrivalScopeGameTests`). Removed once players' `PLAYER` tickets hold the radius-5 square (`DistanceManager.tickets`,
  AT read-only) or after 200 ticks (`arrivalLoadsBefore{Salvo,Loiter}Areas`, `arrivalReleasedWhenPlayersHoldPlace`).
  - Respawn (`PlayerList.respawn` reads bed/anchor synchronously): ticket at the respawn place on `LivingDeathEvent`
    (`LOWEST`), 100-tick lease renewed by the dead player's tick (also when work starts after death), removed on
    respawn/logout/live tick/expiry, moved in `PlayerEvent.Clone` (`respawnTicketWaitsForRespawn`,
    `respawnTicketLeaseExpires`, `respawnEventsMoveTicket`). Check the respawn destination, not the death dimension. A
    Sable-craft bed is a plot-grid point: no ticket (`SubLevels.inPlotGrid`, `respawnOnCraftNoTicket`).
  - Jumps: a teleport's synchronous ring (≤ 11 chunks, dropped next tick) falls back to loading while player tickets
    queue behind area generation; its revived holders' unload tasks reenqueue while `getGenerationRefCount() > 0`, so
    `processUnloads` spins to the deadline (50 ms/tick for up to a minute). A move ≥ `JUMP` chunks without player
    tickets installs an arrival ticket before the second `purgeStaleTickets` (`teleportRingStaysLoaded`, control
    `teleportRingDropsWithoutArrival`). Portal search is uncovered; the rig teleports into a ready sim-radius + 2
    square.
- Never change the block-entity ticking rule (Artem: the mod does not change the game or other mods globally): a mixin
  ticking only with a ready `getTickingChunk` would delay every pack block entity. Our load ticket never ticks by
  itself; under another ticking count it behaves like vanilla player-ticket edges, worse only if simulation distance
  exceeds view distance (rig stall ≤ 13 s near a trial spawner, a player stepping past the ready square, is vanilla).
  The one-pass ticker removal (`mixin/level/BlockEntityTickerRemovalMixin`, `work.md`) keeps the same ticks, only
  compacting MC-117075's per-element removal. Lithium sleeping block entities have a dummy ticker with null `getPos()`:
  code iterating `Level.blockEntityTickers` checks null. `@Shadow` only members declared by the target class (no refMap,
  Mojang names); outer reference `this$0`.
- Release: vanilla `processUnloads` drains 200 `toDrop`/tick without spare time and, above 2000, saves the excess the
  same tick (hundreds of released areas cost 6.8 s/tick). `AreaLoader.release` removes area tickets at once, holds a
  ready area with a same-level non-ticking release ticket, and a world-tick-end queue releases area by area while
  unloading (`toDrop` + `pendingUnloads`, AT read-only, minus holders with `getGenerationRefCount() > 0`) plus the
  area's square ≤ 2000, then at vanilla's busy rate 200/tick while unloading < 2200 and `toDrop` < 2000,
  `runDistanceManagerUpdates` after each. Both caps are needed: room-only leaves ~25 000 chunks loaded after 60 salvos
  (TPS 13–15); `toDrop`-only gives ~2000 simultaneous saves. Release tickets have no timeout (vanilla purges all at
  once, none under `/tick freeze`). Still-loading areas and all at shutdown (`releaseAll`) release at once. Tests:
  `releasedAreasUnloadInTurn`, `releasedAreasUnloadWithoutFreeTime` (`/tick sprint`),
  `salvoLeavesNoTicketsOnBusyServer`.
- World exit can hang on "Saving worlds": shutdown drains unloads without limit while a holder retained by generation
  reenqueues and generation needs server-thread tasks unreachable until it returns. Do not change the vanilla loop
  (Artem's decision): `util/StopDrain` (`ServerStoppingEvent`, `LOWEST`, after `StrikeWorld.releaseAreas`) waits only
  for busy holders captured from our area footprints (`AreaLoader` captures before ticket removal; ready areas moved to
  release tickets skip the scan, `AreaLoaderReleaseTest`); worlds without such holders are not polled
  (`unrelatedGenerationIsNotDrained`). Limit 30 s server-wide (INFO every 5 s, WARN at limit;
  `stopReleasesAreasBeforeDrain`, `stopDrainLetsVanillaUnloadFinish`). Stopping also removes ruin work/tickets and stops
  `RuinWorkers` (`stopMidZoneLeavesNoWork`). Still hanging: capture `jstack`.

## Chunk lifetime
- `ChunkEvent.Load` fires once per in-memory lifetime; a view-edge chunk drops below full (`getChunkNow` null) and
  returns without events. Queues remove only on `ChunkEvent.Unload`; in-memory check is `NuclearTickets.inMemory`
  (`getVisibleChunkIfPresent` or `pendingUnloads` holder + `getChunkIfPresentUnchecked(FULL)`): a returned ticket
  revives a pending-unload chunk without `Load` (`chunkRevivedFromPendingUnloadStillScarred`). `Unload` fires only for
  full `LevelChunk`; an edge `ImposterProtoChunk` leaves silently: clean by `getVisibleChunkIfPresent(c) == null`
  (`BlackoutWorld`, once a second). All loaded chunks: `chunkMap.getChunks()` (AT).
- Unticked fresh chunks keep block entities as pending data (`pendingBlockEntities`): `removeBlockEntity` misses it and
  vanilla logs "Tried to load a DUMMY block entity". Change world blocks via `ColumnScar.replace`, which materializes
  through `level.getBlockEntity` first.
- Never kill entities while iterating `level.getAllEntities()`; snapshot with `getEntitiesOfClass`.
- `PalettedContainer.maybeHas` is exact only for small palettes (global > 256 states always true; small keeps old
  states): use `util/Palettes.contains` (palette then `count`, counting only `n > 0`, since Lithium reports zero-block
  entries).

## Redstone
- Neighbour updates we cause run vanilla redstone synchronously (dust 15 blocks, a piston 13 further), loading unready
  chunks. Our signal sources change state without neighbour flags and hand every notice to `util/SignalEdge`: sent at
  once when all chunks within `SignalEdge.REACH` (32) are ready, else queued per position in a saved world attachment (a
  removal turns a waiting change into a recheck) and sent from the level tick (`RedstoneReviewGameTests`,
  `RedstoneRoundTwoReviewGameTests`, `RedstoneQueueReviewGameTests`). Fixtures needing an immediate notice load two
  chunks around (`GridGameTests.holdWide`).

## Light (`work/BlockLighting`)
- An INITIALIZE_LIGHT neighbour can have live light without being FULL; `ImposterProtoChunk.isUnsaved()` is always
  false, so `ChunkMap.save` skips it and reload restores old spill. `BlockLighting` keeps the FULL edited root through
  its light fence and saves changed wrapped neighbours via vanilla ChunkMap (one per work unit, narrow AT); the fence
  passes `ChunkMap.mainThreadExecutor` (AT) after the light engine's dirty marks, so `isUnsaved` is current. Saving all
  eight cost 27.5 % of the server thread in a 500 kt settlement on a 1088-high world (JFR); `light_late_*` hold it;
  `BlockLighting.measurements` counts saved/clean neighbours. Never promote the ring to FULL (it recursively loads a
  dark city: 49 batches / 80 promotions for one root) or genuine ProtoChunks (they generate terrain outside the ruin
  plan, `nuke_zone_edge`; they save dirty light normally).
- Legacy recovery borrows wrapped saved FULL ring-1 once (giving ring-2 as context; borrowed loads do not recurse), else
  removing a ghost peak could kill valid light from an unavailable source. Pending repair: ≤ 128 coordinates per world,
  no tickets or references, one at a time, only if `getChunkNow` still returns it, nearest players first; ≤ 9 FULL
  leases. Never hold on enqueue (`light_repair_moving`, 200 chunks). Mark every scanned FULL chunk after its fence with
  a saved attachment; fresh generation records current lighting and fixed edits keep it, but old arrays cannot be
  certified (`light_late_fixed_scar` keeps 2,363 old-lit cells before recovery). Both source and boundary checks are
  needed: boundary-only leaves 2,620 cells in legacy fixtures and 4,020 with an outside source. One cumulative INFO line
  per world drain. Sable plot chunks skip vanilla light leases (`SubLevels.inPlotGrid`; else `arrival_respawn_craft`
  never readies).

## Diagnostics
- "Can't keep up … N ms behind" is cumulative lag since the previous line (≤ once per 15 s), not one pause. Disk chunk
  parsing and FULL promotion run on the server thread: a dense-city teleport takes seconds without the mod too.
