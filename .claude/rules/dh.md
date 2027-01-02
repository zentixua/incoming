---
paths:
  - "mod/src/main/java/ua/zentix/incoming/compat/Dh*.java"
  - "mod/src/main/java/ua/zentix/incoming/client/map/**"
  - "mod/effects/src/scene/java/ua/zentix/scene/view/DhDepth*.java"
  - "mod/src/main/java/ua/zentix/incoming/nuclear/world/FarLods.java"
  - "mod/src/main/java/ua/zentix/incoming/nuclear/world/FarZone.java"
  - "mod/src/main/java/ua/zentix/incoming/nuclear/world/FrontLods.java"
  - "mod/src/main/java/ua/zentix/incoming/nuclear/world/FrontSchedule.java"
  - "mod/src/main/java/ua/zentix/incoming/client/ServerCacheKey.java"
  - "mod/src/main/java/ua/zentix/incoming/grid/BlackoutWorld.java"
  - "mod/src/main/java/ua/zentix/incoming/grid/ChunkLights.java"
---

# Distant Horizons and LOD Server Support

Voxy reader, depth, `VoxyLods` delivery and LSS's server store: `voxy.md`.

## Distant terrain (`client/map/TerrainTiles`)
- One distant layer: first working of LSS (`LssTerrain`, while `LSSApi.isServerEnabled()`), Voxy (`VoxyTerrain`), DH
  (`DistantHorizonsTerrain`), else client chunks (`pickFar`, `stack`, test `farSourceOrderForEachPack`). LSS serves no
  single-player world (only LAN-open via `IntegratedServerLanHook`, or `lss.test.integratedServer`): single-player uses Voxy. Summary: `TerrainTiles.stats()`.
- LSS (MIT, soft dep `lss`): subscribe `LSSApi.registerColumnConsumer` in `FMLClientSetupEvent`; any subscriber makes
  LSS download even without Voxy. Columns are summarized on `LSS-ColumnProcessor` (`LssColumns.summarize`, canopy down
  to ground via `DustTop.canopy`; old columns lack it until `/lss clearcache`). No exception may escape: LSS would
  resend to everyone. A far chunk a strike changed is not on the server's disk, so LSS sends it whole: our own copy for Voxy goes into its
  columns too (`TerrainTiles.farChanged`, `LssColumns.changed`: the copy leaves out the sections under the lowest changed one), else the map shows a city
  over the ruins, cut along chunks. A client without Voxy gets no copies: its map waits for the ruins on disk.
- LSS sends only changes on reentry, so columns persist (`incoming/lss-terrain/<server>/world-<seed hash>/<dim>.bin`,
  every 2 min, on exit; closing the game waits for it, `GameShuttingDownEvent`); file gone but LSS marks kept: empty until `/lss clearcache`. Seed hash
  (`BiomeManager.biomeZoomSeed`, AT) keeps another world at the same address from showing old terrain. Full chunks ≤
  `FULL_LIMIT`, far ones coarse (level-2 columns), total ≤ `TOTAL_LIMIT` (evicted ones are not resent). `peek` reads
  columns from memory, so `height`, `waterDepth`, `wet` know all the server sent.
- `client/ServerCacheKey`: `ServerAddress.parseString`, lowercase (`Locale.ROOT`), 25565 omitted, else `_port`, no DNS;
  IPv6 bracketed and `URLEncoder`-encoded (':' → '_' merged servers). Folder chosen on the file thread, new first.
  Legacy candidates: parsed address (no port, then 25565, IPv6 also unbracketed), exact before case variants,
  case-insensitive; last the old `UNSAFE` formula over the typed address (IDNs as underscores). Keep writing the legacy
  folder (a split would hide other dimensions); listing errors abort, never start empty; never move/delete user files;
  log the folder.
- DH only via `DhApi.Delayed.terrainRepo`, in DH's I/O pool below LOD loading (entry/travel: cloud 30+ s, host 0.3–1 s
  first tile; then tens of ms). Every column read loads a full 64×64 section (no coarse data in 3.3.3), so a level L
  tile costs (2^L)²: read once, build large tiles from small. First-row shading uses the north tile if in memory, never
  a neighbour read. Never on the game thread (hangs); two threads while the map is hidden (for the tiles under a resting sight `threadCount` beside them), DH's `threadCount` while
  shown with no preloading (one shared queue: two threads made a 400-tile view take minutes). Preload near the player
  while closed (`TerrainTiles.tick`); update on DH events, no timer; the map never waits. Memory: two widest views plus
  a reserve (`capacity`). Events `DhApiAfterDhInitEvent`, `DhApiLevelLoadEvent`/`…Unload`; API 7 only, else off;
  optional `distanthorizons` (`dh_version_range`).

## Distant world changes (`compat/DhUpdates`, `nuclear/world/FarLods`)
- DH builds out-of-world LODs from region files (lit lamps), so we offer disk-chunk copies with grid-correct lamps and
  plan ruins within `FarLods.FAR_CHUNKS` of a player (`DhUpdates.offer`; the world stays untouched). The same path feeds
  Voxy (`voxy.md`). DH lights LODs from block luminance (`DhLightingEngine`); `DhApiChunkProcessingEvent` substitution
  does not change it.
