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
`matter-blocks.md`. Not the engine's: flash and fireball, sprites of solids, ordinary block fire, the Wilson shell.

## Boundary (Artem, 22.12)
The engine is a product of its own inside this repository; Incoming is its first user. So a fault has one owner, and other mods can use it later.
- **Engine:** the flow, the bricks, blocks as walls, time and catch-up, light on matter, the picture, its cost. It takes any source of matter, the
  air, the light and its settings through its public API, and imports nothing of `ua.zentix.incoming`; it has no weapon, fire or nuclear word.
- **Incoming:** turns strikes, fires, launches and detonations into sources, and gives wind, light, ground and settings.
- **Whose fault:** what a plain source shows in the lab, without Incoming, is the engine's; else ours. Fix it on that side; the engine never gets a
  special case for one of our effects.
- The compiler holds the boundary: `mod/matter` is a Gradle project with Minecraft and NeoForge only on its class path, a jar of its own (mod id
  `zentix_matter`) nested in Incoming's; its lab and examples (`mod/matter/src/lab`) are built without Incoming too, `mod/src/strikeLab` adds our
  strikes. Its names are its own: system properties `matter.*`, block tags `matter:gas_*`; the old `incoming.matter.*` and `incoming:gas_*` are still
  read, by us (`MatterGame`, `OurLand`). What a jar of its own still needs: `docs/design/matter-engine.md`, section 12.
- The API: `Matter` (`add` a source at a place and get an `Event`; `tick`, `draw`, `seen`), `Surroundings` (clock, wind, light, `Land`, settings),
  `MatterView` (what one view keeps), `source/`. One `Matter` a client: the reader of blocks is shared; a second is refused with whose the first is.

## Parts
- Engine: `MatterEngine`: state, bricks, steps; knows no Minecraft class (the lab runs it without the game). `source/`: what an event gives
  (`MatterSource` = emitters + at most one `Front`, dust lifted by distance; `Dust` a kind of it), in metres, seconds, kilograms. `Matter`: events, the
  clock, the origin. `MatterDraw`: the pass over a view. `MatterCost`: what the card may spend.
- Ours (`client/matter`): `MatterGame`: strikes, fires, launches and detonations to events; `source/`: their laws. `OurSurroundings`, `OurLand`: what the
  engine asks. `MatterPass`: its place in the effects layer.
- A new event gives a `MatterSource`; it never draws anything and never touches cells. Amounts follow from the charge, fuel and
  ground (`Amounts`, `Ground`), never from the wanted picture.

## Moving solids
- `Matter.add(Solid, Motion)` gives a `Body`; `stop()` when it is blocks, `vanish()` when it is gone and none stand in its place (the place opens at the next step, once the blocks it was made of are read). Add it in the tick its blocks go, stop it in the tick they are set: the engine keeps the place shut until it has read them (`Bodies`, `MatterBlocks.current`).
- A brick with a body has `Brick.body`; its openness on the card is the blocks' less the bodies' share, and `whole()` (`body.glsl`) gives the blocks' again: matter is carried with it, the pressure with the rest. Programs that need both
  are listed in `MatterEngine.AMONG` and compiled a second time with `SOLID`; a new solver pass that reads openness decides which of the two it means.
- Bodies shut air in, and a pocket whose walls move has no pressure that solves it: beside a body the air gives way (`GIVE`, `parted.csh`). Without it the flow runs away within a second (`run.sh bodies … only=pile`); in a slot of one cell it gives way more (`SLOT`, `only=storeys`). Where a jet is: `LabFastest` (`where=1` with `log=1`).
- The log's `matter=` is the exact sum of the cells (`stats.csh`, two counters each), so soot can be held against `soot given=` (of the same reading), and fine dust, its second number, against `dust given=` + `raised=`. Given counts what the sources wanted to give: one with no air about it gives nothing, a few percent in a raid; raised is counted on the card where the waves lift it (`wave.csh`). `bounded` over 0 in a log: the net under it was met, a fault.
- Making and dropping a brick moves matter and never makes it. A new brick shares its parent cell's matter out by the air of its own cells (`birth.csh`), never by the parent's: the two are read at different times, and far from the player only guessed (`GameBlocks.estimate`). A brick that goes gives its parent
  all it holds, rooms apart too (`filled.csh`, `WHAT` 3; `MatterGrid.gone`), and that parent counts as holding matter from then on (`Brick.idle`): its last reading, made while a finer brick alone knew a room, said empty. A pass that moves matter from cell to cell asks `finer()` first: where finer bricks are, a coarse cell holds their mean, and giving that too makes matter. Check: `run.sh rooms … only=far guess=0`, `only=falls` (all: `matter_lab/check.sh`), with `balance=1` by pass and brick.
