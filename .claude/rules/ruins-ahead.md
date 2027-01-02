---
paths:
  - "mod/src/main/java/ua/zentix/incoming/nuclear/world/AheadChunks.java"
  - "mod/src/main/java/ua/zentix/incoming/client/RuinsAhead.java"
  - "mod/src/main/java/ua/zentix/incoming/client/sodium/**"
  - "mod/src/main/java/ua/zentix/incoming/mixin/sodium/**"
  - "mod/src/main/java/ua/zentix/incoming/mixin/client/BlockChangedMixin.java"
---

# Ruins built ahead of the nuclear wave

- **Server** (`AheadChunks`, one for each strike; `NuclearPrep` runs it in flight and hands it over, `NuclearWorld.sendAhead` after
  the burst, a sudden one too). Sends `S2C.RuinAhead` only to clients that said `C2S.BuildsAhead`, only chunks that would go whole. The copy must be
  what the client gets later, block for block: `RuinPlan.foresee` takes the chunk by the same rule as the ruins themselves (`current`: lamps out, flash, fire),
  and lamps are put out where the strike's blackout reaches (`AheadChunksGameTests`). A sudden burst sends only what the ruin workers planned before the
  wave: near the burst that is little, far from it most. What nobody holds goes the same way after a flight and without one (`FarAhead`, until the wave is there; `NuclearPrep.sudden`).
  A player who moves on leaves chunks that stay in memory at a lower level: their far picture is copied from there (`FarAhead.standing`), and they are sent once more (`AheadRest.left`). The copy has biomes of its own (`RuinPlan.copyWhole`): the world's container locks against a second thread and stops the game.
- **Which Sodium:** `SodiumHooks.sodium()`, never "Sodium is there": 0.8.12 to 0.8.15 fit; with 0.6 no hook is applied, nothing is asked of the server, and the land is drawn as in a game without Sodium.
- **Client** (`client/RuinsAhead`, with Sodium `client/sodium/SectionsAhead` and `mixin/sodium`). A chunk as the wave will leave it is a `Twin`; Sodium's own task builds its sections from copies of the twin, the results
  are held, and `submitSectionTask` hands one over when the real section came with the same blocks. One way for a flight and a sudden burst,
  only the time differs. Off: `-Dincoming.ahead.off=true`. One log line a strike: built, shown, came as foreseen, different. Pitfalls:
  - **Two pictures** where `WaveFalls` cuts pieces: `Bare` between the blow and the front, the twin itself after it. A section in which nothing is new, nor beside it (`Twin.split`), has one
    for both. The bare one is made in the background from the chunk as it stands, and again when the flash has changed that.
  - **The flash comes between the making and the blow** (a town's burnt chunks and marks arrive within a few ticks, often in the frame of the first blows), so what is made ahead is never thrown away for being
    a little old: `Twin.own` goes in at the blow with only the blocks corrected that differ from those it was made from (`stood`, `apply`), and its colours are the live section's. The `Wave falls:` line says how many sections
    were ready, changed since, and made at once. What a chunk's marks touch is a table made on the network thread (`FlashMarksClient.round`).
  - **Only the ruins are "arrived"** (`RuinsAhead.ruins`): blocks as foreseen, or any whole chunk once its wave is due. The flash sends chunks whole too, a second before the wave; taken for
    the ruins, they ended the building ahead.
  - **Late news.** The server goes on with a chunk until its wave is there (flash, lamps of the blackout) and may hold a whole one back, so houses can arrive after the client's blow. `RuinsAhead.late`
    and `backAgain` take them out before anything is compared or drawn; else they stood again among their own rubble. The ruins themselves may be owed for many seconds over a slow line (`ChunkLine`), or never come (a claim): no time tells,
    so the client asks (`C2S.ChunksAsked`) and shows the houses only when the server has nothing more on its way for that chunk (`ChunkDelivery.standing`, `S2C.ChunksStand`). Lab: `falls late` forces the order, `slow` holds the ruins
    back 12 s on top, `forget` starts the renderer anew in the middle; `falls claim`, `falls late watch`, `falls walls`: houses on a claim stand again. What the client took out by itself is asked for too (`lost`) and
    comes whole. Known gap: on a claim the pieces fly at the blow all the same, and the houses are back some 3 s later. What is sent ahead follows each player's own line (`ChunkLine.carry`, `FarAhead.Missed`).
  - The colours a chunk gets with its ruins are the twin's. With those it had before the flash every section with grass or leaves was "repainted", and nothing built ahead was shown there.
  - Charred faces are part of a section's mesh: with the flash's marks what they touch is built again (`marked`). The clean one stays in the store till then: a house that stands on for want of a
    picture is worse than a clean wall. Of two builds the one begun later wins (`Source.order`).
  - A twin or a neighbour that comes later puts out of date what was built with the older one (`Twin.version`, `Source.current`).
  - A mark is put off only when what changed is the ruins as foreseen, and Sodium's copy of that section is dropped all the same (`incoming$stale`), or a
    neighbour is built from it. `SETTLE` later a shown section is compared with the world (`differs`: blocks at its sides, light, biomes) and drawn
    again where it is not the same: the twin's light is that of one chunk alone (`CopyLight`).
  - A held section goes when a block beside it changes after its chunk came (`outdated`; single blocks by `BlockChangedMixin`), else its picture has a hole there.
  - The server's memory of what was sent is of one `BuildsAhead`: a new renderer, world or dimension says it again (answered at once, then at most every `ANEW` ticks).
  - See-through sections and those with model data of block entities are not held: they are built when they come.
  - The server's lag stretches the wave's way: twins are dropped by the last chunk that came, not by the wave's time alone.
  - A kept section holds memory outside the heap. The renderer's threads end their tasks while they stop, so the store is emptied after that (`SectionsAhead.end`).
