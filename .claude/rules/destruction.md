---
paths:
  - "mod/effects/src/destruction/**"
  - "mod/effects/src/test/java/ua/zentix/destruction/**"
  - "probe/destruction-law/**"
---

# Destruction (`mod/effects/src/destruction`)

Calls: `docs/design/modules.md`. Players have `Frame`; the engine's law of support, `Stand` (`laws.md`), waits behind `-Plaw=new`. Flight, landing and dust are one for both.

## Parts
- `api/Destruction`: what others call. `cells(window)`; `open(level, at, cause)` → `remove`…, `close`; `weakened`, `falls`, `finish`; `sweep` for far glass.
- `law/`: pure, no game classes, any thread. `Break` (wave or gas on a block), `Opening` (a charge that touches), `Frame` (support), `Fall` (the end of a fall without motion).
- With the engine what falls is its to say (`api/Support`, `laws-world.md`).
  A great piece of its (`Collapse.guests`) is stopped no harder than what it is caught on bears (`yields`): its foot and loose pieces under it are crushed, and what is joined too weakly for its weight breaks off (`law/Carried`).
- `run/`: the running fall, no game classes. `Collapse` steps it at 1/60 s; `Track` turns a tick into bytes, `Shown` reads them, both by `Flight`. `Physics` loads Jolt, only `jolt/` names it.
- `game/`: `Wreck` one running fall, `Falls` all of them, `Seen` its window, `Materials` the base's facts as the laws read them, `Panes` the far glass.
- `client/`: `CracksShown`, `FallsShown` (pieces), `PieceMesh`, `Struck` (dust and sound of blows), `InTheWay` (big pieces as walls to smoke).
  A piece of a house is hollow to smoke: floors and walls are boxes of their own, eight a body, as many bodies as it takes; past `InTheWay.MANY` bodies a new piece is one coarse block. One that breaks up in the air vanishes (`Scene.vanish`), one that comes to rest is removed when its blocks stand (`Scene.remove`).
  A block's model is asked in the world as it was before those that leave with it went (`Before`) and keeps that look: char, a frame's filling, joined pictures.
- What a first fall draws is drawn once before it, unseen (`client/FirstDraws`): pieces go by the game's own programs for blocks, which standing blocks do not use under Sodium, and a driver holds the frame at a program's first draw.
  So are cracks and bits; a new way of drawing joins (`KINDS`).

## Laws
- A wrong fall means a wrong law or `Material`, never a special case. `FallTest` and the gallery there must hold.
- `Frame` has two laws of strength. Load: how much a bond carries (`give`). Reach: how far a block is from what holds it, up and down free, sideways by the material and the height of the run it is in (`sag`, `REACH`); a span too long, and longer than it stood, goes. Boards and brick reach four blocks, concrete and logs six, glass, which bears itself alone, seven.
  What stood past its reach by two holds falls with one (`Frame.spanned`, `overhangs`); a thin link is no hold (`JOINS`), nor the next span behind the pier (`lonely`), a long span's stub has half (`STUB`). A half that hangs on the end of the look alone calls for a look to the other pier (`Frame.halves`).
- A span breaks where its hold was lost (`Frame.breaks`), not everything on the same foot: a floor without its far wall goes whole, one beside it stays.
- Storeys over a hole share its load: posts are stiffer than floors (`UPRIGHT`), or the hole climbs through the tower; side bonds have a share to spare. `UPRIGHT` and `SHEARS` go together: too much and a house stands over a pit half its size, too little and a hole in a floor fells a tower.
- `Break`: a pulse that outlasts the plate's own movement (a nuclear wave, a gas explosion) takes the whole plate, a short one only
  what it is strong enough for around it. Natural ground supports whatever is built into it.