- Blocks shut air in too: `Brick.under` marks a brick with a shut face over air; there a walled cell under such a face gives way (`parted.csh`), never open air. Ask a flag of a brick by `walled`, `bodied`, `roofed`, never the whole word (`BrickFlagsTest`). A rate a coarse cell gets by its air is an amount over that air as the byte holds it,
  never a mean of the fine rates: 1/255 is the least a byte says (`restrict.csh`). Changed bricks go through `filled.csh`; a new program must run in the rehearsal (`MatterWarm`, here `MatterEngine.change`) or the first event waits for it.
- `[matter] RUNAWAY` in a log (`Runaway`) is a fault of the solver: matter was made, or the air stays faster than a source drives it. `run.sh rooms` holds it; which level starts it is seen from the pressure of each level after its sweeps, coarsest first. Matter made in calm air: hang a `Balance` on the engine (`MatterEngine.watch`, matterLab), it names the pass and the brick; a watch must leave the bindings of the pass as they were.
- `run.sh bodies` holds the bodies; without them and torn air `.state` files stay equal to the byte.

## Time
- A step is 0.05 s, 0.1 s where nothing young bursts (`Event.steady`: a fire's breath), shared out over the frames (`begin`, `work`). The picture lies between the last two
  solutions (`Pairs`, halves of the volumes in z), so nothing seen jumps when a new one comes. The detail has two pairs of phases, a long-lived one and one renewed soon where the flow
  tears (`coords.csh` `torn`): never one pace for the whole cloud by its fastest gas, that was a jerk 4 times a second (`picture.md`).
- An event ages by the air's clock (`BlastTime`), or by its own (`Event.clock`: a detonation's motion age M). Nuclear fires burn by the strike
  clock S but give their smoke per second of M (`Event.emitting`, `Release.of(…, real)`): released by S alone, a fast day floods the sky. A step is solved up to 0.05 s before its time, and a clock like S
  knows nothing past the present: `Matter.ahead` goes on at its last pace, or nothing is given. `Event.given` is the age
  up to which its matter was given: a clock that waits or a stalled game neither loses nor repeats matter. A wave is steered to the
  same age (`engine.wave(handle, until, dt)`).
- A step takes `MatterEngine.MOST` sources. In a raid the strikes it has no place for wait with their `given` where it was and go first in the next
  one (`Matter.fits`); parts of a source the step cannot give are `owed` (`MatterEngine.share`): matter comes later, it is never lost (`MatterRaidTest`).
- What is known to come is prepared by the same works that prepare every step, never in a state of its own that asks for an empty sky: a step (with no matter in the air, a tick) goes through what the
  events of `Matter.expect(events, in)` give in their first half second, makes the bricks not there yet and keeps the rest (`MatterEngine.look`, `LOOKS` ms). So there is nothing to cancel or to take over: another place or another
  burst is asked for from the next step on, and what is asked for no more goes as any empty brick does. The cells grow for it as they would for the burst, before the flash instead of after it. While steps go on a brick costs the card
  in each, so it begins as long before as the work takes, measured (`leads`). A burst nobody knew of does it all in its own steps. Check: `run.sh foretold`.
- `Matter.again` starts anew at the present ages: a counted jump (`CountedJump` → `MatterGame.jump`). There and after Effects OFF live detonations are read
  again from `ClientNuclear`; a wave past its end comes back as `GroundWave.left`.
