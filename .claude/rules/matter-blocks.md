---
paths:
  - "mod/src/main/java/ua/zentix/incoming/client/matter/blocks/**"
  - "mod/src/test/java/ua/zentix/incoming/client/matter/blocks/**"
  - "mod/src/main/java/ua/zentix/incoming/mixin/level/ClientBlockChangeMixin.java"
  - "mod/src/main/resources/data/incoming/tags/block/gas_*.json"
  - "mod/src/devtest/java/ua/zentix/incoming/scenario/MatterBlocksScenario.java"
---

# Gas cells of blocks (`client/matter/blocks`)

What the matter engine's solver reads of the world: bricks of 16³ cells of 1 to 32 blocks, 4 bytes a cell (openness of the
−x, −y, −z faces, air share), x fastest, then y, then z. No weapon knowledge. Use: `MatterBlocks.open(level)`,
`GasBricks.ask`, `MatterBlocks.update` every frame, `Brick.cells`; `release` what is no longer needed.

## Law (`GasShape`, `CellPyramid`, `BrickCells`; without Minecraft)
- Openness is the share of block lines (4 × 4 a block) from centre plane to centre plane that gas can pass, counted only
  within one connected body of air per cell, its largest. The bare share leaks: beside a closed box's side wall, lines outside
  the wall open a cell whose centre is inside. With the bodies every open face is a real way between blocks, so nothing shut
  leaks at any level (`closedBoxesNeverLeak`, `everyOpenFaceIsAWayBetweenBlocks`). Keep that proof when changing the law.
- Built bottom up (a cell joins its eight children where open faces join them). Against an exact fill of each cell a
  partial face differs by about 0.01 on average (`closeToTheExactFillInATown`).
- A cell whose floor stands above its centre plane is shut upward while its sides stay partly open: it is less than half
  air, and a source at the ground puts matter into the cell above it (the solver takes cells with air ≥ 0.5 as open).
- A room smaller than half a cell belongs to the street's body or vanishes: indoor smoke needs cells no larger than about
  half the room.
- 0 and 255 are exact (nothing, everything); any crack is at least 1.

## Blocks (`BlockGas`)
- A block vanilla renders as a full cube holds wholly (mud and soul sand too, whose collision is lower); else its collision
  shape in an empty world, voxels of 1/16, a voxel touched at all is solid. Blocks of dynamic shape run their mod's code:
  only on the worker, and a failing one is taken as full if it hides its neighbours, else as air. Tags `gas_passes` (leaves, fences,
  bars, grates, scaffolding) and `gas_holds` (powder snow: empty collision). Fluids have no collision and still hold:
  sources and waterlogged blocks wholly, a stream up to its height.
- Not seen: Sable craft (their blocks are in a distant plot), entities, moving pistons.

## Provider (`GasBricks`, `ClientBlocks`, `MatterBlocks`)
- The game thread copies palettes only (the client's sole writer of them); shapes, cells and bytes are the worker's, one
  thread in sending order. `sent` and `outdated` list what the worker holds
  as it is now and as it was, released bricks' sections included until freed; open air is not sent. Mixed sections and
  assemblies queued stay under `BACKLOG` (solid sections and freeing are not counted: they take microseconds), so a change
  is not behind a first read of a town.
- The frame budget bounds reading, freeing and distant ground; noting changes and ordering waiting bricks always run whole.
- Changes come from `ClientLevel.setBlocksDirty`: it runs after the chunk holds the state and also for the player's
  predicted changes and their rollback, which `setServerVerifiedBlockState` misses or precedes. Whole chunks: `ChunkEvent.Load`.
- An absent chunk is solid below `TerrainTiles.dustGround`, else `height`, else sea level, and is read when it arrives; a
  section read from blocks keeps them when its chunk leaves (`grounded` tells which stand on ground; new block tags reread
  all). `far/GroundChanges` only queues columns; their heights are compared a few a frame.
- Published bytes are shared and never written.
- Check: `tools/client_scenario.sh matter-blocks [lss|voxy]` (cost per brick, 2000 bricks, ticks to new bytes, known heights).
