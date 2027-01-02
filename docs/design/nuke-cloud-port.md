# The nuclear cloud with a step of its own: the port into the game

What a player has to see: `nuke-cloud-goal.md`. This is how it gets into the mod, for review before code.

Marks: **[C]** checked by a run or read in the code; **[T]** thought, reckoned from what is checked; **[U]** unknown, nobody has looked.
"Checked" for the look and for times means the smoke lab on one RTX 4060 Ti, 1080p, still camera, flat ground, by day. **Nothing of it has run in Minecraft.**

## The idea
Everywhere else the engine finds out how air moves between blocks. In a great cloud that motion is known beforehand, and only its billows have to be carried.
So the cloud leaves the solver. A step of its own carries its smoke along a given flow, 12 times a second; each result is filled into the engine's bricks; the
engine lights and draws them as it does all smoke. The new part is "smoke carried by a given flow" and has no weapon word; the yield and the burst stay in Incoming.

Why it is worth it [C]: a step takes some 3 ms for 3 million cells, the solver 22 to 29 ms for as many; the cap stays whole, where the solved one tears.

## 1. What goes in
M = `mod/matter/src/main/java/ua/zentix/matter/`, S = `mod/matter/src/main/resources/assets/matter/shaders/`,
I = `mod/src/main/java/ua/zentix/incoming/client/matter/`. Names of new files are proposals.

| Part | Files | State |
|---|---|---|
| **Law.** From yield, burst height, wind and seed: height, width, thickness, cell, and all numbers of one step | new `nuclear/model/CloudLaw.java` (sizes), new I`source/GivenCloud.java` (numbers of a step) | [C] as Python; the lab plays them from a tape. Java is to be written |
| **Step.** Blocks of 8 cells in an atlas, a table of blocks made anew on the card each step; carry there and back, eddies, settling, glow field | new M`Given.java` (storage, passes), new S`given_*.csh`, some 20 programs | [C] as GLSL 4.3 without extensions, same smoke as the Python program |
| **Two sums that are not GLSL yet:** how far each height leans (read back from the card and fitted on the processor), and the lumps of the cap | S`given_lean.csh`, S`given_cap.csh` | [T] both become passes: a read-back in the step would hold the frame |
| **Filling.** Which bricks the smoke lies in; density, colour, heat and speed into them | S`own_need.csh`, `own_fill.csh` of the trial; `MatterGrid.java`, `MatterEngine.java` | [C] density agrees with a fill on the processor at .985 |
| **A third place for solutions:** two are shown while the next is made | `MatterPicture.java`, S`halves.csh`, `tiles.csh`, `rim.glsl`, `shade.csh`, `node.glsl` | [C] |
| **Light from within:** the glow field lights soot and dust | S`light.csh` | [C] .14 ms a solution |
| **Fire by the heat of each cell,** its white, relief read one cell toward sun and sky | S`look.csh`, `march.csh` | [C] the relief is part of a dearer march |
| **Page window round the cloud** beside the eye's | S`page.glsl`, `MatterEngine.java` (`PAGE_*`) | [C] with one window round the cloud; [U] with two: the walk may cost registers |
| **The source's word** | `Matter.Event.given(...)` in place of `vast(body, ...)`, `thin`, `hot`, `skin`; I`Detonated.java` | [T] |

**Bricks that are only drawn.** A cloud brick needs no air, pressure or matter of the solver. They get slots of their own, with the picture's volumes only. Where such
a brick lies over a solved one the filling adds to what `look.csh` wrote, so the march still walks one grid. [T]; in the lab no other smoke was there.

**One solution is made in five parts over the five frames before it is wanted** [C]: carry; settle and choose bricks; fill; light; rim.

The trial's sources (the Python program, its translation to GLSL, the patch of the lab) are in `probe/nuke-cloud/` of branch `claude/sharp-lovelace-5ug3v4` only: `form/`, `own3/`, `engine-light.patch`. They go to `main` with step 0, or the port has nothing to be compared with.