- A joiner's past (`Matter.PAST`: of 600 s at most, no older cloud comes back) runs unseen, then is shown at once, or fades in where it took 3 s or longer (`atOnce`). It begins again only for an event that should have given matter before it (`missed`), never by an event's age alone: walls that a great burst breaks later go by its clock. While a cloud is young (`Matter.YOUNG`) in the steps and cells of a live client, for a rise on
  cells of 2 m ends 18 % higher; the rest on coarse cells. These frames do not count for the size of the cells (`MatterCost`). One young strike makes the
  whole step fine. Fine steps go on only while they run `PACE` times faster than the clock (`keepsUp`), and its frames take as many steps as fit in `FULL` ms of the card (`steps`), for at 250 ms `GpuWatch` coarsens the matter for the session: a card that cannot catch up gets the coarse past,
  and one that is `hopeless` even so lets it go and gives only what is left of the events. The live height itself depends on the eye's distance (300 m against 90: 6 % at 15 s); its first matter waits up to `PATIENCE` for the chunks round the eye.
- Every random choice comes from the event's seed: clients agree without messages.

## Ground
- Heights come from `Land.top`, ours `DustTop.top`. The server never sends clients `MOTION_BLOCKING_NO_LEAVES`: reading it answers the world's bottom,
  and dust is born there unseen (`ClientHeightmapTest`).
- Waves read their ground in small pieces, what the front reaches now at once and what comes next within 1 ms a frame; a wave wider than `Waves.WIDE` takes one of the few large maps.
  A cell of a nuclear wave's map is about 40 m: where the chunks are loaded it is the mean of points 7 m apart (`Waves.patch`), or one house would give the dust of the whole cell. Large maps are read in pieces of 8 cells: one of 16 took 20 ms of a frame.

## Bricks and cost
- The Effects setting gives bricks, cell angle and time (`OurSurroundings.settings`); a slow card gets larger cells, never less matter. Only the steps' part of a frame sizes them, for the picture gains little by it (`MatterCost.next`); `-Dmatter.cells=1` holds them. When
  bricks run short all cells grow (`tight`), and bricks that would go soon (empty, finer than asked for, even) give their slot to new matter at once (`MatterGrid.spare`) but never those a neighbour's matter is about to enter, unless finer than asked for (`Brick.claimed`, `leaves`): dropped, the neighbour makes them again a step later, blocky, and those begun together did so in one beat, a flash of the whole cloud every six steps. A step costs by the brick, so a brick that holds nothing is the first thing to look for
  (`run.sh bench … facts=1`). Fine bricks whose blocks were read and are full are dropped and remembered (`MatterGrid.full`) until `reread` names them, never by an estimate (`run.sh tunnel`); a brick
  of cells over 1 m may look full over a closed room, so it is never dropped for that. A new brick count is taken when the air is clean.
