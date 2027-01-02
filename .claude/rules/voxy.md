---
paths:
  - "mod/src/main/java/ua/zentix/incoming/client/VoxyIngest.java"
  - "mod/src/main/java/ua/zentix/incoming/client/LssVoxyWatch.java"
  - "mod/src/main/java/ua/zentix/incoming/compat/LodSections.java"
  - "mod/src/main/java/ua/zentix/incoming/compat/CopyLight.java"
  - "mod/effects/src/scene/java/ua/zentix/scene/view/LodDepth.java"
  - "mod/effects/src/scene/java/ua/zentix/scene/view/VoxyDepth.java"
  - "mod/src/main/java/ua/zentix/incoming/compat/Voxy*.java"
  - "mod/src/main/java/ua/zentix/incoming/client/map/Voxy*.java"
  - "mod/src/test/java/me/cortex/voxy/**"
---

# Voxy (via Roxy)

Distant-terrain source stack, DH and the `DhUpdates`/`FarLods`/`FrontLods` change path: `dh.md`.

## Access
- On NeoForge 1.21.1 Voxy runs only through Roxy (MIT), which translates the official Voxy 0.2.16 (1.21.11) jar on load;
  mod id `voxy`, `me.cortex.voxy.*` on our loader. Voxy is ARR, no API: call, never copy; by reflection and read-only
  where that is enough, else a mixin (AGENTS.md, "Mod boundaries and compatibility"); a missing class/field logs once and disables that feature. Check against the 0.2.16 jar (GitHub is 0.2.20 and
  differs). Tests use fake same-name classes (`src/test/java/me/cortex/voxy`) with only what we read.

## Depth (`scene/view/VoxyDepth` behind `LodDepth`)
- Texture `pipeline.fb.getDepthTex()`, projection `getViewport().projection` (near 8–16, far 48 km, forward, NDC −1..1);
  `frameId` says whether it rendered this frame. Under a shader pack Voxy uses the same projection (`vxProj`).
- Where Minecraft rendered, Voxy writes the near plane (a "world here" marker, not a LOD at 16 blocks, or all smoke past
  16 blocks hides: `LodDepth.View.world`, `scene_depth` `LodWorld`); with a pack it restores the clear value later. Without
  a pack (or `renderToVanillaDepth`) Voxy copies LODs into vanilla depth, far ones clamped one 24-bit step below 1: such
  a pixel is a LOD, distance from Voxy depth (`pinsWorldDepth`, `PINNED`; else `excludeLodsFromVanillaDepth`). Read
  nearest-texel (mixing on a hill edge invents a distance). Off: `-Dzentix.voxy.depth=false`. Readout: log "Voxy
  depth for the effects layer"; `tools/dev_client.sh start <save> --voxy`.

## Terrain (`client/map/VoxyTerrain`)
- LSS's path (`compat/VoxyTerrainProbe`, MIT): `WorldIdentifier.ofEngineNullable` (game thread, ≤ 1/s; null = silent) →
  `WorldEngine.acquireRef` → `acquireIfExists` (null: absent, air, unseen) → `copyDataTo` → `release()` at once →
  `releaseRef`. Voxy reads disk on the calling thread: background threads only.
- Voxy level L = tile level L. A coarse voxel is the most opaque of eight (leaves opaque; ties +x, +y, +z, `Mipper`):
  height = voxel midpoint (`VoxyColumns.height`, ±2^L/2). Under leaves the scan goes to the ground (`GROUND`, ≤ 63
  blocks); above level 0 only an air voxel between leaves and ground proves it (level 4 read a forest 10–21 m low), else
  unknown. Water thinner than a voxel becomes the bed: rivers are dry at coarse levels.
- A changed coarse summary evicts finer ones beneath (`dropFiner`), or `peek` gives rays pre-crater terrain. World
  closed mid-read (ISE, `isLive() == false`): forget and re-find the world, do not disable; other ISEs count and log.
  `Mapper` grows unlocked: unknown ID = air, uncached. No change events for us (`setDirtyCallback` belongs to
  rendering): level 4 to 8 km is rescanned once a minute. Voxy holds only what it saw (plus LSS and our packets);
  single-player whole save: `/voxy import current`.

