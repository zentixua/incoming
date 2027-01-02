1. Нашёлся закон, по которому дом держится, ломается и падает; он проверен на тридцати с лишним постройках и на 332 домах самой игры.
2. Главная болезнь прошлого расчёта для домов вылечена: мелкая настройка больше не решает, сколько упадёт. Было 20–50 % потерянных блоков, стало 0–3 % в деревянных и кирпичных домах и до 5 % в каменных.
3. Причина была в том, что связь между блоками рвалась мгновенно. Теперь она тянется и тратит силу, как настоящая.
4. Одна и та же постройка, повёрнутая, отражённая или сдвинутая, ломается одинаково при одинаковом толчке. Расчёт воздуха из прежней работы ещё даёт разницу в один–три блока.
5. Ничего не падает само: деревни, парящие дома и площади на одном столбе стоят, пока их не тронут. Крайний блок лестницу не роняет.
6. Одна динамитная шашка в 1 кг выбивает в доме окна, иногда кусок комнаты; 4 кг валят деревянный двухэтажный дом, но не кирпичный; 19 кг валят почти всё. Дома вышли крепче, чем я ожидал.
7. Не вышло с камнем под взрывом: у высокой башни итог около предела прыгает, у каменного дома тоже, но слабее, и больший заряд иногда ломает меньше. Это честный провал.
8. Дома из одной большой комнаты часто держатся до предела, а потом рушатся почти целиком.
9. Расчёт дома идёт в несколько раз быстрее самого падения, но большой дом в девять этажей отстаёт, а город за секунду он не посчитает: там нужен сегодняшний быстрый закон.
10. Совет: брать этот закон для домов рядом с игроком, а для далёкого и для города оставить нынешний.

# The solid by road A: forces and moments in time, with joints that spend energy

**Verdict.** The road holds for houses and for everything without a blow, and **fails the mark T2 under a charge because of stone: badly for a tall tower, by half for a house.**
- Without a blow (walls mined away, the ground shaken; ten cases, eight buildings) half the step moves the limit by 0 to 0.3 %. PROVEN [Limit].
- Under a charge, wooden and brick houses and flats: half the step moves the limits by 1.5 % of charge in the mean (line: 3), a quarter by 1.2 % (2), roughness 1.9 (2). The stone tower: 14 %, 9 % and 11. All together 4.4 %, 3.0 % and 3.9: **not passed.** A stone house, asked by the second examiner: 5.7 %, 2.6 % and 4. PROVEN [Mark solid, Ref3 stone].
- By the old mark, at the third judge's kind of trial (the two-storey house, twelve places, 1 kg): half the step moves 2.5, 0.0 and 0.5 % of the *lost* blocks in wood, brick and stone; the judge had 32, 19 and 48 %. PROVEN [Judge].
- Turned, mirrored, shuffled and moved copies under a given load are the same to the last bit, 126 of 126; with the air of laws-one a turned stone house differs by 1 to 3 blocks.
- It costs 16 to 700 times what `Frame` costs. Near a house it is quicker than the fall it follows; for a city in seconds it is no answer.

Marks: **PROVEN** (a program named in brackets, or a source), **REASONED**, **GUESS**; EXCERPT: a search result quoted the source, it was not opened. Everything is in-game blocks. Programs: `probe/laws-solid-a`, `./run.sh <program>`; what they printed: its `results/`. The law was frozen at commit `cf5f7556f` before the charges and places of mark T2 were drawn from that commit's own hash. Since then two things changed, after a second examiner: a hold in the air can give, and the charge's harness works far from the origin and passes over pulses of no length. What stands on the ground gives the same blocks as before (thirty cuts compared, three limits). Two fresh examiners tried to refute it; what they broke is mended or stands in section 5, their programs are kept (`Ref*`, `One*`, `Mine`, `Knobs`, `Stub` and others).

## 1. How others decide it

