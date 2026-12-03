---
paths:
  - "mod/src/main/java/ua/zentix/incoming/compat/Dh*.java"
  - "mod/src/main/java/ua/zentix/incoming/client/map/**"
  - "mod/src/main/java/ua/zentix/incoming/client/render/DhDepth*.java"
  - "mod/src/main/java/ua/zentix/incoming/nuclear/world/FarLods.java"
  - "mod/src/main/java/ua/zentix/incoming/nuclear/world/FarZone.java"
  - "mod/src/main/java/ua/zentix/incoming/grid/**"
---

# Distant Horizons and LOD Server Support

Voxy specifics (its terrain reader, depth, `VoxyLods` delivery, LSS's server store): `voxy.md`.

## Distant terrain for map, rays and sound (`client/map/TerrainTiles`)
- One distant layer: the first working of LSS (`LssTerrain`, while `LSSApi.isServerEnabled()`), Voxy's database
  (`VoxyTerrain`) and DH (`DistantHorizonsTerrain`), else client chunks only (`TerrainTiles.pickFar`, order in `stack`,
  test `farSourceOrderForEachPack`). LSS has no serve-to-single-player setting (only Open to LAN via its
  `IntegratedServerLanHook`, and `lss.test.integratedServer`, used by `tools/client_scenario.sh target-map lss`):
  single-player distance comes from Voxy. Summary: `TerrainTiles.stats()` (logged by `target-map`).
- LSS (MIT, soft dep `lss`, compileOnly `lss_version`): `LSSApi.registerColumnConsumer` in `FMLClientSetupEvent` (the
  API touches its network classes); any subscriber makes LSS download even without Voxy. Columns arrive on
  `LSS-ColumnProcessor`; tops are computed there (`LssColumns.summarize`: `MOTION_BLOCKING`, map colour, water, canopy
  down to ground, `Terrain.canopy`; a column saved before canopies were kept has none until resent, `/lss clearcache`).
  Let no exception escape: LSS would resend the chunk to everyone, Voxy included.
- LSS keeps receipt marks (`.lss/cache`) and on reentry sends only changes, so columns persist on disk
  (`incoming/lss-terrain/<server>/world-<seed hash>/<dimension>.bin`, every 2 min and on exit; a JVM shutdown hook waits
  for writes). File missing but marks present: empty until `/lss clearcache`. Keyed by address and seed hash
  (`BiomeManager.biomeZoomSeed`, AT) like LSS's marks: a different world at the same address must not show old terrain.
  Full chunks (1 KB) ≤ `LssTerrain.FULL_LIMIT`, far ones coarse (4×4 cell centres, level-2 columns); total ≤
  `TOTAL_LIMIT` (far evicted, LSS will not resend). Columns are read straight from memory (`TerrainSource.peek`):
  `TerrainTiles.height`, `waterDepth`, `wet` know all the server sent, not just built tiles.
- Server cache key (`client/ServerCacheKey`): `ServerAddress.parseString`, lowercase host (`Locale.ROOT`), port 25565
  omitted, others `_port`, no DNS/SRV. IPv6 bracketed and `URLEncoder`-encoded, port outside (':' → '_' merged a host
  with another server's port). `LssTerrain` picks the folder on the file thread: new first, else legacy. Legacy
  candidates from the parsed address, case-insensitive lookup; last candidate is the old `UNSAFE` formula over the
  address as typed (IDNs were underscores, not punycode). Try no port, then 25565 (IPv6 also unbracketed for default);
  exact names before case variants (alphabetical). Keep writing the legacy folder too (one dimension in a new folder
  would hide the others on reentry). Listing errors abort read/write rather than start empty. Never move or delete user
  files; log the chosen legacy folder.
- DH terrain only through `DhApi.Delayed.terrainRepo`, read in DH's I/O pool below LOD loading: at world entry or travel
  reads queue (cloud 30+ s; host's first tile 0.3–1 s), then tens of ms a tile. Any column reads a full 64×64 DH section
  (`getColumnDataAtBlockPos` is block level; 3.3.3's `getAllTerrainDataAtDetailLevelAndPos` expands to the same: no
  coarse data), so a level L tile costs (2^L)² sections: read once, build larger tiles from smaller. First-row shading
  uses the northern tile's last row if in memory, else this tile's slope (never read a neighbour for it).
- Never read DH on the game thread (hangs). Threads: two while the map is hidden, DH's `threadCount` while visible (all
  its pools share one queue; two reads made a 400-tile view take minutes), and no preloading around the player then.
  Detailed tiles around the player preload while the map is closed (`TerrainTiles.tick`); ready ones update on DH
  events, not a timer. The map never waits (client chunks overlay; text says DH is busy). Memory: two widest map views
  plus a reserve around the player (`TerrainTiles.capacity`). Readiness and worlds from events (`DhApiAfterDhInitEvent`,
  `DhApiLevelLoadEvent`/`…Unload`); API 7 only (`DhApi.getApiMajorVersion() == 7`), else the layer is off; `mods.toml`
  optional `distanthorizons` (`dh_version_range`).

## Distant world changes (`compat/DhUpdates`, `nuclear/world/FarLods`, `FrontLods`)
- DH builds LODs for chunks outside the world from region files (lit lamps) and updates on load, so we feed it
  extinguished/relit districts and ruins for out-of-world chunks within `FarLods.FAR_CHUNKS` of a player: a disk-chunk
  copy with grid-correct lamps and plan ruins (`FarLods` → `DhUpdates.offer`; world untouched, a later-loaded chunk gets
  the same via its own path). The same path feeds Voxy players (`voxy.md`). DH computes LOD light from block luminance
  (`DhLightingEngine`); substitution in `DhApiChunkProcessingEvent` does not change it.
- Ground traces beyond the heavy zone (turf, plants, scorch, biomes): the ring (`FarLods.scorch`) feeds chunks as the
  wave arrives, near first, own queue after ruins (≤ `SCORCH_QUEUE`, `FEED_PER_TICK`); one read for copy and snapshot
  (`DiskShots.readScorch`); snapshot on the server thread (`SHOTS_PER_TICK`, `SHOT_NANOS` while the ruin pool accepts; a
  throwing snapshot means no copy, not a crashed tick); plan and copy at `RuinWorkers.Priority.FAR`. Reads (8/tick) are
  shared with ruins and lighting: traces take ≤ half in flight, ≤ 6 new/tick while lighting is queued. 15 kt near a city
  ≈ 200 k chunks, ~20 min, burned turf to 2.5 km in ~8 min. A lighting request after the wave or a heavy-zone chunk that
  skipped the plan includes the trace, else its copy erases it. Copies come from disk: an earlier detonation's trace
  absent from disk is not repeated.
- Heavy-zone chunk without final blocks on disk (absent, partial, `DiskStatus.State.PARTIAL`, header read in background;
  a 1.17 chunk needing generation that skipped the plan): `nuclear/world/FarZone` loads it when players have DH, 5×5
  squares, load-only non-ticking ticket (≤ 2 generating, ≤ 4 total, timeout 2400 ticks); ruins apply through loading and
  reach DH as a mark; setting `nuclear.far_zone`.
- Tick work is size-independent: `FarLods.VISITS` requests, `DhUpdates.SCAN` marks per tick. Ruins have their own queue
  ahead of lighting (lighting ≥ a quarter of visits); same-chunk requests merge kinds. Blackout enqueues its whole
  radius at once (159 k requests in 5 s): in one queue overtaken ruins would wait up to 16 min. Loaded chunks we changed
  go through `DhUpdates.mark`, ≤ once per 2 s per chunk, ≤ 20/tick: an overflowing DH queue drops far ones.
- A loaded-chunk mark must survive backpressure and unloading: `Terrain.inMemory` for lowered/pending-unload chunks,
  else keep the mark while ≤ 4 `FarLods.savedCopy` reads restore saved sections via `DiskShots` (pending saves are
  visible; missing/non-final data may be dropped; I/O failure retries without blocking). A later `mark` invalidates an
  older read, even a completed one held by backpressure; the old read stays counted until it completes, so the cap
  holds. GameTests `voxy_saved_update` (disk restore replaces a waiting copy at 48 MiB, no world loads),
  `voxy_saved_revision` (gold read held, diamond saved and marked: only diamond arrives).

## Heavy-zone LODs with the front (`nuclear/world/FrontLods`)
- 5 psi ruins arrive in LODs with the front. While the ICBM flies, disk plans (`NuclearPrep` phase 2) build ruin copies
  (`FarLods.build`) and lamp locations in the background after all plans, in the same 512 MB, nearest the epicentre
  first (farthest evicted), only out-of-world chunks within `FAR_CHUNKS`.
- Copies go to DH `DhUpdates.LEAD` (27) ticks before front arrival at their DH 4×4-chunk section centre, whole section
  at once (`FrontSchedule`: DH writes a 64×64 area one second after its last write; one late chunk delays it all); lamps
  darken by grid state at the front (`ChunkLights.darken`). LEAD is DH 3.3.3's minimum call-to-write delay
  (`compat/DhQueue`: 250 ms queued, 1 s before section write, 100 ms writer pause), plus queue work, up to 1 s for the
  writer and up to 250 ms per coarse level. 2 kt reaches the zone edge in 24 ticks (< LEAD): all sent on the detonation
  tick.
- `DhUpdates.sendHeld` bypasses `PER_TICK`, bounded by a window of half DH's smallest queue (`DhQueue.window`: 500 per
  DH thread); a copy leaves it when DH writes the chunk (`DhApiChunkModifiedEvent`) or after 5 s. It skips chunks sent
  under `RESEND` ticks ago or pending (`offer`): DH rejects a chunk already queued (`applyChunkUpdate`), losing the
  copy.
- Loaded chunks drop their copy (the world supplies ruins and LODs); chunks without one (no room, front first, missile
  or bomb, `nuke now`, outside 5 psi) use `FarLods`. `FrontLods.claim` takes `FarLods` requests for a copied chunk:
  ruins are its; district light is its while held, and after sending if it had no lamps or darkness at the front is
  unchanged; otherwise before the front re-request a copy for ruins and light, after it use the lighting path.
- Completion owns a candidate index and a `RuinInbox` generation: clear/cancel invalidates queued results; a late old
  read cannot replace a newer copy at the same coordinate. Invalidated reads stay in the admission count until done:
  never zero it on clear, never keep whole preparations in completion callbacks.
- Logs: "heavy zone LODs held for the wave front" on the detonation tick, "at the wave front" (send minus arrival, how
  many DH wrote, ms). GameTest `heavyZoneLodsGoWithTheFront`.

## DH pitfalls
- DH 3.3.3 keeps a generator per server world in static `WorldGeneratorInjector` forever, retaining chunks of every
  world opened in a session (`leak` scenario: menu 1.3 → 2.1 → 2.4 GB). `compat/DhChunks.onServerStopped` clears it via
  the DH API jar method (no mixin); `ThreadWorldGenParams` still holds one previous world until the next generates.
- Depth (`client/render/DhDepth`, a `LodDepth` source beside Voxy; `SceneDepth`): DH 3.3 without a shader pack (Iris
  installed or not) draws LODs with reverse depth (`getDepthDirection` = `REVERSE_Z`; `setClipPlanes(far, near, true)`,
  NDC 0..1, texture holds 0.5..1, clear 0). No `IDhApiFramebuffer` override (Iris removes it each frame without a pack):
  read DH's matrix as is; `irisPlanes` only for forward depth from the pack's program (`DhDepthTest`). Readout: log
  "Distant Horizons depth for the effects layer", `SCENARIO … depth:` with LOD-covered share beyond render distance (DH
  builds little in the cloud). NaN, infinite or behind-eye distance means sky (`fx_depth`, `pallScene`): near the far
  plane or with a foreign projection LODs land there.
