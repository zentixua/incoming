---
paths:
  - "mod/effects/src/destruction/java/ua/zentix/destruction/client/{Before,Clock,Drawn,GameSections,FallsShown,Vacated,Making,PieceMesh,Relit,SodiumHooks}.java"
  - "mod/effects/src/destruction/java/ua/zentix/destruction/client/{mixin,compat}/**"
  - "mod/effects/src/destruction/java/ua/zentix/destruction/client/sodium/**"
  - "mod/effects/src/scene/java/ua/zentix/scene/light/LateLight.java"
---

# A piece and its hole are drawn in one frame (`client/Drawn`)

- The blocks go at once, their picture later: the game builds a changed section anew on other threads, a frame or two late, on a slow processor many. Till then the old wall is on the screen.
- So all that let go in one tick is drawn whole where it stood, a hair nearer to the eye, until the last section it touched is on the card (one second at most), then catches up in as long as it waited. A wait
  under 50 ms adds nothing. Never piece by piece: halves of a tower pass through each other.
- A block that comes to rest keeps its body until its section is drawn with it.
- Whose build is drawn: `GameSections` for the game's renderer, `client/sodium` for Sodium (`SodiumHooks`: applied only with a Sodium that has all it reads, else nothing waits). A section out of sight is not waited for, it is not built until seen.
- Waits and the way back go by the time the player lives (`Clock`), never by a sum of frame steps: a step is cut to .1 s so that a long frame throws nothing about, and ten waits of a second grew out of one below 10 FPS.
- How long the waits are: `LAB_LIVE=true tools/parts_shots.sh cut 1,8`. A paced scene and a film (`Film.catchUp`) hide them.

## A great fall costs no frame
One tick can take 167,000 blocks out of the world. Nothing of that is the render thread's but putting it in:
- `Vacated`: the chunks are made without the blocks from a copy, on the thread that reads the packet (`FallsShown.receive`); `fit` asks whether the copy still holds, else the chunk is made again at once. Never `level.setBlock` in a loop: each
  block marks sections 54 times. Who hears of changed blocks from the game's renderer or from `LevelChunk.setBlockState` (Aeronautics' balloons: `compat/Balloons`) hears of these by `Vacated.listen`.
- `Relit`: the game's own light engine, on the render thread, is told of few places and not of every block: a column the sky reaches deeper into, a lamp, a slab the sky shone on, a place where light and darkness met. Some in each frame.
  `VacatedTest` holds it to the light the engine gives when it looks at every block.
- Light that came with a chunk waits in the game's queue, ten chunks a frame, and is laid over what the engine has looked at since: a block that went meanwhile left a black cell till the player came anew. Who changes blocks past
  `setBlock` has light looked at again after that (`scene/light/LateLight.after`, here `FallsShown.relit`); single blocks are seen to by the hook in `checkBlock`.
- A section put in must own its palette (`Vacated.own`): the game's `PalettedContainer.copy` leaves it tied to the old one, and the 17th kind of block set there throws the player out of the world (scene `built`).
- `Making`: faces, boxes for smoke and first light of the pieces. A piece that breaks is drawn with its parent's faces (`PieceMesh.broken`) until its own are made.
- Till all is ready (`FallsShown.ready`, a second at most) the old picture stays: its sections are not built, whoever asks (`Drawn.held`), and the pieces come to be drawn over it by and by. A few blocks go all in one frame.
- To see what is left in a frame: `LAB_LIVE=last tools/parts_shots.sh great 1,6` (`LAB_STOREYS`): the longest frames, and at the end whether the player's world is the server's.