| Who | What decides | What it cannot do |
|---|---|---|
| Teardown | Whether a piece is still connected. Its author names the fault: a house left hanging on one voxel stands, "in reality it should just break" ([interview](https://pod.wave.co/podcast/software-engineering-daily/teardown-and-voxel-based-rendering-with-dennis-gustafsson-0b4d6e9b), EXCERPT) | no weight, no push |
| 7 Days to Die | The mass that hangs on a side over the load that side may hold ([wiki](https://7daystodie.fandom.com/wiki/Structural_Integrity), EXCERPT) | one number, no lever |
| NVIDIA Blast | Forces spread over the bonds by rounds; separate limits for pull, crush, shear ([docs](https://nvidia-omniverse.github.io/PhysX/blast/docs/api/extensions/ext_stress.html), EXCERPT) | at rest only; the number of rounds is a setting |
| Today's `Frame` | An amount of load through bonds, a reach, a rule of balance | no side of a push; fast and proven in play |
| Engineers, one member lost | Alternate path: take the column away, hinges may turn up to a limit, the load raised for its suddenness ([GSA 2016](https://www.gsa.gov/system/files/Progressive_Collapse_2016.pdf), EXCERPT) | one building at a time, by an engineer |
| Engineers, down to the ground | Applied element method: rigid blocks, springs on their faces, explicit steps ([overview](https://en.wikipedia.org/wiki/Applied_element_method), EXCERPT) | slow. This law is its relative |
| Block codes (PFC, 3DEC) | The same, with damping by what is out of balance: "only accelerating motion is damped" ([PFC manual](https://docs.itascacg.com/pfc600/pfc/docproject/source/manual/numerical_simulations_with_pfc/pfc_formulation/energy_and_dissipation_mechanisms.html), read) | |

How Red Faction: Guerrilla does it was looked for; its makers' own account was not found. Two known results carry this law:
- **A joint that holds while it stretches makes the limit one number.** For bodies that flow before they part, the load at which they fall is bracketed from both sides ([limit theorems](https://en.wikipedia.org/wiki/Plastic_limit_theorems), EXCERPT), and stiffness and the order of events drop out (REASONED: our joints flow for a while, not for ever, so it holds nearly and not exactly). With a joint that snaps, who goes first decides.
- **Breaking costs energy for each face.** In the cohesive crack of Hillerborg the length that tells brittle from tough is stiffness times energy over strength squared ([review](https://www.ias.ac.in/article/fulltext/sadh/034/02/0345-0367), EXCERPT). Here a face is always one block, so strength times way is the energy and the size of the block is already in it.

## 2. The law

A block is rigid, with its mass and its turn. Each face two blocks share is **four small springs at its corners**. Each of them
1. pulled, bears up to its strength and goes on bearing it while it is drawn out; over the second half of its way the strength runs down to nothing. What it was drawn out it keeps: nothing springs back, a crack closes without force;
2. pressed, bears until it crushes; parted, the two faces still lie on each other and press;
3. slides only past its cohesion and the friction of what presses it, and sliding spends the same way.

Bending, tipping over an edge, rubbing and the cracked wall that still stands are these four corners and no rules of their own. Blocks that touch along an edge alone have half a joint.

**Strength and way are the mod's own material table, nothing new and nothing tuned:** a face bears the moment `bend * thickness^2 / 6` of `Material`; its way is the greater of `turn` and a quarter of the thickness (the movement `Break` allows, over a span of four; panes 0.03 m). Pull and cohesion are the same strength; crushing uses it up as well. Set by hand: loose things like fences bear 2000 N, what never breaks 10^9. Leaves and things without weight are left out. One set for everything below. In the charge's harness panes go by the front's own rule and not by joints.

**What stood is proven by block.** A building as found carries its weight in the shape it has: that is its straight shape. What one face of a block has been seen to bear, the block's stuff bears at every face, 2.4 times over; a joint is as good as the weaker of its two blocks, and never worse than its material. So when the edge block of a free stair goes, the sides of its neighbours, which had borne nothing, are as good as the faces that carried the whole flight. The proof is taken **once, and kept with the building**: asked anew after every mined block it forgives everything (a tower whose foot is mined block by block then never falls, [Onebyone]).

**What hung in the air** is held by its place, block by block, each hold good for 2.4 times what it bore (at least its weight), so a blast can tear a floating house off; cut, the hold stays with the larger part, of equal ones with the lower; where that is equal too, with both.

**What is mined** lets go of its neighbours over a quarter of a second; what a blast takes is gone at once. (A cut joined with a charge in one call of `Door` is taken at once too.)

**Damping.** What hardly opened joints tie to the ground loses its sway into it, 4 a second. What has cracked free keeps its motion but for three tenths of what is out of balance, as in the block codes. So a wall stops shaking and a tower tips at its own pace. Only what has cracked free is tipped over by its own lean: our springs are softer than real walls by a hundred and more, and a tall post would otherwise buckle by a number of the solver.

**What comes loose** falls, block by block, on what stands below, gives its blow over 20 ms and lies there as weight: a plain stand-in for Move. A cracked-free body of which a block has come half a block from its place goes as one, for it cannot be shown where it was.

**The step** is half a millisecond, a constant of the version, cut in up to sixteen equal parts while a joint opens by more than a millimetre in it. It follows from the building's own motion and nothing else.

**The same bit by bit:** what joints give a block is added in whole numbers (a millionth of a newton), so no order shows; inside a joint stand only sums that do not know left from right; the answer at rest comes from rounds whose sums are whole numbers.

**Chosen numbers, and what hangs on them** ([Knobs], fourteen scenes of the examiner, each number halved and doubled; change of the lost blocks):

| Number | Value | Halved | Doubled |
|---|---|---|---|
| strength, all | 1, the table's | 22 % | 34 % |
| way, all | 1, the table's | 28 % | 9 % |
| where strength begins to go | half the way (GUESS) | 21 % | 6 % |
| stiffness over mass, 1/s2 | 400 000 | 23 % | 7 % |
| friction | 0.6 | 16 % | 4 % |
| proof | 2.4 | 12 % | 3 % |
| sway into the ground, 1/s | 4 | 10 % | 5 % |
| a mined block lets go, s | 0.25 | 9 % | 0 % |
| loss of what is free | 0.3 | 3 % | 8 % |
| a joint "flows" past this share of its way | 0.1 | 6 % | 7 % |
| ringing between blocks, s | 0.0001 | 4 % | 0 % |
| blow of rubble, s | 0.02 | 3 % | 0 % |
| crush over pull | 25 | 0 % | 2 % |
| step; parts of a step; how often what is loose is looked for | 0.5 ms; 1 mm; 10 steps | 0 % | 0 % (the step was not doubled) |

Fixed and not varied: shear stiffness 0.4 of the other, a crushed way of 0.25 m, a joint off at 0.35 rad or half a block of sliding, faces that touch up to 0.02 m, a least mass of 5 kg. So what only buys accuracy decides nothing here. **Stiffness is the one number of the solver that still does:** softer by half changes 23 %, stiffer by two 7 %, and the changes are whole parts in single scenes (the plaza, the stone house). It is fixed with the version, like a strength.

## 3. What was sharp, and what cured it

The same 72 charges by chance (0.5 to 19 kg, any place, nine buildings, a stand-in load) with one cure taken away at a time [Sharp]; what changes at half the step, and with 1 % more charge, in shares of the lost blocks:

| | Half the step | +1 % charge | Charges off by over 3 % |
|---|---|---|---|
| The law | 0.7 % | 1.1 % | 3 of 72 |
| Joints that snap (a fiftieth of the way, no running down) | **3.5 %** | **3.4 %** | 14 |
| Strength that runs down from the start | 1.3 % | 1.6 % | 2 |
| No finer parts while things fly | 1.6 % | 1.0 % | 3 |
| What comes loose looked for rarely | 1.4 % | 1.7 % | 4 |
| Almost no damping | 0.9 % | 0.9 % | 2 |

So **the energy a joint spends is the cure**, five times in step and three times in charge; the following of quick things comes second; damping does next to nothing for it (PROVEN). Found on the way, each by a run that went wrong:
- What came loose was let go every 5 ms. A board thrown at 20 m/s is 10 cm away by then and the gas behind it is not out: 12.5 % of charge at half the step in one wooden house, 1.3 % after.
- A part of the building at rest was not worked and woke once in ten steps, so a wave went one block in 5 ms. The whole saving was dropped with the fault.
- A building's own weight put on from nothing felled a free stair before anyone touched it.

## 4. What it does

**1. The same everywhere.** PROVEN: 126 of 126 copies (seven turns and mirrors, each shuffled and moved) lose the same blocks and every block moves the same to the last bit, nine buildings under charges of the stand-in load [Same]. Under the real front and air shuffled copies are the same; turned ones of a stone house are 1 to 3 blocks off in 9 of 24 runs, all others tried are exact [Ref 30 36]. Where a building stands enters only as the difference to its own corner, so a move by ten million blocks is the same arithmetic (REASONED; the test's own map of blocks ends at some four thousand). So it is the air that is not exact when turned (REASONED).

**2. Sharpness.**

The lead's mark T2 (`docs/design/laws/mark-t2.md` on `claude/laws-lead`), places and charges drawn from the frozen commit, 20 charges from 1 to 19 kg a scene, real front and air of laws-one, the front as an advance of the gas that is taken back. Here the *solid's* step is refined alone. e: how far the limits move, per cent of charge. T: roughness. B: the most a stronger charge took less. P: the greatest gap between two neighbours.

| Building, charge at | e(1, 1/2) | e(1/2, 1/4) | T | B | P | Old mark |
|---|---|---|---|---|---|---|
| wooden house, 3 1 4 | 1.3 | 1.0 | 1.5 | 7 % | 0.46 | 0.6 % |
| 9 1 3 | 1.3 | 1.5 | 2.9 | 0 | 0.64 | 0.5 % |
| 5 6 7, upstairs | **6.4** | 2.5 | **4.2** | 9 % | 0.24 | 2.9 % |
| -4 1 7, outside | 2.1 | 2.6 | 3.4 | 0 | 0.32 | 5.1 % |
| brick house, 3 1 5 | 0.0 | 0.6 | 0.2 | 0 | 0.82 | 0.2 % |
| 9 1 7 | 0.0 | 0.2 | 0.5 | 0 | 0.83 | 0.2 % |
| 2 6 7, upstairs | 0.6 | 0.4 | 1.4 | 0 | 0.30 | 1.0 % |
| stone tower, 3 1 4 | **19.3** | **14.8** | **13.6** | **58 %** | 0.64 | 17.7 % |
| 1 1 5 | **12.6** | 3.8 | **7.7** | **69 %** | 0.78 | 15.1 % |
| 2 15 3, upstairs | **9.4** | **8.9** | **11.0** | **32 %** | 0.79 | 7.0 % |
| flats of four storeys, 2 1 3 | 0.0 | 0.2 | 1.2 | 0 | 0.29 | 0.5 % |
| 1 1 4 | 1.5 | 0.7 | 1.1 | 0 | 0.37 | 2.2 % |
| 26 9 4, upstairs | 2.2 | 2.5 | 2.6 | 0 | 0.66 | 3.0 % |
| **Mean of the 13 live** | **4.4** (line 3) | **3.0** (2) | **3.9** (2; fatal 3) | | median 0.64 (0.6) | |
| Mean without the tower | 1.5 | 1.2 | 1.9 | | | |

**A stone house** was missing among the mark's buildings; the second examiner swept it with ten charges [Ref3 stone]: at 4 1 5 e 4.6 and 2.1 %, T 5.0, back by 16 %; at 9 1 3 e 6.8 and 3.0 %, T 3.0, back by 19 %. Over the line, and it settles with the step. Counted in with the buildings other than the tower: 2.2 %, 1.4 %, 2.2.

Three charges outside (brick, tower, flats) take under 40 blocks and are not live. Lines passed: turns and moves; enough live blast scenes (13 of 12). **Lines failed: step and roughness over all, the tower, the wooden house upstairs and the stone house over 6 %, going back (three rows by more than a quarter), proportion by a little.** Not run as written: eight workers and two tick rates (the law uses one worker and no clock), a second machine.

All steps refined together, air too, were run for three scenes only [Mark blast]: brick 0.3 and 0.6 %; the wooden house 1.2 and then **7.7 %**, more than this solid alone gives (1.0), so there the air of laws-one has not settled.

Without a blow, the mark's own ranges find most buildings standing (2 of 8 live, 6 wanted: **failed as a trial**), so the limits were searched by halving instead [Limit]:

| | Limit | Half the step | A quarter |
|---|---|---|---|
| flats, 12 m of their foot mined | 1.52 of the strength | 0.00 % | 0.00 % |
| five storeys, a corner's posts | 0.58 | 0.00 | 0.00 |
| bridge, a pier | 5.5 | 0.00 | 0.00 |
| wooden house, its front half's foot | 0.16 | 0.00 | 0.00 |
| brick house, the same | 1.33 | -0.10 | -0.10 |
| hall, half its foot | 1.22 | 0.00 | 0.00 |
| wooden house, shaken | 2.99 g | -0.33 | +0.20 |
| brick cabin, shaken | 1.58 g | -0.08 | 0.00 |
| five storeys, shaken | 2.15 g | 0.00 | 0.00 |
| chimney, shaken | 1.68 g | -0.10 | 0.00 |

With less strength a building does not always lose more: the tower without a third of its foot loses 953 blocks at most strengths and 355 at half of it, where it breaks in the middle.

**Why the tower fails** (REASONED from what is left of it, [Left]): a charge in its foot strips the walls between the corners course by course, and the shaft above, twenty courses, comes to stand on four corner posts one block thick. Cracked through, it rocks there for 10 to 20 s, and (the programs name times of 11 to 21 s of play) whether a rocking block falls hangs on the smallest things in nature too (the literature in the lead's mark says so). Counting lean for tied posts as well, with two thresholds, changed nothing.

**3. Side counts** [Sides], a push that grows slowly until something goes:

| | Found | By hand |
|---|---|---|
| mast of logs 3, 6, 12, 24 high in the wind, Pa | 10160, 2680, 740, 220 | 9750, 2560, 700, 206: over by 4 to 7 % |
| the same, 48 high | stood to the end of the row, 72 | 67 |
| wall 17 x 6 across; with ribs, from the front; from behind; along | 2800; 10230; 6220; 26800 Pa | the free wall along stood to the end of the row, 150 000 |
| five storeys pushed by their own mass: bare, stairs as braces, a walled bay | 0.45, 0.52, 0.64 g | |
| arm that lives through the loss of its prop: brick, concrete, boards, logs | 2, 4, 8, 7 blocks | at rest 2.8, 4.9, 8.5, 7.5; load counted twice 2.0, 3.4, 6.0, 5.3 |

Of what was written down before, one point misses: a brace of stairs was to raise the shake by 1.5 and raises it by 1.16. Twice the mast was to bear a quarter within a fifth, and bears 0.26 to 0.30.

**4. What stood stands** [Found]: 332 of the game's own buildings, 85 141 blocks: untouched, none loses a block. One low block mined, 1328 times: over 8 blocks fall in 0.30 % (today's law 0.68 %), over half the building twice (today's 4 times). Eleven builds no law allows (a plaza 41 wide on one post, a pyramid on its point, a tower of 120 on one post, a house in the air, a free stair) stand untouched; of 120 blocks mined where they bear most, nine bring down more than eight; the worst take the whole build, as today's law does (the block on top of the one post, a corner of a roof on four posts). Single blocks are not named in the output, and the bridge was not mined. The free stair of 96 blocks, of which one edge block took 89 before (the third judge), loses none. Arms of 6 to 30 blocks mined off somewhere: 56 stubs of 56 stay [Stub].

**5. Twenty buildings** (`expected.md`, written and committed before the run). Thirty cuts: all thirty as expected, the same blocks at half the step. Twenty-two of them are "nothing falls", and the tank's band could not fail, so they show that it does not fell too much; what falls is near to what falls today: the tower without half its foot 989 (today 989), the bridge without a pier 210 (232), the nine-storey flats without 12 m of their foot 2416 (3012). Forty-eight charges:

| Lost, per cent | 1 kg | 4 kg | 19 kg |
|---|---|---|---|
| cabin of wood | 1 (**30 to 100**) | 88 | 100 |
| cabin of brick | 1 | 38 | 91 |
| cabin of stone | 1 | 21 | 88 |
| hall of wood | 1 (**5 to 80**) | 97 | 100 |
| house of wood | 1 (**2 to 40**) | 100 | 100 |
| house of brick | 1 | 1 (**5 to 60**) | 94 |
| house of stone | 1 | 32 | 83 |
| five storeys on posts | 0 | 0 | 0 |
| tower, in its foot | 5 | 11 | 63 |
| flats of nine storeys | 0 | 0 | 2 |
| barn, gates open | 0 (**5 to 80**) | 0 (**30 to 100**) | 100 |
| row of brick houses | 0 | 0 (**3 to 40**) | 57 |
| bunker | 0 | 0 | 52 (**0 to 30**) |
| mast, 2 m off | 0 | 0 | 0 |
| bridge, on its deck | 0 | 0 | 0 |
| glass house | 74 | 74 | 83 |

Forty of 48 as expected; in brackets what was expected where it was not. Seven of the eight misses are buildings that bear more than I wrote down. My sums took a shut room; these have open doors, and one vessel of 500 m3 takes the gas (REASONED). The strength was not touched to mend them. 1 kg in the two-storey house from twelve places: wood 4 to 364 blocks of 854, at most 8 in the far half; brick 4 to 6, 0; stone 4 to 86, 6 [Judge].

**Houses go at one blow more often than I like:** the brick house loses 67 blocks at one charge and 738 at the next, 16 % more. All its rooms are one vessel by their open doors, its walls are alike, so they give together. Where rooms are unlike (upstairs, flats) it goes in steps of a third.

**An L-shaped stone house of the examiner goes back:** 550 blocks at 8 kg, 205 at 9.5, 1340 at 19; a warehouse of his loses nothing to 13 kg and 88 % at 16 [Rows air].

**6. Time and memory** (one thread of a cloud server at 2.1 GHz; a player's machine is some two times quicker, GUESS).

| [Clock, Cost] | Blocks | At rest, once | Then | For | Memory | `Frame` |
|---|---|---|---|---|---|---|
| cabin, its front mined | 173 | 3 ms | 21 ms | 0.7 s of play | 0.2 MB | 1.3 ms |
| brick house, a room's front | 854 | 31 ms | 112 ms | 0.7 s | 1.0 MB | 2.9 ms |
| tower, half its foot | 1037 | 13 ms | 695 ms | 5.9 s | 1.2 MB | 5.2 ms |
| bridge, a pier | 1047 | 78 ms | 420 ms | 2.6 s | 1.2 MB | 5.2 ms |
| flats, one block | 8532 | 0.84 s | 1.25 s | 0.8 s | 10 MB | 19 ms |
| flats, 12 m of their foot | 8532 | 0.85 s | 20.5 s | 7.6 s | 10 MB | 29 ms |
| houses of 854, 1 and 4 kg, the solid alone | 854 | 31 ms | 0.1 to 3.2 s | 0.7 to 11 s | | |

The solid of a house alone runs three to ten times quicker than it falls (with the air of laws-one about as quick at 1 kg), so what goes can be shown as it goes; the last word comes after 2 to 60 ticks of work, **not "within a few ticks" once much is cracked.** The flats lag behind their own fall by 2.7. The front and air of laws-one cost 1 to 2.7 s a house beside it. Each building is its own work, so a city cuts over workers, but at 0.1 to 3 s a house a hundred houses take a minute or two on three workers.

## 5. What it does not do

- **Stone under a charge** near its limit, a tall tower above all: the answer is the version's, not the law's. Single runs: the tower at 4 kg loses 112 blocks, and at half the step 212 others; the stone house at 19 kg 709, 87 off.
- **More charge, less ruin** is rare in houses and not excluded; nothing in the law forbids it.
- **Player builds** were not at hand; only the game's and our own.
- The hole by touch is not in it; a mast and a bridge's deck therefore stay whole beside 19 kg.
- What falls comes down block by block and does not turn; whoever moves pieces has to take that over, and then the answers under falling parts change.
- Proof has to be kept with the building and saved: one number for each block that bears more than its material. **`Door` cannot keep it,** each call is a new building: mined block by block through it a tower never falls (in one `Bear` it does, 1013 blocks).
- Two floating houses joined by a thin link: mining the link at one house's wall drops the other house, for the hold stays with the larger part. A question of taste, as in the foundation.
- A charge while the ground shakes, water, heat, craft: not tried. Two charges: not tried.
- Blocks that are tied are not taken away however far they sag: a pole of 60 with an arm cut off is drawn standing though the sum has it metres off.

## 6. What it changes in the foundation

- *Bear* (foundation, section 6): four corners instead of one section; strength and way from `Material`, no table of strengths and no `gives`; the step; damping; lean only for what is free; proof by block, kept.
- Its trial of an early answer at rest (`sift`) stays useful: most mined blocks end there. It was not joined here.
- Mark 0a may run on this law: `Door.lost(Town, List<int[]>, int[] take, int[] charge, double kg, double g, double fine)`.
- `Frame` stays the cheap answer for what is far, and for a city in one second: this law is 16 to 700 times slower.

## 7. How to repeat

`cd mod && ./gradlew :effects:joltData`, then in `probe/laws-solid-a`: `./run.sh Door` (the common entry), `Twenty cuts`, `Twenty small 1 4 19`, `Judge 1`, `Same 5 2`, `Sharp 1 8`, `Limit`, `Sides`, `Knobs`, `Mark solid|blast|still cf5f7556f27799a [scene]`, `Found <folder> 4`. The folder: the game's buildings as text, `python3 ../destruction-law/gallery/nbt2txt.py client.jar <folder> $(cat ../laws-trial-force/buildings.txt)` (list and jar: #1669). `BUILT=1` runs without compiling again.
