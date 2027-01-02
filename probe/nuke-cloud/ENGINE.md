# Can the "joined" cloud be carried into the game? A check, 1 January 2027

**Yes, if** two things are agreed first: the engine may let smoke of the great cloud dry and sharpen (today it keeps account of every gram), and the solve is left out where the air is given, or some 8 ms of every frame on an RTX 4060 Ti is accepted (reckoned). The given flow itself fits. The proof holds the cap whole to 60 s, where today's tears; but at 22 s it looks **worse than today's**, and nowhere after 10 s does it have joined's furrows. That the port will look like joined is **not proven**.

Base: commit 5c2b6ae1. Paths: `M` = `mod/matter/src/main/java/ua/zentix/matter/`, `S` = `mod/matter/src/main/resources/assets/matter/shaders/`, `I` = `mod/src/main/java/ua/zentix/incoming/client/matter/`.
Trial: worktree `engine/wt` (detached, nothing committed or pushed), patch `engine/proof.patch` (all of the trial, made from `engine/wt2`, the newest copy). Everything lies under ``.
**Measured** = RTX 4060 Ti, driver 595.112, unchanged public code, GL timers by pass. **CPU** = llvmpipe, for pictures and counts, says nothing of time. **Reckoned** and **guess** are marked.

## 1. What the engine does today
- **Motion is already given by a law, and then also solved.** `S/force.csh roll()` holds the air to Hill's vortex + drawn-in stem air (`DRAWS`, `STEMS`) + 12 lobes (`S/lobes.glsl`) + baked eddies (`S/eddies.glsl`, 32³ x 28 frames), at a rate `ROLLS` = 20 x rise / radius (`M/MatterEngine.java`, `Law.rolls`).
  The body (place, radius, half height by age) comes from `I/Detonated.java bodies()` -> `Event.vast(cap, cell, grown)` -> `M/Matter.java whole()`. So "the flow is given" is no new idea there; only the law is another.
- **Solved each step** (`M/MatterEngine.java velocity(), pressure(), matter()`): air along itself (MacCormack), forces, pressure on nested levels, then eight quantities along three axes (`S/adv_m.csh`, conserving, van Leer).
- **Bricks** of 16³ = 4096 cells; most: LOW 320, MEDIUM 448, HIGH 640 (`M/MatterSettings.java`) = 1.3 / 1.8 / 2.6 M cells, .59 MB a brick.
- **Cells of the cap are forced coarse:** a tenth of its radius as a ball, a fifth once grown (`I/source/Mushroom.java cell()`), because "with finer ones the grown cap parts into towers". Joined has 50 to 70 cells to a radius, the engine 5 to 10. **This, not the card, is why today's cap is smooth.**

| Measured, HIGH | 15 kt, 8-60 s | 1 Mt, 20-120 s |
|---|---|---|
| bricks in use, mean | 498 (2.0 M cells) | 507 (2.1 M) |
| by cell size | 126 of 16 m, 189 of 32, 95 of 64, 88 wider | 84 of 64 m, 247 of 128, 114 of 256, 61 of 512 |
| step, air and matter | 15.1 to 21 ms | 15.1 to 19 ms |
| light of a new solution | 6 to 8 ms | 5 to 6 ms |
| picture, a frame, 1080p | 2.6 ms at 9 % of the view | .7 to 1 ms (small in view) |

Of a 15.4 ms step: matter 4.7, air along itself 2.1, pressure 2.7, edges and means 2.2, the drawn parcels 1.3, force .7, the rest 1.7.
At 20 steps a second that is some 8 ms of every frame at 60 FPS. Steps of .1 s (`Matter.EARLY`, `GREAT`, 2 to 4 s after the burst, once the front has passed the eye) halve it; the lab runs stayed at 20 a second.

## 2. What is there, what must be added
| Part of joined | In the engine | To do, where |
|---|---|---|
| given flow | `roll()` has the place, the clock, the body | replace `roll`, `drawn`, `lobes` by the short law: `S/given.glsl` (110 lines in the trial), called in `S/force.csh`; `ages` beside `risen` in `M/MatterEngine.java` and `M/Matter.java whole()`. In the cloud's own measure, so one law for all yields |
| lean by wind | body drifts with the wind (`Mushroom.Rise`) | the stem's axis by height; joined's `D[]`, a table of some 64 numbers from `Matter` |
| eddies of five sizes | one baked size | octaves that ride the flow. Trial: walked back along the law in every cell, dear. Port: the way kept on nodes, as `S/coords.csh` keeps parcels, and as `S/ride.csh` of #1693 does |
| eddies under a cell | drawn knobs; #1693 `M/Stir.java`, `ride`, `stir`, `astray`, `churned` | take #1693 if it passes; it moves only the picture (`matter.small.moves` 0) |
| hot parcels that feed | 16 places of lift round the ring (`Mushroom.lift`) | 14 parcels stepped on the processor, handed on as `Emitter`s with a moving `Shape` |
| heat as its own field | `S.w` is carried already, as buoyancy | where the flow is given buoyancy moves nothing, so the same number is free to be heat. Needs cooling by open sides in the `SLOW` part of `S/adv_m.csh` |
| glow by temperature | `S/hot.glsl`, `S/light.csh`, `I/source/Mushroom.hot()`; four bodies | works as is (proof at 6 and 10 s). Joined's black-body colour and tone would be tuned here |
| dust at the foot | `stem`, `bank`, `foot`, the wave | a layer the draught takes up: `Mushroom`, an `Emitter.ring`; the trial's flat disc is poor |
| crisp edge, drying, feeding | none, and against the account of matter | **needs a decision**: joined makes and destroys smoke to stay crisp (`j.py settle()`: feeding of the ring, furrows cleared, what is left outside the flow fades, `CRISP`, dust). The proof shows it is no extra: without it the cap is soft and drags a second one under it. Here each gram is counted (`S/account.glsl`, `born = matter + settled + dispersed`), so it needs its own word there, or is left out |

