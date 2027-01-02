# Proof of the foundation, and the log of its attacks

To [foundation.md](foundation.md). **P** measured here or published; **R** argument; **G** guess. Machine: a cloud virtual machine, 4 threads of an Intel Xeon, 2.1 to 2.8 GHz, Java 21, no graphics card. **Nothing here ran in the game.** All programs are plain Java in `probe/laws-one`; what they printed lies beside them.
The solid's programs need `probe/laws-trial-force` of #1669 beside them and once `cd mod && ./gradlew :effects:joltData`.

## 1. What is proven
| Name | Claim | How to repeat; result | What it does *not* show |
|---|---|---|---|
| [all] | The rule of waiting as it stands, with everything at once | `core/run.sh All 4`; `core/all.txt`: islands to 38 lands, a building over eight, late guards and disk, the game changing blocks, two stores, 1 to 8 threads: 16 of 16 the same as the plain run; control 10 of 16 | the laws are stand-ins that mix their neighbours' numbers; one speed for everything, no arrival curves, pieces or light; the game's changes are the same in every run and only their moment differs; no stop |
| [core with the real laws] | The rule of waiting, guards, memory, record and log with the real front and the real solid: step 1a | #1703, `docs/design/laws/laws-core.md`: 180 of 180 cases, 80 of 80 towns, 36 of 36 by threads, every one of 9916 writes cut, the sum closes to nought in whole numbers; controls noticed | on `OneFront` and `Stand` of f87e491; no gas, light or craft; its size and two of its costs are over their mark; the disk, the game and its player are made up |
| [time] | The parts apart: threads, islands, a stop | `core/run.sh Clock`, `Joined`; `core/clock.txt`. 40 of 40 runs, 20 of 20 stops; 40 of 40 with islands of up to 144 of 576 lands. `Inputs` (48 runs) used an older rule and is not counted any more | as above |
| [cone] | Waiting by cause alone gives one end, though the disk answers when it likes | `core/run.sh Cone`; `cone.txt`: 24 of 24 with a store at the rim, 24 of 24 without; let off before the copies are read, 10 ends in 24. `Far`; `far.txt`: with a building 200 long between, 2000 orders of work, 1 end when distance is counted over open ground only, 9 when straight through. `Slow`: 1 end when land in a slow step counts as come to the tick before its end, 2 when to its end | stand-in laws; one store, one building |
| [kill] | One record and a log of inputs survive a cut of the power at any moment | `core/run.sh Kill`, `KillGrow`, `KillKnown`, `KillEnded`; `kill.txt`: 20,000 kills between any two writes, 0 faults, and 0 of 2000 where the event comes to new land after its record; controls: 11382 and 19875 of 20,000, and 963 of 2000 where first-read land is not in the log, 3607 of 20,000 where an older chunk of ours is dropped, 10,082 where the record forgets land the game has not saved | a small made-up engine and disk; no real files, no game; land is rebuilt from the record, a chunk changed by strangers was not tried; `KillGrow` cuts between ticks only |
| [hole] | What touch alone cuts | `solid/run.sh Hole`; `hole.txt`, the mod's own `Opening.contact` | the law of today's code, not joined to the others here |
| [layer] | Light gas gathers under the ceiling at first | `air/run.sh Layer`; `layer.txt`: after 20 s 4.5 to 30 % in the top metre for 1.1 % in the mean; after 90 s 4.5, 3.4, 2.3 and 2.2 % with pieces 8, 7, 4 and 1 wide | how long it stays is not settled, no reference: S27 stays a 2 |
| [slope] | Fuel spreads and runs out by the door, sand and ash lie in a heap, by one rule | `core/run.sh Slope`; `slope.txt`: 200 kg reach the door after 1.6 s, lie on 175 m², sums to 1e-6 kg, the same turned | the film and how fast it runs are guesses |
| [boom] | A fast jet's crack is the sum of what arrives, no law of its own | `air/run.sh Boom`; `boom.txt`: at 450 and 680 m/s nothing is heard before 0.38 and 0.50 s, then the loudest; by hand 0.38 and 0.50 | in the open, a straight way |
| [cave] | Gas out of a cave, wherever the cubes lie | `air/run.sh Stir 200 cave` (20 kg; `long`), `stir.txt`, `judge.txt`: 20 places in two caves; `air/run.sh Caves 1 11`, `caves.txt`: ten caves by chance, eight places. Off by at most 18 points of the charge's gas; pressure in the first two caves from half a second on within some 10 kPa, in the winding one 26 | The reference is a solver at 1 m, itself no truth. **In small ragged caves the hall has 0.15 to 0.9 of its pressure after 0.1 s, and after 0.3 s is still far off in some (41 to 110 kPa for 194)** |
| [two] | How fronts add up | `air/run.sh Two`; `two.txt` | seven layouts of 5 kg, 8 and 14 m off, a grid that loses part of the peak, so ratios only; the row of twenty from the third examiner's run |
| [core] | Scenes nobody wrote come out of the laws, through the language alone; the account closes; order of gifts means nothing | `core/run.sh Scenes`; `scenes.txt`: 27 of 27, among them a charge announced ahead, moved, and called off | The core is crude: holding is "hangs together", pieces fall straight. I set the size of the causes; at the first run 9 of 19 failed, by faults of the core and by causes too small to do anything |
| [grow] | New methods on interfaces only we implement leave old jars running; records, enums, sealed types and listeners do not | `sh grow.sh`; `grow.txt` (from #1666) | |
| #1672 | One common air in cubes of 8 cut at narrow places; jet and open ground as laws on its border | its own `run.sh` | its list "What is not proven yet" |
| #1668 | One front for every size, fields once and chunks on demand | its report | price, slant, dense streets, salvos |
| #1669 | The solid needs the direction of force | its `run.sh` | cost, strengths, builds of players |

### The solid of the first three judgements, given up
Kept because judgements and attacks below speak of it. It followed the fall in small steps; its numbers are no claim of the foundation any more.
| Name | Claim | How to repeat; result | What it does *not* show |
|---|---|---|---|
| [fall] | What falls does not hang on the solver's step | `solid/run.sh Quick .2 .5 .03 0 1 3` (from, to, by, buildings 0 to 4); `solid/results/quick.txt`: three sizes of step at 54 strengths in all: at most 3 % of the building apart at 48, 5 to 10 % at the others; the flats within 1.4 %. The way before, `Timed`, `timed.txt`: 0 to 626 for one building | `gives`, how far a joint stretches, 0.1 m of moving before faces let go, and rubbing of 0.6 are numbers I took. A piece leaning far is reckoned by small turns |
| [house] | Front, air and solid work together, and the account closes in J, N s and kg | `solid/run.sh Table .3` once, then `house/run.sh Home .4 4 1 5 1 2 8` (strength, place, kg), `Lawful bear .4 3 2`, `House bear .4 0 2`; `house/results/one.txt` (1 kg from seven places, two steps), `home.txt`, `lawful.txt`, `house.txt`: 9 charges in six buildings, each shuffled twice and moved five ways: 63 of 63 block for block; turned and mirrored 7 ways within 2.1 % but once 13 % (a cottage); sums off by at most 1e-9 | what comes loose leaves the scene: falling pieces hit nothing. No published house to hold it against. The front is worked once, over the house as it stood. The change from blocks to cubes when the house sleeps was not run |
| [sharp] | How much the step decides beside the cause | `house/run.sh Edge bear .4 3 .5 8 16`; `edge.txt`: 16 charges from 0.5 to 8 kg in wood, brick, stone: 4.4, 1.3, 5.9 % of the house by half the step, 5.7, 3.1, 4.9 % by 1 % of the charge; a cottage 8.3 and 7.5, a tower 10.0 and 9.8; brick at 8 to 19 kg 21.9 and 16.0 | the exam's 3 % is met in brick, and at 34 of 48 single charges in the three houses, not in the mean elsewhere |
| [tough] | How far a joint stretches decides the sharpness | `OPT=-Dtough=10 house/run.sh Places .2 1`, `Edge bear .2 3 .5 4 16`; `places-tough10.txt`, `edge-tough10.txt`, `solid/results/table10.txt`, `quick10.txt`: twelve places, three steps: 26 of 36 within 3 % of what is lost or one block; the mean 3.3, 0.0, 1.4 % of the house, 18.8, 6.5, 12.8 % of the lost | no source for the number; more did less in the tower; at 0.25 of the strength five storeys and flats lose nothing any more: a narrow window |
| [two ways] | The front's quick rule for walls agrees with the joints | `house/run.sh TwoWays .4 3 1 2 4 8`; `twoways.txt`: 429 of 431 in three houses | at the full strength, under 4 kg, the joints keep much of what it takes |
| [blow] | "Stands at rest" for faint blows | `house/run.sh Blow .3 60`; `blow.txt`: 10 cleared, 0 wrong, of 60 | clears nothing over some 2 kPa |
| [same] | The same fall turned, mirrored, shuffled, moved | `solid/run.sh Same .3`, `.4`; `same.txt`: shuffled and moved 32 of 32 block for block; turned 41 of 56 the same, the tower up to 4 % of itself apart by rounding; 1 to 4 threads the same | four buildings |
| [quake] | An earthquake is no new law | `solid/run.sh Same quake .3`, `1`; `quake.txt`: at 0.3 of the strength five storeys on posts bear 0.1 g twice a second and lose 164 of 1120 blocks at 0.2 g, 328 at 0.5 g; at the full strength they first lose some at 0.5 g; a cottage stands at 0.5 g | one frequency |
| [sift] | After a loss, "stands at rest and at the far end of its swing" was never wrong | `solid/run.sh Sift`, `Sift2`, `Sudden`; `sift.txt`, `sift2.txt`, `sudden.txt`: 0 wrong of 77 + 251; of 24 decks and arms made to break it 19 fell, all with a swing over 1. 20 ms a building of about 1000 blocks, a fall in time 1 to 1.8 s, once 24 s | four buildings, one kind of deck |
| [table] | One strength for eight known cases | `solid/run.sh Table .3 .4 .5`, `Tough`; `table.txt`, `tough.txt`: all eight at 0.4 and 0.45; seven at 0.3 and 0.5. The control, a parted joint as nothing: the flats lose 4948, 1439, 643 at 0.3, 0.5, 0.7 | what "expected" is was set by me |
| [rest] | What rest says of shaking | `solid/run.sh Rest`; `rest.txt` | too weak a shaking to part the two |
| [hover] | The hold that stays with the larger part | `solid/run.sh Hover`; `hover.txt`: a creeper takes 46 blocks and nothing falls; half of the island mined away, nothing falls; cut in two, 202 fall; an arm of ten cut, its 7 fall | |
| [seam] | At one wall the greater of front and gas, not the sum | `air/run.sh Seam`; `seam.txt` | one room, the charge in its middle; a published rule for it was looked for and not found |

**Whirls, tried and dropped:** `AIR=-Dstir=.02 air/run.sh Stir 200 cave` moves the smoke by 1 to 3 points once narrow places are cut.

| [solid] | What falls has one answer: no step, no rounds, whole numbers | `../laws-solid-c/run.sh Run`; `../laws-lead/road.sh <classes> ...Door blast fine rough mined shake turns`; `../laws-lead/results/law-mark.txt`: T2 on the law with a stand-in for front and gas: half and quarter of the step 0 %, roughness 0.6, no row back by a tenth; turned, mirrored, shuffled, moved: 0 of 464 runs out. House 1 to 7 ms, 8532 blocks 19 ms (`../laws-solid-c/results/against-flow.txt`) | 10 of 16 blast scenes live where 12 are asked, 1 of 4 shakes; strengths partly guesses; no crack, no swaying, no order of collapse |
| [three roads] | Three laws of the solid and today's under one judge | `../laws-lead/road.sh`, `../laws-lead/check.sh`; buildings of the lead written down before any result ([twenty.md](twenty.md)), of roads a and c by their own authors (`../laws-lead/theirs/cases`); `../laws-lead/results/*-twenty.txt`, `*-theirs.txt`, `*-mark.txt` | the chosen law was then mended on what an attacker found, so its last numbers are not blind; roads a and b count T2 themselves, on other buildings; road b's own cases were not run on the others; the walls of a mined-wall scene were made longer before a and b were seen and after c was |
| [joined] | Front, air, walls and this solid in one house; J close | `../laws-lead/joined/run.sh`, `Once.java` for the one call; `../laws-lead/results/joined-houses.txt`, `once.txt`, `joined-twenty.txt`, `joined-theirs.txt`: three houses at 1, 4, 19 kg; 28 of 28, 73 of 78, 26 of 32. Its air is that of laws-rooms (`Air.java`) | what flies hits nothing but what lies under it; N s are not added up, for the solid does not move; kg of air are not added up any more; front worked once; numbers of 32 bits: sums to 1e-7 |
| [yard] | What the blast does not need does not decide | `../laws-lead/joined/run.sh yard`, `Curve.java`, `Far.java`; `../laws-lead/results/yard.txt`, `yard-curve.txt`, `far.txt`: two houses, a charge 2 outside, 1, 5, 19 kg, with a lamp post, a fence post, a shed, a garden wall; the charge walked 1 to 16 blocks off with and without a fence post beside it (the same to the block but for one block in two of 32 places), and under a porch. Until the fourth judgement: 12 or 510 lost by a lamp post at 5 kg | at 19 kg a post of a full metre adds 3 to 81, a shed 5, a garden wall 28; a log one block before the open door of a house with a charge in it adds 4 to 9 to some 100: it stands in the way out |
| [far] | A house far from a charge has its wave alone | `../laws-lead/joined/Afar.java` (`Wash.java`, from #1779); `OPT=-Dfar=true ../laws-rooms/run.sh Around 60 7 law`: 420 turned runs, 0 other; 0.1 to 0.3 s a house where its gas took up to 2.7 | 22 blocks of 510 for 50 by the gas and 44 by the front alone (900 kg at 52 m, 36 at half the step) |
| [face] | Nearer presses more | `BeforeAWindowTest` of #1791: 50 kg one block before brick 45,295 Pa s on the block before it (1427 before), 2918 beside it (578); three off 4761 and 3502. The measured curve joins ours from 5 m of 1 kg on (83 and 87, 40 and 41, 19 and 20 Pa s) | between 1 and 3 m of 1 kg it is a tenth to a quarter lower than ours was |
| [turned front] | A front that breaks walls is the same for a house turned | `../laws-lead/shade/mirror.sh 40 1 12 20 0`, `150 2 16 40 0`, `60 3 100 900 0`: 0 of 250 drawn houses other, before 6 | |
| [several] | Several charges by the same law | `../laws-two/run.sh`, [laws-two.md](laws-two.md): one charge as by itself in 242 of 245; the three are small ones outside, which the law now gives their wave alone and `Many` still their gas | 2 s near a player in a village of a hundred: 2.8 to 7.9 |
| [quick] | Quiet air sleeps, large cells once the waves have crossed | [laws-quick.md](laws-quick.md): a house 324 to 80 ms at 1 kg, 444 to 96 at 19; the same ruins within T2's lines | a hundred houses 3.5 to 3.8 s for 2 |
| [storeys] | Where a floor goes through a wall each storey bends by itself | `../laws-foot/run.sh Exam`, `Mark`, `Levels 1 71 87 7 10`; `../laws-lead/results/cases.txt`: a brick house on four corner posts falls, which stood by 2 %; real cases 44 of 49, others' 100 of 110, none lost by it | Ronan Point's corner 17 % for 50. With the floors' weight on the walls too it is 30, and a watchtower on two legs and a brick house at 19 kg leave their bands: left out |
| [meet] | Gas and wave meet without a jump | `../laws-foot/run.sh Meet`, `Faces`, `MeetWho`, `Opens`; `../laws-foot/results/meet.txt`, `opens.txt`. On a wall 60 wide 1250 kg at 43 m bring 1144 Pa s by the wave and 1171 by the measured curve; on a house's wall 957 eased by Hudson and 799 by the grid alone. Past three sizes the front alone and the wave alone agree within a fifth | a glasshouse 8 m from 1 kg loses 6 panes where 12 were asked: a pane bears about what comes. One reading fewer of 55 within 1.5 times of the equations |
| [foot] | What gives hands on no more than its hold bore | `../laws-foot/run.sh`, what each trial asks at its head; `../laws-foot/MARK.md` with what came out beside it | drawn houses whose walls go in lots: 30 of 12,000 steps leave a tenth of the house that the smaller loss took, for a stub loses its overhang |
| [judged] | Where nothing as found is proof, thickness, footing and braces count | `../laws-solid-c/run.sh Judged`; `../laws-solid-c/results/judged.txt`: masts of logs 1, 2, 3, 4, 6 thick bear 4.9, 15, 25, 35, 55 m/s, two thick on a stone footing one and two wider 41 and 69; a log deck over 20 cannot stand at all | no published mast; what a player is shown of it is a mod's, by `read` "load" |
| [land] | A house bears alike on ground and on soil that is asked, whatever the height of the land | `../laws-lead/joined/run.sh`'s `Land <seed>`; `../laws-lead/results/land.txt`: T2's sixteen scenes at 2.3, 8, 19 kg, each on ground, 1, 3, 7 layers of listed soil and 7 with a cellar: 47 of 48 within F2's line, 46 to the block, the two others by 3 and 4; shakes of four houses 1.31, 1.07, 0.14, 0.89 g on all five. This is the move upwards that F1 lacked | flat land; a hill, a cliff or a basement wall against soil were not run |
| [air] | The air by short steps is the same law, and quicker | `../laws-rooms/run.sh SameRuin 13623e6 quarter`, `same-ruin.txt`: T2's scenes, 2.20 % of charge from the older form (line 2.36), 2.34 % from its quarter step (line 2.44), on 13623e62a, before both sides of a wall were asked; `Houses 20 3 1,4,19,0 new 3 5`, `houses.txt`; `Crowd`, `crowd.txt`; `Around 300 7 law`, `around.txt`: 2100 turned runs with a charge, 0 other, and on 0241d9c32 as many with another seed (on 13623e62a the report's refuter found 2 houses of 600, one by 10 blocks: blocks that went at one moment asked the air in the order of the list); `Workers`, `Shut`, `Ruin 4`: the second charge in a ruin 0.2 to 0.3 s. Walls against the full equations 67 of 70, as before ([near], `wall.txt`) | the lines are the distance of the older form from its own finer steps; four cores of a rented machine |
| [becomes] | What grows weak or heavy while it stands comes down by itself, and not before | `../laws-solid-c/run.sh Becomes`, `becomes.txt`: a floor of planks, houses of three stuffs and a roof on posts, all or a part of them bearing 1 to 0.01 of what they did or weighing 1 to 50 times as much | once in between heavier takes less: planks ten times as heavy take their walls along, fifty times as heavy they fall out of them first |
| [span] | A span is as long as its gap | `../laws-solid-c/java/Stand.java` `spans`; the cases of #1699, `cases.txt`: 38 of 49 for 37, a stone beam over 4 in; with the reach from 3.05 to 3.25 the same | the reach, 3.15 for 3.45, was seen on the cases; Hotel San Diego 2.99 % of 3 |
| [forgets] | A wall keeps no push it has withstood | #1753, `probe/laws-two` there: two charges of 2 kg in the brick house, 0.1, 1 and 3 s apart; the gas walls still 67 of 70, real cases and the twenty as without it | what a wall bears for ever is asked once: asked anew after each loss nothing moved in 48 bursts |
| [wind] | Wind, shakes and how a wall is held | #1754, `docs/design/laws/laws-wind.md` there; `../laws-solid-c/java/Gusts.java`, `Break.java`, `Stand.java`; the cases of #1699, `cases.txt`: 43 of 49, 12 of 15 in the second sitting; before these rules 38 and 10 | roofs of heavy houses; a chimney; the brick hall of the twenty loses 49 % of at most 40 that were expected: its walls, 6 high and held above by a roof of wood, bear 1.2 to 2.3 kPa, and the gas of 1 kg could come to 3.2 there |
| [city] | Houses under a push of a second | `build-city`'s published cases (#1727, `Damage`) with this solid: 6 of 11, before 5; wood at 1.7 and 2 psi loses 2 to 8 % whichever way it stands, before 4 to 8 or all; brick with wooden floors at 5 psi 43 and 49 %, before 14 to 17 | ten were asked. With planks that turn at their nails 8, with the corner rule 8; T2 fails by either (8.5 % for the wooden house; 4.4 % half the step) |
| [hills] | Land that is not flat | #1752, `docs/design/laws/laws-hill.md` there: push on walls, 5 kg, 90.2 % of 1750 readings; on flat land the same to the bit (`../laws-rooms/run.sh Bits`) | under a cliff's edge; a charge in water |
| [sky] | The front does not come over what shuts it in | `../laws-rooms/run.sh Sky`: a shut house of rock, 64 kg in it: 0 beside it, before 0.07 | |
| [ball] | How large a ball of bare ground has to be worked | `../laws-rooms/run.sh Balls`, `OPT="-Dgreat=true -Dcharges=3" ./run.sh Balls 0 5 4 3 2`, `balls-great.txt`; `Open 19 450`: 1 to 19 kg a ball of 3 sizes 0.35 % of charge from one of 7, as one of 5 is; 50 to 450 kg, twelve places, 0.00 from one of 5, a ball of 2 3.5. 450 kg the first time 1.5 s for 8.2 | near a limit it can tell: in the tower of F6 125 blocks for 116 by the largest ball, 30 blocks up from 1.2 kg |
| [slant] | The front goes round on the slant as far as straight on | `../laws-lead/shade/run.sh`, `front-fit.txt`: the 130 places it was fitted to as before (walls 0.33 and 0.18 for 0.31 and 0.19, slits the same); laws-hill's 130 readings on slopes, brows, cliffs and behind screens at 0 to 45°, `front-slant.txt`: 113 within 1.5 times for 110; build-craft-2's hull in the open nearly everywhere nearer (#1747) | right under a cliff's edge 0.10 and 0.13 of the peak where the equations have 0.38 and 0.45; behind a screen straight on it is now up to 1.18 times too high |
| [sure] | Where the gas may be left out | `../laws-rooms/run.sh Sure 20 21 shut`, `6 11 walls`, `2 12 panes`, `-Dgreat=true 1 13 walls`; `sure.txt`: 1165 runs with the gas and without it, 0.05 to 450 kg, in and by twenty kinds of buildings, 279 answers other; of these the strongest house held 3.2 times what the front brings (the law asks for 5). Without panes it saves 74 % of the time at 1 to 19 kg, 19 % at 50 to 450; with a pane every third block nothing | a building that stands in moving air of another land is always worked |
| [thrown] | What is thrown out strikes the next thing | `../laws-rooms/run.sh Shield`, `shield.txt`: a wall 13 x 6 five blocks from 0.5 to 19 kg, bare, with glass on it or two before it, with boards or brick on it. Glass two before brick: 52 of 78 at 19 kg, 34 at 12 where bare 32; near a limit it jumps (glass laid on brick 78 at 12 kg, 48 at 19); at 2 kg the pane leaves with 958 N s of the 946 its front brought | one pane, one metre's fall as its way; each piece strikes one block; no reference for the blow |
| [turned] | A building has no north | `../laws-solid-c/run.sh Turned 12000 1`: drawn houses, decks and frames of one to three storeys, drawn holes, half of them the same with x and z changed over, half shaken, all eight ways: 0 other; before the cure 2 of 2000 | the solid alone, no charge |
| [edge] | The edge of the worked air is far enough | `Rims <seed>`; `../laws-lead/results/rims.txt`: T2's scenes and the fifth judge's longhouse from two places outside and one inside, 10 charges, the edge as it is and twice as far: 0.5 % of charge in the mean of T2's scenes, 1.5 in one longhouse, 0.0 in the two others, 6.7 in the worst, the wooden house with the charge before it | up to 19 kg |
| [hole] | A room does not empty quicker than a jet can carry | `Hole`; `../laws-lead/results/hole.txt`: 63 m³ at one atmosphere over the open air by a hole of 1 m², half gone after 86 ms; by hand 68 with no loss, 97 with the usual 0.7. Found too quick by #1700 | the 0.7 is a handbook's round number; holes of one block only |
| [rim] | The edge of the worked air does not press | `Rim.java`; `../laws-lead/results/rim.txt`: 5 kg, a box of 7 blocks against one of 45, five places, on bare ground and before a wall: push while pressing within 5 %; held at the open air's pressure, as it was, 1.3 to 4.2 times too much | a wave that comes on the rim aslant is let go less well; walls that reach the rim |
| [shot] | A shot next door by *Hear* alone | `../laws-lead/shot/Shot.java`; `../laws-lead/results/shot.txt`: 136 dB in the room, through brick 71 dB and dull (the middle of its power at 467 Hz for 905), by the open door 127 dB and clear, 1.46 s late at 500 m; gas let out in 5 ms, a silencer, 28 dB less | no echo in the room; how long a silencer holds the gas is the mod's number; no recording to hold it against; what a brick wall weighs is a real one's |
| [burst] | A great burst is not late with it | `../laws-lead/burst/run.sh 5000 110 0 3`, `95000 150 0 3`: near the player 0.53 s in the middle, 0.68 to 0.80 at most, all in 1.8 to 2.5 s, compiled, other work on the machine | no charge inside a house; pushes on faces by the open curve; no writing of blocks, no pieces |
| [fast] | The same with laws-one's solid, its order of work, arrays and a fuse | [fast.md](fast.md) | its own list |
| [attack 10] | What a fresh attacker broke in the chosen solid | `../laws-lead/attack/README.md`: four fatal, three serious; mended: obsidian under a ceiling, long thin things, equal islands, gas under a hole in a roof, pull of the ground, order of a list; the last, three deck blocks that fell an arch bridge, by the later rule of cuts (124 of 310 now) | 20 buildings of the attacker's |
| [near] | At a wall the front is an advance of the gas, and the gas counts by what the walls add | `../laws-lead/seam/run.sh Wall <results/near-walls-a.txt> <near-walls-b.txt>`; `../laws-lead/results/wall.txt`: twelve rooms and two free walls, 1 to 19 kg, 1.5 to 16 m off, five moments: 67 of 70 within 1.5 times or 30 Pa s | the reference is the gas equations at 0.25 m (`Near.java`), whose front is given back by the curve; the three misses are 1.6 to 2.0 times too low between 20 and 50 ms; no published room |
| [liquid] | Liquids go by the air's words | `../laws-lead/liquid/run.sh`; `../laws-lead/results/liquid.txt`: nine sums by hand, at three steps | the tongue of a flood is half as quick as measured; no splash, no stream in the air; not joined to the air's own solver |
| [ahead] | A burst said ahead is worked ahead, ends the same, and is then not late | `../laws-lead/ahead/run.sh 8 8`; `../laws-lead/results/ahead.txt`, on today's law: six houses with 4.5 s of work. 2 blocks changed in the last minute: the same end in 8 of 8 at each of six warnings, 4.6, 1.9 and 0.1 s left at the burst with 0, 4 and 10 s. 12 blocks changed: 8 of 8 again, 2.9 and 1.3 s left in the middle with 4 and 10 s, 3.2 at most and 4.3, for what is changed in the last second is worked after. Control, old answers kept unasked: right in 6 to 8 of 8, so this street seldom tells the two apart | a worker's clock made of work, one charge, one worker; no guards, no land that is away; a salvo as a chain was not run |
| [weight] | What a block's weight means for a player | `../laws-lead/weight/run.sh`; `../laws-lead/results/weight.txt`: the mod's `Harm` and `Shock` at six weights beside the game's formula | in the open, on the ground, 20 health, no armour; a room adds its gas |
| [strangers] | Three mods from ideas drawn blind (hydraulic press, cannon of blocks, whispering gallery), by a fresh session that saw the interface and one page alone | `../laws-lead/strangers/README.md`, `out.txt`: no signature had to change; three comments reworded; words added: "peak", "heard", "kg", "speed" of a flying piece | **T11 is not passed by its letter:** two of three work partly, the gallery did not; it was a session and no person, and the rough core does not act on all the words. The words added after it were not run |
| [strangers 2] | Twenty-nine more mods by six authors who had seen the interface and one page | #1702, `docs/design/laws/laws-strangers.md` there: no name changed; one sentence meant the opposite of what is read (`wind` indoors), three left things open, all four settled beside the calls since; 17 of 20 ideas sayable; old classes run beside nine new methods, 16 of 16 | **its own marks are missed in three of seven:** a changed meaning, four cures run and not all, 4 of 14 mods did all that was asked; sessions, no people; the rough core still presses the air of a room a block is set into |
| [real cases] | What stood and what fell in published cases, in blocks, bands set before any run | #1699: 36 of 49 rows, a second sitting 10 of 15, and 37 and 10 on today's law | many cases are not blocks; the misses: wind takes all or nothing, boards too strong, one Ronan Point that cannot be told from a house that stood |

## 2. What only building can prove, and the number that decides
Every row of section 10 of the foundation, and: feedback of the game (step 1); moving craft (step 6); saved air going on; the cost of logging and copying; a T8 of foreign blocks; whether players understand what they see (T14). **Not run of the exam's trials before acceptance:** T1, T4, T5, T6, T7, T9, T11 with people, T12. **[T2] misses one line of the mark fixed beforehand** ([mark-t2.md](mark-t2.md)) on the last draw and meets all others, on front, air, walls and solid together, all of it on one frozen state, d103dbd7b, its hash drawing the places and the charges, 20 a scene (`../laws-lead/results/joined-mark.txt`, `joined-mark-other.txt`, `joined-turns.txt`, `crew.txt`; `SEED=d103dbd7b ../laws-lead/joined/passes.sh <folder>`, half an hour on four threads; `crew.txt` is of ab8e416):
| Line | Asked | Got |
|---|---|---|
| F1 | the same blocks: shuffled, moved, other workers | 160 of 160 shuffled and moved, up to 8,000,000 blocks off (the trial's own store of blocks ends there, so not 10⁷); 1, 2, 4, 8 workers in other orders, 32 of 32 |
| F2 | turned and mirrored within 2 blocks or 1 % | 336 of 336, the same to the block |
| F3 | half the step ≤ 3 %, a quarter ≤ 2 %, no building over 6 | 0.6 and 0.2 %; wood 1.4, stone tower 0.5, brick and flats 0.0. Without a blast 0 and 0 |
| F4 | finer steps differ less, or both are under 1 % | 0.2 after 0.6 |
| F5 | roughness ≤ 3 | 0.3 |
| F6 | rows that go back by a tenth: at most 2 of 24; by a quarter: none | 1 and **1: missed.** Stone tower, an inner wall of its foot: 125 blocks at 1.21 kg, 85 at 1.41. Why is not settled: the foot's wall goes only after 0.7 s, later than the floors above; what differs is how fast the floor at 13 goes. The law before on the same draw 113 and 87, a little under the quarter; with bare ground worked to 16 sizes 116 and 84. So it is the law's and older than what was changed, and no draw before had met it |
| F7 | 12 of 16 blasts live, two a building; 6 of 8 others | 13, three a building and four of wood; 8 of 8 |

The three dead scenes are outside: a charge before a wall breaks little. *Changed before the draw, in writing:* the shakes go to 3 g and not to 0.6. *Departures:* nested lengths of mined wall instead of weaker stuff; a regular shake and no recorded one (shaking stands or falls whole, gap 1.00, and is by the mark not judged for roughness); no second machine; the program knows no speed of a server; the cells of front and air are one block and were not refined, which the mark asks to be named: [near] holds them against cells of 0.25 m. *How often it was sat:* whole ten times, because the law was mended after each. f87e491: passed, 1.3, 0.5, roughness 0.4. abd4b47: passed, 0.6, 0.6, 0.5. fe4fa19, with one answer for ground: passed, 0.9, 0.7, 0.5. 22dd83c, with the load of lone posts asked: **not passed**, three rows went back by a tenth where two may (F6), for posts were asked after what sagged had already relieved them. b94c516, all asked at one look: passed, 1.1, 0.9, 0.2. 13623e62a, with the air of laws-rooms and the turning mended: passed, 1.5, 1.1, 1.0. c566be314, with both sides of a wall asked and what the refuter found mended: passed, 1.9, 1.3, 0.5. 0241d9c32, with the share of the front in thousandths: passed, 1.2, 0.4, 0.7. ab8e416, with thrown pieces striking: passed, 1.9, 0.6, 1.2, two rows back by a tenth. d103dbd7b, with a ball of 3 and the slant: this table, **F6 missed**. (96c5c49, half way between, met the blast lines with 5.7 in wood and was not finished: its cure for a push out of nothing was wrong against the equations, 60 of 70, and was replaced.) Before the first of these, six times in part, half the step 9.0, 5.7, 3.3, 2.7, 3.4, 2.3 %, and once in small; four runs were broken off, one without memory, three when the law under them was found at fault. The mends were rules, and three numbers marked as guesses (boards on edge and mortar bear a tenth, how slenderness tells); never a charge or a line of the mark. By the **old mark**, per cent of the lost blocks at one charge: 0 to 4 in the mean of a scene, the highest where under ten blocks are lost. **T15** was run by a session the owner started himself (#1686, `docs/design/laws/trial-t15.md` there) and is **not passed**: in a tunnel the peak of this foundation's core is within 1.5 times of published tests at 2 of 24 gauges, mostly two to four times too low, with two ways out at 1 of 13; the push is right round a corner (18 of 18) and with two ways out at 10 of 13, rooms are right, and the longer way is later by 1.79 ms for 1.62. Today's mod has no peak right in either. The front keeps its open-air curve where walls do not let it spread: that is the fault to mend, and the mark of step 2. A fault beside it: [house] measures the room in which a charge burns on along straight lines, so an open door counts as room. **T9 is run:** four solids by four hands stood behind one call (blocks, what is taken, the charge, and out come the lost blocks), and one of them now stands behind the front and the air; 0 files changed outside them; they do not agree in the outcome: with half its foot gone the tower lost 965 to 989 of 1037 in three older solids, 410 to 431 in the law as it stands. Old saves were not tried, for there are none. T3 for the front only (#1668). By the exam's own rule X11 the foundation is, read strictly, **not yet accepted**, whatever the sixth judge allows it: it is ready for step 0 and step 1, which are cheap and
settle most of them.

## 3. The exam
Quantities 16, laws 10, things to say 25 (`change` once, not counting `close` and what reads an answer). S1 was run by the second judge at 19 kg and failed; at 1 kg it comes out, and what a TNT weighs is a game number: its 3 stands on that. Since the owner has decided 19 kg, S1 as the scene expects it is a two: the wooden house goes whole. One number a scene, worked out by hand. Where an examiner or the first judge marked lower than I did, their mark stands, so: **30 threes and seven twos in the 37 that must be carried, the least the exam lets pass**. S2, a mine one block wide, is a two since T15 failed; S26 and S37 are threes by runs of the last day. The fourth judge lowered S4 to a two for gaps spanned too easily, which is mended but for concrete floors; by that mark it is 29.

| # | Trace: cause, laws, what is stored | One number by hand | Mark |
|---|---|---|---|
| S1 | gift 1 kg `tnt`; Front, Flow, Press, Bear, Move; panes by peak, far room gets dust by the door; chest spills by the game's rule | wooden house of 854 blocks: 192 lost at 1 kg; the lead's other house and villa within their bands [joined] | 3 at 1 kg, 2 at the 19 kg decided |
| S2 | creeper's gift, `spares` "blocks" from `mobGriefing`; Front round the corner, Flow along the tunnel | free peak at 6 m from 1 kg: some 21 kPa; round the corner less by the spreading | 2: a tunnel's peak is too low, T15 |
| S3 | Turn on boards with air, wet blocks (water, kg) must boil first; strength falls with warmth, Bear asks, a flying block keeps warmth and char; rain wets open faces | 1 kg of water takes 2.6 MJ, 0.17 kg of wood's heat | 3 |
| S4 | nothing without `touched`; with it Bear from the box touched | ordinary houses lose at most one more block to a mined one, 6 houses, every block (`Mined`) [solid] | 3 |
| S5 | nothing of ours is there; what a machine lacks when hit is its own | 0 blocks, 0 bytes | 3 |
| S6 | Front, Flow, Jet; run in [core] and [cave] | player in the mouth 8 m/s, in the pocket 0.4 | 3 |
| S7 | `push` steady on the bridge from a mod, Bear; nobody asks: no cost | 200 cows · 600 kg · 9.81 = 1.2 MN | 3 |
| S8 | Front with water's curve (data); water thrown is matter in flight, taken from the game's pond by the outer layer and given back to it | 1 m³ in the air = 1000 kg the pond lacks | 2: named, not worked out |
| S9 | one heap: pressures add up to one charge of the sum; later ones their own events | 5000 · 1 kg = 5 t; push at 100 m lasts some 15 ms | 3; cost open |
| S10 | the same gift with the substance's own curve; coarse fields once, chunks after; debts | pressure walls fail at (35 kPa) from 15 kt on the ground: about 1.1 km | 2: slant, dense streets and the seam of cells unsettled; cost and lateness open |
| S11 | all of a tick over one picture; the strongest front a block, near ones summed; one Bear a building | 100 strikes, one answer for the tower | 3; cost open |
| S12 | unloaded land from its saved copy, debt; never made: written error | 98 % the same over the old land (#1668) | 3 |
| S13 | motion saved for standing and flying; one record and a log | stopped without its motion 626 became 494 blocks (attack 1): so it is saved | 3 |
| S14 | every quantity has an end; names, versions | a crater's record goes when nothing differs | 3 |
| S15 | equal shares by event and player; waiting by cause | the small one waits less in some runs and not in others [all]; before copies are read up to 50 [cone] | 3 |
| S16 | the state with its age | a track is some 30 bytes a tick | 3 |
| S17 | train and rig lent by our outer layer as bodies; Press, Move | – (no trial) | 2 |
| S18 | craft as land in its own axes, openings to the hangar | weight along a floor tilted 30°: 4.9 m/s² | 2: argued only |
| S19 | guards asked when land is reached; cause goes with every piece; refused in flight: nearest allowed place, else items | 125 of 125 guarded blocks stand, all breaks bear the author [core] | 3 |
| S20 | every part with a tenth of it keeps its hold; weight, air by place | island: a hole of 48 blocks dug, 0 more fall [solid] | 3 |
| S21 | guess from hardness, sound, shape, tags; −1 never breaks; machine asked through its own block | – (T8 not run) | 3 |
| S22 | game's explosion: gift; own ray loop: found; sets air: found, unless `touched` | – | 3 |
| S23 | newest jar runs; no static state; the thread that owns the land | – | 3 |
| S24 | rule `density` × 0.1, sticks, ends as a touch [core] | 500 kg board weighs 490 N instead of 4.9 kN; flies 5 m for 1 | 3 |
| S25 | rule `ground`, changed each tick; Bear with a push that stays | five storeys on posts fall at 0.15 g, with slants at 0.51; houses of brick stand to 1.0 g, real ones to some 0.3 to 0.6 [solid] | 3; a flaw: brick houses too strong |
| S26 | `touched` by the mod, nothing as found is proof, `read` "load" says what each thing bears of what it could | masts 1 to 6 logs thick 4.9 to 55 m/s, a stone footing two wider 15 to 69, a deck of logs over 20 cannot stand [judged] | 3 |
| S27 | methane, spark, Flow, Turn [core] | 14 kg in 392 kg of air = 3.6 %: burns; 3 kg: not | 2: the layer under the ceiling is not settled [layer] |
| S28 | steady gift with push; no air: no wave | thrust 1 MN = 400 kg/s at 2.5 km/s | 3 |
| S29 | Press with water by depth on one side | 200 m: 1.96 MPa on a face of 1 m²: 200 t | 3 |
| S30 | solid, molten and ash put loose; lies as kg by substance; endless deed; Press | roof bears 12 kPa: 1.2 t of ash a m² [core] | 3 |
| S31 | heat below 0; Turn; cold is brittle [core] | 0 blocks warm, 33 cold | 3 |
| S32 | S27 with another fuel and speed [core] | out 16 kPa, then 5 kPa under the world's | 3 |
| S33 | Flow with leaks (`open`), oxygen taken by the mod's gift below 0 | 75 m³ holds 21 kg of oxygen: 25 days for one | 3 |
| S34 | rule `wind`, changed as it wanders; Press, Move | 60 m/s lifts with 2.2 kPa: boards of 40 kg/m² go | 3 |
| S35 | Press by depth, Bear; the flood is the mod's | 40 m: 392 kPa at the foot | 3 |
| S36 | rule `bears/iron`, sticks; the mod works off time by itself | 0.99^50 = 0.6 after 50 days | 3 |
| S37 | Hear over the front's path; a jet is a gift said again each tick a little farther on; a shot by every way it has, each with its delay, a wall by its weight [shot] | 680 m/s at 200 m: heard 0.50 s after it was overhead [boom]; a shot through brick 71 dB and dull, by the open door 127 and clear, at 500 m 1.46 s late | 3 |
| S38 | S18 and S27 crossed | 1000 m³ lifts 1.1 t | 2 |
| S39 | rule `weight` turned [core] | crate up at 9.8 m/s² | 3 |
| S40 | not ours; `heat` on the wire's block is enough | 5 MJ into 7.8 t of iron: 1.4 K; into its skin 28 K | 3 |

**A contest, once, by the exam's rule 7:** X2 asks for the same blocks on every machine "with nothing else touching the scene". Where the game itself answers our change (water that runs in, a craft that drifts), the game runs by the world's clock, and no design inside it can hold that clock still. We take the side: the same as long as the event keeps up; the lateness is told.

**The ten changes.** C1, C3: the language and the laws compile without Minecraft and loader (the language does today: `core/ua`). C2: nothing the server decides needs a picture. C4: no main thread is named. C5: no height in a law. C6: solvers behind the language; tried once, the crude holding of [core] for the solid of [fall]. C7: each part is switched by `spares`. C8: names, `was`, facts in the save. C9: `StrictMath`; a second platform not tried. C10: [grow]; licence is the owner's.

## 4. The seven contradictions in the wish: the sides taken
As the exam takes them, but for one addition: where matter in flight is refused it rests at the nearest allowed place, else becomes items. Water can be added as moving matter later by `put("water", …)` without a change of a call.

## 5. Log of attacks
### Round 1, against the first draft: three fresh attackers apart from each other
| Broke | At what level | Mended |
|---|---|---|
| Each chunk waited for its neighbours: a nuke held up the whole map (measured by the examiner: 542 against 534 ticks 46 chunks off) | notion of time | reaches: events that cannot meet never wait [time] |
| Guards and the game answered at a time set by load: a wall refused was already gone | notion of time | all that comes in carries its tick; guards asked when land is reached |
| Real solvers answer whole buildings and caves, not neighbours | law of time | islands |
| A building that sways had no stored motion: stopped and started, 494 fell instead of 626 | notion | motion "loose or not" is one quantity |
| A floating island fell at the first touch | law | the hold, with the larger part [hover] |
| A year of digging came due at the next small bang | law | unasked changes count as found |
| Two charges at one wall: no rule | law | first grouping, in round 2 the sum with a ceiling [two] |
| No water pressure; no chest contents; no owner of harm, of the game's fire | law, contract | Press by depth; the block is never taken apart; section 5, "the game's things" |
| A deed had no identity, could not be found, could be endless without its mod; a cause could not be made twice | contract | `id`, `deeds`, `moved`, `Cause.of(mod, event, player)` |
| How additions and factors combine; what a radius covers; what is spread how | contract | one sentence each, beside the call |
| Guards saw too little and would have vetoed words unknown to them | contract | `keeps(News)`, words named |
| A vanished substance stopped every tick | contract | throws only in the call; facts travel in the save |
| Heat landed one and a half times in the rough core | fault of the core | mended; the account is now counted from what `moved` |
| Coarser steps "where no player looks" | contradiction | struck out |

### Round 2, against the second draft: new scenes, not in the exam; ideas drawn blind
| Broke | At what level | Mended |
|---|---|---|
| Sand let loose by us fell by the world's clock and came back as input | contract | what our change lets loose at once is ours; the rest is admitted |
| A store at the rim of a reach burst beyond it | law of time | the reach holds the reaches of what is inside, said anew by inputs |
| "Stands at rest" was wrong for shaking | law, a claim too wide | only for lost matter [rest] |
| Saves of two chunks at different moments doubled matter | law of the save | the journal |
| Mining in a falling bridge: judged or forgiven? | two laws | no proof is taken while awake |
| An orderly stop laid blocks down and also saved their motion | contradiction | saved; laying down is an operator's wish |
| A chest emptied while the event was late was had twice; a brick put back was eaten | contract | what is taken is taken as it is at the write, by the log |
| A lava fireplace a year old lit the house after a creeper next door | law | every law works on the difference from what was found |
| Fires burnt otherwise when nobody stayed | law | the same steps for eyes and none |
| Pooled pressure had no author | contract | shares; leave of each over 5 % |
| Fuel in the open had no owner | law | air wakes for it |
| Unmade land kept a straight edge | law | it is owed too |
| **Six mods from six ideas drawn by chance out of 24 of a third party** (a draughty house, avalanches, a pocket moon, geysers, dominoes, mud), written from one page: one line of the language had to change | contract | `push` reaches what is joined, too |

What the six mods could not say and what was not added, because it is an addition and no change: a pull toward a point, the warmth of what is put, a hinge. What stays outside on purpose: a pose or a thin side of a block, footprints.

### Round 3, against the third draft
| Broke | At what level | Mended |
|---|---|---|
| "Stands at rest" was wrong for long slack decks that lose a post | number, a claim too wide | the far end of the swing asked too [sift] |
| The sum of fronts ran away behind a row: 5.7 times one charge's push where the equations give 1.3; a ceiling was measured but not written | law | waves with their suction, both ceilings written [two] |
| 5000 causes of 0.02 % each: nobody was asked | law | shares by mod and player, from the greatest down to 95 % |
| An endless deed was a span in one place and a sum in another; debts lay with the chunk in one and with the world in another | contradictions | same steps; with the world |
| A rule over a whole world was owed to land never loaded, every tick of it | contract (a sentence) | a rule is never owed |
| Reaches that hold all that can burn tied a whole forest together | law of time | a reach is a time for each land |
| Order of `change`; a place in another world; misspelt words; frames that are gone; listing woke gifts; going back a version; the game's own upgrades; `touched` too late | contract (sentences) | said beside each call |
| The margin of 1.5 was already refuted by #1669 | number | 2.4 |
| The owner's text promised seconds where minutes are possible, hid that the exam is not passed, that a dense city breaks less, and that removing the mod loses what is owed | the Russian text | said there |

No finding of this round asked for a new notion, law or call. The examiner gave no 0 and no 1; 28 threes and twelve twos before the mends (25 of the 37 that the engine must carry); with the shares, the sums and the reaches mended, 30, the least the exam lets pass. His twos that stay: S8, S10, S17, S18, S26, S37, S38. His ten crossings (seed 20261231): three threes, seven twos.

### Round 4, against the fourth draft
The mod author: nothing fatal, no signature. The layman: one broken answer, a sentence. The examiner: one fatal finding, two sentences.
| Broke | At what level | Mended |
|---|---|---|
| **Fire went by the world's day, air and gifts by the tick:** 71 of 72 parts of the heat had no place to go | law of time, sentences | one time for all exchange; "the day" is a named receiver of what a short day skips |
| Whether a night slept through ages a fire while a friend is awake | sentence | an input, counted as `time.md` counts it |
| A year without the engine, or a region put back, and old debts would break what players have built since | law of the save | one stamp for the world and its chunks |
| `change` on a gift with a length and on a rule that sticks; gifts on what is away; `pressure` over what; `lies` where; `put` of what bursts | contract, sentences | said beside each |
| No edge to a building in rock; charges with different curves; shares in a fall; small warmth that never wakes the air | law, sentences | said in section 6 |


### Round 5, against the fifth draft: an examiner, the engineer who has to build it, the owner's reader
The reader: nothing broken. The examiner: 3 fatal, the engineer: 4, all in what the rounds before had written last.
| Broke | At what level | Mended |
|---|---|---|
| **The reach, for the third time:** it cannot be known when it is needed, a disk decides | law of time. *Mended three times, so the notion was wrong, not its wording* | taken out. Waiting by cause alone, let off only by what has been read [cone] |
| A full memory and a gift into the running event waited for each other | law | what can meet a running event joins it |
| Lit TNT let loose by us could not burst at the event's tick | contract | what bursts is data on the block |
| The stamp dropped the very debts it guards | law of the save | the stamp is taken out: a debt names the chunk's own last-saved time |
| "Ground" and "hold" answered one question two ways | two laws | ground is only what joins the world's floor |
| "The show" meant two things | wording | named after `time.md` |
| Guards for land not in memory; what a journal holds; a pass mark that asked what section 4 excepts; ten buildings nobody had listed | law, marks | said there |


### Round 6, against the sixth draft: an examiner, an engineer, a mod author
The mod author: **nothing fatal** in the language; thirteen sentences, now beside the calls. The examiner and the engineer: 4 fatal each, the same three places.
| Broke | At what level | Mended |
|---|---|---|
| **Saves, for the fifth time:** a journal of single islands lost or doubled what had passed between them; the game's clock ran back; the world played without us | law of the save. *Mended each round, so again the notion was wrong* | taken out. One record of all that runs and a log of inputs, played again: it follows from section 4 [kill] |
| Two houses five blocks apart waited for each other for ever (the text; the programs used the right rule) | a sentence | what leaves in a step arrives at its end |
| Light had no place in waiting by cause | law | reckoned first; land it could matter to waits for it |
| A rule over land not in memory had two answers | contract, a sentence | the rules of the tick hold; only the touch is not owed |
| A number of the old waiting rule stood beside the new one | evidence | both numbers, named |
| `push` was given whole to each body in the rough core; `spares` had two meanings; the sign of `moved`; which strength `bears` is | contract, sentences; the core | said and mended |


### Round 7, against the seventh draft: an engineer, an examiner, the owner's reader and a stranger's author in one
**The examiner: nothing fatal**, ten new scenes with four threes, six twos, no one and no nought. **The reader and author: nothing broken, nothing fatal.** The engineer: 2, both a consequence of a rule that stood there already and was not drawn.
| Broke | At what level | Mended |
|---|---|---|
| Land first reached after the record was not in the log, so it could not be played again as it had been: 963 of 2000 kills | a sentence; the test had not tried it | land as first handed over is an input like any other [kill] |
| Distance was counted through a sleeping building that carries a blow from end to end in one step | a sentence | over open ground only [cone] |
| Whose tick `News.tick` is; which last-saved time counts; when a later claim holds; air that wakes when a door is opened; how much a hold bears; spared falls beside others | sentences | said |


### Round 8, against the eighth draft: an engineer and a last reader of the whole
**Both: nothing fatal.** The engineer: "I can start 1a on this". Five serious from him, each a sentence, three measured by his own changes to the kill program; the reader found the second of them on his own (10,041 of 20,000) and six sentences more.
| Broke | Mended |
|---|---|
| An older chunk of ours was dropped as a stranger's | any time we know as ours is brought forward [kill] |
| A new record forgot land the game had not saved yet | it stays until saved [kill] |
| Items handed out, news told and guards' answers would come twice when played again | all of it is in the log; nobody is asked, told or harmed twice |
| A slow step was passed before its answer was there | it counts as come to the tick before [cone] |
| Leave from waiting was judged one event at a time | for all unfinished things together, and anew |
| Gas given into solid matter; a gas kept in the open; who holds a craft and who parts it; the curve of bare heat; `sticks` and creatures | said |
| `foundation.md` did not say that the exam is not passed | said at its head |


### The first judge, and what was mended after
[judgement-1.md](judgement-1.md), unchanged: **does not stand.** Its points, in its order:
| Point | What was done |
|---|---|
| The fall depends on the step | the solver was at fault, not the law: explicit small steps, strength lost by stretch [fall]. A mark in section 10 and in "what would make us begin again" |
| Front, air and solid had never met | they have [house]. It found four faults no single trial had: cubes counted from the world's corner (mended for good only in the ninth round); the front's trade between two rays took one's weight only; the rule for narrow places leaned to the low side and took x before z; chance drawn from the world's place. All four are mended at the root and turns, mirrors and moves are now exact |
| Trials before acceptance missing (X11) | not cured: said at the head of the foundation and in section 2 here |
| Rest or time after a blow | in time. The cost of a great burst is reckoned again and is much worse: section 10 |
| The rule of waiting never ran with everything | it has [all] |
| Top speeds | the front keeps its own arrival; gas and pieces 400 m/s, what a piece loses is named |
| Missing sentences | loose matter by its slope [slope]; kilograms that become a block; air whose room is filled |
| S27 | slices tried; not settled, an honest 2 [layer] |
| Joules and newton-seconds | added up [house] |
| Eight disagreements of the texts, the torch | mended; the torch burns and the island is cut in `Scenes` |
| A player's pocket in the log | taken as an addition for step 1b |

### Round 9, against what the first judge had set going: one fresh attacker
One fatal, in what had been written last; six serious.
| Broke | At what level | Mended |
|---|---|---|
| **The block the air's cubes were counted from decided the ruin:** open the door first and other blocks fall, 14 % of the house in the mean, up to 65; nor did it settle with the size of the cubes | law: a grid had a say in what breaks | no cubes at a building that is awake: its air is worked in blocks, as the building is. Dearer by three to four times, and said so |
| Slices had no threshold | sentence | a hundredth of the density, and only in calm air |
| The layer under the ceiling came from a cube as wide as the room | evidence | S27 is a 2 again |
| The mark for the step was already broken when it was written | number | measured anew on 80 charges; the mark is now 2 % of the charge |
| "Under this very rule" | sentence | with one speed for all |
| Quick pieces lost push and energy without a name | law | a piece keeps the speed it was given, and is waited for by it |
| Loose matter had no speed | law | it runs as its own height drives it |
| Interval of letting go; cost at other strengths; the front passes a wall once in 46 to 300; 50 kg in the flats | numbers, sentences | said |

### The second judge, and what was mended after
[judgement-2.md](judgement-2.md), unchanged: **does not stand.**
| Point | What was done |
|---|---|
| One TNT flattens every house | two faults. The law: a parted joint was nothing; now its faces lie on each other, press and rub, and weight tips what leans. The number: 19 kg is no game's TNT; 1 kg gives the exam's scene from every place tried. The law also cured the flats that fell whole or not at all, the oldest weakness here. Afterburning, left out before, is in |
| The step with a blow | 1.3 % in brick, 4 to 6 % in wood and stone: better, not cured; no more than a hundredth of the charge does [sharp] |
| More charge, less ruin | gone but for single places; a mark in section 10 |
| Lateness of a great burst | houses three times cheaper, TNT lighter: about met for all, not near a player. A burst can be announced |
| Margin of 1.5 in the runs, 2.4 in the text | all run again at 2.4 |
| "19 ticks instead of 33" | held in two of five seeds; taken back |
| "951 of 972" without a program | taken out; run anew in three houses |
| S37 raised though only the jet was run | the shot through a wall was not: a 3 for the jet, and said so |
| Floating, dust in the air, a blow as heat, what bursts in a chest, saves of today's mod | a sentence each, none tried |
| T11, T15, T9, the rest of T2 | not run with people or published tables |

### The lead's three notes of the same evening
The owner read section 5 of his text and stumbled: matter, states and laws stood in one list. They are kept apart now, in both texts, and the seams have a shelf. An announced gift is a word of the contract from the first day (`give(gift, in)`), run in the rough engine; `foresee` stays an addition, for it asks what would happen. T9, T11 and T15 are still not run as the exam wants them.

### The third judge, and what was done after
[judgement.md](judgement.md), unchanged: **does not stand.** No fourth was called: the grounds that are left (strangers, a second solid by another hand, published tables, the step under a blow) would give the same verdict, and no wording changes them.
| Point | What was done |
|---|---|
| T2 called "met" | taken back |
| The step under a blow | the cause is found, how far a joint stretches [tough]: two to three times better, not cured. What stands behind the contract if it stays so is in section 10 of the foundation |
| The hole has no name | named as the near end of Front, a step of its own, measured alone [hole]; the owner is asked |
| "The greater of the two" 3 m from a charge | said, not cured |
| "Said ahead" marked P | **R** now |
| Small cabins, halls, free stairs | among the ten buildings of step 0a, not cured |
| Echo, braking craft, air in a falling room, sinking ground | in the list of what has no word yet |
| Six disagreements of the texts | mended |
| T9, T11, T15 | not run |

### The fourth judge, and what was mended after
[judgement-4.md](judgement-4.md), unchanged: **does not stand.** The solid held; the joining of blast and building did not.
| Point | What was done |
|---|---|
| A lamp post in the yard turned 12 lost blocks into 510: gas was worked only for a charge inside the building's box | the box is gone: gas counts by what the walls add to the same charge on bare ground. Following the post found three faults of the air itself: a rim held at the open air's pressure, motion thrown away at every broken block, steps that damp [yard], [rim], [near] |
| T2 misses F7, and its parts were sat on different states | sat whole on one frozen state; one line (how hard the shakes are) changed in writing before the draw. Numbers in section 2 |
| T15 failed | stands as failed, said at the head of all three texts; not worked on here |
| The cost of a charged house was misquoted | the quick air of laws-fast is joined, with longer steps: 1.1 to 1.6 s for 11 to 17. The mark for twenty houses is still missed about five times, and the texts say so |
| 29 threes where 30 pass, unsaid | S37 carried by a run [shot]: 30; said at the foundation's head and to the owner, with the fourth judge's own 29 beside it |
| "Said ahead" and the island scene proved laws that were given up | both run on today's [ahead], [core] |
| Spans, masts, all or nothing | not cured, for they are numbers and shapes of the table that step 0a sets by other hands; now among the limits and in the owner's questions |
| Disagreements of the texts, old numbers in solid-c.md, questions without an answer | mended; eight of the owner's forty questions are others now |

### The fifth judge, called off, and the first wave of other sessions
A fifth judge was called on bbc113a and called off half way, because other sessions had meanwhile found faults in that law; there is no verdict of theirs. What they had found by then is mended too.
| Who, what | What was done |
|---|---|
| The film of the first trial in the game (#1694): half a wooden house stood on six thin posts. `laws-cases` (#1699): a span is never asked about what stands on it | what stands on a block loads the cut, a cut bears by how deep both its sides are and by the sum of what is in it; walls of planks are nailed, brick and stone mortared: a tenth of one grown piece, one number for reach, joints and foot |
| `laws-cases`: all goes or nothing across an upright cut | what sticks out breaks at its root before its foot goes |
| `laws-rooms` (#1701): what sucks a wall was never taken off what had pressed it, so a wall went by how long a room rang | taken off, never below rest |
| `laws-scene` (#1694): what falls waited in the air for the last loss of the house | it falls when its own last hold has gone |
| The fifth judge: a fence post switched the gas on from farther off; a log before the door changed how long a charge burns; S2 cannot be a three while T15 is failed | worked to 16 and not 4 cube roots, past which nothing breaks; one time for all; S2 a two, S26 carried by a run |
| My own check after: a stone stair lost 81 of 96 when one block of its first step was mined | a step across counted as a second side to hang on; it does not any more: 3 |
| `laws-strangers` (#1702) | the filled room, four sentences beside the calls, two decisions for the freeze (section 5 of the foundation) |

### The fifth judge, and what was mended after
[judgement-5.md](judgement-5.md), unchanged: **does not stand**, and near. Point by point:
| Point | What was done |
|---|---|
| Ground answered in two ways: the same house 510 or 320 lost, shakes twice as strong, by one layer of asked soil | one rule of contact with land, in reach, joints, foot, shake, and in the bare ground the gas is counted against [land]. On the way four more places where the height of the land showed: the front's floor, a charge on an upper floor that did not find its land, soil that a push could break as a wall, land in the size of the worked air |
| T15 failed | stands so |
| The edge of the worked air decides at 19 kg, and the text called it an echo | one cube root farther, 0.0 % by the mark's own measure [edge]; the sentence is taken back |
| "Passed whole" says more than was done | what was left out of the mark stands at the foundation's head and in the owner's text |
| One charge, flat land: not said | said, among the limits and as open points |
| Two wrong answers to the owner, "nothing ran in the game" | mended |
| `laws-frames` (#1700), the same evening | the sentence on whose a place is, joints of a craft, step 1c's mark; gas left a hole too quickly [hole] |
| The second film (#1694): in brick the whole upper storey stood on corner posts of one brick | the load of each lone post is asked, slender and sudden; others' cases went from 95 to 99 of 110 by it, the real ones from 36 to 37, and a brick house on four corner posts now falls whole, concrete floors and all |

### The sixth judge, and what was mended after
[judgement-6.md](judgement-6.md), unchanged: **stands with these open points.** What could be mended at once was; the rest stands in section 10 of the foundation or is given out.
| Point | What was done |
|---|---|
| 1. T15 | stands failed; step 2 stops on it |
| 2. A compass direction in `Stand.foot` | a tie is asked both ways, and what breaks off, breaks off on both: 0 of 12,000 [turned]. The one block in the judge's barn: the older air's rounding (4 of 1680 runs by 2 blocks); with the air as it is now 0 [air] |
| 3. A strip of soil one wide | open: 2 of 47 cellars, 13 and 32 blocks |
| 4. Several charges; slopes | given to sessions of their own (`laws-two`, `laws-hill`) |
| 5. Twenty charged houses | the air of #1701 is joined, with its three faults mended: a push where no gas came (the open's gas is taken off by the share of the front that came), a charge set into a block (it has that block first), a block listed twice. Met to 4 kg, missed by up to 0.8 s above [air]; T2 sat again |
| 6 to 9 | steps 0a, 0b, 1b and after |
| Texts: questions 6, 11, 19, 33, the list of misses, T9's number, the changed mark of step 1c, loose matter that presses sideways | mended |

### The refuter of the report, and laws-two
| Found | What was done |
|---|---|
| A turned house lost up to 10 blocks otherwise, by the joined air | one moment's payments are asked of the air together: 0 of 4200 |
| Past 5 cube roots of the charge the open's gas was not taken off: 1 kg broke 3 blocks at 7 off and 6 at 8 | past what is worked it goes on as a ball does (`Off`): never more than a few blocks back |
| A pane saves a brick wall from 19 kg | what is thrown out gives its motion on [thrown]: 48 of 78 |
| `around.txt` empty, numbers of older states, "the same" for "within the line" | mended |
| `laws-two` (#1711): equal charges on both sides of a wall took it away | a wall feels the one less the other |
| An answer kept from before a neighbour changed was taken for good, 6 of 8 | all it hangs on is said by the law itself (`hangs`), 96 of 96 |
