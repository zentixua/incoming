---
paths:
  - "mod/src/main/java/ua/zentix/incoming/nuclear/world/{FlashFaces,FlashScorch,ThermalShadow,ScorchedBiomes}.java"
  - "mod/src/main/java/ua/zentix/incoming/nuclear/world/{Kindling,NukeFires}.java"
  - "mod/src/main/java/ua/zentix/incoming/nuclear/world/{NuclearWorld,RuinPlan,RuinPlanner,RuinContext,ScarQueue}.java"
  - "mod/src/main/java/ua/zentix/incoming/nuclear/world/FlashRehearsal.java"
  - "mod/src/main/java/ua/zentix/incoming/client/{FlashSections,KeptSection,FlashBurn,BurntChunk,BurntAhead,sodium/FlashUploads}.java"
  - "mod/src/main/java/ua/zentix/incoming/mixin/{client,sodium}/Flash*.java"
  - "mod/src/test/java/ua/zentix/incoming/client/FlashSectionsTest.java"
  - "mod/src/test/java/ua/zentix/incoming/nuclear/world/{FlashScorchOrder,PlanCurrent,ThermalShadow}Test.java"
---

# What the nuclear flash leaves on the world

Ruins, plans and their order: `nuclear-world.md`. Fires in general: `fire.md`.

## Ground trace and light (laws: `docs/design/nuclear-ruins.md`)
- Slope gain (`incidence`, ≤ ×2.5) is for scorch, plants and biomes only, never ignition (with a fixed exposure it lit
  fires far beyond the law: `ThermalModelTest`). Noise depends only on seed and position (`NuclearWarhead.geometry`;
  `scorchSameForAnySeed`), so every plan kind is equal.
- `RuinPlanner.scorch` feeds distant DH LODs (`FarLods.scorch`) to `scorchReach`, nearest first; it equals ruins where
  nothing broke (`scorchWithoutRuinsSameAsRuins`: detonate over the platform's own corner, else light crosses other
  platforms). Glass and trees in LODs stand until load.
- `ThermalShadow` (DESIGN-nuke §3.4): source is the ball at maximum radius, never `d.burst()` (a surface burst grazes
  every ray). Plans take occluders only from their own window (`Grid.shadow`); terrain beyond is not an occluder
  (approximation, Artem 18.11.2026). Never use a detonation-wide height map: it depends on what was loaded
  (`lightTraceIgnoresTerrainBeyondThePlanWindow`). Direction: `ThermalShadow.aim`; a body's line
  (`NuclearWarhead.seenShare` → `eyeLine`) projects every sample from the eye.
- `FlashFaces`: the layer belongs to the queue's detonation passed to `apply`, never `ctx.d` (prebuilt: ID −1, time 0).
  `RuinPlan.EMPTY` gets no scorch.
- `ScorchedBiomes` keep `nuke_keeps_biome`, dry/cold climates and equal or worse own biomes; written like `/fillbiome`,
  in the plan (`RuinPlan.biomes`, in `differs`), sent after the blocks (`send`), LODs via `applyToCopy`.

## Flash layer (`FlashScorch`)
- Artem's decision: everything light does to the world happens with the flash; the wave only supplies pressure. One
  independent job per detonation (`NuclearWorld.scorches`); errors remove the job.