## 2. What comes out of the solver
In the same change that makes the new cloud the game's: no switch back and no old cloud for weak cards (they get a smaller grid of the same).

| Goes | Where |
|---|---|
| The given roll, its lobes and baked eddies, the gas it draws out | S`force.csh` `roll()`, `lobes.glsl`, `eddies.glsl`; `Eddies.java`, `eddies.bin`; `MatterEngine` `whole`, `rolls`, `lobes`, `turns`, `swirls`, `risen`, `draws`, `great` |
| Cells forced coarse, fine ones named in metres | `Event.thin`, `MatterEngine.thin`, `Mushroom.cell`, `fine`, `grown` |
| Four shining bodies and the young skin | S`hot.glsl`, `grown.glsl`; `MatterPicture.hot`, `ease`; `Mushroom.hot`, `skin` |
| The cloud's emitters: gas, lift, stem, foot, bank, soil, drops, NO2 | I`source/Mushroom.java` |
| The drawing out of parcels | S`drawn.glsl` and its use in `parcel.glsl` |
| Their tests | `CapLobesTest`, parts of `MushroomTest`, `FireCracksTest`, `NukeGlslTest`, `MatterSourceTest` |

**Stays in the solver:** the wave and its dust (`GroundWave`), the haze and smoke of fires (`NuclearHaze`), masonry dust, the water column (`Mushroom.water`), ordinary strikes, and the coarse levels, for these.
**Stays from `Mushroom`:** `cap` (who stands where), `stirred`, `water`; `shine` only for the light on other matter.

**Other smoke inside the cloud** must still be drawn into the stem. `force.csh` reads the step's own coarse speed field in place of `roll()`: one flow for both. [T]
The account of matter (`account.glsl`) does not count the cloud: its step dries and sharpens smoke on purpose. Nothing on the server reads that account. [C]

## 3. The same burst for everybody
- **Nothing new is sent or saved.** `Detonation` has the burst point, ground height, yield, surface, wind, seed and scale; `S2C.NukeDetonation` brings it. [C]
- **One law of size.** The step has its own (`CloudLaw`: nine numbers fitted to eleven measured clouds), the mod has `MushroomModel.shape`, which places the ball, its light, heat and sounds. Two laws would put the
  fire beside its smoke. `shape` takes the cap's height and width from `CloudLaw`. How far the two differ now is [U]: step 1 measures it. `CloudModel`, which the server uses for fallout, stays unless Artem wants otherwise.
- **Steps stand at fixed ages,** counted from the burst by the air's clock M (`ClientNuclear.age`), never by frames: every client makes the same steps in the same order. `effects_scale` stretches metres and seconds alike.
- **What is the same:** place, size, lean, colours, moment. **What is not:** from some 12 s single lumps. They push each other, and a small difference grows: two runs whose start differs by 2 % have other lumps of the same kind at 22 s [C].
  Two cards may differ so as well [T]. Sending lumps would cost more than anybody would notice.
- **Wind** is the detonation's (`windDir`, `windSpeed`), by height as `Wind` has it. The step knows one direction for all heights [C]; wind that turns with height needs two numbers a height [T]. A strong whirl has
  an input in the step that was never filmed in the lab [U].

### Who joins late, looks away or comes back
- The cloud is made again from its first second: the steps alone, without filling or light. To 150 s at 15 kt that is some 550 steps with long ones after 30 s, **about 1.5 s of the card** [T], spread over frames by `Load`; on a weak card
  several times that. Then it is shown at once or fades in, by the rules there are (`Matter.PAST`, `atOnce`, `Event.seen`, `NukeBall.left`).
- After 600 s a joiner gets no older cloud, as today. A great burst lives longer than that; with cheap steps the limit can rise. [U]
- **Out of sight the step goes on and the rest stops.** A flow made coarser behind one's back is seen on turning round (tried for the solver in pull request 1710: the cap came back bulged). Here it saves half a millisecond and is not worth it.
- A leap of the clock (`ClientStall`, `CountedJump`): a short one by long steps, a long one from the start again.
- **Distance** chooses the level that is filled, by the cell's size on the screen, never the step. That removes what 1710 found: cells told in metres fill the store from any distance.