## How it draws a block (`destruction/client/sweep/FarSides`, `Cut.sides`; numbers held by `FarSidesTest`)
Read in 0.2.16 with Roxy 0.4.2. Pieces that take the place of its terrain follow it (`Cells.far`, set by the source they replace: a chunk nobody holds, or the rim), or a house changes its look before it breaks.
- **A block is six flat pictures** of 16 by 16 texels, each what is seen of its model straight from that side, at one depth: the mean of what is drawn on a solid block, the nearest on others. Leaves count as
  solid; a hole takes the colour of the nearest texel, so a crown is brighter than the game's. Mips are means in linear light, down to 2 by 2.
- **Brightness of a side:** the game's own by direction (`getShade`, 1, .8, .6, .5) if any face of the model is shaded, times the light map looked up at `16 × level + 8`, the middle of its texel. The game looks at
  `16 × level`, half of the next darker one: in full sun Voxy's land is some 5 % brighter.
- **Light** is that of the cell before the side; its own where the side lies over 1/100 in or is translucent (slab tops, panes). Block light is at least what the block gives. One value a side; dark corners come from a pass
  over the screen (`ssao.comp`, 1.5 blocks), which is not repeated in ours.
- **Tint** by the biome noted in the voxel (bits 47–55, `Mapper.getBiomeEntries`), unblended; on a side partly tinted only the tinted texels.
- **See-through:** stained glass is blended over what is behind; plain glass and other cutouts drop texels by the unscaled picture, so far off a pane is a quarter of its frame's colour. A side is hidden by a neighbour whose own
  fills over .9 of it and lies under .1 in, unless it lies over .3 in itself.
- **Level:** a section (32 voxels) is split while its cube covers more than `subDivisionSize`² pixels (64 by default): a voxel is one to two pixels (`VoxyCells.drawn`). Of eight the most opaque one is shown, so windows
  thin out by level: read the blocks at the level drawn, never coarser.
- **Haze:** Roxy sets the world's fog for all that Voxy draws, from 192 blocks (`roxy-fog.json`) to its render distance, `smoothstep`, and Voxy's own pass adds the same. What stands among its terrain keeps that fog
  (`Sweep.ownEdge`); only fog that ends with the client's own last chunk is taken off. With a shader pack the pack does all of this.
- **Voxy's world is read between `VoxyCells.enter` and `leave`,** or it can close under the reader and stop the game.

## Changes to Voxy players (`compat/VoxyLods`, `client/VoxyIngest`)
- Voxy is client-only, so changed chunks go as `S2C.VoxyChunk` to Voxy players (`C2S.LodMods`) within
  `FarLods.FAR_CHUNKS`, except those viewing the chunk; the client calls static `VoxelIngestService.rawIngest` via
  `MethodHandle` on the network thread (as LSS does); not during Flashback replay, whose far land is the recorded one (`replay.md`).
- We supply light (null = black LODs): loaded chunks from the light engine (missing sky layer above terrain = 15),
  copies from `compat/CopyLight` over their own blocks (disk light keeps a dark district lit); copy engine light layers
  (`getData` fills a uniform one).
- A nuclear wave changes a city's chunks by the thousand, and every core goes to them unless held back. Copies are built on two threads (`VoxyLods.BUILDERS`; their low priority counts
  on Windows only, Java ignores it on Linux). A player gets `CHUNKS_A_TICK`, up to `CHUNKS_AT_MOST` while their game leaves cores idle, `CHUNKS_AT_LEAST` while it holds them all (`C2S.LodBatchReceived.load`), by squares (`TILE`): Voxy meshes each
  again on all cores. First where the most has fallen to the player's eye (`RuinPlan.lowered` over distance: loaded chunks by `DhUpdates.markFallen`, copies by `DiskCopy.lowered`), then the nearest. The flash's marks go with the ruins
  (`RuinPlan.applyFlash`, `far`), not before them.
