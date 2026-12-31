---
paths:
  - "mod/matter/src/main/java/ua/zentix/matter/blocks/**"
  - "mod/matter/src/main/java/ua/zentix/matter/GameBlocks.java"
  - "mod/src/main/java/ua/zentix/incoming/client/matter/OurLand.java"
  - "mod/src/test/java/ua/zentix/matter/blocks/**"
  - "mod/matter/src/main/java/ua/zentix/matter/mixin/BlockChangeMixin.java"
  - "mod/matter/src/main/resources/data/matter/tags/block/gas_*.json"
  - "mod/src/devtest/java/ua/zentix/incoming/scenario/MatterBlocksScenario.java"
---

# Gas cells of blocks (`ua.zentix.matter.blocks`)

What the matter engine reads of the world: bricks of 16³ cells with an apron of one (18³, x fastest, then y, then z), 4 bytes
a cell: openness of the −x, −y, −z faces, air share. No weapon knowledge. `GameBlocks` (behind the engine's `MatterBlocks`)
moves them to the engine's origin. What the chunks do not tell (distant ground, kinds of ground, the two tags) the engine asks of `Land`;
ours is `OurLand`, given with `Surroundings`. Others use `ClientGas.open(level)`, `GasBricks.ask`/`take`/`release` and `ClientGas.read`
every frame.

## Law (`GasShape`, `CellPyramid`, `BrickCells`; without Minecraft)
- Levels are the engine's (`GasLevels` = `MatterGrid.ACROSS`/`UP`): 0.5 to 8 m cubes, then flat cells 16×8, 32×8, 64×16 m. A
  chunk section is computed in five kinds of units (1, 2, 4, 8, 16×8 blocks); the two coarsest levels join the last kind.
- A cell keeps one connected body of air, its largest; its air share counts only that body, so a sealed room is no air of a
  coarse cell. The openness of a cell of one block is the share of block lines (4 × 4) from centre plane to centre plane
  inside the bodies. Above that a face is the mean of the finer faces under it (the solver relies on it), a finer face
  counting only between cells of the two bodies: the plain mean leaks through a wall inside a coarse cell. So every open
  face is a real way between blocks and nothing shut leaks at any level (`closedBoxesNeverLeak`,
  `everyOpenFaceIsAWayBetweenBlocks`, `aFaceIsTheMeanOfTheFinerOnes`). Keep that proof when changing the law.
- The air byte's lowest bit is set where the cell's air belongs to the body its next coarser cell keeps (always on the
  finest and the flat levels): a brick newly made finer copies the coarse cell's matter only there (`birth.csh`), or a
  sealed room would be filled with the street's smoke. The same bit bounds the way back: a coarse cell averages the marked cells
  only (`restrict.csh`; dust on a roof came out in the room below; the little matter of the air left out goes with the fine
  brick), and nothing passes the side of a level into unmarked cells (`apart`, `adv_m.csh`). Write air through `MatterBlocks.air`, never as a plain byte.
- A doorway narrows a coarse face only where its wall stands at the face; a wall inside a cell is felt by finer cells.
- Half-block cells take their block's faces and air; the face in the block's middle is its lines passing from side to side.
- A cell has one number for all its air, so one that holds a room and the street puts the room's smoke into the street through any wall, and one wider than the room loses it. Hence `Rooms`: what is born under a roof
  (`MatterBlocks.covered`) keeps cells that hold its walls, 1 to 4 m, for as long as it holds matter: an upper bound in the one choice of cells (`MatterEngine.held` in `levelFor`), and a brick there is never "even". It costs
  some 20 to 30 bricks a small room (few fine ones, their parents and neighbours); all rooms have at most a fifth of the bricks, 12 of them, the nearest to the eye first, one over 200 m off for a minute. Only what is born in the room's own air asks for them, never a wave's patch or a wide source whose middle lies in its box; and in a great burst's dust only while an eye could tell its smoke from the air outside (`MatterEngine.shows`, `Rooms.SEEN`): a house in dust as thick as its own smoke parts nothing. A place refused for a room's sake counts as no
  shortage for the others (`denied`), but the slots it takes do: its smoke waits inside, without its push, until the bricks are there (`MatterEngine.closed`). So it does in a room past that share. A room in a world with a ceiling (its `height` is the floor) leaks as its cells do, and so does smoke that was in a room before it lost its bricks.
- 0 and 255 are exact (nothing, everything) for faces; any crack is at least 1.
- The picture has walls too (`within`, `march.csh`): a sample is not mixed with a cell behind a shut face, and a cell apart takes nothing
  of its parent. Without it an empty room shows the street's smoke on its walls while `held` answers 0: look at frames from inside, not only
  at numbers. `Brick.walls` spares bricks in the open the question.
- A source's `sight` (`source.glsl`) walks from cell face to cell face: samples along the line miss a shut door (13/16 of
  its cell is air) and walls of one block. A way too long to walk counts as shut for a source under a roof.
