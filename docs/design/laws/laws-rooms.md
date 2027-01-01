# Many houses with charges inside, at once

**Для автора**

1. Двадцать домов, в каждом взрывчатка, теперь рассчитываются меньше чем за две секунды вместо семи, а рушатся в них почти те же блоки.
2. Если взорвать сразу сто домов вокруг игрока, ближние опаздывают примерно на секунду, а дальний край разрушается через шесть-восемь секунд.
3. Если об ударе известно за полторы минуты, к взрыву успевает готовиться город примерно из тысячи домов и многоэтажек, за три минуты примерно из двух тысяч; когда все заряды разные, на четверть меньше.
4. Плохое: при слабом заряде дом теряет слишком много, потому что стена помнит каждый толчок качающегося воздуха и не забывает обратных; это ошибка самого закона, она была и раньше, правка найдена и передана.
5. В самой игре это ещё не запускалось: обломки, свет и отправка блоков игрокам добавят своё время.

---

For those who write the code. The trial is `probe/laws-rooms`. Marks: **P** measured here, **R** reasoned, **G** guess. All is in-game. Machine for every number: a cloud virtual machine, 4 cores of an Intel Xeon at 2.1 GHz, 15 GB, Java 21, no graphics card.

**In short.** The air of the rooms is worked without rounds, by the same equations. Against the mark of section 1:

| | Line | Got | |
|---|---|---|---|
| R1 | 20 houses ≤ 2 s on three workers | 1.44, 1.34, 1.26 s at 1, 4, 19 kg; **1.72** with 20 weights | met; once warm |
| R2 | no farther from the older form than its own half step, 0.85 % of the charge | **0.33 %** | met |
| R3 | no farther from the older form's quarter step than that form is, 1.52 % | **1.45 %** | met, by a hair |
| R4 | T2's blast lines: half the step 3 %, a quarter 2 %, T 3, turns, order, workers | 0.5, 0.2, 0.2, 0, 0, 0 (the older on its own draw 2.3, 1.6, 1.7) | met |
| R5 | heat closes to 1e-5 | 4e-7 in ordinary houses; **1.5e-5 in a shut room of thick concrete with 19 kg** (older 8e-6) | **missed there** |

## 1. The mark, written before any code of this task
Machine: the one that runs it, named beside the numbers. All is measured after the compiler has done its work; the first run after a start is told apart.

| | Line |
|---|---|
| **R1 speed** | 20 houses of 854 blocks (`Home`: wood, brick, stone in turn), a charge in each, three workers, the clock from the first call to the last answer: **≤ 2 s**, at 1 kg each, at 4, at 19, and with 20 different weights from 1 to 19 kg at 20 different places (so that nothing is shared). The worst of five runs counts |
| **R2 same ruin** | The sixteen blast scenes of [mark-t2.md](mark-t2.md) (four buildings: wood, brick, stone tower, flats; three places inside, one outside), 20 charges from 1 to 19 kg each, places and charges drawn from the hash of the frozen commit. `e(a, b)` is the mark's own measure. **e(new, old) ≤ e(old, old at half the step)** in the mean over the live scenes |
| **R3 towards the same end** | `e(new, old at a quarter of the step) ≤ e(old, old at a quarter of the step)`: the new form is no farther from what the old one tends to than the old one is |
| **R4 lawful by itself** | The new form sits T2's own lines for blasts: F1 shuffled and moved 0 differ; F2 turned and mirrored 0 out of the mark; F3 half the step ≤ 3 %, a quarter ≤ 2 %, no building over 6 %; F4; F5 T ≤ 3; F6. The same with 1, 2, 4 and 8 workers |
| **R5 account** | Heat closes to 1e-5 of what was given |

A miss is a miss, with its number.

