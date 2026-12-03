---
paths:
  - "mod/src/main/java/ua/zentix/incoming/client/VoxyIngest.java"
  - "mod/src/main/java/ua/zentix/incoming/client/LssVoxyWatch.java"
  - "mod/src/main/java/ua/zentix/incoming/compat/LodSections.java"
  - "mod/src/main/java/ua/zentix/incoming/compat/CopyLight.java"
  - "mod/src/main/java/ua/zentix/incoming/client/render/LodDepth.java"
  - "mod/src/main/java/ua/zentix/incoming/client/render/VoxyDepth.java"
  - "mod/src/main/java/ua/zentix/incoming/compat/Voxy*.java"
  - "mod/src/main/java/ua/zentix/incoming/client/map/Voxy*.java"
  - "mod/src/test/java/me/cortex/voxy/**"
---

# Voxy (via Roxy)

Shared distant-terrain stack, DH and the `DhUpdates`/`FarLods`/`FrontLods` change path: `dh.md`. This file holds what
is Voxy- and LSS-store-specific.

## Access
- On NeoForge 1.21.1 Voxy runs only through Roxy (MIT): the player installs official Voxy 0.2.16 for 1.21.11, Roxy
  translates it on load; mod id `voxy`, `me.cortex.voxy.*` on our loader. Voxy is ARR with no API: call only, never
  copy; reflection, read-only, no mixins; a missing class/field logs one line and disables that feature as if Voxy were
  absent. 1.21.1 is frozen at 0.2.16: check structure against that jar (GitHub sources are 0.2.20 and differ). Tests use
  fake same-name classes (`src/test/java/me/cortex/voxy`), only what we read.

## Depth for the effects layer
- `client/render/VoxyDepth` behind `LodDepth` (with DH): texture `pipeline.fb.getDepthTex()` (opaque LODs), projection
  `getViewport().projection` (near 8–16, far 48 km, forward, NDC −1..1); `frameId` tells whether it rendered this frame.
  Under a shader pack Voxy places LODs with the same projection (`vxProj`): no foreign planes.
- Where Minecraft rendered, Voxy writes the near plane into its depth (without a pack; with one it restores the clear
  value later): a "world here" marker, not a LOD at 16 blocks, else all smoke past 16 blocks hides
  (`LodDepth.View.world`, `fx_depth` `LodWorld`). Without a pack (or with `renderToVanillaDepth`) Voxy also copies LODs
  into vanilla depth, clamping far ones one 24-bit step below 1: such a pixel is a LOD, distance from Voxy depth
  (`pinsWorldDepth`, `PINNED`); complementary `excludeLodsFromVanillaDepth`. Read LODs nearest-texel (mixing on a hill
  edge invents a distance). Disable: `-Dincoming.lodDepth.voxy=false`. Readout: log "Voxy depth for the effects layer",
  `SCENARIO … depth:`; scenario `tools/client_scenario.sh <scenario> voxy` (Sodium, Roxy, Voxy, Forgified Fabric API).

## Terrain from Voxy's database (`client/map/VoxyTerrain`)
- Same path as LSS (`compat/VoxyTerrainProbe`, MIT): `WorldIdentifier.ofEngineNullable(Level)` (game thread, ≤ once a
  second; null = no world, layer silent) → `WorldEngine.acquireRef` → `acquireIfExists(level, x, y, z)` (null: absent,
  air or unseen) → `WorldSection.copyDataTo` → `release()` at once → `releaseRef`. A section not in memory is read from
  disk on the calling thread: background threads only (map tiles, `Incoming Voxy terrain` scan).
- Voxy level L (voxel 2^L blocks) = tile level L. A level > 0 voxel is the most opaque of eight (leaves fully opaque;
  ties +x, then +y, +z child, `Mipper`), air only if all air: top = highest block, height = voxel midpoint
  (`VoxyColumns.height`, ±2^L/2). Under leaves the scan continues to the ground (`GROUND`, ≤ 63 blocks across sections);
  above level 0 only an air voxel between leaves and ground proves it (level 4 read a forest 10–21 m under its floor),
  else unknown. Water shallower than a voxel over solid becomes the bed: rivers are dry at coarse levels.
- A reread coarse summary that changed evicts finer ones beneath (`dropFiner`): `peek` prefers fine data and would give
  rays pre-crater terrain. World closed mid-read: `IllegalStateException` with `isLive() == false` → forget the world
  and find it again (do not disable); other ISEs in a live world count as errors and log. The `Mapper` block list grows
  without a lock: an unknown ID is air, uncached. No change events for us (`setDirtyCallback` is single, used by
  rendering): the scan rereads level 4 to 8 km once a minute; changed summaries invalidate tiles above. Voxy holds only
  what it has seen (plus LSS and our `S2C.VoxyChunk`); single-player whole save: `/voxy import current`. Readout:
  `TerrainTiles.stats()`.