- **Burnt when the white goes.** The flash hides the ground for .44 s (15 kt at 740 m, day) to .57 s (100 kt at 1.8 km). A chunk in view is due at once
  (`presentation:`; by the law the far land chars up to the pulse's end, in squares); one nobody sees is due when the ignition light reaches its
  nearest point (`Detonation.flashTicks`).
- Only land players look at (`ChunkDelivery.inSight`) hurries, and only while the burst is young: `workWhite` before the seen ruins (whole lane for `WHITE_TICKS`,
  then `SHARED_NANOS` a tick), `workUrgent` after them, plans as `Priority.FLASH`; those due within `URGENT_TICKS` first, earliest deadline first (deadline = tick
  before the ruin tick; `urgentWritesEarliestDeadlineFirst`, `FlashScorchOrderTest`). In the white a unit is not refused by an estimate: the first of a session costs fifty times its like.
- After `SHARED_TICKS`, and for land nobody looks at, a layer takes what the ruins leave (`work`, `Priority.NEAR`) or comes with them. Layers of a whole city in view took a
  quarter of the pool in its first ten seconds, for land the wave overwrote within four: compare with `nuke_city_lag`, three runs (it scatters: 0 to 2300 whole at 30 s).
- No piece over a few ms, a crowd of players or not: the list goes chunk by chunk (`LIST_NANOS`), a window's 25 snapshots by `takeWindow`, the word to players over ticks (`TELL_NANOS`). While the white
  lasts a piece of the list goes each tick, whatever the lane says: by its estimate a full server refused it for twenty. The layer's log line names the longest piece of each kind (`FlashTally`).
- The layer has its own clock kinds: on a shared estimate it starved (`flashLayerBeatsABusyLane`, `nuke_flash_busy`); a
  kind refused by its own estimate halves per tick (`WorkClock.STARVED_DECAY`, `starvedKindRecovers`).
- The first burst of a session is as fast as the second: `FlashRehearsal` reads the classes and burns a detached chunk at server start; in flight the layer is
  planned with the ruins (`RuinPlan.layer`, `nuke_flash_ahead`) and only written at the burst.
- **One packet a chunk** (`S2C.FlashBurnt`: blocks, scorch tiers, all marks), sent as it is written, unless the chunk is about to go whole anyway (then `FLASH_PER_TICK` a tick, by `ChunkLine`). As whole chunks and block
  updates a town in view held the client's frame for a quarter of a second in the flash. The client (`FlashBurn`) makes the burnt sections and biomes where the packet is read (`BurntChunk`, from a copy) and only puts them in on the render thread;
  what changed since the copy is put right block by block, what light or an entity asks for goes the game's way, each section is marked once a frame. A chunk whose house breaks while the picture is still white (`WaveFalls.fallsUnseen`) is not drawn burnt first: its sections wait for the blow
  (`RuinsAhead.hold`). Check: `nuke_flash_ahead` (the packet gives the server's chunk); in a log `burnt chunks … made ahead … at once`.
- **Built in flight** (`S2C.BurnAhead` from `RuinPlan.foreseen`, client `BurntAhead`): the burnt land of a view is hundreds of sections, and built at the flash they held every core for the first second. The client gets the same
  packet while the missile flies, makes the burnt chunk beside its own, builds the sections in sight from it (marks and colours included), and draws the ruins and the bare picture of `RuinsAhead` from it as well. At the flash the
  world is compared with it section by section (`BurntAhead.arrived`), so a wrong foresight costs a build, never a wrong picture. Any other mark of a section (`scheduleRebuild`) ends its picture.
  A burst nobody saw coming has nothing ahead. In a log: `chunks as foreseen … otherwise …; sections shown as built ahead … not ready …`; memory in `Ruins built ahead of the wave: … of the burnt land at most`.

## Shown in one frame (client)
- `S2C.FlashDone` tells each player when nothing they look at is still to come (`FlashScorch.tell`). Until then `client/FlashSections` holds the rebuilt
  sections of burnt chunks and shows them together; the word lost or late, it shows what has come by itself (`late`; `FlashSectionsTest`), at last by the real clock (`LONGEST_NANOS`: `/tick freeze`).
  What the player changes by hand is never held.
- Vanilla: `KeptSection` holds the new mesh in buffers of its own beside the drawn one. Sodium: the build results wait in the section manager and
  `FlashUploads` puts the vertices on the card ahead, so the frame of the swap only switches. A sort of see-through faces must not reach a section whose build is kept: Sodium would then drop
  the build for good. Both close what they hold when a section or the level goes.
- Tests: `nuke_flash_white` (all in view under the white), `FlashSectionsTest`.

## What a layer writes
- Per chunk the ruins' own 5×5 window (a 3×3 one disagreed with ruins: `flashScorchesBeforeTheWaveAndRuinsMatch`).
- Fires only on dry fuel (`Kindling`); live turf, grass, leaves and wood never burn (`flashIgnitesOnlyDryFuel`). Rain
  is not in the plan (vanilla rain puts out lit exposed blocks); `doFireTick` false means no flash fire
  (`Detonation.blockFire`). What the wave will blow out (`NukeFires.stays`, one roll by place) is marked `RuinPlan.BLOWN`: lit, not counted.
- No layer for ruined chunks, chunks loaded after detonation, new chunks over `PLANS_CAP` or under heap pressure, and
  chunks near Sable craft without loaded neighbours, checked before work and before write (`waitsNeighbours`). Layers
  over `TASK_AGE_LIMIT` are abandoned; a layer applied where a plan exists evicts the snapshot.
- A plan holds every struck plant burnt; the write leaves those it lights (`RuinPlan.standing`) to the fire. So with no fire (the rule, the
  cap, a late chunk, a copy for distant terrain) no green grass is left on scorched ground.
- Fires (`NukeFires`): plans hold the places that catch, never fire blocks; writes light them through `Fires.light` after the blocks stand, and
  `Fires.gust` drops the fire of what the ruins replaced and blows out what does not stay. What burnt away between flash and wave does not make a
  plan stale (`RuinPlan.current`: `Fires.touched` and no block broken by a player). Only fire the wave keeps counts.
- Ruins use the pre-flash world (`RuinPlan.unflash`); fingerprints compare the live chunk; the post-wave world equals ruins alone
  (`nuke_flash_scorch`, `nuke_flash_unflash`). Debris excludes layer positions (`ScarQueue.debris`); completing a 5×5 square forgets its layer
  (`RuinContext.applied`).
- Tests that need fire turn `doFireTick` on (`Burning.allow`): the GameTest server has it off and the library then lights nothing.