- Traces beyond the heavy zone (turf, plants, scorch, biomes): `FarLods.scorch` feeds the ring as the wave arrives (`FEED_PER_TICK`); one read for copy and snapshot
  (`DiskShots.readScorch`); snapshot on the server thread (`SHOTS_PER_TICK`, `SHOT_NANOS`; a throw means no copy, not a
  crash); plan and copy at `RuinWorkers.Priority.FAR`. An outage's lamps wait in the same order and a chunk is read once for both: as a queue of their own (416 k after 20 kt) they took every
  read. Lighting after the wave and heavy-zone chunks without a plan include the trace or erase it. An earlier trace absent from disk is not repeated.
- **What a player looks at and sees over the hills goes first** (`FarOrder`, squares of 8×8 chunks: in sight, hidden by land, aside; then the nearest). The height of a square comes from the first of its
  chunks read, the near horizon from loaded heightmaps; both only order. `FarPace`: 8 chunks a tick as ever, up to 20 for land in sight while the disk has read all that was begun and the pool
  takes it. `FarReads` hands the disk two reads at a time, so a player's own chunk waits behind two of ours, not a tick's worth. 20 kt from 4.3 km: 90 % of the
  land in sight in 67 s (bench `far_first`), all 400 k in some 40 min. Only players with a far picture count (`DhUpdates.shows`): bots ask for nothing.
- Heavy-zone chunk without final blocks on disk (`DiskStatus.State.PARTIAL`, absent, a 1.17 chunk): `FarZone` loads it
  where the server has DH (`DhUpdates.horizons`; a player's Voxy has only what it was sent), 5×5 squares, load-only non-ticking ticket (≤ 2 generating, ≤ 4 total, 2400-tick timeout); ruins go via
  loading and a mark; setting `nuclear.far_zone`.
- Per tick: `FarLods.VISITS`, `DhUpdates.SCAN`. Ruins queue ahead of all else (which keeps a quarter of visits and places); same-chunk
  requests merge kinds. Changed loaded chunks:
  `DhUpdates.mark`, ≤ once per 2 s per chunk, ≤ 20/tick (an overflowing DH queue drops far ones).
- A loaded mark survives backpressure and unloading: `Terrain.inMemory` if still held, else ≤ 4 `FarLods.savedCopy`
  reads via `DiskShots` (pending saves visible; non-final data dropped; I/O failure retries). A later `mark` invalidates
  older reads, even completed held ones, which stay counted until done. GameTests `voxy_saved_update`,
  `voxy_saved_revision` (only the newer save arrives).

## Heavy-zone LODs with the front (`nuclear/world/FrontLods`)
- During ICBM flight disk plans (`NuclearPrep` phase 2) build 5 psi ruin copies (`FarLods.build`) and lamp spots after
  all plans, same 512 MB, nearest first (farthest evicted), out-of-world chunks within `FAR_CHUNKS`.
- Sent `DhUpdates.LEAD` (27) ticks before the front reaches their DH 4×4-chunk section centre, whole section at once (DH
  writes 64×64 one second after its last write; `FrontSchedule`); lamps darken at the front (`ChunkLights.darken`). LEAD
  = DH 3.3.3's minimum delay (`DhQueue`: 250 ms queue, 1 s to section write, 100 ms writer pause), plus queue work, ≤ 1
  s writer wait, ≤ 250 ms per coarse level. 2 kt: all sent on the detonation tick.
- `sendHeld` bypasses `PER_TICK` within half DH's smallest queue (`DhQueue.window`, 500 per thread); a copy leaves on
  `DhApiChunkModifiedEvent` or after 5 s. Skip chunks sent under `RESEND` ago or pending: DH rejects a queued chunk
  (`applyChunkUpdate`) and loses the copy.
- Loaded chunks drop the copy; chunks without one (no room, front first, missile/bomb, `nuke now`, outside 5 psi) use
  `FarLods`, which waits for a plan as long as one is to come (`NuclearPrep.expects`). `FrontLods.claim`: ruins are the copy's; district light too while held, and after sending if it had no
  lamps or darkness is unchanged; else re-request before the front, lighting path after.
- Completion owns a candidate index and `RuinInbox` generation: clear/cancel invalidates; a late old read never replaces
  a newer copy. Invalidated reads stay counted until done (never zero on clear); callbacks hold no whole preparations.
- Logs "heavy zone LODs held for the wave front", "at the wave front" (offset, count written, ms); GameTest
  `heavyZoneLodsGoWithTheFront`.

## DH pitfalls
- DH 3.3.3 never removes per-world generators (`WorldGeneratorInjector`), leaking every world of a session (`leak`: 1.3
  → 2.1 → 2.4 GB): `compat/DhChunks.onServerStopped` clears it via the API jar (no mixin); `ThreadWorldGenParams` keeps
  one previous world until the next generates.
- Depth (`scene/view/DhDepth`, a `LodDepth` source): without a shader pack DH 3.3 uses reverse depth (`REVERSE_Z`,
  `setClipPlanes(far, near, true)`, texture 0.5..1, clear 0). No `IDhApiFramebuffer` override (Iris drops it without a
  pack): read DH's matrix as is; `irisPlanes` only for a pack's forward depth (`DhDepthTest`). Readout: log "Distant
  Horizons depth for the effects layer", `SCENARIO … depth:` with LOD share (little in the cloud). NaN, infinite or
  behind-eye distance means sky (`scene_depth`, `pallScene`).
