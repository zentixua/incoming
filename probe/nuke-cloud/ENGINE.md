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
