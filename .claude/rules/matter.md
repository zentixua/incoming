---
paths:
  - "mod/matter/**"
  - "mod/src/main/java/ua/zentix/incoming/client/matter/**"
  - "mod/src/strikeLab/**"
  - "mod/src/test/java/ua/zentix/matter/**"
  - "mod/src/test/java/ua/zentix/incoming/client/matter/**"
  - "tools/matter_lab/**"
---

# Matter engine (`mod/matter`, `ua.zentix.matter`)

Smoke, dust and haze as matter carried by a solved flow of air on the GPU. Design and laws: `docs/design/matter-engine.md`;
picture: `docs/design/matter/picture.md`; amounts and sources: `docs/design/matter/sources.md`; what it reads of blocks:
`matter-blocks.md`; what is drawn: `matter-picture.md`; its clock and what a frame may take: `matter-time.md`; bricks, cells and whose give way: `matter-bricks.md`. Trials without the game, checks after a change, the `[matter]` lines of a log: skill `smoke-lab`.
Not the engine's: flash and fireball, sprites of solids, ordinary block fire, condensation rings.

## Boundary (Artem, 22.12)
A product of its own in this repository, Incoming its first user: a fault has one owner, and other mods can use it later.
- **Engine:** the flow, the bricks, blocks as walls, time and catch-up, light on matter, the picture, its cost. It takes any source of matter, the
  air, the light and its settings through its public API, and imports nothing of `ua.zentix.incoming`; it has no weapon, fire or nuclear word.
- **Incoming:** turns strikes, fires, launches and detonations into sources, and gives wind, light, ground and settings.
- **Whose fault:** what a plain source shows in the lab, without Incoming, is the engine's; else ours. Fix it there; the engine gets no special case for an effect of ours.
- The compiler holds the boundary: `mod/matter` is a Gradle project that sees only Minecraft and NeoForge, a jar of its own (mod id `zentix_matter`) nested in
  Incoming's; its lab and examples (`mod/matter/src/lab`) see no Incoming either, `mod/src/strikeLab` adds our strikes. Its names are its own: system properties `matter.*`, block tags `matter:gas_*`; the old `incoming.matter.*` and `incoming:gas_*` are still
  read, by us (`MatterGame`, `OurLand`). What a jar of its own still needs: `docs/design/matter-engine.md`, section 12.
- The API: `Matter` (`add` a source at a place and get an `Event`; `tick`, `draw`, `seen`), `Surroundings` (clock, wind, light, `Land`, settings),
  `MatterView` (what one view keeps), `source/`. One `Matter` a client: the reader of blocks is shared; a second is refused with whose the first is.

## Parts
- Engine: `MatterEngine`: state, bricks, steps; knows no Minecraft class (the lab runs it without the game). `source/`: what an event gives
  (`MatterSource` = emitters + at most one `Front`, dust lifted by distance; `Dust` a kind of it), in metres, seconds, kilograms. `Matter`: events, the
  clock, the origin. `MatterDraw`: the pass over a view. `MatterCost`: what the card may spend.
- Ours (`client/matter`): `MatterGame`: strikes, fires, launches and detonations to events; `source/`: their laws. `OurSurroundings`, `OurLand`: what the
  engine asks. `MatterPass`: its place in the effects layer.
- What a strike gives the engine is said once, in `Struck`, a detonation in `Detonated`, and stepped once, by `Matter`, for the game and the lab alike. A new input goes into one of
  these three and its word into `words` there; then `tools/matter_lab/same.sh`.
- A new event gives a `MatterSource`; it never draws anything and never touches cells. Amounts follow from the charge, fuel and
  ground (`Amounts`, `Ground`), never from the wanted picture.