- A burst has to have room for its smoke and heat at its place (`Release.room`, by `MatterBlocks.room`: the air it sees), or it waits for its walls to go; design: "Air shut in". Under a ceiling at the place's own height the look round begins at the place (`above`), or a nook a block high is taken for the open sky.
- A source is laid out as if it stood in the open; under a roof (`Release.roof`) only what its place sees gets anything, or the jets and stems of a blast in a cave are born over the rock. A wave lifts dust only from ground with
  open air above (`wave.csh`), and of a burst under a roof only where its air comes to (`MatterBlocks.blown`): the map is of the land over the cave (`docs/design/matter/cave-wave.jpg`, before and after).
- What lies on hard ground once (`Front.once`) a wave takes from `Swept` as its map is read, cell by cell, so what it does not lift is never counted as gone. Whoever begins an event anew gives back what its wave took (`Matter.retell`), and a wave that was over before the engine met it has taken its dust unseen (`Share.unseen`). Never keep such an account outside the engine: it would have to guess where the wave came. Check: `run.sh swept`.

## Blocks (`BlockGas`)
- A block vanilla renders as a full cube holds wholly (mud and soul sand too, whose collision is lower); else its collision
  shape in an empty world, voxels of 1/16, a voxel touched at all is solid. Blocks of dynamic shape run their mod's code:
  only on the worker, and a failing one is taken as full if it hides its neighbours, else as air. Tags `matter:gas_passes` (leaves, fences,
  bars, grates, scaffolding) and `matter:gas_holds` (powder snow: empty collision). Fluids have no collision and still hold:
  sources and waterlogged blocks wholly, a stream up to its height.
- Not seen: Sable craft (their blocks are in a distant plot), entities, moving pistons. Whoever knows such a body gives it to the engine (`Matter.add(Solid, Motion)`, `matter.md`).

## Provider (`GasBricks`, `ClientBlocks`, `ClientGas`)
- The game thread copies palettes only (the client's sole writer of them); shapes, cells and bytes are the worker's, one
  thread in sending order. `sent` and `outdated` list what the worker holds
  as it is now and as it was, released bricks' sections included until freed; open air is not sent. Mixed sections and
  assemblies queued stay under `BACKLOG` (solid sections and freeing are not counted: they take microseconds), so a change
  is not behind a first read of a town.
- Distant ground is without its towers (`OurLand.low`) while no other mod draws the land beyond the chunks (`SceneDepth.landBeyond`): dust goes round a tower, and
  one that is not drawn is a hole with the sky in it.
- The frame budget bounds reading, freeing and distant ground; noting changes and ordering waiting bricks always run whole.
- Changes come from `ClientLevel.setBlocksDirty` (the engine's own mixin, `BlockChangeMixin`): it runs after the chunk holds the state and also for the player's
  predicted changes and their rollback, which `setServerVerifiedBlockState` misses or precedes. Whole chunks: `ChunkEvent.Load`.
- Bricks are read changed ones first, then fine before coarse, then near before far; one of the flat levels is assembled at
  most every `COARSE_PAUSE` frames, since every arriving chunk touches it.
- An absent chunk is solid below `Land.far` (ours: `TerrainTiles.dustGround`, else `height`), else the surface of the nearest loaded chunk toward
  the player, and is read when it arrives; a
  section read from blocks keeps them when its chunk leaves (`grounded` tells which stand on ground; new block tags reread
  all). `far/GroundChanges` only queues columns; their heights are compared a few a frame.
- Published bytes are shared and never written.
- While a great burst is on its way every surface round it is asked, 1 km all of them and farther the points of the wide bricks (`GameBlocks.await`, `Spiral`), and holds until its ground changes.
- Surfaces of absent chunks (`FarTops`) go with the change that names them; only those borrowed from a chunk held are asked anew, 2 s after a change. All of them went at the first change after a quiet time, the flash.
  Of much land what nobody has asked for in two minutes goes too (`LATELY`), longer than a missile flies.
- Nothing is asked of the world twice: surfaces of loaded chunks are kept until a block of their column changes (a chunk sent again: `Land.surface`, ours `SectionMarks.surface`, says which columns; a flash sends a whole town again with the same heights), kinds and solidity of blocks
  until the tags do (`ClientGas`). Asked anew at every step they were most of what the engine took of the render thread over a town.
- `GameBlocks` answers at once: a brick not read yet stands on the first surface of each column, and `reread` names it when
  its blocks arrive. `-Dmatter.exact` waits for them.
- Check: `tools/matter_lab/run.sh walls <out> place=cave|house|tunnel|stairs rock= size= hole= tnt= coarse=` (what of a blast is outside, by true blocks; `limit=0` fails on any);
  `tools/client_scenario.sh matter-blocks [lss|voxy]` (cost per brick, 2000 bricks, ticks to new bytes, known heights); in the engine `INCOMING_MATTER=exact tools/sandbox.sh start`;
  matter held in boxes of the world `INCOMING_MATTER_PROBE="room=x0,y0,z0,x1,y1,z1;…"` (`[probe]` lines of its log); a joiner against a
  client that saw the strike: `tools/matter_lab/run.sh late <out> age=30,300 weapon=shahed`.
