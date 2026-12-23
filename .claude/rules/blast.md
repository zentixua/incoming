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
- `run/`: the server. `Takeover` runs ordinary explosions by these laws; `Author` keeps what the explosion's maker has ruled (its damage calculator); `Heap` joins touching TNT into one charge, as far as its fire reaches: a long line burns along; `Front` hands blocks to destruction tick by tick; `Bodies` hurts; `Shown` tells the clients; `Quiet` silences the game's own puff and bang.
- `client/`: `BlastClient` starts it all from `Shown.Seen`; `LandBlast` and `WaterBlast` give causes to the matter engine; `Fireball` is the law of the fire, `FireDraw` its picture; `Bits` are solid bits as the game's particles.

## Not to break
- The game's explosion is never cancelled: its packet carries the push, its maker waits for what it reports. Only blocks and living bodies are taken from it; primed TNT, items, arrows and carts keep the game's push, or cannons shoot elsewhere (`cannonShootsAsBefore`).
- Blocks that answer an explosion themselves (`Reaction`) get it from the game: TNT lights, another mod's charge goes off. TNT that touches the charge joins it, lit TNT never does.
- `Going.until` holds what a front has taken and the world still shows: a second blast must not find that wall. It empties by itself; a law that reads the world goes through `World` or `BlockWindow.without`.
- Bodies and blocks are taken from the event last (LOWEST), after claim mods. Whatever our laws add beyond the event's own lists (blocks, bodies, fire) is asked through `BlockWriter.filter` and `spare`: claims by chunk.
- A charge up to power 5 is counted in the tick, a stronger one and a heap on a background thread over a shot. `Takeover`'s queue is a lane of the base's common tick budget (`WorkBudget`), before the falls.
- Heat goes to `Consequences` of the mod that registered the takeover, before the front starts. A library lights nothing itself.
- Clients are told kilograms, height, water and ground, never a look: a new look needs no new packet. A late joiner gets the smoke at its age, without flash and sound.

## Numbers
- Kilograms: 0.3 · power³. Factors that serve play and not physics are marked "not physical" at the constant: the size of the crater, the harm in water, the height of the water column.
- Push of a matter source is speed times the volume of its shape; grains have weight only through the engine, so jets of soil and water get the speed they leave with and the engine lets them fall.
- The fire is drawn after the volume and asks it for its picture and front (`Scene.seen`): smoke before the ball covers it, smoke behind does not.

## Looking at it
`tools/parts_shots.sh blast 0.1,0.5,1,2` (also `blast-house`, `blast-inside`, `blast-pond`, `blast-pool`), `tools/lab_film.sh blast`. Without a graphics card the scene is the same, only coarser and slow.