## Moving solids
- `Matter.add(Solid, Motion)` gives a `Body`; `stop()` when it is blocks, `vanish()` when it is gone and none stand in its place (the place opens at the next step, once the blocks it was made of are read). Add it in the tick its blocks go, stop it in the tick they are set: the place stays shut until the engine has read them (`Bodies`, `MatterBlocks.current`).
- A brick with a body has `Brick.body`; its openness on the card is the blocks' less the bodies' share, and `whole()` (`body.glsl`) gives the blocks' again: matter is carried with it, the pressure with the rest. Programs that need both
  are listed in `MatterEngine.AMONG` and compiled a second time with `SOLID`; a new solver pass that reads openness decides which of the two it means.
- Bodies shut air in, and a pocket whose walls move has no pressure that solves it: beside a body the air gives way (`GIVE`, `parted.csh`). Without it the flow runs away within a second (`run.sh bodies … only=pile`); in a slot of one cell it gives way more (`SLOT`, `only=storeys`). Where a jet is: `LabFastest` (`where=1` with `log=1`).
- The log's `matter=` is the exact sum of the cells (`stats.csh`, two counters each), and the line has the whole account beside it: `born=` (+ `raised=` for fine dust) = `matter=` + `settled=` + `dispersed=`, with what that misses, `missing=`, under 1 % (design: "The account of matter"). `given=` is what the sources were asked for: more than `born=` only where one has no air about it. Whoever takes matter out of the air tells the account (`account.glsl`), and takes it by a law that is whole over any step (`Leaving`). A law that slow never goes at every step: it goes into the `SLOW` program of `adv_m.csh` and has its turn (`Shifts`), over `LONG`, never `DT`; nothing of a group is summed by one call over all its cells. `bounded` over 0 in a log: the net under it was met, a fault.
- Making and dropping a brick moves matter and never makes it. A new brick shares its parent cell's matter out by the air of its own cells (`birth.csh`), never by the parent's: the two are read at different times, and far from the player only guessed (`GameBlocks.estimate`). A brick that goes gives its parent
  all it holds, rooms apart too (`filled.csh`, `WHAT` 3; `MatterGrid.gone`), and that parent counts as holding matter from then on (`Brick.idle`): its last reading, made while a finer brick alone knew a room, said empty. A pass that moves matter from cell to cell asks `finer()` first: where finer bricks are, a coarse cell holds their mean, and giving that too makes matter. Check: `run.sh rooms … only=far guess=0`, `only=falls` (all: `matter_lab/check.sh`), with `balance=1` by pass and brick.
- Blocks shut air in too: `Brick.roofed` marks a brick whose air has a shut face over it, in whatever brick that is (`covered`; `under`: in itself); there a walled cell under such a face of its own brick gives way (`parted.csh`), never open air. Ask a flag of a brick by `walled`, `bodied`, `roofed`, never the whole word (`BrickFlagsTest`). A rate a coarse cell gets by its air is an amount over that air as the byte holds it,
  never a mean of the fine rates: 1/255 is the least a byte says (`restrict.csh`); but levels hear of changed blocks at different times, coarse ones last, so one that knows far less air than its fine cells takes gas at their rate (check: `run.sh unheard`). Changed bricks go through `filled.csh`; a new program must run in the rehearsal (`MatterWarm`, here `MatterEngine.change`) or the first event waits for it.
- One face, one openness. Bricks are read at different times and guessed until then (`GameBlocks.estimate`), so two that share a side, or a level's end and the coarser cells round it, may know other ground. A face open on one side only gave air and matter out of a wall, faster at every step. `MatterEngine.agree` (`ends.csh`) writes one openness into
  both, the less open, wherever bricks came or went or were read; where all is read only the sides of rooms apart are shut by it. Whoever writes openness (`MatterEngine.cells`) says so (`sent`). Check: `run.sh raid … mixed=100`.
