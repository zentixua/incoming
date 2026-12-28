---
paths:
  - "mod/src/main/java/ua/zentix/incoming/grid/**"
  - "tools/gen_grid_assets.py"
  - "mod/src/test/java/ua/zentix/incoming/grid/**"
---

# Blackout (`grid/`)

## Lamps and twins
- Twins (`grid/block/Unlit*`) replace `lit=false` because shaders (Complementary) light lamps by block ID and LOD mods
  by luminance. Twins have no item: any twin is an extinguished lamp (`Unlit.placed` relights it in a lit
  district). Twins never tick (`randomTickSpeed 0` is common): every relight comes from an event or scan
  (`plotTwinRelightsWithoutRandomTicks`).
- Lamps change in the section palette (`ChunkLights.applyInPlace`, light via `checkBlock`; `GridLights.inPlace`):
  `setBlock` with the host's pack costs ≈10 µs per lamp and Greenfield has millions of invisible `minecraft:light`
  blocks. Only Sable plots use `setBlock`. Client delivery: `ChunkDelivery.lamps` (`work.md`).
- `BlackoutWorld` works under `WorkScheduler.GRID_SHARE`, converts chunks on load, loads none. A scan resumes at the lamp
  where its unit ran out (`ChunkLights.Pass`: the palette lists converted states too, so it cannot mark completion).
  The `Blackouts.newClock` estimate decays each tick, else one spike pins the queue at one unit a tick.
- A chunk at the loaded edge converts at once: neighbours may never arrive on a dedicated server. Signal-driven lamps lit
  there are rechecked when a neighbour loads (`BlackoutWorld.neighbourLoaded`).
- Sable plots: assembly writes sections directly, plot blocks do not tick and Sable saves the plot with no event, so
  `BlackoutWorld.relightPlots` scans plots periodically and a twin relights on a neighbour update during assembly
  (`Unlit.neighborChanged`). Known gap: a twin written raw into a powered chunk's section (Sable disassembly within one
  `BlackoutWorld.PLOT_SCAN` of assembly, raw structure placement) stays dark until that chunk reloads.
- Substation `powered` is written without neighbour updates, notified via `util/SignalEdge`, every node rechecked once
  after a start (`BlackoutWorld.signalled`); default state dead, `onPlace` sets the grid's (no false 15;
  `RedstoneGameTests`).
- Lamps placed in a dark district run on own supply (`PowerGrid.placeOwn`, saved); every darkening path checks
  `PowerGrid.keepsLit`.

## Saving and light
- `ChunkSaves`: no twins on disk; `Load` darkens dark-district lamps in the palette before the chunk enters the world.
- `ChunkSaves.onSave` restores lamps by renaming twin entries in each saved section's palette list, leaving packed data
  as vanilla wrote it: re-encoding costs more than vanilla's whole serialization when a wave saves a dark city. The
  rename reads the saved tag (the live chunk may have relit), changes only `Name`, and declines on any doubt (lamp state
  already listed, undecodable twin, packed data not vanilla's); a declined section is rebuilt only if its tag equals
  vanilla's encoding of the live section, else left with twins. GameTests
  `savedTwinsRestoreByPaletteRename`, `grid_save_*`.
- Disk light is queued before `ChunkDataEvent.Load` and `lightChunk(…, isLighted=false)` only adds source light, so a
  lamp removed in the palette keeps its light: remove it with `LightEngine.checkBlock` at the lamp.
- Twin models/states come from the vanilla jar via `tools/gen_grid_assets.py` (never by hand); substation textures
  `tools/gen_textures.py`. Vanilla sets the cutout layer for lanterns and end rods in code: twins need `render_type` in
  the model. `ofFullCopy` does not carry the loot table: twins need `lootFrom(lamp)`.

## Outages and repair
- Outage times (`darkAt`, `lightAt`, `restoreAt`) are on the grid clock (`Blackouts.now` = `WorldClock.ticks`), never
  game time: pass `Blackouts.now(level)`, in tests too. With the day stopped (GameTest) the clock still differs from
  game time by whatever ran before; `getGameTime()` there fails only in some orders of batches.
- Nuclear repair by damage (`Outage.damageLightAt`; `dead`/`damaged` from `Blackouts.DEAD_PSI`/`DAMAGED_PSI`): never
  inside `dead`, days in the belt, hours outside. A destroyed substation reroutes at `Outage.rerouteAt` but stays dead
  while its zone is destroyed (`PowerGrid.destroyed`). A restarted restoration skips districts issued before
  (`Sweep.issued`).
- Repairs follow `docs/design/time.md` rule 8: real during the show (`Outage.until` from `Warheads.showOf`; an
  unwatched jump cuts it, else the unsaved `BlackoutWorld.holds` re-arms it), then the blend.
  `Outage.lag` grows in `Blackouts.hold` until `released`; every repair time adds it (`lightAt`, `repairsAt`,
  `restoreFrom`, `over`, `rerouteAt`), darkening does not. Stored `restoreAt` is on the outage clock: outside `Outage`
  read `repairsAt`. Holds are per outage, not district (a district clock would let a Shahed substation hit hold a
  16 km nuclear repair); a command restore releases the hold.
- Nuclear outage radius = `Detonation.radiusMax` capped by `Blackouts.NUKE_MAX_RADIUS` (cost in its javadoc), not
  `grid.max_radius`. A cascade holds districts, not their chunks: a nuclear repair keeps it for weeks of game time, `/incoming clear`
  included, and each strike has its own (`SweepTest`). Cascade build and issue run in budget units; a built cascade
  waiting for its next due time is not pending work (`Sweep.due`, `SweepsDueTest`), else a weeks-long repair starves
  impacts and ruins of the grid share. A command restore shrinking a running spread reissues the whole restoration (new times may precede old progress).
- Knocked-out substation smoke is transformer oil (`FireSmoke.substation`); its sounds follow the client source law.
