---
paths:
  - "mod/src/main/java/ua/zentix/incoming/nuclear/world/{FlashFaces,FlashScorch,ThermalShadow,ScorchedBiomes}.java"
  - "mod/src/main/java/ua/zentix/incoming/nuclear/world/{Kindling,NukeFires}.java"
  - "mod/src/main/java/ua/zentix/incoming/nuclear/world/{NuclearWorld,RuinPlan,RuinPlanner,RuinContext,ScarQueue}.java"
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
- Visible units run after seen ruins, before craters: those due within `URGENT_TICKS` first, earliest deadline first (deadline =
  tick before the ruin tick: player-distance order would put ground zero last; `urgentWritesEarliestDeadlineFirst`,
  `FlashScorchOrderTest`), then the rest of the view (`flashMarksTheWholeViewAtOnce`: else the ground burns in squares just before
  the dust wall); unseen layers after unseen ruins.
  The layer has its own clock kinds: on a shared estimate it starved (`flashLayerBeatsABusyLane`, `nuke_flash_busy`); a
  kind refused by its own estimate halves per tick (`WorkClock.STARVED_DECAY`, `starvedKindRecovers`).
- Per chunk the ruins' own 5×5 window (a 3×3 one disagreed with ruins: `flashScorchesBeforeTheWaveAndRuinsMatch`);
  writes (`applyFlash`) no earlier than ignition light at the chunk's nearest point (`Detonation.flashTicks`).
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
