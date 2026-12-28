---
paths:
  - "mod/effects/src/destruction/**"
  - "mod/effects/src/test/java/ua/zentix/destruction/**"
  - "probe/destruction-law/**"
---

# Destruction (`mod/effects/src/destruction`)

All that happens to blocks: what breaks, what loses its support, the fall as real rigid pieces, the pile. Borders and calls: `docs/design/modules.md`.

## Parts
- `api/Destruction`: what others call. `cells(window)` for the laws; `open(level, at, cause)` → `remove`…, `close`; `weakened`, `falls`, `finish`; `sweep` for a wave far away, where only glass gives way.
- `law/`: pure, no game classes, any thread. `Break` (a wave or gas on one block), `Opening` (a charge that touches), `Frame` (support), `Fall` (the end of a fall without motion).
- `run/`: the running fall, no game classes. `Collapse` steps it at 1/60 s; `Track` turns a tick into bytes, `Shown` reads them on the client, both go on between by `Flight`. `Physics` loads Jolt, only `jolt/` names it.
- `game/`: `Wreck` one running fall in the world, `Falls` all of them, `Seen` its window, `Materials` the base's facts as the laws read them, `Panes` the far glass.
- `client/`: `FallsShown` (pieces), `PieceMesh`, `Struck` (dust and sound of blows), `InTheWay` (big pieces as walls to smoke).
  A piece of a house is hollow to smoke: floors and walls are boxes of their own, eight a body, as many bodies as it takes; past `InTheWay.MANY` bodies a new piece is one coarse block. One that breaks up in the air vanishes (`Scene.vanish`), one that comes to rest is removed when its blocks stand (`Scene.remove`).
  A block's model is asked for its place before the first block of a tick goes (`One.told`) and keeps the answer on its way: char, a frame's filling, joined pictures. Without it a burnt wall turns clean as it falls (scene `charred`). A quad's own colour and full light count too.
- What a first fall draws is drawn once before it, unseen (`client/FirstDraws`): pieces go by the game's own programs for blocks, which standing blocks do not use under Sodium, and a driver holds the frame at a program's first draw.
  So are cracks on blocks and bits of blocks. A new way of drawing pieces joins it (`KINDS`). A piece a thousandth of a millimetre big is drawn there some hundred times, into the real buffers: code compiled for a stand-in is thrown away at the first real one.

## Laws
- No building types, no scripts, no special cases: a wrong fall means a wrong law or a wrong `Material`. Tuned against `FallTest`'s buildings and `probe/destruction-law/gallery`, which must all still hold after a change.
- `Frame` has two laws of strength. Load: how much a bond carries (`give`). Reach: how far a block is from what holds it, up and down free, sideways by the material and the height of the run it is in (`sag`, `REACH`); a span too long, and longer than it stood, goes whole. Boards and brick reach four blocks, concrete and logs six, glass, which bears itself alone, seven; a shorter `REACH` lets one mined block bring down an igloo. Without the second a light roof stands on posts at any distance. A term for bending inside the load (load times its way) is no way to do it: failures then run through a whole block of flats.
- `Break`: a pulse that outlasts the plate's own movement (a nuclear wave, a gas explosion) takes the whole plate, a short one only
  what it is strong enough for around it. Natural ground supports whatever is built into it, however the two materials differ.
