---
paths:
  - "mod/src/main/java/ua/zentix/incoming/{strike,entity,guidance,target,work,warhead,nuclear,grid,util,compat,mixin,command,claim}/**"
  - "mod/src/main/java/ua/zentix/incoming/Incoming.java"
  - "mod/src/main/resources/META-INF/accesstransformer.cfg"
  - "mod/src/devtest/java/ua/zentix/incoming/gametest/{Arrival,ArrivalScope,AreaHandover,ChunkDelivery,Lifecycle,StopDrainScope}GameTests.java"
  - "mod/src/devtest/java/ua/zentix/incoming/gametest/Redstone*GameTests.java"
---

# Chunks, tickets and server tick

Never reading unloaded chunks from tick: AGENTS.md.

## Ground (`util/Terrain`, `util/TerrainSurvey`)
- `Terrain.estimate` returns height + source; the caller chooses `Allowed` (`CHUNK` in world, `FLIGHT` outside,
  `ORDER`, `RELIEF` for a flight path, `VIRTUAL_RELIEF` beyond ready chunks). `Terrain.height` is `CHUNK` only, for
  callers that already know readiness. A corridor is one synchronous `Terrain.relief` survey; never keep views or
  heights between measurements, even within a tick.
- `TerrainSurvey` (disk heightmaps, then generator): answers publish only at world-tick end, else a corridor's columns see
  different data and flight depends on disk speed. Requesters re-ask within `RENEW_TICKS`; unasked orders
  expire after `LEASE_TICKS`. It holds none of a chunk `inMemory`, so `relief` asks it first;
  `MAX_HELD` has room for a whole raid, or a chunk is made again at every use.
- Keep the heightmap sent to disk on `ChunkEvent.Unload` (else the chunk is unknown for a tick or two);
  cancel a chunk's orders on load/unload; keep only full or primed maps (a partial chunk's `getHeight` primes and writes
  an empty map). Pre-1.18 or wrong-length maps are unknown terrain; `below_zero_retrogen` alone is fine. A failure is
  `UNKNOWN` for `RETRY_TICKS`, no WARN per tick; an I/O error is not an absent chunk.