- A fall that heat or water began takes no chunk ticket: a fire would load the chunks round it and burn on.
- Only what was touched falls: `Frame` measures by the state before the event, so a player's building stands until it is hit. Balance too (`askew`).
- Glass, doors, carpets bear only what nothing else bears (`Frame.IDLE`, `slight`), hold what has no other hold, or lets go when a front of them is gone (`BARED`), make no beam deeper: a house without its far windows is the house it was, a roof on glass walls goes with them.
- Bonds are judged only by a load that is worked out (`noBondIsJudgedByHalfALoad`): what is missing of it looks like overload. Never cut the rounds short (`Coarse`: tens).
- A building bears one moment at a time (`Frame.waits`, `PAST`): what strikes it while a load is worked out waits its turn.
- A look goes over whole columns first, along paved ground one block at most: with `MOST` reached, streets are left out, not a tower's top. A cave's roof, each block under its own rock, it follows only near the hole (`Frame.ROOF`): a mountain's are one skin of 100,000 blocks. Where it ends the rest holds only if that stands itself (`beyond`); a second look measures the building as it stood when the fall began, with what the first did to it (`Frame.suffered`, `Collapse.began`), or towers fall of themselves. What hung in the air before is held once in every `HELD` blocks. Two falls side by side look again at rest (`Falls.tick`).
- Sand, gravel and powder beside a change of ours (`base/inside/Grains`): the game drops them at any change beside them, each that falls sets off the next, and maps hang streets and roofs of powder in the air. What we change lets go only what stood on it. A part that changes blocks past `BlockWriter` does it in `BlockWriter.changing`.
- Ground is ground by its place, never by its material: natural blocks that go down into the land, or beside themselves, as a cave's roof, unless they are a narrow piece among built blocks (`Frame.Ground`). A mass of stone that something built carries is a part of the building, however thick; one that nothing carries is its own ground (`floats`, `island`). No bond starts above its own limit.
- A fall ends only when all it touched stands (`Collapse.settled`, `Frame.hangs`): what is beside a place it emptied must have a way down to the land as the world is now, for the frame never lets go what it took for ground. What has none, and had one before the event (`Collapse.first`), comes down, that alone.
- A hole or a crater is measured in metres of the world along the face and in metres of the material only into it: a block of a thin wall is still a metre wide.
- A block that bent and held keeps its strain (`Break.strain`, `game/Cracks`, saved with the chunk, told with it and once when it changes, `cracksAreToldOnce`); it weakens the block for the next blast, not for the support law, whose bonds stand too close to their limits.
- Contact: how deep a hole goes is counted in metres of material, never in blocks (`aWallOfThinBlocksIsCountedByItsMaterial`; sheets piled solid end at `Opening.LONGEST`). It is as wide as the charge breaches deep (FM 5-250), in natural stone too where the way out is covered; only a way out into the open is held to a narrow cone, or slopes would blow out sideways. A charge in the ground opens a cellar on any side of it. One gone into a plate opens at least what it would lying on it, counted from the face, until it has left that plate (`aChargeInAFloorOpensNoLessThanOnIt`).
- A charge deep in a mass (`Opening.contact` with `deep`): a hollow, the broken ground fills it from below (`BULKING`), what is left is how far the ground over it sinks. `Opening.sinks` tells that depth to the picture (`BuriedBlast.subsides`): one law, never a second number. Those columns are `Removals.loosened` and go on by `Destruction.Event.loosen` (or `take`): ground in its place without side bonds (`Cells.loosened`), so `Frame` drops it with what stands on it, whole blocks kept (`Stuff.kept`). Crowns are followed over edges too: players lay leaves corner to corner.
- Round the hollow (`Opening.jolt`): rock and masonry within `GROUND` radii of it go to rubble where they stand (`Removals.ground`, `Materials.ground`, written by `Destruction.grind` before the event opens, so its fall sees them so), and roofs of caves come off, the rarer the farther.
  Cobbles walled in on all sides that go on into other ground are land (`Materials.of(window, …)`): else the rock over the ground zone counts as part of the house on it, which then falls or stands by chance. Read cells of a window that way, never by the block alone.