- A fall that weakening (heat, water) began takes no chunk ticket: a fire that loaded the chunks round it would burn on into them.
- Only what was touched falls: `Frame` takes the state before the event as the measure, so a player's building that breaks the rules stands until it is hit. Balance too (`askew`): a part topples only when the event left it clearly worse than it stood.
- Natural material is ground where it is deep or goes on into deep land, as a cave's roof does (`Frame.Ground`); a floor or a roof of plain stone is a part of the building. Land that floated before the event is its own ground (`island`). No bond starts above its own limit.
- A hole or a crater is measured in metres of the world along the face and in metres of the material only into it: a block of a thin wall is still a metre wide.
- A block that bent and held keeps its strain (`Break.strain`, `game/Cracks`, saved with the chunk, worn as the game's own cracks); it weakens the block for the next blast, not for the support law, whose bonds stand too close to their limits.
- Contact: a hole is as wide as the charge breaches deep (FM 5-250), in natural stone too where the way out is covered; only a way out into the open is held to a narrow cone, or slopes would blow out sideways. A charge in the ground opens a cellar on any side of it. One gone into a plate opens at least what it would lying on it, counted from the face, until it has left that plate (`aChargeInAFloorOpensNoLessThanOnIt`).
- A charge deep in a mass (`Opening.contact` with `deep`): a hollow, the broken ground fills it from below (`BULKING`), what is left is how far the ground over it sinks. `Opening.sinks` tells that depth to the picture (`BuriedBlast.subsides`): one law, never a second number. Those columns are `Removals.loosened` and go on by `Destruction.Event.loosen` (or `take`): ground in its place without side bonds (`Cells.loosened`), so `Frame` drops it with what stands on it, whole blocks kept (`Stuff.kept`). Crowns are followed over edges as well as faces: players lay leaves corner to corner.
- Round the hollow (`Opening.jolt`): rock and masonry within `GROUND` radii of it go to rubble where they stand (`Removals.ground`, `Materials.ground`, written by `Destruction.grind` before the event opens, so its fall sees them so), and roofs of caves come off, the rarer the farther.
  Up to 4 000 blocks in one tick: 9 ms, 31 the first time.
  Cobbles walled in on all sides that go on, up or sideways, into other ground are land (`Materials.of(window, …)`): else the rock over the ground zone counts as part of the house on it, which then falls or stands by chance. Read cells of a window that way, never by the block alone.
- Items: a block ground to bits leaves one by the share its event gives (`Destruction.open(…, items)`): an ordinary explosion's own rule (all, or 1/radius with decay), strikes and ordered charges a quarter (`Wreck.DROPS`); of joined events the largest. Ore always does.
- Far glass is written plainly, without a fall, unless something stood on it: a quick look finds what is joined to nothing below the glass (`Panes.rests`), its neighbours' glass counted in, `Fall.after` then answers for that chunk, one building at a time (it takes 20 to 200 ms of the threads falls share), and it goes by an event (a greenhouse, a floor on glass). `Panes` looks at loaded chunks only, from the middle outwards, and breaks what open air touches within 8 blocks, when the wave comes. Glass inside houses is the business of the near wave. A refused write is no error: a claim keeps its windows. Shards and sound are of a house front, not of a pane.
- What a blast throws: the air holds light pieces back (`Piece.drag`, the same sum in `Flight` on both sides), the harder a block is thrown the rarer it leaves
  a heap (`Collapse.TORN`), that heap leaves no faster than `WHOLE` (the rest of the blow went into breaking it; bits keep their speed), and one that hits something at such a speed along the ground goes to bits; else single blocks roll on for hundreds of
  metres (`aBlockBlownOutDoesNotFlyFar`). A fall from a height is not a throw: it keeps its rubble.
- Dust and sound come from `Collapse.Blow`, the energy lost in a contact, never from a guess at how a house falls. Every place that takes energy from a piece adds a blow, once. Dust takes only the part that broke something (`Blow.broke`): a block that bounces on whole gives a tenth, or skipping blocks draw strips over the grass. A block torn out by an event breaks there and then: its blow has no sound of its own (`Collapse.remove`), and thrown soil gives none, the crater's dust is the blast's. One limit for all, `FINEST`. Too much dust looks like a source in an empty place: it stands behind what is left of the house, out of the wind, and is drawn out of there long after the last piece has landed.

- Strength of house walls is set by whole houses, not by a wall alone (`FacadeTest`, Jarrett): between floors and cross walls a front is several times stronger than the same wall free. One block of brick or stone is a wall 0.25 or 0.30 m thick; its heap is larger than that, for the look.

## Threads and order of a tick
- `Wreck.order` starts the laws on a background thread after the tick, `collect` takes the result in the next one; in between nobody else touches `Collapse`, `Track` or `look`. Calls from the server thread go through `orders`.
- `ServerTickEvent.Post`: `Falls.tick` (HIGH) tells the players, then the budget's lane writes blocks in portions, then the base tells who began to watch. The client takes the blocks out itself when it is told, so a piece and the hole appear in one frame however late the blocks are written.
- The load of a large building is worked out in portions (`Frame.step` with `work`): pieces in the air do not wait for it, or a tower of 67 000 blocks falls in slow motion. What changes the building in between starts it anew, a press waits for the next one. The server thread never waits for the laws: a newcomer is told on a tick when they are done (`Wreck.whole`, null until then).
- What the front knocks out is told before the long look at what stood on it (`Collapse.due`, `wait`): a look at a big house takes ticks, and the blocks would hang in the blast.
- A fall lives on for a while and later events join it, so the world is looked at anew for them (`Wreck.refresh`, `Collapse.refresh`): a cell the fall has changed keeps the fall's answer only while the change waits to be written (`owed`) or the world shows the same.
- A fall keeps the chunks round it that are in memory (`Falls.hold`, one level-33 ticket each): it loads nothing and makes nothing tick, or a ticking block beside a chunk still being made would stall the server.
- Until the postponed look the frame does not step: it still counts the blocks that are gone and would let them fall a second time (`inASalvoEveryBlockFallsOnce`). A refresh knows the fall's own rubble by the block it was laid as, not by its strength: slabs and sunk ground differ from what they were (`rubbleFallsOnAfterANewLookAtTheWorld`).
- A block of an event that is not as the shot shows it, and not by this fall, makes the shot and the tick's shared copies stale (`Wreck.doubt`, `BlockWindow.stale`): a place built and hit in one tick.
- A change carries what must stand in the place: another block there belongs to whoever put it, it is left alone. A block the world did not give up is `lost`: it neither lies down nor leaves an item, or it would be doubled.
- Two events in one house are one fall whoever began them, unless claims answer the two causes (player, what exploded) differently: two falls would each let the same blocks go.
- Neighbours hear of the holes when the queue is empty: earlier, a torch or sand would act on a half-gone wall.
- Craft (`game/Crafts`, `run/Hull`): one near the pieces is a body of its own in the physics, set anew every tick where Sable has it and held there by the ground it lies on. The speed the pieces gave it goes back to Sable (`Craft.push`),
  its blocks under a blow break by the same load as standing ones (`Hull.press`, `Hold.crush`). Rubble lies in the world's cells, so what comes to rest on a craft or in it goes to bits (`Collapse.caught`), and is looked at again when it is written (`Wreck.lifted`). A piece that touches a craft rests when it stands or goes as the craft does: one under way carries it along, one that pushes in vain slides on it. Its blocks are read anew every second and soon after a blow: Sable may have made two of it.
- A block with contents is `spills()`: it never lies in the pile, its things fall out before it is removed.
- Rubble never comes to rest inside a body: whoever is there is lifted on top of it, and where there is no room over it the block is an item instead (`Wreck.lifted`).
- One cell holds one thing, for a running fall as for the world: rubble crushes grass or a torch where it comes to rest, leans on a fence or a crown, and goes to bits if it comes down right on one (`Collapse.settle`). Rubble the world would refuse must not lie for the fall either: the fence under it would then never be told to go (`rubbleCrushesGrassAndLeavesAFence`).
- What is in the air is saved with the chunk its hole is in (`game/Aloft`, by the run of the server): after a crash or a kill it lies down where it stood when that chunk is loaded, one chunk a tick. A block leaves the list when it lies, goes to bits or was refused (`Wreck.landed`): a new way for a piece to end must say so, or it is doubled (`whatFallsIsNotLostInACrash`). Chunks are saved each at its own time, so a crash right after a block crossed a chunk border may still double or lose that one.
- An event is ended (`finish`) before the server saves for the last time: nothing may be left in the air.
- `taken()` empties the lists of a tick; a block at rest must not leave again before it (`fresh`), or client and server count different blocks.

## Checks
- `./gradlew :effects:test`, `./gradlew runPartsTest` (falls in a real world; it ticks far faster than 20 a second; `LAB_NO_PHYSICS=true`: as on a machine without the library; without `-PwithSable` there is no Sable and the tests of craft pass over), `LAB_BENCH=<n> ./gradlew runPartsServer` (ticks with n nine-storey blocks falling at once; with `LAB_HITS=<m>` m charges of 50 kg at the front of each, one every other tick; `LAB_BUILDS`, `LAB_BUILD`: a building of people instead; it makes a flat world of its own, in an ordinary one the houses stand in rock; the line "Fall … late" says how far the laws were behind; how much falls differs by half between runs),
  `tools/lab_film.sh <scene>` (a clip of a `LabScene` at true speed, however slow the machine).
- What people really build: a folder of structure files (`.nbt`, never committed: they belong to their authors; structure mods carry hundreds, flats of the
  nineties to towers of 67 000 blocks) in `LAB_BUILDS=<folder>`: `runPartsTest` strikes each with one charge of 50 kg and nine more, prints what is left and fails
  on what hangs; `LAB_BUILD=<name> tools/lab_film.sh build` films one.