- Send empty sections too (air erases a fallen tower). A disk copy (`LodSections.DiskCopy`, only from `FarLods.build`,
  which fingerprints disk first) starts one section below its lowest changed section plus all sky-lit ones beneath
  (`LodSections.from`); copies equal to disk go whole; a loaded chunk starts one section below the lowest that its sky or its and its four neighbours' ground opens to an eye (`LodSections.seen`). Limits, unseen from above ground: rock
  sealed when its chunk was sent, bared later by a strike in the next chunk alone, is as Voxy had it; a chunk Voxy
  never held shows a hollow crust at a cliff; outage-darkened lamps below the cut stay dark; overlapping far zones
  before `RuinSettle` keep the first ruins below the second cut.
- Chunks the client holds: Voxy looks at one only when it is added or unloaded, or where Sodium's section turns empty, so floors of a fallen house hung in its
  far picture for good. A held chunk that comes again whole is handed over by the client itself (`VoxyIngest.changed` from `ChunkMarksMixin`, changed sections with
  the light over and under them), a second later and
  a few a tick while Voxy's queue is short; one that leaves while it waits goes at once.
- Bytes last queued for a player are not re-queued (`Viewer.offer`, ≤ `C2S.VoxyStale.REMEMBERED`); any other write into
  their Voxy forgets them (`VoxyLods.onChunkSent`, `C2S.VoxyStale`). Wire deflated (`incoming:voxy_chunk_z`); sizes
  count raw section bytes. Queue ≤ 48 MiB (what does not fit is lost, so `room` closes at `ASKED_BYTES`, for fallen
  chunks and the front's held copies at `FALLEN_BYTES`), a fresh copy replaces a waiting one. `VoxyLods.room` gates `DhUpdates`,
  `FarLods`, `FrontLods` even with DH; the fullest queue sets it, except a client that acknowledges almost nothing (`Viewer.judge`), or one silent client would stop all. Heavy-zone copies need `VoxyLods.send(…, notBefore)`: Voxy ingests at once, DH
  waits `LEAD`.

- **Who was not there is told later** (`nuclear/world/FarTold`): a far picture is the client's own. Each player's data keeps which squares of each burst's zone it knows; for one who was out of the game, in another world or
  out of reach the chunks go when they come within `FAR_CHUNKS` (`FarLods.tell`: the plan, or the saved chunk once its scar is there), for them alone. A square counts as told only once nothing of it can
  still be lost by leaving. Not for strikes of saves from before it (`NuclearEvents.tellFrom`) nor for a player new to the world, unless
  LOD Server Support gives them the land (`VoxyLods.givenLand`): it lies on the disk unruined. A chunk whose ruins are still to be written in the world (at a view's edge that takes minutes) goes as its plan leaves it
  (`FarLods.unwritten`), and while there is no plan not at all (`ScarQueue.unwritten`: running, past and cleared bursts). Planned ruins for one player go in the ruin queue, not in the order of what is looked at. Check: `tools/line.py … --far-picture`.

## Delivery window (`net/LodBatchFlow`)
- Server keeps ≤ `STOCK_BYTES` (3.5 MiB) on the event loop, topped up per tick (70 MiB/s ceiling); the loop writes ≤
  `PUMP_BYTES` per task, marks a batch every 64 KiB (`S2C.LodBatchFinished`); cumulative acks (`C2S.LodBatchReceived`)
  are handled on the network thread, so a freed window sends at once.
- Window = BDP + `TARGET_NANOS` 100 ms (LEDBAT's largest target), BBR-style: max delivery rate over 1–2 min × min
  mark-to-ack over 9–10, a 1.25/0.75 probe round in eight, ≤ one batch over in-flight (RFC 6817), 128 KiB–2.5 MiB. What is in flight is
  counted at the wire (`ChunkLine.wire`, times `WIRE_RATIO`): chunks pack from five to forty times, and in section bytes the best packed ones set the rate and the window stood at
  its ceiling. So did it when a rate was taken over a few ms, as an idle line lets a batch through at once: a rate counts over `TARGET_NANOS` at least. Seen with
  `tools/line.py --diag`. Far chunks stop while whole chunks the player holds wait for the line (`ChunkLine.owes`, `work.md`). Never
  size by the delay itself: LSS's queue and LTE jitter inflate it (ruins got 6 % / 16 % of the line,
  `VoxyLodsSharedLineTest`). Own queue on slow lines: 88–222 ms at 4.5–0.6 MB/s
  (`slowerLinesKeepTheLineFullWithAShortQueue`). With `tcp_notsent_lowat` (netcup Crafty) the socket holds ≤ 47 KB, the
  rest waits in the stock, and LSS's rate sets game-packet wait (p95 12 / 260 ms at 0.54 / 1.66 MB/s). `WIRE_RATIO` 9.5
  (rig 28.11.2026): 2.5 MiB ≈ 275 KB on the wire, just over a 4.5 MB/s 54 ms LTE link's 240 KB. One batch per round trip
  carried 0.07 MB/s there and overflowed the queue. The window bounds what waits ahead of game packets, buffering proxy
  included (`fastProxyHoldsAtMostOneWindowBeforeItsSlowClientAcknowledges`,
  `acknowledgementsKeepAnLteLineFullWithoutAStandingQueue`).
- A mark not above the client's last starts a new server session (proxy backend switch); the client acks it. Before
  acking the client polls `getIngestService().getTaskCount()` until ≤ 6144 (LSS's halt mark, `INGEST_HALT_SECTIONS`),
  never blocking and never waiting for empty (LSS keeps thousands queued: ~100 chunks/min, half dropped). No counter:
  delivery off.
- Batch IDs survive dimension changes (queue and stock drop, window stays), reject old/duplicate/early acks. Netty gates
  each chunk: writable, ≥ 16 KiB headroom, ≤ 32 KiB pending, one write outstanding; an oversized chunk goes alone.
- Tests: `VoxyLodsTest`, `LodBatchFlowTest`, `ClientLodBatchesTest`, GameTest `voxy_backpressure`; the window as it
  follows the line: the event `line.window` in a Java recording (`Trace`).

## LOD Server Support store and repair
- LSS 0.19/0.20 hashes serialized chunks at `ChunkSerializer.write` RETURN (`ChunkSaveDataHook` →
  `DirtyContentFilter.observeSave`), not block events; a change deletes the store row, `DirtyColumnBroadcaster` drains
  every 200 ticks and clients refetch. Our writes set `setUnsaved(true)`, so it holds; a store miss after an edit is
  normal. Count changed columns. Load-time hashes are a baseline, not proof a stale row is repaired; never infer store
  freshness from our delivery. No public server invalidation API: never call LSS internals from main code or fake saves.
  Checks: `-PwithLss`, batches `lss_.*` (real LSS and SQLite), test-only calls out of the jar.
- LSS can overwrite speculative ruin copies: `client/LssVoxyWatch` (only with Voxy, else LSS downloads LODs) reports
  `C2S.VoxyStale` (client 12/tick, server 256/s/player); the server resends to that player only, if it differs from disk
  (`FarLods.refresh`). Never broadcast it: without the short-lived plan it can restore intact terrain over ruins.
  `RuinSettle` writes saved-zone ruins into vanilla chunks; later clients rely on LSS invalidation (test separately).
- Recovery keeps 65,536 recent coordinates and 4,096 hints (deduplicated, oldest evicted): best effort. A later
  submission cannot cancel a crossing foreign hint. Logout/reset clears both.

## Geometry OOM
- `Geometry OOM` in Voxy `AsyncNodeManager` is Voxy's buffer, sized once per join: min(SSBO limit, free VRAM − 1.5 GB),
  ≥ 512 MB, ≤ 2,000 MB on NVIDIA/Linux; `-Dvoxy.geometryBufferSizeOverrideMB` overrides. Crashes near 87 % (contiguous
  arena); fills with new ground (~58 MB per 500 blocks travelled at distance 16; a 1 Mt blast 3.5 km away 10 MB). Player
  remedies: restart after long travel, lower distance, the override.