- Items: a block ground to bits leaves one by the share its event gives (`Destruction.open(…, items)`): an ordinary explosion's own rule (all, or 1/radius with decay), strikes and ordered charges a quarter (`Wreck.DROPS`); of joined events the largest. Ore always does.
  Past `Wreck.PLENTY` blocks of a kind in one fall the next leaves its things ever more rarely (a quarry blown up in one go included): a house is given back whole, a tower does not bury the server, which pays for every item on the ground in every tick of its five loaded minutes.
  All of it goes on heaps (`game/Leavings`), one that grows of a kind for a square of 32 blocks and for all falls there. One that lies still (`game/Heap`) skips the game's turn until its place changes, twenty ticks at most: it is told by what bears it and what is in its cell, what else must wake it goes into `Heap.rests` (`aHeapAtRestIsStillAnItem`). What blocks drop by themselves while a fall writes (carpets, torches, `Falls.gather`) goes there too, by the same share; a block with an inside,
  what was in it, and a thing with components of its own always whole. Not gathered: what drops later, by a tick of its own or as powder that comes down badly. New drops go through `Leavings.lay`.
- Far glass is written plainly, without a fall. What it alone held then comes down by `Collapse.unheld`: only what has no way to the land. Never give it to the law of support: that judges the whole house (`barsFallWithFarGlassAndTheHouseStands`). `Panes` looks at loaded chunks only, from the middle outwards, and breaks what open air touches within 8 blocks, when the wave comes. A refused write is no error: a claim keeps its windows. Shards and sound are of a house front, not of a pane.
- What a blast throws: the air holds light pieces back (`Piece.drag`, the same sum in `Flight` on both sides), the harder a block is thrown the rarer it leaves
  a heap (`Collapse.TORN`), that heap leaves no faster than `WHOLE` (the rest of the blow went into breaking it; bits keep their speed), and one that hits something at such a speed along the ground goes to bits; else single blocks roll on for ever
  (`aBlockBlownOutDoesNotFlyFar`). A fall from a height is no throw.
- A tower without its foot is out of the world at once but stands on its rubble for half a minute, so a nuclear wave strikes the pieces of falls too (`Collapse.gust`, from `BlastFront.advance`).
- Dust and sound come from `Collapse.Blow`, the energy lost in a contact. Every place that takes energy from a piece adds a blow, once: a crumb adds only what its piece has not told (`Piece.told`). Energy becomes dust in `client/Rubble` alone. Dust takes only the part that broke something (`Blow.broke`): a block that bounces on whole gives a tenth, or skipping blocks draw strips over the grass. A block torn out by an event breaks there and then: its blow has no sound of its own (`Collapse.remove`), and thrown soil gives none, the crater's dust is the blast's. One limit for all, `FINEST`.

- Strength of house walls is set by whole houses, not by a wall alone (`FacadeTest`, Jarrett): between floors and cross walls a front is several times stronger than the same wall free. A block of brick or stone is a wall 0.25 or 0.30 m thick; its heap is larger, for the look.