**Does a given air fit the rules?** Yes.
- Pressure still runs after it and mends what the law does not know (walls, hills). Divergence in the trial: the log's `div` is .2 to .8, today's .03 to .2: about ten times more, still to be brought down (eddies read point by point, not as a field without sources on the cells' faces).
- Shut faces stay shut: `force.csh` leaves them at 0 before the law is asked. Rooms, solids and ordinary smoke are untouched: the law acts only on bodies named by `Event.vast`, four at most, and fades out by 2.6 radii.
- Wind is added to it as to `roll()` today. A strike beside a live cloud, inside 2.6 radii, has its smoke carried by the cloud's air; today too, but more weakly. Not tried.
- `Mushroom.cell()` may go down to a fortieth of the radius: its reason (the cap parts) goes with the solved cap.

**Found by the trial, must be mended first:** the picture knows only 32 bricks of a level in height round the eye (`S/page.glsl`, `M/MatterEngine.java` `PAGE_Y`): +-2 km for cells of 8, 16 and 32 m, and 8 m cells only within 4 km. Above and beyond, the cap is solved fine and **drawn from 64 m cells**. The mend: 64 in height, the window from under the eye upward (five lines, 3 MB more; the 8 m cells' 4 km stay).

## 3. Drawing
Measured, 1920 x 1080, today's 15 kt at 22 s, one state, three frames a step:

| Share of view | march | whole picture a frame |
|---|---|---|
| 9 % | 1.8 ms | 2.6 ms |
| 21 % | 2.5 ms | 3.4 ms |
| 54 % | 4.5 ms | 5.6 ms |

- So 1/20: about 2.2 ms, 1/6: about 3.1 ms (between rows), 1/2: about 5.4 ms.
- With 2.8 to 3.7 M cells (`weak.sh`, 680 to 900 bricks of ordinary dust): 1.5 to 3.2 ms at 21 to 100 % of the view. More cells do not make the picture dearer there. That is another, simpler march than a great cloud's.
- Reads, counted in the proof at 10 s (CPU, 1280 x 720, `count=1`): march 89 a ray at 24 degrees, 108 at 12 degrees, 10 to 25 M a frame; light 119 M a solution (1.95 M nodes x ~60).
- **Self-shadow in furrows is not the fear.** It is swept once a solution on nodes two cells apart (`S/light.csh`), not per pixel; its price goes by bricks: 6 to 8 ms a solution at 500. With cells of 8 m the nodes are 16 m apart and furrows are lit by it; today they are 64 to 128 m apart, which is what #1693 found as "the cap is smooth by its light".
- Not measured: a cloud of 3 to 4 M cells as the great cloud's march draws it, on a card.

## 4. What a step would cost with 3 to 4 M cells
- Measured: 22 to 29 ms at 680 to 900 bricks (one part a step), + light 3.5 to 4.3. Joined: 7.0 ms on the same card. The engine is three to four times dearer a cell: eight quantities, conserving, three axes, nested levels, pressure.
- At 10 steps a second: some 5 ms of each frame at 60 FPS, + picture 3 = **about 8 ms** (reckoned). At 20: about 13 ms. HIGH's own budget is 12 ms, MEDIUM's 7 (`MatterSettings`).
- Inside given air, air along itself and the pressure can be left out where no wall stands: up to some 40 % of the solve (reckoned from the passes). Not tried.
- The trial's own eddies in `force.csh` have not been timed on a card.
- On an RTX 3050 laptop (33 ms at 350 bricks, `.claude/rules/matter-bricks.md`) such a cloud does not fit: it must do with today's count, so about half as fine.

## 5. 1 Mt
- Law (`MushroomModel.shape`): at 60 s the cap is 8.9 km wide, top 8.9 km; at 120 s 13.7 and 13.4 km; at 240 s 18 and 18.3 km.
- In the cloud's own measure it is the same cloud, so the same count of cells. Cells of 64 x 16 m give 70 to a radius at 60 s: some 650 bricks for the cap (reckoned); 128 x 32 m give 54 at 120 s, some 350. It holds within 640 to 900 bricks.
- Seen from 25 km a cell of 64 m is some 3 pixels at 1080p. Matter is drawn to 48 km (`MatterEngine.reach`).
- Measured today: the same price as 15 kt. The picture falls apart by 120 s (`engine-1mt-today.jpg`): the solved cap tears. A given flow would cure just that; not run here.
- The lab's sky stands at 20 km (`mod/matter/src/lab/resources/matter/scene.csh`), so its pictures from 25 km are empty. A fault of the lab, not of the engine; mend it before 1 Mt is judged.

## 6. The proof
`engine-proof.jpg`: 15 kt, burst at 160 m, 6 km off, morning, no wind, engine's own light; rows today / given flow with matter kept / given flow with drying and sharpening; 10, 22, 60 s. Today's row from the card, the others from the CPU.
Cells .25 of today's (`-Dincoming.trialCell`), dust at the foot laid as one flat layer (`trialDust`), page window mended.

- **First run (`engine/p3`), flow as in joined:** good at 3 to 10 s; from 14 s half the gas hung under the cap as a second cap. The gas that stands outside the flow's closed body is left behind. It was not the mod's own `foot` gas: without it the same picture (`p4`).
- **Second (`p5`), the flow's body 1.18 times wider than the gas, held from the start, eddies dying at its edge:** ball, fire, billows at 6 and 10 s right; by 22 s a smaller rag left, and the cap **smooth, its billows smeared**.
- **Third (`p6`, from `p5` at 10 s), 900 bricks, with joined's drying outside (1.5) and sharpening (3):** at 22 s cap, neck and stem are clear, edge firmer; furrows still shallower than joined's, a rag round the neck. Some 20 % of the matter was dried between 10 and 19 s (log, `dust`). A grey band under the cap at 14 s: colour not followed up.
- **What holds it back:** at 22 s with 640 bricks the finest were 137 of 16 m and 206 of 32 m, because some 180 more go to wide cells round the cloud; joined has 5.5 to 13 m. With 900 (3.2 to 3.4 M cells) 300 to 345 of 16 m. Which part of the smoothness is cell size and which the lack of feeding was not taken apart: the third run changed both bricks and sharpening.
- **40 and 60 s (`p6`; `engine-proof-40s.jpg`):** the cap stays one whole body, where today's is torn into three at 60 s. But it is smooth, narrower than today's, on a thin plain stem. At 40 s 900 bricks were all in use and some were refused.
- **Against today's picture, by eye:** 10 s about equal (rounder, a thinner stem); 22 s **worse** (softer, a rag under the cap); 40 to 60 s better in shape, no finer in billows.
- Not done: stem's lean and wind, feeding of the ring, cooling by open sides, 1 Mt, timing of any of this on a card (the patch is not public, so it stayed off the rented one), a check that ordinary smoke is bit for bit the same with the trial off, unit tests, motion by film.

## 7. Risks
1. **Price.** Three to four times joined's a cell today; the light of a solution comes on top. Without leaving out the solve in given air it takes some 8 ms a frame on a 4060 Ti at 10 steps a second (reckoned), and weak cards get half the fineness.
2. **Keeping every gram against looking crisp.** Shown by the proof. Either an exception in the account for this one body, or a softer cloud than joined's.
3. **Cells.** 640 bricks do not reach joined's fineness at 22 s and later; the brick budget round the cloud must be cut, or the limit raised to some 900 (530 MB at .59 MB a brick). Until then the late cloud is the weak part, as in joined itself.
Lesser: strikes and wind inside the given air; hand-over at the end of the law's life; old worlds' clouds after a join.

## 8. Order of work
1. Page window in height; the lab's sky at 50 km. Small, useful without the rest.
2. The given flow in place of `roll`/`drawn`/`lobes`, cells to a fortieth of the radius, judged on 15 kt at 10, 22, 60 s against today's. Old law out in the same change.
3. Eddies kept on nodes, riding; timed on a card at once. With #1693, one system, not two.
4. Leave out pressure and air along itself in given air; steps of .1 s from the start of the cloud. Time again.
5. Drying, sharpening and feeding with their line in the account; then dust at the foot, the stem's lean by wind.
6. Heat's cooling law, colour of the glow.
7. 1 Mt, ground bursts, hills, a town, a strike beside the cloud, a joiner; `check.sh`, `same.sh`; MEDIUM and a weak card.

## 9. The great cloud with a step of its own
**Verdict: yes.** The step of `ways/form/final/j.py` runs as plain GLSL 4.3 compute, looks the same, takes **3.0 ms on an RTX 4060 Ti (worst 4.1 at 15 kt, 4.9 at 1 Mt)**, some **.6 ms a frame** at 60 FPS and 12 steps a second, and holds **261 MB**. The step is no longer the question. What is left unproven is the other half: the engine lighting and drawing this smoke, which will cost more than the step.

### The proof
Code: `own/own.py` (storage, passes, drive), `own/glsl.py` (turns the bodies of j.py's kernels into GLSL, so the formulas are j.py's own and a later j.py can be run through again), `own/run.py` (either step, same picture code), `own/glsl/*.csh` (the 17 programs as made). Context asked for: 4.3 core; no extensions. Only images, buffers, atomics, `glDispatchComputeIndirect`, as `mod/matter` uses, but for the 16-bit whole-number formats (core in 4.3).
- **Storage:** blocks of 8 cells in one atlas, a table old and a table new; the list is made anew on the card each step, nothing is read back for it. Room for 8192 blocks = 4.2 M cells. Warp's version: some 2900 MB, dense. The box of j.py stays, only as a table.
- **Smoke as 16-bit whole numbers, not halves:** halves are cut off at each store, and the smoke lost .1 to .5 % in ten seconds. Now the sums agree within .01 % at 10 s.
- **Equal?** `engine-own-step.jpg`, 15 kt on the ground, same start, j.py's picture code. At 4 and 10 s one does not tell them apart (.2 of 255 between pictures; correlation of the gas .9998). From some 12 s the hot parcels, which push each other, go other ways: at 22 s the caps differ by 17 of 255, as much as Warp differs from **itself** when the parcels' start is nudged 2 % (16.7); at 60 s 14.3 against 13.8. Same kind of cloud, another throw. Grain at 22 s is 3 to 8 % lower than that Warp run, 2 to 5 % than the nudged one; at 60 s equal. Motion was not watched on film.

| RTX 4060 Ti, driver 595.84, RES 264 | live cells | step, median / worst | steps a second | a frame at 60 FPS |
|---|---|---|---|---|
| 15 kt ground, 1-4 s | 3.0 M | 2.5 / 3.2 ms | 12 | .50 ms |
| 4-10 s | 3.3 M | 3.0 / 3.2 | 12 | .61 |
| 10-22 s | 3.1 M | 3.0 / 3.2 | 12 | .60 |
| 22-30 s | 2.8 M | 2.8 / 3.0 | 12 | .56 |
| 30-60 s | 2.3 M | 2.4 / 4.1 | 5.9 | .24 |
| 1 Mt ground, 4-10 s (its dearest) | 3.6 M | 3.2 / 3.4 | 12 | .64 |
| 1 Mt, 10-22 s (its worst step) | 3.2 M | 3.1 / 4.9 | 12 | .62 |
| 1 Mt, 60-150 s | 2.8 M | 2.9 / 3.0 | 2.0 | .09 |

- Passes at 10-22 s: speed and eddies .92, carry there and back .70, settling .60, feeding .18, dust on the ground .31, the rest .1. The dearest single one is 1.1 ms, so spreading a step over frames needs no cutting of passes (not tried; reckoned from the timers).
- Ages above are j.py's 15 kt seconds; at 1 Mt real time runs 2.3 times slower, so there are fewer steps a real second than in the table.
- Warp on the same card: 6 to 8.4 ms a step by the clock, its own parts on the processor included.
- RTX 3060, an earlier build without the half-fine eddies: 4.1 to 6.6 ms, worst 7.4 (1 Mt 8.0). High burst (592 m) and 1 kt fit too, at less.
- Against the engine's own way (sections 1 and 4): 22 to 29 ms for as many cells.
- **Not run:** inside Minecraft, on AMD or Intel, on a weak card, two clouds at once.

### Where the engine would take it in (paper)
1. **Step:** a class beside `M/MatterEngine.java`, called from `M/Matter.java` where the engine's steps are; its law and numbers from `I/source/Mushroom.java` and `I/Detonated.java bodies()`, which then name no emitters for the cloud.
2. **Into bricks that are only drawn.** The picture finds matter by level, `S/page.glsl brickAt`, cells by `CELL[level]`, places by `org`. A great cloud becomes one more level with its own cell (3.2 m at 1 s, 7.7 at 22 s, 15.6 at 60 s), its own zero and the lean by height (j.py's `D[]`). Two blocks a side make a brick of 16 with its apron. They need what the picture reads, not the solver's state.
3. **Light and shadow:** a second form of `S/look.csh` writes extinction and colour from gas, water, dust; then `S/light.csh`, `S/rim.glsl`, `S/shade.csh` and the shadow on land go over them as over any brick.
4. **Glow:** its heat is carried in each cell, so `S/light.csh` takes it from there (`GLOW`), in place of the four bodies of `S/hot.glsl`.
5. **March:** `S/march.csh` in its program for great clouds. Between two solutions it shows the moment from both by the flow (`docs/design/matter/picture.md`, "Between two solutions"), so the step must hand over its speed too; at 12 a second that is further apart than now. To be proven first.
6. **Mixing with other smoke:** the march walks the finest level at a place. Where cloud and ordinary bricks lie over each other, both must be added. This is the one real change in the walk; careful with registers (`.claude/rules/matter-picture.md`).
7. **Flashes, fires, rings behind smoke** ask `matter_front.glsl`, made by the march: nothing to do.

**What it will cost (reckoned, the weak point):** 3 M cells are at least 750 bricks of 16, with half-empty ones perhaps 1100. Light took 6 to 8 ms a solution at 500. So 9 to 18 ms, at 12 a second **2 to 3.5 ms a frame**, and the march some 3. Together with the step about 6 to 7 ms at 60 FPS. Light at every second step, or on nodes four cells apart for what lies deep, is the place to save.

### What walls, hills and wind would lack
- **Hills and walls:** the step knows flat ground at one height. The cap does not mind. The foot, stem and the dust on the ground (`fpath`) would run through a hill or a tower; the depth of the scene hides what is behind, but dust would not pile up or go round. Mend: the engine keeps the ground dust and the wave (`Front`, `bank`), which know walls, and the own step has only cap and stem; or a map of heights in its settling.
- **Wind:** by height and with gusts it is there, one direction only; the mod's turning wind needs two numbers a height in place of one. A change of wind during the cloud goes in by the same table.
- **Other strikes:** their smoke inside the cloud would not be carried by it, nor the cloud stirred by them, unless the law is also given to the engine's air there (`S/force.csh`, as now with `roll()`).
- **Fallout, drops, dust that settles:** counted from the engine's matter today (`S/account.glsl`); from the cloud they would come by law.

### "One task, one solution"
**Against:** it is a second carrier of smoke: two storages, two kinds of steps, a border between them at the foot, each fault in light or walk to be looked for twice, and no walls in one of the two.
**For:** the task is not the same. The engine finds out how air moves between walls; here the motion is known and only billows are carried. Forcing one to do the other cost both ways: 22 to 29 ms against 3, 640 bricks too few, and in the engine `roll`, `lobes`, baked eddies, `thin` and coarse cells exist for this one cloud.
**My view:** it holds to the rule if it **replaces**: the great cloud leaves the solver wholly (those parts go out in the same change, no switch back), light and picture stay one, and the new part is a general "smoke carried by a given flow", without weapon words. With the old cloud kept beside it, it breaks the rule. It is a change of the engine's foundation, so a design document and review come first (AGENTS.md, "The standard way first").

### Next, in this order
1. In the lab: one frozen state of this cloud as picture-only bricks, lit and marched by the engine. Look and price of light decide all; some hours, no solver work.
2. Then the motion between solutions at 12 steps a second, on film.
3. Then the step in Java beside the engine, the foot handed to the engine's wave, the old cloud out.


## 10. The engine's light on the smoke of the own step
**Verdict: yes, the look survives, and it is cheap; but not in the engine as it is.** Form, furrows, lobes, wisps and stem come through whole. Fire comes through only after two changes of the light: heat kept in every cell, and the picture code's own fire tone. Without them it is flat orange blobs. White cap against brown stem comes through only with colours tuned for the game's brighter light; my tuning is a proof, not the final one. On an RTX 4060 Ti at 1080p and 60 FPS the whole cloud (step, filling, light, drawing) comes to **some 3 to 5 ms a frame on average (added up from separate timings)**, where section 9 reckoned 6 to 7. **Still unknown: motion.** All of this is standing clouds.

Sheet: `engine-own-light.jpg`; the same scale down each column, rows: the game today / own picture code / own smoke in the changed engine / own smoke in the engine as it is. Light: the sun of j.py, so that rows 2 to 4 compare; under the first proof's morning light: `engine/light/tint.jpg` and `mt.jpg`.

### The way in
The cloud's cells are resampled into the engine's own bricks, at the level nearest its cell: 4 m at 6 s (cell 4.3), 8 m at 22 s (7.7), 16 x 8 m at 60 s (15.6), 64 x 16 m for 1 Mt at 60 s (41.6); dust on the ground in 16 m; parents above. **Why:** the cloud's cells fall on the levels almost by themselves; light, shadow, march, mixing with other smoke and things in front work unchanged. A march that reads the cloud's box would be a second walk, second light and second shadow. This replaces point 2 of "Where the engine would take it in".

Changes needed (trial switch `-Dmatter.own=true`, patch `engine/light/wt2.patch`):
1. Heat in every cell; it rides in the free half of the looks' colour, no extra read. No price measured.
2. The fire tone of j.py in place of `burns()`, and no white added at the hottest.
3. The window of fine levels must stand round the cloud, not the eye (4 m cells reach 2 km from the eye, 8 m 4 km). Done in the lab only; in the game it has to serve eye and cloud both.
4. Colours converted from j.py's tone curve to the game's, then tuned.

### What survives
| | Engine as it is | Changed engine | Still lost, and what it takes |
|---|---|---|---|
| Fire: bright crests, red flanks, dark folds | lost | there | less red glow between lumps, no halo: the mod's bloom, and the fire's light on soot (one lamp is not enough: all brown or nothing; needs glow spread over light nodes) |
| Furrows, lobes | there | there | softer: light stands on nodes two cells apart, march at half resolution |
| Shade in the folds | weaker | weaker | less sky fill inside creases; a number, not a new pass |
| Edge | crisp at 22 s, softer at 60 s | same | finer bricks at the rim, if wanted |
| White cap, brown stem | all sandy | reads at 22 and 60 s and at 1 Mt | white and brown stand in patches, a brown one on the crown; brown too strong at 15 kt. The water's share is patchy: for whoever owns the colour |
| 1 Mt at 60 s | works | works | softest of all: 64 m cells across, since the 32 m level would take 10 700 bricks |

**Through binoculars** (fov 4 to 10, `engine/light/zoom.jpg`) it is blurred and a faint grid shows: there is nothing below 4 to 16 m. The engine's drawn fine detail was off; turning it on for this smoke was not tried.

### Prices (RTX 4060 Ti, driver 595.112, GL timers, 1080p, ms)
| State | bricks | light a solution | of it the shadow on land | frame at about 1/20 of the view | 1/5 | 1/2 |
|---|---|---|---|---|---|---|
| 15 kt, 6 s | 1537 | 5.5-5.9 | 1.1 | 1.08 (march .53) | 1.28 (.63) | 1.83 (1.03) at .55 |
| 15 kt, 22 s | 1600 | 5.6-5.9 | 1.2 | 1.19 (.58) | 1.40 (.78) | 1.76 (1.03) at .52 |
| 15 kt, 60 s | 1773 | 6.1 | 1.2 | 1.35 (.68) | 1.41 (.80) | 2.04 (1.24) at .69 |
| 1 Mt, 60 s | 1880 | 6.2 | 1.2 | 1.63 (1.06) | 1.99 (1.35) | 2.42 (1.68) at .58 |

- "Frame" is all passes of the picture, every frame.
- **Filling the bricks** on the card: a trial shader takes 1.5-1.7 ms for 1133 to 1276 bricks. The pictures have some 300 to 500 more (neighbours of parents), so reckon 2 to 2.5. Its output was not compared with the bricks of the pictures, which were filled on the processor.
- **Whole, reckoned from these at 12 solutions a second and 60 FPS:** step .6-.7 + filling .3-.5 + light 1.1-1.25 + frame 1.1-2.4 = **3.1 to 4.9 a frame**.
- **The peak matters more than the mean:** step, filling and light in one frame are 10 to 12 ms. They have to be spread over the five frames between solutions. Not done.

### The step brought up to done/j.py
Done: `own2/` (formulas read from `done/j.py` of 23:39; by hand only the new pair of numbers a cell, height and store).
- Same card, same hour, old against new: 1-4 s 2.74 / 2.89 ms, 4-10 s 3.14 / 3.44, 10-22 s 3.08 / 3.08, 22-30 s 2.84 / 2.87, 30-60 s 2.48 / 2.53. **The new fire costs at most .3 ms a step**, .06 a frame. Worst step 4.7 in both. Memory 278 MB, was 261.
- 1 Mt: 2.5 to 3.6, worst 4.5.
- Against Warp (`engine/light/cmp2.jpg`): at 6 s the same (sums within .01 %, correlation 1.0000). From 22 s the lumps of the cap go other ways (.89), as far as Warp from itself when its start is moved by 2 % (.89). The stem stays equal at 60 s; the cap's dust is 12 % less there and its last heat 40 % less, with that heat under .1 % of what it was at 6 s: nothing to see, not followed further.

### Not checked
Motion between solutions (bricks stood still, speed zero): **the next risk**. Inside Minecraft, AMD, Intel, a weak card, shader packs. The wave's own dust front together with the cloud. That ordinary smoke is the same to the byte with the trial off. Two clouds.

### Next
1. Film of 10 s: the step running beside the engine, bricks filled on the card, solutions 12 a second, motion between them by the cloud's speed; work spread over frames, worst frame measured.
2. Colour and shade in the folds tuned by the owner of the look, in the game's light.
3. Only then Java in the mod.

Files: `engine/wt2` (trial copy), `engine/light/` (`wt2.patch`, `state.py`, `bricks.py`, `final.py` the sheet), `own2/` (step, `brk.py` the filling). Nothing committed. The card is down: about 40 minutes, .1 $.

## 11. Motion
**Verdict: it moves well, and it holds the frame.** The cloud of the own step runs in the engine's light without a beat at 12 a second, without ghosts and without swimming of the whole. What is left is small: patches at the soot's edge that change in one or two frames, and a soft change of sharpness when the cells grow. On an RTX 4060 Ti at 1080p all of the cloud costs **4.7 ms a frame on the mean, 10.4 in the worst** at 15 kt. It is proven in the engine's lab with a still camera; not in Minecraft.

Film `engine-own-motion.mp4`, 1080p, 60 a second: 15 kt ground from 6 km, 1 to 30 s in real time, then a wider view to 150 s six times faster; from 0:49 1 Mt ground from 25 km, 5 to 45 s in real time, then six times faster. Strip sheet `engine-own-motion.jpg`.

### How it runs
The step's numbers (source, size, wind) are a tape from `own2`; the step, the choice of bricks, the filling, the light and the picture all run on the card, in the lab's process. One solution is made in five parts over the five frames before it is wanted: step A; step B and which bricks; filling; light; rim. The engine's picture held two solutions; a third place was added where the next one is made while two are shown.

### What was looked for
| | Found |
|---|---|
| Jerks between solutions | none: the change from frame to frame is the same in all five (80, 83, 87, 87, 86) |
| Ghosts, swimming | none seen in the frames looked at |
| Fire tearing | none. Soot closes over fire by patches, some in one step of two or three frames |
| Bricks appearing | small pops at the soft edge, a tile of 24 px by up to 9 of 255 for one or two frames (15 kt: 4.99, 8.15, 11.30, 12.57, 12.84 s). They come mostly in the frames after new bricks; **the cause is not proven** |
| Cells growing | 4 to 8 m at 8.0 s, 8 to 16 at 35.2, 16 to 32 at 78.2. It goes over about a second; the one at 36-37.5 s can be seen: folds get softer and the light shifts by about 8 of 255 a film frame |
| Edge | a fine comb on soft edges when enlarged: the march's jitter at half resolution |

**Worst second: 4.3 to 5.3 s at 15 kt** (real-time part; third row of the sheet). In the fast part 36.2 to 37.5 s. At 1 Mt 28.0 to 29.0 s (a thin dark lip at the left edge of the cap thickens in spots), in its fast part about 89 s, the change to wider cells.

Found and cured on the way: the cloud faded out and in at the start and at the camera's cut (the picture was lit again from empty volumes); the light leapt by 16 of 255 when finer bricks went (light nodes now keep a share of what they had); two changes of cell size in a row; the lab's sky stood at 20 km and hid the 1 Mt cloud.

### Filling on the card against the processor's bricks
15 kt at 6 s, old colours. **Good enough, not the same to the byte.** Finest level: 922 bricks in common, none missing, 88 more on the card (.4 % of the matter). Density: sum +1.1 %, correlation .985, mean difference 1.6 %. Colours and heat: sums +1 %, correlation .985-.988. Wider levels: sums within 2 %, correlation from .993, mean difference 2-5 %. Only the widest (512 m cells) is wrong by 1.4-2.2 times; it is never seen here, but has to be put right. One moment compared, 1 Mt not.

### Timers
RTX 4060 Ti, 1080p, GL timers summed over all passes of the cloud, every frame, the card waited for after each. A run of its own with the film's settings, not the film itself. The five frames of start are left out; the very first was 89 ms (first use of everything). "Worst" is one frame.

| 15 kt | mean | worst | march, mean |
|---|---|---|---|
| 1-10 s | 3.0 | 6.4 | .7 |
| 10-20 s | 4.5 | 7.1 | 2.1 |
| 20-30 s | 5.6 | 8.7 | 2.9 |
| 30-60 s | 3.5 | 7.8 | 2.0 |
| 60-100 s | 4.5 | 10.3 | 3.1 |
| 100-150 s | 5.8 | 10.4 | 4.3 |
| **all** | **4.7** | **10.4** (99 of 100 under 9.8) | |

One solution, median / worst: step A 1.45 / 1.65, step B 1.42 / 1.64, filling 2.17 / 3.32, light 2.74 / 4.38, rim 1.19 / 1.73.

**1 Mt: mean 3.6 from 9.5 to 45 s, 5.2 to 7.0 after; worst 17.7 at 88 s**, when two sizes of bricks stand together (2900). Less sure: before 45 s single frames show up to 36 ms, before 9.5 s up to 90, every pass several times dearer at once, after the processor had held the lab for 1 to 9 s. I take it for the card's clock falling in the pause; the clock was not recorded. 1 Mt has only about 5 solutions a second (a twelfth of its own, slower second).

**The march got dearer than section 10 said, and the price is in the room kept for bricks.** Same cloud, 24-26 s, same 2191 bricks, one card:

| room for bricks | 2300 | 2600 | 3200 | 4000 | 2300 again |
|---|---|---|---|---|---|
| march, median ms | 2.5 | 3.4 | 5.4 | 7.0 | 2.5 |

Empty room costs as much as the smoke. Why is not known (the sky's distance, the engine's fine detail and the seen air were tried and are not it). So the pool must be no larger than needed: with 1500 finest bricks allowed in place of 2100 and room for 2600 instead of 4000, the frame went from 6.9 to 4.4 ms at 1-30 s and the worst of the film from 19.8 to 10.4. The cost: cells grow sooner (8 s, not 10.6; 78, not 95).

**The processor:** the lab reads the blocks of each new brick in the same thread, once 1 s at 15 kt, often .7 to 2 s and once 9 s at 1 Mt. It is in neither the film nor the timers. The game reads blocks in the background; whether that keeps up with these bricks is not checked.

### Colour, two numbers
- `grey=.7`: gas without dust in the cap goes to pale grey with height, the cap's dust less brown. The brown patch is gone from the crown; brown stays under the cap and in the stem. At 14 s some brown still shows on top.
- `deeper=1.5`: the sky's light in folds to that power. Folds read clearly deeper.

`plain=1` gives the old colours. Both are for the owner of the look to set.

### Not checked
Minecraft itself, a moving camera, AMD, Intel, a weak card, shader packs, two clouds, real terrain, the wave's dust with the cloud, air bursts, video memory.

### Next
1. Why empty room for bricks costs the march: a captured frame. It may give back 2 to 4 ms.
2. The pops after new bricks: show the two shown solutions the old set of bricks until the new one is taken.
3. Two sizes of bricks together for a shorter time: it makes the worst frame.
4. Then into the mod, blocks read in the background first.

Files: `engine/wt2` (trial copy; `LabOwnStep.java`, `own_need.csh`, `own_fill.csh`), `engine/light/wt2.patch`, `own2/tape.py`, `engine/film/` (scripts, `f6.mp4`, `mt4.mp4`, timers `m15.csv`, `m1000.csv`). Nothing committed. The cards are down; three were rented one after another, about .25 $ in all.

## 12. The fire
**Verdict: the first ten seconds now look like our own pictures.** In the engine the ball is clipped white with a halo on a dimmed day, goes to gold, to red in folds under lobes of soot, and the smoke stays dark to about 14 s. The air burst runs in the engine for the first time and holds as well. What is still behind: folds are softer than ours, the cap at 22 s is paler and flatter, its underside lacks our blue shade. At 15 kt on the ground the frame is dearer than in section 11, **7.2 ms on the mean against 4.7, worst 15.5 against 10.4**, on another box with the same kind of card. Lab only, still camera, nothing in Minecraft.

Films, 1080p, 60 a second: `engine-own-fire.mp4` (15 kt ground, 6 km; 1 to 30 s real time, wider to 150 s six times faster), `engine-own-fire-air.mp4` (15 kt at 592 m, 1 to 60 s real time), `engine-own-fire-1mt.mp4` (1 Mt ground, 25 km; 5 to 45 s real time, then six times faster; only looked at by eye and for jumps, no sheet beside ours). Sheet `engine-own-fire.jpg`: ours over the engine's at 2, 4, 6, 8, 10, 14, 22, 60 s, ground above, air below. The film of section 11 is untouched.

### What was brought in
- **The step:** `own3`, the whole of `ways/form/fire-end/j.py` (last `best/` and `end_part.py`, not the darkening alone). GLSL beside Warp at the eight moments, both bursts: the glow field's sum within 1 %, largest difference in one cell .008 of 1.
- **Light from within:** the glow field (one number for 4x4x4 cells) goes into the engine's light, so soot by the fire is lit red. The ball lights the ground dust and the smoke round it. Price .14 ms a solution.
- **White ball:** the march lacked our white term; that was the dull orange. Another fault beside it: the engine took soot for the brown dust of the wave and tinted it.
- **Folds:** the engine's light stands on points two cells apart. The march now asks one cell toward the sun and sky besides. That is one more read for each sample and part of the dearer march.
- **Colour:** `grey` and `deeper` on; grey now comes with drying, so it does not undo the dark smoke. The brown below the crown at 14 s is gone.

**The sun is moved** (`light=js` for `morning`): same colours, but where our own pictures have it. So the change against section 11's film is partly the sun.

### Eye and halo
In the lab the halo is laid on by the processor when the film is written, by our picture's law. **It is not in the timers.** The dimming is on the lab's daylight; its course comes from the tape. The mod has both already, for its own ball:
- `client/nuclear/NukeLight.java`: the eye's dimming of the day and its return (`daylightGain`).
- `client/nuclear/NukeExposure.java`: how the ball is exposed, when it blinds, the glow round it (`blinds`, `halo`).
- `client/fx/layer/FxBloom.java`: bloom of the effects layer only. Nothing of the volumes' fire goes into it, so this cloud's fire would have none until it is given one.

### Timers
RTX 4060 Ti, 1080p, all passes of the cloud, a run of its own, the card waited for. Five frames of start left out.

| | 15 kt ground: mean | worst | march, mean |
|---|---|---|---|
| 1-10 s | 3.7 | 11.1 | 1.1 |
| 10-20 s | 6.5 | 10.1 | 3.7 |
| 20-30 s | 9.1 | 14.1 | 5.8 |
| 30-60 s | 5.1 | 10.5 | 3.3 |
| 60-100 s | 7.1 | 15.3 | 5.6 |
| 100-150 s | 8.8 | 15.5 | 7.2 |
| **all** | **7.2** | **15.5** (99 of 100 under 14.2) | 5.3 |

**15 kt air: mean 2.4, 99 of 100 under 5.1, worst 8.6 after 1.5 s.** Before 1.5 s nine frames take 10 to 32 ms: the processor had just held the lab 5 s for the first bricks.

**1 Mt ground: mean 5.2, 99 of 100 under 13.6; after 45 s worst 11.1** (section 11: 17.7). Before 24 s 53 frames take 18 to 100 ms, next to moments when the processor held the lab for 1 to 3 s, as in section 11.

One solution, ground, median / worst: step A 1.34 / 3.04, step B 1.36 / 3.04, filling 2.51 / 5.51, within .14 / .26, light 3.16 / 7.56, rim 1.24 / 2.62.

How much of the dearer frame is the new reads and how much the box was not separated.

### Why room for bricks costs the march: not the room
Section 11 said empty room costs. It does not. Same 2165 bricks, 24 to 25.5 s:

| | march, median ms | highest place in use |
|---|---|---|
| room 2300 | 4.9 | 2303 |
| room 3000 | 8.2 | 2861 |
| room 4000 | 11.5 | 3440 |
| room 6000 | 11.7 | 3440 |
| room 2300 and 5 GB of unused memory taken | 4.9 | 2303 |

- The march does the same work: 6.81 million reads a frame at 2300 and at 4000, equal to .002 %. Each read is dearer.
- 6000 costs what 4000 does, with the same places in use. So it is how far apart the used bricks lie, not how many places are empty. That the card's caches are what suffers is my reading, not measured.
- Other proportions of the volumes (4x4, 16x16, 32x16 across) change it by under 15 %.
- **Half a cure:** giving out the lowest free place first brings filling and light back to the small pool's price (3.1 to 2.5 ms, 5.0 to 3.9), the march only by 12 % (11.5 to 10.1). Trial switch `matter.low`, off in the films. Next: pack the bricks for real, or keep the room near what is used.

### Faults found on the way
- The day came back in stairs (five frames brighter, ten held): the tape read the eye at every third step. Every step now; smooth in the films.
- Left in the air film: one lobe of the cap changes its shade at once at 25.05 s. In both films no beat at 12 a second; the other peaks of change fall on the video's key frames.

### Not checked
As in section 11: Minecraft, a moving camera, AMD, Intel, a weak card, shader packs, real terrain. Night.

Files: `own3/`, `engine/wt2` (trial, nothing committed), `engine/light/wt2-film.patch` (as filmed), `engine/film/` (`last3.sh`, `t2.sh`, `t5.sh`, `final.py`, timers `Ts.csv`, `Ta.csv`).

Nothing is committed. Both cards are down, about .22 $ for the two.