## 4. Ground that is not flat, buildings at the foot
The step knows one flat ground [C]. The cap does not care. The foot, the stem's first hundred metres and the dust that is drawn in do. All of this section is [T]:
- **A map of heights** round the burst, one texture from `Land.top`, cells of some 40 m, kept as the chunks come. Near the ground the step counts height from the map, going over to plain height within one or two ball radii.
- **Dust of the wave stays the engine's,** which knows hills and streets. The step's own dust ring is for the foot alone and ends where `GroundWave`'s dust begins. Both are added in the bricks; who gives which kilogram is settled in step 5, or the foot is counted twice.
- **Walls:** the filling multiplies by the cell's share of air, so no smoke stands in a block; the picture hides what is behind a house. Dust will not pile against a wall nor go round it. At a kilometre that is not seen; near by the wave's dust is what one looks at.
- **Ruins:** houses at the foot fall within the first seconds and give their dust through the engine. The map is read again when `GroundChanges` tells of it.
- **Water:** the step has no burst over water. First form: no soil, white drops, the solver's column beside it. [U] how it looks.
- **A roof, a cave, the Nether:** the burst has no cloud of its own there; the solver keeps what it has now for such places. [U] what that is once the emitters are gone.

## 5. Blocks for new bricks
- In the lab blocks are read in the frame's own thread and hold it: 15 kt up to 1 s, an air burst 5 s at its start, 1 Mt up to 9 s [C]. The game copies palettes within a budget and reads on a worker (`GasBricks`) [C]; whether that keeps up with some 2000 cloud bricks is [U].
- **Most need none.** A brick that lies wholly above the highest ground under it is open air and asks nothing. Only the foot's bricks are read. [T]
- A brick not read yet is guessed from the surface (`GameBlocks.estimate`) and mended later. It may be drawn, for no matter is lost by a wrong guess: the smoke lives in the step.
- A missile in flight lets all be prepared ahead (`Matter.expect`): the bricks, the height map, the step's memory and programs (`MatterWarm`). A burst nobody foretold does it in its first second, behind the flash.

## 6. Saved worlds and replay
- A world saved by any older version shows the new cloud: the detonation is the same record. [T] A burst saved at 5 minutes comes back as for a joiner.
- **Replay:** the age comes from the recording (`RecordedBursts`, `NukeClock`). A seek forward goes on by steps, a seek back begins anew: a wait of a second or two of the card. Keeping states to jump between would cost 280 MB each; not done.
- **Export** draws frames slower than time: steps follow the age, and the frame waits for its solution. A camera feed never steps (`MatterView`). [T]
- A paused game or a frozen tick holds the age and so the cloud.

## 7. Memory and time
| RTX 4060 Ti, 1080p, milliseconds of the card a frame, all of the cloud [C] | mean | 99 of 100 under | worst |
|---|---|---|---|
| 15 kt on the ground, 1 to 150 s | 7.2 | 14.2 | 15.5 |
| 15 kt at 592 m, 1 to 60 s | 2.4 | 5.1 | 8.6 after 1.5 s, 32 before |
| 1 Mt on the ground | 5.2 | 13.6 | 11.1 after 45 s, up to 100 before 24 s beside reading of blocks |

The march is 5.3 of the 7.2. One solution, median / worst: step 2.7 / 6, filling 2.5 / 5.5, light 3.2 / 7.6, rim 1.2 / 2.6. **The worst frame breaks the rule that no frame grows by 8 ms.**
- **Limit to hold: 6 ms on the mean and 8 at worst at HIGH on that card.** What is there to take: two sizes of bricks at once make the worst frame (one size sooner); bricks far apart in the pool make the march up to 2.3 times dearer, not the
  empty room [C] (pack them, or keep the pool tight); parts cut finer, so that a slow one takes two frames.