- `[matter] RUNAWAY` in a log (`Runaway`) is a solver's fault: matter made, or air fast for longer than a source or great cloud (`MatterEngine.asks`) has it; a second line names the cell. Look at each level's first guess of the pressure (`STOPS`; `Brick.unheard`), matter out of finer cells (`bounded`), gas behind a hole (`Release.indoors`, `Vents`), a jet in too few parts (`rushes`). `Balance`: pass and brick. Checks: `run.sh rooms`, `raid`, `walls`.
- `run.sh bodies` holds the bodies; without them and torn air `.state` files stay equal to the byte.

## Ground
- Heights come from `Land.top`, ours `DustTop.top`. The server never sends clients `MOTION_BLOCKING_NO_LEAVES`: reading it answers the world's bottom,
  and dust is born there unseen (`ClientHeightmapTest`).
- Waves read their ground in small pieces, what the front reaches now at once and what comes next within 1 ms a frame; a wave wider than `Waves.WIDE` takes one of the few large maps.
  A cell of a nuclear wave's map is about 40 m: where the chunks are loaded it is the mean of points 7 m apart (`Waves.patch`), or one house would give the dust of the whole cell. Large maps are read in pieces of 8 cells: one of 16 took 20 ms of a frame.
- A front that throws has two things that only the picture knows, with no mass and no push on the air (`docs/design/nuclear-wave.md`): `Grains` by the eye, which say how a cell's dust lies in it, and the drawn roll afar
  (`Waves.roll`, `rolling.glsl`), of one front at a time. What the cells hold is judged with both off: `-Dmatter.grains=false -Dmatter.rolls=false`.

## Programs and the card
- Never `glGenerateMipmap` on a volume: NVIDIA's driver makes its levels on the processor (four of 192 x 96 x 192: 240 ms a frame). `Grains` has a pass of its own.
- `GlKeep` puts back every binding and switch the pass touches; a new unit, image or buffer goes into its counts. It tells OpenGL and the game's cache (`GlStateManager`) alike: a cache off by the active unit binds the game's next texture where nobody reads it (seen: cracks in garbage beside a fire, with Sodium; lab scene `cracks-fire`). In exact mode what is left
  changed is an ERROR line.
- One texture unit takes one kind of sampler in a program, included files counted (`MatterShaderTest`): NVIDIA may let a clash pass, Mesa silently reads the wrong texture.
- `barrier()` orders a group's shared variables only. A buffer one call writes before it and others use after it is a race that the CPU renderer never shows and
  a card may lose: blocks that `wake.csh` leaves asleep are emptied, so one lost word costs a brick its matter. Work together in shared variables, one call writes (`MatterShaderTest`).
- Every texture and buffer on the card is made through `MatterGl` (the computer's memory of `MatterStream`, up to about 20 MB, is not counted), which counts the bytes (`held` in the log line) and frees them after clean air, in
  another world and when the engine goes off. The bytes per setting are in `picture.md`: change them there with the volumes.

## Ground and roofs
- `GameBlocks.solid` leaves out ground 24 m under the surface by its height alone, one depth for every level (`MatterGridTest`): a coarse brick
  left out sooner refuses all the fine ones in it. Once an event stands deep under a surface (the Nether, a cave, a tower's ground floor), the
  chunks' sections are asked instead.
- Matter born without an open cell is lost. Bricks not read yet are guessed from the surface, for an event under a roof from its blocks.
- In a world with a ceiling a wave's ground is the floor nearest to the event's height.

## Wind and small heat
- `wind(p, h)` (`common.glsl`) is the mean wind with the eddies (`Gusts`) that cells of h metres can hold; every program that calls it needs `GUST` and `SWAY`
  (`MatterEngine.air`). They also stir large closed halls a little: the pressure takes out only what has no curl.
- The air has one ground height (`WIND.y`): that of the last cloud that rises (`Matter.ground`), else of what gave last. The air drawn into the stem comes in along it; `run.sh grounds`.
- A heat source narrower than its cell is given along its plume's way (`Release.fitted`), unless blocks stand over it.