## 2. What speaks against it, first
1. **At the lightest charges the new ruin is not today's.** `Home` with 1 kg at 4 1 5: wood 135 for 124, stone 114 for 86 (brick 14, 14). Today's form is itself not settled there: at a half and a quarter of its step it gives 140 and 165, and 124 and 128. The new one lies inside that way and gives 135, 135, 134, 135 at four steps in wood; **in stone it is not settled either: 114, 105, 115, 105** (**P**, `Towards`).
2. **One number was fitted.** The damping of a room's swing (section 4) was a by-product of the older step. It is now a number, `SWING` = 0.05 of the law's step, chosen on a trial draw (seed abc1, six charges a scene) so that the sum of lost blocks is today's within 1 %. The judging draw is another, from the frozen commit. It stands for no measured thing (**G**).
3. **The cause under both is a fault of the law,** not of the air: section 4. Told to `laws-lead` on #1683.
4. **A charge shut in a room that never opens is dear:** in obsidian, 2 or 3 blocks each way, 19 kg, some 2 s of a thread, for its air is as hot as it was given for the whole 4 s of play and asks for short steps. Twenty such vaults would miss the mark by far. No limit hides it; a room in which nothing changes any more could be let rest (**R**). Shut in one single block it costs 0.7 s.
5. **R3 is met narrowly, and the two forms do not clearly end alike:** in an attacker's L-shaped stone house the two at a quarter step are still 24 to 30 blocks apart of some 70 to 160. The older form climbs there as its step shrinks, 75, 92, 144 blocks at 1 kg; the new one gives 136, 130, 119.
6. Each building has its own charge and nobody else's: two charges whose gas or front meet in one house are not worked here, as they are not in the older form. Pressure in tunnels (T15) is left out.
7. What the game adds is in no number: copying the land, writing blocks, falling pieces, light, packets.

## 3. What it is
`Air.java` beside `Gas.java`, `Rooms.java` beside `Blown.java`, behind the same call: `Rooms.burst(world, blocks, x, y, z, kg)`. And the same to be left and gone on with: `begin`, `on(until)`, `answer`.

**Where the time went** (**P**, flight recorder, `Joined` on the older form): the air 68 %, the same charge on bare ground 10, the longest step 8, the front 6, `Break` 6. The air spent its time in rounds: each step solves for the pressure at its end, twice, and carries mass and smoke by some seven rounds each.

