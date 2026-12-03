---
paths:
  - "mod/src/main/java/ua/zentix/incoming/grid/**"
  - "tools/gen_grid_assets.py"
  - "mod/src/test/java/ua/zentix/incoming/grid/**"
---

# Blackout (`grid/`)

## Structure
- `PowerGrid` SavedData; `Districts` Voronoi cells on a 5×5-chunk grid; `Outage` times as functions of district and
  time; `GridLights`/`ChunkLights` lamp ↔ twin `grid/block/Unlit*`; `Blackouts` entry points; `Substations` nodes.
- `BlackoutWorld` (non-persistent) works under `WorkScheduler.GRID_SHARE`, converts chunks on load, loads none. A scan
  resumes at the lamp where its unit ran out (`ChunkLights.Pass`: the palette also lists converted states, so it cannot
  mark completion). Players' `NEAR_CHUNKS` get a priority queue. `Blackouts.newClock` estimate decays each tick, else
  one spike pins the queue at one unit a tick. Rate: `/incoming grid status`. A unit over 10 ms logs "Blackout (…): work
  unit (queue|relight|cascade)" with a per-kind breakdown and "outside kinds" time (GC, preemption; over half the unit =
  INFO, else WARN).
- Substation `powered` (redstone 15) is written without neighbour updates and notified via `util/SignalEdge`, every node
  rechecked once after a start (`BlackoutWorld.signalled`); default state dead, `onPlace` sets the grid's, so nothing
  reads a false 15 (`RedstoneGameTests`, `RedstoneReviewGameTests`).
- Twins replace `lit=false` because shaders (Complementary) light lamps by block ID and DH by luminance. Twins have no
  item, so any twin is an extinguished lamp; moved to a lit district it relights (`Unlit.placed`). Twins never tick
  (`randomTickSpeed 0` is common): every relight comes from an event or scan (`plotTwinRelightsWithoutRandomTicks`).
- Sable plots: assembly writes sections directly, plot blocks do not tick and Sable saves the plot itself with no event,
  so `BlackoutWorld.relightPlots` scans plots every 5 s and a twin relights on a neighbour update during assembly
  (`Unlit.neighborChanged`; autosave precedes tick end). Only plots use `setBlock`. Known gap: a twin written raw into a
  powered chunk's section (Sable disassembly within 5 s of assembly, raw structure placement) stays dark until that
  chunk saves and reloads.
- Lamps change in the section palette (`ChunkLights.applyInPlace`, light via `checkBlock`; lamp/twin is one block to the
  world except light: `GridLights.inPlace`, GameTest). `setBlock` with the host's pack costs ≈10 µs per lamp and
  Greenfield has 2.5 million invisible `minecraft:light` blocks (up to 7400 per chunk). Client delivery:
  `ChunkDelivery.lamps` (`work.md`).
- A chunk at the loaded edge converts at once: neighbours may never arrive on a dedicated server. Signal-driven lamps
  lit there are rechecked when a neighbour loads (`BlackoutWorld.neighbourLoaded`), at once elsewhere.
- `ChunkSaves`: no twins on disk; `Load` darkens dark-district lamps in the palette before the chunk enters the world.
- Nuclear repair by damage (`Outage.damageLightAt`; `dead`/`damaged` = ground ranges of `Blackouts.DEAD_PSI` 5 and
  `DAMAGED_PSI` 1): never inside `dead`, days in the belt, hours outside, on the outage's recovery clock over
  `WorldClock` (`Blackouts.now`); cascade speed divides by `Blackouts.rate`. Restoration starts at `Outage.restoreFrom`
  and lives as long as repairs (a restarted one skips districts issued before, `Sweep.issued`). Hit substations repair
  with their district; a destroyed one reroutes at `Outage.rerouteAt` but stays dead while its zone is destroyed
  (`PowerGrid.destroyed`).