## Distant world changes to Voxy players (`compat/VoxyLods`)
- Craters, ruins, traces and blackout lamps reach Voxy players (`C2S.LodMods` on entry) via `S2C.VoxyChunk`, except
  players viewing that chunk (their Voxy rebuilds it), within `FarLods.FAR_CHUNKS`. Voxy is client-only (dedicated
  servers lack it), hence a packet. Client: static `VoxelIngestService.rawIngest(WorldIdentifier, section, x, y, z,
  blockLight, skyLight)` via `MethodHandle` (`client/VoxyIngest`, as LSS's `VoxyCompat`) on the network thread; not
  during Flashback replay.
- Light is ours to supply (null = black LODs): loaded chunks use the light engine (missing sky layer above terrain =
  15), copies use `compat/CopyLight` from their own blocks (disk light keeps a dark district lit). Copy engine light
  layers (`getData` fills the live layer for a uniform one).
- Send all sections, empty too (air erases a demolished tower). A disk copy (`LodSections.DiskCopy`, built only by
  `FarLods.build`, fingerprinting disk sections before the plan writes) starts one section below its lowest changed
  section plus every sky-lit section beneath (`LodSections.from`); Voxy keeps the dark untouched sections below. Copies
  equal to disk and loaded chunks go whole. Limits (out of sight from above ground): a chunk Voxy never held gets a
  crust whose hollow shows at a cliff edge; lamps darkened by an earlier outage copy below the cut stay dark;
  overlapping far zones before `RuinSettle` keep the first detonation's ruins below the second's cut.
- A chunk with the bytes last queued for that player is not re-queued (`Viewer.offer`, ≤ `C2S.VoxyStale.REMEMBERED`);
  anything else writing it into the client's Voxy forgets it first (`VoxyLods.onChunkSent` on `ChunkWatchEvent.Sent`,
  `C2S.VoxyStale`). Wire: deflated (`incoming:voxy_chunk_z`, `StreamCodecs.deflated`); all sizes below count section
  bytes before deflating.
- Waiting queue ≤ 48 MiB; a fresh copy replaces a waiting one (not one already on the event loop). `VoxyLods.room` gates
  `DhUpdates`, `FarLods`, `FrontLods` even with DH, or Voxy updates are lost. Heavy-zone copies go to DH `LEAD` ticks
  before the front but Voxy ingests at once: give them a not-before-front deadline (`VoxyLods.send(…, notBefore)`).

## Delivery flow (`net/LodBatchFlow`)
- Acknowledged byte window per connection. The server thread keeps ≤ `STOCK_BYTES` (3.5 MiB) ready on the event loop,
  topped up each tick (the only rate ceiling: 70 MiB/s at 20 TPS); the loop writes while window and Netty allow, ≤
  `PUMP_BYTES` per task, marks a batch (`S2C.LodBatchFinished`) every 64 KiB; the client acks cumulatively
  (`C2S.LodBatchReceived`, handled on the server network thread so a freed window sends at once).
- Window = bandwidth-delay product + `TARGET_NANOS` (100 ms, LEDBAT's largest target) of own queue, estimated as BBR:
  highest delivery rate of the last 1–2 min × lowest mark-to-ack of the last 9–10, a 1.25/0.75 probe round in eight,
  within one batch of in-flight (RFC 6817 max_allowed_cwnd), `WINDOW_MIN` 128 KiB to `WINDOW_MAX` 2.5 MiB. Never size by
  mark-to-ack delay itself: LSS's queue and LTE jitter inflate it (delay-based gave ruins 6 % of the line beside a 100
  ms foreign queue, 16 % with jitter alone; `VoxyLodsSharedLineTest`). Own and foreign queue look alike: the target is
  how much foreign queue we hold our share against and how much own queue a slow line carries (88–222 ms from 4.5 to 0.6
  MB/s, `slowerLinesKeepTheLineFullWithAShortQueue`).
- With `tcp_notsent_lowat` (netcup Crafty container) the socket holds ≤ 47 KB unsent (2.5 MB without), so the excess
  waits in the stock and the line queue is TCP's window shared with LSS (LSS at 0.54 / 1.66 MB/s: p95 game-packet wait
  12 / 260 ms). `WIRE_RATIO` 9.5 section bytes per wire byte (rig 28.11.2026): `WINDOW_MAX` ≈ 275 KB on the wire, just
  over a 4.5 MB/s 54 ms LTE link's 240 KB in flight. One batch per round trip (vanilla chunk-sender style) carried 0.07
  MB/s there and overflowed the 48 MiB queue. The window bounds what waits ahead of game packets anywhere, buffering
  proxy included (`fastProxyHoldsAtMostOneWindowBeforeItsSlowClientAcknowledges`,
  `acknowledgementsKeepAnLteLineFullWithoutAStandingQueue`).