## Threads and order of a tick
- `Wreck.order` starts the laws on a background thread after the tick, `collect` takes the result in the next one, or as they end if a tick has found them at work (`goesOn`: else 55 ms of laws are half speed); in between nobody else touches `Collapse`, `Track` or `look`. Calls from the server thread go through `orders`.
- `ServerTickEvent.Post`: `Falls.tick` (HIGH) tells the players, then the budget's lane writes blocks in portions, then the base tells who began to watch. The client takes the blocks out when told. What is drawn: `falls-drawn.md`.
- The load of a large building is worked out in portions (`Frame.step` with `work`): what is in the air does not wait. What changes the building meanwhile starts it anew, a press waits.
  Nor is a great one taken in anew for every late charge (`Collapse.PACE`, `owes`): the frame loses at once what it had of what went, the rest waits; and its load rests as long as it took (`Frame.rest`).
  `Poise`, `Reach` and the way to the ground (`Footing`) are asked again only of what a cut changed: what changes `on`, `here`, `left` or `touched` tells its blocks (`frayed`);
  a write of `on`, `stiff` or `fixed` past `cut`, `take`, `give` begins all anew (`poise`, `ways`, `footing` null, `stale`), as `inherit` does (`KeptTest`).
  What is ground hangs on the order it is asked in (`Ground.run`, `ways`): a new question gets a `Ground` of its own.
  Speed alone keeps every fall to the last bit: the digest of `LookBench` (`Collapse.WORK` is none). What moves it is judged over seeds (`-Dseed`) and many holes (`-holes:<n>`),
  with exact loads (`KNOWN` 1e-9: it is a share of the whole look).
  Keep nothing only in a load's arrays (`Frame.fill`: they go in quiet) or in `Scratch`, a thread's room for one question. A look takes the arrays of the last one (`Store`, `Frame.leave`): count by `n`, never by `.length`.
  Newcomers are told between two jobs (`Wreck.whole`).
- What burns mostly carries nothing: a block `law/Bearing` calls idle (it must be so by `Frame` too) starts no look. For the rest a look 16 blocks wide (`Collapse.stands`), one for each fire, says whether all stands; it leaves out what hangs under its own rock (`Frame.near`), and where the building goes on past it a yielded bond or a part that hangs on its end alone (`Frame.leans`) calls for the wide one. Kept (`nearby`) while the cells it read are as they were; then a wide one decides by how it stood before.
  Never for a blast: it misses one fall in a hundred. Blocks out of the frame wait for the next look (`weak`, `asked`). Falls of fire where nothing moves yet work one at a time, after those of events (`Falls.order`).
- Large falls share the laws' threads (`Cores.laws`), blasts and falls by turns (`base/inside/Turns`), one alone has help while a core is free (`law/Split`, `Cores.room`; bench: `raid100`): the game's threads for our loops, Jolt's for its step. Work is cut by its size and joined in order: how many help changes only
  how late a fall is (`aFallIsTheSameWithAnyNumberOfThreads`), while Jolt's buffers hold; a part changes only its own and reads no cells: `Seen` is one thread's.
- An error lays all down (`Wreck.settles`).
- What the front knocks out is told before the long look (`Collapse.wait`), or it would hang in the blast.
- For later events the world is looked at anew (`refresh`): a cell the fall has changed keeps its answer only while the change waits to be written (`owed`) or the world shows the same.
- A fall keeps the chunks round it that are in memory (`Falls.hold`, one level-33 ticket each): it loads nothing and makes nothing tick, or a ticking block beside a chunk still being made would stall the server.
- Until the look (`due`) the frame does not step: it would let blocks that are gone fall a second time (`inASalvoEveryBlockFallsOnce`). A refresh knows the fall's own rubble by the block it was laid as, not by its strength: slabs and sunk ground differ from what they were (`rubbleFallsOnAfterANewLookAtTheWorld`).
- A block that is not as the shot shows it, and not by this fall, makes the shot and the tick's shared copies stale (`Wreck.doubt`, `BlockWindow.stale`): a place built and hit in one tick.
- A change carries what must stand in the place: another block there is somebody's and is left. A block the world did not give up is `lost`: it neither lies down nor leaves an item, or it would be doubled.
- Two events in one house are one fall, unless claims answer the two causes differently: two would each let the same blocks go.
- Neighbours hear of holes once the queue is empty, or sand would act on a half-gone wall.
- Craft (`game/Crafts`, `run/Hull`): one near the pieces is a body in the physics, set anew every tick where Sable has it. The speed the pieces gave it goes back to Sable (`Craft.push`),
  its blocks under a blow break by the same load as standing ones (`Hull.press`, `Hold.crush`). Rubble lies in the world's cells, so what comes to rest on a craft or in it goes to bits (`Collapse.caught`), and is looked at again when it is written (`Wreck.lifted`). A piece that touches a craft rests when it stands or goes as the craft does: one under way carries it along, one that pushes in vain slides on it. Its blocks are read anew every second and soon after a blow: Sable may have made two of it.