- Repairs follow `docs/design/time.md` rule 8: real during the cause's show (`Outage.strike`; `Outage.until` from
  `Warheads.showOf` is cut when an unwatched jump ends the show, else the unsaved `BlackoutWorld.holds` re-arms it),
  then the blend. `Outage.lag` (saved grid ticks the outage clock trails the grid clock) grows once a second in
  `Blackouts.hold` (`util/RecoveryClock.district`) until `released`; every repair time adds it (`lightAt`, `repairsAt`,
  `restoreFrom`, `over`, `rerouteAt`), darkening does not. Stored `restoreAt` is on the outage clock: outside `Outage`
  read `repairsAt`. A command restore releases the hold. Holds are per outage, not district: a district under two
  outages relights when both are done (a district clock would let a Shahed substation hit hold a 16 km nuclear repair).
  Nothing is due while held; `PowerGrid.hold` keeps restoration progress.
- Nuclear outage radius = whole damage reach (`Detonation.radiusMax`) capped by `Blackouts.NUKE_MAX_RADIUS` 16384 (cost
  in its javadoc), not `grid.max_radius`. Cascade build (`Sweep.buildRow`; `Districts.row` = `Districts.of`,
  `DistrictsTest`) and issue of due chunks (`Sweep.issuing`: a nuclear cascade reaches ~20 000 a tick) both run in
  budget units. A built cascade waiting for its next due time is not pending work (`Sweep.due`, `SweepsDueTest`), else a
  weeks-long repair starves impacts and ruins of the grid share. A command restore shrinking a running spread reissues
  the whole restoration (new times may precede old progress).
- Lamps placed in a dark district run on own supply: `PowerGrid.placeOwn`, saved with the grid (disk loads and LOD
  copies see it); every darkening path checks `PowerGrid.keepsLit`.

## Pitfalls
- Outage times (`darkAt`, `lightAt`, `restoreAt`) are on the grid clock (`Blackouts.now` = `WorldClock.ticks`), never
  game time: pass `Blackouts.now(level)` to `PowerGrid.dark`/`darkSince`, in tests too. With the day stopped (GameTest)
  the clock runs at its last pace and jumps with the time of day, so it differs from game time by whatever ran before;
  `getGameTime()` there fails in some shard orders only.
- Lamp-twin models/states come from the vanilla jar via `tools/gen_grid_assets.py` (never by hand); substation textures
  `tools/gen_textures.py`. Vanilla sets the cutout layer for lanterns and end rods in code (`ItemBlockRenderTypes`):
  twins need `render_type` in the model. `ofFullCopy` does not carry the loot table: twins need `lootFrom(lamp)`.
- `ChunkSaves.onSave` restores lamps by renaming twin entries in each saved section's palette list, leaving packed data
  as vanilla wrote it: re-encoding costs more than vanilla's whole serialization when a wave saves a dark city (276 ms
  per second of server thread, 1 Mt over the Silo map). The rename reads the saved tag (the live chunk may have relit),
  changes only `Name`, and declines untouched on any doubt (lamp state already listed, undecodable twin entry, packed
  data not vanilla's); a declined section is rebuilt only if its tag equals vanilla's encoding of the live section, else
  left with twins. GameTests `savedTwinsRestoreByPaletteRename`, `grid_save_foreign`, `grid_save_collision`;
  `grid_save_cost` logs the cost.
- Disk light: `ChunkSerializer.read` queues saved light before `ChunkDataEvent.Load`, and `lightChunk(…,
  isLighted=false)` only adds source light, so light of a lamp removed in the palette stays: remove it with
  `LightEngine.checkBlock` at the lamp (the decrease reaches neighbour chunks).
- Substation and district sounds follow the source law on the client (`ClientHooks.substation` from
  `SubstationBlock.animateTick`, `GridEffects`, `client/sound/Sources`); knocked-out substation smoke is transformer
  oil, `FireSmoke.substation`.