- Matter that gives way (`Event.aside`, an engine's trail) has the bricks the others leave (`MatterEngine.may`) and cells of its own coarseness: the others' cells are kept as if it
  were not there, whatever hangs in the air (`MatterBudgetTest`). A source that does not know its ground says NaN: a made-up height buries what stands where no chunk is loaded. Whose a brick is, `Givers` tells by the nearest source's cloud, which rises, never the bricks by each other: a launch's few passed their right on along the whole trail.
- A brick goes to coarser cells once its matter is even (`fine` of `stats.csh`: soot, dust and mist over their neighbours' mean). A kind of matter left
  out of that sum loses its cells while it still has a shape: fog was gone after 8 s (`docs/design/matter/mist.jpg`, before and after).
- Programs are compiled one a client tick from world entry and outlive the engine (`MatterGl.program`): never compile on a blast's frame.
- With the engine closed or idle nothing runs per frame.
- Every upload and reading of the pass goes through `MatterStream` (mapped memory, copies made by the card, fences asked without waiting): `glGetBufferSubData` may
  wait for all queued frames even after its fence, for the driver's own copy queues last. `MatterWaitsTest` counts such calls. How long the render thread is in
  each part: `-Dmatter.calls=true` (lines `[matter] CALLS`, a frame over 8 ms at once), and what each pass costs the card in the game: `-Dmatter.passes=true` (lines `[matter] PASSES`, no waiting), what holds a pass back: `tools/nsight.sh`, in the lab the line `CALLS` of `bench … busy=N`.
- Whether matter is lost or made: `StrikeLab sums` (a raid's soot given, summed by the card and read back whole; `hills=`, `sway=`).

## Picture
- `march.csh` runs its loop for every pixel in every scene: a value kept through it costs registers, so all rays, used or not (the night's
  colours alone took 128 to 144 on AMD's compiler). What only some frames need is a program of its own (`NIGHT`).
  Cards work on fewer rays at once past certain counts: with 144, on an RTX 4060, any one of three pieces of the loop taken out gave the same 1.7 of 6.2 ms, two no more; with 112 the
  loop as it is takes 4.7 (96 now). Look at the count first: `tools/matter_lab/registers.py march` (AMD's compiler; NVIDIA's driver tells none; `march:NOFOLD` with switches) names it and what is live at
  the fullest place. Compilers move what does not change in a loop out of it and keep it: a value from uniforms alone comes ready as one, a packing they can see through is undone, and what holds for a brick is read once and kept, unless its index seems to change (`NIL`).
- Strokes, hair or combs in the detail: gas keeps its volume, so the map from a place to its carried coordinate must have determinant about 1. Under 0.5 it is a seam,
  neighbours begun from different seeds and smeared (`coords.csh` begins a phase again everywhere at once, while it is not seen: `Turns`); 1 but long and thin is shear (`TEAR`, and neighbours evened out at each step: 2 : 1 already reads as rows close by). `StrikeLab view … detail=0` tells the detail from the matter.
- Matter is lit by `Daylight` (sun and sky parted by the air), never by the frame's sky colour; dust albedos come from `Dust.red`/`blue`, never from
  `fx.smoke.Matter.r`/`b`, which are screen colours. Either mistake turns clouds violet.
- Whatever draws after the engine at a distance asks it how much matter is in front (`matter_front.glsl`, `Matter.seen`, `MatterPass.bindFront`).
  It divides the picture by `keptBefore` (`front.glsl`).
- `GlKeep` puts back every binding and switch the pass touches; a new unit, image or buffer goes into its counts. It tells OpenGL and the game's cache (`GlStateManager`) alike: a cache off by the active unit binds the game's next texture where nobody reads it (seen: cracks in garbage beside a fire, with Sodium; lab scene `cracks-fire`). In exact mode what is left
  changed is an ERROR line.
- One texture unit takes one kind of sampler in a program, included files counted (`MatterShaderTest`): NVIDIA may let a clash pass, Mesa then reads
  the wrong texture without a word (the carried detail once read the waves' ground).
- `barrier()` orders a group's shared variables only. A buffer one call writes before it and others use after it is a race that the CPU renderer never shows and
  a card may lose: blocks that `wake.csh` leaves asleep are emptied, so one lost word costs a brick its matter. Work together in shared variables, one call writes (`MatterShaderTest`).
- Every texture and buffer on the card is made through `MatterGl` (the computer's memory of `MatterStream`, up to about 20 MB, is not counted), which counts the bytes (`held` in the log line) and frees them after clean air, in
  another world and when the engine goes off. The bytes per setting are in `picture.md`: change them there with the volumes.
- What a view keeps between frames is its `MatterView`; a camera feed has its own (`Matter.Frame.own` false) and never steps the engine.

## Ground and roofs
- `GameBlocks.solid` leaves out ground 24 m under the surface by its height alone, one depth for every level (`MatterGridTest`): a coarse brick
  left out sooner refuses all the fine ones in it. Once an event stands deep under a surface (the Nether, a cave, a tower's ground floor), the
  chunks' sections are asked instead.
- Matter that finds no open cell at its birth is lost. Bricks not read yet are guessed from the surface; once an event stands under a roof, from
  its blocks.
- In a world with a ceiling a wave's ground is the floor nearest to the event's height.

## Wind and small heat
- `wind(p, h)` (`common.glsl`) is the mean wind with the eddies (`Gusts`) that cells of h metres can hold; every program that calls it needs `GUST` and `SWAY`
  (`MatterEngine.air`). They also stir large closed halls a little: the pressure takes out only what has no curl.
- The air has one ground height (`WIND.y`): that of the last cloud that rises (`Matter.ground`), else of what gave last. The air drawn into the stem comes in along it; `run.sh grounds`.
- A heat source narrower than its cell is given along its plume's way (`Release.fitted`), unless blocks stand over it.

## Checks
- **The lab runs the game's code, never a copy of it.** A copy fell behind the game with every change (its own steps, seeds, wind, height of burst), and what it showed was taken for the game's. What a strike gives the engine is said once, in `Struck`, a detonation in `Detonated`, and stepped once, by `Matter`,
  for both (`LabPlay`; `LabStrikes`, `LabMushroom`); the lab gives only the world: the strike, the land, the eye, a clock. A new input of the engine goes into one of these three, its word into `words` there; a new land into the lab's `WorldBlocks`. After a change of these: `tools/matter_lab/same.sh`. A look seen in a game is tried from the line its log says (`[matter] in the lab:`).
  Only scenes that try the engine itself (`surge`, `rooms`, `bodies`, `bench` and such) step it by themselves: they judge its laws, never a take.
- Lab without the game: `tools/matter_lab/run.sh`. Game on the CPU: `INCOMING_MATTER=exact tools/sandbox.sh start`; every step is then
  waited for, 8–10 s of computing a tick at 500 bricks, so ask for few moments; the `[matter]` lines come each second.
- Every game's log has `[matter]` lines, one a second while an event is younger than 15 s, then one in 10 s. Smoke that is missing: `matter` (soot/fine/coarse the card
  holds) far under `given` (soot the sources gave since the air was last clear, what has thinned away since included, so judge by the first strike's first seconds) means lost; else `sight`, percent of the view covered by all the solver holds / by what stands before the world /
  by the picture: the second far under the first is a wrong depth, the third under the second is not drawn, and `missing` counts such rays. `refused`: no
  slot was left; `read`: how old the allocator's reading is. Do not add `-Dincoming.nukeDiag=true` to look for a fault of timing: it reads whole textures back each second and so waits for the card.
- Whose fault: `run.sh examples` plays a campfire, a chimney, fog and a dust storm made with the engine's general types alone; each fails by numbers.
- The CPU renderer gives the same bytes on every run: a change that must not change the matter is held to equal `.state` files (`strike … states=1:2`) of before and after.
- No frame may be made about 8 ms longer (`docs/design/matter-engine.md`, section 8). What the thread does itself is measured here too: `JAVA_TOOL_OPTIONS=-Dmatter.calls=true tools/sandbox.sh start --size 320x180`,
  then `columns`, `estimate`, `waves`, `records`, `sky` of the `CALLS of` lines (the names of the card's work are the CPU renderer's time). A new engine takes some frames (`Matter.Start`,
  its memory four volumes a frame by `MatterEngine.stock`; one made afresh in an unseen past does not wait, or that past is judged again each frame). What prepares a step (bricks, waves, blocks, records)
  runs in pieces by a clock (`Matter.SLICE`, `MatterEngine.enough`) and goes on in the next frame. Until all of it is there nothing of the step is on the card: a new brick's cells wait in `Brick.cells`
  while another is still shown from its slot. The passes keep their order, so the matter is the same to the last bit (`StrikeLab pieces`). New work of a step goes into such a piece and asks `enough()`.
  An unseen past has no clock: it would never catch up; frames over 0.05 s take whole steps, two due as one, prepared by a clock too (`through`). `behind=` in the log: how far it lags, s; over 0.1 for long: too much work.
  Surfaces are kept between frames, the wider the cells the longer (`GameBlocks.columns`), distant ones until their chunk changes. Code first run as a strike lands is 20 to 100 times slower than later:
  it belongs into `MatterWarm`, steps of a small unseen engine after joining.
- A driver finishes a program at its first run and holds the frame for it. Every dispatch goes through `MatterGl.run`; in the rehearsal it lets `Firsts.FEW` new programs a frame, and the first
  event waits for the rest (`MatterWarm.waits`: then 25 ms of each frame are its own), so a new program needs a run in the rehearsal: the log line `rehearsal over` names what never ran, and the longest frame. The programs that lay
  the cloud on the frame run there too (`MatterLay`), and a view's pictures are made ahead (`MatterDraw.stock`). A `long frame` line of `CALLS` ends with its causes: `first:` what was made or run for the first
  time, and `frames the card had to do A -> B`: a drop means the thread waited for the card's queue, whatever part it was in.
- What a step asks of the blocks for every event (`Matter.walls`, `GameBlocks.open`) is remembered for a while: rays for each of a raid's hundreds at every step held the frame.
- The CPU renderer says nothing about frame cost: judge it on a real GPU (`rigs.md`).