**What others do.** Solving for the pressure ([Kwatra and others 2009](https://portal.mardi4nfdi.de/wiki/Publication:1025167), the older form's source) is there to be free of the limit sound sets to a step; it pays where the flow is far slower than sound ([a survey of such solvers](https://arxiv.org/pdf/1608.08513), read as a search excerpt: over a tenth of sound's speed the limit "is not a problem"). Codes for blasts step explicitly ([blastFoam](https://github.com/hanli94/blastfoam), by its description). Here the older step is 0.8 ms in the mean (wood, 1 kg) and one without rounds may be 0.6: the rounds bought next to nothing.

| Changed, one at a time | What it does | The ruin |
|---|---|---|
| **No rounds.** Speeds from the pressure as it is, then the air by those speeds, staggered in time; the step by what the quickest swing allows, `dt (dt + 2 tau) <= 1 / rate^2` | 80 ns a block and step to 17 (**P**, `Kernel`) at about as many steps, 0.8 to 1.3 times | the same equations and borders, so the same end as steps shrink; section 5 |
| Short loops of at most six arrays | the compiler leaves longer loops unrolled and works one block at a time: 1.5 times | the same |
| Motion kept by blocks and not by faces; no smoke carried once it has burnt out | 17 to 14 ns | the same within what a step does; **a game that wants the smoke later sets `carries`** |
| Bare ground worked by a quarter, its mirror given back; once when many ask at the same time | 2 to 2.8 times less of it | the same to the last bit (`Mirror`: 0 Pa) |
| The blocks read once into plain memory; the front worked as far as the building reaches, not 60 m; only what stands beside a lost block looked at again | some 0.1 s of a thread a house | the same numbers of blocks at 1, 19 and mixed weights. A charge of 400 kg in a house 110 long now reaches past 60 m, where the older front stopped (attacker: 537 lost for 489) |
| Layers of ground and sky are not swept | a seventh less | T2's printout the same to the letter |

Larger pieces of air where no wall is near were **not** needed and not tried: the trap of round 9 is not touched.

## 4. Why light charges did not settle
In `Blown` a wall adds up each pressing half of the room's swing (`had += p * h`) and skips each sucking half (`if (p <= 0) continue`). So it breaks by how long the room rings. The older air damps the ringing by its step: `late` = .55 leans each step to its end. With `-Dlate=.5`, no damping, the older form gives 234, 230, 234 in wood at 1 kg, where it gives 124, 140, 165 with it (**P**). The step was a number of the law in disguise.

Here the damping is a number apart (`tau`), so a finer step leaves it alone. Against the full gas equations it cannot be told what it should be: up to 0.1 s all of 0, .05, .1 and .2 give 67 of 70 readings within the line, as the older form does, with the same three misses (**P**, `wall.sh`). It works only later. Real walls swallow 3 % (brick) to some 28 % (a wooden lining) of a low sound at each blow ([table](https://sengpielaudio.com/calculator-RT60Coeff.htm)), so a law by stuff could take its place (**R**).

**The cure of the cause** is one line: take the sucking half off again, never below nothing. In a scratch copy, with the damping at 0, .05 and .2 (**P**, 4 1 5):

| lost | as it is | with the cure |
|---|---|---|
| wood 1 kg | 226, 135, 120 | 81, 80, 79 |
| stone 1 kg | 148, 114, 77 | 43, 43, 43 |
| wood 4 kg | 355, 334, 311 | 250, 248, 245 |

It takes fewer blocks than today, so it is a change of the law and its strengths, and not made here.

## 5. The ruin
Scenes, places and charges from the hash of the frozen commit d8b3be9: 16 scenes, 20 charges each (**P**, `SameRuin`, `results/same-ruin.txt`; `Mark`, `results/mark-new.txt`). In per cent of the charge, live scenes only, 13 of 16:

| | new to older | older to its half step | to the older's quarter step: new | older |
|---|---|---|---|---|
| wooden house, ground floor, inner wall, upper floor, outside | 0.7, 0.2, 0.4, 0.0 | 2.3, 0.5, 1.8, 1.4 | 1.7, 0.2, 3.9, 2.7 | 3.5, 0.5, 5.1, 2.0 |
| brick house, ground floor, inner wall, upper floor | 0.3, 0.5, 0.0 | 0, 0, 0 | 0, 0.5, 1.2 | 0, 0, 0.3 |
| stone tower, ground floor, inner wall, upper floor | 1.2, 0.1, 0.2 | 2.5, 1.4, 1.3 | 2.9, 2.6, 2.8 | 3.1, 2.0, 3.2 |
| flats, ground floor, inner wall, upper floor | 0.2, 0.3, 0.0 | 0, 0, 0 | 0.2, 0, 0 | 0, 0, 0 |
| **mean** | **0.33** | **0.85** | **1.45** | **1.52** |

In brick and flats the new form moves a little where the older does not move at all: by scenes the line is not held everywhere, in the mean it is. T2 does not count a difference of less than 3 blocks in a cube of 4. `SWING` was fitted on the same four buildings with other places and charges. So the fairer witness is the attacker's: **70 buildings of their own by chance**, 0.5 to 20 kg: 92 blocks apart in all, where the older form is 194 from its own half step; lost 3216 for 3176.

Faults mended after the freeze (next paragraph) and the last savings left T2's printout on the new form the same to the letter; `SameRuin` was not run again.

**What a fresh attacker broke.** Mended and kept as a check (`Shut`): a charge below the floor of the worked air gave no numbers at all and nothing fell; one shut in a single block took 33,800 steps, now 4,200; an answer asked too early was given half. Left, and the older form's too: a charge put *into* a solid block gives its heat to nobody; a list with blocks in it twice never ends (`Stand`); **panes go in a house whose charge is shut in obsidian** (8 to 10), for the bare ground's suction is taken off where no gas ever came, and minus a suction is a push. Held: turns, mirrors, moves to ±1e9, threads, working in little pieces, 0.1 to 100 kg, halls, corridors, charges above roofs: no step came unstable.

## 6. The speed
Twenty houses of 854 blocks, a charge in each, three workers; five runs after three (**P**, `Houses`, `results/houses.txt`):

| | the worst of five | the first after a start | a house, thread | older form |
|---|---|---|---|---|
| 1 kg each | **1.44 s** | 3.0 | 0.19 s | 6.9 |
| 4 kg | **1.34** | (warm by then) | 0.18 | |
| 19 kg | **1.26** | (warm by then) | 0.17 | 7.4 |
| 20 weights, 1 to 19 kg, ten places | **1.72** | (warm by then) | 0.22 | |

The machine is rented and has slow spells of a fifth or so; in one the code before the last savings took up to 2.65 s in the last row. All houses are of one shape.

**The first burst after a start misses the mark: 3 to 4 s** (older form 9.5). A few small bursts in the background at start would warm it, as `fast.md` has it (**R**). With different weights each needs its own bare ground, a quarter to a third more.

## 7. A hundred houses, and a city
Late is a block by the clock when it is known to be lost, less the moment the law says it goes. Three workers, all let off in one moment. Within 64 m of the player first, a little of each in turn; the others outwards (**P**, `Crowd`; `results/crowd.txt`). Everything in this section was run before the last savings, so it is some tenth too slow.

| 100 houses every 24 m, nobody warned | near, 24 houses: middle, last | all: middle, last | all done |
|---|---|---|---|
| 1 kg each | 0.5, 0.6 s | 3.8, 7.9 | 7.9 s |
| 4 kg | 0.6, 0.7 | 2.9, 6.4 | 6.4 |
| 19 kg | 0.8, 1.0 | 3.3, 6.3 | 6.3 |
| 1 to 19 kg | 1.0, 1.3 | 4.3, 8.3 | 8.3 |
| 1 kg, known 10 s before | 0, 0 | 0, 0 | before the burst |

**Counted as all round the player, the hundred are late:** with all of them taken in turn 2.4 to 2.7 s in the middle and 5.4 to 5.9 the last, 59 to 89 % of the blocks over 2 s. Some 25 houses near him is what stays on time.

**A city,** seven houses in ten and three blocks of flats (2383 blocks) in ten, every 32 m, a charge in each, nothing changed during the flight (`results/city.txt`, `city-largest.txt`):

| Buildings, charges | known before | ready at the burst | late |
|---|---|---|---|
| 1000, 4 kg each | 90 s | 100 % | none |
| 1000, 4 kg | 180 s | 100 % | none |
| 1000, 1 to 19 kg | 90 s | 83 % | the farthest 17 %: up to 19 s |
| 1000, 1 to 19 kg | 180 s | 100 % | none |
| 1000, 4 kg | not at all | 0 | near 0.4 s, all done after 88 s |
| 1050, 4 kg | 90 s | 98 % | up to 2.1 s |
| 750, 1 to 19 kg | 90 s | 100 % | none |
| 2150, 4 kg | 180 s | 94 % | up to 10 s |
| 1500, 1 to 19 kg | 180 s | 98 % | up to 5 s |

**The largest on time: about 1000 buildings at 90 s and 2000 at 180 s with one weight of charge, 750 and 1450 with all different** (some 11 and 8 buildings a second on three workers; the 2000 and the 1450 by division from the two rows that were a little late, the others run). Every building near the player was ready in all of them. What is not in it: players who change blocks during the flight, which spoils answers ([fast.md](fast.md), section 5), and one great charge over the whole city, whose gas in rooms the law does not say yet (foundation, section 10).

## 8. To take it over
`Rooms` for `Blown`, `Air` for `Gas`; `Blown.stand` and `Gas.RHO0` and `Gas.Land` are still used from there. `Ahead`'s name of an answer (`peak`, `lasts`, `comes`, `fine` 0) is kept. With the cure of section 4 `SWING` hardly matters and can be dropped or given to the walls' stuff.

```sh
cd mod && ./gradlew :effects:joltData && cd ../probe/destruction-law && ../../mod/gradlew -q classpath    # once; then as run.sh's header says
cd ../laws-rooms && ./run.sh Houses 20 3 1,4,19,0 new 3 5        # the speed
./run.sh Mark Through d8b3be9 blast fine rough turns              # T2's lines on the new form, 7 minutes
./run.sh SameRuin d8b3be9 quarter                                 # against the older form, two hours
./run.sh Workers d8b3be9; ./wall.sh; ./run.sh Mirror; ./run.sh Towards 1 2 19
./run.sh Crowd 1000 .3 4 90 3 32                                  # buildings, flats, kg, seconds known, workers, metres
```