- Sea level is `Sea.of(level)` (base library; client: the server's word, resent for mid-session Flashback recordings); every height
  above sea starts there. `Air.SEA` only for level-free laws (`SeaLevelTest` counts its uses).
- World wind changes on game ticks (`Wind.DAY`), not the world's day (not physical, guide `not-physical.md`): a sleep or
  `/time` jump would swing smoke, plumes and fallout at once (`WindTest.windStaysOnGameTicks`).
- Long server `clip` stops at the first unready chunk (`Terrain.readyUntil`/`readyAlong`).

## Tickets (`strike/AreaLoader`, `strike/ArrivalTickets`)
- A region ticket ticks by level, not neighbour readiness: an edge beehive or trial spawner then reads a generating
  neighbour synchronously. `AreaLoader` places a load-only ticket at once and grows the region ticket over
  ready squares only. Rejected: capping loading chunks, waiting for the whole area, level-33 rings,
  lower priority: projectiles wait in vain.
- Tickets apply at once (`DistanceManager.runAllUpdates`), not `runDistanceManagerUpdates` (copies the chunk map per new
  holder).
- `ArrivalTickets` load below any area centre, run only while the dimension has area requests, and drop once players'
  own tickets hold the place or after `LIFESPAN`. Respawn: ticket at the respawn destination (not the death dimension)
  on death, leased by the dead player's tick; none for a bed on a Sable craft (`Craft.inPlotGrid`). A teleport of
  ≥ `JUMP` chunks gets an arrival ticket, else vanilla's revived unload tasks spin `processUnloads` to its deadline.
- Never change the block-entity ticking rule (Artem: the mod does not change the game or other mods globally). A chunk we load
  says `FULL` until vanilla's `getTickingChunk` (`AreaLoader.tickWhenSurrounded`), else a player's ticket ticks it beside unready ones. Waits by
  ticket: `SYNC WAIT` in a dev server's log. The
  one-pass ticker removal (`mixin/level/BlockEntityTickerRemovalMixin`, `work.md`) keeps the same ticks. Lithium
  sleeping block entities have a dummy ticker with null `getPos()`: code iterating `Level.blockEntityTickers` checks
  null.
- All worlds make chunks on one small pool in turn; levels order only within a world. While the server thread waits for a chunk, all others give
  way where we hold areas (`work/GiveWay`; `tools/portal.py`).
- Release: vanilla drains 200 unloads a tick and saves the excess above 2000 at once (hundreds of released areas:
  6.8 s/tick). `AreaLoader.release` holds ready areas with a non-ticking release ticket and releases area by area at
  tick end under both caps (unloading and `toDrop`): one cap alone is not enough. Release tickets have no timeout. An area waits there `SETTLE` ticks:
  a read of its last ticking tick leaves vanilla's `UNKNOWN` ticket, the chunks seem to stay, and the queue, misled, gave back a whole crater for one tick
  of half a second (`tickets_release`). It gives back freely only while few unload (`UNLOAD_FREE`): chunks leave by other ways too.
- World exit can hang on "Saving worlds". Do not change the vanilla loop (Artem's decision): `util/StopDrain` waits, up
  to its limit, only for busy holders captured from our area footprints.

## Chunk lifetime
- `ChunkEvent.Load` fires once per in-memory lifetime; a view-edge chunk drops below full and returns without events,
  and a returned ticket revives a pending-unload chunk without `Load`. In-memory check: `NuclearTickets.inMemory`.
  `Unload` fires for a full `LevelChunk`; an edge `ImposterProtoChunk` leaves silently (clean by
  `getVisibleChunkIfPresent == null`, as `BlackoutWorld` does). Chunk-keyed queues remove entries only on
  `ChunkEvent.Unload` (a view-edge drop below full is not an unload).
- Unticked fresh chunks keep block entities as pending data: change world blocks via `ColumnScar.replace`, which
  materializes them first (else "Tried to load a DUMMY block entity").
- Never kill entities while iterating `getAllEntities()`: snapshot.
- `PalettedContainer.maybeHas` is exact only for small palettes: use `util/Palettes.contains` (Lithium reports
  zero-count entries).

## Redstone
- Neighbour updates we cause run vanilla redstone synchronously and load unready chunks. Our signal sources change
  state without neighbour flags and hand every notice to `util/SignalEdge` (sent when its `REACH` is ready, else queued
  in a saved attachment). Fixtures needing an immediate notice load two chunks around
  (`GridGameTests.holdWide`).

## Light (`work/BlockLighting`)
- An INITIALIZE_LIGHT neighbour has live light without being FULL, and `ImposterProtoChunk.isUnsaved()` is always false,
  so vanilla never saves its changed light. `BlockLighting` saves changed wrapped neighbours itself, one per work unit,
  after its light fence (saving all eight cost 27.5 % of the server thread in a 500 kt settlement). Every save of ours outside vanilla's own
  asks `ChunkHolder.isReadyForSaving` first: ores of land generated beside it go into its sections on a worker, and a save meanwhile ends the server (`light_neighbour_busy`). Never promote the
  ring to FULL (recursively loads a dark city) or genuine ProtoChunks (they generate terrain outside the ruin plan).
- Legacy recovery, only where an earlier version left strikes or outages (`onWorld`), borrows a saved FULL ring-1 once (else removing a ghost peak kills valid light from an absent
  source); repair holds no tickets, never holds on enqueue. Both source and boundary checks are needed
  (`LateLightGameTests`, `light_late_*`). Sable plot chunks skip vanilla light leases.

## Diagnostics
- "Can't keep up … N ms behind" is lag since the last line, not one pause.