- **Memory** [T]: the step 280 MB [C]; a drawn-only brick about .33 MB with its third place, so 1500 are .5 GB and 2300 are .75. HIGH today takes 434 MB in all. `MatterMemory` decides by what is free.
- **By setting** [T], look not judged: HIGH 264 cells high; MEDIUM 200, less than half the cells; LOW 132, an eighth. `MatterCost` lowers the count of drawn bricks and the rays first, then steps a second (12, 8, 6), and never the cloud's size.
- **Several bursts:** each needs a state. The one that fills most of the view has the full grid; the next three the half grid (some 40 MB, an eighth of the work); older ones share solutions in turn. A state can always be made again from its seed, so one may be given up and come back. Two at once were never run. [U]
- **Weak cards:** [U]. On an RTX 3050 laptop the solver took 33 ms for 350 bricks; the step at 132 is reckoned at 1 to 2 ms there, the march is the question. Without OpenGL 4.3 there is no cloud, as today.
- **AMD and Intel:** [U]. Needed: 16-bit whole-number images, atomics, indirect dispatch, all core in 4.3. Registers of the changed `march.csh` are to be counted (`registers.py`); `main` is at its limit for great waves.

## 8. Shader packs
The engine's picture is laid over the frame after the pack's passes, so the cloud looks the same under any pack, lit by our `Daylight`, hazed by `PackAir` [C for today's cloud, U for this one]. The pack neither lights nor shades it. To be looked at: the day dimmed by the eye
against a pack's own exposure; the cloud's shadow on the land; water that mirrors a sky without our cloud; far land drawn by a LOD mod in front of the foot.

## 9. The ball, the eye and the halo
- **`NukeBall` and `fx_nuke_ball` carry the ball from the flash on,** as now: the goal says the first seconds are not worse than today. The step begins at 1 s behind it. From `GIVES` to `GIVEN` (.17 to .26 of the roll-up, some 2 to 3 s at 15 kt) the ball goes and the same fire stands in the smoke. Place and size are one
  law by then (section 3). Brightness must be one too: the march's white term takes `NukeExposure`'s film curve. Two fires over each other read as a sticker: this is the first thing to look at in step 3.
- **`NukeLight` keeps the eye:** the dimmed day, its return, `daylightGain`, `frameExposure`, the setting without flash. The lab's tape carried a dimming of its own; it is dropped. The light on land, mobs and houses stays `FlashLight`'s.
- **`Detonated.Ball`** keeps only the far light on other matter (`beyond`, `wide`); the cloud's own smoke is lit by the glow field.
- **Halo:** while the ball is drawn, `NukeExposure.halo`. After it the smoke's fire has none: `FxBloom` takes light from quads only [C], and the lab laid the halo on by the processor, outside the times above. The engine gives its fire over white
  as a second small picture, `FxBloom` adds it to its first level. Price [U], some .2 to .5 ms [T]. OFF and LOW go without.

## 10. The fire's own clock
The shape goes by yield^.2, the fire by yield^(1/3); 15 kt is the measure and does not change. At 1 Mt the fire's second is 1.75 of the cloud's, at 1 kt .7: a megaton stays red longer after it has become a mushroom. It rests on the handbook's megaton,
seen glowing for 50 s to a little over a minute. Cooling, soot's lightening, the light on smoke and the heart's temperature read it; the lumps take over heat by it and matter by the cloud's clock.
- It runs in the picture program [C]; it is **not in the lab's engine films** [U]. It changes formulas only, no pass.
- `NukeBall.stands` and `FlashLight` go by the roll-up, which is the cloud's clock. At 1 Mt land would darken while the smoke still glows. The light that is **seen** takes the fire's clock; heat that burns players, mobs and blocks stays as it is. [T]

## 11. Order of work
Each step is seen in the sandbox or on a map, behind a development property until step 7. Sizes: S up to 300 lines, M up to 800, L over 800, tests apart.

| Step | What is seen | Check | Size |
|---|---|---|---|
| 0. Sources of the trial into the repository, brought up to `main` (1709 changed `Matter`, `MatterEngine`, `MatterBlocks`, `src_m.csh`; 1710 is a trial and brings nothing in). In the lab: the cloud from 150 s to its end, the fire's clock at 1 kt and 1 Mt, rough ground | the lab's films | by eye against `nuke-cloud-goal.md`, point 7 above all. **If the late cloud fails, stop here** | M |
| 1. `CloudLaw` in Java, `MushroomModel.shape` by it | today's ball and cloud at the new size | against the Python numbers to .1 %; difference from today written down; tests of ball, light, sounds | S |
| 2. Step, drawn-only bricks, filling, third place | the grey cloud on flat ground, 15 kt | fingerprint against the lab's film at 2 to 60 s; ordinary smoke the same to the byte | L |
| 3. Glow, white, the change from `NukeBall`, eye, halo, fire's clock | fire, from flash to 60 s | film of 1 to 6 s frame by frame: no jump of size or light; 1 kt, 15 kt, 1 Mt; ground and air | M |
| 4. Parts over frames, packed bricks, blocks in the background, prepared ahead; moving camera | the same, flying and turning | `-Dmatter.passes`, `-Dmatter.calls`: limits of section 7; no thread over 8 ms | M |
| 5. Height map, foot, wave, other smoke drawn in, water | a burst on hills and in a town | beside today's, near and far; a strike in the stem's foot | M |
| 6. Join, seek, leap of the clock, old world, export | who joins at 5, 60, 300 s sees the same cloud | `mp_scenario.sh burst`, the `replay` scenario, `old_world.py` | M |
| 7. **The old cloud goes** (section 2), rules and design documents rewritten | nothing new | no name of it left; ordinary smoke to the byte; full build | M, mostly removal |
| 8. Settings, several bursts, weak cards, other makers | four bursts at once | one weak and one AMD card, `weak.sh`, `registers.py` | M |
| 9. Shader packs, LOD mods, night, sunset, wind, a whirl | each in turn | `look` cycle, then Artem's eye | S |

Steps 2 to 7 are one branch: merged with both clouds in it, it would break "one task, one solution". Files shared with other work: `MatterEngine.java`, `Matter.java`, `march.csh`; each change is announced in issue 1691.

## 12. Risks, the greatest first
1. **The late cloud.** In the picture program it now lives to its end: to 20 min it widens, flattens, thins and goes, 15 kt by some 27 min [C]. Not yet drawn by the engine [U]. Left: a bulge in the stem from 6 min, which the wind's shear makes;
   a megaton tops at 17.5 km and stops after 4 min, where measured ones reach 21 to 24 in 5 to 7; the lean is half of what it should be.
2. **The frame.** 15.5 ms at worst on a middling card with nothing else drawn, and the game, the wave's dust and its fires come at the same moments. Way out: section 7; then a smaller grid by default, which costs folds.
3. **The foot.** Flat in all that was seen, while a player stands nearest to it: height map, wave, ruins and the solver's smoke meet there. Way out: the step gives cap and stem only and the engine keeps the foot, with a seam to hide.
4. **The change from ball to smoke** is shown by two programs with two laws of light. A jump there is in the first seconds, which everybody watches.
5. **Reading blocks and the start:** seconds of stall in the lab. The cure (open air asks nothing) is simple but untried.
6. **Other cards.** One maker, one model tried; the changed march may pass a register limit and lose far more than its work says.
7. **Several bursts** in memory and time: reckoned only.
8. **Small faults known in the films:** pops of a lump's shade after new bricks, softer folds than the picture program, a paler cap at 22 s, a change of sharpness when cells grow.
9. **Two owners in `mod/matter`:** the trial's patch is older than `main`, and work on the solver goes on.

Left for Artem: whether the cloud's new size may also move the fallout's (section 3), and the picture at steps 3, 5 and 9.