- A mark not above the client's last one starts a new server session on the channel (proxy backend switch); the client
  acks it. Before acking, the client polls `VoxyCommon.getInstance().getIngestService().getTaskCount()` on the event
  loop until ≤ LSS's halt mark 6144 (`VoxyIngest.INGEST_HALT_SECTIONS`); never block the network thread, never wait for
  empty (LSS keeps thousands queued while filling; waiting for empty cut ruins to ~100 chunks/min with half dropped).
  Missing counter disables delivery.
- Batch IDs survive dimension changes (queue and stock drop, window stays) and reject old/duplicate/early acks. Netty
  gates each chunk: active/writable, ≥ 16 KiB headroom, ≤ 32 KiB pending even with a raised watermark, one outstanding
  write whose completion sends the next; a large chunk may cross the watermark once, one larger than the window goes
  alone.
- Tests: `VoxyLodsTest`, `LodBatchFlowTest`, `ClientLodBatchesTest`, GameTest batch `voxy_backpressure`. Timing:
  `-Dincoming.lodDiag=true` (`LODDIAG` lines, wall-clock ms).

## LOD Server Support store and repair
- LSS 0.19/0.20 (server) observes `ChunkSerializer.write` at RETURN (`ChunkSaveDataHook` →
  `ServerReceiverGlue.onChunkSaveData` → `DirtyContentFilter.observeSave`), not block events: it hashes serialized
  states, biomes, light; a change marks the column dirty and deletes its store row; `DirtyColumnBroadcaster` drains
  every 200 ticks, invalidates and tells clients to refetch. Our section writes set `setUnsaved(true)`, so this path
  holds. A store miss after an edit is normal (LSS delivery refills it). Count changed columns, not loaded/scarred
  chunks. Load-time hash seeding is a baseline: loading a stale column does not prove its row repaired; never promise
  every store hit has ruins, and never infer store freshness from our copy's delivery. No public server invalidation
  API: never call LSS's networking/filter/store from main code or fake saves to trip its mixin. Checks: `-PwithLss`,
  batches `lss_.*` (real LSS, save hook, SQLite); test-only calls stay out of the jar.
- LSS can overwrite speculative distant ruin copies before the world chunk settles: `client/LssVoxyWatch` (subscribes
  only with Voxy, else LSS would download LODs) reports via `C2S.VoxyStale` (client 12/tick, server 256/s/player). The
  server resends only to that player, only if it differs from disk (`FarLods.refresh`: ruin plan, trace outside the
  heavy zone, district darkness). Never broadcast it to DH/other players: without the short-lived plan it can restore
  intact terrain over correct ruins. `RuinSettle` writes saved-zone ruins into vanilla chunks without a visit; later
  clients rely on LSS's store invalidation, tested separately from our immediate delivery.
- Recovery keeps only 65,536 recent chunk coordinates and 4,096 pending hints (deduplicated, drained at the server rate,
  oldest evicted): best effort, not a freshness record. A later submission cannot cancel a crossing foreign- delivery
  hint. Logout/reset clears the world and both sets at once.
- The `lod-buffer` dev scenario is out of the jar. Its database witnesses run outside the producer/reset monitor
  (`WitnessesTest`); values carry an epoch so stale confirmation cannot consume a new witness. `TimedLodBuffer.current`
  is an ownership snapshot, not a fence against foreign ingestion crossing stop. Timings are elapsed ns, not CPU.

## Geometry OOM
- `IllegalStateException: Geometry OOM` in Voxy `AsyncNodeManager` is Voxy's geometry buffer, not us. 0.2.16 sizes it
  once per join (`RenderResourceReuse.getGeometryBufferSize`): min(SSBO limit, free VRAM − 1.5 GB), ≥ 512 MB, ≤ 2,000 MB
  on NVIDIA/Linux; `-Dvoxy.geometryBufferSizeOverrideMB` overrides. The contiguous arena crashes near 87 % used. It
  fills with new ground (RTX 4060 Laptop, section distance 16: ~58 MB per 500 blocks travelled, kept for the session; a
  1 Mt detonation 3.5 km away added 10 MB in 10 min). Remedies are the player's: restart after long travel, lower Voxy
  distance, or the override.
