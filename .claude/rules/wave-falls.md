---
paths:
  - "mod/src/main/java/ua/zentix/incoming/client/WaveFalls.java"
  - "mod/src/main/java/ua/zentix/incoming/client/VoxyHold.java"
  - "mod/src/main/java/ua/zentix/incoming/mixin/voxy/**"
  - "mod/src/main/java/ua/zentix/incoming/nuclear/world/FarAhead.java"
  - "mod/effects/src/destruction/java/ua/zentix/destruction/client/sweep/**"
  - "mod/effects/src/destruction/resources/assets/zentix_effects/shaders/sweep/**"
---

# Houses break as the nuclear wave passes

- **Way.** A chunk's ruins come before the wave (`ruins-ahead.md`; chunks nobody holds: `FarAhead`). `client/WaveFalls` takes what goes (old minus ruin), `Cut` makes it slabs and pieces
  with the blocks' own faces in the background, `Sweep` moves and draws them on the card alone: a piece's place is a closed formula of the time since the blow, nothing is kept from frame
  to frame. The pieces stand in the place of the house from the moment the world shows its ruins (`Batch.shown`). Needs Sodium; far away also Voxy.
- **One rule at any distance:** the smallest thing cut takes about six pixels (cells of 1 to 16 blocks), by the camera, so a zoom counts by itself; what falls by less than two pixels
  only changes to its ruins. No limit in blocks and no special case for a view.
- **Every house seen to fall gets pieces, however large the city, and all together cost no more than cut and coloured by one size** (`Share`, one ledger for all waves; `Cut.keep` asks, `Cut.drop` or the `Sweep.Batch` gives back).
  That plain way is the measure (`PLAIN`), the room of the card the limit; only far houses may always have a fifth of the room (`LOOKS`), so that in a small city none changes its look before it breaks. Up to a distance all is as the screen has it, from
  there on a house falls in larger pieces, then looks a step coarser, from twice as far two; the coarsest is some ten faces and always fits. The distance follows from all that is to come: what waits here, and what the server says with every chunk
  (`RuinAhead.Coming`, `AheadRest`). A block of height costs by a table (`COST`) that the city corrects as it is cut: after a change of `Cut` take it anew from `falls city`.
- **What a face is for** (`Cut`). Under three pixels a block the look decides the cost, and only a standing house needs it: faces round a window and one of a wall's two sides are gone once the pieces fly (`STANDS`, `BACK`), and lie last in their box, not
  even looked at from then on (`Batch.moving`). Out of the open sky a piece's sides have its mean light (`Dim`). Cells of four blocks and more have the mean colour of what they stand for (`Cells.coarserAlike`), or every house had that of its floors.
- **Room comes back** (`Sweep.reclaim`, `Room`) from what has fallen, was replaced or was left behind by the player. The stores are one for all waves; holes too small are packed together.
- **What stands looks as it did a frame before.** It is cut in pieces of six pixels, but its look is read finer than that: by single blocks near by, at the level Voxy draws in the place of its picture (`grain`). Where a
  block is under some three pixels a side has one colour and alike ones are joined, so it costs no more faces than coarse cells did. Which law, says who drew it before (`Cells.far`): the game (its light, dark corners,
  leaves and panes with their holes) or Voxy (`voxy.md`). Coarse cells lost windows and put a white parapet over a whole roof. Only a city too large for the card gets them.
  What one sees through (stained glass, a pane far away) is blended in a call of its own, the far ones before anything near, and writes no depth: `Hides` would drop what is behind it (`Cut.SHEER`). A shader pack draws it with the rest, less what is mostly holes (plain far panes). More of it than a frame has room for (`Sweep.SHEER`): the smallest on the screen go, by the count of the frame before, so the choice is the same from frame to frame.
- **Thin glass** is drawn by a program of our own without a pack (`pieces.fsh`): Sodium leaves out what is less than .1 opaque, the game's own program what is less than half, and in the smaller textures
  every pane was; panes were gone from a house the moment its pieces stood for it. What the game reads without smaller textures (`cutout`: full glass) is read so here too (`Cut.SHARP`).
- **Leaves keep the world's colour:** near pieces cut before the flash get the new biome colours when it has changed them (`WaveFalls.dye`), or a scorched crown was green again as it fell.
- **A tower has weight** (`Cut.TALL`, `piece.csh` `HEAVY`): over 24 blocks of height, in full from 80, a house breaks into larger sections that shed piece after piece as they come down, with
  no throw upward and faster than free fall (presentation). Cut and dropped like a low house it hung in the air for seconds as a swarm of blocks.
- **Who draws a chunk at its blow gets its ruins, wherever the player has gone meanwhile.** On the rim of what the client holds (a neighbour missing, `WaveFalls.rim`) and behind a player who left, that is Voxy, though the pieces were cut for the game's chunk: `edge` looks ten times a second, and
  Voxy's hand-over goes before the next cut. A chunk that came too late for its own ruins becomes at the blow those its pieces were cut for (`take`), and the server is asked. Pieces in the air are never replaced. What comes for a rim chunk meanwhile (the flash scorches it) waits for the wave (`WaveFalls.foretold`).
  Check: `falls whole` before and after a strike with a jump in between (`server execute as @a at @s run tp @s ~ ~ ~-300`): 0 chunks.
- **With the front, at any distance:** the law's blow comes .3 s before it (`WaveFalls.AHEAD`), as long as a wall needs to be seen moving. Under .2 s the dust covers near houses still whole;
  by a second far ones break by themselves long before the wave.
