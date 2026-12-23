---
paths:
  - "mod/effects/src/blast/**"
  - "mod/effects/src/test/java/ua/zentix/blast/**"
  - "mod/effects/src/lab/java/ua/zentix/lab/Blast*"
---

# Explosions (`mod/effects/src/blast`)

A charge of any origin, known only by kilograms and place: its wave, gases, harm, water, look and sound. Borders and calls: `docs/design/modules.md`; what a block does when hit: `destruction.md`.

## Parts
- `law/`: pure, no game classes. `Blast` runs one charge: contact, `Wave` (one pass over cells), `Room` (gases under a roof), into a list of blocks in the order they go. `Harm` for bodies, `Water` for a charge in water, `Charge` for kilograms.
- `api/Detonation`: what others call: a charge by kilograms, with its way, face and depth, pierced blocks and fuel; answers went off, refused or not ready, and says when its last block has left the world (`gone`).
- `run/`: the server. `Blasts` is the one queue of all blasts and the memory of what they have taken; `Takeover` gives it ordinary explosions, `Ordered` the charges of `Detonation`; `Author` keeps what the explosion's maker has ruled (its damage calculator); `Heap` joins touching TNT into one charge, as far as its fire reaches: a long line burns along; `Front` hands blocks to destruction tick by tick; `Bodies` hurts; `Shown` tells the clients; `Quiet` silences the game's own puff and bang.
- `client/`: `BlastClient` starts it all from `Shown.Seen`; `LandBlast` and `WaterBlast` give causes to the matter engine, for every charge there is: a mod that shows its own calls them with its `Shot` (charge, carbon, fuel, flight), `Soil` and `Place`; `BlastSound` is how it sounds near and far with its echo, by `BlastMix` (`client-sound-blast.md`), for strikes too; the fire is `law/Fireball` (`client-blast-cloud.md`), drawn by `FireDraw` or by the mod that took it with `BlastClient.fires` (Incoming: the same picture as a strike's); `Bits` are solid bits as the game's particles.

## Not to break
- The game's explosion is never cancelled: its packet carries the push, its maker waits for what it reports. Only blocks and living bodies are taken from it; primed TNT, items, arrows and carts keep the game's push, or cannons shoot elsewhere (`cannonShootsAsBefore`).
- Blocks that answer an explosion themselves (`Reaction`) get it from the game: TNT lights, another mod's charge goes off. TNT that touches the charge joins it, lit TNT never does.
- `Going.until` holds what a front has taken and the world still shows: a second blast must not find that wall. It empties by itself; a law that reads the world goes through `World` or `BlockWindow.without`.
- Bodies and blocks are taken from the event last (LOWEST), after claim mods. Whatever our laws add beyond the event's own lists (blocks, bodies, fire) is asked through `BlockWriter.filter` and `spare`: claims by chunk.
- A charge up to power 5 is counted in the tick, a stronger one and a heap on a background thread over a shot. `Blasts`' queue is a lane of the base's common tick budget (`WorkBudget`), before the falls.
- Charges asked for in one tick are counted over one shot of the world and only then break it (`chargesOfOneTickAreCountedTogether`): a salvo must not depend on its order. The game's `Explosion` made for a charge carries damage, drops and events; it is never run or sent.
- A salvo is counted a few charges at a time, and each wave is freed once bodies have felt it: a strong one takes tens of megabytes. Only the breaking waits for all.
- A charge on a face starts just before it, in the open: a point on the face rounds into the wall itself for three of the six directions (`wallShadesFromEverySide`). Of a buried one, wave, fire and sound get only what `Charge.vents`; the crater gets it whole (`buriedChargeIsQuietAbove`).
- A stopping server ends every blast (`Blasts.finish`, LOW: after the mods' own ends) and only then the falls (LOWEST).
- An asking mod releases its own chunk tickets after that (Incoming: `StrikeWorld.areasOnStopping`, LOWEST): the ends break only what is in memory.
- Blocks kept (`WorldRules.breaks` off): the wave breaks nothing itself, `Far` then sweeps the panes from the charge out, by the shatter rule.
- Beyond its own radius the wave is no longer followed through blocks: `Far` takes what came out at the rim on average (a charge in a cellar breaks few windows) and gives destruction a field of load for the glass, up to 240 m (`windowsGoFarAway`). Known limit: that average is one for every side, windows across from the breach and behind the blank wall get the same.
- Gases go into a covered space by the share of ways from the charge that end in it (`Room.spread`): all in a room, about half from a hole in its roof or through what the charge itself breaks. Through its own hole they go only for the part of their time it is open: boards are gone at once, a metre of stone leaves when most have flown away (`thickSlabLetsLittleGasIn`). Every block a contact charge opens lets on by its own way (`Removals.lets`; `through` is the most of them), not by the straight one: under it may stand a wall with a room on either side (`roofOverAWallLetsTheGasesInToo`); what a hole does not let by stays before it (`holeInAFloorLosesNoGas`). Never by the cell the charge lies in alone: that is all or nothing (`gasesGoIntoTheRoomThroughAHole`). They leak while a broken wall flies out of the way, so they spend themselves from room to room (`gasesSpendThemselvesFromRoomToRoom`). A space ends where the air narrows to three blocks or less and is twice as wide beyond (`Room.Spaces`): through a doorway the gases go by its area and in time, thinner each time, so doors do not make one room of a storey (`gasesGoThroughADoorThinner`). A wall feels the difference of its two sides across the thin way of its plate, never along it: what stands evenly in gas does not break, a partition's free end included (`evenGasBreaksNothing`). What the wave alone broke lets gases in as the charge's own hole does (`nextToAWallIsNearlyOnIt`), and on into the room behind it, not into the sky (`brokenInnerWallLetsTheGasesOn`). An ordinary TNT pays for all this in the tick: look at the milliseconds `gasesInNarrowPlaces` prints when `Room` changes.
- Craft are not in the world the wave runs through: `Crafts` runs the same law once more over each craft's own blocks, in its frame, with the charge as strong as the world let through to it (`craftIsHurtByTheSameLaw`). A craft shades nothing behind it. An explosion of the game is not asked to push: Sable's mixin has done it. A craft's plot has no chunks round it, so `BlockWriter.explodedOn` asks only that the block's own chunk is there. A charge whose face is a craft's goes off inside the craft, `deep` further on; one in a bunker reaches the craft that stands there. Known limits: a craft above the world's bounds is pushed and not broken, one in water takes nothing, a piece a salvo has split off is spared by its later charges.
- Ground over the hollow of a buried charge (`Removals.loosened`) is torn off when the front has passed and sinks (`groundSinksOverADeepCharge`).
- Blocks that held but bent (`Blast.bent`) are handed to destruction as cracks, and every blast reads those there are (`Worn`, `crackedWallFallsTheNextTime`). A wrapper round `Cells` must pass `strain` on.
- What a buried charge does not send up goes into a cave or a bunker if it cuts its way there (`Blast.inside`: a blast of its own in that room, `bombGoesIntoABunkerNearIt`). It is lit, drawn and heard there as an explosion of its own, by whoever's charge it was (`Shown.add`, `under`), since only the laws know of it. Behind three solid blocks and more the ear gets only what got away of a wave that is shut in (`Seen.away`, `BlastSound.Coming`): no shaking, no deafness on the grass over a cave.
- Laws that fail are logged and the charge is answered as refused: they must not throw into the tick.
- Heat goes to `Consequences` of the cause's origin, before the front starts. A library lights nothing itself.
- Clients are told kilograms, height, water and ground, never a look: a new look needs no new packet. A late joiner gets the smoke at its age, without flash and sound.

## Numbers
- Kilograms: 0.3 · power³. Factors that serve play and not physics are marked "not physical" at the constant: the size of the crater (`Blast.CRATER`, one for every charge on a face, else a block of TNT digs the pit of a cruise missile; a charge set off below ground digs by the law), the harm in water, the height of the water column.
- Push of a matter source is speed times the volume of its shape; grains have weight only through the engine, so jets of soil and water get the speed they leave with and the engine lets them fall.
- Off ground the rain has soaked the wave lifts nothing but snow (`Front.soaked`, asked once at the burst, `Scene.soaked`); the crater and broken blocks were dry inside.
- The wave lifts dust by how it lies on each kind of ground (`Scene.Lies`, the kinds are the host's: `Scene.Host.grounds`): loose soil by the law, paving and roofs only the 1.2 g/m² settled there. A host with kinds of its own must name them there, or its ground gives nothing.
- The fire is drawn after the volume and asks it for its picture and front (`Scene.seen`): smoke before the ball covers it, smoke behind does not.

## Looking at it
`tools/parts_shots.sh blast 0.1,0.5,1,2` (also `blast-house`, `blast-inside`, `blast-pond`, `blast-pool`, `blast-street`), `tools/lab_film.sh blast`. Without a graphics card the scene is the same, only coarser and slow.