- A block with contents is `spills()`: it never lies in the pile, its things fall out before it is removed.
- Rubble never comes to rest inside a body: whoever is there is lifted on top, and without room there the block is an item (`Wreck.lifted`).
- One cell holds one thing, for a running fall as for the world: rubble crushes grass or a torch where it comes to rest, leans on a fence or a crown, and goes to bits if it comes down right on one (`Collapse.settle`). Rubble the world would refuse must not lie for the fall either (`rubbleCrushesGrassAndLeavesAFence`).
- What is in the air is saved with the chunk its hole is in (`game/Aloft`, by the run of the server): each block with how its piece flew then (`Wreck.way`); after a crash all of one fall goes on together from its own middle (`Falls.resume`: in parts it fells houses far off; without the physics it lies down where it stood). What stood in the places it has changed is saved till its end: the building is judged by that (`Collapse.resume`). A block leaves the list when it lies, goes to bits or was refused (`Wreck.landed`): a new way for a piece to end must say so, or it is doubled. A crash as a block crosses a chunk border may double or lose it.
- An event is ended (`finish`) before the last save. First goes what will not stand, then the rubble on it, then what flies; rubble is told from the cell it lay in (`leftX`), or the world refuses the change.
  The stop waits `Falls.patience` for the laws, then lets that fall go: `halted` ends them at the next cell they read (`Seen.at`), and what the world had given up (`aloft`) goes to bits
  (`aFallWithoutEndLetsTheServerStop`). A new law reads its cells through `Seen` or has its own bound.
- A window can close under a running fall (a chunk leaves, a claim): rubble there stays, all round it is `UNKNOWN`, solid at every height. Ways up and down a column go through `law/Column`, which ends at what is unknown; a piece without a known place goes to bits
  (`rubbleAtTheEdgeOfWhatIsKnownIsNotClimbedForEver`).
- `taken()` empties the lists of a tick; a block at rest must not leave again before it (`fresh`), or client and server count different blocks.

## Checks
- `./gradlew :effects:test -PallTests`, `./gradlew runPartsTest` (falls in a real world; `LAB_NO_PHYSICS=true`: as on a machine without the library; `-PwithSable`: the tests of craft too), `LAB_BENCH=<n> ./gradlew runPartsServer` (ticks with n nine-storey blocks falling at once; with `LAB_HITS=<m>` m charges of 50 kg at the front of each, one every other tick; `LAB_BUILDS`, `LAB_BUILD`: a building of people instead; how much falls differs by half between runs),
  `LAB_HEAVY=corner|tower|five|city|cottage ./gradlew runPartsServer -PwithSable -PwithLithium` (lab/Heavy: lived-in houses blown up beside two walking players; ticks, items, memory),
  `tools/lab_film.sh <scene>` (a clip of a `LabScene`).
- More scenes: a city, `LAB_CITY=<blocks of TNT>` (`lab/City`; `LAB_CELLAR=true`, `LAB_HEAPS`); furniture burning in a town, `LAB_BURNT=<pieces>` (`lab/BurntTown`); a wooden tower, `LAB_BLAZE=<storeys>`, mines in caves, `LAB_MINE=<mines>` (`lab/Ablaze`; without a server `MineBench`).
- Why did it fall: `-Dzentix.falls.why=true` on the server (`LAB_WHY=1` in the runs) logs what the events took and every part let go, and by what: `gone` (what held it was taken), `load`, `blow` (something lay or fell on it), `reach` (too far from a hold), `balance`.
- What people really build: structure files (`.nbt`, never in git) in `LAB_BUILDS=<folder>`: `runPartsTest` strikes each with one charge of 50 kg and nine more and fails on what hangs; `LAB_BUILD=<name> tools/lab_film.sh build` films one.