- **What is new comes with the front** (`Bare`). Pieces cover what goes; felled trunks, heaps, torn turf are new, and nothing covers them. So a chunk changes twice: with the blow it loses what the
  pieces take (`RuinsAhead.blow`), once the front has passed all of it (`WaveFalls.passed`) it is the ruins (`whole`). One law for every block: what no piece takes stands as it is till then; a wall that
  is rubble in its own place changes under its piece, or the ground would have a hole. The server's ruins come a tick before the front: they go into the client's chunk but are not drawn
  (`Twin.awaited`, `owed`).
- **Voxy has two pictures too** (`VoxyHold.second`): in flight first all chunks without what is new (`WaveFalls.first`), then, once Voxy has rested, the same chunks whole into the second picture of their
  square, shown section by section where the front has passed (`pass`). What was not given by the burst, and a far chunk of a sudden one, is given whole after the front.
  Known gap: where a block is less than a pixel, or Voxy does not know the land, a far chunk has one picture, and its square shows it when the first house in it breaks, up to 3 s early.
- **Hidden pieces are not drawn** (`Hides`): `hide.csh` makes squares of the farthest depth from the last frame, `piece.csh` drops what lies behind them or in thick smoke. Only while the depth
  of exactly the last frame is known (`SceneDepth.made`).
- **Past the world's far plane** pieces are drawn with Voxy's projection into its depth (`LodTarget`), before the entities. Clamped to the far plane they were all lost: Voxy pins its whole
  far terrain one step before it. A piece counted as drawn is not yet seen: check far away with ground behind the pieces, not sky or houses still standing.
- **Voxy meshes the ruins in flight** (`VoxyHold`): given at the burst, a city's 11 000 chunks took all cores for twenty seconds and houses stood whole meanwhile. Now it gets the blocks early, the finished
  meshes of a held square (512 blocks) wait, and go to the card when the first house in it is about to break. A chunk still standing in the world keeps out of the far picture
  once its ruins were sent (`NuclearWorld.shownRuined`), or its scorched copy puts the house up again. A strike called off: `FarAhead.undo` sends the land as it stands.
  Known gap: Voxy saves the blocks at once, so a world left in the last seconds of a flight shows far ruins there until the strike lands.
- **Whose wave.** Every `RuinAhead` tells its burst (`Of`): only the owner is sure to get a `NukeWarning`. A burst without a flight has a number of its own (`sudden`). The server notes far
  ruins as given and skips the same bytes later, so what the client could not use it reports back (`LOST`, `C2S.VoxyStale`). Squares are held by strike: one that ends lets go only of its own.
  A respawn sends the whole state again (`synced`): strikes go on, near ruins come anew and the same ones are not cut twice (`prints`).
- **The card.** Without OpenGL 4.3 (`Sweep.able`) houses only change to their ruins. The room grows with what is cut; what a frame is drawn with is shared.
- **Nothing is made at the blow.** What depends on no wave is one list (`Sweep.make`), made while the game loads its resources (`load`): a driver may take 200 ms over a program it sees for the first time. `rehearse` draws nothing once with each program of the world, the game's own before
  a world is seen, a pack's in it; `warm` makes anew what a change of pack or a city took. It stays (50 MB); the list of corners (85 MB, 138 with a pack) waits for the first sign of a strike in this world (`expect`). The log tells: `Pieces before a wave`.
  llvmpipe builds a program anew for other textures bound: a long first use there says nothing of a card. Measure with `MESA_SHADER_CACHE_DISABLE=true`.
- **Shaders.** NVIDIA takes no int among the floats of `mix` and `clamp`: float literals only. llvmpipe reads one level for all lanes in a `texelFetch` whose level differs: constant levels (`farAt`).
- **Voxy runs in the cloud too,** on the processor: `MESA_GL_VERSION_OVERRIDE=4.6FC MESA_GLSL_VERSION_OVERRIDE=460 INCOMING_CPU_ONLY=1 tools/sandbox.sh start voxy`. Its picture beside the pieces in its place, same camera: `falls keep`, `street 70`,
  `snap a`, `streetlaunch 100 900 50`, after the burst `falls change`, `clear`, `time day`, `fallsplay 0 0`, `snap b`.
- **Lab** (`StreetPart`): `street <chunks> [rows] [wide] [floors of towers]`, `clear` (takes the dust away), `streetlaunch`, `falls info|voxy|all|keep|far|blue|glass|late|sheer <n>|city|shake` (`far`: near houses as in the place of Voxy's, from the next strike on; `blue`: the next street has stained windows; `glass`: four kinds, house by house; `city [share with a house] [blocks from the burst]`: a city of 8 600 chunks falls before the camera again and again, no strike needed, its share of the card and its worst frame in the log; with `voxy`, or fog hides it; `fallsplay <s> 0`, `city off`; `shake`: holes in the stores packed; `-Dzentix.sweep.faces=<n>`: a smaller card), `fallsplay <s> [pace]` (pace 0 holds the moment). Off: `-Dincoming.falls.off=true`; faces drawn:
  `-Dincoming.falls.count=true`.
- With a shader pack the world's render events come from its shadow map too, with the sun's matrices: `draw` leaves those out (`ShaderPack.shadows`), or the size of a pixel is the sun's and
  houses are cut into cubes of sixteen blocks, each face one stretched texture. The shadows of pieces come by `Shadows`.
- A piece comes to rest on the map of heights the cuts fill. Off a hillside it flies past them, so with a cut goes the land down the wind (`WaveFalls.down`, twelve chunks), or
  leaves and logs stop in the air at the height of their own tree.
